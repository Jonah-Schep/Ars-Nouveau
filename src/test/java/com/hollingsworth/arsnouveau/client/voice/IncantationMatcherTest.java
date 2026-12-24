package com.hollingsworth.arsnouveau.client.voice;

import org.junit.jupiter.api.Test;

import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class IncantationMatcherTest {
    private static final double THRESHOLD = 0.7;
    private static final List<Incantation> BOOK = List.of(
            new Incantation("Ignis", 0),
            new Incantation("Expelliarmus", 1),
            new Incantation("By flame and fury, I call the inferno", 2),
            new Incantation("Heal", 3),
            new Incantation("Glacius Maxima", 4));

    private static int slotFor(String heard) {
        return IncantationMatcher.findBest(heard, BOOK, THRESHOLD).map(match -> match.incantation().slot()).orElse(-1);
    }

    @Test
    void ignoresCaseAndPunctuation() {
        assertEquals(2, slotFor("by flame, and fury I call the Inferno!"));
    }

    @Test
    void acceptsMisspelledInventedWords() {
        // Real Whisper output for these phrases.
        assertEquals(1, slotFor("Expelliaramus"));
        assertEquals(4, slotFor("Glaseous Maxima."));
    }

    @Test
    void rejectsOrdinarySpeech() {
        assertEquals(-1, slotFor("Watch out, there's a creeper behind you."));
        assertEquals(-1, slotFor("you"));
        assertEquals(-1, slotFor("here"));
        assertEquals(-1, slotFor("[BLANK_AUDIO]"));
        assertEquals(-1, slotFor(""));
    }

    @Test
    void refusesToGuessBetweenTwoSpells() {
        List<Incantation> similar = List.of(new Incantation("Fire storm", 0), new Incantation("Wire storm", 1));
        assertTrue(IncantationMatcher.findBest("hire storm", similar, 0.6).isEmpty());
        assertEquals(0, IncantationMatcher.findBest("fire storm", similar, 0.6).orElseThrow().incantation().slot());
    }

    @Test
    void allowsSeveralPhrasesForOneSpell() {
        List<Incantation> aliases = List.of(new Incantation("Fire storm", 0), new Incantation("Fire storms", 0));
        assertTrue(IncantationMatcher.findBest("fire storm", aliases, THRESHOLD).isPresent());
    }

    @Test
    void discardsPhrasesOnlyHeardBecauseOfHints() {
        IncantationMatcher.Match match = IncantationMatcher.findBest("Expelliarmus", BOOK, THRESHOLD).orElseThrow();
        assertTrue(IncantationMatcher.isCorroborated(match, "expelliamos."));
        assertFalse(IncantationMatcher.isCorroborated(match, "you"));
    }

    @Test
    void longTextsMustBeMostlySpoken() {
        String text = "Hear me, ancient powers, for I speak the words that wake the sleeping fire. By ember and by ash, I open the gate.";
        assertTrue(IncantationMatcher.completeness("hear me ancient powers for i speak the words that wake the sleeping fire by amber and by ash i open the gate", text) > 0.9);
        assertTrue(IncantationMatcher.completeness("hear me ancient powers for i speak", text) < 0.7);
        assertTrue(IncantationMatcher.completeness("watch out there is a creeper behind you and it is about to blow up the whole house so please run", text) < 0.5);
    }

    @Test
    void knowsWhenALongerPhraseMayFollow() {
        Incantation fire = new Incantation("Fire", 0);
        Incantation fireball = new Incantation("Fireball", 1);
        List<Incantation> all = List.of(fire, fireball, new Incantation("Heal", 2), new Incantation("Heal me", 2));
        assertTrue(IncantationMatcher.mayContinue(fire, all));
        assertFalse(IncantationMatcher.mayContinue(fireball, all));
        assertFalse(IncantationMatcher.mayContinue(all.get(2), all), "The longer phrase casts the same spell");
    }
}
