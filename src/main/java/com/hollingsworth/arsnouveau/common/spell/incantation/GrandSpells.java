package com.hollingsworth.arsnouveau.common.spell.incantation;

import com.hollingsworth.arsnouveau.api.spell.AbstractAugment;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.setup.config.ServerConfig;
import net.minecraft.resources.ResourceLocation;

import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * Grand spells go past the normal limits on spell length and augments. They can only be cast by speaking an
 * incantation, which gets longer the further the spell is past those limits.
 */
public final class GrandSpells {
    public static final int BASE_GLYPH_LIMIT = 10;

    /** Set while a spoken grand spell is being cast on this thread, which lifts the normal limits for it. */
    private static final ThreadLocal<Boolean> CHANTING = ThreadLocal.withInitial(() -> false);

    private GrandSpells() {
    }

    public static boolean isEnabled() {
        return ServerConfig.ENABLE_VOICE_CASTING.get() && ServerConfig.ENABLE_GRAND_SPELLS.get();
    }

    /** Glyphs a spell may have before it becomes a grand spell. */
    public static int normalGlyphLimit(int casterBonusSlots) {
        int configured = ServerConfig.INFINITE_SPELLS.get() ? ServerConfig.INF_SPELLS_LENGHT_MODIFIER.get() : 0;
        return BASE_GLYPH_LIMIT + configured + casterBonusSlots;
    }

    /** How many glyphs or augments a recipe is past the normal limits, or 0 if it is not a grand spell. */
    public static int excess(List<AbstractSpellPart> recipe, int casterBonusSlots) {
        if (!isEnabled()) {
            return 0;
        }
        int glyphs = 0;
        int overCap = 0;
        AbstractSpellPart action = null;
        Map<ResourceLocation, Integer> augments = new HashMap<>();
        for (AbstractSpellPart part : recipe) {
            if (part == null) {
                continue; // The spell book screen leaves gaps
            }
            glyphs++;
            if (!(part instanceof AbstractAugment)) {
                action = part;
                augments.clear();
            } else if (action != null) {
                int limit = action.getAugmentLimit(part.getRegistryName());
                if (augments.merge(part.getRegistryName(), 1, Integer::sum) > limit && limit > 0) {
                    overCap++;
                }
            }
        }
        if (!ServerConfig.ENFORCE_AUGMENT_CAP_ON_CAST.get()) {
            overCap = 0;
        }
        return Math.max(overCap, Math.max(0, glyphs - normalGlyphLimit(casterBonusSlots)));
    }

    public static boolean isGrand(List<AbstractSpellPart> recipe, int casterBonusSlots) {
        return excess(recipe, casterBonusSlots) > 0;
    }

    /** Words that must be spoken to cast this recipe, or 0 if it is not a grand spell. */
    public static int requiredWords(List<AbstractSpellPart> recipe, int casterBonusSlots) {
        int excess = excess(recipe, casterBonusSlots);
        return excess == 0 ? 0 : ServerConfig.GRAND_SPELL_BASE_WORDS.get() + excess * ServerConfig.GRAND_SPELL_WORDS_PER_GLYPH.get();
    }

    /** How long casting a grand spell exhausts its caster, for the result of {@link #excess}. */
    public static int exhaustionSeconds(int excess) {
        return excess * ServerConfig.GRAND_SPELL_EXHAUSTION.get();
    }

    public static boolean isChanting() {
        return CHANTING.get();
    }

    /** Runs a cast with the normal limits lifted. */
    public static void chant(Runnable cast) {
        CHANTING.set(true);
        try {
            cast.run();
        } finally {
            CHANTING.remove();
        }
    }
}
