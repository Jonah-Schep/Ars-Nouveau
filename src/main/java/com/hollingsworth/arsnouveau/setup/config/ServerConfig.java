package com.hollingsworth.arsnouveau.setup.config;

import net.neoforged.neoforge.common.ModConfigSpec;

import java.util.List;

public class ServerConfig {

    public static ModConfigSpec SERVER_CONFIG;
    public static ModConfigSpec.IntValue INIT_MAX_MANA;
    public static ModConfigSpec.IntValue INIT_MANA_REGEN;
    public static ModConfigSpec.IntValue GLYPH_MAX_BONUS;
    public static ModConfigSpec.IntValue TIER_MAX_BONUS;
    public static ModConfigSpec.IntValue TIER_REGEN_BONUS;
    public static ModConfigSpec.IntValue MANA_BOOST_BONUS;
    public static ModConfigSpec.IntValue MANA_REGEN_ENCHANT_BONUS;
    public static ModConfigSpec.IntValue REGEN_INTERVAL;
    public static ModConfigSpec.DoubleValue GLYPH_REGEN_BONUS;
    public static ModConfigSpec.BooleanValue ENFORCE_AUGMENT_CAP_ON_CAST;
    public static ModConfigSpec.BooleanValue ENFORCE_GLYPH_LIMIT_ON_CAST;
    public static ModConfigSpec.IntValue CODEX_COST_PER_GLYPH;
    public static ModConfigSpec.BooleanValue ENABLE_WARP_PORTALS;

    public static ModConfigSpec.BooleanValue INFINITE_SPELLS;
    public static ModConfigSpec.IntValue INF_SPELLS_LENGHT_MODIFIER;
    public static ModConfigSpec.IntValue LECTERN_LINK_RANGE;
    public static ModConfigSpec.IntValue DECOR_BLOSSOM_RANGE;
    public static ModConfigSpec.IntValue PLANARIUM_UPDATE_RATE;

    public static ModConfigSpec.BooleanValue ENABLE_VOICE_CASTING;
    public static ModConfigSpec.BooleanValue ALLOW_PLAYER_INCANTATIONS;
    public static ModConfigSpec.IntValue MIN_INCANTATION_LENGTH;
    public static ModConfigSpec.BooleanValue ENABLE_GRAND_SPELLS;
    public static ModConfigSpec.IntValue GRAND_SPELL_MAX_GLYPHS;
    public static ModConfigSpec.IntValue GRAND_SPELL_BASE_WORDS;
    public static ModConfigSpec.IntValue GRAND_SPELL_WORDS_PER_GLYPH;
    public static ModConfigSpec.IntValue GRAND_SPELL_EXHAUSTION;
    public static ModConfigSpec.IntValue GRAND_EXPLOSION_MAX_RADIUS;
    public static ModConfigSpec.ConfigValue<List<? extends String>> SERVER_INCANTATIONS;
    public static ModConfigSpec.ConfigValue<List<? extends String>> BLOCKED_INCANTATIONS;

