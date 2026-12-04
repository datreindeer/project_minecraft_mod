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
 * Shapes the land inside the Capital's wall to the plan's levels (CapitalPlan): each column stands at the city's base plus
 * its level, terraces meet in ashlar retaining walls, and the river is dug out and filled. Near the wall the land eases back
 * to the natural ground (from 20 to 50 blocks in), so the wall's footing is never bared or buried. The base is the river's
 * water line: the land along the wall, on average, less the common level's 6, so the town mostly stands where the land was.
 */
final class CapitalGround {
    static final int BLEND_FROM = 20, BLEND = 30, BED = 5;
    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int WATER = PLAN.kinds.indexOf("water"), PIER = PLAN.kinds.indexOf("pier"), BRIDGE = PLAN.kinds.indexOf("bridge"),
            QUAY = PLAN.kinds.indexOf("quay");

    private final CapitalRing ring;
    private final BlockPos centre;
    final int base;

    CapitalGround(CapitalRing ring, BlockPos centre, int base) {
        this.ring = ring;
        this.centre = centre;
        this.base = base;
    }

    private static double smooth(double t) {
        t = Math.max(0, Math.min(1, t));
        return t * t * (3 - 2 * t);
    }

    /** Shapes chunk c of level (being generated, or loaded). */
    void shape(WorldGenLevel level, ChunkPos c) {
        int bx = c.getMinBlockX() - 1, bz = c.getMinBlockZ() - 1;
        // the natural ground every four blocks over the chunk and a one-block border, between them interpolated
        int[][] nat = new int[6][6];
        for (int i = 0; i < 6; i++)
            for (int j = 0; j < 6; j++) nat[i][j] = ring.height(bx + i * 4, bz + j * 4, Heightmap.Types.OCEAN_FLOOR_WG);
        int[][] floor = new int[18][18];
        byte[][] what = new byte[18][18]; // 0 left alone, 1 land, 2 water
        for (int u = 0; u < 18; u++)
            for (int v = 0; v < 18; v++) {
                double fx = (u & 3) / 4.0, fz = (v & 3) / 4.0;
                int i = u >> 2, j = v >> 2;
                int n = (int) Math.round(nat[i][j] * (1 - fx) * (1 - fz) + nat[i + 1][j] * fx * (1 - fz) + nat[i][j + 1] * (1 - fx) * fz + nat[i + 1][j + 1] * fx * fz);
                int lx = bx + u - centre.getX(), lz = bz + v - centre.getZ(), lev = PLAN.level(lx, lz);
                // round a gate the land eases in from the gate's square (the gatehouse's own ground) as from the wall
                double in = lev < 0 ? -1 : Math.min(ring.inside(lx, lz), BLEND_FROM + ring.pastGates(lx, lz));
                floor[u][v] = n;
                if (in < BLEND_FROM || ring.nearWorks(lx, lz)) continue;
                int k = PLAN.kind(lx, lz);
                if ((k == WATER || k == PIER || k == BRIDGE) && in >= BLEND_FROM + BLEND) {
                    floor[u][v] = base - BED;
                    what[u][v] = 2;
                } else {
                    floor[u][v] = (int) Math.round(n + (base + lev - n) * smooth((in - BLEND_FROM) / BLEND));
                    what[u][v] = 1;
                }
            }
        BlockState ashlar = CapitalBlocks.ASHLAR.get().defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), air = Blocks.AIR.defaultBlockState();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        // a chunk being generated keeps only its _WG heightmaps up to date as blocks change, a loaded one the others
        boolean live = level.getChunk(c.x(), c.z()) instanceof LevelChunk;
        Heightmap.Types floorMap = live ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG, skyMap = live ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG;
        for (int u = 1; u < 17; u++)
            for (int v = 1; v < 17; v++) {
                if (what[u][v] == 0) continue;
                int X = bx + u, Z = bz + v, s = floor[u][v];
                boolean wet = what[u][v] == 2;
                int low = s;
                for (int du = -1; du <= 1; du++)
                    for (int dv = -1; dv <= 1; dv++) low = Math.min(low, floor[u + du][v + dv]);
                boolean edge = !wet && s - low >= 2;
                int top = level.getHeight(floorMap, X, Z) - 1, sky = level.getHeight(skyMap, X, Z) - 1;
                for (int y = sky; y > s; y--) if (!level.getBlockState(p.set(X, y, Z)).isAir()) level.setBlock(p, air, Block.UPDATE_CLIENTS);
                for (int y = Math.min(top + 1, s - 3); y < s; y++) level.setBlock(p.set(X, y, Z), dirt, Block.UPDATE_CLIENTS);
                BlockState cap = wet ? Blocks.GRAVEL.defaultBlockState() : edge || PLAN.kind(X - centre.getX(), Z - centre.getZ()) == QUAY
                        ? ashlar : Blocks.GRASS_BLOCK.defaultBlockState();
                level.setBlock(p.set(X, s, Z), cap, Block.UPDATE_CLIENTS);
                if (edge) for (int y = low + 1; y < s; y++) level.setBlock(p.set(X, y, Z), ashlar, Block.UPDATE_CLIENTS);
                if (wet) for (int y = s + 1; y < base; y++) level.setBlock(p.set(X, y, Z), Blocks.WATER.defaultBlockState(), Block.UPDATE_CLIENTS);
            }
    }
}
