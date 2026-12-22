package com.hollingsworth.arsnouveau.common.event.timed;

import com.hollingsworth.arsnouveau.api.event.ITimedEvent;
import com.hollingsworth.arsnouveau.api.ritual.RitualUtil;
import com.hollingsworth.arsnouveau.api.util.BlockUtil;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;
import net.minecraft.world.phys.AABB;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Turns the land into a burning swamp, one column at a time from the middle outward so that the server keeps running.
 * The middle is levelled, which keeps the pools from spilling, and the rim slopes back to the original ground.
 * Only loaded chunks are affected. Containers and unbreakable blocks are left in place.
 */
public class FierySwampEvent implements ITimedEvent {
    private static final long TICK_BUDGET_NANOS = 20_000_000;
    /** Columns per tick, so that a small swamp also visibly spreads. */
    private static final int MAX_COLUMNS_PER_TICK = 250;
    /** How far above the swamp hills and trees are cleared where there is no sky, such as in the Nether. */
    private static final int CAVE_HEIGHT = 12;
    private static final int SOIL_DEPTH = 4;
    private static final int POOL_DEPTH = 2;
    /** Share of the radius that is level. */
    private static final double LEVEL_PART = 0.75;
    /** Ground around the caster that never becomes a pool or catches fire. */
    private static final int SAFE_DISTANCE = 4;
    private static final int UPDATE_FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;

    private final ServerLevel level;
    private final LivingEntity caster;
    private final int centerX;
    private final int centerZ;
    private final int radius;
    private final int base;
    private final boolean openSky;
    private final RandomSource random;
    private final SimplexNoise pools;
    private final SimplexNoise liquids;
    private final SimplexNoise ground;
    private final List<BlockPos> columns = new ArrayList<>();
    private int next;

    public FierySwampEvent(ServerLevel level, LivingEntity caster, BlockPos center, int radius) {
        this.level = level;
        this.caster = caster;
        this.centerX = center.getX();
        this.centerZ = center.getZ();
        this.radius = radius;
        this.random = level.random;
        this.pools = new SimplexNoise(random);
        this.liquids = new SimplexNoise(random);
        this.ground = new SimplexNoise(random);

        int surface = typicalSurface(center);
        // A spell that lands far below the surface makes a swamp in the cave it hit
        this.openSky = !level.dimensionType().hasCeiling() && center.getY() > surface - 2 * CAVE_HEIGHT;
        this.base = openSky ? surface : center.getY();

        for (int x = -radius; x <= radius; x++) {
            for (int z = -radius; z <= radius; z++) {
                if (x * x + z * z <= radius * radius) {
                    columns.add(new BlockPos(centerX + x, base, centerZ + z));
                }
            }
        }
        columns.sort(Comparator.comparingDouble(this::distance));
    }

    private double distance(BlockPos pos) {
        return Math.sqrt(Mth.square(pos.getX() - centerX) + Mth.square(pos.getZ() - centerZ));
    }

