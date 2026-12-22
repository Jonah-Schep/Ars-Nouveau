package com.hollingsworth.arsnouveau.client.voice;

import com.hollingsworth.arsnouveau.ArsNouveau;
import com.hollingsworth.arsnouveau.api.registry.SpellCasterRegistry;
import com.hollingsworth.arsnouveau.api.spell.AbstractCaster;
import com.hollingsworth.arsnouveau.api.util.StackUtil;
import com.hollingsworth.arsnouveau.client.registry.ModKeyBindings;
import com.hollingsworth.arsnouveau.common.network.Networking;
import com.hollingsworth.arsnouveau.common.network.PacketQuickCast;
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
import java.util.List;
import java.util.Optional;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

/**
 * Push-to-talk casting: records while the incantation key is held, then casts the slot whose phrase was spoken.
 * Casting goes through {@link PacketQuickCast}, so the server applies all of its usual checks.
 */
@EventBusSubscriber(modid = ArsNouveau.MODID, value = Dist.CLIENT)
public final class VoiceCasting {
    private static final Logger LOGGER = LogManager.getLogger();
    // Below this a clip is treated as silence. A microphone blocked by the OS records exact zeroes.
    private static final double SILENCE_LOUDNESS = 0.004;

    private static final ExecutorService WORKER = Executors.newSingleThreadExecutor(task -> {
        Thread thread = new Thread(task, "Ars Nouveau Voice");
        thread.setDaemon(true);
        return thread;
    });
    private static final MicrophoneRecorder MICROPHONE = new MicrophoneRecorder();

    /** Only used on the worker thread. */
    private static @Nullable SpeechEngine engine;
    /** Only used on the client thread. True from key press until the clip has been handled. */
    private static boolean busy;
    /** Only used on the client thread. Stops a held key from starting a second recording. */
    private static boolean keyWasDown;

    private VoiceCasting() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft minecraft = Minecraft.getInstance();
        boolean keyDown = minecraft.player != null && minecraft.screen == null && ModKeyBindings.INCANTATION.isDown();
        if (keyDown && !keyWasDown && !busy) {
            startListening(minecraft.player);
        } else if (!keyDown && keyWasDown) {
            MICROPHONE.stop();
        }
        keyWasDown = keyDown;
    }

    @SubscribeEvent
    public static void onLogin(ClientPlayerNetworkEvent.LoggingIn event) {
        try {
            IncantationBook.load();
        } catch (IOException e) {
            LOGGER.error("Could not load incantations", e);
            event.getPlayer().displayClientMessage(Component.translatable("ars_nouveau.incantation.load_failed", e.getMessage()), false);
        }
    }

    @SubscribeEvent
    public static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        MICROPHONE.stop();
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
        if (incantations.isEmpty()) {
            show("none_available");
            return;
        }

        busy = true;
        MICROPHONE.prepare();
        show("listening");
        double threshold = Config.INCANTATION_MATCH_THRESHOLD.get();
        WORKER.execute(() -> {
            Runnable outcome;
            try {
                outcome = listen(incantations, threshold);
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
                finished.run();
            });
        });
    }

    /** Runs on the worker thread. Returns what to do on the client thread. */
    private static Runnable listen(List<Incantation> incantations, double threshold) throws LineUnavailableException, IOException {
        float[] samples = MICROPHONE.record();
        if (MicrophoneRecorder.peakLoudness(samples) < SILENCE_LOUDNESS) {
            return () -> show("silence");
        }
        if (engine == null) {
            engine = new WhisperEngine(WhisperModel.path());
        }
        String heard = engine.transcribe(samples, incantations.stream().map(Incantation::phrase).toList());
        Optional<IncantationMatcher.Match> match = IncantationMatcher.findBest(heard, incantations, threshold);
        if (match.isPresent() && !IncantationMatcher.isCorroborated(match.get(), engine.transcribe(samples, List.of()))) {
            match = Optional.empty();
        }
        LOGGER.debug("Heard \"{}\", matched {}", heard, match);
        if (match.isEmpty()) {
            return () -> show("not_recognized", heard);
        }
        Incantation incantation = match.get().incantation();
        return () -> cast(incantation);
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
