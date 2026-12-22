package com.hollingsworth.arsnouveau.client.voice;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.hollingsworth.arsnouveau.api.spell.AbstractCaster;
import com.hollingsworth.arsnouveau.common.spell.incantation.GrandSpells;
import com.hollingsworth.arsnouveau.common.spell.incantation.IncantationText;
import com.hollingsworth.arsnouveau.setup.config.ServerConfig;
import net.neoforged.fml.loading.FMLPaths;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

/**
 * Works out which phrases cast which slots. Phrases come from three places:
 * the server's list, the player's own file, and the names of the spells in the held caster.
 * Grand spells are left out, as they need a much longer text. See {@link GrandIncantations}.
 * The first two map a phrase to a spell name, so they keep working when spells are moved between slots.
 */
public final class IncantationBook {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final TypeToken<LinkedHashMap<String, String>> FILE_TYPE = new TypeToken<>() {
    };

    /** Phrase to spell name, as written by the player. */
    private static Map<String, String> playerPhrases = new LinkedHashMap<>();

    private IncantationBook() {
    }

    public static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve("ars_nouveau-incantations.json");
    }

    public static void load() throws IOException {
        if (!Files.exists(path())) {
            playerPhrases = new LinkedHashMap<>();
            return;
        }
        try {
            Map<String, String> loaded = GSON.fromJson(Files.readString(path()), FILE_TYPE);
            playerPhrases = loaded == null ? new LinkedHashMap<>() : loaded;
        } catch (JsonParseException e) {
            throw new IOException("Invalid JSON in " + path().getFileName() + ": " + e.getMessage(), e);
        }
    }

    public static void bind(String phrase, String spellName) throws IOException {
        // Reload first so edits made to the file while the game is open are kept.
        load();
        playerPhrases.keySet().removeIf(existing -> samePhrase(existing, phrase));
        playerPhrases.put(phrase, spellName);
        save();
    }

    public static boolean unbind(String phrase) throws IOException {
        load();
        boolean removed = playerPhrases.keySet().removeIf(existing -> samePhrase(existing, phrase));
        if (removed) {
            save();
        }
        return removed;
    }

    private static void save() throws IOException {
        Files.writeString(path(), GSON.toJson(playerPhrases));
    }

    /** Everything the player can currently say with this caster. */
    public static List<Incantation> available(AbstractCaster<?> caster) {
        Map<String, Integer> slotsByName = new LinkedHashMap<>();
        for (int slot = 0; slot < caster.getMaxSlots(); slot++) {
            String name = IncantationText.normalize(caster.getSpellName(slot));
            if (!name.isEmpty() && !caster.getSpell(slot).isEmpty() && !GrandSpells.isGrand(caster.getSpell(slot).unsafeList(), caster.getBonusGlyphSlots())) {
                slotsByName.putIfAbsent(name, slot);
            }
        }

        // Keyed by normalized phrase. Earlier sources win.
        Map<String, Incantation> result = new LinkedHashMap<>();
        for (String entry : ServerConfig.SERVER_INCANTATIONS.get()) {
            int separator = entry.indexOf('=');
            add(result, slotsByName, entry.substring(0, separator).trim(), entry.substring(separator + 1));
        }
        if (ServerConfig.ALLOW_PLAYER_INCANTATIONS.get()) {
            playerPhrases.forEach((phrase, spell) -> {
                if (isAllowed(phrase)) {
                    add(result, slotsByName, phrase, spell);
                }
            });
            for (int slot : slotsByName.values()) {
                String name = caster.getSpellName(slot);
                if (isAllowed(name)) {
                    add(result, slotsByName, name, name);
                }
            }
        }
        return new ArrayList<>(result.values());
    }

    private static void add(Map<String, Incantation> result, Map<String, Integer> slotsByName, String phrase, String spellName) {
        Integer slot = slotsByName.get(IncantationText.normalize(spellName));
        String key = IncantationText.normalize(phrase);
        if (slot != null && !key.isEmpty()) {
            result.putIfAbsent(key, new Incantation(phrase, slot));
        }
    }

    /** Whether the server's rules let a player use this phrase. */
    public static boolean isAllowed(String phrase) {
        String normalized = IncantationText.normalize(phrase);
        if (normalized.replace(" ", "").length() < ServerConfig.MIN_INCANTATION_LENGTH.get()) {
            return false;
        }
        return ServerConfig.BLOCKED_INCANTATIONS.get().stream().noneMatch(blocked -> samePhrase(blocked, normalized));
    }

    private static boolean samePhrase(String a, String b) {
        return IncantationText.normalize(a).equals(IncantationText.normalize(b));
    }
}
