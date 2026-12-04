package com.mechanical.capital;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Shapes the land on and inside the Capital's wall line to the plan's levels (CapitalPlan), right up to the wall: each
 * column stands at the ground {@link CapitalRing#ground} gives it (the city's base plus its level), and the river is dug
 * out and filled. Where a terrace stands over its neighbour (or over the river) its edge is a retaining wall of ashlar
 * under a coping; nowhere else, since the plan's levels are flat terraces.
 */
final class CapitalGround {
    static final int BED = 5;
    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int QUAY = PLAN.kinds.indexOf("quay");

    private final CapitalRing ring;
    private final BlockPos centre;

    CapitalGround(CapitalRing ring, BlockPos centre) {
        this.ring = ring;
        this.centre = centre;
    }

    /** Shapes chunk c of level (being generated, or loaded). */
    void shape(WorldGenLevel level, ChunkPos c) {
        int bx = c.getMinBlockX() - 1, bz = c.getMinBlockZ() - 1, base = ring.base();
        // the top block per column over the chunk and a one-block border; 0 left alone, 1 land, 2 water
        int[][] floor = new int[18][18];
        byte[][] what = new byte[18][18];
        boolean[][] quay = new boolean[18][18];
        for (int u = 0; u < 18; u++)
            for (int v = 0; v < 18; v++) {
                int lx = bx + u - centre.getX(), lz = bz + v - centre.getZ();
                int[] p = ring.planPoint(lx, lz);
                if (p == null) continue;
                floor[u][v] = ring.ground(lx, lz) - 1;
                what[u][v] = (byte) (CapitalRing.planWet(p) ? 2 : 1);
                quay[u][v] = PLAN.kind(p[0], p[1]) == QUAY;
            }
        BlockState ashlar = CapitalBlocks.ASHLAR.get().defaultBlockState(), coping = CapitalBlocks.COPING.get().defaultBlockState();
        BlockState dirt = Blocks.DIRT.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // a chunk being generated keeps only its _WG heightmaps up to date as blocks change, a loaded one the others
        boolean live = level.getChunk(c.x(), c.z()) instanceof LevelChunk;
        Heightmap.Types floorMap = live ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG, skyMap = live ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG;
        for (int u = 1; u < 17; u++)
            for (int v = 1; v < 17; v++) {
                if (what[u][v] == 0) continue;
                int X = bx + u, Z = bz + v, s = floor[u][v];
                boolean wet = what[u][v] == 2;
                // the lowest shaped neighbour across a side: a terrace's foot or the river's bed (the wall stands at the line)
                int low = s;
                if (!wet) for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}})
                    if (what[u + d[0]][v + d[1]] != 0) low = Math.min(low, floor[u + d[0]][v + d[1]]);
                boolean edge = low < s;
                int top = level.getHeight(floorMap, X, Z) - 1, sky = level.getHeight(skyMap, X, Z) - 1;
                for (int y = sky; y > s; y--) if (!level.getBlockState(p.set(X, y, Z)).isAir()) level.setBlock(p, air, Block.UPDATE_CLIENTS);
                // filled up from the old top, or three under a cut so no cave opens beneath it
                for (int y = Math.min(top + 1, s - 3); y < s; y++) level.setBlock(p.set(X, y, Z), dirt, Block.UPDATE_CLIENTS);
                BlockState cap = wet ? Blocks.GRAVEL.defaultBlockState() : edge ? coping : quay[u][v] ? ashlar : Blocks.GRASS_BLOCK.defaultBlockState();
                level.setBlock(p.set(X, s, Z), cap, Block.UPDATE_CLIENTS);
                if (edge) for (int y = low + 1; y < s; y++) level.setBlock(p.set(X, y, Z), ashlar, Block.UPDATE_CLIENTS);
                if (wet) for (int y = s + 1; y < base; y++) level.setBlock(p.set(X, y, Z), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
    }
}
