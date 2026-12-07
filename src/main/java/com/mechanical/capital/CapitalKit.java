package com.mechanical.capital;

import java.util.Random;

import org.jspecify.annotations.Nullable;

import com.mechanical.capital.CapitalBlocks.TimberFrameBlock;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.block.state.properties.Half;

/**
 * The Capital's house kit: one building of any size from the house blocks (Timber Frame bays, Capital Beams, Leaded
 * Casements, Roof Tiles or Royal Slate), with the prototype warehouse's ({@link CapitalWarehouse}) detail: stone or
 * timber ground floor, timber storeys jettied out on brackets, a roof of stairs over full blocks with its eaves, gables
 * framed like the walls, and the front dressed for what the house is (a home's door under a hood, a shop's counter
 * under a pentice, a cart door with its leaves folded back), with a hoist and loading doors, dormers and a chimney.
 * Nothing stands out past a side or back marked as a party wall (a neighbour stands there): no eaves, windows or chimney.
 * <p>
 * Built in its own frame: x 0..w-1 across the front, which faces north (-z) at z 0 on the ground floor (the storeys
 * jettied further out), the house running back to z d-1; y 0 is the ground's first block of air. A {@link Canvas} takes
 * the blocks (the world, or a generator's model, turned).
 */
public final class CapitalKit {
    /** Where the blocks go, in the kit's frame. */
    public interface Canvas {
        void put(int x, int y, int z, BlockState s);

        @Nullable BlockState get(int x, int y, int z);
    }

    public enum Front { HOME, SHOP, CART, FORGE }

    /** Timber storeys (most houses), all grey stone (scholars' halls), all white stone (the nobles' town houses), or a slum's patched shack. */
    public enum Style { TIMBER, STONE, SHACK, WHITE }

    public static final int STOREY = 4;
    /** Party bits: a neighbour against the left (-x), right (+x) or back (+z) wall. */
    public static final int LEFT = 1, RIGHT = 2, BACK = 4;
    public static final int RED = 0, UMBER = 1, SLATE = 2, GREEN = 3;

    /**
     * w x d blocks; {@code storeys} timber storeys over a ground floor {@code ground} high (4, or 5 for a cart door), of
     * stone or (4 high) timber; the roof's ridge square to the front (a gable to the street) or along it; jettied over
     * 0, 1 or 2 steps; roof pitch 1 or 2 blocks up per block in.
     */
    public record Spec(int w, int d, int storeys, int ground, boolean gable, boolean stone, int jetty, int pitch, int roof, Front front,
                boolean hoist, boolean dormers, boolean chimney, boolean rich, int party, long seed, Style style) {
        int eave() {
            return ground + STOREY * storeys;
        }
    }

    private final Spec k;
    private final Canvas c;
    private final Random r;
    private final int w, d, G, E, p;
    /** Front z of the top storey, and of the front gable (one more step out on a gabled front). */
    private final int zt, zg;
    /** The roof: along the ridge s, across t (ridge along x: s = x, t = z; else s = z, t = x), and its ends. */
    private final boolean ridgeX;
    private final int sA, sB, tA, tB;
    private final BlockState planks, stairWood;
    /** The house's limewash (0 white, 1 ochre, 2 rose, 3 sage). */
    private final int tint;
    /** The door's x (a home's or shop's), -1 for a cart door. */
    private final int doorX;

    private CapitalKit(Spec k, Canvas c) {
        this.k = k;
        this.c = c;
        r = new Random(k.seed());
        w = k.w();
        d = k.d();
        G = k.ground();
        E = k.eave();
        p = k.pitch();
        zt = k.storeys() > 0 ? zf(k.storeys() - 1) : 0;
        zg = k.gable() && k.jetty() > 0 && k.storeys() > 0 ? zt - 1 : zt;
        ridgeX = !k.gable();
        if (ridgeX) {
            sA = party(LEFT) ? 0 : -1;
            sB = party(RIGHT) ? w - 1 : w;
            tA = zt - 1;
            tB = party(BACK) ? d - 1 : d;
        } else {
            sA = zg - 1;
            sB = party(BACK) ? d - 1 : d;
            tA = party(LEFT) ? 0 : -1;
            tB = party(RIGHT) ? w - 1 : w;
        }
        boolean dark = r.nextBoolean();
        planks = s(dark ? Blocks.DARK_OAK_PLANKS : Blocks.SPRUCE_PLANKS);
        stairWood = s(dark ? Blocks.DARK_OAK_STAIRS : Blocks.SPRUCE_STAIRS);
        int t = r.nextInt(20);
        tint = t < 11 ? 0 : t < 15 ? 1 : t < 18 ? 2 : 3;
        doorX = switch (k.front()) {
            case HOME -> w / 2 - (w % 2 == 0 && r.nextBoolean() ? 1 : 0);
            case SHOP -> r.nextBoolean() ? 1 : w - 2;
            case CART, FORGE -> -1;
        };
    }

    public static void build(Spec k, Canvas c) {
        new CapitalKit(k, c).build();
    }

    /** The column of the house's door, or the middle of its cart door or forge front. */
    public static int doorX(Spec k) {
        int x = new CapitalKit(k, null).doorX;
        return x < 0 ? k.w() / 2 : x;
    }

    /**
     * A stair inside a house, to every storey over the ground floor (not the attic): its steps climb back along the side
     * wall in column {@code x} from row {@code z}, a block a step, one flight over the other, and come up in row
     * {@link #top} against the back wall. The lowest step is turned: it is walked onto from column {@code in} beside it.
     */
    public record Stair(int x, int in, int z, int ground) {
        /** The row the stair comes up in on every floor above the ground. */
        public int top() {
            return z + ground;
        }

        /** The y a walker stands at on floor f (0 the ground floor). */
        public int y(int floor) {
            return floor == 0 ? 0 : ground + STOREY * (floor - 1) + 1;
        }

        /** Whether cell px,pz of floor f is the stair's: its steps and well, the landing, the way round to the next flight. */
        public boolean takes(int floor, int px, int pz) {
            return pz >= z && pz <= top() && (px == x || px == in && (floor > 0 || pz == z));
        }
    }

