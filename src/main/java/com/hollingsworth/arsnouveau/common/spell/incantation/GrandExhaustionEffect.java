package com.hollingsworth.arsnouveau.common.spell.incantation;

import com.hollingsworth.arsnouveau.ArsNouveau;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.neoforged.neoforge.common.EffectCure;
import org.jetbrains.annotations.NotNull;

import java.util.Set;

/**
 * What a grand spell costs its caster. Each level slows and weakens them more. {@link GrandExhaustion} also stops
 * their mana from returning. Nothing cures it but time, as milk or Dispel would otherwise make grand spells cheap.
 */
public class GrandExhaustionEffect extends MobEffect {
    private static final double PENALTY_PER_LEVEL = -0.1;

    public GrandExhaustionEffect() {
        super(MobEffectCategory.HARMFUL, 0x5B4A72);
        addAttributeModifier(Attributes.MOVEMENT_SPEED, ArsNouveau.prefix("grand_exhaustion_speed"), PENALTY_PER_LEVEL, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
        addAttributeModifier(Attributes.ATTACK_DAMAGE, ArsNouveau.prefix("grand_exhaustion_damage"), PENALTY_PER_LEVEL, AttributeModifier.Operation.ADD_MULTIPLIED_TOTAL);
    }

    @Override
    public void fillEffectCures(@NotNull Set<EffectCure> cures, @NotNull MobEffectInstance effectInstance) {
    }
}
