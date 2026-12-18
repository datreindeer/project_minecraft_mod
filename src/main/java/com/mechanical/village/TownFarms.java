package com.mechanical.village;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.mechanical.capital.CapitalBlocks;

import net.minecraft.core.Direction;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The country buildings of a town's land (docs/town-lands-plan.md): mills, barns, cottages, the mine and the huts of those
 * who live off wood, water and bees. Drawn on a {@link Medieval} like its own plans: front toward -z, y 0 the first block
 * above the ground.
 */
public final class TownFarms {
    private static final String BEAM = "mechanical:capital_beam", THATCH = "mechanical:reed_thatch", SHINGLE = "mechanical:market_shingle",
            PLASTER = "mechanical:market_plaster", LIME = "mechanical:white_lime_plaster", BOARDS = "mechanical:slum_boards[kind=0]",
            OAK = "mechanical:library_planks", FLOOR = "mechanical:order_planks", EARTH = "mechanical:trodden_earth", COPING = "mechanical:rampart_coping";
    private static final int[] EVEN = {1}, STEEP = {1, 2};

    private final Medieval m;
    private final int seed;

    private TownFarms(Medieval m, long seed) {
        this.m = m;
        this.seed = Long.hashCode(seed * 0x9E3779B97F4A7C15L);
    }

    // ---- what the buildings share ----

    /** Mirrors what is drawn left to right within x 0..flip (below 0: as written). */
    private int flip = -1;

    private int fx(int x) {
        return flip < 0 ? x : flip - x;
    }

    private Direction fd(Direction d) {
        return flip >= 0 && d.getAxis() == Direction.Axis.X ? d.getOpposite() : d;
    }

    private void put(int x, int y, int z, String spec) {
        if (flip >= 0) spec = spec.contains("=east") ? spec.replace("=east", "=west") : spec.replace("=west", "=east");
        m.put(fx(x), y, z, spec);
    }

    private void set(int x, int y, int z, BlockState s) {
        m.set(fx(x), y, z, s);
    }

    private boolean clear(int x, int y, int z) {
        return m.clear(fx(x), y, z);
    }

    private void spot(int x, int y, int z, String job, Direction facing) {
        m.post(fx(x), y, z, job, fd(facing));
    }

