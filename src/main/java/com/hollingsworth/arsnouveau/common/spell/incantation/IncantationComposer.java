package com.hollingsworth.arsnouveau.common.spell.incantation;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.SplittableRandom;
import java.util.regex.Matcher;
import java.util.regex.Pattern;

/**
 * Writes an incantation for a spell from the glyphs it contains. Each verse is picked for having the fewest words
 * that were already used. The same spell, style and variation always get the same words, so that a player can learn them.
 * The text is English because that is the language the speech model understands.
 */
public final class IncantationComposer {
    private static final VerseLibrary LIBRARY = VerseLibrary.load();
    private static final Pattern CHOICE = Pattern.compile("\\{([^}]*)}");
    /** Shorter incantations have no room for an opening, and go straight to what the spell does. */
    private static final int WORDS_FOR_OPENING = 28;
    /** Shorter incantations leave out the verses about where the spell goes. */
    private static final int WORDS_FOR_FORMS = 45;
    /** How far a verse may go past the required length if a shorter one is available. */
    private static final int MAX_OVERSHOOT = 8;
    /** Repeating a word such as "fire" is noticed. Repeating one such as "the" is not. */
    private static final int SHORTEST_NOTICED_WORD = 4;
    private static final Set<String> UNNOTICED_WORDS = Set.of(
            "that", "this", "with", "from", "into", "upon", "your", "mine", "they", "them", "their", "then", "than",
            "what", "when", "where", "have", "will", "shall", "were", "been", "every", "through", "before", "over");
    /** Verses that all start with "Let" sound repetitive even if the rest is different. */
    private static final double SAME_START_PENALTY = 0.25;
    /** Lets verses that are almost equally good trade places between variations. */
    private static final double RANDOMNESS = 0.5;

    private final SplittableRandom random;
    private final RhymeStyle style;
    private final int requiredWords;
    private final List<String> lines = new ArrayList<>();
    private final Set<String> usedVerses = new HashSet<>();
    private final Map<String, Integer> usedWords = new HashMap<>();
    private final Map<String, Integer> usedStarts = new HashMap<>();
    private int words;

    private IncantationComposer(List<String> glyphs, int requiredWords, RhymeStyle style, long variation) {
        this.random = new SplittableRandom(glyphs.hashCode() * 31L + variation);
        this.requiredWords = requiredWords;
        this.style = style;
    }

    /**
     * @param glyphs        glyph ids in the order they appear in the spell, such as "glyph_ignite"
     * @param spellName     the last thing to be said. May be blank.
     * @param requiredWords the fewest words the result may have
     * @param variation     any number. Different ones give different words for the same spell.
     */
    public static String compose(List<String> glyphs, String spellName, int requiredWords, RhymeStyle style, long variation) {
        int words = requiredWords - IncantationText.countWords(spellName);
        return endWithName(new IncantationComposer(glyphs, words, style, variation).write("", glyphs), spellName);
    }

    /** Makes a text end with the spell's name, and adds verses before that if it is not long enough. */
    public static String extend(String text, List<String> glyphs, String spellName, int requiredWords, RhymeStyle style) {
        if (text.isBlank()) {
            return compose(glyphs, spellName, requiredWords, style, 0);
        }
        String named = endWithName(text.trim(), spellName);
        if (IncantationText.countWords(named) >= requiredWords) {
            return named;
        }
        int words = requiredWords - IncantationText.countWords(spellName);
        return endWithName(new IncantationComposer(glyphs, words, style, 0).write(withoutName(text.trim(), spellName), glyphs), spellName);
    }

    private static String endWithName(String text, String spellName) {
        String name = spellName.trim();
        if (IncantationText.countWords(name) == 0 || !withoutName(text, name).equals(text)) {
            return text;
        }
        return text + " " + name + (Character.isLetterOrDigit(name.charAt(name.length() - 1)) ? "!" : "");
    }

    /** Removes the spell's name from the end of a text, if it is there. */
    private static String withoutName(String text, String spellName) {
        String[] textWords = text.split("\\s+");
        int nameLength = spellName.trim().split("\\s+").length;
        if (IncantationText.countWords(spellName) == 0 || textWords.length < nameLength) {
            return text;
        }
        List<String> start = List.of(textWords).subList(0, textWords.length - nameLength);
        List<String> end = List.of(textWords).subList(textWords.length - nameLength, textWords.length);
        boolean named = IncantationText.normalize(String.join(" ", end)).equals(IncantationText.normalize(spellName));
        return named ? String.join(" ", start) : text;
    }