    /** Where a house of this spec has its stair ({@link #stairs(Spec, Canvas)} builds it), or null: no storey, or no room. */
    public static @Nullable Stair stairs(Spec k) {
        java.util.Map<net.minecraft.core.BlockPos, BlockState> m = new java.util.HashMap<>();
        Canvas c = new Canvas() {
            @Override
            public void put(int x, int y, int z, BlockState s) {
                m.put(new net.minecraft.core.BlockPos(x, y, z), s);
            }

            @Override
            public BlockState get(int x, int y, int z) {
                return m.get(new net.minecraft.core.BlockPos(x, y, z));
            }
        };
        build(k, c);
        return new CapitalKit(k, c).stairAt();
    }

    /** Builds the stair into a house that {@link #build} has drawn on c, its well cut through the floors: where, or null. */
    public static @Nullable Stair stairs(Spec k, Canvas c) {
        CapitalKit kit = new CapitalKit(k, c);
        Stair st = kit.stairAt();
        if (st != null) kit.stair(st);
        return st;
    }

    /** The side wall for the stair: never the chimney's, then the one with fewer windows to cover. */
    private @Nullable Stair stairAt() {
        int z0 = d - 2 - G;
        if (k.storeys() < 1 || k.front() == Front.FORGE || w < 7 || z0 < (k.front() == Front.SHOP ? 2 : 1)) return null;
        Stair best = null;
        int least = Integer.MAX_VALUE;
        for (int side = 0; side < 2; side++) {
            int x = side == 0 ? 1 : w - 2, in = side == 0 ? 2 : w - 3, out = side == 0 ? 0 : w - 1, panes = 0;
            for (int z = z0; z <= d - 2; z++)
                for (int y = 0; y < E; y++) {
                    if (is(x, y, z, Blocks.BRICKS) || is(in, y, z, Blocks.BRICKS)) panes += 1000;
                    if (is(out, y, z, CapitalBlocks.CASEMENT.get()) || is(out, y, z, CapitalBlocks.CASEMENT_LIT.get())) panes++;
                }
            if (k.front() == Front.SHOP && doorX == x) panes += 100; // a shop's stair away from its door
            if (panes < least || panes == least && (k.seed() & 1) == 1) {
                least = panes;
                best = new Stair(x, in, z0, G);
            }
        }
        return least < 1000 ? best : null;
    }

    private boolean is(int x, int y, int z, Block b) {
        BlockState s = c.get(x, y, z);
        return s != null && s.is(b);
    }

    private void stair(Stair st) {
        Direction wall = st.x() < st.in() ? Direction.WEST : Direction.EAST;
        for (int f = 0; f < k.storeys(); f++) {
            int steps = f == 0 ? G + 1 : STOREY, y0 = st.y(f), z0 = st.top() - steps + 1;
            for (int i = 0; i < steps; i++) {
                int y = y0 + i, z = z0 + i;
                put(st.x(), y, z, stair(stairWood, f == 0 && i == 0 ? wall : Direction.SOUTH, false));
                // three blocks of air over a step (two where it comes up): through the floor above, which is the well
                for (int up = 1; up <= (i == steps - 1 ? 2 : 3); up++) put(st.x(), y + up, z, s(Blocks.AIR));
                if (f == 0 && i > 0) put(st.x(), y - 1, z, stair(stairWood, Direction.NORTH, true)); // the string under the first flight
            }
        }
    }

    /** How high the house reaches over its ground (the chimney's top included), for a model's size. */
    static int height(Spec k) {
        int across = k.gable() ? k.w() + 2 : k.d() + 2 * k.jetty() + 2;
        return k.eave() + (across / 2 + 1) * k.pitch() + 6;
    }

    private boolean party(int side) {
        return (k.party() & side) != 0;
    }

    /** The front z of storey s: each jetty step one further out. */
    private int zf(int s) {
        return -Math.min(s + 1, k.jetty());
    }

    // ---------------------------------------------------------------- blocks

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private void put(int x, int y, int z, BlockState st) {
        c.put(x, y, z, st);
    }

    private static BlockState stair(Block b, Direction back, boolean top) {
        return b.defaultBlockState().setValue(StairBlock.FACING, back).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    private static BlockState stair(BlockState b, Direction back, boolean top) {
        return b.setValue(StairBlock.FACING, back).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
    }

    private static BlockState leaf(Direction facing) {
        return Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, facing);
    }

    private static BlockState beam(Direction.Axis a) {
        return CapitalBlocks.BEAM.get().defaultBlockState().setValue(BlockStateProperties.AXIS, a);
    }

    private static BlockState lantern() {
        return s(Blocks.LANTERN).setValue(BlockStateProperties.HANGING, true);
    }

    private boolean stoneStyle() {
        return k.style() == Style.STONE || k.style() == Style.WHITE;
    }

    /** The dressed stone of quoins, lintels, string courses and steps: Noble Dressed Stone on a white house, else the wall's coping. */
    private BlockState coping() {
        return k.style() == Style.WHITE ? s(CapitalBlocks.NOBLE_DRESSED.get()) : s(CapitalBlocks.COPING.get());
    }

    /** A quoin: dressed stone at a free corner. */
    private BlockState quoin(int v) {
        return coping();
    }

    /** A white house's shutters, one paint per house: teal, crimson or dark. */
    private BlockState shutter() {
        int c = Math.floorMod(k.seed() >> 3, 3);
        return s(c == 0 ? Blocks.WARPED_TRAPDOOR : c == 1 ? Blocks.CRIMSON_TRAPDOOR : Blocks.DARK_OAK_TRAPDOOR);
    }

    private Block copingStairs() {
        return k.style() == Style.WHITE ? CapitalBlocks.NOBLE_DRESSED_STAIRS.get() : CapitalBlocks.COPING_STAIRS.get();
    }

    private BlockState copingSlab() {
        return k.style() == Style.WHITE ? s(CapitalBlocks.NOBLE_DRESSED_SLAB.get()) : CapitalBlocks.COPING_SLAB.get().defaultBlockState();
    }

