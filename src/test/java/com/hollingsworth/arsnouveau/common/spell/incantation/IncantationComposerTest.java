package com.hollingsworth.arsnouveau.common.spell.incantation;

import org.junit.jupiter.api.Test;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IncantationComposerTest {
    /** Longest verse, which is the most a text can go over its target by. */
    private static final int LONGEST_VERSE = 16;

    private static List<String> fireball(int amplify, int aoe) {
        List<String> glyphs = new ArrayList<>(List.of("glyph_projectile", "glyph_explosion"));
        glyphs.addAll(Collections.nCopies(amplify, "glyph_amplify"));
        glyphs.addAll(Collections.nCopies(aoe, "glyph_aoe"));
        return glyphs;
    }

    @Test
    void reachesTheRequiredLengthWithoutOvershooting() {
        for (int required = 25; required <= 600; required += 23) {
            int words = IncantationText.countWords(IncantationComposer.compose(fireball(20, 20), required));
            assertTrue(words >= required && words <= required + LONGEST_VERSE, required + " words wanted, got " + words);
        }
    }

    @Test
    void pageLongTextsPassTheServerCheck() {
        for (int required : new int[]{15, 42, 282, 582}) {
            String text = IncantationComposer.compose(fireball(40, 58), required);
            assertFalse(IncantationText.isRepetitive(text), "repetitive at " + required);
            assertTrue(IncantationText.isLongEnough(text, required));
        }
    }

    @Test
    void aPageDoesNotRepeatAnyVerse() {
        List<String> sentences = List.of(IncantationComposer.compose(fireball(40, 58), 282).split("(?<=\\.) "));
        assertEquals(sentences.size(), sentences.stream().distinct().count());
    }

    @Test
    void mentionsTheGlyphsAndIsStable() {
        String text = IncantationComposer.compose(List.of("glyph_projectile", "glyph_explosion", "glyph_hex_storm"), 60);
        assertTrue(text.contains("thunder that broke the mountain"));
        assertTrue(text.contains("hex storm"));
        assertEquals(text, IncantationComposer.compose(List.of("glyph_projectile", "glyph_explosion", "glyph_hex_storm"), 60));
    }

    @Test
    void keepsThePlayersTextAndAddsToItWhenTheSpellGrows() {
        String own = "My own words of fire and ruin";
        assertEquals(own, IncantationComposer.extend(own, fireball(1, 1), 5));
        String longer = IncantationComposer.extend(own, fireball(20, 20), 60);
        assertTrue(longer.startsWith(own));
        assertTrue(IncantationText.countWords(longer) >= 60);
    }

    @Test
    void rejectsShortOrRepeatedSpeech() {
        assertFalse(IncantationText.isLongEnough("fireball", 42));
        assertFalse(IncantationText.isLongEnough("fire ".repeat(100), 42));
        assertFalse(IncantationText.isLongEnough("", 0 + 12));
    }
}
