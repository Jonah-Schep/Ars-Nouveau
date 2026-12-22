package com.hollingsworth.arsnouveau.common.event.timed;

import com.hollingsworth.arsnouveau.api.event.ITimedEvent;
import com.hollingsworth.arsnouveau.api.util.ANExplosion;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.event.EventHooks;

import java.util.List;

/**
 * An explosion too large to resolve in one tick. The crater grows outward one shell at a time, so the server keeps
 * running. Only loaded chunks are affected, and blocks are destroyed without dropping, as they could number in the
 * hundreds of thousands.
 */
public class GrandExplosionEvent implements ITimedEvent {
    /** Explosions stronger than this are handled here. Spells within the normal limits reach about 11. */
    public static final double MIN_INTENSITY = 20;
    private static final int BASE_RADIUS = 6;
    private static final double RADIUS_PER_INTENSITY = 0.4;
    private static final long TICK_BUDGET_NANOS = 20_000_000;
    /** Blocks at least this tough survive, such as obsidian. */
    private static final float RESISTANT = 1200;
    /** The outer part of the crater, where blocks are increasingly likely to be left behind. */
    private static final double ROUGH_EDGE = 0.85;
    private static final int UPDATE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private final ServerLevel level;
    private final ANExplosion explosion;
    private final BlockPos center;
    private final int radius;
    private int shell;

    /** @param explosion only used for its entity damage and for events, its radius must be {@link #craterRadius} */
    public GrandExplosionEvent(ServerLevel level, ANExplosion explosion, BlockPos center, int radius) {
        this.level = level;
        this.explosion = explosion;
        this.center = center;
        this.radius = radius;
    }

    public static int craterRadius(double intensity, int maxRadius) {
        return Math.min(maxRadius, (int) (BASE_RADIUS + intensity * RADIUS_PER_INTENSITY));
    }

    @Override
    public void tick(boolean serverSide) {
        if (shell == 0) {
            level.playSound(null, center, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 16, 0.5f);
        }
        long deadline = System.nanoTime() + TICK_BUDGET_NANOS;
        do {
            destroyShell(shell++);
        } while (!isExpired() && System.nanoTime() < deadline);

        for (int i = 0; i < 8; i++) {
            double x = center.getX() + level.random.nextGaussian() * shell / 2;
            double z = center.getZ() + level.random.nextGaussian() * shell / 2;
            level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, x, center.getY(), z, 1, 0, 0, 0, 0);
        }
    }

    /** Destroys the blocks whose distance from the center is at least {@code inner} and less than {@code inner + 1}. */
    private void destroyShell(int inner) {
        List<BlockPos> blocks = explosion.getToBlow();
        blocks.clear();
        int outer = inner + 1;
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        for (int x = -inner; x <= inner; x++) {
            for (int z = -inner; z <= inner; z++) {
                int flat = x * x + z * z;
                if (flat >= outer * outer || !level.isLoaded(pos.set(center.getX() + x, center.getY(), center.getZ() + z))) {
                    continue;
                }
                int highest = Mth.ceil(Math.sqrt(outer * outer - flat)) - 1;
                int lowest = flat >= inner * inner ? 0 : Mth.ceil(Math.sqrt(inner * inner - flat));
                for (int y = lowest; y <= highest; y++) {
                    collect(blocks, pos.setY(center.getY() + y));
                    if (y != 0) {
                        collect(blocks, pos.setY(center.getY() - y));
                    }
                }
            }
        }
        // Lets claim protection and similar mods remove blocks from the list
        EventHooks.onExplosionDetonate(level, explosion, List.of(), radius * 2);
        for (BlockPos block : blocks) {
            level.setBlock(block, Blocks.AIR.defaultBlockState(), UPDATE_FLAGS);
        }
        blocks.clear();
    }

    private void collect(List<BlockPos> blocks, BlockPos pos) {
        if (level.isOutsideBuildHeight(pos)) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir() || state.getDestroySpeed(level, pos) < 0 || state.getExplosionResistance(level, pos, explosion) >= RESISTANT) {
            return;
        }
        double edge = (double) shell / radius;
        if (edge > ROUGH_EDGE && level.random.nextDouble() < (edge - ROUGH_EDGE) / (1 - ROUGH_EDGE)) {
            return;
        }
        blocks.add(pos.immutable());
    }

    @Override
    public boolean isExpired() {
        return shell >= radius;
    }
}
