package com.mechanical.capital;

import java.util.Random;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * A timber pier for the Capital's harbour (docs/capital-plan.md), in its own frame: t out from the quay's face (0 the first
 * block over the water) to the head (len - 1), c across, y up from the water (0 the first block over it). States face as for
 * a pier running out east.
 * <p>
 * Seven wide, widening to a T-head eleven wide over its last eight blocks. The deck stands a block clear of the water on
 * piles: a pair at each edge every four blocks and one down the middle, carried up a block through the deck as bollards,
 * capped by a cross beam and joined along each edge by a stringer and a brace. Its boards run across, a darker row over
 * each cap; lamp posts every twelve blocks on alternate sides; a stair up to a raised quay at the root; coils of rope,
 * barrels and crates on the head.
 */
final class CapitalPier {
    /** Where the blocks go (gang: unused here, kept for the frame's other builders). */
    interface Out {
        void put(int t, int c, int y, BlockState s, boolean gang);
    }

    /** Length out from the quay, the quay's height over the water (its top block), seed. */
    record Spec(int len, int quay, long seed) {}

    /** The deck's height over the water and the half widths of the pier and its head. */
    static final int DECK = 1, HALF = 3, HEAD_HALF = 5, HEAD = 8;

    private final Spec k;
    private final Out out;
    private final Random r;

    private CapitalPier(Spec k, Out out) {
        this.k = k;
        this.out = out;
        r = new Random(k.seed());
    }

    static void build(Spec k, Out out) {
        new CapitalPier(k, out).build();
    }

    /** The half width at t: the head's over its last HEAD blocks. */
    static int half(int t, int len) {
        return t >= len - HEAD ? HEAD_HALF : HALF;
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private void put(int t, int c, int y, BlockState s) {
        out.put(t, c, y, s, false);
    }

    private void build() {
        int len = k.len();
        BlockState board = s(Blocks.SPRUCE_PLANKS), dark = s(Blocks.DARK_OAK_PLANKS), pile = s(Blocks.SPRUCE_LOG);
        BlockState stringer = s(Blocks.STRIPPED_SPRUCE_LOG).setValue(BlockStateProperties.AXIS, Direction.Axis.X);
        BlockState cap = s(Blocks.STRIPPED_SPRUCE_LOG).setValue(BlockStateProperties.AXIS, Direction.Axis.Z);
        int steps = Math.max(0, k.quay() - DECK); // the stair's blocks: the top flush with the quay
        for (int t = 0; t < len; t++) {
            int w = half(t, len);
            boolean row = t % 4 == 2, head = t >= len - HEAD;
            int lift = Math.max(0, steps - t); // over the deck, at the root's stair
            for (int c = -w; c <= w; c++) {
                boolean edge = Math.abs(c) == w;
                boolean post = row && (edge || c == 0) || head && (t == len - 1 || t == len - HEAD) && (edge || Math.abs(c) == HALF);
                if (post) {
                    for (int y = -CapitalGround.BED; y <= DECK + lift + (edge ? 1 : 0); y++) put(t, c, y, pile);
                    continue;
                }
                if (row) put(t, c, DECK - 1, cap);
                else if (edge) put(t, c, DECK - 1, s(Blocks.DARK_OAK_FENCE)); // the brace between piles along the edge
                if (lift > 0) { // the stair: steps between stringers, planked in under them
                    for (int y = DECK; y < DECK + lift; y++) put(t, c, y, board);
                    put(t, c, DECK + lift, edge ? stringer : t == 0 ? board
                            : s(Blocks.SPRUCE_STAIRS).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
                    continue;
                }
                put(t, c, DECK, edge ? stringer : row ? dark : board);
            }
        }
        // the head's ends: a stringer across
        for (int c = -HEAD_HALF; c <= HEAD_HALF; c++)
            for (int t : new int[] {len - 1, len - HEAD})
                if (!(Math.abs(c) == HEAD_HALF || Math.abs(c) == HALF)) put(t, c, DECK, s(Blocks.STRIPPED_SPRUCE_LOG).setValue(BlockStateProperties.AXIS, Direction.Axis.Z));
        // lamp posts on the edge piles every twelve, alternate sides, and at the head's corners
        for (int t = 10; t < len - HEAD; t += 12) lamp(t, (t / 12) % 2 == 0 ? HALF : -HALF);
        for (int c : new int[] {-HEAD_HALF, HEAD_HALF}) lamp(len - 1, c);
        // on the head: rope coils, barrels and a crate stack, clear of the middle
        for (int t = len - HEAD + 1; t < len - 1; t++)
            for (int c = -HEAD_HALF + 1; c <= HEAD_HALF - 1; c++) {
                if (Math.abs(c) <= 1 || r.nextInt(6) > 0) continue;
                double q = r.nextDouble();
                put(t, c, DECK + 1, q < 0.35 ? s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.UP)
                        : q < 0.6 ? s(Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.BROWN)) : q < 0.8 ? s(Blocks.SPRUCE_SLAB) : s(Blocks.SPRUCE_PLANKS));
            }
        // along the pier, now and then a coil of rope or a barrel by the edge
        for (int t = steps + 2; t < len - HEAD; t++)
            for (int c : new int[] {-HALF + 1, HALF - 1})
                if (r.nextInt(14) == 0) put(t, c, DECK + 1, r.nextBoolean() ? s(Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.BROWN)) : s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.UP));
        // a ladder down to the water off the head's end
        for (int y = -1; y <= DECK; y++) put(len, 0, y, s(Blocks.LADDER).setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        put(len - 1, 0, DECK, s(Blocks.SPRUCE_TRAPDOOR).setValue(BlockStateProperties.HALF, Half.TOP));
    }

    /** A lamp post on the edge pile at t, c (the pile is carried up a fence and a lantern over its bollard). */
    private void lamp(int t, int c) {
        int tt = t;
        while (tt % 4 != 2 && tt < k.len() - 1) tt++;
        if (Math.abs(c) == HEAD_HALF) tt = t;
        put(tt, c, DECK + 2, s(Blocks.DARK_OAK_FENCE));
        put(tt, c, DECK + 3, s(Blocks.DARK_OAK_FENCE));
        put(tt, c, DECK + 4, s(Blocks.LANTERN));
        put(tt, c, DECK + 1, s(Blocks.SPRUCE_LOG));
    }
}
