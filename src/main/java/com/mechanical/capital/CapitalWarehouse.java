package com.mechanical.capital;

import com.mechanical.capital.CapitalBlocks.TimberFrameBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.LevelAccessor;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The prototype harbour warehouse, built by hand block by block (not by the house generator's rules) to set the bar the
 * Capital's buildings must reach: a stone ground floor with an arched cart door, its leaves folded back; two jettied
 * timber-framed storeys (Timber Frame bays, Leaded Casements) on stone corbels; a column of loading doors up the gable
 * front, their leaves swung out; a hoist beam with chain and load under a steep layered roof of clay tiles; goods inside.
 * <p>
 * Local frame: x 0..12 across the gable front, which faces north (-z) at z 0 (ground floor), z -1 (the storeys) and z -2
 * (the gable); the house runs back to z 13. y 0 is the ground's first air block.
 */
public final class CapitalWarehouse {
    static final int W = 13, D = 14, GROUND = 5, STOREY = 4, EAVE = GROUND + 2 * STOREY; // 13: the roof's foot
    private final LevelAccessor level;
    private final BlockPos o;

    private CapitalWarehouse(LevelAccessor level, BlockPos origin) {
        this.level = level;
        this.o = origin;
    }

    /** Builds the warehouse with its north-west front corner at origin (on the ground's first air block). */
    public static void build(LevelAccessor level, BlockPos origin) {
        new CapitalWarehouse(level, origin).build();
    }

    private BlockPos at(int x, int y, int z) {
        return o.offset(x, y, z);
    }

    private void set(int x, int y, int z, BlockState s) {
        level.setBlock(at(x, y, z), s, Block.UPDATE_CLIENTS);
    }

    private BlockState get(int x, int y, int z) {
        return level.getBlockState(at(x, y, z));
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static BlockState stair(Block b, Direction back, boolean upsideDown) {
        return b.defaultBlockState().setValue(StairBlock.FACING, back).setValue(StairBlock.HALF, upsideDown ? Half.TOP : Half.BOTTOM);
    }

    private static BlockState leaf(Direction facing) {
        return Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(BlockStateProperties.OPEN, true).setValue(BlockStateProperties.HORIZONTAL_FACING, facing);
    }

    private BlockState ashlar(int x, int y, int z) {
        Block b = y == 0 ? CapitalBlocks.ASHLAR_MOSSY.get() : CapitalBlocks.ASHLAR_WEATHERED.get();
        return CapitalBlocks.AshlarBlock.at(b.defaultBlockState(), at(x, y, z));
    }

    private static BlockState beam(Direction.Axis a) {
        return CapitalBlocks.BEAM.get().defaultBlockState().setValue(BlockStateProperties.AXIS, a);
    }

    /** Mended patches: now and then a few blocks of umber tiles among the red, in blobs along the slope. */
    private static boolean mended(int x, int y, int z) {
        long h = (Math.floorDiv(z, 3) * 73856093L) ^ (Math.floorDiv(y, 2) * 19349663L) ^ ((x < W / 2 ? 0 : 1) * 83492791L);
        h = (h ^ (h >>> 13)) * 0x5bd1e995L;
        return Math.floorMod(h ^ (h >>> 15), 100) < 13;
    }

    private BlockState tile(int x, int y, int z) {
        return (mended(x, y, z) ? CapitalBlocks.UMBER_TILES : CapitalBlocks.RED_TILES).full().get().defaultBlockState();
    }

    private BlockState tileStair(int x, int y, int z, Direction up) {
        return stair((mended(x, y, z) ? CapitalBlocks.UMBER_TILES : CapitalBlocks.RED_TILES).stairs().get(), up, false);
    }

    private void build() {
        // clear the site and pave round it
        for (int x = -6; x <= W + 5; x++)
            for (int z = -9; z <= D + 4; z++) {
                for (int y = 0; y < 26; y++) set(x, y, z, s(Blocks.AIR));
                boolean edge = x < -3 || x > W + 2 || z > D + 1;
                set(x, -1, z, CapitalBlocks.paving(edge ? CapitalBlocks.Paving.COBBLE : CapitalBlocks.Paving.FLAG, (x * 7 + z * 3) % 5 == 0 ? 1 : 0, at(x, -1, z)));
            }
        groundFloor();
        floors();
        storeys();
        gables();
        roof();
        hoist();
        goods();
    }

    // ---------------------------------------------------------------- stone ground floor

    private void groundFloor() {
        for (int y = 0; y < GROUND; y++) {
            for (int x = 0; x < W; x++) {
                set(x, y, 0, ashlar(x, y, 0));
                set(x, y, D - 1, ashlar(x, y, D - 1));
            }
            for (int z = 0; z < D; z++) {
                set(0, y, z, ashlar(0, y, z));
                set(W - 1, y, z, ashlar(W - 1, y, z));
            }
        }
        // the cart door: x 4..8, 4 high, its head a flat arch of coping stairs either side of a coping keystone
        for (int x = 4; x <= 8; x++) for (int y = 0; y < 4; y++) set(x, y, 0, s(Blocks.AIR));
        set(4, 3, 0, stair(CapitalBlocks.COPING_STAIRS.get(), Direction.WEST, true));
        set(8, 3, 0, stair(CapitalBlocks.COPING_STAIRS.get(), Direction.EAST, true));
        for (int x = 5; x <= 7; x++) set(x, 4, 0, s(CapitalBlocks.COPING.get()));
        // its leaves folded back flat against the front, two blocks wide each
        for (int y = 0; y < 4; y++)
            for (int x : new int[] {2, 3, 9, 10}) set(x, y, -1, leaf(Direction.NORTH));
        // a stone sill step at the door
        for (int x = 4; x <= 8; x++) set(x, -1, 0, s(CapitalBlocks.COPING.get()));
        // barred slits low in the side walls, a coping sill under each
        for (int z : new int[] {3, 4, 9, 10}) {
            for (int side : new int[] {0, W - 1}) {
                set(side, 2, z, Blocks.IRON_BARS.defaultBlockState().setValue(BlockStateProperties.NORTH, z == 4 || z == 10).setValue(BlockStateProperties.SOUTH, z == 3 || z == 9));
                set(side, 3, z, Blocks.IRON_BARS.defaultBlockState().setValue(BlockStateProperties.NORTH, z == 4 || z == 10).setValue(BlockStateProperties.SOUTH, z == 3 || z == 9));
                set(side + (side == 0 ? -1 : 1), 1, z, CapitalBlocks.COPING_SLAB.get().defaultBlockState().setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP));
            }
        }
        // a small back door under a hood
        set(4, 0, D - 1, Blocks.SPRUCE_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        set(4, 1, D - 1, Blocks.SPRUCE_DOOR.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        for (int x = 3; x <= 5; x++) set(x, 2, D, stair(Blocks.SPRUCE_STAIRS, Direction.NORTH, false));
        // stone corbels carrying the jetty, under the posts
        for (int x : new int[] {0, 4, 8, 12})
            set(x, GROUND - 1, -1, CapitalBlocks.CORBEL.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, Direction.NORTH));
        // lanterns hung under the corner corbels
        set(0, GROUND - 2, -1, s(Blocks.LANTERN).setValue(BlockStateProperties.HANGING, true));
        set(W - 1, GROUND - 2, -1, s(Blocks.LANTERN).setValue(BlockStateProperties.HANGING, true));
    }

    private void floors() {
        for (int x = 1; x < W - 1; x++)
            for (int z = 0; z < D - 1; z++)
                for (int y : new int[] {-1, GROUND, GROUND + STOREY, EAVE}) {
                    if (y == -1 && z == 0) continue;
                    set(x, y, z, s(y < 0 ? Blocks.SPRUCE_PLANKS : Blocks.DARK_OAK_PLANKS));
                }
    }

    // ---------------------------------------------------------------- the jettied timber storeys

    /** A frame wall along x at depth z, x0..x1 posts (beams) at both ends, bays from x0 with pattern by bay index. */
    private void frameX(int z, int x0, int x1, int yb, int[] patterns, Direction out) {
        for (int x = x0; x <= x1; x++)
            for (int y = yb; y < yb + STOREY; y++) {
                if (x == x0 || x == x1) {
                    set(x, y, z, beam(Direction.Axis.Y));
                    continue;
                }
                int bay = Math.floorDiv(x - x0, 4), u = Math.floorMod(x - x0, 4), v = yb + STOREY - 1 - y;
                int p = patterns[Math.min(bay, patterns.length - 1)];
                if (p == 1 && (v == 1 || v == 2) && (u == 1 || u == 2)) set(x, y, z, casement(out, x - u + z + yb, v == 1));
                else set(x, y, z, TimberFrameBlock.of(p, u, v, Direction.Axis.X));
            }
    }

    private void frameZ(int x, int z0, int z1, int yb, int[] patterns, Direction out) {
        for (int z = z0; z <= z1; z++)
            for (int y = yb; y < yb + STOREY; y++) {
                if (z == z0 || z == z1) {
                    set(x, y, z, beam(Direction.Axis.Y));
                    continue;
                }
                int bay = Math.floorDiv(z - z0, 4), u = Math.floorMod(z - z0, 4), v = yb + STOREY - 1 - y;
                int p = patterns[Math.min(bay, patterns.length - 1)];
                if (p == 1 && (v == 1 || v == 2) && (u == 1 || u == 2)) set(x, y, z, casement(out, x - u + z + yb, v == 1));
                else set(x, y, z, TimberFrameBlock.of(p, u, v, Direction.Axis.Z));
            }
    }

    /** A casement half facing out; a window's two halves share the seed, so both are lit or neither. */
    private static BlockState casement(Direction out, int seed, boolean upper) {
        return (Math.floorMod(seed * 31, 7) < 2 ? CapitalBlocks.CASEMENT_LIT : CapitalBlocks.CASEMENT).get().defaultBlockState()
                .setValue(CapitalBlocks.Facing.FACING, out)
                .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    private void storeys() {
        for (int s = 0; s < 2; s++) {
            int yb = GROUND + s * STOREY;
            frameZ(0, -1, D - 1, yb, s == 0 ? new int[] {1, 0, 1, 2} : new int[] {2, 1, 0, 1}, Direction.WEST);
            frameZ(W - 1, -1, D - 1, yb, s == 0 ? new int[] {1, 2, 1, 0} : new int[] {0, 1, 2, 1}, Direction.EAST);
            frameX(D - 1, 0, W - 1, yb, new int[] {2, 1, 0}, Direction.SOUTH);
            // the front: a bay either side, posts at x 4 and 8, the loading doors between
            frameX(-1, 0, 4, yb, new int[] {s == 0 ? 2 : 1}, Direction.NORTH);
            frameX(-1, 8, W - 1, yb, new int[] {s == 0 ? 2 : 1}, Direction.NORTH);
            for (int x = 5; x <= 7; x++) {
                set(x, yb, -1, beam(Direction.Axis.X));                    // the sill
                set(x, yb + 3, -1, beam(Direction.Axis.X));                // the lintel
                set(x, yb + 1, -1, s(Blocks.AIR));
                set(x, yb + 2, -1, s(Blocks.AIR));
            }
            // the loading doors' leaves swung right out, square to the front
            for (int y = yb + 1; y <= yb + 2; y++) {
                set(5, y, -2, leaf(Direction.EAST));
                set(7, y, -2, leaf(Direction.WEST));
            }
        }
        // brackets under the side eaves at each post
        for (int z : new int[] {-1, 3, 7, 11, D - 1}) {
            set(-1, EAVE - 1, z, stair(Blocks.SPRUCE_STAIRS, Direction.EAST, true));
            set(W, EAVE - 1, z, stair(Blocks.SPRUCE_STAIRS, Direction.WEST, true));
        }
        // the gable jetty's brackets
        for (int x : new int[] {0, 2, 4, 8, 10, 12}) set(x, EAVE - 1, -2, stair(Blocks.SPRUCE_STAIRS, Direction.SOUTH, true));
    }

    // ---------------------------------------------------------------- gables and roof

    private void gables() {
        for (int k = 0; k <= 5; k++) {
            int y = EAVE + k;
            for (int x = k; x <= W - 1 - k; x++) {
                int u = Math.floorMod(x, 4), v = 3 - Math.floorMod(k, 4);
                set(x, y, -2, TimberFrameBlock.of(k < 4 ? 0 : 2, u, v, Direction.Axis.X));
                set(x, y, D - 1, TimberFrameBlock.of(2, u, v, Direction.Axis.X));
                if (k > 0) for (int z = -1; z < D - 1; z++) set(x, y, z, s(Blocks.AIR));
            }
        }
        for (int k = 2; k <= 3; k++) {
            set(6, EAVE + k, -2, casement(Direction.NORTH, 0, k == 3));
            set(6, EAVE + k, D - 1, casement(Direction.SOUTH, 3, k == 3));
        }
        // the gable's foot: a plate the width of the front
        for (int x = 0; x < W; x++) set(x, EAVE, -2, beam(Direction.Axis.X));
    }

    private void roof() {
        for (int z = -3; z <= D; z++) {
            for (int k = 0; k <= 6; k++) {
                int y = EAVE + k, l = k - 1, r = W - k;
                set(l, y, z, tileStair(l, y, z, Direction.EAST));
                set(r, y, z, tileStair(r, y, z, Direction.WEST));
                // stairs over full tiles: the roof's thickness shows at its ends and closes the walls' tops
                if (k > 0) {
                    set(l, y - 1, z, tile(l, y - 1, z));
                    set(r, y - 1, z, tile(r, y - 1, z));
                }
            }
            // the ridge: a tile with a slab cap
            set(6, EAVE + 6, z, tile(6, EAVE + 6, z));
            set(6, EAVE + 7, z, CapitalBlocks.RED_TILES.slab().get().defaultBlockState());
        }
    }

    private void hoist() {
        // the hoist beam out of the gable's peak, a chain down to a crate swinging in front of the upper doors
        for (int z = -6; z <= -2; z++) set(6, EAVE + 5, z, beam(Direction.Axis.Z));
        set(6, EAVE + 4, -6, stair(Blocks.SPRUCE_STAIRS, Direction.SOUTH, true)); // a strut under its end
        for (int y = EAVE + 4; y >= GROUND + STOREY + 2; y--) set(6, y, -5, s(Blocks.IRON_CHAIN));
        set(6, GROUND + STOREY + 1, -5, s(com.mechanical.village.StorageBarrel.BLOCK.get()));
    }

    private void goods() {
        // inside the cart door: barrels, stacked crates and hay, lit by a lantern hung from the joists
        int[][] stacks = {{2, 3}, {2, 4}, {3, 4}, {9, 3}, {10, 3}, {10, 4}, {2, 8}, {3, 8}, {9, 9}, {10, 9}, {10, 10}};
        for (int[] q : stacks) {
            set(q[0], 0, q[1], s(com.mechanical.village.StorageBarrel.BLOCK.get()));
            if ((q[0] + q[1]) % 2 == 0) set(q[0], 1, q[1], s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.NORTH));
        }
        set(9, 0, 6, s(Blocks.HAY_BLOCK));
        set(10, 0, 6, s(Blocks.HAY_BLOCK));
        set(10, 1, 6, s(Blocks.HAY_BLOCK));
        set(6, GROUND - 1, 4, s(Blocks.LANTERN).setValue(BlockStateProperties.HANGING, true));
        set(6, GROUND - 1, 9, s(Blocks.LANTERN).setValue(BlockStateProperties.HANGING, true));
        // up in the storeys, sacks and barrels behind the loading doors
        for (int s = 0; s < 2; s++) {
            int y = GROUND + s * STOREY + 1;
            set(5, y, 1, s(com.mechanical.village.StorageBarrel.BLOCK.get()));
            set(7, y, 2, s(Blocks.HAY_BLOCK));
            set(6, y + 2, 3, s(Blocks.LANTERN).setValue(BlockStateProperties.HANGING, true));
        }
        // on the quay in front: a stack of barrels, a crate of hay, a lantern post
        set(-3, 0, -3, s(com.mechanical.village.StorageBarrel.BLOCK.get()));
        set(-3, 1, -3, s(com.mechanical.village.StorageBarrel.BLOCK.get()));
        set(-2, 0, -3, s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.EAST));
        set(-3, 0, -4, s(Blocks.HAY_BLOCK));
        set(W + 1, 0, -4, s(com.mechanical.village.StorageBarrel.BLOCK.get()));
        set(W + 1, 0, -5, s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.NORTH));
    }
}
