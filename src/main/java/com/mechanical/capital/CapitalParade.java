package com.mechanical.capital;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * The parade street's avenues (docs/capital-plan.md): in each of its two green strips (plan x {@link #STRIPS}, z
 * {@link #Z0}..{@link #Z1}) a row of lime trees in raised beds every 11 blocks, benches by the lamps, a mast with the Capital's great banner every
 * fourth place (where the drawing has its banners), a lamp post half way between. Each writes only its chunk's blocks;
 * nothing stands where the strip is not level green (a crossing street, the terrace's stair).
 */
final class CapitalParade {
    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int GREEN = PLAN.kinds.indexOf("green");
    /** The strips' middles (plan x) and the parade's reach (plan z), as gen_capital_map.py draws them. */
    static final int[] STRIPS = {-203, -177};
    static final int Z0 = -218, Z1 = -48, STEP = 11;

    private CapitalParade() {}

    /** Whether plan (x, z) lies on the parade street (walks, strips and carriageway): flat, no relief (CapitalGround). */
    static boolean in(int x, int z) {
        return x >= -215 && x <= -165 && z >= -232 && z <= -35;
    }

    /** The top block of the ground at plan (x, z): the plan's level (the parade lies flat). */
    private static int top(int base, int x, int z) {
        return base + PLAN.level(x, z);
    }

    /** Whether a thing r blocks round (x, z) stands on level green. */
    private static boolean clear(int base, int x, int z, int r) {
        int t = top(base, x, z);
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++)
                if (PLAN.kind(x + dx, z + dz) != GREEN || top(base, x + dx, z + dz) != t || CapitalWays.WAYS.at(x + dx, z + dz) != null) return false;
        return true;
    }

    static void shape(WorldGenLevel level, ChunkPos c, BlockPos centre, int base) {
        int px0 = c.getMinBlockX() - centre.getX(), pz0 = c.getMinBlockZ() - centre.getZ();
        if (px0 > STRIPS[1] + 8 || px0 + 15 < STRIPS[0] - 8 || pz0 > Z1 + 8 || pz0 + 15 < Z0 - 8) return;
        Put put = (x, y, z, s) -> {
            if (x < px0 || x > px0 + 15 || z < pz0 || z > pz0 + 15) return;
            level.setBlock(new BlockPos(centre.getX() + x, y, centre.getZ() + z), s, Block.UPDATE_CLIENTS);
        };
        for (int x : STRIPS)
            for (int j = 0; Z0 + j * STEP <= Z1; j++) {
                int z = Z0 + j * STEP;
                if (j % 4 == 0) {
                    if (clear(base, x, z, 1)) mast(put, x, top(base, x, z) + 1, z, x < -190 ? Direction.EAST : Direction.WEST);
                } else if (clear(base, x, z, 2)) tree(put, x, top(base, x, z) + 1, z, x * 31L + z);
                int zl = z + STEP / 2 + 1;
                if (zl <= Z1 && clear(base, x, zl, 0)) lamp(put, x, top(base, x, zl) + 1, zl);
                int road = x < -190 ? 1 : -1, xb = x + road * 3; // a bench on the road side by the lamp, its back to the strip
                if (j % 4 != 0 && zl + 2 <= Z1 && clear(base, xb, zl - 1, 0) && clear(base, xb, zl + 2, 0))
                    bench(put, xb, top(base, xb, zl) + 1, zl - 1, road > 0 ? Direction.WEST : Direction.EAST);
            }
    }

    private interface Put {
        void at(int x, int y, int z, BlockState s);
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    /**
     * A lime of the avenue in its raised bed: a kerb of dressed stone round five by five, a slab on each corner, the bed
     * filled to the kerb's top with earth, moss and flowers; the trunk six or seven high, three or four limbs of bark
     * climbing out of it into a crown of overlapping rounded clumps, dark leaves inside and lighter ones outside, its edge
     * broken; each tree its own by its seed.
     */
    private static void tree(Put put, int x, int y, int z, long seed) {
        java.util.Random r = new java.util.Random(seed);
        BlockState kerb = s(CapitalBlocks.NOBLE_DRESSED.get()), cap = s(CapitalBlocks.NOBLE_DRESSED_SLAB.get());
        Block[] soil = {Blocks.GRASS_BLOCK, Blocks.GRASS_BLOCK, Blocks.PODZOL, Blocks.ROOTED_DIRT, Blocks.MOSS_BLOCK};
        Block[] plants = {Blocks.ALLIUM, Blocks.AZURE_BLUET, Blocks.LILY_OF_THE_VALLEY, Blocks.OXEYE_DAISY, Blocks.FERN, Blocks.SHORT_GRASS, Blocks.BLUE_ORCHID};
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) {
                boolean edge = Math.abs(dx) == 2 || Math.abs(dz) == 2;
                if (edge) {
                    put.at(x + dx, y, z + dz, kerb);
                    if (Math.abs(dx) == 2 && Math.abs(dz) == 2) put.at(x + dx, y + 1, z + dz, cap);
                    continue;
                }
                put.at(x + dx, y - 1, z + dz, s(Blocks.DIRT));
                put.at(x + dx, y, z + dz, s(soil[r.nextInt(soil.length)]));
                if (dx == 0 && dz == 0) continue;
                if (r.nextInt(4) > 0) put.at(x + dx, y + 1, z + dz, s(plants[r.nextInt(plants.length)]));
            }
        put.at(x, y, z, s(Blocks.ROOTED_DIRT));
        int trunk = 6 + r.nextInt(2), top = y + trunk; // the trunk's highest block
        for (int yy = y + 1; yy <= top + 1; yy++) put.at(x, yy, z, s(Blocks.OAK_LOG));
        // the clumps: one over the trunk, three or four round it a little lower, each with a limb out to it
        int n = 3 + r.nextInt(2);
        double a0 = r.nextDouble() * Math.PI * 2;
        double[][] clumps = new double[n + 1][];
        clumps[0] = new double[] {x, top + 2.5, z, 2.7};
        for (int i = 1; i <= n; i++) {
            double a = a0 + i * Math.PI * 2 / n + (r.nextDouble() - 0.5) * 0.6, d = 2.0 + r.nextDouble() * 0.6;
            clumps[i] = new double[] {x + Math.cos(a) * d, top + 0.5 + r.nextInt(2), z + Math.sin(a) * d, 2.0 + r.nextDouble() * 0.5};
            for (double t = 0.2; t <= 0.85; t += 0.2) { // the limb: bark from the trunk up and out
                int bx = (int) Math.round(x + (clumps[i][0] - x) * t), bz = (int) Math.round(z + (clumps[i][2] - z) * t);
                int by = (int) Math.round(top - 1 + (clumps[i][1] - top + 1) * t);
                put.at(bx, by, bz, s(Blocks.OAK_WOOD));
            }
        }
        BlockState light = s(Blocks.OAK_LEAVES).setValue(BlockStateProperties.PERSISTENT, true);
        BlockState dark = s(Blocks.DARK_OAK_LEAVES).setValue(BlockStateProperties.PERSISTENT, true);
        for (int dx = -5; dx <= 5; dx++)
            for (int dz = -5; dz <= 5; dz++)
                for (int yy = top - 2; yy <= top + 6; yy++) {
                    double best = 9;
                    boolean inner = false;
                    for (double[] q : clumps) {
                        double e = Math.sqrt(Math.pow(x + dx - q[0], 2) + Math.pow((yy - q[1]) * 1.15, 2) + Math.pow(z + dz - q[2], 2)) / q[3];
                        if (e < best) best = e;
                        inner |= e < 0.55;
                    }
                    if (best > 1 || best > 0.82 && r.nextInt(3) == 0) continue;
                    if (dx == 0 && dz == 0 && yy <= top + 1) continue;
                    put.at(x + dx, yy, z + dz, inner || r.nextInt(5) == 0 ? dark : light);
                }
    }

    /** A bench facing the carriageway: two seats of spruce stairs, their back to the strip, trapdoor arms at the ends. */
    private static void bench(Put put, int x, int y, int z, Direction back) {
        for (int dz = 0; dz <= 1; dz++)
            put.at(x, y, z + dz, s(Blocks.SPRUCE_STAIRS).setValue(BlockStateProperties.HORIZONTAL_FACING, back));
        put.at(x, y, z - 1, s(Blocks.SPRUCE_TRAPDOOR).setValue(BlockStateProperties.OPEN, true).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        put.at(x, y, z + 2, s(Blocks.SPRUCE_TRAPDOOR).setValue(BlockStateProperties.OPEN, true).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.SOUTH));
    }

    /**
     * A banner mast: a column of dressed stone on a stepped base, a dark oak pole over it, and the Capital's great banner
     * hanging from its top on the road's side.
     */
    private static void mast(Put put, int x, int y, int z, Direction road) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) put.at(x + dx, y, z + dz, Math.abs(dx) + Math.abs(dz) == 2
                    ? s(CapitalBlocks.NOBLE_DRESSED_SLAB.get()) : s(CapitalBlocks.NOBLE_DRESSED.get()));
        put.at(x, y + 1, z, s(CapitalBlocks.NOBLE_DRESSED.get()));
        int h = 15;
        for (int i = 2; i < h; i++) put.at(x, y + i, z, s(Blocks.DARK_OAK_FENCE));
        put.at(x, y + h, z, s(Blocks.DARK_OAK_FENCE));
        put.at(x, y + h + 1, z, s(Blocks.DARK_OAK_BUTTON).setValue(BlockStateProperties.ATTACH_FACE, net.minecraft.world.level.block.state.properties.AttachFace.FLOOR)); // the finial
        // the banner's rod off the pole's top on the road side, the cloth (10 long) hanging clear of the base
        put.at(x + road.getStepX(), y + h - 1, z + road.getStepZ(), CapitalBlocks.BANNER.get().defaultBlockState().setValue(CapitalBlocks.BannerBlock.FACING, road));
    }

    /** A lamp post: dark oak post on a stone foot, a lantern hung from a short arm. */
    private static void lamp(Put put, int x, int y, int z) {
        put.at(x, y, z, s(Blocks.STONE_BRICK_WALL));
        for (int i = 1; i <= 3; i++) put.at(x, y + i, z, s(Blocks.DARK_OAK_FENCE));
        put.at(x, y + 4, z, s(Blocks.DARK_OAK_SLAB));
        put.at(x, y + 3, z + 1, s(Blocks.LANTERN).setValue(BlockStateProperties.HANGING, true));
        put.at(x, y + 4, z + 1, s(Blocks.DARK_OAK_SLAB).setValue(BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
    }
}
