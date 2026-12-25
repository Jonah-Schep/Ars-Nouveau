package com.hollingsworth.arsnouveau.client.voice;

import com.hollingsworth.arsnouveau.ArsNouveau;
import com.hollingsworth.arsnouveau.api.registry.SpellCasterRegistry;
import com.hollingsworth.arsnouveau.api.spell.AbstractCaster;
import com.hollingsworth.arsnouveau.api.util.StackUtil;
import com.hollingsworth.arsnouveau.client.registry.ModKeyBindings;
import com.hollingsworth.arsnouveau.common.network.Networking;
import com.hollingsworth.arsnouveau.common.network.PacketQuickCast;
import com.hollingsworth.arsnouveau.common.network.PacketSpeakIncantation;
import com.hollingsworth.arsnouveau.common.spell.incantation.GrandExhaustion;
import com.hollingsworth.arsnouveau.common.spell.incantation.IncantationText;
import com.hollingsworth.arsnouveau.setup.config.Config;
import com.hollingsworth.arsnouveau.setup.config.ServerConfig;
import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.InteractionHand;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.apache.logging.log4j.LogManager;
import org.apache.logging.log4j.Logger;
import org.jetbrains.annotations.Nullable;

import javax.sound.sampled.LineUnavailableException;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.util.List;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Push-to-talk casting: records while the incantation key is held, and casts the slot whose phrase was spoken as soon
 * as the player pauses or lets go. A pause without a match changes nothing, so they can go on speaking.
 * If the selected spell is a grand spell, tapping the key also works: tap to begin and tap again to finish.
 * Casting goes through {@link PacketQuickCast}, so the server applies all of its usual checks.
 */
@EventBusSubscriber(modid = ArsNouveau.MODID, value = Dist.CLIENT)
public final class VoiceCasting {
    private static final Logger LOGGER = LogManager.getLogger();
    private static final int MAX_SECONDS = 20;
    /** A slow reader speaks about one and a half words a second. */
    private static final double GRAND_SECONDS_PER_WORD = 1;
    private static final int TAP_TICKS = 8;

    private static final ExecutorService WORKER = newWorker("Ars Nouveau Voice");
    private static final ExecutorService LOADER = newWorker("Ars Nouveau Voice Loader");
    private static final MicrophoneRecorder MICROPHONE = new MicrophoneRecorder();

    /** Loads apart from {@link #WORKER}, so that a player can already speak while the model is loading. */
    private static @Nullable CompletableFuture<SpeechEngine> engine;
    /** Only used on the client thread. True from key press until the clip has been handled. */
    private static boolean busy;
    /** Only used on the client thread. Stops a held key from starting a second recording. */
    private static boolean keyWasDown;
    /** Only used on the client thread. The grand spell being spoken, until the recording ends. */
    private static @Nullable Incantation grandBeingSpoken;
    /** Only used on the client thread. True if the key was tapped, so recording goes on without holding it. */
    private static boolean latched;
    private static int ticksHeld;

    private VoiceCasting() {
    }

    private static ExecutorService newWorker(String name) {
        return Executors.newSingleThreadExecutor(task -> {
            Thread thread = new Thread(task, name);
            thread.setDaemon(true);
            return thread;
        });
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean canSpeak = minecraft.player != null && minecraft.screen == null;
        boolean keyDown = canSpeak && ModKeyBindings.INCANTATION.isDown();
        ticksHeld = keyDown ? ticksHeld + 1 : ticksHeld;
        if (latched && (!canSpeak || (keyDown && !keyWasDown))) {
            stopListening();
        } else if (keyDown && !keyWasDown && !busy) {
            ticksHeld = 0;
            startListening(minecraft.player);
        } else if (!keyDown && keyWasDown && !latched) {
            if (canSpeak && grandBeingSpoken != null && ticksHeld < TAP_TICKS) {
                latched = true;
            } else {
                stopListening();
            }
        }
        keyWasDown = keyDown;
    }