    private String write(String start, List<String> glyphIds) {
        List<String> glyphs = new LinkedHashSet<>(glyphIds).stream().map(id -> id.replaceFirst("^glyph_", "")).toList();
        // Chosen first so that the words needed for it are known, and so that no other verse uses its words.
        String closing = choose(allowed(LIBRARY.closing()), requiredWords / 3);
        remember(closing);
        if (!start.isEmpty()) {
            add(start);
        } else if (requiredWords >= WORDS_FOR_OPENING) {
            add(choose(allowed(LIBRARY.opening()), requiredWords / 3));
        }

        boolean skipForms = requiredWords < WORDS_FOR_FORMS && glyphs.stream().anyMatch(glyph -> !LIBRARY.isForm(glyph));
        for (String glyph : glyphs) {
            if (words < requiredWords && !(skipForms && LIBRARY.isForm(glyph))) {
                add(choose(glyphVerses(glyph), remaining()));
            }
        }
        List<List<String>> pools = pools(glyphs);
        for (int i = 0; words < requiredWords; i++) {
            List<String> pool = pools.get(i % pools.size());
            if (!usedVerses.containsAll(pool)) {
                add(choose(pool, remaining()));
            } else if (pools.stream().allMatch(usedVerses::containsAll)) {
                usedVerses.clear(); // Only the longest incantations a server can ask for get here
            }
        }
        lines.add(closing);
        return String.join(" ", lines);
    }

    /** The groups of verses to take from in turn once every glyph has been named. */
    private List<List<String>> pools(List<String> glyphs) {
        Set<List<String>> pools = new LinkedHashSet<>();
        Set<String> covered = new HashSet<>(); // Glyphs with enough verses in their theme, so their own few need no repeating
        boolean harsh = false;
        for (VerseLibrary.Theme theme : LIBRARY.themes().values()) {
            if (glyphs.stream().anyMatch(theme.glyphs()::contains)) {
                pools.add(allowed(theme.verses()));
                covered.addAll(theme.glyphs());
                harsh |= theme.harsh();
            }
        }
        for (String glyph : glyphs) {
            if (!covered.contains(glyph)) {
                List<String> verses = new ArrayList<>(glyphVerses(glyph));
                if (harsh && glyph.equals("amplify")) {
                    verses.addAll(allowed(LIBRARY.harsh()));
                }
                pools.add(verses);
            }
        }
        pools.add(allowed(LIBRARY.general()));
        return List.copyOf(pools);
    }

    /** Leaves out the couplets if the player does not want any rhymes. */
    private List<String> allowed(List<String> verses) {
        return style == RhymeStyle.NEVER ? verses.stream().filter(verse -> !VerseLibrary.isCouplet(verse)).toList() : verses;
    }

    private List<String> glyphVerses(String glyph) {
        List<String> verses = LIBRARY.glyphs().get(glyph);
        return verses != null ? allowed(verses) : LIBRARY.unknown().stream().map(verse -> verse.formatted(glyph.replace('_', ' '))).toList();
    }

    private int remaining() {
        return requiredWords - words + MAX_OVERSHOOT;
    }

    private void add(String line) {
        lines.add(line);
        remember(line);
    }

    private void remember(String line) {
        words += IncantationText.countWords(line);
        noticedWords(line).forEach(word -> usedWords.merge(word, 1, Integer::sum));
        usedStarts.merge(firstWord(line), 1, Integer::sum);
    }

    /** Picks the freshest unused verse of at most this many words, or the shortest one if they are all longer. */
    private String choose(List<String> pool, int maxWords) {
        boolean wantCouplet = random.nextDouble() < style.coupletChance;
        String best = null;
        String bestLine = null;
        double bestScore = Double.MAX_VALUE;
        for (String verse : pool) {
            String line = fill(verse);
            boolean couplet = VerseLibrary.isCouplet(verse);
            int excess = Math.max(0, IncantationText.countWords(line) - maxWords);
            // Each of these matters more than everything after it.
            double score = (usedVerses.contains(verse) ? 100_000 : 0)
                    + excess * 100
                    + (couplet != wantCouplet ? 10 : 0)
                    + staleness(line)
                    + random.nextDouble() * RANDOMNESS;
            if (score < bestScore) {
                best = verse;
                bestLine = line;
                bestScore = score;
            }
        }
        usedVerses.add(best);
        return bestLine;
    }

    private String fill(String verse) {
        return CHOICE.matcher(verse.replace(VerseLibrary.COUPLET_BREAK, " ")).replaceAll(choice -> {
            String[] options = choice.group(1).split("\\|");
            return Matcher.quoteReplacement(options[random.nextInt(options.length)]);
        });
    }

    /** 0 if none of the words were used before. */
    private double staleness(String line) {
        double repeats = noticedWords(line).stream().mapToInt(word -> usedWords.getOrDefault(word, 0)).sum();
        return repeats / Math.max(1, noticedWords(line).size()) + SAME_START_PENALTY * usedStarts.getOrDefault(firstWord(line), 0);
    }

    private static Set<String> noticedWords(String line) {
        Set<String> result = new HashSet<>();
        for (String word : IncantationText.words(line)) {
            if (word.length() >= SHORTEST_NOTICED_WORD && !UNNOTICED_WORDS.contains(word)) {
                result.add(word.replaceFirst("s$", "")); // So that "storm" and "storms" count as the same
            }
        }
        return result;
    }

    private static String firstWord(String line) {
        List<String> words = IncantationText.words(line);
        return words.isEmpty() ? "" : words.getFirst();
    }
}