    private void box(int x0, int y0, int z0, int x1, int y1, int z1, String spec) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) put(x, y, z, spec);
    }

    private void air(int x0, int y0, int z0, int x1, int y1, int z1) {
        box(x0, y0, z0, x1, y1, z1, "air");
    }

    /** 0..99, the same for the same spot and building. */
    private int noise(int x, int y, int z) {
        int h = (x * 73428767 ^ y * 91257 ^ z * 912931) + seed;
        h = (h ^ (h >>> 13)) * 1274126177;
        return ((h ^ (h >>> 16)) & 0x7fffffff) % 100;
    }

    /** Rough country masonry, mossier near the ground. */
    private void rubble(int x, int y, int z) {
        int n = noise(x, y, z);
        put(x, y, z, n < 68 ? "mechanical:fieldstone" : n < 88 ? "cobblestone" : y <= 1 || n < 93 ? "mossy_cobblestone" : "mechanical:fieldstone");
    }

    private void rubble(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) rubble(x, y, z);
    }

    private static String beam(char axis) {
        return BEAM + "[axis=" + axis + "]";
    }

    private void post(int x, int y0, int y1, int z) {
        for (int y = y0; y <= y1; y++) put(x, y, z, beam('y'));
    }

    private static String stair(String kind, Direction up, boolean top) {
        return kind + "_stairs[facing=" + up.getName() + (top ? ",half=top]" : "]");
    }

    private void door(int x, int y, int z, String wood, Direction in, boolean right) {
        for (String half : new String[] {"lower", "upper"})
            put(x, half.equals("lower") ? y : y + 1, z, wood + "_door[facing=" + in.getName() + ",half=" + half + ",hinge=" + (right ? "right" : "left") + "]");
    }

    /** A leaded casement two high, its sill at y, looking {@code out}. */
    private void window(int x, int y, int z, Direction out) {
        put(x, y, z, "mechanical:capital_casement[facing=" + out.getName() + ",half=lower]");
        put(x, y + 1, z, "mechanical:capital_casement[facing=" + out.getName() + ",half=upper]");
    }

    /** A bed with its head at x,y,z toward {@code head}, marked as the sleeping place of {@code who}. */
    private void bed(int x, int y, int z, Direction head, String colour, String who) {
        put(x, y, z, colour + "_bed[part=head,facing=" + head.getName() + "]");
        put(x - head.getStepX(), y, z - head.getStepZ(), colour + "_bed[part=foot,facing=" + head.getName() + "]");
        spot(x, y, z, "bed_" + who, head.getOpposite());
    }

    private void piece(int x, int y, int z, String name, Direction facing, int look) {
        m.part(fx(x), y, z, name, fd(facing), look);
    }

    private void lantern(int x, int y, int z) {
        put(x, y, z, "lantern[hanging=true]");
    }

    /**
     * A gable roof over a0..a1 along its ridge (x, or z) and b0..b1 across, overhang included. Its lowest courses lie at y and
     * it climbs {@code rise} (repeated) a row; the end rows wear {@code verge} with a board under. Returns the roof's
     * lowest block over every row across: the gables are filled up to it.
     */
    private int[] roof(boolean alongX, int a0, int a1, int b0, int b1, int y, int[] rise, String tile, String verge) {
        int n = b1 - b0 + 1;
        int[] under = new int[n];
        Direction up = alongX ? SOUTH : EAST;
        for (int i = 0, top = y; i <= (n - 1) / 2; i++) {
            boolean ridge = n - 1 - i == i; // a half course over the topmost rows
            int step = i == 0 ? 0 : ridge ? 1 : rise[(i - 1) % rise.length];
            top += step;
            under[i] = under[n - 1 - i] = ridge ? top - 1 : step > 1 ? top - step + 1 : top;
            for (int a = a0; a <= a1; a++) {
                boolean end = a == a0 || a == a1;
                String k = end ? verge : tile;
                for (int side = 0; side < (ridge ? 1 : 2); side++) {
                    int b = side == 0 ? b0 + i : b1 - i, x = alongX ? a : b, z = alongX ? b : a;
                    Direction in = side == 0 ? up : up.getOpposite();
                    for (int f = under[i]; f < top; f++) put(x, f, z, k);
                    put(x, top, z, ridge ? k + "_slab" : stair(k, in, false));
                    if (end && i > 0) put(x, under[i] - 1, z, ridge ? k : stair(k, in.getOpposite(), true));
                }
            }
        }
        return under;
    }

    /**
     * n blocks of timber framing four high with its foot at y, from x,z along the axis: the Capital's bays, {@code bays} naming
     * them in turn (0 a V, 1 a window, 2 curved braces). It looks {@code out}; a window bay gets its two casements.
     */
    private void frame(int x, int y, int z, int n, Direction out, int tint, int... bays) {
        Direction.Axis axis = out.getClockWise().getAxis();
        for (int i = 0; i < n; i++) {
            int p = bays[i / 4 % bays.length], u = i % 4, fx = axis == Direction.Axis.X ? x + i : x, fz = axis == Direction.Axis.X ? z : z + i;
            for (int v = 0; v < 4; v++) set(fx, y + 3 - v, fz, CapitalBlocks.TimberFrameBlock.of(tint, p, u, v, axis));
            if (p == 1 && (u == 1 || u == 2)) window(fx, y + 1, fz, out);
        }
    }

    /** The gable in the plane {@code at} under a roof drawn by {@link #roof} from b0 on: timber framing, or {@code kind} where one is given. */
    private void gable(boolean alongX, int at, int b0, int[] under, int y, int tint, String kind) {
        for (int i = 1; i < under.length - 1; i++)
            for (int h = y; h < under[i]; h++) {
                int x = alongX ? at : b0 + i, z = alongX ? b0 + i : at;
                if (kind != null) put(x, h, z, kind);
                else set(x, h, z, CapitalBlocks.TimberFrameBlock.of(tint, 2, i - 1, 3 - (h - y) % 4, alongX ? Direction.Axis.Z : Direction.Axis.X));
            }
    }

    /**
     * A little gabled dormer five wide round x in the front slope of a roof along x: its face at z0, its sill at y, running
     * back to z1 into the slope, which stays as it is.
     */
    private void dormer(int x, int y, int z0, int z1, String tile, String verge, boolean hatch) {
        for (int z = z0 - 1; z <= z1; z++)
            for (int dx = -2; dx <= 2; dx++) {
                String k = z < z0 ? verge : tile;
                int top = y + 3 - Math.abs(dx);
                if (clear(x + dx, top, z)) put(x + dx, top, z, dx == 0 ? k + "_slab" : stair(k, dx < 0 ? EAST : WEST, false));
                if (dx == 0 && clear(x, top - 1, z)) put(x, top - 1, z, k);
                else if (z < z0 && Math.abs(dx) == 1) put(x + dx, top - 1, z, stair(k, dx < 0 ? WEST : EAST, true));
            }
        for (int side = -1; side <= 1; side += 2)
            for (int z = z0; z <= z1; z++) for (int h = y; h <= y + 1; h++) if (z == z0 || clear(x + side, h, z)) put(x + side, h, z, z == z0 ? beam('y') : PLASTER);
        put(x, y + 2, z0, beam('x'));
        put(x, y + 1, z0 + 1, "air");
        if (hatch) for (int h = y; h <= y + 1; h++) put(x, h, z0, "spruce_trapdoor[open=true,facing=north]");
        else window(x, y, z0, NORTH);
    }

    /** A hearth in the wall behind it, three wide along z at x, its back to {@code out}'s other side, stone above to y1 and a pot over it. */
    private void hearth(int x, int y, int z, Direction out) {
        Direction side = out.getCounterClockWise();
        for (int k = -1; k <= 1; k++) {
            int hx = x + (out.getAxis() == Direction.Axis.Z ? k : 0), hz = z + (out.getAxis() == Direction.Axis.X ? k : 0);
            piece(hx, y, hz, "village_hearth", out, k == 0 ? 1 : side.getStepZ() + side.getStepX() == k ? 0 : 2);
            piece(hx, y + 1, hz, "village_hearth", out, 3);
        }
    }

    // ---- the windmill ----

    /** Inside an octagon f out along the axes and s out (the sum) over the corners. */
    private static boolean oct(int dx, int dz, int f, int s) {
        return Math.abs(dx) <= f && Math.abs(dz) <= f && Math.abs(dx) + Math.abs(dz) <= s;
    }

    private static boolean rim(int dx, int dz, int f, int s) {
        return oct(dx, dz, f, s) && !(oct(dx + 1, dz, f, s) && oct(dx - 1, dz, f, s) && oct(dx, dz + 1, f, s) && oct(dx, dz - 1, f, s));
    }

    private interface Cell {
        void at(int dx, int dz);
    }

    private static void octagon(int f, int s, boolean rim, Cell c) {
        for (int dx = -f; dx <= f; dx++) for (int dz = -f; dz <= f; dz++) if (rim ? rim(dx, dz, f, s) : oct(dx, dz, f, s)) c.at(dx, dz);
    }

    /** The side of an octagon's ring a cell lies on, looking in. */
    private static Direction inward(int dx, int dz) {
        return Math.abs(dx) > Math.abs(dz) ? dx < 0 ? EAST : WEST : dz < 0 ? SOUTH : NORTH;
    }

    public static final int WINDMILL_W = 17, WINDMILL_D = 17;

    /**
     * The smock mill: a battered stone base with the meal floor, a white timber tower tapering over the gallery with the
     * stones and the bins in it, a shingled cap, and the sails before it, their lowest tip a block over the gallery.
     */
    public static Medieval windmill(Medieval m, long seed) {
        return new TownFarms(m, seed).windmill();
    }

    private Medieval windmill() {
        int c = 8, cz = 9, axle = 15;
        // the base
        octagon(5, 7, false, (x, z) -> {
            boolean wall = rim(x, z, 5, 7);
            if (wall) rubble(c + x, -3, cz + z, c + x, 4, cz + z);
            else {
                put(c + x, -1, cz + z, noise(x, 0, z) < 60 ? "stone_bricks" : "polished_andesite");
                if (x == -4) rubble(c + x, 0, cz + z, c + x, 4, cz + z); // behind the stair
            }
        });
        octagon(6, 8, true, (x, z) -> {
            if (!oct(x, z, 5, 7) && !(x == 0 && z < 0)) put(c + x, 0, cz + z, stair("cobblestone", inward(x, z), false)); // a battered foot
        });
        // the gallery round the stone floor, on brackets
        octagon(6, 9, false, (x, z) -> {
            boolean in = oct(x, z, 4, 6);
            put(c + x, 5, cz + z, in ? FLOOR : "spruce_planks");
            if (!rim(x, z, 6, 9)) return;
            put(c + x, 6, cz + z, "dark_oak_fence");
            if (Math.abs(x) == 2 && Math.abs(z) == 6 || Math.abs(z) == 2 && Math.abs(x) == 6)
                put(c + x, 4, cz + z, "mechanical:library_bracket[facing=" + inward(x, z).getOpposite().getName() + "]");
        });
        // the tower: white boards between the eight corner posts, a timber at every floor
        int[][] shape = {{4, 6}, {4, 6}, {4, 6}, {4, 6}, {4, 5}, {4, 5}, {4, 5}, {4, 5}, {3, 4}, {3, 4}, {3, 4}};
        for (int i = 0; i < shape.length; i++) {
            int y = 6 + i, f = shape[i][0], s = shape[i][1];
            octagon(f, s, true, (x, z) -> {
                boolean corner = Math.abs(x) + Math.abs(z) == s && Math.max(Math.abs(x), Math.abs(z)) == f;
                put(c + x, y, cz + z, corner ? beam('y') : y == 9 || y == 14 ? beam(Math.abs(z) == f ? 'x' : Math.abs(x) == f ? 'z' : 'y')
                        : noise(x, y, z) < 72 ? LIME : "mechanical:lime_plaster");
            });
        }
        octagon(3, 4, false, (x, z) -> put(c + x, 9, cz + z, FLOOR));
        octagon(4, 5, true, (x, z) -> { // the weathering where the tower steps in
            if (!oct(x, z, 3, 4)) put(c + x, 14, cz + z, stair(SHINGLE, inward(x, z), false));
        });
        // the cap
        octagon(4, 6, false, (x, z) -> {
            if (!oct(x, z, 2, 3)) put(c + x, 17, cz + z, oct(x, z, 3, 4) ? SHINGLE : stair(SHINGLE, inward(x, z), false));
        });
        octagon(3, 4, false, (x, z) -> put(c + x, 18, cz + z, rim(x, z, 3, 4) ? stair(SHINGLE, inward(x, z), false) : SHINGLE));
        octagon(2, 3, false, (x, z) -> put(c + x, 19, cz + z, rim(x, z, 2, 3) ? stair(SHINGLE, inward(x, z), false) : SHINGLE));
        octagon(1, 1, false, (x, z) -> put(c + x, 20, cz + z, x == 0 && z == 0 ? SHINGLE : SHINGLE + "_slab"));
        put(c, 21, cz, "dark_oak_fence");
        put(c, 22, cz, "dark_oak_fence");
        for (int z = 4; z <= 5; z++) for (int x = -1; x <= 1; x++) put(c + x, x == 0 ? 17 : 16, z, x == 0 ? SHINGLE + "_slab" : stair(SHINGLE, x < 0 ? EAST : WEST, false)); // a hood over the windshaft
        // the fantail that turns the cap into the wind
        for (int x = c - 1; x <= c + 1; x += 2) {
            for (int z = cz + 3; z <= cz + 5; z++) put(x, 16, z, beam('z'));
            for (int y = 17; y <= 18; y++) put(x, y, cz + 5, "dark_oak_fence");
            put(x, 19, cz + 5, "dark_oak_fence");
        }
        put(c, 19, cz + 5, beam('x'));
        for (int dy = -2; dy <= 2; dy++)
            for (int dz = -2; dz <= 2; dz++)
                if ((dy != 0 || dz != 0) && (dy == 0 || dz == 0)) put(c, 19 + dy, cz + 5 + dz, "birch_trapdoor[open=true,facing=west]");
        sails(c, axle, 3);
        // the ways in: the meal door, the gallery's door behind
        int front = cz - 5;
        for (int x = c - 1; x <= c + 1; x++) for (int y = 0; y <= 2; y++) put(x, y, front, COPING);
        for (int x = c - 1; x <= c + 1; x++) put(x, 3, front - 1, stair(SHINGLE, SOUTH, false)); // a hood on two brackets
        for (int x = c - 1; x <= c + 1; x += 2) put(x, 2, front - 1, "mechanical:library_bracket[facing=north]");
        door(c, 0, front, "dark_oak", SOUTH, false);
        put(c, -1, front - 1, COPING);
        door(c, 6, cz + 4, "spruce", NORTH, false);
        window(c + 5, 1, cz, EAST);
        window(c - 3, 1, cz + 4, SOUTH);
        for (int s = -1; s <= 1; s += 2) window(c + 4 * s, 7, cz, s < 0 ? WEST : EAST);
        window(c, 7, cz - 4, NORTH);
        for (int s = -1; s <= 1; s += 2) window(c + 4 * s, 11, cz, s < 0 ? WEST : EAST);
        window(c, 11, cz + 4, SOUTH);
        // up from the meal floor along the west wall, on from the stones along the east
        put(c - 2, 0, cz - 3, stair("spruce", WEST, false));
        put(c - 3, 0, cz - 3, "spruce_planks");
        for (int k = 1; k <= 5; k++) {
            put(c - 3, k, cz - 3 + k, stair("spruce", SOUTH, false));
            if (k < 5) put(c - 3, 5, cz - 3 + k, "air");
            for (int y = 0; y < k; y++) put(c - 3, y, cz - 3 + k, "spruce_planks");
        }
        put(c + 2, 6, cz - 2, stair("spruce", EAST, false));
        put(c + 3, 6, cz - 2, "spruce_planks");
        for (int k = 1; k <= 3; k++) {
            put(c + 3, 6 + k, cz - 2 + k, stair("spruce", SOUTH, false));
            if (k < 3) put(c + 3, 9, cz - 2 + k, "air");
            for (int y = 6; y < 6 + k; y++) put(c + 3, y, cz - 2 + k, "spruce_planks");
        }
        for (int z = cz - 3; z <= cz + 1; z++) put(c - 2, 6, z, "spruce_fence"); // rails round the wells
        for (int z = cz - 1; z <= cz; z++) put(c + 2, 10, z, "spruce_fence");
        // the works: the brake wheel on the windshaft, the upright shaft, the stones under their hopper, the spout below
        for (int z = cz - 3; z <= cz; z++) put(c, axle, z, beam('z'));
        for (int x = -2; x <= 2; x++)
            for (int y = -2; y <= 2; y++)
                if (rim(x, y, 2, 3) || y == 0 && x != 0) put(c + x, axle + y, cz - 1, rim(x, y, 2, 3) ? "stripped_oak_wood" : "spruce_planks");
        for (int y = 7; y < axle; y++) put(c, y, cz, "stripped_spruce_log");
        for (int d = -1; d <= 1; d += 2) put(c + d, 13, cz, "stripped_oak_wood");
        put(c, 13, cz + 1, "stripped_oak_wood");
        for (int x = c; x <= c + 1; x++) for (int z = cz; z <= cz + 1; z++) put(x, 6, z, "polished_andesite");
        put(c + 1, 7, cz + 1, "hopper");
        put(c + 1, 8, cz + 1, "spruce_fence");
        put(c + 1, 7, cz, "polished_andesite_slab");
        put(c, 7, cz + 1, "polished_andesite_slab");
        put(c, 4, cz, "hopper");
        put(c, 3, cz, "spruce_fence");
        piece(c, 0, cz, "craft_barrel_new", NORTH, 0);
        // the stores and the miller's corner
        spot(c, 6, cz - 1, "miller", SOUTH);
        bed(c + 4, 0, cz - 2, NORTH, "white", "miller");
        piece(c + 4, 0, cz, "village_chest", WEST, 0);
        piece(c + 3, 0, cz + 3, "village_table", WEST, 0);
        piece(c + 3, 0, cz + 2, "village_stool", SOUTH, 0);
        for (int x = -2; x <= 1; x++) piece(c + x, 0, cz + 4, x % 2 == 0 ? "sacks" : "street_sacks", NORTH, x & 1);
        piece(c - 2, 0, cz + 3, "market_weigh_beam", NORTH, 0);
        piece(c + 2, 0, cz - 4, "market_sack_barrow", SOUTH, 0);
        piece(c - 1, 6, cz + 3, "street_sacks", EAST, 1);
        piece(c + 2, 6, cz + 3, "crate", WEST, 0);
        for (int x = -1; x <= 1; x++) piece(c + x, 10, cz + 3, "sacks", NORTH, 0);
        piece(c - 3, 10, cz, "street_sacks", EAST, 2);
        piece(c - 3, 10, cz + 1, "street_sacks", EAST, 0);
        piece(c - 1, 10, cz - 3, "crate", SOUTH, 0);
        lantern(c + 2, 4, cz);
        lantern(c - 1, 8, cz + 1);
        lantern(c + 1, 12, cz + 1);
        // before the door
        piece(c + 2, 1, front - 1, "street_wall_lantern", NORTH, 0);
        piece(c + 3, 0, front - 1, "street_sacks", NORTH, 1);
        piece(c - 3, 0, front - 1, "street_barrels", NORTH, 1);
        return m;
    }

    /** Four lattice sails on their stocks in the plane z, the hub at x,y. */
    private void sails(int x, int y, int z) {
        for (int dx = -8; dx <= 8; dx++)
            for (int dy = -8; dy <= 8; dy++)
                for (int k = 0; k < 4; k++) {
                    int u = k == 0 ? dx : k == 1 ? dy : k == 2 ? -dx : -dy, v = k == 0 ? dy : k == 1 ? -dx : k == 2 ? -dy : dx;
                    if (u < 1) continue;
                    if (v == 0) put(x + dx, y + dy, z, u <= 4 ? beam(k % 2 == 0 ? 'x' : 'y') : "dark_oak_fence");
                    else if (u >= 3 && v >= 1 && v <= 2) put(x + dx, y + dy, z, "birch_trapdoor[open=true,facing=north]"); // cloth in its frame
                }
        put(x, y, z, beam('z'));
        put(x, y, z - 1, "dark_oak_button[face=wall,facing=north]");
        for (int k = 1; k <= 3; k++) put(x, y, z + k, beam('z'));
    }

    // ---- the watermill ----

    public static final int WATERMILL_W = 18, WATERMILL_D = 14;

    /**
     * The watermill on its brook: the bank at z 14, the undershot wheel at z 15 and 16 with its outer bearing at z 17. The
     * grain mill is a stone and timber house of three floors with the gear, the stones and the bins; the sawmill an open
     * boarded hall over the log on its carriage. Either way the household lives in the low wing at the left.
     */
    public static Medieval watermill(Medieval m, long seed, boolean saw) {
        return new TownFarms(m, seed).watermill(saw);
    }

    private static final String TILES = "mechanical:capital_roof_tiles_umber";

    private Medieval watermill(boolean saw) {
        int cx = 11;
        // the wing: one room under its own roof
        rubble(1, -3, 5, 6, 3, 12);
        box(2, -1, 6, 5, -1, 11, FLOOR);
        air(2, 0, 6, 5, 3, 11);
        int[] low = roof(true, 0, 6, 4, 13, 3, EVEN, TILES, OAK);
        for (int i = 1; i < 9; i++) for (int h = 4; h < low[i]; h++) rubble(1, h, 4 + i);
        rubble(0, -3, 7, 0, 3, 9); // the chimney breast outside, stepped in to the stack
        rubble(0, 4, 8, 0, 8, 8);
        for (int z = 7; z <= 9; z += 2) put(0, 4, z, stair("cobblestone", z == 7 ? SOUTH : NORTH, false));
        put(0, 9, 8, "mechanical:capital_chimney_pot");
        hearth(2, 0, 8, EAST);
        door(3, 0, 5, "spruce", SOUTH, false);
        put(3, -1, 4, COPING);
        window(5, 1, 5, NORTH);
        window(3, 1, 12, SOUTH);
        piece(3, 0, 8, "cooking_pot", EAST, 0);
        piece(2, 0, 6, "village_firewood", EAST, 0);
        piece(5, 0, 7, "village_table", WEST, 0);
        piece(5, 0, 8, "village_stool", NORTH, 0);
        piece(5, 0, 6, "village_chair", SOUTH, 0);
        lantern(4, 3, 8);
        for (int z = 6; z <= 11; z++) put(4, 4, z, beam('z'));
        String who = saw ? "sawyer" : "miller";
        bed(2, 0, 11, SOUTH, "brown", who);
        if (saw) bed(4, 0, 11, SOUTH, "gray", who);
        else piece(4, 0, 11, "village_dresser", NORTH, 0);
        if (saw) sawHall(cx);
        else grainHouse(cx);
        // the wheel: two rims, floats between and past them, eight arms; its axle into the house and out to a bearing in the brook
        for (int dx = -4; dx <= 4; dx++)
            for (int dy = -4; dy <= 4; dy++) {
                double d = Math.hypot(dx, dy);
                for (int z = 15; z <= 16; z++) {
                    if (d >= 2.6 && d < 3.6) put(cx + dx, 1 + dy, z, OAK);
                    else if (d >= 3.6 && d < 4.6 && (dx + dy) % 2 == 0) put(cx + dx, 1 + dy, z, "spruce_planks"); // the floats, every other cell
                    else if (d > 0 && d < 2.6 && (dx == 0 || dy == 0 || Math.abs(dx) == Math.abs(dy)))
                        put(cx + dx, 1 + dy, z, dx == 0 ? beam('y') : dy == 0 ? beam('x') : "dark_oak_fence");
                }
            }
        for (int z = 12; z <= 17; z++) put(cx, 1, z, "stripped_dark_oak_log[axis=z]");
        for (int x = cx - 1; x <= cx + 1; x += 2) post(x, -4, 1, 17);
        for (int x = cx - 1; x <= cx + 1; x++) put(x, 0, 17, beam('x'));
        return m;
    }

    private void grainHouse(int cx) {
        // stone below, timber above leaning out over the yard, the bins in the roof
        rubble(6, -3, 2, 16, 3, 13);
        for (int x = 6; x <= 16; x += 10) for (int z = 2; z <= 13; z += 11) for (int y = 0; y <= 3; y++) put(x, y, z, COPING);
        box(7, -1, 3, 15, -1, 12, "polished_andesite");
        for (int x = 7; x <= 15; x++) for (int z = 3; z <= 12; z++) if (noise(x, 5, z) < 70) put(x, -1, z, "stone_bricks");
        air(7, 0, 3, 15, 3, 12);
        box(6, 4, 1, 16, 4, 13, FLOOR);
        for (int x = 6; x <= 16; x++) for (int z : new int[] {1, 13}) put(x, 4, z, beam('x'));
        for (int z = 2; z <= 12; z++) for (int x : new int[] {6, 16}) put(x, 4, z, beam('z'));
        for (int x = 6; x <= 16; x += 2) put(x, 3, 1, "mechanical:library_bracket[facing=north]");
        for (int z : new int[] {1, 13}) {
            frame(6, 5, z, 4, z == 1 ? NORTH : SOUTH, 0, 1);
            frame(13, 5, z, 4, z == 1 ? NORTH : SOUTH, 0, 1);
            frame(10, 5, z, 3, z == 1 ? NORTH : SOUTH, 0, 0);
        }
        for (int x : new int[] {6, 16}) frame(x, 5, 1, 13, x == 6 ? WEST : EAST, 0, 2, 1, 2, 0);
        for (int x : new int[] {6, 16}) for (int z : new int[] {1, 13}) post(x, 5, 8, z);
        box(7, 9, 2, 15, 9, 12, FLOOR);
        int[] under = roof(false, 0, 14, 5, 17, 8, STEEP, TILES, OAK);
        for (int z : new int[] {1, 13}) gable(false, z, 5, under, 9, 0, null);
        // the meal door under its hood, windows either side
        door(cx, 0, 2, "dark_oak", SOUTH, false);
        for (int x = cx - 1; x <= cx + 1; x++) for (int y = 0; y <= 2; y++) if (x != cx || y == 2) put(x, y, 2, COPING);
        put(cx, -1, 1, COPING);
        window(8, 1, 2, NORTH);
        window(14, 1, 2, NORTH);
        window(16, 1, 5, EAST);
        window(16, 1, 9, EAST);
        piece(cx + 2, 2, 1, "street_wall_lantern", NORTH, 0);
        // the loading door and its hoist
        for (int y = 10; y <= 11; y++) put(cx, y, 1, "spruce_trapdoor[open=true,facing=north]");
        for (int z = 0; z <= 3; z++) put(cx, 13, z, beam('z'));
        for (int y = 11; y <= 12; y++) put(cx, y, 0, "iron_chain");
        piece(cx, 10, 0, "crate", NORTH, 0);
        for (int x = cx - 2; x <= cx + 2; x += 4) window(x, 10, 13, SOUTH);
        // the gear: pit wheel, wallower, upright shaft, the spur wheel under the bins, two pairs of stones
        for (int dx = -2; dx <= 2; dx++) for (int dy = -1; dy <= 2; dy++) if (rim(dx, dy, 2, 3)) put(cx + dx, 1 + dy, 12, "stripped_oak_wood");
        for (int y = 0; y <= 12; y++) put(cx, y, 10, "stripped_spruce_log");
        for (int[] d : new int[][] {{-1, 10}, {1, 10}, {0, 11}, {0, 9}}) put(cx + d[0], 3, d[1], "stripped_oak_wood");
        for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (rim(dx, dz, 2, 3) || dx == 0 ^ dz == 0) put(cx + dx, 8, 10 + dz, rim(dx, dz, 2, 3) ? "stripped_oak_wood" : "spruce_fence");
        for (int x : new int[] {8, 13}) {
            for (int dx = 0; dx <= 1; dx++) for (int z = 10; z <= 11; z++) {
                put(x + dx, 5, z, "polished_andesite");
                if (z == 11) put(x + dx, 6, z, "polished_andesite_slab");
            }
            int in = x == 8 ? 9 : 13, out = x == 8 ? 8 : 14;
            put(out, 6, 10, "hopper");
            put(out, 7, 10, "spruce_fence");
            put(out, 8, 10, "spruce_fence");
            put(in, 6, 10, "spruce_fence");
            put(in, 7, 10, "spruce_fence");
            put(out, 3, 10, "spruce_trapdoor[half=top]");
            piece(out, 0, 10, "craft_barrel_new", NORTH, 0); // the meal comes down into these
        }
        // stairs: up the west wall, then up the middle of the stone floor
        for (int k = 0; k <= 4; k++) {
            put(7, k, 4 + k, stair("spruce", SOUTH, false));
            for (int y = 0; y < k; y++) put(7, y, 4 + k, "spruce_planks");
            if (k < 4) put(7, 4, 4 + k, "air");
            put(13, 5 + k, 3 + k, stair("spruce", SOUTH, false));
            for (int y = 5; y < 5 + k; y++) put(13, y, 3 + k, "spruce_planks");
            if (k < 4) put(13, 9, 3 + k, "air");
        }
        for (int z = 4; z <= 7; z++) put(8, 5, z, "spruce_fence");
        for (int z = 3; z <= 6; z++) for (int x = 12; x <= 14; x += 2) put(x, 10, z, "spruce_fence");
        door(6, 0, 10, "spruce", WEST, false); // through to the wing
        // the stores
        piece(9, 0, 3, "street_sacks", SOUTH, 0);
        piece(13, 0, 3, "market_sack_barrow", SOUTH, 0);
        piece(14, 0, 3, "sacks", SOUTH, 0);
        for (int z = 4; z <= 12; z++) if (z % 4 != 1) piece(15, 0, z, z % 2 == 0 ? "sacks" : "street_sacks", WEST, z % 3);
        piece(12, 0, 6, "market_weigh_table", NORTH, 0);
        piece(8, 0, 12, "crate", NORTH, 0);
        piece(7, 0, 12, "street_barrels", NORTH, 1);
        piece(8, 5, 2, "crate", SOUTH, 0);
        piece(9, 5, 2, "street_sacks", SOUTH, 1);
        piece(7, 5, 12, "street_sacks", EAST, 2);
        piece(15, 5, 4, "village_chest", WEST, 0);
        piece(15, 5, 12, "sacks", WEST, 0);
        for (int x = 9; x <= 13; x++) if (x != cx) piece(x, 10, 12, x % 2 == 0 ? "sacks" : "street_sacks", NORTH, x % 3);
        piece(9, 10, 8, "sacks", EAST, 0);
        piece(9, 10, 9, "street_sacks", EAST, 1);
        piece(9, 10, 5, "crate", EAST, 0);
        lantern(cx, 3, 6);
        lantern(10, 8, 5);
        lantern(12, 12, 9);
        put(12, 13, 9, beam('x'));
        spot(9, 5, 9, "miller", SOUTH);
        // the yard
        piece(14, 0, 1, "street_sacks", NORTH, 0);
        piece(15, 0, 1, "street_sacks", NORTH, 1);
        piece(7, 0, 1, "street_handcart", NORTH, 3);
    }

    private void sawHall(int cx) {
        rubble(6, -3, 4, 16, -1, 13);
        for (int x = 7; x <= 15; x++) for (int z = 4; z <= 12; z++)
            put(x, -1, z, Math.abs(x - cx) <= 1 + noise(x, 1, z) % 3 && z >= 5 ? "mechanical:arena_sand[kind=2]" : EARTH); // sawdust round the bench
        rubble(6, 0, 13, 16, 1, 13);
        box(7, 2, 13, 15, 5, 13, BOARDS);
        box(6, 4, 5, 6, 5, 12, BOARDS);
        for (int x : new int[] {6, 9, 13, 16}) {
            post(x, 0, 5, 4);
            for (int side = -1; side <= 1; side += 2)
                if (x + side > 6 && x + side < 16) put(x + side, 5, 4, "mechanical:library_bracket[facing=" + (side < 0 ? "west" : "east") + "]");
        }
        for (int z : new int[] {4, 8, 13}) {
            post(16, 0, 5, z);
            post(6, 4, 5, z);
            for (int x = 6; x <= 16; x++) put(x, 6, z, beam('x'));
            for (int side = -1; side <= 1; side += 2)
                if (z + side > 4 && z + side < 13) put(16, 5, z + side, "mechanical:library_bracket[facing=" + (side < 0 ? "north" : "south") + "]");
        }
        for (int z = 4; z <= 13; z++) for (int x : new int[] {6, 16}) put(x, 6, z, beam('z'));
        int[] under = roof(false, 3, 14, 5, 17, 6, EVEN, SHINGLE, OAK);
        for (int z : new int[] {4, 13}) {
            gable(false, z, 5, under, 7, 0, BOARDS);
            for (int x = cx - 1; x <= cx + 1; x++) for (int y = 8; y <= 9; y++) put(x, y, z, "mechanical:market_louvre");
        }
        for (int x = 9; x <= 13; x += 4) window(x, 3, 13, SOUTH);
        // the log on its carriage, half sawn through, and the saw's frame over it, driven by a rocker from the crank
        for (int z = 3; z <= 11; z++) put(cx, 0, z, z % 2 == 1 ? "spruce_slab[type=top]" : beam('z'));
        for (int z = 3; z <= 7; z++) put(cx, 1, z, "spruce_log[axis=z]");
        for (int z = 9; z <= 10; z++) put(cx, 1, z, "mechanical:pine_slab");
        for (int x = cx - 2; x <= cx + 2; x += 4) post(x, 0, 4, 8);
        for (int x = cx - 2; x <= cx + 2; x++) put(x, 5, 8, beam('x'));
        for (int y = 1; y <= 4; y++) {
            put(cx - 1, y, 8, "spruce_fence");
            put(cx + 1, y, 8, "spruce_fence");
            put(cx, y, 8, y == 4 ? "spruce_planks" : "iron_bars");
        }
        for (int z = 9; z <= 12; z++) put(cx, 5, z, beam('z'));
        for (int y = 2; y <= 4; y++) put(cx, y, 12, "dark_oak_fence");
        spot(cx - 1, 0, 6, "sawyer", EAST);
        spot(cx + 1, 0, 5, "sawyer", WEST);
        door(6, 0, 10, "spruce", WEST, false);
        // sawn planks under the roof, tools, the next logs in the yard
        for (int z = 10; z <= 12; z++) {
            for (int x = 14; x <= 15; x++) for (int y = 0; y <= (z == 10 ? 0 : 1); y++) put(x, y, z, y == 0 ? "mechanical:pine_planks" : x == 14 ? "spruce_slab" : "mechanical:order_planks");
        }
        piece(8, 0, 12, "craft_plank_stack", NORTH, 0);
        piece(9, 0, 12, "craft_plank_stack", NORTH, 1);
        piece(7, 0, 12, "craft_tool_rack", NORTH, 0);
        piece(7, 0, 8, "craft_workbench", EAST, 0);
        piece(7, 0, 7, "craft_sawhorse", EAST, 0);
        piece(15, 0, 6, "craft_grindstone", WEST, 0);
        piece(15, 0, 5, "eastmarket_wood_shelf", WEST, 0);
        lantern(8, 5, 8);
        lantern(14, 5, 8);
        logs(12, 0, 5, true);
        for (int x = 6; x <= 8; x++) {
            put(x, 0, 1, "mechanical:pine_planks");
            put(x, 0, 2, "mechanical:pine_planks");
            if (x > 6) put(x, 1, 2, "spruce_slab");
        }
    }

    /** A pile of felled logs three wide and two high, n long from x,z along x or z. */
    private void logs(int x, int z, int n, boolean alongX) {
        for (int i = 0; i < n; i++)
            for (int k = 0; k < 4; k++) {
                int row = k == 3 ? 1 : k, y = k == 3 ? 1 : 0;
                if (i == 0 && noise(x, k, z) < 40 || k == 3 && i == n - 1) continue; // not all the same length
                put(alongX ? x + i : x + row, y, alongX ? z + row : z + i, (noise(k, x, z) < 50 ? "spruce_log" : "oak_log") + "[axis=" + (alongX ? "x" : "z") + "]");
            }
    }

    // ---- the farm's buildings ----

    public static final int BARN_W = 15, BARN_D = 19;

    /**
     * The great barn: weatherboards between oak posts on a rubble plinth with buttresses, under a steep thatch that comes
     * down low; cart doors in the gable, the threshing floor down the middle between the bays, the hayloft at the back.
     */
    public static Medieval barn(Medieval m, long seed) {
        return new TownFarms(m, seed).barn();
    }

    private Medieval barn() {
        int c = 7;
        rubble(1, -3, 1, 13, 1, 17);
        for (int x = 2; x <= 12; x++) for (int z = 2; z <= 16; z++) {
            boolean way = Math.abs(x - c) <= 2;
            put(x, -1, z, way ? "mechanical:rammed_earth" : noise(x, 0, z) < 30 ? "hay_block" : EARTH);
        }
        air(2, 0, 2, 12, 5, 16);
        for (int z = 1; z <= 17; z++) for (int x : new int[] {1, 13}) {
            boolean post = z % 4 == 1;
            for (int y = 2; y <= 4; y++) put(x, y, z, post ? beam('y') : y == 3 && z % 4 == 3 ? "mechanical:market_louvre" : BOARDS);
            put(x, 5, z, beam('z'));
            if (!post || z == 1 || z == 17) continue;
            int out = x == 1 ? 0 : 14; // a buttress against every post, under the eaves
            rubble(out, -3, z, out, 2, z);
            put(out, 3, z, stair("cobblestone", x == 1 ? EAST : WEST, false));
        }
        for (int z : new int[] {1, 17}) for (int x = 1; x <= 13; x++) {
            boolean post = x == 1 || x == 4 || x == 10 || x == 13;
            for (int y = 2; y <= 4; y++) put(x, y, z, post ? beam('y') : BOARDS);
            put(x, 5, z, beam('x'));
        }
        boolean desert = m.style == Medieval.Style.DESERT; // there a low pitch, its thatch tiles (TownStyle)
        int[] under = roof(false, 0, 18, 0, 14, 5, desert ? EVEN : STEEP, THATCH, THATCH);
        for (int z : new int[] {1, 17}) {
            gable(false, z, 0, under, 6, 0, BOARDS);
            for (int x : new int[] {4, 10}) post(x, 6, under[x] - 1, z);
            for (int x = 4; x <= 10; x++) put(x, 9, z, beam('x'));
            put(c, desert ? under[c] - 1 : 12, z, "mechanical:market_louvre");
        }
        // the cart doors, their leaves folded back, and the hay door with its hoist over them
        for (int x = c - 2; x <= c + 2; x++) {
            for (int y = 0; y <= 4; y++) put(x, y, 1, "air");
            put(x, -1, 1, "mechanical:rammed_earth");
            put(x, -1, 0, EARTH);
        }
        for (int x : new int[] {c - 3, c + 3}) {
            post(x, 0, 4, 1);
            put(x < c ? x + 1 : x - 1, 4, 1, "mechanical:library_bracket[facing=" + (x < c ? "east" : "west") + "]");
            for (int k = 0; k <= 1; k++) for (int y = 0; y <= 4; y++) put(x < c ? x - k : x + k, y, 0, "spruce_trapdoor[open=true,facing=north]");
        }
        for (int x = c - 1; x <= c + 1; x++) for (int y = 6; y <= 8; y++) put(x, y, 1, x == c ? "spruce_trapdoor[open=true,facing=north]" : beam('y'));
        put(c, 6, 1, "spruce_trapdoor[open=true,facing=north]");
        for (int z = 0; z <= 2; z++) put(c, 10, z, beam('z'));
        for (int y = 8; y <= 9; y++) put(c, y, 0, "iron_chain");
        piece(c, 7, 0, "archery_straw_bale", NORTH, 0);
        door(c, 0, 17, "spruce", SOUTH, false);
        for (int x = c - 1; x <= c + 1; x += 2) post(x, 0, 2, 17);
        put(c, 2, 17, beam('x'));
        // the posts along the threshing floor, braced to the tie beams
        for (int z = 5; z <= 13; z += 4) {
            for (int x = 2; x <= 12; x++) put(x, 5, z, beam('x'));
            for (int x : new int[] {4, 10}) {
                post(x, 0, 8, z);
                put(x < c ? 5 : 9, 4, z, "mechanical:library_bracket[facing=" + (x < c ? "east" : "west") + "]");
            }
            for (int x = 5; x <= 9; x++) put(x, 8, z, beam('x'));
        }
        // the loft over the back bays, its stair along the west wall
        for (int x = 2; x <= 12; x++) for (int z = 11; z <= 16; z++) put(x, 4, z, z == 11 ? beam('x') : FLOOR);
        for (int x = 4; x <= 12; x++) put(x, 5, 11, x == 4 || x == 10 ? beam('y') : "spruce_fence");
        for (int z = 12; z <= 16; z++) for (int x : new int[] {3, 4, 10, 11}) put(x, 5, z, "air");
        for (int x : new int[] {4, 10}) post(x, 5, 8, 13);
        for (int k = 0; k <= 4; k++) {
            put(2, k, 7 + k, stair("spruce", SOUTH, false));
            for (int y = 0; y < k; y++) put(2, y, 7 + k, "spruce_planks");
        }
        // hay in the loft and in the bays, sheaves on the threshing floor, the cart just in
        for (int x = 5; x <= 12; x++) for (int z = 14; z <= 16; z++) {
            int high = (z - 13) + (noise(x, 2, z) < 45 ? 1 : 0) - (x > 9 ? 2 : 0);
            for (int y = 5; y < 5 + high; y++) if (clear(x, y, z)) put(x, y, z, "hay_block[axis=" + (noise(x, y, z) < 50 ? "x" : "z") + "]");
        }
        piece(5, 5, 12, "hay", NORTH, 2);
        piece(11, 5, 13, "hay", WEST, 0);
        for (int z = 6; z <= 10; z++) for (int x = 11; x <= 12; x++) {
            if (z == 9) continue;
            for (int y = 0; y <= (x == 12 ? 2 : 0) - (z == 10 ? 1 : 0); y++) put(x, y, z, "hay_block[axis=" + (noise(x, y, z) < 50 ? "y" : "z") + "]");
        }
        piece(12, 0, 9, "hay", WEST, 1);
        piece(11, 0, 9, "hay", WEST, 3);
        for (int z = 12; z <= 16; z++) piece(12, 0, z, z % 2 == 0 ? "sacks" : "street_sacks", WEST, z % 3);
        for (int z = 13; z <= 16; z++) piece(2, 0, z, z % 2 == 0 ? "archery_straw_bale" : "hay", EAST, 1);
        piece(3, 0, 16, "street_barrels", NORTH, 1);
        piece(11, 0, 16, "crate", NORTH, 0);
        piece(2, 0, 2, "craft_tool_rack", EAST, 0);
        piece(2, 0, 3, "wheelbarrow", EAST, 0);
        piece(2, 0, 5, "craft_grindstone", EAST, 0);
        piece(12, 0, 2, "market_cart", NORTH, 2);
        piece(12, 0, 3, "market_cart", NORTH, 3);
        piece(5, 0, 10, "hay", NORTH, 3); // off the farmer's line (he stands at c, 9 facing west): his hoe came down in it
        piece(9, 0, 8, "hay", NORTH, 2);
        piece(8, 0, 11, "hay", EAST, 3);
        spot(c, 0, 9, "farmer", WEST);
        lantern(c, 4, 5);
        lantern(c, 3, 11);
        lantern(c, 7, 13);
        return m;
    }

    public static final int COWHOUSE_W = 18, COWHOUSE_D = 10;

    /** The cowhouse: an open-fronted byre with its stalls along the back, and the whitewashed dairy at the right end. */
    public static Medieval cowhouse(Medieval m, long seed) {
        return new TownFarms(m, seed).cowhouse();
    }

    private Medieval cowhouse() {
        rubble(1, -3, 1, 16, 3, 8);
        for (int x = 2; x <= 15; x++) for (int z = 2; z <= 7; z++)
            put(x, -1, z, x >= 12 ? (x + z) % 2 == 0 ? "polished_andesite" : COPING : z >= 5 && noise(x, 0, z) < 45 ? "hay_block" : z == 4 ? "cobblestone" : EARTH);
        air(2, 0, 2, 10, 3, 7);
        air(12, 0, 2, 15, 3, 7);
        // the byre's front: posts on a low wall, a wide way in
        for (int x = 2; x <= 10; x++) {
            boolean post = x == 4 || x == 7 || x == 10;
            for (int y = 1; y <= 2; y++) put(x, y, 1, post ? beam('y') : "air");
            put(x, 3, 1, beam('x'));
            if (x == 5 || x == 6) put(x, 0, 1, "air");
            else if (post) put(x, 0, 1, beam('y'));
            else put(x, 1, 1, "cobblestone_slab");
        }
        for (int x : new int[] {4, 7, 10}) for (int side = -1; side <= 1; side += 2)
            if (x + side < 10) put(x + side, 2, 1, "mechanical:library_bracket[facing=" + (side < 0 ? "west" : "east") + "]");
        put(5, -1, 1, "cobblestone");
        put(6, -1, 1, "cobblestone");
        int[] under = roof(true, 0, 17, 0, 9, 3, STEEP, TILES, OAK);
        for (int x : new int[] {1, 16}) gable(true, x, 0, under, 4, 0, null);
        for (int x : new int[] {1, 16}) window(x, 5, 4, x == 1 ? WEST : EAST);
        for (int z = 2; z <= 7; z++) for (int h = 4; h < under[z]; h++) put(11, h, z, PLASTER);
        for (int x = 2; x <= 15; x++) if (x % 3 == 1) for (int z = 2; z <= 7; z++) put(x, 4, z, beam('z'));
        dormer(5, 4, 1, 3, TILES, OAK, true); // the hay goes up here
        dormer(13, 4, 1, 3, TILES, OAK, false);
        for (int x : new int[] {3, 6, 9}) put(x, 2, 8, "mechanical:market_louvre");
        // a little dormer vent on the ridge
        for (int x = 5; x <= 7; x++) for (int z = 4; z <= 5; z++) {
            put(x, 9, z, "mechanical:market_louvre");
            put(x, 10, z, stair(TILES, z == 4 ? SOUTH : NORTH, false));
        }
        // three stalls: partitions, racks and troughs at the back wall
        for (int x = 4; x <= 10; x += 3) if (x < 10) for (int z = 5; z <= 7; z++) piece(x, 0, z, "stall", NORTH, z == 5 ? 1 : 0);
        for (int x : new int[] {2, 5, 8}) {
            piece(x, 0, 7, "hay_rack", NORTH, 0);
            piece(x + 1, 0, 7, "trough", NORTH, 0);
        }
        piece(10, 0, 7, "hay", NORTH, 1);
        piece(10, 0, 6, "hay", NORTH, 0);
        piece(10, 0, 2, "wheelbarrow", WEST, 0);
        piece(2, 0, 2, "temple_bucket", SOUTH, 0);
        piece(3, 0, 2, "hay", SOUTH, 2);
        piece(9, 0, 5, "village_stool", NORTH, 0);
        spot(8, 0, 5, "milker", EAST);
        lantern(7, 3, 3);
        // the dairy: door, whitewash, churns, cheeses, the pans on their bench
        for (int x = 12; x <= 15; x++) for (int y = 1; y <= 3; y++) for (int z : new int[] {1, 8}) put(x, y, z, y == 3 ? beam('x') : LIME);
        for (int z = 2; z <= 7; z++) for (int y = 1; y <= 3; y++) put(16, y, z, y == 3 ? beam('z') : LIME);
        for (int z : new int[] {1, 8}) post(16, 1, 3, z);
        for (int z = 2; z <= 7; z++) for (int y = 0; y <= 3; y++) put(11, y, z, LIME);
        door(13, 0, 1, "oak", SOUTH, false);
        put(13, -1, 0, COPING);
        door(11, 0, 3, "oak", EAST, false);
        window(15, 1, 1, NORTH);
        window(16, 1, 5, EAST);
        window(13, 1, 8, SOUTH);
        for (int x = 12; x <= 15; x++) piece(x, 0, 7, x == 13 ? "market_counter_cheese" : x == 15 ? "market_cheese_shelf" : "craft_barrel_new", NORTH, 0);
        piece(15, 0, 6, "market_cheese_shelf", WEST, 0);
        piece(15, 0, 4, "worktable", WEST, 0);
        piece(15, 0, 3, "temple_bucket", WEST, 0);
        piece(12, 0, 5, "craft_barrel_new", EAST, 0); // the churn and its plunger
        put(12, 1, 5, "spruce_fence");
        piece(15, 0, 2, "larder", WEST, 0);
        spot(13, 0, 5, "milker", WEST);
        lantern(13, 3, 4);
        // outside
        piece(12, 0, 0, "temple_bucket", NORTH, 0);
        piece(16, 0, 0, "craft_barrel_new", NORTH, 0);
        piece(1, 0, 0, "stables_manure", NORTH, 0);
        piece(8, 0, 0, "street_trough", NORTH, 0);
        piece(9, 1, 0, "street_wall_lantern", NORTH, 0);
        return m;
    }

    public static final int HENHOUSE_W = 7, HENHOUSE_D = 6;

    /** The henhouse: a boarded loft on staddle stones under thatch, its ladder for the hens, nest boxes and a fenced scrape before it. */
    public static Medieval henhouse(Medieval m, long seed) {
        return new TownFarms(m, seed).henhouse();
    }

    private Medieval henhouse() {
        for (int x = 1; x <= 5; x += 2) for (int z = 2; z <= 4; z += 2) {
            put(x, -1, z, "cobblestone");
            put(x, 0, z, "mechanical:dry_stone_wall");
        }
        box(1, 1, 2, 5, 1, 4, "spruce_planks");
        box(1, 2, 2, 5, 3, 4, BOARDS);
        for (int x : new int[] {1, 5}) for (int z : new int[] {2, 4}) post(x, 1, 3, z);
        air(2, 2, 3, 4, 3, 3);
        int[] under = roof(true, 0, 6, 1, 5, 3, EVEN, THATCH, THATCH);
        for (int x : new int[] {1, 5}) gable(true, x, 1, under, 4, 0, BOARDS);
        for (int x : new int[] {1, 5}) put(x, 4, 3, "mechanical:market_louvre");
        for (int x = 2; x <= 4; x++) put(x, 2, 3, "mechanical:castle_slum_chicken_coop[facing=north,part=1]");
        // the hens' door and their ladder, the egg hatch
        put(2, 2, 2, "spruce_trapdoor[open=true,facing=north]");
        put(2, 1, 1, stair("spruce", SOUTH, false));
        put(2, 0, 1, stair("spruce", NORTH, true));
        put(2, 0, 0, stair("spruce", SOUTH, false));
        put(4, 2, 2, "spruce_trapdoor[open=true,facing=north]");
        spot(4, 0, 1, "hen_keeper", SOUTH);
        // the scrape
        for (int x = 0; x <= 6; x++) for (int z = 0; z <= 5; z++) if (noise(x, 0, z) < 55) put(x, -1, z, noise(x, 1, z) < 60 ? EARTH : "coarse_dirt");
        for (int z = 0; z <= 5; z++) for (int x : new int[] {0, 6}) put(x, 0, z, "mechanical:wattle");
        for (int x = 1; x <= 5; x++) put(x, 0, 5, "mechanical:wattle");
        for (int x : new int[] {0, 1, 3, 6}) put(x, 0, 0, "mechanical:wattle");
        put(5, 0, 0, "spruce_fence_gate[facing=north,open=true]");
        put(4, 0, 0, "mechanical:wattle");
        put(2, 0, 3, "mechanical:feeding_trough[food=true]");
        put(4, 0, 3, "hay_block[axis=x]");
        return m;
    }

    public static final int SHEEPFOLD_W = 16, SHEEPFOLD_D = 12;

    /** The sheepfold: a thatched shelter open to a yard within dry stone walls, hay racks, the shearing stool and a lambing pen. */
    public static Medieval sheepfold(Medieval m, long seed) {
        return new TownFarms(m, seed).sheepfold();
    }

    private Medieval sheepfold() {
        for (int x = 0; x <= 15; x++) for (int z = 0; z <= 5; z++) { // the yard, trodden bare toward the gate and the shelter
            if (noise(x, 0, z) < 25 + z * 9) put(x, -1, z, noise(x, 1, z) < 50 ? EARTH : "coarse_dirt");
            if ((z == 0 || x == 0 || x == 15) && x != 7 && x != 8) {
                put(x, -1, z, "cobblestone");
                put(x, 0, z, "mechanical:dry_stone_wall");
            }
        }
        for (int x : new int[] {6, 9}) {
            put(x, 0, 0, "mechanical:fieldstone");
            put(x, 1, 0, "cobblestone_slab");
        }
        for (int x = 7; x <= 8; x++) put(x, 0, 0, "spruce_fence_gate[facing=north,open=true]");
        // the shelter
        rubble(0, -3, 6, 15, -1, 11);
        rubble(0, 0, 11, 15, 2, 11);
        for (int x : new int[] {0, 15}) rubble(x, 0, 6, x, 2, 10);
        for (int x = 1; x <= 14; x++) for (int z = 6; z <= 10; z++) put(x, -1, z, noise(x, 3, z) < 35 ? "hay_block" : EARTH);
        for (int x = 0; x <= 15; x++) {
            put(x, 3, 6, beam('x'));
            put(x, 3, 11, beam('x'));
            if (x % 5 != 0) continue;
            rubble(x, 0, 6);
            post(x, 1, 2, 6);
            for (int z = 7; z <= 10; z++) put(x, 3, z, beam('z'));
            for (int side = -1; side <= 1; side += 2)
                if (x + side > 0 && x + side < 15) put(x + side, 2, 6, "mechanical:library_bracket[facing=" + (side < 0 ? "west" : "east") + "]");
        }
        int[] under = roof(true, -1, 16, 5, 12, 3, EVEN, THATCH, THATCH);
        for (int x : new int[] {0, 15}) gable(true, x, 5, under, 4, 0, BOARDS);
        for (int x = 2; x <= 8; x += 2) piece(x, 0, 10, "hay_rack", NORTH, 0);
        piece(9, 0, 10, "hay", NORTH, 1);
        piece(1, 0, 8, "trough", EAST, 0);
        // the lambing pen behind hurdles, the shearing stool and its wool
        for (int z = 7; z <= 10; z++) if (z != 8) piece(11, 0, z, "slum_hurdle", EAST, 0);
        for (int x = 12; x <= 14; x++) piece(x, 0, 6, "slum_hurdle", NORTH, 0);
        piece(14, 0, 10, "hay_rack", NORTH, 0);
        piece(12, 0, 10, "hay", NORTH, 0);
        piece(14, 0, 8, "trough", WEST, 0);
        piece(8, 0, 8, "village_stool", NORTH, 0);
        piece(9, 0, 7, "craft_wool_baskets", NORTH, 0);
        piece(1, 0, 10, "craft_tool_rack", EAST, 0);
        // the yard
        for (int x : new int[] {3, 4, 11, 12}) piece(x, 0, 3, "market_hay_rack", NORTH, 0);
        piece(1, 0, 2, "street_trough", EAST, 0);
        piece(14, 0, 2, "hay", WEST, 1);
        piece(14, 0, 3, "wheelbarrow", WEST, 0);
        spot(4, 0, 2, "shepherd", SOUTH);
        for (int x = 5; x <= 10; x += 5) lantern(x + (x == 5 ? 2 : -2), 2, 6);
        return m;
    }

    public static final int FARMHOUSE_W = 13, FARMHOUSE_D = 11;

    /**
     * A farmer's cottage, long and low under thatch: the one living room with its hearth, and the beds up under the roof.
     * {@code look} 0 daub between oak posts, 1 stone with dressed quoins, 2 whitewash over a tarred foot (that one mirrored).
     */
    public static Medieval farmhouse(Medieval m, long seed, int look) {
        return new TownFarms(m, seed).farmhouse(look);
    }

    private Medieval farmhouse(int look) {
        if (look == 2) flip = 12;
        int tint = look == 0 ? noise(1, 1, 1) % 2 : 0;
        for (int x = 1; x <= 11; x++)
            for (int z = 1; z <= 9; z++) {
                boolean end = x == 1 || x == 11, wall = end || z == 1 || z == 9, corner = end && (z == 1 || z == 9);
                if (!wall) {
                    put(x, -1, z, look == 0 ? EARTH : look == 1 ? noise(x, 0, z) < 60 ? "stone_bricks" : "polished_andesite" : FLOOR);
                    continue;
                }
                rubble(x, -3, z, x, look == 1 ? 2 : 0, z);
                boolean post = corner || (end ? z == 5 : x == 4 || x == 8);
                for (int y = 1; y <= 2; y++) {
                    if (look == 0) put(x, y, z, post ? beam('y') : tint == 0 ? PLASTER : "mechanical:wattle_and_daub");
                    if (look == 2) put(x, y, z, noise(x, y, z) < 75 ? LIME : "mechanical:lime_plaster");
                }
                if (look == 1 && corner) for (int y = 0; y <= 2; y++) put(x, y, z, COPING);
                put(x, 3, z, look == 0 || !end ? beam(end ? 'z' : 'x') : look == 1 ? "mechanical:fieldstone" : LIME);
            }
        for (int x = 2; x <= 10; x++) for (int z = 2; z <= 8; z++) put(x, 3, z, FLOOR);
        int[] under = roof(true, 0, 12, 0, 10, 3, STEEP, THATCH, THATCH);
        for (int x : new int[] {1, 11}) {
            gable(true, x, 0, under, 4, tint, look == 0 ? null : look == 1 ? "mechanical:fieldstone" : LIME);
            if (look == 2) for (int z = 2; z <= 8; z++) put(x, 4, z, beam('z'));
        }
        // the chimney in the left gable, its breast outside under the verge
        for (int z = 4; z <= 6; z++) rubble(0, -3, z, 1, 3, z);
        for (int z = 4; z <= 6; z += 2) put(0, 4, z, stair("cobblestone", z == 4 ? SOUTH : NORTH, false));
        rubble(0, 4, 5, 0, 8, 5);
        put(0, 9, 5, stair("cobblestone", EAST, false));
        rubble(1, 4, 5, 1, 10, 5);
        put(1, 11, 5, "mechanical:capital_chimney_pot");
        hearth(2, 0, 5, EAST);
        // the door under its hood, the windows, two dormers in the thatch
        door(6, 0, 1, look == 2 ? "dark_oak" : "spruce", SOUTH, false);
        put(6, -1, 0, COPING);
        if (look == 1) for (int x = 5; x <= 7; x++) for (int y = 0; y <= 2; y++) if (x != 6 || y == 2) put(x, y, 1, COPING);
        for (int x : new int[] {3, 9}) {
            window(x, 1, 1, NORTH);
            if (look == 2) for (int s = -1; s <= 1; s += 2) for (int y = 1; y <= 2; y++) put(x + s, y, 0, "spruce_trapdoor[open=true,facing=north]");
            if (look != 1 || x == 3) dormer(x, 4, 1, 3, THATCH, THATCH, false);
        }
        window(4, 1, 9, SOUTH);
        window(11, 1, 5, EAST);
        window(11, 5, 5, EAST);
        piece(7, 1, 0, "street_wall_lantern", NORTH, 0);
        // the stair along the back, a cupboard behind it
        for (int x = 6; x <= 9; x++) box(x, 0, 8, x, 2, 8, "spruce_planks");
        for (int k = 0; k <= 3; k++) {
            put(9 - k, k, 7, stair("spruce", WEST, false));
            for (int y = 0; y < k; y++) put(9 - k, y, 7, "spruce_planks");
            if (k < 3) {
                put(9 - k, 3, 7, "air");
                put(9 - k, 4, 6, "spruce_fence");
            }
        }
        // the room: the fire and its pot, the table, what a house keeps
        spot(3, 0, 5, "hearth", WEST);
        piece(3, 0, 3, "cooking_pot", EAST, 0);
        piece(2, 0, 2, "village_firewood", EAST, 1);
        piece(2, 0, 7, "village_firewood", EAST, 0);
        for (int x = 7; x <= 8; x++) {
            piece(x, 0, 4, "village_table", NORTH, x == 7 ? flip < 0 ? 1 : 3 : flip < 0 ? 3 : 1);
            piece(x, 0, 3, "village_stool", SOUTH, 0);
        }
        spot(7, 0, 5, "table", NORTH);
        piece(2, 0, 8, "village_shelf", NORTH, 0);
        piece(3, 0, 8, "village_dresser", NORTH, 0);
        piece(4, 0, 8, "village_chest", NORTH, 0);
        piece(5, 0, 8, "street_barrels", NORTH, 0);
        piece(10, 0, 2, "village_washtub", WEST, 0);
        piece(10, 0, 3, "village_shelf", WEST, 1);
        piece(8, 0, 2, "street_sacks", SOUTH, 0);
        lantern(5, 2, 4);
        for (int z = 2; z <= 8; z++) if (z != 7) for (int x : new int[] {5, 8}) put(x, 3, z, beam('z'));
        // under the roof
        bed(4, 4, 2, NORTH, look == 0 ? "brown" : look == 1 ? "green" : "white", "farmer");
        bed(6, 4, 2, NORTH, look == 0 ? "brown" : look == 1 ? "green" : "white", "farmer");
        if (look != 1) bed(10, 4, 2, NORTH, "gray", "farmer");
        piece(5, 4, 2, "village_bedside", SOUTH, 0);
        piece(7, 4, 2, "village_chest", SOUTH, 0);
        for (int x = 2; x <= 4; x++) piece(x, 4, 8, x == 3 ? "street_sacks" : "village_chest", NORTH, 0);
        piece(10, 4, 8, "crate", NORTH, 0);
        lantern(6, 8, 5);
        return m;
    }

    public static final int HOVEL_W = 13, HOVEL_D = 10, HOVEL_DOOR = 5;

    /**
     * A poor village's hut: low walls under a deep thatch that comes down to the door's head, one room open to the rafters
     * round a fire on the floor (its smoke out through a hole at the ridge), and a lean-to of firewood and hay against one
     * gable. {@code look} 0 wattle and daub between oak posts, 1 packed mud on a rubble course, 2 rough boards (those mirrored).
     */
    public static Medieval hovel(Medieval m, long seed, int look) {
        return new TownFarms(m, seed).hovel(look);
    }

    private Medieval hovel(int look) {
        if (look == 2 || noise(9, 9, 9) < 40) flip = 12;
        String fill = look == 0 ? "mechanical:wattle_and_daub" : look == 1 ? "packed_mud" : null;
        for (int x = 1; x <= 9; x++)
            for (int z = 1; z <= 7; z++) {
                boolean end = x == 1 || x == 9, wall = end || z == 1 || z == 7, corner = end && (z == 1 || z == 7);
                if (!wall) {
                    put(x, -1, z, noise(x, 0, z) < 70 ? EARTH : "coarse_dirt");
                    continue;
                }
                rubble(x, -3, z, x, look == 1 ? 0 : -1, z);
                boolean post = corner || (end ? z == 4 : x == 5 && look != 1);
                for (int y = look == 1 ? 1 : 0; y <= 1; y++)
                    put(x, y, z, post && look != 1 ? beam('y') : fill != null ? fill : "mechanical:slum_boards[kind=" + noise(x, y, z) % 3 + "]");
                if (look == 1 && corner) put(x, 1, z, "mechanical:fieldstone");
                if (!end) put(x, 2, z, beam('x'));
            }
        int[] under = roof(true, 0, 10, 0, 8, 2, STEEP, THATCH, THATCH);
        for (int x : new int[] {1, 9}) gable(true, x, 0, under, 2, 0, fill != null ? fill : BOARDS);
        for (int z : new int[] {1, 7}) for (int x : new int[] {1, 9}) put(x, 2, z, beam('y'));
        put(5, under[4] + 1, 4, "air"); // the smoke hole in the ridge
        // the door under the eaves, two shuttered holes beside it, one in the back
        door(5, 0, 1, look == 2 ? "dark_oak" : "spruce", SOUTH, false);
        put(5, -1, 0, EARTH);
        for (int x : new int[] {3, 7}) {
            put(x, 1, 1, "air");
            put(x + (x < 5 ? -1 : 1), 1, 0, "spruce_trapdoor[open=true,facing=north]");
        }
        put(3, 1, 7, "air");
        put(3, 1, 8, "spruce_trapdoor[open=true,facing=south]");
        for (int x = 3; x <= 7; x += 4) for (int z = 2; z <= 6; z++) put(x, 3, z, beam('z'));
        // the fire on a ring of stones in the floor
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(4 + dx, -1, 4 + dz, dx == 0 && dz == 0 ? "cobblestone" : noise(dx, 5, dz) < 50 ? "cobblestone" : "mossy_cobblestone");
        put(4, 0, 4, "campfire[lit=true,signal_fire=false,facing=east]");
        spot(5, 0, 4, "hearth", WEST);
        // sleeping on the right, what they own along the left wall
        bed(8, 0, 6, EAST, look == 1 ? "brown" : "light_gray", "farmer");
        if (look != 1) bed(8, 0, 2, EAST, "brown", "farmer");
        else piece(8, 0, 2, "prison_straw", NORTH, 0);
        piece(8, 0, 4, "village_chest", WEST, 0);
        piece(2, 0, 2, "village_firewood", EAST, noise(2, 0, 2) % 2);
        piece(2, 0, 3, "street_sacks", EAST, 0);
        piece(2, 0, 6, look == 2 ? "street_barrels" : "village_washtub", EAST, 0);
        piece(3, 0, 6, "village_stool", NORTH, 0);
        piece(2, 0, 5, "village_shelf", EAST, 0);
        // the lean-to against the right gable: two posts, a thatch slope, firewood and hay under it
        for (int z = 1; z <= 7; z++) {
            put(10, 2, z, stair(THATCH, WEST, false));
            put(11, 2, z, THATCH + "_slab");
            put(12, 1, z, THATCH + "_slab[type=top]");
        }
        for (int z : new int[] {2, 6}) put(12, 0, z, "spruce_fence");
        piece(10, 0, 2, "village_firewood", WEST, 1);
        piece(10, 0, 3, "village_firewood", WEST, 0);
        put(10, 0, 5, "hay_block");
        if (noise(10, 0, 6) < 60) put(10, 1, 5, "hay_block");
        put(11, 0, 6, "oak_log[axis=y]"); // the chopping block
        // by the door: a water butt and a bench
        piece(8, 0, 0, "street_barrels", NORTH, 0);
        if (look != 2) piece(2, 0, 0, "village_bench", NORTH, 0);
        return m;
    }

    /**
     * A savanna village's round hut on a hovel's plot (door at {@link #HOVEL_DOOR}): a ring of mud wall with a painted band,
     * a cone of reed thatch over it to a carved finial, a fire in the middle of the floor, two sleeping places and a little
     * granary on stilts beside it. {@code look} 0 plain mud brick, 1 packed mud with a zigzag band, 2 adobe with a red band.
     */
    public static Medieval roundHut(Medieval m, long seed, int look) {
        return new TownFarms(m, seed).roundHut(look);
    }

    private Medieval roundHut(int look) {
        double cx = 5, cz = 5;
        String[] band = {"terracotta", "orange_terracotta", "red_terracotta"};
        for (int x = 0; x <= 10; x++)
            for (int z = 0; z <= 10; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d <= 3.5) put(x, -1, z, noise(x, 0, z) < 75 ? EARTH : "packed_mud"); // the floor
                else if (d <= 4.5) { // the wall, on a footing of stones
                    rubble(x, -3, z, x, -1, z);
                    for (int y = 0; y <= 2; y++) {
                        int n = noise(x, y, z);
                        String wall = look == 0 ? n < 70 ? "mud_bricks" : "packed_mud" : look == 1 ? n < 80 ? "packed_mud" : "mud_bricks" : n < 75 ? "mechanical:adobe_bricks" : "packed_mud";
                        if (y == 1 && look > 0 && (look == 2 || Math.floorMod(x + z, 2) == 0)) wall = band[look == 2 ? 2 : Math.floorMod(x - z, 3) == 0 ? 0 : 1];
                        put(x, y, z, wall);
                    }
                }
            }
        // the cone: thatch over the wall and out past it, its eaves at y 3, in half blocks up to the finial so it reads round
        double r = 5.7;
        int peak = 0;
        for (int x = 0; x <= 10; x++)
            for (int z = 0; z <= 10; z++) {
                double d = Math.hypot(x - cx, z - cz);
                if (d > r) continue;
                int half = 6 + (int) Math.round((r - Math.max(d, 0.7)) * 2.3), h = half / 2;
                peak = Math.max(peak, h);
                for (int y = Math.max(3, h - 2); y < h; y++) put(x, y, z, THATCH);
                if (d < 0.5) put(x, h, z, THATCH);
                else if ((half & 1) == 1) put(x, h, z, THATCH + "_slab");
                else put(x, h, z, stair(THATCH, cardinalTo(cx - x, cz - z), false));
            }
        put(5, peak + 1, 5, "acacia_fence");
        put(5, peak + 2, 5, "acacia_fence");
        // the doorway, a step of earth before it, two small holes for light
        door(5, 0, 1, "acacia", SOUTH, false);
        put(5, -1, 0, EARTH);
        put(5, -1, 1, EARTH);
        for (int[] w : new int[][] {{1, 5}, {9, 5}}) put(w[0], 1, w[1], "air");
        // inside: the fire on its stones, sleeping places, what they own round the wall
        for (int dx = -1; dx <= 1; dx++) for (int dz = -1; dz <= 1; dz++) put(4 + dx, -1, 5 + dz, noise(dx, 5, dz) < 60 ? "cobblestone" : "packed_mud");
        put(4, 0, 5, "campfire[lit=true,signal_fire=false,facing=east]");
        spot(5, 0, 5, "hearth", WEST);
        bed(8, 0, 5, EAST, look == 2 ? "red" : "brown", "farmer");
        bed(5, 0, 8, SOUTH, look == 1 ? "orange" : "light_gray", "farmer");
        piece(3, 0, 7, "village_chest", EAST, 0);
        piece(7, 0, 3, "village_firewood", WEST, noise(7, 0, 3) % 2);
        piece(3, 0, 3, "street_sacks", EAST, 0);
        piece(7, 0, 7, "village_stool", NORTH, 0);
        for (int y = 4; y < peak; y++) put(5, y, 5, "acacia_fence"); // the king post, the lantern hung from it
        put(5, 3, 5, "lantern[hanging=true]");
        // the granary: a jar of mud up on four stakes, its own little cap of thatch
        for (int x = 10; x <= 12; x++)
            for (int z = 6; z <= 8; z++) {
                boolean corner = (x == 10 || x == 12) && (z == 6 || z == 8), middle = x == 11 && z == 7;
                if (corner) put(x, 0, z, "acacia_fence");
                put(x, 1, z, middle ? "hay_block" : "packed_mud");
                if (!corner) put(x, 2, z, middle ? "hay_block" : "packed_mud");
                put(x, 3, z, middle ? THATCH : stair(THATCH, cardinalTo(11 - x, 7 - z), false));
            }
        put(11, 4, 7, THATCH + "_slab");
        piece(12, 0, 3, "village_washtub", WEST, 0);
        return m;
    }

    /** Where a desert village's mud house has its door on the hovel's plot. */
    public static final int MUDHOUSE_DOOR = 3;

    /**
     * A desert village's home on a hovel's plot: a low flat-roofed house of mud brick or adobe (Medieval's desert house,
     * one storey) and beside it a walled yard with a palm, a shade of palm wood, water jars and a clay oven.
     * {@code look} 0 mud brick, 1 adobe, 2 limewashed sandstone.
     */
    public static Medieval mudHouse(Medieval m, long seed, int look) {
        return new TownFarms(m, seed).mudHouse(look, seed);
    }

    private Medieval mudHouse(int look, long seed) {
        String wall = look == 0 ? "mud_bricks" : look == 1 ? "mechanical:adobe_bricks" : "smooth_sandstone";
        boolean[] flush = new boolean[7];
        java.util.Arrays.fill(flush, true);
        m.house(new Medieval.House(7, 7, 0, 1, false, noise(1, 2, 3) < 50, false, look == 2 ? "crenel" : "plain", wall), false, this.seed & 0xFFFF, MUDHOUSE_DOOR, flush);
        String yard = look == 1 ? "mechanical:adobe_bricks" : "mud_bricks";
        for (int x = 7; x <= 12; x++)
            for (int z = 0; z <= 9; z++) {
                boolean rim = x == 12 || z == 0 || z == 9 || x == 7 && z >= 7;
                put(x, -1, z, noise(x, 1, z) < 60 ? "mechanical:packed_sand" : noise(x, 1, z) < 85 ? "sand" : "coarse_dirt");
                if (!rim || z == 0 && x == 10) continue; // the yard's gate toward the lane
                for (int y = 0; y <= 1; y++) put(x, y, z, noise(x, y, z) < 80 ? yard : "packed_mud");
                put(x, 2, z, "smooth_sandstone_slab");
            }
        // the shade: palm wood on four posts along the house, fronds laid over it
        for (int x = 8; x <= 10; x += 2) for (int z = 2; z <= 6; z += 4) for (int y = 0; y <= 1; y++) put(x, y, z, "mechanical:date_palm_fence");
        for (int x = 8; x <= 10; x++) for (int z = 2; z <= 6; z++) {
            put(x, 2, z, "mechanical:date_palm_slab");
            if (noise(x, 3, z) < 55) put(x, 3, z, "mechanical:date_palm_leaf_litter");
        }
        piece(9, 0, 4, "village_stool", WEST, 0);
        put(9, 0, 3, "mechanical:date_palm_trapdoor[half=top,open=false]"); // a low table
        // jars of water and oil, the clay oven in the far corner
        put(11, 0, 1, "decorated_pot");
        put(11, 0, 2, "decorated_pot");
        put(11, 0, 8, "packed_mud");
        put(10, 0, 8, "furnace[facing=west]");
        put(11, 1, 8, "mud_brick_slab");
        put(10, 1, 8, "mud_brick_slab");
        // a palm over the yard
        net.minecraft.core.BlockPos foot = m.world(9, -1, 8);
        TownStyle.palm((x, y, z, s) -> {
            net.minecraft.core.BlockPos p = new net.minecraft.core.BlockPos(x, y, z);
            if (!m.blocks.containsKey(p)) m.blocks.put(p, s);
        }, foot.getX(), foot.getY(), foot.getZ(), seed);
        return m;
    }

    private static Direction cardinalTo(double x, double z) {
        return Math.abs(x) > Math.abs(z) ? x > 0 ? EAST : WEST : z > 0 ? SOUTH : NORTH;
    }

    // ---- the mine ----

    public static final int MINE_W = 30, MINE_D = 26;

    /** Smooth noise 0..1 with a grain of {@code size} blocks. */
    private double wave(double x, double z, double size, int salt) {
        double u = x / size, v = z / size;
        int i = (int) Math.floor(u), j = (int) Math.floor(v);
        u -= i;
        v -= j;
        u = u * u * (3 - 2 * u);
        v = v * v * (3 - 2 * v);
        return ((noise(i, salt, j) * (1 - u) + noise(i + 1, salt, j) * u) * (1 - v) + (noise(i, salt, j + 1) * (1 - u) + noise(i + 1, salt, j + 1) * u) * v) / 99;
    }

    /** Living rock: patches of stone, andesite and tuff, broken here and there. */
    private void rock(int x, int y, int z) {
        double w = wave(x + y * 0.7, z + y * 1.3, 4, 71);
        int n = noise(x, y, z);
        put(x, y, z, n < 12 ? "cobblestone" : n < 16 ? "mossy_cobblestone" : w < 0.33 ? "andesite" : w > 0.68 ? "tuff" : "stone");
    }

    private void rock(int x0, int y0, int z0, int x1, int y1, int z1) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) rock(x, y, z);
    }

    /** How high the hill over the mine stands at x,z (0: bare ground): a crag over the adit at z 11, falling off to the sides and the back. */
    private int hill(int x, int z) {
        double side = Math.abs(x - 14.5) / (12.5 + 2 * wave(z, 3, 5, 72)), back = Math.max(0, (z - 17) / 8.5);
        double front = Math.min(1, (z - 10.2 - 2.5 * wave(x, 0, 4, 73) * Math.min(1, Math.abs(x - 14) / 4.0)) / 2.6);
        double h = 9 * (1 - Math.pow(side, 2.6) - Math.pow(back, 2.2)) * Math.min(1, 0.45 + 0.55 * front) - 2.2 * wave(x, z, 3.5, 74) + 0.6;
        if (front <= 0) return 0;
        if (x >= 11 && x <= 17 && z <= 14) h = Math.max(h, 5.6 + (z > 11 ? 1 : 0));
        return (int) Math.max(0, Math.min(9, h));
    }

    /**
     * The mine: a timbered adit into the crag the building itself raises, a gallery down eight blocks to a face with the ore
     * showing, the rails out to the sorting shed, the pithead smith's lean-to and the spoil heap.
     */
    public static Medieval mineHead(Medieval m, long seed) {
        return new TownFarms(m, seed).mineHead();
    }

    private Medieval mineHead() {
        int[][] top = new int[MINE_W + 2][MINE_D + 2];
        for (int x = 0; x < MINE_W; x++) for (int z = 0; z < MINE_D; z++) top[x + 1][z + 1] = hill(x, z);
        for (int x = 0; x < MINE_W; x++)
            for (int z = 0; z < MINE_D; z++) {
                int h = top[x + 1][z + 1], low = Math.min(Math.min(top[x][z + 1], top[x + 2][z + 1]), Math.min(top[x + 1][z], top[x + 1][z + 2]));
                for (int y = h > 0 ? -2 : 0; y < h; y++) rock(x, y, z);
                if (h > 0 && h - low <= 2 && z > 11 && noise(x, 4, z) < 82) { // turf where it can hold on
                    put(x, h - 1, z, "grass_block");
                    int n = noise(x, 5, z);
                    if (n < 22) put(x, h, z, "short_grass");
                    else if (n < 28) put(x, h, z, "fern");
                    else if (n < 31) put(x, h, z, "oxeye_daisy");
                    else if (n < 35) put(x, h, z, "azalea");
                } else if (h > 0 && h - low >= 2 && noise(x, 6, z) < 20) put(x, h, z, "cobblestone_slab");
                else if (h == 0 && z < 13) { // the yard, trodden and strewn with chippings
                    double w = wave(x, z, 4, 75) + (Math.abs(x - 14.5) < 3 ? 0.4 : 0);
                    if (w > 0.45) put(x, -1, z, noise(x, 7, z) < 40 ? "gravel" : noise(x, 7, z) < 75 ? EARTH : "coarse_dirt");
                }
            }
        gallery();
        // the portal: doubled posts, a heavy lintel on braces, a shingled hood
        for (int x : new int[] {12, 16}) for (int z = 10; z <= 11; z++) post(x, 0, 3, z);
        for (int z = 10; z <= 11; z++) for (int x = 11; x <= 17; x++) put(x, 4, z, beam('x'));
        put(13, 3, 10, "mechanical:library_bracket[facing=east]");
        put(15, 3, 10, "mechanical:library_bracket[facing=west]");
        for (int x = 11; x <= 17; x++) {
            put(x, 5, 9, stair(SHINGLE, SOUTH, false));
            put(x, 5, 10, SHINGLE);
            put(x, 6, 10, stair(SHINGLE, SOUTH, false));
        }
        for (int x : new int[] {12, 16}) {
            put(x, 4, 9, beam('z'));
            lantern(x, 3, 9);
        }
        sortingShed();
        smithsShed();
        // the spoil heap, tipped beside the hill
        for (int x = 22; x <= 29; x++)
            for (int z = 10; z <= 17; z++) {
                double h = 4.4 - Math.hypot(x - 26, z - 13.5) * 1.15 + wave(x, z, 2, 76);
                for (int y = 0; y < h - 0.5; y++) if (clear(x, y, z)) put(x, y, z, noise(x, y, z) < 45 ? "gravel" : noise(x, y, z) < 75 ? "cobblestone" : "tuff");
            }
        return m;
    }

    /** The floor of the gallery at z: level from the mouth to 13, eight steps down, level again at the face. */
    private static int gallery(int z) {
        return -Math.max(0, Math.min(8, z - 13));
    }

    private void gallery() {
        rock(8, -10, 20, 20, -3, 25);
        for (int z = 12; z <= 22; z++) rock(11, gallery(z) - 2, z, 17, Math.max(gallery(z) + 5, -1), z);
        for (int z = 11; z <= 22; z++) {
            int f = gallery(z);
            air(13, f, z, 15, f + (z > 13 ? 4 : 3), z);
            for (int x = 13; x <= 15; x++) put(x, f - 1, z, noise(x, f, z) < 50 ? "gravel" : "cobbled_deepslate");
            boolean slope = z > 13 && z <= 21;
            if (slope) for (int x = 13; x <= 14; x++) put(x, f, z, stair("cobblestone", NORTH, false));
            put(15, f, z, "rail[shape=" + (slope ? "ascending_north" : "north_south") + "]");
            if (z % 3 != 2 || z > 21) continue;
            int cap = f + (z > 13 ? 4 : 3); // a set of timbers
            for (int x : new int[] {12, 16}) post(x, f, cap, z);
            for (int x = 12; x <= 16; x++) put(x, cap, z, beam('x'));
            if (z % 6 == 2) lantern(14, cap - 1, z);
        }
        // the face: a low chamber across the gallery's foot, the ore in its walls
        air(9, -8, 21, 19, -5, 24);
        for (int x = 13; x <= 14; x++) put(x, -8, 21, stair("cobblestone", NORTH, false));
        for (int z = 21; z <= 23; z++) put(15, -8, z, "rail[shape=" + (z == 21 ? "ascending_north" : "north_south") + "]");
        String[] ores = {"iron_ore", "coal_ore", "coal_ore", "copper_ore", "mechanical:tin_ore", "iron_ore"};
        for (int x = 9; x <= 19; x++) {
            for (int z = 21; z <= 24; z++) {
                put(x, -9, z, noise(x, 1, z) < 45 ? "gravel" : noise(x, 1, z) < 70 ? "cobbled_deepslate" : "stone");
                if (noise(x, 8, z) < 22 && (x < 12 || x > 16)) rock(x, -5, z); // a ragged roof
            }
            for (int y = -8; y <= -5; y++) if (wave(x + y * 0.5, y * 2, 3, 77) > 0.5 && noise(x, y, 25) < 75) put(x, y, 25, ores[(int) (wave(x, y, 4, 78) * 5.99)]);
            if (noise(x, 9, 24) < 22 && x != 11 && x != 17) rock(x, -8, 24);
        }
        for (int y = -8; y <= -5; y++) for (int z = 21; z <= 24; z++) for (int x : new int[] {8, 20}) if (noise(x, y, z) < 35) put(x, y, z, ores[noise(y, x, z) % 6]);
        for (int x : new int[] {12, 16}) {
            post(x, -8, -5, 22);
            put(x, -5, 23, beam('z'));
            put(x, -5, 24, beam('z'));
            put(x + (x == 12 ? -1 : 1), -5, 22, "mechanical:library_bracket[facing=" + (x == 12 ? "west" : "east") + "]");
        }
        for (int x = 13; x <= 15; x++) put(x, -5, 22, beam('x'));
        lantern(14, -6, 22);
        lantern(10, -6, 22);
        lantern(18, -6, 22);
        put(10, -5, 22, "stone");
        put(18, -5, 22, "stone");
        air(11, -8, 23, 11, -6, 24);
        air(17, -8, 23, 17, -6, 24);
        spot(11, -8, 24, "miner", SOUTH);
        spot(17, -8, 24, "miner", SOUTH);
        piece(15, -8, 24, "craft_coal_bin", NORTH, 0); // the ore cart at the end of its rails
        piece(19, -8, 21, "wheelbarrow", WEST, 0);
        piece(9, -8, 21, "craft_tool_rack", SOUTH, 0);
        piece(10, -8, 21, "street_barrels", SOUTH, 0);
        piece(18, -8, 21, "catacombs_rubble", NORTH, 0);
    }

    /** The shed where the ore is picked over, the rails running in at its side. */
    private void sortingShed() {
        for (int z = 5; z <= 10; z++) put(15, 0, z, "rail[shape=north_south]");
        put(15, 0, 4, "rail[shape=south_east]");
        for (int x = 16; x <= 20; x++) put(x, 0, 4, "rail[shape=east_west]");
        for (int x = 20; x <= 28; x++) for (int z = 2; z <= 6; z++) put(x, -1, z, noise(x, 0, z) < 40 ? "gravel" : noise(x, 0, z) < 75 ? "cobblestone" : EARTH);
        for (int x = 20; x <= 28; x += 4) {
            for (int z : new int[] {2, 6}) {
                rubble(x, -2, z, x, 0, z);
                post(x, 1, 2, z);
                for (int side = -1; side <= 1; side += 2)
                    if (x + side > 20 && x + side < 28) put(x + side, 2, z, "mechanical:library_bracket[facing=" + (side < 0 ? "west" : "east") + "]");
            }
            for (int z = 3; z <= 5; z++) put(x, 3, z, beam('z'));
        }
        for (int x = 20; x <= 28; x++) {
            for (int z : new int[] {2, 6}) put(x, 3, z, beam('x'));
            if (x % 4 != 0) put(x, 0, 6, BOARDS);
        }
        int[] under = roof(true, 19, 29, 1, 7, 3, EVEN, SHINGLE, OAK);
        for (int x : new int[] {20, 28}) gable(true, x, 1, under, 4, 0, BOARDS);
        for (int y = 0; y <= 2; y++) for (int z = 3; z <= 5; z++) put(28, y, z, y == 1 && z == 4 ? "mechanical:market_louvre" : BOARDS);
        piece(21, 0, 4, "craft_coal_bin", WEST, 0); // the cart just in
        for (int x = 22; x <= 26; x++) piece(x, 0, 4, "street_trough", NORTH, 0); // the ore is washed and picked over here
        piece(21, 0, 5, "stone_pile", NORTH, 0);
        piece(22, 0, 5, "street_barrels", NORTH, 1);
        piece(27, 0, 5, "crate", WEST, 0);
        piece(27, 0, 4, "craft_coal_bin", WEST, 0);
        piece(27, 0, 3, "street_crates", WEST, 1);
        piece(21, 0, 2, "wheelbarrow", NORTH, 0);
        spot(23, 0, 3, "miner", SOUTH);
        spot(25, 0, 5, "miner", NORTH);
        lantern(24, 2, 4);
    }

    /** The pithead smith's lean-to, where picks are sharpened. */
    private void smithsShed() {
        for (int x = 1; x <= 7; x++) for (int z = 4; z <= 8; z++) put(x, -1, z, noise(x, 0, z) < 55 ? "cobblestone" : EARTH);
        rubble(1, -3, 8, 7, 3, 8);
        rubble(1, -3, 6, 1, 2, 7);
        for (int x = 1; x <= 7; x += 3) {
            rubble(x, -2, 4, x, 0, 4);
            post(x, 1, 2, 4);
            for (int side = -1; side <= 1; side += 2)
                if (x + side > 1 && x + side < 7) put(x + side, 2, 4, "mechanical:library_bracket[facing=" + (side < 0 ? "west" : "east") + "]");
        }
        for (int x = 1; x <= 7; x++) put(x, 3, 4, beam('x'));
        for (int z = 5; z <= 7; z++) for (int x : new int[] {1, 7}) put(x, 3, z, beam('z'));
        int[] under = roof(true, 0, 8, 3, 9, 3, EVEN, SHINGLE, OAK);
        for (int x : new int[] {1, 7}) gable(true, x, 3, under, 4, 0, BOARDS);
        rubble(3, 2, 7, 3, 7, 7);
        put(3, 8, 7, "mechanical:capital_chimney_pot");
        piece(3, 0, 7, "craft_forge", NORTH, 0);
        piece(3, 1, 7, "craft_forge", NORTH, 1);
        piece(2, 0, 7, "craft_bellows", NORTH, 0);
        piece(4, 0, 7, "craft_coal_bin", NORTH, 0);
        piece(3, 0, 5, "craft_anvil", NORTH, 0);
        piece(5, 0, 7, "craft_quench_tub", NORTH, 0);
        piece(6, 0, 7, "craft_tool_rack", NORTH, 0);
        piece(6, 0, 5, "craft_grindstone", WEST, 0);
        lantern(5, 2, 6);
        piece(8, 0, 7, "street_woodpile", EAST, 0);
    }

    // ---- wood, water, bees ----

    public static final int CHARCOAL_W = 18, CHARCOAL_D = 16;

    /** The charcoal burners' clearing: one clamp freshly turfed and smoking, one burnt out and sunk, one raked open; the turf hut behind them. */
    public static Medieval charcoal(Medieval m, long seed) {
        return new TownFarms(m, seed).charcoal();
    }

    private Medieval charcoal() {
        for (int x = 0; x < 18; x++)
            for (int z = 0; z < 16; z++) {
                double edge = Math.hypot((x - 8.5) / 9.5, (z - 7.5) / 8.5) + 0.3 * wave(x, z, 3, 81);
                if (edge < 1.02) put(x, -1, z, noise(x, 0, z) < 45 ? EARTH : noise(x, 0, z) < 75 ? "coarse_dirt" : "podzol");
            }
        clamp(4, 4, 3.7, 3.6, 0);
        clamp(4, 12, 3.3, 2.5, 1);
        clamp(13, 4, 3.7, 3.4, 2);
        // the hut: a turf roof down to the ground, boarded gables, a bed and a chest
        for (int x = 11; x <= 15; x++) for (int z = 10; z <= 14; z++) put(x, -1, z, EARTH);
        int[] under = roof(false, 9, 15, 9, 17, 0, STEEP, "mechanical:turf", "mechanical:turf");
        for (int z : new int[] {10, 14}) {
            gable(false, z, 9, under, 0, 0, BOARDS);
            for (int x : new int[] {12, 14}) post(x, 0, under[x - 9] - 1, z);
            put(13, 2, z, beam('x'));
        }
        door(13, 0, 10, "spruce", SOUTH, false);
        put(13, 3, 10, "mechanical:market_louvre");
        bed(11, 0, 13, SOUTH, "gray", "charcoaler");
        piece(15, 0, 13, "village_chest", WEST, 0);
        piece(15, 0, 12, "craft_tool_rack", WEST, 0);
        piece(15, 0, 11, "street_sacks", WEST, 0);
        put(13, 3, 12, beam('z'));
        lantern(13, 2, 12);
        // cordwood waiting, sacks filled, the rake and the barrow
        logs(8, 8, 4, false);
        logs(0, 8, 4, true);
        piece(9, 0, 1, "street_sacks", NORTH, 1);
        piece(8, 0, 1, "street_sacks", NORTH, 2);
        piece(8, 0, 3, "wheelbarrow", NORTH, 0);
        piece(16, 0, 8, "street_barrels", NORTH, 0); // water at hand, should a clamp break into flame
        piece(16, 0, 1, "forecourt_log_seat", NORTH, 0);
        put(9, 0, 13, "mechanical:oak_stump");
        spot(9, 0, 2, "charcoaler", EAST); // just outside the opened clamp, raking at its coal (not on it)
        return m;
    }

    /** A charcoal clamp r wide and h high round x,z: {@code age} 0 turfed and smoking, 1 burnt out under earth, 2 opened toward the front left, the coal raked out. */
    private void clamp(int cx, int cz, double r, double h, int age) {
        String skin = age == 0 ? "moss_block" : age == 1 ? "mud" : "coarse_dirt", slab = age == 0 ? "mechanical:moss_slab" : age == 1 ? "mechanical:mud_slab" : "mechanical:coarse_dirt_slab";
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++) {
                double d = Math.hypot(dx, dz) / r;
                if (d >= 1) continue;
                double top = h * Math.sqrt(1 - d * d);
                int x = cx + dx, z = cz + dz, full = (int) top;
                boolean raked = age == 2 && dz <= 0 && dx <= 1;

                if (raked) { // what is left of the stack, the coal drawn out over the ground
                    put(x, -1, z, "coarse_dirt");
                    if (d < 0.45) for (int y = 0; y <= (d < 0.2 ? 2 : 1); y++) put(x, y, z, "mechanical:charred_log[axis=y]");
                    else put(x, 0, z, "mechanical:charcoal_heap[axis=" + (noise(x, 2, z) < 50 ? "x" : "z") + ",layers=" + Math.max(1, 5 - (int) (d * 4) + noise(x, 3, z) % 2) + "]");
                    continue;
                }
                for (int y = 0; y < full; y++) put(x, y, z, y == full - 1 || d > 0.6 ? skin : "mechanical:charred_log[axis=y]");
                if (top - full >= 0.35) put(x, full, z, slab);
            }
        if (age == 0) put(cx, (int) h, cz, "campfire[lit=true]"); // the flue
        if (age == 1) put(cx, (int) h, cz, "mechanical:charcoal_heap[axis=x,layers=3]");
    }

    public static final int WOODCUTTERS_W = 16, WOODCUTTERS_D = 12;

    /** The woodcutters' lodge: a log cabin with a porch under its long shingle roof, the yard with saw horses and the log store at the right. */
    public static Medieval woodcutters(Medieval m, long seed) {
        return new TownFarms(m, seed).woodcutters();
    }

    private Medieval woodcutters() {
        String log = "mechanical:pine_log[axis=";
        for (int x = 1; x <= 9; x++) for (int z = 2; z <= 10; z++) {
            put(x, -1, z, z < 4 ? "spruce_planks" : FLOOR);
            if (x == 1 || x == 9 || z == 10 || z == 4) rubble(x, -3, z, x, -1, z);
        }
        for (int y = 0; y <= 4; y++) // round logs, crossed at the corners
            for (int z = 4; z <= 10; z++) for (int x = 1; x <= 9; x++) {
                boolean side = x == 1 || x == 9, front = z == 4 || z == 10;
                if (side && front) put(x, y, z, log + (y % 2 == 0 ? "x]" : "z]"));
                else if (side) put(x, y, z, log + "z]");
                else if (front) put(x, y, z, log + "x]");
            }
        int[] under = roof(true, 0, 10, 1, 11, 3, EVEN, SHINGLE, OAK);
        for (int x : new int[] {1, 9}) for (int i = 3; i < 10; i++) for (int y = 5; y < under[i]; y++) put(x, y, 1 + i, log + "z]");
        for (int z : new int[] {2, 3}) for (int x : new int[] {1, 9}) if (z == 2) post(x, 0, 2, z);
        for (int x = 1; x <= 9; x++) put(x, 3, 2, beam('x'));
        for (int x : new int[] {4, 6}) post(x, 0, 2, 2);
        for (int x : new int[] {3, 7}) piece(x, 0, 3, x == 3 ? "lindholt_log_bench" : "village_firewood", NORTH, 0);
        piece(8, 0, 3, "village_firewood", NORTH, 0);
        door(5, 0, 4, "spruce", SOUTH, false);
        for (int x = 4; x <= 6; x += 2) post(x, 0, 2, 4);
        put(5, 2, 4, beam('x'));
        window(3, 1, 4, NORTH);
        window(7, 1, 4, NORTH);
        window(6, 1, 10, SOUTH);
        window(9, 1, 8, EAST);
        lantern(5, 2, 3);
        // the hearth in the left gable, its stack of fieldstone through the verge
        rubble(0, -3, 6, 1, 3, 8);
        rubble(0, 4, 7, 1, 5, 7);
        rubble(1, 6, 7, 1, 9, 7);
        put(0, 6, 7, stair("cobblestone", EAST, false));
        put(0, 4, 6, stair("cobblestone", SOUTH, false));
        put(0, 4, 8, stair("cobblestone", NORTH, false));
        put(1, 10, 7, "mechanical:capital_chimney_pot");
        hearth(2, 0, 7, EAST);
        piece(3, 0, 5, "lindholt_pot_tripod", EAST, 0);
        piece(2, 0, 5, "village_firewood", EAST, 1);
        piece(5, 0, 7, "village_table", NORTH, 0);
        piece(5, 0, 8, "village_stool", NORTH, 0);
        piece(6, 0, 7, "village_stool", WEST, 0);
        bed(8, 0, 9, SOUTH, "green", "woodcutter");
        bed(4, 0, 9, SOUTH, "brown", "woodcutter");
        piece(5, 0, 9, "village_bedside", NORTH, 0);
        piece(2, 0, 9, "village_chest", EAST, 0);
        piece(8, 0, 6, "village_chest", WEST, 0);
        piece(8, 0, 5, "craft_tool_rack", WEST, 0);
        piece(7, 0, 5, "craft_tool_rack", SOUTH, 0);
        for (int z : new int[] {6, 8}) for (int x = 2; x <= 8; x++) put(x, 4, z, beam('x'));
        lantern(6, 3, 6);
        // the log store leaning on the cabin
        for (int x = 10; x <= 15; x++) for (int z = 5; z <= 11; z++) {
            put(x, -1, z, noise(x, 0, z) < 60 ? EARTH : "coarse_dirt");
            if (z < 11 || x > 10) put(x, x < 12 ? 3 : x < 15 ? 3 : 2, z, SHINGLE + "_slab[type=" + (x < 12 || x == 15 ? "top" : "bottom") + "]");
        }
        for (int z : new int[] {6, 10}) post(14, 0, 2, z);
        for (int z = 6; z <= 10; z++) put(14, 2, z, beam('z'));
        for (int x = 11; x <= 13; x++) for (int z = 7; z <= 10; z++) for (int y = 0; y <= 1; y++)
            if (y == 0 || noise(x, 2, z / 2) < 70) put(x, y, z, (x == 12 ? "spruce_log" : x == 11 ? "oak_log" : "mechanical:ash_log") + "[axis=z]");
        // the yard: a log on the horses, the chopping block, chips all about
        for (int x = 10; x <= 15; x++) for (int z = 0; z <= 4; z++) if (noise(x, 0, z) < 70) put(x, -1, z, noise(x, 1, z) < 30 ? "mechanical:arena_sand[kind=2]" : EARTH);
        for (int x = 11; x <= 13; x++) {
            if (x != 12) put(x, 0, 2, "spruce_trapdoor[open=true,facing=" + (x == 11 ? "east" : "west") + "]");
            put(x, 1, 2, "mechanical:ash_log[axis=x]");
        }
        put(12, 0, 2, "spruce_fence");
        put(15, 0, 3, "mechanical:oak_stump");
        piece(15, 0, 4, "village_firewood", WEST, 0);
        piece(14, 0, 5, "village_firewood", NORTH, 1);
        piece(10, 0, 4, "wheelbarrow", NORTH, 0);
        spot(12, 0, 3, "woodcutter", NORTH);
        spot(14, 0, 3, "woodcutter", EAST);
        return m;
    }

    public static final int FISHHUT_W = 10, FISHHUT_D = 9;

    /**
     * The fisher's hut of grey boards under thatch. From its back door a jetty runs ten blocks out (x 4..6, z 9..18) over the
     * pond, whose water stands with its top block at y -2; nets and drying fish at the side.
     */
    public static Medieval fishHut(Medieval m, long seed) {
        return new TownFarms(m, seed).fishHut();
    }

    private Medieval fishHut() {
        for (int x = 1; x <= 8; x++) for (int z = 1; z <= 7; z++) {
            boolean side = x == 1 || x == 8, wall = side || z == 1 || z == 7, post = side && z % 3 == 1 || !side && (x == 4 || x == 6) && z == 7;
            put(x, -1, z, FLOOR);
            if (!wall) continue;
            rubble(x, -3, z, x, 0, z);
            for (int y = 1; y <= 2; y++) put(x, y, z, post ? beam('y') : BOARDS);
            put(x, 3, z, beam(side ? 'z' : 'x'));
        }
        int[] under = roof(true, 0, 9, 0, 8, 3, STEEP, THATCH, THATCH);
        for (int x : new int[] {1, 8}) {
            gable(true, x, 0, under, 4, 0, BOARDS);
            window(x, 5, 4, x == 1 ? WEST : EAST);
        }
        door(3, 0, 1, "spruce", SOUTH, false);
        door(5, 0, 7, "spruce", SOUTH, true);
        post(4, 0, 2, 7);
        post(6, 0, 2, 7);
        window(6, 1, 1, NORTH);
        window(8, 1, 4, EAST);
        // one room: the stove, the bed, the table with its line and floats
        rubble(1, 0, 4, 1, 3, 4);
        rubble(1, 4, 4, 1, 9, 4);
        put(1, 10, 4, "mechanical:capital_chimney_pot");
        hearth(2, 0, 4, EAST);
        bed(7, 0, 2, NORTH, "blue", "fisher");
        piece(5, 0, 2, "village_chest", SOUTH, 0);
        piece(7, 0, 5, "village_table", WEST, 0);
        piece(7, 0, 4, "village_stool", SOUTH, 0);
        piece(7, 0, 6, "market_ice_tub", NORTH, 0);
        piece(2, 0, 2, "village_firewood", EAST, 0);
        piece(2, 0, 6, "eastmarket_rope_post", NORTH, 0);
        piece(3, 0, 6, "street_barrels", NORTH, 0);
        for (int z = 2; z <= 6; z++) put(4, 3, z, beam('z'));
        piece(5, 3, 4, "hanging_food", NORTH, 0);
        lantern(4, 2, 4);
        piece(4, 1, 0, "street_wall_lantern", NORTH, 0);
        // before and beside the hut: fish on the racks, nets hung out, traps and a tub
        String fish = "mechanical:smoking_rack[facing=north,content=smoked_fish,strips=4]";
        for (int x = 6; x <= 8; x++) put(x, 0, 0, fish);
        piece(1, 0, 0, "market_ice_tub", NORTH, 0);
        piece(0, 0, 0, "street_barrels", NORTH, 1);
        for (int z = 2; z <= 4; z += 2) for (int y = 0; y <= 1; y++) piece(9, y, z, "eastmarket_net_rack", EAST, y);
        put(9, 0, 6, "mechanical:fish_trap[facing=east,fish=0]");
        put(9, 1, 6, "mechanical:fish_trap[facing=north,fish=0]");
        put(0, 0, 6, "mechanical:fish_trap[facing=west,fish=2]");
        // the jetty on its piles, steps down to the boat
        put(4, -1, 8, "spruce_planks");
        put(5, -1, 8, "spruce_planks");
        put(6, -1, 8, "spruce_planks");
        for (int z = 9; z <= 18; z++) {
            for (int x = 4; x <= 6; x++) put(x, -1, z, (noise(x, 0, z) < 70 ? "spruce" : "dark_oak") + "_slab[type=top]");
            if (z % 3 != 0) continue;
            for (int x : new int[] {4, 6}) {
                post(x, -6, -1, z);
                put(x, 0, z, "dark_oak_fence");
            }
        }
        put(4, 1, 18, "lantern");
        put(6, 1, 12, "lantern");
        piece(6, 0, 17, "market_ice_tub", WEST, 0);
        piece(6, 0, 10, "street_crates", WEST, 1);
        for (int y = 0; y <= 1; y++) piece(4, y, 14, "eastmarket_net_rack", WEST, y);
        piece(7, -1, 14, "catacombs_boat", NORTH, 0);
        piece(7, -1, 15, "catacombs_boat", NORTH, 1);
        spot(5, 0, 18, "fisher", SOUTH);
        return m;
    }

    public static final int BEEYARD_W = 12, BEEYARD_D = 9;

    /** The bee yard: straw skeps on two benches under little thatched roofs among flowers, and the honey shed. */
    public static Medieval beeYard(Medieval m, long seed) {
        return new TownFarms(m, seed).beeYard();
    }

    private Medieval beeYard() {
        for (int x = 0; x <= 11; x++) for (int z = 0; z <= 8; z++) {
            put(x, -1, z, "grass_block");
            int n = noise(x, 0, z);
            boolean path = x == 5 && z <= 6 || z == 5 && x < 5 || z == 1 && x >= 5 && x <= 8;
            if (path) put(x, -1, z, n < 50 ? EARTH : "coarse_dirt");
            else if (n < 60) put(x, 0, z, n < 12 ? "cornflower" : n < 22 ? "oxeye_daisy" : n < 32 ? "allium" : n < 40 ? "poppy" : n < 46 ? "dandelion" : "short_grass");
        }
        // the benches: skeps in a row, posts at the ends, thatch just over them
        for (int z : new int[] {3, 7}) {
            for (int x = 0; x <= 4; x++) {
                boolean end = x == 0 || x == 4;
                if (end) post(x, 0, 2, z);
                else {
                    put(x, 0, z, "spruce_slab[type=top]");
                    piece(x, 1, z, "library_bee_skep", NORTH, 0);
                }
                put(x, 0, z - 1, "air");
            }
            for (int x = 1; x <= 3; x++) put(x, 3, z, beam('x'));
            roof(true, 0, 4, z - 1, z + 1, 3, EVEN, THATCH, THATCH);
        }
        spot(2, 0, 6, "beekeeper", SOUTH);
        // the honey shed
        for (int x = 6; x <= 10; x++) for (int z = 3; z <= 7; z++) {
            boolean side = x == 6 || x == 10, wall = side || z == 3 || z == 7, corner = side && (z == 3 || z == 7);
            put(x, -1, z, FLOOR);
            for (int y = 0; y <= 2; y++) put(x, y, z, "air");
            if (!wall) continue;
            rubble(x, -3, z, x, 0, z);
            for (int y = 1; y <= 2; y++) put(x, y, z, corner ? beam('y') : "mechanical:wattle_and_daub");
            put(x, 3, z, beam(side ? 'z' : 'x'));
        }
        int[] under = roof(true, 6, 11, 2, 8, 3, EVEN, THATCH, THATCH);
        for (int x : new int[] {6, 10}) gable(true, x, 2, under, 4, 1, null);
        door(8, 0, 3, "spruce", SOUTH, false);
        put(8, -1, 2, COPING);
        put(8, 0, 2, "air");
        window(10, 1, 5, EAST);
        piece(7, 0, 6, "craft_pot_shelf", NORTH, 0);
        piece(8, 0, 6, "craft_wax_pot", NORTH, 0);
        piece(9, 0, 6, "craft_candle_shelf", NORTH, 0);
        piece(7, 0, 5, "craft_pots", EAST, 0);
        piece(9, 0, 4, "library_bee_skep", WEST, 0);
        lantern(8, 2, 5);
        put(8, 3, 5, beam('x'));
        put(7, 3, 5, beam('x'));
        put(9, 3, 5, beam('x'));
        // outside: a water dish for the bees, an empty skep, beds of flowers
        for (int x : new int[] {7, 9, 10}) {
            put(x, 0, 2, "air");
            piece(x, 0, 2, x == 7 ? "library_bee_skep" : "street_planter", NORTH, 0);
        }
        put(10, 0, 0, "air");
        piece(10, 0, 0, "bird_bath", NORTH, 0);
        for (int x = 0; x <= 11; x++) if (x < 4 || x > 8) if (x != 10) put(x, 0, 0, "mechanical:wattle");
        return m;
    }

    public static final int STONECIRCLE_W = 24, STONECIRCLE_D = 22;

    /** Nine old standing stones in a ring, none like the next, one fallen; a low slab in the middle, moss and wild flowers. */
    public static Medieval stoneCircle(Medieval m, long seed) {
        return new TownFarms(m, seed).stoneCircle();
    }

    private void oldStone(int x, int y, int z) {
        double w = wave(x + y, z + y * 2, 2.5, 91);
        int n = noise(x, y, z);
        put(x, y, z, y <= 0 && n < 45 || n < 8 ? "mossy_cobblestone" : w < 0.38 ? "tuff" : w < 0.72 ? "andesite" : "stone");
    }

    private Medieval stoneCircle() {
        double cx = 11.5, cz = 10.5;
        for (int x = 0; x < 24; x++)
            for (int z = 0; z < 22; z++) {
                double d = Math.hypot((x - cx) / 12, (z - cz) / 11), w = wave(x, z, 3.5, 92);
                if (d > 1) continue;
                int n = noise(x, 0, z);
                if (Math.abs(d - 0.5) < 0.1 && w > 0.35 || d < 0.22) put(x, -1, z, n < 55 ? "coarse_dirt" : EARTH); // the ring feet have trodden
                else if (w < 0.36) put(x, -1, z, "moss_block");
                else if (n < 45) put(x, 0, z, n < 5 ? "oxeye_daisy" : n < 9 ? "cornflower" : n < 12 ? "azure_bluet" : n < 15 ? "lily_of_the_valley" : n < 21 ? "fern" : "short_grass");
                if (w < 0.3 && n > 80) put(x, 0, z, "moss_carpet");
            }
        for (int i = 0; i < 9; i++) {
            double a = Math.PI * 2 * (i + 0.5) / 9 + (wave(i * 3, 1, 1, 93) - 0.5) * 0.2;
            int x = (int) Math.round(cx + Math.sin(a) * 9), z = (int) Math.round(cz - Math.cos(a) * 8);
            boolean wideX = Math.abs(Math.cos(a)) > 0.6; // its broad face to the middle
            int high = 4 + noise(i, 3, 3) % 3;
            if (i == 6) { // the fallen one, half sunk, its socket open behind it
                for (int k = 0; k <= 4; k++) for (int j = 0; j <= 1; j++) {
                    oldStone(x + k, 0, z + j);
                    if (k == 4 || k == 0 && j == 1) put(x + k, 0, z + j, "andesite_slab");
                    else if (j == 0 && k >= 1 && k <= 2) put(x + k, 1, z + j, k == 1 ? "andesite_stairs[facing=east]" : "tuff_slab");
                    else if (noise(k, 5, j) < 60) put(x + k, 1, z + j, "moss_carpet");
                }
                put(x - 1, -1, z, "coarse_dirt");
                put(x - 1, 0, z, "cobblestone_slab");
                continue;
            }
            for (int j = 0; j <= 1; j++) {
                int px = wideX ? x + j : x, pz = wideX ? z : z + j, h = high - (j == (i & 1) ? 0 : 1 + noise(i, 4, 1) % 2);
                for (int y = -2; y < h; y++) oldStone(px, y, pz);
                // a weathered head: sloping, broken flat, or capped with moss
                Direction in = wideX ? j == 0 ? EAST : WEST : j == 0 ? SOUTH : NORTH;
                if (j == 0 && i % 3 == 1) for (int y = -2; y < h - 2; y++) oldStone(wideX ? px : px + (x < cx ? 1 : -1), y, wideX ? pz + (z < cz ? 1 : -1) : pz); // a thick one
                if (noise(i, 6, j) < 60) put(px, h, pz, stair(noise(i, 7, 0) < 50 ? "andesite" : "tuff", in, false));
                else if (noise(i, 8, j) < 50) put(px, h, pz, "moss_carpet");
                int qx = wideX ? px : x + (x < cx ? -1 : 1), qz = wideX ? z + (z < cz ? -1 : 1) : pz; // moss and ivy on the weather side
                if (noise(i, 9, j) < 60) for (int y = noise(i, 10, j) % 2; y < h - 1 - j; y++)
                    put(qx, y, qz, "vine[" + (wideX ? z < cz ? "south" : "north" : x < cx ? "east" : "west") + "=true]");
                else put(qx, 0, qz, "andesite_slab");
            }
        }
        for (int x = 10; x <= 13; x++) for (int z = 10; z <= 11; z++) { // the slab in the middle
            oldStone(x, 0, z);
            put(x, 0, z, x == 10 || x == 13 ? "mossy_cobblestone_slab" : z == 10 ? "andesite" : "mossy_cobblestone");
        }
        put(12, 1, 10, "white_candle[candles=3]");
        return m;
    }
}