    /** Starts loading the speech model if that has not been done yet or failed before. */
    private static synchronized CompletableFuture<SpeechEngine> loadEngine() {
        if (engine == null || engine.isCompletedExceptionally()) {
            engine = CompletableFuture.supplyAsync(() -> {
                try {
                    long start = System.nanoTime();
                    SpeechEngine loaded = new WhisperEngine(WhisperModel.path());
                    // The first transcription is slower than the rest
                    loaded.transcribe(new float[SpeechEngine.SAMPLE_RATE], List.of());
                    LOGGER.debug("Loaded the speech model in {} ms", (System.nanoTime() - start) / 1_000_000);
                    return loaded;
                } catch (IOException e) {
                    throw new UncheckedIOException(e);
                }
            }, LOADER);
        }
        return engine;
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        if (WhisperModel.isInstalled()) {
            loadEngine();
        }
        try {
            IncantationBook.load();
            GrandIncantations.load();
        } catch (IOException e) {
            LOGGER.error("Could not load incantations", e);
            event.getPlayer().displayClientMessage(Component.translatable("ars_nouveau.incantation.load_failed", e.getMessage()), false);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        stopListening();
    }

    private static void stopListening() {
        MICROPHONE.stop();
        latched = false;
        grandBeingSpoken = null;
    }

    /** The words to show on screen, or null if no grand spell is being spoken. */
    static @Nullable String textBeingSpoken() {
        return grandBeingSpoken == null ? null : grandBeingSpoken.phrase();
    }

    private static void startListening(LocalPlayer player) {
        if (!ServerConfig.ENABLE_VOICE_CASTING.get()) {
            show("disabled");
            return;
        }
        if (!WhisperModel.isInstalled()) {
            player.displayClientMessage(Component.translatable("ars_nouveau.incantation.no_model", WhisperModel.SIZE_MB), false);
            return;
        }
        AbstractCaster<?> caster = heldCaster(player);
        if (caster == null) {
            show("no_caster");
            return;
        }
        List<Incantation> incantations = IncantationBook.available(caster);
        Incantation grand = GrandIncantations.forSlot(caster, caster.getCurrentSlot());
        // Said before they start, as a grand incantation takes long to speak. Normal spells still work.
        boolean tooExhausted = grand != null && GrandExhaustion.isExhausted(player) && !player.isCreative();
        if (tooExhausted) {
            grand = null;
            player.displayClientMessage(GrandExhaustion.waitMessage(player), true);
        }
        if (incantations.isEmpty() && grand == null) {
            if (!tooExhausted) {
                show("none_available");
            }
            return;
        }

        busy = true;
        grandBeingSpoken = grand;
        MICROPHONE.prepare();
        if (!tooExhausted) {
            show("listening");
        }
        Incantation grandToSpeak = grand;
        double threshold = Config.INCANTATION_MATCH_THRESHOLD.get();
        WORKER.execute(() -> {
            Runnable outcome;
            try {
                outcome = listen(incantations, grandToSpeak, threshold);
            } catch (LineUnavailableException | IllegalArgumentException e) {
                LOGGER.error("Could not open the microphone", e);
                outcome = () -> show("no_microphone");
            } catch (IOException | RuntimeException | LinkageError e) {
                LOGGER.error("Speech recognition failed", e);
                outcome = () -> show("failed");
            }
            Runnable finished = outcome;
            Minecraft.getInstance().execute(() -> {
                busy = false;
                stopListening();
                finished.run();
            });
        });
    }

    /** Runs on the worker thread. Returns what to do on the client thread. */
    private static Runnable listen(List<Incantation> incantations, @Nullable Incantation grand, double threshold) throws LineUnavailableException, IOException {
        int maxSeconds = grand == null ? MAX_SECONDS : MAX_SECONDS + (int) (IncantationText.countWords(grand.phrase()) * GRAND_SECONDS_PER_WORD);
        // A grand incantation has many pauses, so it only ends with the key
        int pauseMs = grand == null ? Config.INCANTATION_PAUSE.get() : 0;
        SpellListener spells = new SpellListener(() -> loadEngine().join(), incantations, threshold);
        float[] samples = MICROPHONE.record(maxSeconds, pauseMs, spells);
        // The recording may have ended by reaching its time limit
        Minecraft.getInstance().execute(() -> {
            if (grandBeingSpoken == grand) {
                stopListening();
            }
        });
        if (MicrophoneRecorder.isSilent(samples)) {
            return () -> show("silence");
        }
        if (grand != null) {
            // Not hinted, so that only words that were really spoken count
            String spoken = loadEngine().join().transcribe(samples, List.of());
            double completeness = IncantationMatcher.completeness(spoken, grand.phrase());
            LOGGER.debug("Heard {} of a grand incantation: \"{}\"", completeness, spoken);
            double required = Config.GRAND_INCANTATION_MATCH_THRESHOLD.get();
            if (completeness >= required) {
                return () -> castGrand(grand, spoken);
            }
            if (incantations.isEmpty() || samples.length > MAX_SECONDS * SpeechEngine.SAMPLE_RATE) {
                return () -> show("grand_incomplete", Math.round(completeness * 100), Math.round(required * 100));
            }
        }
        SpellListener.Heard heard = spells.finish(samples);
        if (heard.incantation() == null) {
            return () -> show("not_recognized", heard.text());
        }
        return () -> cast(heard.incantation());
    }

    private static void cast(Incantation incantation) {
        LocalPlayer player = Minecraft.getInstance().player;
        AbstractCaster<?> caster = player == null ? null : heldCaster(player);
        // The held item may have changed since the key was pressed.
        if (caster == null || !IncantationBook.available(caster).contains(incantation)) {
            return;
        }
        show("cast", incantation.phrase());
        Networking.sendToServer(new PacketQuickCast(incantation.slot()));
    }

    private static void castGrand(Incantation incantation, String spoken) {
        LocalPlayer player = Minecraft.getInstance().player;
        AbstractCaster<?> caster = player == null ? null : heldCaster(player);
        if (caster == null || !incantation.equals(GrandIncantations.forSlot(caster, incantation.slot()))) {
            return;
        }
        show("cast", caster.getSpellName(incantation.slot()));
        Networking.sendToServer(new PacketSpeakIncantation(incantation.slot(), spoken));
    }

    static @Nullable AbstractCaster<?> heldCaster(LocalPlayer player) {
        InteractionHand hand = StackUtil.getQuickCaster(player);
        return hand == null ? null : SpellCasterRegistry.from(player.getItemInHand(hand));
    }

    private static void show(String key, Object... args) {
        LocalPlayer player = Minecraft.getInstance().player;
        if (player != null) {
            player.displayClientMessage(Component.translatable("ars_nouveau.incantation." + key, args), true);
        }
    }

    /** Fetches the speech model in the background. Must be called on the client thread. Returns false if busy. */
    static boolean downloadModel() {
        if (busy) {
            return false;
        }
        busy = true;
        WORKER.execute(() -> {
            Component result;
            try {
                WhisperModel.download();
                loadEngine();
                result = Component.translatable("ars_nouveau.incantation.download_done", ModKeyBindings.INCANTATION.getTranslatedKeyMessage());
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                result = Component.translatable("ars_nouveau.incantation.download_failed", "interrupted");
            } catch (IOException e) {
                LOGGER.error("Could not download the speech model", e);
                result = Component.translatable("ars_nouveau.incantation.download_failed", String.valueOf(e.getMessage()));
            }
            Component message = result;
            Minecraft.getInstance().execute(() -> {
                busy = false;
                if (Minecraft.getInstance().player != null) {
                    Minecraft.getInstance().player.displayClientMessage(message, false);
                }
            });
        });
        return true;
    }
}
