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
 * {@link #Z0}..{@link #Z1}) a row of clipped lime trees every 11 blocks, a mast with the Capital's great banner every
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
            }
    }

    private interface Put {
        void at(int x, int y, int z, BlockState s);
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    /**
     * A clipped lime of the avenue: a straight trunk five high on a ring of moss, four short limbs hidden in a dense rounded crown
     * seven across and five high, its outline broken a little; each tree its own by its seed.
     */
    private static void tree(Put put, int x, int y, int z, long seed) {
        java.util.Random r = new java.util.Random(seed);
        int trunk = 5 + r.nextInt(2);
        for (int i = 0; i < trunk + 2; i++) put.at(x, y + i, z, s(Blocks.OAK_LOG));
        for (Direction d : Direction.Plane.HORIZONTAL) {
            put.at(x + d.getStepX(), y - 1, z + d.getStepZ(), s(Blocks.MOSS_BLOCK));
            put.at(x + d.getStepX(), y + trunk + 1, z + d.getStepZ(), s(Blocks.OAK_LOG).setValue(BlockStateProperties.AXIS, d.getAxis()));
        }
        BlockState leaf = s(Blocks.OAK_LEAVES).setValue(BlockStateProperties.PERSISTENT, true);
        int cy = y + trunk + 1;
        for (int dx = -3; dx <= 3; dx++)
            for (int dz = -3; dz <= 3; dz++)
                for (int dy = -2; dy <= 3; dy++) {
                    double e = dx * dx / 10.5 + dz * dz / 10.5 + (dy - 0.4) * (dy - 0.4) / 7.5;
                    if (e > 1 || e > 0.78 && r.nextInt(3) == 0) continue; // the clipped outline, a leaf missing here and there
                    if (dx == 0 && dz == 0 && dy <= 0) continue; // the trunk
                    put.at(x + dx, cy + dy, z + dz, leaf);
                }
        put.at(x, y - 1, z, s(Blocks.ROOTED_DIRT));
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
