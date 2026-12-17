package com.mechanical.village;

import static net.minecraft.core.Direction.EAST;
import static net.minecraft.core.Direction.NORTH;
import static net.minecraft.core.Direction.SOUTH;
import static net.minecraft.core.Direction.WEST;

import com.mechanical.capital.CapitalBlocks;

import net.minecraft.core.Direction;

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

    private void put(int x, int y, int z, String spec) {
        m.put(x, y, z, spec);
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
        m.post(x, y, z, "bed_" + who, head.getOpposite());
    }

    private void piece(int x, int y, int z, String name, Direction facing, int look) {
        m.part(x, y, z, name, facing, look);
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
            for (int v = 0; v < 4; v++) m.set(fx, y + 3 - v, fz, CapitalBlocks.TimberFrameBlock.of(tint, p, u, v, axis));
            if (p == 1 && (u == 1 || u == 2)) window(fx, y + 1, fz, out);
        }
    }

    /** The gable in the plane {@code at} under a roof drawn by {@link #roof} from b0 on: timber framing, or {@code kind} where one is given. */
    private void gable(boolean alongX, int at, int b0, int[] under, int y, int tint, String kind) {
        for (int i = 1; i < under.length - 1; i++)
            for (int h = y; h < under[i]; h++) {
                int x = alongX ? at : b0 + i, z = alongX ? b0 + i : at;
                if (kind != null) put(x, h, z, kind);
                else m.set(x, h, z, CapitalBlocks.TimberFrameBlock.of(tint, 2, i - 1, 3 - (h - y) % 4, alongX ? Direction.Axis.Z : Direction.Axis.X));
            }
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
        m.post(c, 6, cz - 1, "miller", SOUTH);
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
        m.post(9, 5, 9, "miller", SOUTH);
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
        m.post(cx - 1, 0, 6, "sawyer", EAST);
        m.post(cx + 1, 0, 5, "sawyer", WEST);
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
}
