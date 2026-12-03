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
import net.minecraft.world.level.material.Fluids;

/**
 * Fills the region engine's rivers and lakes with water (docs/region-engine-plan.md section 3), once per chunk in the
 * lakes step: the noise leaves the channels carved but dry above sea level, because vanilla's aquifer only knows the
 * sea. Water goes from the bed up to the river's level; the bed gets sand, gravel or clay; air under the bed and at the
 * channel's sides below the water line (caves, 3D-noise holes) is closed with stone or dirt so nothing drains away.
 * Where a stretch steps down to the next, the edge water is ticked so it spills over as a fall.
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
        int[][] lvl = new int[18][18], bed = new int[18][18];
        boolean any = false;
        int[] w = new int[2];
        for (int dz = -1; dz <= 16; dz++)
            for (int dx = -1; dx <= 16; dx++) {
                boolean wet = engine.water(x0 + dx, z0 + dz, w);
                lvl[dx + 1][dz + 1] = wet ? w[0] : Integer.MIN_VALUE;
                bed[dx + 1][dz + 1] = wet ? w[1] : 0;
                any |= wet && dx >= 0 && dz >= 0 && dx < 16 && dz < 16;
            }
        if (!any) return false;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int dz = 0; dz < 16; dz++)
            for (int dx = 0; dx < 16; dx++) {
                int top = lvl[dx + 1][dz + 1];
                if (top == Integer.MIN_VALUE) continue;
                int b = bed[dx + 1][dz + 1], x = x0 + dx, z = z0 + dz;
                // a sound bed: no cave or hole right under the water
                for (int y = b - 2; y <= b; y++) {
                    p.set(x, y, z);
                    if (!level.getBlockState(p).isSolid()) set(level, p, Blocks.STONE.defaultBlockState());
                }
                p.set(x, b, z);
                set(level, p, bedBlock(top, random));
                for (int y = b + 1; y <= top; y++) {
                    p.set(x, y, z);
                    set(level, p, water);
                }
                // sides: a dry neighbour column must hold the water up to the line
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int nx = dx + 1 + d.getStepX(), nz = dz + 1 + d.getStepZ();
                    int nTop = lvl[nx][nz];
                    if (nTop == Integer.MIN_VALUE) {
                        // a bank, not a wall: raise the dry neighbour to the water line with its own ground, its surface
                        // block (grass, sand...) on top and the covered one turned to dirt below
                        int nx0 = x + d.getStepX(), nz0 = z + d.getStepZ(), ground = top;
                        while (ground > b) {
                            p.set(nx0, ground, nz0);
                            BlockState s = level.getBlockState(p);
                            if (s.isSolid() || s.getFluidState().is(Fluids.WATER)) break;
                            ground--;
                        }
                        if (ground >= top) continue;
                        p.set(nx0, ground, nz0);
                        BlockState surface = level.getBlockState(p);
                        if (!surface.isSolid() || surface.is(Blocks.STONE)) surface = Blocks.GRASS_BLOCK.defaultBlockState();
                        if (surface.is(Blocks.GRASS_BLOCK)) set(level, p, Blocks.DIRT.defaultBlockState());
                        for (int y = ground + 1; y <= top; y++) {
                            p.set(nx0, y, nz0);
                            set(level, p, y == top ? surface : Blocks.DIRT.defaultBlockState());
                        }
                    } else if (nTop < top) {
                        // the next stretch is lower: let this edge spill over as a fall or rapid
                        p.set(x, top, z);
                        level.scheduleTick(p.immutable(), Fluids.WATER, 1);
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
