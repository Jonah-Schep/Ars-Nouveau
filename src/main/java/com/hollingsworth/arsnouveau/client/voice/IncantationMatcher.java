package com.hollingsworth.arsnouveau.client.voice;

import java.text.Normalizer;
import java.util.Collection;
import java.util.Locale;
import java.util.Optional;

/**
 * Finds the incantation closest to what was heard. Speech models spell invented words however they sound, so
 * phrases are compared by rough pronunciation rather than exact spelling.
 */
public final class IncantationMatcher {
    /** How far the best match must be ahead of a different spell before it is trusted. */
    private static final double AMBIGUITY_MARGIN = 0.06;
    /** Very short words are one letter away from many others, so they need a closer match. */
    private static final int SHORT_PHRASE_LENGTH = 5;
    private static final double SHORT_PHRASE_THRESHOLD = 0.8;

    /** How similar the unhinted transcript must be. Loose, as it often mangles invented words. */
    private static final double CORROBORATION_THRESHOLD = 0.4;

    private IncantationMatcher() {
    }

    public record Match(Incantation incantation, double score) {
    }

    public static Optional<Match> findBest(String heard, Collection<Incantation> incantations, double threshold) {
        String heardKey = soundKey(heard);
        if (heardKey.isEmpty()) {
            return Optional.empty();
        }
        Match best = null;
        double bestOtherSlot = 0;
        for (Incantation incantation : incantations) {
            String key = soundKey(incantation.phrase());
            if (key.isEmpty()) {
                continue;
            }
            double score = similarity(heardKey, key);
            double required = key.length() <= SHORT_PHRASE_LENGTH ? Math.max(threshold, SHORT_PHRASE_THRESHOLD) : threshold;
            if (score < required) {
                continue;
            }
            if (best == null || score > best.score()) {
                if (best != null && best.incantation().slot() != incantation.slot()) {
                    bestOtherSlot = Math.max(bestOtherSlot, best.score());
                }
                best = new Match(incantation, score);
            } else if (best.incantation().slot() != incantation.slot()) {
                bestOtherSlot = Math.max(bestOtherSlot, score);
            }
        }
        if (best == null || best.score() - bestOtherSlot < AMBIGUITY_MARGIN) {
            return Optional.empty();
        }
        return Optional.of(best);
    }

    /**
     * Whisper can repeat the phrases it was told to expect when it is given only noise. Comparing against a
     * transcript made without those hints catches this.
     */
    public static boolean isCorroborated(Match match, String unhintedTranscript) {
        return similarity(soundKey(unhintedTranscript), soundKey(match.incantation().phrase())) >= CORROBORATION_THRESHOLD;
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

    /** Folds common spellings of the same sound together and drops word breaks. */
    static String soundKey(String text) {
        return normalize(text)
                .replace(" ", "")
                .replace("ph", "f")
                .replace("ck", "k")
                .replace("qu", "kw")
                .replace("x", "ks")
                .replaceAll("c(?=[eiy])", "s")
                .replace("c", "k")
                .replace("z", "s")
                .replace("y", "i")
                .replaceAll("(.)\\1+", "$1");
    }

    /** 1 for identical strings, 0 for entirely different ones. */
    static double similarity(String a, String b) {
        int[] previous = new int[b.length() + 1];
        int[] current = new int[b.length() + 1];
        for (int j = 0; j <= b.length(); j++) {
            previous[j] = j;
        }
        for (int i = 1; i <= a.length(); i++) {
            current[0] = i;
            for (int j = 1; j <= b.length(); j++) {
                int substitution = previous[j - 1] + (a.charAt(i - 1) == b.charAt(j - 1) ? 0 : 1);
                current[j] = Math.min(substitution, Math.min(previous[j], current[j - 1]) + 1);
            }
            int[] swap = previous;
            previous = current;
            current = swap;
        }
        int longest = Math.max(a.length(), b.length());
        return longest == 0 ? 1 : 1 - (double) previous[b.length()] / longest;
    }
}
