package com.mechanical.worldgen;

import com.mechanical.capital.CapitalFeature;
import com.mechanical.capital.CapitalRing;
import com.mechanical.worldgen.region.RegionCheck;
import com.mechanical.worldgen.region.RegionEngine;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.tags.BlockTags;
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
 * sea. The noise and the cave carvers never follow the engine's channel exactly, so each column is shaped here: a water
 * column gets the engine's bed and water up to the river's level (ground sticking up in it is cleared, holes under it
 * are filled), and low ground within {@link #BANK} blocks is raised to hold the water, so none ever stands as a wall in
 * the air. Where the level steps down, the exposed water is ticked so it runs over.
 */
final class RiverWater extends StoneAgeFeature {
    static final MapCodec<RiverWater> CODEC = MapCodec.unit(RiverWater::new);
    /** How far from the water low ground is raised: to the water's level beside it, a block lower each step out. */
    private static final int BANK = 3, N = 16 + 2 * BANK;

    @Override
    public MapCodec<RiverWater> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        RegionEngine engine = RegionEngine.of(RegionCheck.engineSeed(level.getSeed()));
        int x0 = origin.getX() & ~15, z0 = origin.getZ() & ~15;
        int[][] top = new int[N][N], bed = new int[N][N];
        boolean any = false;
        int[] w = new int[2];
        for (int i = 0; i < N; i++)
            for (int j = 0; j < N; j++) {
                boolean wet = engine.water(x0 + i - BANK, z0 + j - BANK, w);
                top[i][j] = wet ? w[0] : Integer.MIN_VALUE;
                bed[i][j] = w[1];
                any |= wet;
            }
        if (!any) return false;
        CapitalRing capital = CapitalFeature.ring(level);
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        BlockState water = Blocks.WATER.defaultBlockState();
        for (int dz = 0; dz < 16; dz++)
            for (int dx = 0; dx < 16; dx++) {
                int i = dx + BANK, j = dz + BANK, x = x0 + dx, z = z0 + dz;
                if (capital != null && capital.walled(x, z)) continue; // the Capital shapes its own land and river
                // the real ground: the top solid block
                int floor = level.getHeight(Heightmap.Types.OCEAN_FLOOR_WG, x, z) - 1;
                int t = top[i][j];
                if (t == Integer.MIN_VALUE) {
                    raiseBank(level, p.set(x, floor, z), bankHeight(top, i, j));
                    continue;
                }
                int b = bed[i][j];
                // a sound bed: no ravine, cave or hole under the water
                for (int y = Math.min(floor + 1, b - 2); y < b; y++) {
                    p.set(x, y, z);
                    if (!level.getBlockState(p).isSolid()) set(level, p, Blocks.STONE.defaultBlockState());
                }
                p.set(x, b, z);
                set(level, p, bedBlock(t, random));
                for (int y = b + 1; y <= Math.max(t, floor); y++) {
                    p.set(x, y, z);
                    set(level, p, y <= t ? water : Blocks.AIR.defaultBlockState());
                }
                // a lower stretch beside it: every exposed block runs over, as a rapid or a fall
                int low = t;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    int n = top[i + d.getStepX()][j + d.getStepZ()];
                    if (n != Integer.MIN_VALUE) low = Math.min(low, Math.max(n, b));
                }
                for (int y = low + 1; y <= t; y++) level.scheduleTick(new BlockPos(x, y, z), Fluids.WATER, 1);
            }
        return true;
    }

    /** The height the ground of a dry column must reach to hold the water near it, or MIN_VALUE. */
    private static int bankHeight(int[][] top, int i, int j) {
        int need = Integer.MIN_VALUE;
        for (int a = -BANK; a <= BANK; a++)
            for (int c = -BANK; c <= BANK; c++) {
                if (i + a < 0 || j + c < 0 || i + a >= N || j + c >= N || top[i + a][j + c] == Integer.MIN_VALUE) continue;
                need = Math.max(need, top[i + a][j + c] - Math.max(Math.abs(a), Math.abs(c)) + 1);
            }
        return need;
    }

    /** Makes a column solid up to {@code need} ({@code p} is its top block), keeping the same ground on top. */
    private void raiseBank(WorldGenLevel level, BlockPos.MutableBlockPos p, int need) {
        int floor = p.getY();
        if (need == Integer.MIN_VALUE || !level.getFluidState(p.atY(need)).isEmpty()) return; // no water near, or the sea holds it
        BlockState ground = level.getBlockState(p);
        boolean soil = ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND);
        BlockState surface = soil ? ground : Blocks.GRASS_BLOCK.defaultBlockState();
        BlockState under = surface.is(BlockTags.SAND) ? surface : Blocks.DIRT.defaultBlockState();
        if (soil && floor < need) set(level, p, under);
        // down to solid ground, and a few blocks at least: the top block may be an overhang with a hole under it
        for (int y = need; y > level.getMinY() && (y > need - 4 || !level.getBlockState(p.setY(y)).isSolid()); y--)
            if (!level.getBlockState(p.setY(y)).isSolid()) set(level, p, y == need ? surface : y > need - 4 ? under : Blocks.STONE.defaultBlockState());
    }

    private static BlockState bedBlock(int level, RandomSource random) {
        if (random.nextInt(10) == 0) return Blocks.CLAY.defaultBlockState();
        return level <= 66 ? Blocks.SAND.defaultBlockState() : Blocks.GRAVEL.defaultBlockState();
    }
}
