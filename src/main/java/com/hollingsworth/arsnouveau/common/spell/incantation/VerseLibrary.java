package com.hollingsworth.arsnouveau.common.spell.incantation;

import com.google.gson.Gson;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;

/**
 * The verses that incantations are put together from, read from verses.json.
 * A verse with " / " in it is a rhyming couplet. {@code {one|other}} is a choice between words that fit equally well.
 * In the unknown verses, %s is the name of the glyph.
 *
 * @param harsh  verses about strength that would not suit a gentle spell such as Heal
 * @param glyphs verses for one glyph, keyed by its id without the "glyph_" prefix
 */
record VerseLibrary(List<String> opening, List<String> closing, List<String> general, List<String> harsh, List<String> unknown,
                    Map<String, Theme> themes, Map<String, List<String>> glyphs) {
    static final String COUPLET_BREAK = " / ";
    private static final String FILE = "/assets/ars_nouveau/incantations/verses.json";

    /**
     * Verses that suit any of several related glyphs.
     *
     * @param harsh whether these glyphs hurt or destroy things
     */
    record Theme(List<String> glyphs, boolean harsh, List<String> verses) {
    }

    static VerseLibrary load() {
        try (InputStream file = VerseLibrary.class.getResourceAsStream(FILE)) {
            if (file == null) {
                throw new IllegalStateException("Missing " + FILE);
            }
            return new Gson().fromJson(new InputStreamReader(file, StandardCharsets.UTF_8), VerseLibrary.class);
        } catch (IOException e) {
            throw new UncheckedIOException(e);
        }
    }

    /** Whether this glyph only says where a spell goes, not what it does. */
    boolean isForm(String glyph) {
        return themes.get("form").glyphs().contains(glyph);
    }

    static boolean isCouplet(String verse) {
        return verse.contains(COUPLET_BREAK);
    }
}
