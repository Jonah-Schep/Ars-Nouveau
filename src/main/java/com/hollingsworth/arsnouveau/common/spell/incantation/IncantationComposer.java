package com.hollingsworth.arsnouveau.common.spell.incantation;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

/**
 * Writes an incantation for a spell from the glyphs it contains. The same spell always gets the same words.
 * The text is English because that is the language the speech model understands.
 */
public final class IncantationComposer {
    private static final List<String> OPENINGS = List.of(
            "Hear me, ancient powers, and wake from your sleep.",
            "By root and star and rising tide, I begin.",
            "I open the old book and speak its first word.",
            "Silence, all the world, for I am speaking now.");
    private static final List<String> CLOSINGS = List.of(
            "By my word, let it be done.",
            "The circle is closed, and the spell is cast.",
            "This is my command, and it is finished.",
            "So I have spoken, and so it shall be.");

    /** Keyed by glyph id without the "glyph_" prefix. */
    private static final Map<String, String> GLYPH_VERSES = Map.ofEntries(
            Map.entry("projectile", "Fly from my hand, swift as an arrow loosed at dawn."),
            Map.entry("touch", "Let whatever my fingers touch know the weight of my will."),
            Map.entry("self", "Turn inward, magic, and make your home within my bones."),
            Map.entry("underfoot", "Sink through my heels and into the listening earth."),
            Map.entry("explosion", "I call the thunder that broke the mountain in two."),
            Map.entry("ignite", "I call the flame that ate the forests of the old kings."),
            Map.entry("fiery_swamp", "Drown this land in mud and flame, and let the black trees burn."),
            Map.entry("flare", "Let every ember leap up and become a burning tower."),
            Map.entry("break", "What was built shall crumble, stone by stubborn stone."),
            Map.entry("crush", "Grind the proud rock down until it is only sand."),
            Map.entry("launch", "Let the ground let go, and let the sky take hold."),
            Map.entry("gust", "Rise, great wind, and scatter all that stands before me."),
            Map.entry("knockback", "Stand back, for nothing may hold its place before me."),
            Map.entry("pull", "Come to me, for no distance is wide enough to hide you."),
            Map.entry("lightning", "Split the dark clouds open and send down the white fire."),
            Map.entry("freeze", "Let winter walk here early and turn the rivers to glass."),
            Map.entry("cold_snap", "Bite down, bitter frost, and do not let go."),
            Map.entry("harm", "Let my enemies feel every wound they ever gave."),
            Map.entry("heal", "Mend what is torn, and warm what has grown cold."),
            Map.entry("light", "Shine out, small star, and send the shadows running."),
            Map.entry("blink", "Fold the road in half and carry me across it."),
            Map.entry("leap", "Lend me the legs of the stag and the heart of the hawk."),
            Map.entry("glide", "Spread beneath me, gentle air, and bear me onward."),
            Map.entry("delay", "Wait, patient magic, until the proper moment comes."),
            Map.entry("linger", "Stay a while upon this ground and do not fade."),
            Map.entry("grow", "Wake, sleeping seed, and drink deep of the green spring."),
            Map.entry("conjure_water", "Come up, clear water, from the wells beneath the world."));

    private static final List<String> UNKNOWN_GLYPH_VERSES = List.of(
            "I name you, %s, and I bid you answer me.",
            "Let the craft of %s flow through this working.",
            "Come forth, %s, from the pages where you were written.",
            "Old masters of %s, stand here beside me.");

    private static final Map<String, List<String>> AUGMENT_VERSES = Map.of(
            "amplify", List.of(
                    "Stronger than iron, stronger than stone, let this power grow.",
                    "Pour the strength of ten storms into a single breath.",
                    "Let the bones of giants lend their weight to mine.",
                    "Burn hotter than the forge where the first swords were made.",
                    "I feed this magic all my anger and all my joy.",
                    "Double the drumbeat, and then double it once more.",
                    "No shield shall turn it, and no armor shall slow it.",
                    "Let it strike like the hammer of a falling moon.",
                    "I have paid the heavy price, so give me the heavy blow.",
                    "Sharpen its edge upon the teeth of the mountain.",
                    "Let kings tremble in their beds when they hear it coming."),
            "aoe", List.of(
                    "Wider than the valley, let this power spread.",
                    "Reach past the river, past the road, past the last lonely farm.",
                    "Let its shadow cover the fields from fence to fence.",
                    "Open like a flower whose petals are the four horizons.",
                    "Roll outward, as ripples run from a stone in still water.",
                    "Leave no corner of this land untouched by my voice.",
                    "Stretch from the eastern sunrise to the western sea.",
                    "Let the circle grow until no eye can see its edge.",
                    "Spill over every wall and through every open gate.",
                    "Carry the sparks beyond the border of the map.",
                    "As far as the bell can be heard, let the magic go."),
            "extend_time", List.of(
                    "Let this moment stretch as long as a summer evening.",
                    "Hold fast, and do not fade until I give you leave.",
                    "Outlast the candle, the night, and the coming morning."),
            "accelerate", List.of(
                    "Faster than rumor, faster than falling, let it run.",
                    "Outpace the wind and leave the thunder behind."),
            "split", List.of(
                    "Let one become many, as a river becomes a hundred streams.",
                    "Break apart, bright magic, and strike from every side."),
            "pierce", List.of(
                    "Pass through all that stands in your way, and pass through again.",
                    "Let no door be thick enough to stop you."));