    static {
        ModConfigSpec.Builder SERVER_BUILDER = new ModConfigSpec.Builder();
        SERVER_BUILDER.comment("Blocks").push("blocks");
        LECTERN_LINK_RANGE = SERVER_BUILDER.comment("Maximum storage lectern linking range").defineInRange("lecternLinkRange", 30, 1, Integer.MAX_VALUE);
        DECOR_BLOSSOM_RANGE = SERVER_BUILDER.comment("Maximum range of the decor blossom").defineInRange("decorBlossomRange", 30, 1, Integer.MAX_VALUE);
        SERVER_BUILDER.pop();

        SERVER_BUILDER.comment("Mana").push("mana");
        INIT_MANA_REGEN = SERVER_BUILDER.comment("Base mana regen in seconds").defineInRange("baseRegen", 5, 0, Integer.MAX_VALUE);
        INIT_MAX_MANA = SERVER_BUILDER.comment("Base max mana").defineInRange("baseMax", 100, 0, Integer.MAX_VALUE);
        REGEN_INTERVAL = SERVER_BUILDER.comment("How often max and regen will be calculated, in ticks. NOTE: Having the base mana regen AT LEAST this value is recommended.")
                .defineInRange("updateInterval", 5, 1, 20);
        GLYPH_MAX_BONUS = SERVER_BUILDER.comment("Max mana bonus per glyph").defineInRange("glyphmax", 15, 0, Integer.MAX_VALUE);
        TIER_MAX_BONUS = SERVER_BUILDER.comment("Max mana bonus for tier of book").defineInRange("tierMax", 50, 0, Integer.MAX_VALUE);
        TIER_REGEN_BONUS = SERVER_BUILDER.comment("Mana regen bonus for tier of book").defineInRange("tierRegen", 1, 0, Integer.MAX_VALUE);
        MANA_BOOST_BONUS = SERVER_BUILDER.comment("Mana Boost value per level").defineInRange("manaBoost", 25, 0, Integer.MAX_VALUE);
        MANA_REGEN_ENCHANT_BONUS = SERVER_BUILDER.comment("(enchantment) Mana regen per second per level").defineInRange("manaRegenEnchantment", 2, 0, Integer.MAX_VALUE);
        GLYPH_REGEN_BONUS = SERVER_BUILDER.comment("Regen bonus per glyph").defineInRange("glyphRegen", 0.33, 0.0, Integer.MAX_VALUE);
        SERVER_BUILDER.pop();
        SERVER_BUILDER.push("spell_casting");
        ENFORCE_AUGMENT_CAP_ON_CAST = SERVER_BUILDER.comment("Enforce augment cap on casting? Turn this off if you are a pack maker and want to create more powerful items than players.")
                .define("enforceCapOnCast", true);
        ENFORCE_GLYPH_LIMIT_ON_CAST = SERVER_BUILDER.comment("Enforce glyph per spell limit on casting? Turn this off if you are a pack maker and want to create more powerful items than players.")
                .define("enforceGlyphLimitOnCast", true);
        SERVER_BUILDER.pop().push("item");
        CODEX_COST_PER_GLYPH = SERVER_BUILDER.comment("Cost per glyph in a codex").defineInRange("codexCost", 10, 0, Integer.MAX_VALUE);

        SERVER_BUILDER.pop().push("warp_portals");
        ENABLE_WARP_PORTALS = SERVER_BUILDER.comment("Enable warp portals?").define("enableWarpPortals", true);

        SERVER_BUILDER.pop().comment("Infinite Spells Mode").push("spell_length");
        INFINITE_SPELLS = SERVER_BUILDER.comment("If Enabled, the value below will be added to the base glyph limit for spellbooks.").define("infiniteSpells", false);
        INF_SPELLS_LENGHT_MODIFIER = SERVER_BUILDER.comment("Only used if infinite spells is true, increases or decreases the spell length limit in spellbooks..").defineInRange("infiniteSpellLimit", 30, -9, 1000);
        SERVER_BUILDER.pop().push("planarium");
        PLANARIUM_UPDATE_RATE = SERVER_BUILDER.comment("The number of game ticks the planarium will batch notifying nearby players if the dimension was changed.").defineInRange("planariumUpdateRate", 5, 1, 200);
        SERVER_BUILDER.pop();

        SERVER_BUILDER.comment("Voice casting. Speech is recognized on each player's computer, so these rules are applied by the player's game.").push("incantations");
        ENABLE_VOICE_CASTING = SERVER_BUILDER.comment("Can players cast spells by speaking?").define("enableVoiceCasting", true);
        ALLOW_PLAYER_INCANTATIONS = SERVER_BUILDER.comment("Can players use spell names and their own phrases as incantations? If false, only the list below works.")
                .define("allowPlayerIncantations", true);
        MIN_INCANTATION_LENGTH = SERVER_BUILDER.comment("Fewest letters a player's incantation may have.").defineInRange("minimumLength", 3, 1, 100);
        SERVER_INCANTATIONS = SERVER_BUILDER.comment("Incantations available to everyone, written as: phrase=spell name", "Each casts the spell with that name in the player's spell book.", "Example entry: By flame and fury=Fireball")
                .defineListAllowEmpty("incantations", List::of, () -> "phrase=spell name", entry -> entry instanceof String s && s.indexOf('=') > 0);
        BLOCKED_INCANTATIONS = SERVER_BUILDER.comment("Phrases players may not use as incantations.")
                .defineListAllowEmpty("blocked", List::of, () -> "", entry -> entry instanceof String);
        ENABLE_GRAND_SPELLS = SERVER_BUILDER.comment("Can spells go past the normal glyph and augment limits? These grand spells can only be cast by speaking a long incantation.")
                .define("enableGrandSpells", true);
        GRAND_SPELL_MAX_GLYPHS = SERVER_BUILDER.comment("Most glyphs a grand spell may have.").defineInRange("grandSpellMaxGlyphs", 100, 10, 200);
        GRAND_SPELL_BASE_WORDS = SERVER_BUILDER.comment("Fewest words in the incantation of any grand spell.").defineInRange("grandSpellBaseWords", 12, 1, 200);
        GRAND_SPELL_WORDS_PER_GLYPH = SERVER_BUILDER.comment("Extra words for each glyph or augment past the normal limits.").defineInRange("grandSpellWordsPerGlyph", 3, 0, 20);
        GRAND_SPELL_EXHAUSTION = SERVER_BUILDER.comment("Seconds of Spell Exhaustion after casting a grand spell, for each glyph or augment past the normal limits.", "While exhausted, players regain no mana, are slower and weaker, and cannot cast another grand spell. Set to 0 to turn this off.")
                .defineInRange("grandSpellExhaustionPerGlyph", 3, 0, 60);
        GRAND_EXPLOSION_MAX_RADIUS = SERVER_BUILDER.comment("Largest crater a grand explosion may leave, as a radius in blocks.").defineInRange("grandExplosionMaxRadius", 64, 8, 128);
        SERVER_BUILDER.pop();

        SERVER_CONFIG = SERVER_BUILDER.build();
    }
}
