package com.mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * The date palm's one shape, for every palm: grown in worldgen and from a sapling ({@link TreeShapes.CurvedTrunkPlacer},
 * {@link TreeShapes.PalmFoliagePlacer}) and set by the towns (village.TownStyle.palm). A slender trunk of {@link Trunk}
 * pieces that leans in one smooth curve, its centre moving a pixel or a few from each piece to the next and on into the
 * next column where it passes the block's edge; on top a crown of fronds rising, arching and drooping, dates under some.
 */
public final class DatePalm {
    /** The trunk's width, and the most its centre moves from one piece to the next (px): each piece stands half on the one below or more. */
    static final int WIDTH = 8, MAX_STEP = 4;

    /** A trunk piece at (dx, dy, dz) from the foot, its centre at (x, z) px in that block, of {@code state}; false: blocked, the trunk ends below. */
    public interface TrunkSink {
        boolean at(int dx, int dy, int dz, int x, int z, BlockState state);
    }

    /** A crown leaf at (dx, dy, dz) from the top trunk piece; dates: a bunch of dates hangs there. */
    public interface CrownSink {
        void at(int dx, int dy, int dz, boolean dates);
    }

    /**
     * Lays out a trunk of {@code height} pieces from (0, 0, 0) up; {@code bend} scales its lean (1 as the wild ones, 0 straight).
     * The lean grows with height (or, one in three, comes low and the top grows back upright), turning a little as it goes.
     * The centre keeps to even pixels and moves at most {@link #MAX_STEP} px a piece, so each piece's model can lean from
     * the one under it to its own top ({@link Trunk}). Returns the offset of the top piece, where the crown sits.
     */
    public static BlockPos trunk(RandomSource r, int height, float bend, TrunkSink sink) {
        double angle = r.nextDouble() * Math.PI * 2, twist = (r.nextDouble() - 0.5) * 0.8, power = 1.3 + r.nextDouble() * 0.8;
        boolean low = r.nextInt(3) == 0;
        double lean = Math.min(bend * (12 + r.nextDouble() * 18), MAX_STEP * Math.max(1, height - 1) / power); // px, foot to top
        BlockPos top = BlockPos.ZERO;
        int px = 8, pz = 8;
        for (int i = 0; i < height; i++) {
            double t = height == 1 ? 0 : i / (double) (height - 1), f = low ? 1 - Math.pow(1 - t, power) : Math.pow(t, power), a = angle + twist * t;
            int cx = Math.clamp(8 + 2 * Math.round(lean * f * Math.cos(a) / 2), px - MAX_STEP, px + MAX_STEP);
            int cz = Math.clamp(8 + 2 * Math.round(lean * f * Math.sin(a) / 2), pz - MAX_STEP, pz + MAX_STEP);
            int dx = Math.floorDiv(cx, 16), dz = Math.floorDiv(cz, 16), x = cx - dx * 16, z = cz - dz * 16;
            if (!sink.at(dx, i, dz, x, z, trunkState(x, z, cx - px, cz - pz, i == height - 1))) break;
            top = new BlockPos(dx, i, dz);
            px = cx;
            pz = cz;
        }
        return top;
    }

    /** Frond paths from the top piece: O a step out (a diagonal frond turns between x and z), D a step down. */
    private static final String LEVEL = "OOOODO", HIGH = "OOODO", DROOP = "ODOODD";
    private static final int[][] DIRS = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}, {1, 1}, {-1, 1}, {-1, -1}, {1, -1}};

    /**
     * The crown round the top trunk piece: a tuft of new leaves standing up out of it, and eight fronds: young ones rising
     * out of the tuft and arching over, grown ones running out level and drooping at the tip, old ones hanging down; under
     * some of the cardinal ones a bunch of dates. Every leaf is at most six steps from the trunk, so none decays.
     */
    public static void crown(RandomSource r, CrownSink sink) {
        sink.at(0, 1, 0, false);
        sink.at(0, 2, 0, false);
        if (r.nextBoolean()) sink.at(0, 3, 0, false);
        for (int[] d : DIRS) {
            boolean diagonal = d[0] != 0 && d[1] != 0;
            int roll = r.nextInt(10);
            String path = diagonal ? (roll < 5 ? LEVEL : roll < 8 ? DROOP : HIGH) : (roll < 4 ? HIGH : roll < 8 ? LEVEL : DROOP);
            if (r.nextInt(3) == 0) path = path.substring(0, path.length() - 1);
            boolean dates = !diagonal && r.nextBoolean();
            int x = 0, y = path == HIGH ? 1 : 0, z = 0, outs = 0;
            for (int i = 0; i < path.length(); i++) {
                if (path.charAt(i) == 'D') y--;
                else if (!diagonal) {
                    x += d[0];
                    z += d[1];
                } else if (outs++ % 2 == 0) x += d[0];
                else z += d[1];
                sink.at(x, y, z, dates && i == 1 && path == DROOP);
            }
            if (dates && path == HIGH) sink.at(d[0], 0, d[1], true); // hanging under the arch
            if (dates && path == LEVEL) sink.at(d[0], -1, d[1], true);
        }
    }

    /** A trunk piece centred at (x, z) px (even, 0..14) whose piece below was centred (sx, sz) px (even, -4..4) away; top: the crown sits on it. */
    public static BlockState trunkState(int x, int z, int sx, int sz, boolean top) {
        return Trees.DATE_PALM_TRUNK.get().defaultBlockState().setValue(Trunk.X, x / 2).setValue(Trunk.Z, z / 2)
                .setValue(Trunk.SX, sx / 2 + 2).setValue(Trunk.SZ, sz / 2 + 2).setValue(Trunk.TOP, top);
    }

    /** A piece's centre in its block, px. */
    public static int centreX(BlockState s) {
        return s.getValue(Trunk.X) * 2;
    }

    public static int centreZ(BlockState s) {
        return s.getValue(Trunk.Z) * 2;
    }

    /**
     * A piece of the trunk: a round column {@link #WIDTH} px across whose top is centred at (x, z) * 2 px in the block. Its
     * model (scripts/gen_date_palm_trunk.py) rises in four rings of leaf bases, each a quarter of the way from the piece
     * below (sx, sz: its centre was (sx - 2, sz - 2) * 2 px away) to its own centre, so the trunk leans on without a step;
     * the top piece ends under the crown's tuft. Drops a Date Palm Log.
     */
    public static class Trunk extends Block {
        public static final IntegerProperty X = IntegerProperty.create("x", 0, 7), Z = IntegerProperty.create("z", 0, 7),
                SX = IntegerProperty.create("sx", 0, 4), SZ = IntegerProperty.create("sz", 0, 4);
        public static final BooleanProperty TOP = BooleanProperty.create("top");
        private static final VoxelShape[] SHAPES = new VoxelShape[64];

        static {
            for (int x = 0; x < 8; x++)
                for (int z = 0; z < 8; z++) // what reaches into the next column is drawn there but not felt
                    SHAPES[x * 8 + z] = Block.box(Math.max(0, 2 * x - WIDTH / 2), 0, Math.max(0, 2 * z - WIDTH / 2), Math.min(16, 2 * x + WIDTH / 2), 16, Math.min(16, 2 * z + WIDTH / 2));
        }

        public Trunk(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(X, 4).setValue(Z, 4).setValue(SX, 2).setValue(SZ, 2).setValue(TOP, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(X, Z, SX, SZ, TOP);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES[state.getValue(X) * 8 + state.getValue(Z)];
        }
    }

    private DatePalm() {}
}