    private static final List<String> GENERAL_VERSES = List.of(
            "I have walked the long road to stand upon this ground.",
            "Seven winters I carried these words beneath my ribs.",
            "Let the stars lean close, for they will want to listen.",
            "The owl knows my name, and so does the deep black lake.",
            "I ask no favor, for this debt was owed to me.",
            "Let the caves below repeat each word I say.",
            "My teacher whispered this to me beside a dying fire.",
            "Every raven on the rooftop has gone quiet now.",
            "I draw the first circle in salt and the second in ash.",
            "The ink is dry, the moon is high, and my hand is steady.",
            "Neither gold nor sorrow shall turn me from my purpose.",
            "Let the dust remember when it was a city.",
            "I hold the thread that ties the tide to the moon.",
            "There is a door behind the wind, and I have found the key.",
            "The mountain bows its head, and the forest holds its breath.",
            "I speak for the ones who wrote these pages before me.",
            "Turn, great wheel of heaven, and grind the hours small.",
            "Let every clock in every tower stop and wait for me.",
            "I was a child when I first dreamed of this day.",
            "Now the dream has teeth, and wings, and a voice like mine.",
            "Bring me the hush that comes before the avalanche.",
            "Bring me the heat that sleeps at the center of the world.",
            "What was hidden shall be seen by the light of my working.",
            "What was cold shall burn, and what was still shall move.",
            "I bind it with my breath and I aim it with my eye.",
            "Let no tongue unsay what mine has said tonight.",
            "Old serpent under the sea, lift up your heavy head.",
            "Old lantern above the clouds, pour out your silver oil.",
            "The price is written, the price is weighed, the price is paid.",
            "Listen, for I will not say this a second time.",
            "All the roads of the world are leading to this place.",
            "I feel the magic gather like rain behind a dam.",
            "Soon the dam will break, and nothing will be the same.",
            "Let songs be sung of this in halls not yet built.",
            "I set my name upon it, as a seal upon a letter.",
            "Go now, for the waiting is over and the way is clear.");

    private IncantationComposer() {
    }

    /**
     * @param glyphs        glyph ids in the order they appear in the spell, such as "glyph_ignite"
     * @param requiredWords the fewest words the result may have
     */
    public static String compose(List<String> glyphs, int requiredWords) {
        return extend("", glyphs, requiredWords);
    }

    /** Adds verses to the end of a text until it is long enough. Returns the text unchanged if it already is. */
    public static String extend(String text, List<String> glyphs, int requiredWords) {
        if (!text.isBlank() && IncantationText.countWords(text) >= requiredWords) {
            return text;
        }
        int seed = Math.floorMod(glyphs.hashCode(), 1000);
        String closing = pick(CLOSINGS, seed);
        List<String> lines = new ArrayList<>();
        lines.add(text.isBlank() ? pick(OPENINGS, seed) : text.trim());

        int words = IncantationText.countWords(lines.getFirst()) + IncantationText.countWords(closing);
        List<String> verses = verses(glyphs, seed);
        for (int i = 0; words < requiredWords; i++) {
            String verse = verses.get(i % verses.size());
            lines.add(verse);
            words += IncantationText.countWords(verse);
        }
        lines.add(closing);
        return String.join(" ", lines);
    }

    /** Every verse that suits these glyphs, most relevant first. */
    private static List<String> verses(List<String> glyphs, int seed) {
        Set<String> actions = new LinkedHashSet<>();
        List<List<String>> pools = new ArrayList<>();
        for (String glyph : new LinkedHashSet<>(glyphs)) {
            String id = glyph.replaceFirst("^glyph_", "");
            if (AUGMENT_VERSES.containsKey(id)) {
                pools.add(AUGMENT_VERSES.get(id));
            } else if (GLYPH_VERSES.containsKey(id)) {
                actions.add(GLYPH_VERSES.get(id));
            } else {
                actions.add(pick(UNKNOWN_GLYPH_VERSES, actions.size()).formatted(id.replace('_', ' ')));
            }
        }
        pools.add(GENERAL_VERSES);

        // Take from each pool in turn so that one kind of verse does not dominate.
        List<String> verses = new ArrayList<>(actions);
        int longest = pools.stream().mapToInt(List::size).max().orElse(0);
        for (int i = 0; i < longest; i++) {
            for (List<String> pool : pools) {
                if (i < pool.size()) {
                    verses.add(pick(pool, i + seed));
                }
            }
        }
        return verses;
    }

    private static String pick(List<String> options, int index) {
        return options.get(index % options.size());
    }
}
