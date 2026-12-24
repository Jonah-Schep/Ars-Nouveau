package com.hollingsworth.arsnouveau.client.voice;

import org.junit.jupiter.api.Test;

import java.io.IOException;
import java.util.Arrays;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class SpellListenerTest {
    private static final Incantation FIRE = new Incantation("Fire", 0);
    private static final Incantation FIREBALL = new Incantation("Fireball", 1);
    private static final Incantation HEAL = new Incantation("Heal", 2);
    private static final List<String> WORDS = List.of("", "fire", "fireball", "heal", "mumble");

    /** Each sample stands for a word, by its position in WORDS, divided by 10. */
    private static class FakeEngine implements SpeechEngine {
        @Override
        public String transcribe(float[] samples, List<String> expectedPhrases) {
            StringBuilder text = new StringBuilder();
            for (float sample : samples) {
                text.append(WORDS.get(Math.round(sample * 10))).append(' ');
            }
            return text.toString().trim();
        }

        @Override
        public void close() {
        }
    }

    private final SpellListener listener = new SpellListener(FakeEngine::new, List.of(FIRE, FIREBALL, HEAL), 0.7);

    private static float[] say(String... words) {
        float[] samples = new float[words.length];
        for (int i = 0; i < words.length; i++) {
            samples[i] = WORDS.indexOf(words[i]) / 10f;
        }
        return samples;
    }

    @Test
    void endsAtAPauseAfterASpell() throws IOException {
        float[] samples = say("heal");
        assertTrue(listener.onPause(samples, false));
        assertEquals(HEAL, listener.finish(samples).incantation());
    }

    @Test
    void waitsLongerIfTheNameMayGoOn() throws IOException {
        float[] samples = say("fire");
        assertFalse(listener.onPause(samples, false));
        assertTrue(listener.onPause(Arrays.copyOf(samples, 2), true));
        assertEquals(FIRE, listener.finish(samples).incantation());
    }

    @Test
    void keepsListeningWithoutAMatch() throws IOException {
        assertFalse(listener.onPause(say("mumble"), false));
        assertFalse(listener.onPause(say("mumble", ""), true));
        assertNull(listener.finish(say("mumble", "", "")).incantation());
    }

    @Test
    void canTryAgainWithoutLettingGo() throws IOException {
        assertFalse(listener.onPause(say("mumble"), false));
        float[] samples = say("mumble", "heal");
        assertTrue(listener.onPause(samples, false));
        assertEquals(HEAL, listener.finish(samples).incantation());
    }

    @Test
    void lettingGoAlsoCasts() throws IOException {
        assertEquals(FIRE, listener.finish(say("fire")).incantation());
        assertFalse(listener.onPause(say("mumble"), false));
        assertEquals(FIREBALL, listener.finish(say("mumble", "fireball")).incantation());
    }
}
