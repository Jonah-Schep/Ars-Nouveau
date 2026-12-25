package com.hollingsworth.arsnouveau.gametest;

import com.hollingsworth.arsnouveau.ArsNouveau;
import com.hollingsworth.arsnouveau.api.registry.SpellCasterRegistry;
import com.hollingsworth.arsnouveau.api.spell.AbstractCaster;
import com.hollingsworth.arsnouveau.api.spell.AbstractSpellPart;
import com.hollingsworth.arsnouveau.api.spell.Spell;
import com.hollingsworth.arsnouveau.api.util.ManaUtil;
import com.hollingsworth.arsnouveau.common.network.PacketQuickCast;
import com.hollingsworth.arsnouveau.common.network.PacketSpeakIncantation;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAmplify;
import com.hollingsworth.arsnouveau.common.spell.effect.EffectHeal;
import com.hollingsworth.arsnouveau.common.spell.incantation.GrandExhaustion;
import com.hollingsworth.arsnouveau.common.spell.incantation.IncantationComposer;
import com.hollingsworth.arsnouveau.common.spell.incantation.RhymeStyle;
import com.hollingsworth.arsnouveau.common.spell.method.MethodSelf;
import com.hollingsworth.arsnouveau.setup.registry.CapabilityRegistry;
import com.hollingsworth.arsnouveau.setup.registry.ItemsRegistry;
import com.hollingsworth.arsnouveau.setup.registry.ModPotions;
import com.mojang.authlib.GameProfile;
import io.netty.buffer.Unpooled;
import net.minecraft.core.BlockPos;
import net.minecraft.gametest.framework.GameTest;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.neoforged.neoforge.common.EffectCures;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.gametest.GameTestHolder;
import net.neoforged.neoforge.gametest.PrefixGameTestTemplate;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

@GameTestHolder(ArsNouveau.MODID)
@PrefixGameTestTemplate(false)
public class GrandSpellTests {
    /** 100 glyphs, which is 90 past the normal limit. */
    private static final int LARGEST_AMPLIFIES = 98;

    @GameTest(template = "empty10")
    public static void grandSpellExhaustsItsCaster(GameTestHelper helper) {
        ServerPlayer player = playerWithSpell(helper, LARGEST_AMPLIFIES);
        helper.assertTrue(ManaUtil.getManaRegen(player) > 0, "Expected mana to regenerate before the cast");
        speak(player, incantation(player));

        MobEffectInstance effect = player.getEffect(ModPotions.GRAND_EXHAUSTION_EFFECT);
        helper.assertTrue(effect != null, "Expected a grand spell to exhaust its caster");
        helper.assertTrue(effect.getDuration() == 90 * 3 * 20, "Expected 270 seconds but got " + effect.getDuration() + " ticks");
        helper.assertTrue(effect.getAmplifier() == 2, "Expected the highest level");
        helper.assertTrue(ManaUtil.getManaRegen(player) == 0, "Expected no mana to regenerate while exhausted");
        helper.assertTrue(ManaUtil.getCurrentMana(player) == 0, "Expected the cast to take a full bar");

        player.removeEffectsCuredBy(EffectCures.MILK);
        helper.assertTrue(GrandExhaustion.isExhausted(player), "Expected milk not to cure exhaustion");

        fillMana(player);
        speak(player, incantation(player));
        helper.assertTrue(ManaUtil.getCurrentMana(player) > 0, "Expected a second grand spell to be refused");
        helper.succeed();
    }

    @GameTest(template = "empty10")
    public static void smallerGrandSpellExhaustsForLess(GameTestHelper helper) {
        ServerPlayer player = playerWithSpell(helper, 13);
        speak(player, incantation(player));
        MobEffectInstance effect = player.getEffect(ModPotions.GRAND_EXHAUSTION_EFFECT);
        helper.assertTrue(effect != null && effect.getDuration() < 90 * 3 * 20 / 4 && effect.getAmplifier() == 0, "Expected a short, weak exhaustion but got " + effect);
        helper.succeed();
    }

    @GameTest(template = "empty10")
    public static void failedAndNormalCastsDoNotExhaust(GameTestHelper helper) {
        ServerPlayer player = playerWithSpell(helper, LARGEST_AMPLIFIES);
        speak(player, "far too short");
        helper.assertFalse(GrandExhaustion.isExhausted(player), "Expected a short incantation not to exhaust");

        CapabilityRegistry.getMana(player).setMana(0);
        speak(player, incantation(player));
        helper.assertFalse(GrandExhaustion.isExhausted(player), "Expected a cast without mana not to exhaust");

        ServerPlayer normal = playerWithSpell(helper, 1);
        double before = ManaUtil.getCurrentMana(normal);
        new PacketQuickCast(0, 0, 0).onServerReceived(normal.server, normal);
        helper.assertTrue(ManaUtil.getCurrentMana(normal) < before, "Expected the normal spell to be cast");
        helper.assertFalse(GrandExhaustion.isExhausted(normal), "Expected a normal spell not to exhaust");
        helper.succeed();
    }

    private static ServerPlayer playerWithSpell(GameTestHelper helper, int amplifies) {
        ServerPlayer player = FakePlayerFactory.get(helper.getLevel(), new GameProfile(UUID.randomUUID(), "grand_caster"));
        player.moveTo(helper.absolutePos(new BlockPos(5, 2, 5)).getCenter());
        player.setGameMode(GameType.SURVIVAL);

        List<AbstractSpellPart> recipe = new ArrayList<>(List.of(MethodSelf.INSTANCE, EffectHeal.INSTANCE));
        for (int i = 0; i < amplifies; i++) {
            recipe.add(AugmentAmplify.INSTANCE);
        }
        ItemStack book = new ItemStack(ItemsRegistry.ARCHMAGE_SPELLBOOK.get());
        SpellCasterRegistry.from(book).setSpell(new Spell(recipe.toArray(AbstractSpellPart[]::new)), 0).saveToStack(book);
        player.setItemInHand(InteractionHand.MAIN_HAND, book);
        fillMana(player);
        return player;
    }

    private static void fillMana(ServerPlayer player) {
        var mana = CapabilityRegistry.getMana(player);
        mana.setMaxMana(ManaUtil.getMaxMana(player));
        mana.setMana(mana.getMaxMana());
    }

    private static String incantation(ServerPlayer player) {
        AbstractCaster<?> caster = SpellCasterRegistry.from(player.getMainHandItem());
        List<String> glyphs = caster.getSpell(0).unsafeList().stream().map(part -> part.getRegistryName().getPath()).toList();
        return IncantationComposer.compose(glyphs, "Test", 12 + 3 * 98, RhymeStyle.SOMETIMES, 0);
    }

    /** Built from bytes, as on a real server, because the other constructor needs a client. */
    private static void speak(ServerPlayer player, String transcript) {
        RegistryFriendlyByteBuf buffer = new RegistryFriendlyByteBuf(Unpooled.buffer(), player.registryAccess());
        new PacketQuickCast(0, 0, 0).toBytes(buffer);
        buffer.writeUtf(transcript);
        new PacketSpeakIncantation(buffer).onServerReceived(player.server, player);
    }
}
