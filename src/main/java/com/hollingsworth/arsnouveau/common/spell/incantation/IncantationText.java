package com.hollingsworth.arsnouveau.common.spell.incantation;

import java.text.Normalizer;
import java.util.Arrays;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;

/**
 * Rules for counting and judging the words of an incantation.
 */
public final class IncantationText {
    /** Speech recognition drops and merges words, so what was heard may be somewhat shorter than what was said. */
    private static final double HEARD_FRACTION = 0.7;
    private static final double MIN_DISTINCT_FRACTION = 0.35;
    /** Long texts reuse common words, so beyond this many different words any amount of repetition is fine. */
    private static final int ENOUGH_DISTINCT_WORDS = 60;

    private IncantationText() {
    }

    /** Lowercase words separated by single spaces, without accents or punctuation. */
    public static String normalize(String text) {
        return Normalizer.normalize(text, Normalizer.Form.NFD)
                .replaceAll("\\p{M}", "")
                .toLowerCase(Locale.ROOT)
                .replaceAll("\\[[^]]*]|\\([^)]*\\)", " ") // Whisper annotations such as [BLANK_AUDIO]
                .replaceAll("['’]", "")
                .replaceAll("[^\\p{L}\\p{N}]+", " ")
                .trim();
    }

    public static List<String> words(String text) {
        String normalized = normalize(text);
        return normalized.isEmpty() ? List.of() : Arrays.asList(normalized.split(" "));
    }

    public static int countWords(String text) {
        return words(text).size();
    }

    /** Whether a text is mostly the same few words over and over. */
    public static boolean isRepetitive(String text) {
        List<String> words = words(text);
        double needed = Math.min(ENOUGH_DISTINCT_WORDS, words.size() * MIN_DISTINCT_FRACTION);
        return new HashSet<>(words).size() < needed;
    }

    /** Whether a transcript could be an incantation of the required length. */
    public static boolean isLongEnough(String transcript, int requiredWords) {
        return countWords(transcript) >= requiredWords * HEARD_FRACTION && !isRepetitive(transcript);
    }
}
