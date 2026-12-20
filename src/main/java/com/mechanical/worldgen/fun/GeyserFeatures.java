package com.mechanical.worldgen.fun;

import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SpeleothemBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;

/**
 * The Geyser Basin's set pieces, each in the middle of its chunk (so nothing reaches further than a feature may write).
 * {@code /place feature mechanical:geyser_hot_spring | geyser | sinter_terraces | sulfur_vents} by hand.
 */
enum GeyserFeatures implements Feature {
    /** A round hot pool: deep blue middle, green, yellow, then an orange and rust rim. */
    GEYSER_HOT_SPRING,
    /** A stepped sinter cone streaked with runoff, a Geyser Vent on top and sinter knobs round it. */
    GEYSER,
    /** Three stepped pools, one above the other, with coloured rims. */
    SINTER_TERRACES,
    /** A crust of Sulfur with spikes. */
    SULFUR_VENTS;

    private final MapCodec<GeyserFeatures> codec = MapCodec.unit(this);
    private static final int REACH = 13;

    @Override
    public MapCodec<GeyserFeatures> codec() {
        return codec;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        int cx = (origin.getX() & ~15) + 8, cz = (origin.getZ() & ~15) + 8;
        double radius = switch (this) {
            case GEYSER_HOT_SPRING -> 5 + random.nextInt(4);
            case GEYSER -> 6;
            case SINTER_TERRACES -> 9;
            case SULFUR_VENTS -> 4 + random.nextInt(2);
        };
        // the wobbly outline, as a normalised distance: inside < 1
        double p = random.nextDouble() * 7, q = random.nextDouble() * 7;
        double[][] d = new double[2 * REACH + 1][2 * REACH + 1];
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE;
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dz = -REACH; dz <= REACH; dz++) {
                double angle = Math.atan2(dz, dx);
                double at = Math.sqrt(dx * dx + dz * dz) / radius * (1 + 0.13 * Math.sin(3 * angle + p) + 0.07 * Math.sin(5 * angle + q));
                d[dx + REACH][dz + REACH] = at;
                if (at >= 1) continue;
                int top = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, cx + dx, cz + dz) - 1;
                // open natural ground only: no water, trees, buildings or an earlier set piece
                if (!ground(level.getBlockState(new BlockPos(cx + dx, top, cz + dz)))) return false;
                low = Math.min(low, top);
                high = Math.max(high, top);
            }
        }
        if (high - low > 3) return false;
        for (int dx = -REACH; dx <= REACH; dx++) {
            for (int dz = -REACH; dz <= REACH; dz++) {
                double at = d[dx + REACH][dz + REACH];
                if (at >= 1) continue;
                BlockPos base = new BlockPos(cx + dx, low, cz + dz);
                if (this == SULFUR_VENTS) sulfur(level, random, base, at);
                else column(level, random, base, d, dx, dz, at);
            }
        }
        if (this == GEYSER) {
            BlockPos vent = new BlockPos(cx, low + 5, cz);
            level.setBlock(vent, GeyserBasin.VENT.get().defaultBlockState(), 2);
            level.scheduleTick(vent, GeyserBasin.VENT.get(), 20 + random.nextInt(400));
            // old, dead spouts round the foot
            for (int i = 0; i < 5; i++) {
                double angle = random.nextDouble() * Math.PI * 2;
                BlockPos knob = new BlockPos(cx + (int) Math.round(Math.cos(angle) * 5), low + 1, cz + (int) Math.round(Math.sin(angle) * 5));
                for (int y = 0, n = 1 + random.nextInt(2); y < n; y++) level.setBlock(knob.above(y), GeyserBasin.SINTER.get().defaultBlockState(), 2);
            }
        }
        return true;
    }

    private static boolean ground(BlockState s) {
        return s.getFluidState().isEmpty() && (s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(BlockTags.BASE_STONE_OVERWORLD) || s.is(BlockTags.SAND)
                || s.is(Blocks.GRAVEL) || s.is(Blocks.SULFUR) || s.getBlock() instanceof GeyserBasin.SinterBlock);
    }

    /** How many blocks the sinter stands above the flat at this distance. */
    private int lift(double at) {
        return switch (this) {
            case GEYSER -> at < 0.22 ? 4 : at < 0.36 ? 3 : at < 0.52 ? 2 : at < 0.72 ? 1 : 0;
            case SINTER_TERRACES -> at < 0.35 ? 3 : at < 0.65 ? 2 : at < 1 ? 1 : 0;
            default -> 0;
        };
    }

    private void column(WorldGenLevel level, RandomSource random, BlockPos base, double[][] d, int dx, int dz, double at) {
        int lift = lift(at), depth = 0;
        Block top;
        switch (this) {
            case GEYSER_HOT_SPRING -> {
                depth = at < 0.25 ? 3 : at < 0.42 ? 2 : at < 0.6 ? 1 : 0;
                top = (at < 0.25 ? GeyserBasin.BLUE : at < 0.42 ? GeyserBasin.GREEN : at < 0.6 ? GeyserBasin.YELLOW
                        : at < 0.72 ? GeyserBasin.ORANGE : at < 0.86 ? GeyserBasin.RUST : GeyserBasin.SINTER).get();
            }
            case SINTER_TERRACES -> {
                // a cell with a lower neighbour is the basin's rim, everything inside it holds one block of water
                boolean rim = false;
                for (Direction side : Direction.Plane.HORIZONTAL) {
                    rim |= lift(d[dx + side.getStepX() + REACH][dz + side.getStepZ() + REACH]) < lift;
                }
                depth = rim ? 0 : 1;
                top = rim ? (lift == 3 ? GeyserBasin.YELLOW : lift == 2 ? GeyserBasin.ORANGE : GeyserBasin.RUST).get()
                        : (lift == 3 ? GeyserBasin.BLUE : lift == 2 ? GeyserBasin.GREEN : GeyserBasin.YELLOW).get();
            }
            default -> {
                // runoff stains the cone in streaks, wider and redder towards the foot
                boolean streak = Math.sin(5 * Math.atan2(dz, dx)) > 0.55;
                top = (lift >= 3 ? streak ? GeyserBasin.YELLOW : GeyserBasin.SINTER
                        : lift >= 1 ? streak ? GeyserBasin.ORANGE : lift == 2 ? GeyserBasin.SINTER : GeyserBasin.YELLOW
                        : streak ? GeyserBasin.RUST : random.nextBoolean() ? GeyserBasin.ORANGE : GeyserBasin.SINTER).get();
            }
        }
        int floor = lift - depth;
        for (int y = Math.min(floor, 0) - 1; y < floor; y++) level.setBlock(base.above(y), GeyserBasin.SINTER.get().defaultBlockState(), 2);
        level.setBlock(base.above(floor), top.defaultBlockState(), 2);
        for (int y = floor + 1; y <= lift; y++) level.setBlock(base.above(y), Blocks.WATER.defaultBlockState(), 2);
        clear(level, base.above(lift + 1));
    }

    private static void sulfur(WorldGenLevel level, RandomSource random, BlockPos base, double at) {
        BlockPos top = new BlockPos(base.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, base.getX(), base.getZ()) - 1, base.getZ());
        level.setBlock(top, (at < 0.75 ? Blocks.SULFUR : GeyserBasin.YELLOW.get()).defaultBlockState(), 2);
        clear(level, top.above());
        if (at < 0.55 && random.nextInt(3) == 0) {
            for (int i = 0, n = 1 + random.nextInt(at < 0.3 ? 3 : 1); i < n; i++) level.setBlock(top = top.above(), Blocks.SULFUR.defaultBlockState(), 2);
        }
        if (at < 0.75 && random.nextInt(3) == 0) {
            level.setBlock(top.above(), Blocks.SULFUR_SPIKE.defaultBlockState().setValue(SpeleothemBlock.TIP_DIRECTION, Direction.UP), 2);
        }
    }

    /** Cuts the soil and plants standing over a set piece. */
    private static void clear(WorldGenLevel level, BlockPos from) {
        for (int i = 0; i < 5; i++) {
            if (!level.getBlockState(from.above(i)).isAir()) level.setBlock(from.above(i), Blocks.AIR.defaultBlockState(), 2);
        }
    }
}
