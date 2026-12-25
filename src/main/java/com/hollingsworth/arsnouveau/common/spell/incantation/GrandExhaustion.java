package com.hollingsworth.arsnouveau.common.spell.incantation;

import com.hollingsworth.arsnouveau.ArsNouveau;
import com.hollingsworth.arsnouveau.api.event.ManaRegenCalcEvent;
import com.hollingsworth.arsnouveau.api.event.SpellCostCalcEvent;
import com.hollingsworth.arsnouveau.api.registry.SpellCasterRegistry;
import com.hollingsworth.arsnouveau.api.spell.AbstractCaster;
import com.hollingsworth.arsnouveau.setup.registry.ModPotions;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.StringUtil;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;

/**
 * Leaves players exhausted after a grand spell, for longer the further it is past the normal limits. Mana alone
 * cannot price these spells, as a cast can never take more than a full bar.
 */
@EventBusSubscriber(modid = ArsNouveau.MODID)
public final class GrandExhaustion {
    private static final int TICKS_PER_SECOND = 20;
    private static final int EXCESS_PER_LEVEL = 30;
    private static final int MAX_AMPLIFIER = 2;

    private GrandExhaustion() {
    }

    public static boolean isExhausted(LivingEntity entity) {
        return entity.hasEffect(ModPotions.GRAND_EXHAUSTION_EFFECT);
    }

    /** Tells an exhausted player how long they must wait. */
    public static Component waitMessage(LivingEntity entity) {
        MobEffectInstance effect = entity.getEffect(ModPotions.GRAND_EXHAUSTION_EFFECT);
        return Component.translatable("ars_nouveau.incantation.exhausted", formatSeconds(effect == null ? 0 : effect.getDuration() / TICKS_PER_SECOND));
    }

    public static String formatSeconds(int seconds) {
        return StringUtil.formatTickDuration(seconds * TICKS_PER_SECOND, TICKS_PER_SECOND);
    }

    /** The final cost is only worked out once a cast has succeeded, so failed casts do not exhaust anyone. */
    @SubscribeEvent
    public static void onManaSpent(SpellCostCalcEvent.Post event) {
        if (!GrandSpells.isChanting() || !(event.context.getUnwrappedCaster() instanceof ServerPlayer player) || player.isCreative() || isExhausted(player)) {
            return;
        }
        AbstractCaster<?> caster = SpellCasterRegistry.from(event.context.getCasterTool());
        int excess = GrandSpells.excess(event.context.getSpell().unsafeList(), caster == null ? 0 : caster.getBonusGlyphSlots());
        int seconds = GrandSpells.exhaustionSeconds(excess);
        if (seconds > 0) {
            int amplifier = Math.min(MAX_AMPLIFIER, excess / EXCESS_PER_LEVEL);
            player.addEffect(new MobEffectInstance(ModPotions.GRAND_EXHAUSTION_EFFECT, seconds * TICKS_PER_SECOND, amplifier, false, false, true));
        }
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    public static void onManaRegen(ManaRegenCalcEvent event) {
        if (isExhausted(event.getEntity())) {
            event.setRegen(0);
        }
    }
}
