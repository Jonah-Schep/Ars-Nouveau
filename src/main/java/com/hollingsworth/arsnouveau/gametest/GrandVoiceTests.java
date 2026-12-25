package com.hollingsworth.arsnouveau.gametest;

import com.hollingsworth.arsnouveau.ArsNouveau;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.spell.SpellContext;
import com.hollingsworth.arsnouveau.api.spell.SpellResolver;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.IWrappedCaster;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.LivingCaster;
import com.hollingsworth.arsnouveau.api.spell.wrapped_caster.PlayerCaster;
import com.hollingsworth.arsnouveau.api.util.ManaUtil;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectExplosion;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHeal;
import com.hollingsworth.arsnouveau.common.spell.incantation.GrandSpells;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.hollingsworth.arsnouveau.setup.config.ServerConfig;
import com.hollingsworth.arsnouveau.setup.registry.ItemsRegistry;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

@GameTestHolder(ArsNouveau.MODID)
@PrefixGameTestTemplate(false)
public class GrandVoiceTests {

    @GameTest(template = "empty10")
    public static void grandSpellsNeedVoiceUnlessTurnedOff(GameTestHelper helper) {
        Player player = helper.makeMockPlayer(GameType.SURVIVAL);
        IWrappedCaster asPlayer = new PlayerCaster(player);
        IWrappedCaster automatic = new LivingCaster(player);
        int limit = EffectExplosion.INSTANCE.getAugmentLimit(AugmentAmplify.INSTANCE.getRegistryName());
        Spell overAugmented = new Spell(MethodSelf.INSTANCE, EffectExplosion.INSTANCE).add(AugmentAmplify.INSTANCE, limit + 1);
        Spell tooLong = new Spell(MethodSelf.INSTANCE).add(EffectHeal.INSTANCE, 30);
        Spell normal = new Spell(MethodSelf.INSTANCE).add(EffectHeal.INSTANCE, 9);
        boolean original = ServerConfig.GRAND_SPELLS_REQUIRE_VOICE.get();
        try {
            run(helper, 0, "ars-grand-voice on");
            run(helper, 0, "ars-grand-voice off");
            helper.assertTrue(GrandSpells.isVoiceRequired(), "Expected the command to need operator permission");

            helper.assertFalse(canCast(helper, player, overAugmented, asPlayer), "Expected an over-augmented spell to need voice");
            helper.assertFalse(canCast(helper, player, tooLong, asPlayer), "Expected a long spell to need voice");
            int normalCost = resolver(helper, player, normal, asPlayer).getResolveCost();
            helper.assertTrue(normalCost > ManaUtil.getMaxMana(player), "Expected the normal spell to cost more than a full mana bar");

            run(helper, 2, "ars-grand-voice off");
            helper.assertFalse(GrandSpells.isVoiceRequired(), "Expected the command to turn the requirement off");
            helper.assertTrue(canCast(helper, player, overAugmented, asPlayer), "Expected an over-augmented spell to be castable without voice");
            helper.assertTrue(canCast(helper, player, tooLong, asPlayer), "Expected a long spell to be castable without voice");
            helper.assertFalse(canCast(helper, player, tooLong, automatic), "Expected automatic casters to still be refused");
            helper.assertTrue(resolver(helper, player, tooLong, asPlayer).getResolveCost() == ManaUtil.getMaxMana(player), "Expected a grand spell to cost at most a full mana bar");
            helper.assertTrue(resolver(helper, player, normal, asPlayer).getResolveCost() == normalCost, "Expected the cost of normal spells to stay the same");

            run(helper, 2, "ars-grand-voice on");
            helper.assertFalse(canCast(helper, player, tooLong, asPlayer), "Expected the command to turn the requirement back on");
            helper.succeed();
        } finally {
            ServerConfig.GRAND_SPELLS_REQUIRE_VOICE.set(original);
            ServerConfig.GRAND_SPELLS_REQUIRE_VOICE.save();
        }
    }

    private static void run(GameTestHelper helper, int permission, String command) {
        CommandSourceStack source = helper.getLevel().getServer().createCommandSourceStack().withPermission(permission);
        helper.getLevel().getServer().getCommands().performPrefixedCommand(source, command);
    }

    private static boolean canCast(GameTestHelper helper, Player player, Spell spell, IWrappedCaster caster) {
        return resolver(helper, player, spell, caster).canCast(player);
    }

    /** Skips the mana check, as the mock player has no mana. */
    private static SpellResolver resolver(GameTestHelper helper, Player player, Spell spell, IWrappedCaster caster) {
        ItemStack book = new ItemStack(ItemsRegistry.NOVICE_SPELLBOOK.get());
        return new SpellResolver(new SpellContext(helper.getLevel(), spell, player, caster, book)) {
            @Override
            protected boolean enoughMana(LivingEntity entity) {
                return true;
            }
        }.withSilent(true);
    }
}