    private BlockState ashlar(int y) {
        if (k.style() == Style.WHITE) return (y == 0 ? CapitalBlocks.NOBLE_DRESSED : CapitalBlocks.NOBLE_ASHLAR).get().defaultBlockState(); // coursed limestone over a dressed plinth
        // the ashlar's own position picks its face, wherever the house is turned (CapitalBlocks.AshlarBlock.onPlace / the
        // writer's AshlarBlock.at): here its default, set right where it lands
        return (y == 0 ? CapitalBlocks.ASHLAR_MOSSY : CapitalBlocks.ASHLAR_WEATHERED).get().defaultBlockState();
    }

    private static BlockState casement(Direction out, int seed, boolean upper) {
        return (Math.floorMod(seed * 31 + 7, 9) < 2 ? CapitalBlocks.CASEMENT_LIT : CapitalBlocks.CASEMENT).get().defaultBlockState()
                .setValue(CapitalBlocks.Facing.FACING, out).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, upper ? DoubleBlockHalf.UPPER : DoubleBlockHalf.LOWER);
    }

    /** Mended patches: now and then a few blocks of umber in a red roof (or red in an umber one), in blobs along the slope. */
    private boolean mended(int x, int y, int z) {
        long h = (Math.floorDiv(ridgeX ? x : z, 3) * 73856093L) ^ (Math.floorDiv(y, 2) * 19349663L) ^ (k.seed() * 83492791L)
                ^ ((ridgeX ? z : x) < (ridgeX ? (tA + tB) / 2 : (tA + tB) / 2) ? 0 : 0x9e3779b9L);
        h = (h ^ (h >>> 13)) * 0x5bd1e995L;
        return Math.floorMod(h ^ (h >>> 15), 100) < 5;
    }

    private CapitalBlocks.Tiles tiles(int x, int y, int z) {
        return k.roof() == GREEN ? CapitalBlocks.GREEN_TILES : k.roof() == RED && !mended(x, y, z) ? CapitalBlocks.RED_TILES : CapitalBlocks.UMBER_TILES;
    }

    private BlockState roofFull(int x, int y, int z) {
        return k.roof() == SLATE ? s(CapitalBlocks.SLATE.get()) : tiles(x, y, z).full().get().defaultBlockState();
    }

    private BlockState roofStair(int x, int y, int z, Direction up) {
        if (patched(x, y, z)) return stair(Blocks.SPRUCE_STAIRS, up, false);
        return stair(k.roof() == SLATE ? CapitalBlocks.SLATE_STAIRS.get() : tiles(x, y, z).stairs().get(), up, false);
    }

    private BlockState roofSlab(int x, int y, int z) {
        return (k.roof() == SLATE ? CapitalBlocks.SLATE_SLAB.get() : tiles(x, y, z).slab().get()).defaultBlockState();
    }

    // ---------------------------------------------------------------- the build

    private void build() {
        ground();
        for (int s = 0; s < k.storeys(); s++) {
            if (stoneStyle()) stoneStorey(s);
            else storey(s);
        }
        roof();
        if (k.dormers() && ridgeX && p == 1 && k.storeys() > 0) dormers();
        if (k.hoist() && k.gable() && k.storeys() > 0) hoist();
        if (k.chimney()) chimney();
        front();
        inside();
    }

    /** A wall along x (front or back) at z, x0..x1, its posts at both ends; bays from x0, windows only if asked. */
    private void wallX(int z, int x0, int x1, int yb, int h, int[] pats, boolean windows, Direction out) {
        for (int x = x0; x <= x1; x++)
            for (int y = yb; y < yb + h; y++) {
                if (x == x0 || x == x1) {
                    put(x, y, z, beam(Direction.Axis.Y));
                    continue;
                }
                int bay = Math.floorDiv(x - x0, 4), u = Math.floorMod(x - x0, 4), v = yb + h - 1 - y;
                int pt = pats[Math.min(bay, pats.length - 1)];
                if (pt == 1 && !windows) pt = 0;
                if (pt == 1 && (v == 1 || v == 2) && (u == 1 || u == 2) && x1 - x >= 1) put(x, y, z, casement(out, x - u + z + yb, v == 1));
                else put(x, y, z, TimberFrameBlock.of(tint, pt, u, v, Direction.Axis.X));
            }
    }

    private void wallZ(int x, int z0, int z1, int yb, int h, int[] pats, boolean windows, Direction out) {
        for (int z = z0; z <= z1; z++)
            for (int y = yb; y < yb + h; y++) {
                if (z == z0 || z == z1) {
                    put(x, y, z, beam(Direction.Axis.Y));
                    continue;
                }
                int bay = Math.floorDiv(z - z0, 4), u = Math.floorMod(z - z0, 4), v = yb + h - 1 - y;
                int pt = pats[Math.min(bay, pats.length - 1)];
                if (pt == 1 && !windows) pt = 0;
                if (pt == 1 && (v == 1 || v == 2) && (u == 1 || u == 2) && z1 - z >= 1) put(x, y, z, casement(out, x + z - u + yb, v == 1));
                else put(x, y, z, TimberFrameBlock.of(tint, pt, u, v, Direction.Axis.Z));
            }
    }

    /** Bay patterns for a wall of n blocks: window bays (1) alternating with braced ones (0 or 2), from a random start. */
    private int[] pats(int n) {
        int[] a = new int[n / 4 + 1];
        boolean win = r.nextInt(3) > 0;
        for (int i = 0; i < a.length; i++) {
            a[i] = win ? 1 : r.nextBoolean() ? 0 : 2;
            win = !win || r.nextInt(4) == 0;
        }
        return a;
    }

    private void ground() {
        for (int y = 0; y < G; y++)
            for (int x = 0; x < w; x++)
                for (int z = 0; z < d; z++) {
                    boolean edge = x == 0 || x == w - 1 || z == 0 || z == d - 1;
                    if (!edge) put(x, y, z, s(Blocks.AIR));
                    else if (k.stone()) put(x, y, z, ashlar(y));
                }
        if (!k.stone()) {
            int[] fp = pats(w);
            for (int i = 0; i < fp.length; i++) // no ground window where the door, shop window or cart door goes
                if (fp[i] == 1 && (k.front() != Front.HOME || Math.abs(i * 4 + 2 - doorX) <= 3)) fp[i] = 0;
            wallX(0, 0, w - 1, 0, G, fp, true, Direction.NORTH);
            wallX(d - 1, 0, w - 1, 0, G, pats(w), !party(BACK), Direction.SOUTH);
            wallZ(0, 0, d - 1, 0, G, pats(d), !party(LEFT), Direction.WEST);
            wallZ(w - 1, 0, d - 1, 0, G, pats(d), !party(RIGHT), Direction.EAST);
        } else {
            // stone: casements along the sides and back now and then, quoins of coping at the free corners
            for (int z = 3; z + 1 < d - 2; z += 4) {
                if (!party(LEFT)) stoneWindow(0, z, Direction.WEST);
                if (!party(RIGHT)) stoneWindow(w - 1, z, Direction.EAST);
            }
            if (!party(BACK)) for (int x = 2; x < w - 2; x += 4) stoneWindowX(x, d - 1, Direction.SOUTH);
            for (int y = 0; y < G; y += k.style() == Style.WHITE ? 1 : 2)
                for (int[] q : new int[][] {{0, 0, LEFT}, {w - 1, 0, RIGHT}, {0, d - 1, LEFT | BACK}, {w - 1, d - 1, RIGHT | BACK}})
                    if ((k.party() & q[2]) == 0) put(q[0], y, q[1], quoin(y));
        }
        for (int x = 1; x < w - 1; x++) for (int z = 1; z < d - 1; z++) put(x, -1, z, planks);
    }

    private void stoneWindow(int x, int z, Direction out) {
        put(x, 1, z, casement(out, x + z, false));
        put(x, 2, z, casement(out, x + z, true));
    }

    private void stoneWindowX(int x, int z, Direction out) {
        put(x, 1, z, casement(out, x + z, false));
        put(x, 2, z, casement(out, x + z, true));
    }

    private void storey(int s) {
        int yb = G + s * STOREY, z0 = zf(s);
        boolean jettied = s == 0 ? z0 < 0 : z0 < zf(s - 1);
        int[] front = pats(w);
        wallX(z0, 0, w - 1, yb, STOREY, front, true, Direction.NORTH);
        wallX(d - 1, 0, w - 1, yb, STOREY, pats(w), !party(BACK), Direction.SOUTH);
        wallZ(0, z0, d - 1, yb, STOREY, pats(d - z0), !party(LEFT), Direction.WEST);
        wallZ(w - 1, z0, d - 1, yb, STOREY, pats(d - z0), !party(RIGHT), Direction.EAST);
        for (int x = 1; x < w - 1; x++)
            for (int z = z0 + 1; z < d - 1; z++) {
                put(x, yb, z, planks);
                for (int y = yb + 1; y < yb + STOREY; y++) put(x, y, z, s(Blocks.AIR));
            }
        if (jettied) // brackets under the posts: carved stone on a rich house, timber on the rest
            for (int x = 0; x < w; x++)
                if (x == 0 || x == w - 1 || x % 4 == 0)
                    put(x, yb - 1, z0, k.rich() ? CapitalBlocks.CORBEL.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, Direction.NORTH)
                            : stair(stairWood, Direction.SOUTH, true));
        put(w / 2, yb + STOREY - 1, (z0 + d) / 2, lantern());
    }

    /**
     * A stone storey of a noble's town house: ashlar walls flush over the ground floor, a coping string course along the
     * front at its floor, cross windows three apart under coping lintels, quoins at the free corners.
     */
    private void stoneStorey(int s) {
        int yb = G + s * STOREY, z0 = zf(s);
        for (int y = yb; y < yb + STOREY; y++) {
            for (int x = 0; x < w; x++) {
                put(x, y, z0, y == yb ? coping() : ashlar(1));
                put(x, y, d - 1, ashlar(1));
            }
            for (int z = z0; z < d; z++) {
                put(0, y, z, ashlar(1));
                put(w - 1, y, z, ashlar(1));
            }
            for (int[] q : new int[][] {{0, z0, LEFT}, {w - 1, z0, RIGHT}, {0, d - 1, LEFT | BACK}, {w - 1, d - 1, RIGHT | BACK}})
                if ((k.party() & q[2]) == 0 && (k.style() == Style.WHITE || (y - yb) % 2 == 1)) put(q[0], y, q[1], quoin(y - yb));
        }
        int first = w <= 6 ? w / 2 : 2 + (w - 5) % 3 / 2;
        for (int x = first; x <= w - 3 || x == first; x += 3) stoneLight(x, yb, z0, Direction.NORTH, true);
        if (!party(BACK)) for (int x = 2; x <= w - 3; x += 4) stoneLight(x, yb, d - 1, Direction.SOUTH, true);
        for (int z = z0 + 2; z <= d - 3; z += 4) {
            if (!party(LEFT)) stoneLight(0, yb, z, Direction.WEST, false);
            if (!party(RIGHT)) stoneLight(w - 1, yb, z, Direction.EAST, false);
        }
        for (int x = 1; x < w - 1; x++)
            for (int z = z0 + 1; z < d - 1; z++) {
                put(x, yb, z, planks);
                for (int y = yb + 1; y < yb + STOREY; y++) put(x, y, z, s(Blocks.AIR));
            }
        put(w / 2, yb + STOREY - 1, (z0 + d) / 2, lantern());
    }

    /** A cross window in a stone wall at (x, z) of the storey from yb: casements two high under a coping lintel. */
    private void stoneLight(int x, int yb, int z, Direction out, boolean alongX) {
        put(x, yb + 1, z, casement(out, x * 3 + z + yb, false));
        put(x, yb + 2, z, casement(out, x * 3 + z + yb, true));
        put(x, yb + 3, z, coping());
        if (k.style() == Style.WHITE) { // painted shutters folded back flat on the wall either side
            Direction side = out.getClockWise();
            for (int sgn = -1; sgn <= 1; sgn += 2) {
                int sx = x + side.getStepX() * sgn + out.getStepX(), sz = z + side.getStepZ() * sgn + out.getStepZ();
                for (int y = yb + 1; y <= yb + 2; y++)
                    put(sx, y, sz, shutter().setValue(TrapDoorBlock.OPEN, true).setValue(TrapDoorBlock.FACING, out));
            }
        }
        if (alongX && out == Direction.NORTH) put(x, yb, z - 1, copingSlab()
                .setValue(BlockStateProperties.SLAB_TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
    }

    /** A smithy's front: a wide opening under a beam, the forge and its chimney at the back, anvil, grindstone, quench. */
    /** A wooden trough with water in it (Feeding Trough; a cauldron would be a leatherworker's job site). */
    private static BlockState trough(int water) {
        return com.mechanical.Husbandry.FEEDING_TROUGH.get().defaultBlockState().setValue(com.mechanical.FeedingTroughBlock.WATER, water);
    }

    private void forge() {
        int ow = Math.min(5, w - 4), ox = (w - ow) / 2, cx = w / 2;
        for (int x = ox; x < ox + ow; x++) {
            for (int y = 0; y < 3; y++) put(x, y, 0, s(Blocks.AIR));
            put(x, -1, 0, coping());
        }
        for (int x = ox - 1; x <= ox + ow; x++) put(x, 3, 0, beam(Direction.Axis.X));
        for (int x = ox - 1; x <= ox + ow; x++) put(x, G - 1, -1, roofStair(x, G - 1, -1, Direction.SOUTH));
        put(ox - 1, G - 2, -1, lantern());
        // the hearth: a lit Smithing Hearth between a brick cheek and its Bellows, a brick hood over it into the chimney
        // (no vanilla job sites anywhere in the Capital: they would turn its townsfolk into smiths and fishermen)
        int hz = d - 2;
        put(cx, 0, hz, com.mechanical.Smithing.SMITHING_HEARTH.get().defaultBlockState().setValue(BlockStateProperties.LIT, true));
        put(cx - 1, 0, hz, s(Blocks.BRICKS));
        put(cx + 1, 0, hz, com.mechanical.Casting.BELLOWS.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
        for (int y = 1; y < G; y++)
            for (int x = cx - 1; x <= cx + 1; x++) put(x, y, hz, x == cx || y >= 2 ? s(Blocks.BRICKS) : stair(Blocks.BRICK_STAIRS, Direction.SOUTH, true));
        int top = stairY((tA + tB) / 2) + 2;
        if (!ridgeX) top = stairY(cx) + 2;
        for (int y = G; y < top; y++) put(cx, y, hz, s(Blocks.BRICKS));
        put(cx, top, hz, s(CapitalBlocks.CHIMNEY_POT.get()));
        put(cx, 0, d / 2, Blocks.ANVIL.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
        if (w >= 7) {
            put(cx - 2, 0, 2, trough(3)); // the quench
            put(cx + 2, 0, 2, com.mechanical.Casting.WHETSTONE.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.WEST));
            put(cx - 2, 0, hz - 1, com.mechanical.Ironworking.BRONZE_ANVIL.get().defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.EAST));
            put(cx + 2, 0, hz - 1, s(com.mechanical.village.StorageBarrel.BLOCK.get()));
        }
        put(cx, G - 1, 2, lantern());
    }

    /** A shack's roof is patched: now and then a stair of weathered boards among the tiles. */
    private boolean patched(int x, int y, int z) {
        return k.style() == Style.SHACK && Math.floorMod((x * 31 + y * 17 + z * 13) ^ (int) k.seed(), 9) == 0;
    }

    // ---------------------------------------------------------------- roof and gables

    private int px(int s, int t) {
        return ridgeX ? s : t;
    }

    private int pz(int s, int t) {
        return ridgeX ? t : s;
    }

    /** The y of the roof's stair over row t (its lowest at the eaves). */
    private int stairY(int t) {
        int kk = Math.min(t - tA, tB - t);
        return E + kk * p + (p == 2 ? 1 : 0);
    }

    private void roof() {
        Direction lo = ridgeX ? Direction.SOUTH : Direction.EAST, hi = lo.getOpposite();
        int span = tB - tA + 1;
        for (int s = sA; s <= sB; s++) {
            for (int kk = 0; tA + kk < tB - kk; kk++) {
                int y = E + kk * p + (p == 2 ? 1 : 0);
                for (int side = 0; side < 2; side++) {
                    int t = side == 0 ? tA + kk : tB - kk;
                    int x = px(s, t), z = pz(s, t);
                    put(x, y, z, roofStair(x, y, z, side == 0 ? lo : hi));
                    if (p == 2) put(x, y - 1, z, roofFull(x, y - 1, z));
                    else if (kk > 0) put(x, y - 1, z, roofFull(x, y - 1, z));
                }
            }
            if (span % 2 == 1) { // the ridge: a full block with a slab cap
                int t = tA + span / 2, y = stairY(t) - (p == 2 ? 1 : 0);
                put(px(s, t), y, pz(s, t), roofFull(px(s, t), y, pz(s, t)));
                if (p == 2) put(px(s, t), y + 1, pz(s, t), roofFull(px(s, t), y + 1, pz(s, t)));
                int cap = y + (p == 2 ? 2 : 1);
                put(px(s, t), cap, pz(s, t), roofSlab(px(s, t), cap, pz(s, t)));
            } else {
                int t = tA + span / 2 - 1, y = stairY(t) + 1;
                put(px(s, t), y, pz(s, t), roofSlab(px(s, t), y, pz(s, t)));
                put(px(s, t + 1), y, pz(s, t + 1), roofSlab(px(s, t + 1), y, pz(s, t + 1)));
            }
        }
        // the attic: floored, empty under the roof, and its gables framed like the walls
        int a0 = ridgeX ? zt : zg, side0 = 0, side1 = w - 1;
        for (int x = 1; x < w - 1; x++)
            for (int z = a0 + 1; z < d - 1; z++) put(x, E, z, planks);
        if (ridgeX) {
            for (int gx : new int[] {0, w - 1}) {
                boolean free = !party(gx == 0 ? LEFT : RIGHT);
                int mid = (zt + d - 1) / 2;
                for (int z = zt; z <= d - 1; z++) {
                    int top = stairY(z) - 2;
                    for (int y = E; y <= top; y++) {
                        int u = Math.floorMod(z - zt, 4), v = 3 - Math.floorMod(y - E, 4);
                        boolean win = free && (z == mid || z == mid + 1) && y >= E + 1 && y <= E + 2 && top >= E + 3;
                        if (win) put(gx, y, z, casement(gx == 0 ? Direction.WEST : Direction.EAST, mid + gx, y == E + 2));
                        else put(gx, y, z, gableBlock(u, v, y, Direction.Axis.Z));
                    }
                }
                for (int x = 1; x < w - 1; x++)
                    for (int z = zt + 1; z < d - 1; z++)
                        for (int y = E + 1; y <= stairY(z) - 2; y++) put(x, y, z, s(Blocks.AIR));
            }
        } else {
            for (int gz : new int[] {zg, d - 1}) {
                boolean free = gz == zg || !party(BACK);
                int mid = (w - 1) / 2;
                for (int x = side0; x <= side1; x++) {
                    int top = stairY(x) - 2;
                    for (int y = E; y <= top; y++) {
                        int u = Math.floorMod(x, 4), v = 3 - Math.floorMod(y - E, 4);
                        boolean win = free && x == mid && y >= E + 2 && y <= E + 3 && top >= E + 4 && !(k.hoist() && gz == zg);
                        if (win) put(x, y, gz, casement(gz == zg ? Direction.NORTH : Direction.SOUTH, x + gz, y == E + 3));
                        else put(x, y, gz, gableBlock(u, v, y, Direction.Axis.X));
                    }
                }
            }
            for (int x = 1; x < w - 1; x++)
                for (int z = zg + 1; z < d - 1; z++)
                    for (int y = E + 1; y <= stairY(x) - 2; y++) put(x, y, z, s(Blocks.AIR));
            if (zg < zt) { // the gable's own jetty: brackets under it, and the storey's top plate run out to the sides
                for (int x = 0; x < w; x += 2) put(x, E - 1, zg, stair(stairWood, Direction.SOUTH, true));
            }
        }
        // brackets under the eaves at the posts (a stone house: a cornice of corbels, two apart)
        boolean stone = stoneStyle();
        int step = k.style() == Style.WHITE ? 1 : stone ? 2 : 4;
        if (ridgeX) {
            for (int x = 0; x < w; x += step) {
                put(x, E - 1, tA, eaveBracket(Direction.NORTH));
                if (!party(BACK)) put(x, E - 1, tB, eaveBracket(Direction.SOUTH));
            }
        } else {
            for (int z = zt; z < d; z += step) {
                if (!party(LEFT)) put(tA, E - 1, z, eaveBracket(Direction.WEST));
                if (!party(RIGHT)) put(tB, E - 1, z, eaveBracket(Direction.EAST));
            }
        }
    }

    /** A bracket under the eaves on the side facing out: a carved stone corbel on a stone house, else a timber bracket. */
    private BlockState eaveBracket(Direction out) {
        if (k.style() == Style.WHITE) return stair(CapitalBlocks.NOBLE_DRESSED_STAIRS.get(), out.getOpposite(), true); // a modillion
        return stoneStyle() ? CapitalBlocks.CORBEL.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, out)
                : stair(stairWood, out.getOpposite(), true);
    }

    /** A gable's block: stone on a stone house, else the frame (braced low, curved braces higher up). */
    private BlockState gableBlock(int u, int v, int y, Direction.Axis a) {
        return stoneStyle() ? ashlar(1) : TimberFrameBlock.of(tint, y - E < 4 ? 0 : 2, u, v, a);
    }

    /** Dormers on the front slope (ridge along the front, pitch 1): a cross window under its own little gabled roof. */
    private void dormers() {
        for (int x0 = 2; x0 + 2 <= w - 3; x0 += 5) {
            if (r.nextInt(4) == 0) continue;
            for (int x = x0 - 0; x <= x0 + 2; x++)
                for (int z = zt - 1; z <= zt + 1; z++)
                    for (int y = E; y <= E + 3; y++) put(x, y, z, s(Blocks.AIR));
            for (int y = E; y <= E + 1; y++) {
                put(x0, y, zt, k.style() == Style.WHITE ? quoin(1) : beam(Direction.Axis.Y));
                put(x0 + 2, y, zt, k.style() == Style.WHITE ? quoin(1) : beam(Direction.Axis.Y));
                put(x0 + 1, y, zt, casement(Direction.NORTH, x0, y == E + 1));
                BlockState cheek = k.style() == Style.WHITE ? ashlar(1) : TimberFrameBlock.of(tint, 0, 1, y == E ? 3 : 2, Direction.Axis.Z);
                put(x0, y, zt + 1, cheek);
                put(x0 + 2, y, zt + 1, cheek);
            }
            for (int z = zt - 1; z <= zt + 1; z++) {
                put(x0, E + 2, z, roofStair(x0, E + 2, z, Direction.EAST));
                put(x0 + 1, E + 2, z, roofFull(x0 + 1, E + 2, z));
                put(x0 + 2, E + 2, z, roofStair(x0 + 2, E + 2, z, Direction.WEST));
                put(x0 + 1, E + 3, z, roofSlab(x0 + 1, E + 3, z));
            }
        }
    }

    /** A hoist out of the front gable's peak: a beam, its strut, a chain down to a barrel before the top loading door. */
    private void hoist() {
        int cx = (w - 1) / 2, top = stairY(cx) - 2;
        if (top < E + 2) return;
        for (int z = zg - 4; z <= zg; z++) put(cx, top, z, beam(Direction.Axis.Z));
        put(cx, top - 1, zg - 4, stair(stairWood, Direction.SOUTH, true));
        int yb = G + (k.storeys() - 1) * STOREY;
        for (int y = top - 1; y >= yb + 2; y--) put(cx, y, zg - 3, s(Blocks.IRON_CHAIN));
        put(cx, yb + 1, zg - 3, s(com.mechanical.village.StorageBarrel.BLOCK.get()));
        // the loading doors up the front: a column through every storey, framed by posts, its leaves swung out
        int half = w >= 11 ? 1 : 0;
        for (int s = 0; s < k.storeys(); s++) {
            int b = G + s * STOREY, z = zf(s);
            for (int y = b; y < b + STOREY; y++) {
                put(cx - half - 1, y, z, beam(Direction.Axis.Y));
                put(cx + half + 1, y, z, beam(Direction.Axis.Y));
            }
            for (int x = cx - half; x <= cx + half; x++) {
                put(x, b, z, beam(Direction.Axis.X));
                put(x, b + 3, z, beam(Direction.Axis.X));
                put(x, b + 1, z, s(Blocks.AIR));
                put(x, b + 2, z, s(Blocks.AIR));
            }
            for (int y = b + 1; y <= b + 2; y++) {
                put(cx - half, y, z - 1, leaf(Direction.EAST));
                if (half > 0) put(cx + half, y, z - 1, leaf(Direction.WEST));
            }
            put(cx, b + 1, z + 2, s(r.nextBoolean() ? com.mechanical.village.StorageBarrel.BLOCK.get() : Blocks.HAY_BLOCK));
        }
    }

    private void chimney() {
        int x, z;
        if (ridgeX) {
            boolean left = party(RIGHT) || !party(LEFT) && r.nextBoolean();
            x = left ? 1 : w - 2;
            z = (tA + tB) / 2 + (r.nextBoolean() ? 0 : 1);
        } else {
            x = (tA + tB) / 2 + (r.nextBoolean() ? 1 : -1);
            z = d - 3;
        }
        int t = ridgeX ? z : x, top = stairY((tA + tB) / 2) + 2;
        for (int y = 0; y < top; y++) put(x, y, z, s(Blocks.BRICKS));
        put(x, top, z, s(CapitalBlocks.CHIMNEY_POT.get()));
        // a stepped brick shoulder where it leaves the roof, uphill and down
        for (int side = -1; side <= 1; side += 2) {
            int tt = t + side;
            int xx = ridgeX ? x : tt, zz = ridgeX ? tt : z;
            Direction back = ridgeX ? (side < 0 ? Direction.SOUTH : Direction.NORTH) : (side < 0 ? Direction.EAST : Direction.WEST);
            put(xx, stairY(tt) + 1, zz, stair(Blocks.BRICK_STAIRS, back, false));
        }
    }

    // ---------------------------------------------------------------- the front and the goods

    private void front() {
        switch (k.front()) {
            case CART -> cartDoor();
            case SHOP -> shop();
            case FORGE -> forge();
            default -> homeDoor();
        }
    }

    private void cartDoor() {
        int ow = w >= 11 ? 5 : 3, ox = (w - ow) / 2, h = Math.min(4, G - 1);
        for (int x = ox; x < ox + ow; x++) for (int y = 0; y < h; y++) put(x, y, 0, s(Blocks.AIR));
        if (k.stone()) {
            put(ox, h - 1, 0, stair(copingStairs(), Direction.WEST, true));
            put(ox + ow - 1, h - 1, 0, stair(copingStairs(), Direction.EAST, true));
            for (int x = ox; x < ox + ow; x++) put(x, h, 0, coping());
        } else for (int x = ox - 1; x <= ox + ow; x++) put(x, h, 0, beam(Direction.Axis.X));
        for (int x = ox; x < ox + ow; x++) put(x, -1, 0, coping());
        int lw = Math.min(2, ox - 1);
        for (int y = 0; y < h; y++)
            for (int i = 1; i <= lw; i++) {
                put(ox - i, y, -1, leaf(Direction.NORTH));
                put(ox + ow - 1 + i, y, -1, leaf(Direction.NORTH));
            }
        if (k.jetty() > 0) {
            put(0, G - 2, -1, lantern());
            put(w - 1, G - 2, -1, lantern());
        }
        // goods just inside
        for (int x = 1; x < w - 1; x++)
            if ((x < ox || x >= ox + ow) && r.nextInt(3) > 0) {
                put(x, 0, 2, s(com.mechanical.village.StorageBarrel.BLOCK.get()));
                if (r.nextBoolean()) put(x, 1, 2, s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.NORTH));
            }
        put(w / 2, G - 1, d / 2, lantern());
    }

    /** A home's door (or two, a wide house's) under a hood, a lantern on a bracket, its step; ground windows either side. */
    private void homeDoor() {
        int dx = doorX;
        door(dx);
        if (stoneStyle()) {
            for (int x = 2; x < w - 2; x++) if ((x < dx - 2 || x > dx + 3) && Math.floorMod(x - dx, 3) == 0) stoneWindowX(x, 0, Direction.NORTH);
            return;
        }
        for (int x = 2; x < w - 2; x++)
            if (Math.abs(x - dx) >= 3 && Math.floorMod(x - dx, 3) == 0 && k.stone()) stoneWindowX(x, 0, Direction.NORTH);
        dress(dx);
    }

    private void door(int dx) {
        if (stoneStyle() && k.front() == Front.HOME && dx + 1 < w - 1) {
            grandDoor(dx);
            return;
        }
        Block door = r.nextBoolean() ? Blocks.SPRUCE_DOOR : Blocks.DARK_OAK_DOOR;
        put(dx, 0, 0, door.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH));
        put(dx, 1, 0, door.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH).setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
        put(dx, 2, 0, k.stone() ? coping() : beam(Direction.Axis.X));
        if (!k.stone()) {
            put(dx - 1, 0, 0, beam(Direction.Axis.Y));
            put(dx - 1, 1, 0, beam(Direction.Axis.Y));
            put(dx + 1, 0, 0, beam(Direction.Axis.Y));
            put(dx + 1, 1, 0, beam(Direction.Axis.Y));
        }
        put(dx, -1, -1, coping());
        put(dx, -1, 0, coping());
        // the hood: three roof stairs on two brackets
        for (int x = dx - 1; x <= dx + 1; x++) put(x, 2, -1, roofStair(x, 2, -1, Direction.SOUTH));
        put(dx - 2, 2, -1, stair(stairWood, Direction.SOUTH, true));
        put(dx - 2, 1, -1, lantern());
    }

    /** A noble's doorway: double doors under a stone arch, a step the width of it, a fire basket on each side. */
    private void grandDoor(int dx) {
        Block door = Blocks.DARK_OAK_DOOR;
        for (int i = 0; i < 2; i++) {
            BlockState b = door.defaultBlockState().setValue(BlockStateProperties.HORIZONTAL_FACING, Direction.NORTH)
                    .setValue(BlockStateProperties.DOOR_HINGE, i == 0 ? net.minecraft.world.level.block.state.properties.DoorHingeSide.LEFT
                            : net.minecraft.world.level.block.state.properties.DoorHingeSide.RIGHT);
            put(dx + i, 0, 0, b);
            put(dx + i, 1, 0, b.setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, DoubleBlockHalf.UPPER));
            put(dx + i, 2, 0, stair(copingStairs(), i == 0 ? Direction.WEST : Direction.EAST, true));
            put(dx + i, 3, 0, coping());
            put(dx + i, -1, -1, coping());
            put(dx + i, -1, 0, coping());
        }
        for (int side : new int[] {dx - 1, dx + 2})
            for (int y = 0; y < 3; y++) put(side, y, 0, coping());
        put(dx - 1, 2, -1, CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, Direction.NORTH));
        put(dx + 2, 2, -1, CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, Direction.NORTH));
    }

    /** What stands by a home's door, different for each: a bench, barrels, pots, a woodpile, a cauldron, or nothing. */
    private void dress(int dx) {
        int side = r.nextBoolean() ? 1 : -1, x = dx + 2 * side;
        if (x <= 0 || x >= w - 1) return;
        switch (r.nextInt(6)) {
            case 0 -> { // a bench with trapdoor arms
                put(x, 0, -1, stair(stairWood, Direction.SOUTH, false));
                put(x + side, 0, -1, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.OPEN, true)
                        .setValue(TrapDoorBlock.FACING, side > 0 ? Direction.EAST : Direction.WEST));
            }
            case 1 -> {
                put(x, 0, -1, s(com.mechanical.village.StorageBarrel.BLOCK.get()));
                if (r.nextBoolean()) put(x + side, 0, -1, s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.NORTH));
            }
            case 2 -> {
                put(x, 0, -1, s(Blocks.POTTED_RED_TULIP));
                put(x + side, 0, -1, s(Blocks.POTTED_FERN));
            }
            case 3 -> {
                put(x, 0, -1, s(Blocks.SPRUCE_LOG).setValue(BlockStateProperties.AXIS, Direction.Axis.X));
                put(x, 1, -1, s(Blocks.SPRUCE_LOG).setValue(BlockStateProperties.AXIS, Direction.Axis.X));
                put(x + side, 0, -1, s(Blocks.OAK_LOG).setValue(BlockStateProperties.AXIS, Direction.Axis.X));
            }
            case 4 -> put(x, 0, -1, trough(2));
            default -> { }
        }
    }

    /** A shop: its door to one side, a counter window under a pentice roof, goods on the sill, a lantern. */
    private void shop() {
        int dx = doorX;
        boolean left = dx == 1;
        door(dx);
        int o0 = left ? dx + 2 : 2, o1 = left ? w - 3 : dx - 2;
        if (o1 - o0 < 1) return;
        for (int x = o0; x <= o1; x++) {
            put(x, 0, 0, coping());
            put(x, 1, 0, s(Blocks.AIR));
            put(x, 2, 0, s(Blocks.AIR));
            put(x, 3, 0, k.stone() ? coping() : beam(Direction.Axis.X));
            put(x, 1, -1, Blocks.SPRUCE_TRAPDOOR.defaultBlockState().setValue(TrapDoorBlock.HALF, Half.BOTTOM).setValue(TrapDoorBlock.FACING, Direction.SOUTH));
            Block[] goods = {Blocks.POTTED_RED_TULIP, com.mechanical.village.StorageBarrel.BLOCK.get(), Blocks.DECORATED_POT, Blocks.POTTED_AZALEA, Blocks.CAKE, Blocks.FLOWER_POT};
            put(x, 0, 1, s(Blocks.SPRUCE_PLANKS)); // the counter inside along the window, goods on it
            if (r.nextInt(3) > 0) put(x, 1, 1, s(goods[r.nextInt(goods.length)]));
            put(x, G - 1, -1, roofStair(x, G - 1, -1, Direction.SOUTH));
        }
        put(o0 - 1, G - 1, -1, stair(stairWood, Direction.SOUTH, true));
        put(o1 + 1, G - 1, -1, stair(stairWood, Direction.SOUTH, true));
        put((o0 + o1) / 2, G - 1, 1, lantern());
    }

    private void inside() {
        put(w / 2, G - 1, Math.max(2, d - 3), lantern());
    }

    /** The world as a canvas, the kit's frame turned so its front faces {@code front}, its front-left ground corner at o. */
    static Canvas world(net.minecraft.world.level.LevelAccessor level, net.minecraft.core.BlockPos o, Direction front) {
        net.minecraft.world.level.block.Rotation rot = switch (front) {
            case EAST -> net.minecraft.world.level.block.Rotation.CLOCKWISE_90;
            case SOUTH -> net.minecraft.world.level.block.Rotation.CLOCKWISE_180;
            case WEST -> net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90;
            default -> net.minecraft.world.level.block.Rotation.NONE;
        };
        return new Canvas() {
            @Override
            public void put(int x, int y, int z, BlockState s) {
                net.minecraft.core.BlockPos at = o.offset(new net.minecraft.core.BlockPos(x, y, z).rotate(rot));
                BlockState st = s.rotate(rot);
                if (st.getBlock() instanceof CapitalBlocks.AshlarBlock) st = CapitalBlocks.AshlarBlock.at(st, at);
                level.setBlock(at, st, Block.UPDATE_CLIENTS);
            }

            @Override
            public BlockState get(int x, int y, int z) {
                return level.getBlockState(o.offset(new net.minecraft.core.BlockPos(x, y, z).rotate(rot)));
            }
        };
    }
}
