package com.hollingsworth.arsnouveau.client.voice;

import com.google.gson.Gson;
import com.google.gson.GsonBuilder;
import com.google.gson.JsonParseException;
import com.google.gson.reflect.TypeToken;
import com.hollingsworth.arsnouveau.api.spell.AbstractCaster;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.common.spell.incantation.GrandSpells;
import com.hollingsworth.arsnouveau.common.spell.incantation.IncantationComposer;
import com.hollingsworth.arsnouveau.common.spell.incantation.IncantationText;
import com.hollingsworth.arsnouveau.setup.config.Config;
import com.hollingsworth.arsnouveau.setup.config.ServerConfig;
import net.neoforged.fml.loading.FMLPaths;
import org.jetbrains.annotations.Nullable;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * The long texts that cast grand spells. One is written for each spell from its glyphs, unless the player has
 * written their own for a spell of that name.
 */
public final class GrandIncantations {
    private static final Gson GSON = new GsonBuilder().setPrettyPrinting().disableHtmlEscaping().create();
    private static final TypeToken<LinkedHashMap<String, String>> FILE_TYPE = new TypeToken<>() {
    };

    /** Normalized spell name to the player's own text. */
    private static Map<String, String> playerTexts = new LinkedHashMap<>();

    private GrandIncantations() {
    }

    private static Path path() {
        return FMLPaths.CONFIGDIR.get().resolve("ars_nouveau-grand-incantations.json");
    }

    public static void load() throws IOException {
        if (!Files.exists(path())) {
            playerTexts = new LinkedHashMap<>();
            return;
        }
        try {
            Map<String, String> loaded = GSON.fromJson(Files.readString(path()), FILE_TYPE);
            playerTexts = loaded == null ? new LinkedHashMap<>() : loaded;
        } catch (JsonParseException e) {
            throw new IOException("Invalid JSON in " + path().getFileName() + ": " + e.getMessage(), e);
        }
    }

    /** Saves the player's text for a spell, or goes back to the written one if the text is null. */
    public static void set(String spellName, @Nullable String text) throws IOException {
        load();
        String key = IncantationText.normalize(spellName);
        if (text == null) {
            playerTexts.remove(key);
        } else {
            playerTexts.put(key, text.trim());
        }
        Files.writeString(path(), GSON.toJson(playerTexts));
    }

    /** The text that casts this slot, or null if it does not hold a grand spell. */
    public static @Nullable Incantation forSlot(AbstractCaster<?> caster, int slot) {
        List<AbstractSpellPart> recipe = caster.getSpell(slot).unsafeList();
        int required = GrandSpells.requiredWords(recipe, caster.getBonusGlyphSlots());
        return required == 0 ? null : new Incantation(text(recipe, caster.getSpellName(slot), required), slot);
    }

    /** Always ends with the name of the spell. If a spell has outgrown the player's text, verses are added to it. */
    public static String text(List<AbstractSpellPart> recipe, String spellName, int requiredWords) {
        String own = ServerConfig.ALLOW_PLAYER_INCANTATIONS.get() ? playerTexts.getOrDefault(IncantationText.normalize(spellName), "") : "";
        return IncantationComposer.extend(own, glyphIds(recipe), spellName, requiredWords, Config.INCANTATION_RHYMES.get());
    }

    /** Variation 0 is the one used when the player has not saved a text. */
    public static String written(List<AbstractSpellPart> recipe, String spellName, int requiredWords, long variation) {
        return IncantationComposer.compose(glyphIds(recipe), spellName, requiredWords, Config.INCANTATION_RHYMES.get(), variation);
    }

    private static List<String> glyphIds(List<AbstractSpellPart> recipe) {
        return recipe.stream().filter(Objects::nonNull).map(part -> part.getRegistryName().getPath()).toList();
    }
}
