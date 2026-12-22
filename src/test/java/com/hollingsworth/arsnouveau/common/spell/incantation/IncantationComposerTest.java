package com.hollingsworth.arsnouveau.common.spell.incantation;

import com.hollingsworth.arsnouveau.common.lib.GlyphLib;
import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.stream.Stream;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IncantationComposerTest {
    private static final int MOST_WORDS_OVER = 16;
    private static final VerseLibrary LIBRARY = VerseLibrary.load();
    /** The glyphs of Ars Elemental 0.7.11 and Not Enough Glyphs 4.6, which are not in GlyphLib. */
    private static final List<String> ADDON_GLYPHS = List.of(
            "arc_projectile", "homing_projectile", "missile", "ray", "trail", "overhead", "propagator_arc",
            "propagator_homing", "propagate_missile", "propagate_projectile", "propagate_self", "propagate_overhead",
            "propagate_underfoot", "propagate_plane", "chaining", "reverse_direction", "filter_random", "cavitate",
            "conflagrate", "spark", "discharge", "flatten", "oxidize", "envenom", "poison_spores", "phantom_grasp",
            "nullify_defense", "watery_grave", "spike", "cauterize", "feed", "plow", "water_jet", "geyser",
            "bubble_shield", "mist", "life_link", "charm", "rage", "summon_bee", "summon_slime", "carian_phalanx",
            "conjure_terrain", "slip_feet", "ride", "momentum", "resize", "aerial_filter", "not_aerial_filter",
            "aquatic_filter", "not_aquatic_filter", "fiery_filter", "not_fiery_filter", "insect_filter",
            "not_insect_filter", "summon_filter", "not_summon_filter", "undead_filter", "not_undead_filter",
            "filter_not_self", "filter_self", "filter_dark", "filter_light", "filter_animal", "filter_block",
            "filter_entity", "filter_is_baby", "filter_is_mature", "filter_item", "filter_living",
            "filter_living_not_monster", "filter_living_not_player", "filter_monster", "filter_player",
            "contingency_blink", "contingency_death", "contingency_fall", "contingency_fire", "contingency_heal",
            "contingency_health", "contingency_time");

    private static List<String> fireball(int amplify, int aoe) {
        List<String> glyphs = new ArrayList<>(List.of("glyph_projectile", "glyph_explosion"));
        glyphs.addAll(Collections.nCopies(amplify, "glyph_amplify"));
        glyphs.addAll(Collections.nCopies(aoe, "glyph_aoe"));
        return glyphs;
    }

    private static Set<String> sentences(String text) {
        return new HashSet<>(List.of(text.split("(?<=\\.) ")));
    }

    private static Stream<String> allVerses() {
        return Stream.of(LIBRARY.opening().stream(), LIBRARY.closing().stream(), LIBRARY.general().stream(), LIBRARY.harsh().stream(), LIBRARY.unknown().stream(),
                LIBRARY.glyphs().values().stream().flatMap(List::stream),
                LIBRARY.themes().values().stream().flatMap(theme -> theme.verses().stream())).flatMap(verses -> verses);
    }

    @Test
    void reachesTheRequiredLengthWithoutOvershooting() {
        for (RhymeStyle style : RhymeStyle.values()) {
            for (int required = 15; required <= 600; required += 9) {
                for (int variation = 0; variation < 20; variation++) {
                    int words = IncantationText.countWords(IncantationComposer.compose(fireball(20, 20), "Doom", required, style, variation));
                    assertTrue(words >= required && words <= required + MOST_WORDS_OVER, style + ": " + required + " words wanted, got " + words);
                }
            }
        }
    }

    @Test
    void pageLongTextsPassTheServerCheck() {
        for (RhymeStyle style : RhymeStyle.values()) {
            for (int required : new int[]{15, 42, 282, 582, 4000}) {
                String text = IncantationComposer.compose(fireball(40, 58), "Doom", required, style, 0);
                assertFalse(IncantationText.isRepetitive(text), "repetitive at " + required);
                assertTrue(IncantationText.isLongEnough(text, required));
            }
        }
    }

    @Test
    void aPageHardlyRepeatsItself() {
        for (RhymeStyle style : RhymeStyle.values()) {
            for (int variation = 0; variation < 50; variation++) {
                String text = IncantationComposer.compose(fireball(40, 58), "Doom", 282, style, variation);
                String[] verses = text.split("(?<=\\.) ");
                assertEquals(verses.length, sentences(text).size());
                Map<String, Integer> starts = new HashMap<>();
                for (String verse : verses) {
                    starts.merge(verse.split("\\W")[0], 1, Integer::sum);
                }
                assertTrue(Collections.max(starts.values()) <= 5, starts.toString());
            }
        }
    }

    @Test
    void variationsAndSpellsGetDifferentWords() {
        String first = IncantationComposer.compose(fireball(20, 20), "Doom", 100, RhymeStyle.SOMETIMES, 0);
        assertEquals(first, IncantationComposer.compose(fireball(20, 20), "Doom", 100, RhymeStyle.SOMETIMES, 0));
        Set<String> texts = new HashSet<>();
        for (int variation = 0; variation < 100; variation++) {
            texts.add(IncantationComposer.compose(fireball(20, 20), "Doom", 100, RhymeStyle.SOMETIMES, variation));
        }
        assertEquals(100, texts.size());
        assertFalse(first.equals(IncantationComposer.compose(fireball(21, 20), "Doom", 100, RhymeStyle.SOMETIMES, 0)));
    }

    @Test
    void styleDecidesHowMuchRhymes() {
        Map<RhymeStyle, Integer> couplets = new HashMap<>();
        List<String> firstHalves = allVerses().filter(VerseLibrary::isCouplet).map(verse -> verse.split(" / ")[1]).filter(half -> !half.contains("{")).toList();
        for (RhymeStyle style : RhymeStyle.values()) {
            for (int variation = 0; variation < 20; variation++) {
                String text = IncantationComposer.compose(fireball(40, 58), "Doom", 282, style, variation);
                couplets.merge(style, (int) firstHalves.stream().filter(text::contains).count(), Integer::sum);
            }
        }
        assertEquals(0, couplets.get(RhymeStyle.NEVER));
        assertTrue(couplets.get(RhymeStyle.SOMETIMES) >= 20 * 3, couplets.toString());
        assertTrue(couplets.get(RhymeStyle.OFTEN) > couplets.get(RhymeStyle.SOMETIMES), couplets.toString());
    }

    @Test
    void saysWhatTheSpellDoes() {
        // Even the shortest incantation has a verse for the effect, not only for the form
        for (int variation = 0; variation < 50; variation++) {
            String text = IncantationComposer.compose(List.of("glyph_projectile", "glyph_ignite"), "Doom", 15, RhymeStyle.NEVER, variation);
            assertTrue(LIBRARY.glyphs().get("ignite").stream().anyMatch(text::contains), text);
        }
        assertTrue(IncantationComposer.compose(List.of("glyph_projectile", "glyph_hex_storm"), "Doom", 60, RhymeStyle.SOMETIMES, 0).contains("hex storm"));
    }

    @Test
    void gentleSpellsGetNoViolentVerses() {
        List<String> glyphs = new ArrayList<>(List.of("glyph_self", "glyph_heal"));
        glyphs.addAll(Collections.nCopies(60, "glyph_amplify"));
        for (int variation = 0; variation < 50; variation++) {
            String text = IncantationComposer.compose(glyphs, "Doom", 200, RhymeStyle.NEVER, variation);
            assertTrue(LIBRARY.harsh().stream().noneMatch(text::contains), text);
        }
    }

    @Test
    void everyGlyphHasItsOwnVerse() throws IllegalAccessException {
        Set<String> known = new HashSet<>(LIBRARY.glyphs().keySet());
        LIBRARY.themes().values().forEach(theme -> assertTrue(known.containsAll(theme.glyphs()), theme.glyphs().toString()));
        List<String> missing = new ArrayList<>();
        for (var field : GlyphLib.class.getFields()) {
            if (field.getType() == String.class && !known.contains(((String) field.get(null)).replaceFirst("^glyph_", ""))) {
                missing.add(field.getName());
            }
        }
        assertEquals(List.of(), missing);
    }

    @Test
    void addonGlyphsHaveTheirOwnVerses() {
        assertEquals(List.of(), ADDON_GLYPHS.stream().filter(glyph -> !LIBRARY.glyphs().containsKey(glyph)).toList());
        for (String glyph : ADDON_GLYPHS) {
            for (RhymeStyle style : RhymeStyle.values()) {
                String text = IncantationComposer.compose(List.of("glyph_" + glyph), "", 60, style, 0);
                List<String> own = LIBRARY.glyphs().get(glyph).stream().map(verse -> verse.replace(" / ", " ")).toList();
                assertTrue(own.stream().anyMatch(text::contains), glyph + ": " + text);
            }
        }
    }

    @Test
    void versesAreWellFormed() {
        List<String> verses = allVerses().toList();
        assertEquals(verses.size(), new HashSet<>(verses).size());
        for (String verse : verses) {
            assertTrue(verse.endsWith("."), verse);
            assertTrue(verse.split(" / ").length <= 2, verse);
            assertFalse(verse.replaceAll("\\{[^{}|]+(\\|[^{}|]+)+}", "").matches(".*[{}|].*"), verse);
        }
    }

    @Test
    void keepsThePlayersTextAndAddsToItWhenTheSpellGrows() {
        String own = "My own words of fire and ruin";
        assertEquals(own, IncantationComposer.extend(own, fireball(1, 1), "", 5, RhymeStyle.SOMETIMES));
        String longer = IncantationComposer.extend(own, fireball(20, 20), "", 60, RhymeStyle.SOMETIMES);
        assertTrue(longer.startsWith(own));
        assertTrue(IncantationText.countWords(longer) >= 60);
    }

    @Test
    void endsWithTheSpellName() {
        for (RhymeStyle style : RhymeStyle.values()) {
            for (int required : new int[]{15, 42, 282}) {
                assertTrue(IncantationComposer.compose(fireball(20, 20), "Doom", required, style, required).endsWith(". Doom!"));
            }
        }
        assertTrue(IncantationComposer.compose(fireball(20, 20), " Super Fireball ", 42, RhymeStyle.OFTEN, 0).endsWith(". Super Fireball!"));
        assertTrue(IncantationComposer.compose(fireball(20, 20), "", 42, RhymeStyle.OFTEN, 0).endsWith("."));
    }

    @Test
    void addsTheSpellNameToThePlayersTextOnlyOnce() {
        List<String> glyphs = fireball(1, 1);
        assertEquals("Swallow it whole. Fiery Swamp!", IncantationComposer.extend("Swallow it whole.", glyphs, "Fiery Swamp", 5, RhymeStyle.NEVER));
        for (String own : List.of("Swallow it whole, fiery swamp.", "Now comes the FIERY SWAMP", "Rise! Fiery Swamp!")) {
            assertEquals(own, IncantationComposer.extend(own, glyphs, "Fiery Swamp", 3, RhymeStyle.NEVER));
        }
        String longer = IncantationComposer.extend("Rise from the deep. Fiery Swamp!", glyphs, "Fiery Swamp", 60, RhymeStyle.NEVER);
        assertTrue(longer.startsWith("Rise from the deep. ") && longer.endsWith(". Fiery Swamp!"), longer);
        assertEquals(longer.indexOf("Fiery Swamp"), longer.lastIndexOf("Fiery Swamp"));
        assertTrue(IncantationText.countWords(longer) >= 60);
    }

    @Test
    void rejectsShortOrRepeatedSpeech() {
        assertFalse(IncantationText.isLongEnough("fireball", 42));
        assertFalse(IncantationText.isLongEnough("fire ".repeat(100), 42));
        assertFalse(IncantationText.isLongEnough("", 0 + 12));
    }
}
