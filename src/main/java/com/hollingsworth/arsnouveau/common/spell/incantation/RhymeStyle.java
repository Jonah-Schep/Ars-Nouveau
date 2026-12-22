package com.hollingsworth.arsnouveau.common.spell.incantation;

import java.util.Locale;

/** How much of a generated incantation rhymes. */
public enum RhymeStyle {
    NEVER(0),
    SOMETIMES(0.4),
    OFTEN(1);

    /** Chance that a verse is a rhyming couplet, if there is a suitable one left. */
    final double coupletChance;

    RhymeStyle(double coupletChance) {
        this.coupletChance = coupletChance;
    }

    public String translationKey() {
        return "ars_nouveau.incantation.rhymes." + name().toLowerCase(Locale.ROOT);
    }
}
