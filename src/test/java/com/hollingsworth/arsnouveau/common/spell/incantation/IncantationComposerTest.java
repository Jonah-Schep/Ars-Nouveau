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
