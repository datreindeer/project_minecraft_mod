package com.mechanical.worldgen;

import com.mechanical.worldgen.region.RegionCheck;
import com.mechanical.worldgen.region.RegionEngine;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.Fluids;

/**
 * Fills the region engine's rivers and lakes with water (docs/region-engine-plan.md section 3), once per chunk in the
 * lakes step: the noise leaves the channels carved but dry above sea level, because vanilla's aquifer only knows the
 * sea. Water goes from the real ground up to the river's level, but never above the ground of a dry neighbour (no walls
 * are built: the land holds the water or it runs off); the bed gets sand, gravel or clay and caves right under it are
 * closed with stone. Where a stretch steps down to the next, the edge water is ticked so it spills over as a fall.
 */
final class RiverWater extends StoneAgeFeature {
    static final MapCodec<RiverWater> CODEC = MapCodec.unit(RiverWater::new);

    @Override
    public MapCodec<RiverWater> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        RegionEngine engine = RegionEngine.of(RegionCheck.engineSeed(level.getSeed()));
        int x0 = origin.getX() & ~15, z0 = origin.getZ() & ~15;
        int[][] lvl = new int[18][18], floor = new int[18][18], top = new int[18][18];
        boolean any = false;
        int[] w = new int[2];
        for (int dz = -1; dz <= 16; dz++)
            for (int dx = -1; dx <= 16; dx++) {
                boolean wet = engine.water(x0 + dx, z0 + dz, w);
                lvl[dx + 1][dz + 1] = wet ? w[0] : Integer.MIN_VALUE;
                // the real ground (the noise is never quite the engine's height): the top solid block
                floor[dx + 1][dz + 1] = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x0 + dx, z0 + dz) - 1;
                any |= wet && dx >= 0 && dz >= 0 && dx < 16 && dz < 16;
            }
        if (!any) return false;
        // no walls: a column's water stops at the lowest real ground of its dry neighbours, so the land always holds it
        // (by a hole it runs down into it instead)
        for (int i = 0; i < 18; i++)
            for (int j = 0; j < 18; j++) {
                int t = lvl[i][j];
                if (t != Integer.MIN_VALUE)
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        int ni = i + d.getStepX(), nj = j + d.getStepZ();
                        if (ni >= 0 && nj >= 0 && ni < 18 && nj < 18 && lvl[ni][nj] == Integer.MIN_VALUE) t = Math.min(t, floor[ni][nj]);
                    }
                top[i][j] = t;
            }
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int dz = 0; dz < 16; dz++)
            for (int dx = 0; dx < 16; dx++) {
                int t = top[dx + 1][dz + 1], b = floor[dx + 1][dz + 1], x = x0 + dx, z = z0 + dz;
                if (t == Integer.MIN_VALUE || t <= b) continue;
                // a sound bed: no cave or hole right under the water
                for (int y = b - 2; y < b; y++) {
                    p.set(x, y, z);
                    if (!level.getBlockState(p).isSolid()) set(level, p, Blocks.STONE.defaultBlockState());
                }
                p.set(x, b, z);
                set(level, p, bedBlock(t, random));
                for (int y = b + 1; y <= t; y++) {
                    p.set(x, y, z);
                    set(level, p, water);
                }
                // a lower neighbour (the next stretch, or a column whose banks hold less): spill over as a fall or rapid
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int ni = dx + 1 + d.getStepX(), nj = dz + 1 + d.getStepZ();
                    if (lvl[ni][nj] != Integer.MIN_VALUE && Math.max(top[ni][nj], floor[ni][nj]) < t) {
                        p.set(x, t, z);
                        level.scheduleTick(p.immutable(), Fluids.WATER, 1);
                        break;
                    }
                }
            }
        return true;
    }

    private static BlockState bedBlock(int level, RandomSource random) {
        if (random.nextInt(10) == 0) return Blocks.CLAY.defaultBlockState();
        return level <= 66 ? Blocks.SAND.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
    }
}