    /** Median height of the land or water around the center, so that hitting a treetop or a hole makes no difference. */
    private int typicalSurface(BlockPos center) {
        List<Integer> heights = new ArrayList<>();
        int step = Math.max(1, radius / 4);
        for (int x = -2; x <= 2; x++) {
            for (int z = -2; z <= 2; z++) {
                BlockPos pos = center.offset(x * step, 0, z * step);
                if (level.isLoaded(pos)) {
                    int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, pos.getX(), pos.getZ()) - 1;
                    heights.add(findGround(pos.getX(), pos.getZ(), top, true));
                }
            }
        }
        heights.sort(null);
        return heights.isEmpty() ? center.getY() : heights.get(heights.size() / 2);
    }

    private int findGround(int x, int z, int top, boolean stopAtWater) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, top, z);
        while (pos.getY() > level.getMinBuildHeight()) {
            BlockState state = level.getBlockState(pos);
            if (!state.getFluidState().isEmpty()) {
                if (stopAtWater) {
                    break;
                }
            } else if (!state.is(BlockTags.LOGS) && !state.is(BlockTags.LEAVES) && state.blocksMotion()) {
                break;
            }
            pos.move(Direction.DOWN);
        }
        return pos.getY();
    }

    @Override
    public void tick(boolean serverSide) {
        if (next == 0) {
            level.playSound(null, new BlockPos(centerX, base, centerZ), SoundEvents.LAVA_AMBIENT, SoundSource.BLOCKS, 10, 0.5f);
            level.playSound(null, new BlockPos(centerX, base, centerZ), SoundEvents.FIRECHARGE_USE, SoundSource.BLOCKS, 10, 0.5f);
        }
        long deadline = System.nanoTime() + TICK_BUDGET_NANOS;
        BlockPos last = null;
        for (int i = 0; i < MAX_COLUMNS_PER_TICK && !isExpired() && System.nanoTime() < deadline; i++) {
            last = columns.get(next++);
            if (level.isLoaded(last)) {
                transform(last.getX(), last.getZ(), distance(last));
            }
            if (i % 25 == 0) {
                level.sendParticles(ParticleTypes.LAVA, last.getX(), base + 1.5, last.getZ(), 6, 1, 0.5, 1, 0);
                level.sendParticles(ParticleTypes.LARGE_SMOKE, last.getX(), base + 2, last.getZ(), 6, 1, 1, 1, 0.02);
            }
        }
        if (last != null) {
            liftBuriedEntities(distance(last));
        }
    }

    private void transform(int x, int z, double distance) {
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos(x, base, z);
        if (!BlockUtil.destroyRespectsClaim(caster, level, pos)) {
            return;
        }
        int ceiling = openSky ? level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) : base + CAVE_HEIGHT;
        int oldGround = findGround(x, z, ceiling, false);

        // 0 where the swamp is level, rising to 1 where the land is as it was. The noise makes the rim uneven.
        double rim = Mth.clamp((distance / radius - LEVEL_PART) / (1 - LEVEL_PART), 0, 1);
        double wobble = ground.getValue(x / 12.0, z / 12.0) * 0.2 * rim * (1 - rim) * 4;
        double slope = Mth.smoothstep(Mth.clamp(rim + wobble, 0, 1));
        double poolNoise = pools.getValue(x / 13.0, z / 13.0);
        int mound = poolNoise < -0.35 ? (int) ((-0.35 - poolNoise) * 5) : 0;
        int height = (int) Math.round(Mth.lerp(slope, base + mound, oldGround));

        clear(pos, x, z, height, oldGround, ceiling, slope);
        boolean safe = caster.distanceToSqr(x + 0.5, caster.getY(), z + 0.5) < SAFE_DISTANCE * SAFE_DISTANCE;
        // Every neighbor of a pool is at least as high as the pool, because no ground inside the level part is lower
        boolean pool = poolNoise > 0.15 && !safe && distance < Math.min(radius * LEVEL_PART, radius - 4) - 2;
        layGround(pos, x, z, height, oldGround, slope, pool, poolNoise);
        if (!pool && !safe && slope < 0.3) {
            decorate(new BlockPos(x, height, z), poolNoise);
        }
        if ((x & 3) == 0 && (z & 3) == 0) {
            RitualUtil.changeBiome(level, new BlockPos(x, height, z), Biomes.SWAMP);
        }
    }

    private void clear(BlockPos.MutableBlockPos pos, int x, int z, int height, int oldGround, int ceiling, double slope) {
        // Trees on the outer rim stay standing
        int top = slope > 0.6 ? oldGround : ceiling;
        for (int y = top; y > height; y--) {
            BlockState state = level.getBlockState(pos.set(x, y, z));
            boolean lakeAtRim = slope > 0 && !state.getFluidState().isEmpty();
            if (!state.isAir() && !lakeAtRim) {
                replace(pos, Blocks.AIR.defaultBlockState());
            }
        }
    }

    private void layGround(BlockPos.MutableBlockPos pos, int x, int z, int height, int oldGround, double slope, boolean pool, double poolNoise) {
        // Raised ground is filled in all the way down
        for (int y = Math.min(oldGround + 1, height - SOIL_DEPTH); y < height; y++) {
            if (y > height - SOIL_DEPTH && slope > 0 && y <= oldGround) {
                continue;
            }
            replace(pos.set(x, y, z), Blocks.MUD.defaultBlockState());
        }
        if (random.nextDouble() < slope) {
            if (height > oldGround) {
                replace(pos.set(x, height, z), Blocks.GRASS_BLOCK.defaultBlockState());
            }
            return;
        }
        if (!pool) {
            replace(pos.set(x, height, z), surface(x, z, poolNoise));
            return;
        }
        boolean lava = isLava(x, z);
        boolean bank = Math.abs(liquids.getValue(x / 30.0, z / 30.0) + 0.1) < 0.09;
        if (bank) {
            // Keeps lava and water apart
            replace(pos.set(x, height, z), Blocks.MAGMA_BLOCK.defaultBlockState());
            return;
        }
        int depth = poolNoise > 0.35 ? POOL_DEPTH : 1;
        for (int i = 0; i < depth; i++) {
            replace(pos.set(x, height - i, z), (lava ? Blocks.LAVA : Blocks.WATER).defaultBlockState());
        }
    }

    private boolean isLava(int x, int z) {
        return liquids.getValue(x / 30.0, z / 30.0) > -0.1;
    }

    private BlockState surface(int x, int z, double poolNoise) {
        double patch = ground.getValue(x / 7.0, z / 7.0);
        if (poolNoise > 0.05 && isLava(x, z) && random.nextInt(3) > 0) {
            return Blocks.MAGMA_BLOCK.defaultBlockState();
        }
        if (patch > 0.45) {
            return Blocks.NETHERRACK.defaultBlockState();
        }
        if (patch < -0.5) {
            return Blocks.SOUL_SOIL.defaultBlockState();
        }
        return switch (random.nextInt(8)) {
            case 0 -> Blocks.MUDDY_MANGROVE_ROOTS.defaultBlockState();
            case 1 -> Blocks.COARSE_DIRT.defaultBlockState();
            case 2 -> Blocks.PODZOL.defaultBlockState();
            default -> Blocks.MUD.defaultBlockState();
        };
    }

    private void decorate(BlockPos ground, double poolNoise) {
        BlockState soil = level.getBlockState(ground);
        BlockPos above = ground.above();
        if (random.nextInt(70) == 0 && poolNoise < 0.05) {
            growCharredTree(above);
        } else if (soil.is(Blocks.NETHERRACK) && random.nextInt(3) == 0) {
            replace(above, Blocks.FIRE.defaultBlockState());
        } else if (soil.is(Blocks.SOUL_SOIL) && random.nextInt(8) == 0) {
            replace(above, Blocks.SOUL_FIRE.defaultBlockState());
        } else if (soil.is(Blocks.PODZOL) || soil.is(Blocks.COARSE_DIRT)) {
            int plant = random.nextInt(6);
            if (plant == 0) {
                replace(above, Blocks.DEAD_BUSH.defaultBlockState());
            } else if (plant == 1 && soil.is(Blocks.PODZOL)) {
                replace(above, Blocks.RED_MUSHROOM.defaultBlockState());
            }
        }
    }

    /** A bare trunk of basalt, which cannot burn down, with embers still glowing in it. */
    private void growCharredTree(BlockPos bottom) {
        int trunk = 5 + random.nextInt(5);
        for (int i = 0; i < trunk; i++) {
            boolean ember = i > 0 && random.nextInt(6) == 0;
            place(bottom.above(i), ember ? Blocks.MAGMA_BLOCK : Blocks.BASALT);
        }
        for (Direction side : Direction.Plane.HORIZONTAL) {
            if (random.nextInt(3) == 0) {
                continue;
            }
            BlockState branch = Blocks.BASALT.defaultBlockState().setValue(RotatedPillarBlock.AXIS, side.getAxis());
            BlockPos joint = bottom.above(trunk - 1 - random.nextInt(3));
            int length = 1 + random.nextInt(3);
            for (int i = 1; i <= length; i++) {
                if (level.isLoaded(joint.relative(side, i))) {
                    replace(joint.relative(side, i), branch);
                }
            }
            BlockPos tip = joint.relative(side, length).above();
            if (level.isLoaded(tip)) {
                place(tip, random.nextInt(3) == 0 ? Blocks.SHROOMLIGHT : Blocks.BASALT);
            }
        }
    }

    private void place(BlockPos pos, Block block) {
        replace(pos, block.defaultBlockState());
    }

    private void replace(BlockPos pos, BlockState state) {
        if (level.isOutsideBuildHeight(pos)) {
            return;
        }
        BlockState old = level.getBlockState(pos);
        if (old.hasBlockEntity() || old.getDestroySpeed(level, pos) < 0) {
            return;
        }
        level.setBlock(pos, state, UPDATE_FLAGS);
    }

    /** Moves creatures out of ground that rose over them. */
    private void liftBuriedEntities(double finishedRadius) {
        AABB area = new AABB(centerX - radius, base - 3.0 * SOIL_DEPTH, centerZ - radius, centerX + radius, base + 3.0 * SOIL_DEPTH, centerZ + radius);
        for (LivingEntity entity : level.getEntitiesOfClass(LivingEntity.class, area, Entity::isInWall)) {
            if (distance(entity.blockPosition()) > finishedRadius + 1) {
                continue;
            }
            BlockPos.MutableBlockPos pos = entity.blockPosition().mutable();
            for (int i = 0; i < 6 * SOIL_DEPTH && !level.noCollision(entity, entity.getBoundingBox().move(0, pos.getY() - entity.getY(), 0)); i++) {
                pos.move(Direction.UP);
            }
            entity.teleportTo(entity.getX(), pos.getY(), entity.getZ());
        }
    }

    @Override
    public boolean isExpired() {
        return next >= columns.size();
    }
}
