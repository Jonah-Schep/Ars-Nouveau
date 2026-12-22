package com.hollingsworth.arsnouveau.common.spell.effect;

import com.hollingsworth.arsnouveau.api.event.EventQueue;
import com.hollingsworth.arsnouveau.api.spell.*;
import com.hollingsworth.arsnouveau.common.event.timed.FierySwampEvent;
import com.hollingsworth.arsnouveau.common.lib.GlyphLib;
import com.hollingsworth.arsnouveau.common.spell.augment.AugmentAOE;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.HitResult;
import net.neoforged.neoforge.common.ModConfigSpec;
import org.jetbrains.annotations.NotNull;

import java.util.Map;
import java.util.Set;

public class EffectFierySwamp extends AbstractEffect {
    public static EffectFierySwamp INSTANCE = new EffectFierySwamp();

    public ModConfigSpec.DoubleValue BASE_RADIUS;
    public ModConfigSpec.DoubleValue AOE_BONUS;
    public ModConfigSpec.IntValue MAX_RADIUS;

    private EffectFierySwamp() {
        super(GlyphLib.EffectFierySwampID, "Fiery Swamp");
    }

    @Override
    public void onResolve(HitResult rayTraceResult, Level world, @NotNull LivingEntity shooter, SpellStats spellStats, SpellContext spellContext, SpellResolver resolver) {
        if (!(world instanceof ServerLevel level)) {
            return;
        }
        int radius = (int) Math.min(MAX_RADIUS.get(), BASE_RADIUS.get() + AOE_BONUS.get() * spellStats.getAoeMultiplier());
        BlockPos center = BlockPos.containing(safelyGetHitPos(rayTraceResult));
        EventQueue.getServerInstance().addEvent(new FierySwampEvent(level, shooter, center, Math.max(1, radius)));
    }

    @Override
    public void buildConfig(ModConfigSpec.Builder builder) {
        super.buildConfig(builder);
        BASE_RADIUS = builder.comment("Radius of the swamp in blocks without augments").defineInRange("base_radius", 3.0, 1.0, 64.0);
        AOE_BONUS = builder.comment("Blocks added to the radius by each AOE").defineInRange("aoe_bonus", 1.25, 0.0, 16.0);
        MAX_RADIUS = builder.comment("Largest radius a swamp may have").defineInRange("max_radius", 64, 1, 128);
    }

    @Override
    public int getDefaultManaCost() {
        return 300;
    }

    @Override
    public SpellTier defaultTier() {
        return SpellTier.THREE;
    }

    @NotNull
    @Override
    public Set<AbstractAugment> getCompatibleAugments() {
        return augmentSetOf(AugmentAOE.INSTANCE);
    }

    @Override
    public void addAugmentDescriptions(Map<AbstractAugment, String> map) {
        super.addAugmentDescriptions(map);
        map.put(AugmentAOE.INSTANCE, "Increases the size of the swamp.");
    }

    @Override
    public String getBookDescription() {
        return "Permanently turns the land into a burning swamp of mud, lava and charred trees. AOE makes the swamp larger. Containers are left standing.";
    }

    @NotNull
    @Override
    public Set<SpellSchool> getSchools() {
        return setOf(SpellSchools.ELEMENTAL_FIRE, SpellSchools.ELEMENTAL_EARTH);
    }
}
