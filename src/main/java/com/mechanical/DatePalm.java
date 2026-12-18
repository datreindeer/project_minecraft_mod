package com.mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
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

    /** A trunk piece at (dx, dy, dz) from the foot, its centre at (x, z) px in that block; false: blocked, the trunk ends below. */
    public interface TrunkSink {
        boolean at(int dx, int dy, int dz, int x, int z);
    }

    /** A crown leaf at (dx, dy, dz) from the top trunk piece; dates: a bunch of dates hangs there. */
    public interface CrownSink {
        void at(int dx, int dy, int dz, boolean dates);
    }

    /**
     * Lays out a trunk of {@code height} pieces from (0, 0, 0) up; {@code bend} scales its lean (1 as the wild ones, 0 straight).
     * The lean grows with height (or, one in three, comes low and the top grows back upright), turning a little as it goes.
     * Returns the offset of the top piece, where the crown sits.
     */
    public static BlockPos trunk(RandomSource r, int height, float bend, TrunkSink sink) {
        double angle = r.nextDouble() * Math.PI * 2, twist = (r.nextDouble() - 0.5) * 0.8, power = 1.3 + r.nextDouble() * 0.8;
        boolean low = r.nextInt(3) == 0;
        double lean = Math.min(bend * (12 + r.nextDouble() * 18), MAX_STEP * Math.max(1, height - 1) / power); // px, foot to top
        BlockPos top = BlockPos.ZERO;
        for (int i = 0; i < height; i++) {
            double t = height == 1 ? 0 : i / (double) (height - 1), f = low ? 1 - Math.pow(1 - t, power) : Math.pow(t, power), a = angle + twist * t;
            int cx = 8 + (int) Math.round(lean * f * Math.cos(a)), cz = 8 + (int) Math.round(lean * f * Math.sin(a));
            int dx = Math.floorDiv(cx, 16), dz = Math.floorDiv(cz, 16);
            if (!sink.at(dx, i, dz, cx - dx * 16, cz - dz * 16)) break;
            top = new BlockPos(dx, i, dz);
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

    public static BlockState trunkState(int x, int z) {
        return Trees.DATE_PALM_TRUNK.get().defaultBlockState().setValue(Trunk.X, x).setValue(Trunk.Z, z);
    }

    /** A piece of the trunk: a round column {@link #WIDTH} px across whose centre is at (x, z) px in the block; drops a Date Palm Log. */
    public static class Trunk extends Block {
        public static final IntegerProperty X = IntegerProperty.create("x", 0, 15), Z = IntegerProperty.create("z", 0, 15);
        private static final VoxelShape[] SHAPES = new VoxelShape[256];

        static {
            for (int x = 0; x < 16; x++)
                for (int z = 0; z < 16; z++) // what reaches into the next column is drawn there but not felt
                    SHAPES[x * 16 + z] = Block.box(Math.max(0, x - WIDTH / 2), 0, Math.max(0, z - WIDTH / 2), Math.min(16, x + WIDTH / 2), 16, Math.min(16, z + WIDTH / 2));
        }

        public Trunk(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(X, 8).setValue(Z, 8));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(X, Z);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES[state.getValue(X) * 16 + state.getValue(Z)];
        }
    }

    private DatePalm() {}
}
