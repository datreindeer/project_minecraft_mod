package com.mechanical.village;

import com.mechanical.capital.CapitalBlocks;
import com.mechanical.capital.CapitalBlocks.TimberFrameBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;

/**
 * The walled towns' special buildings by the square (docs/town-lands-plan.md): the guild with its yard, the town mage's
 * tower, and the workshops. Each is drawn on a {@link Medieval} in its own plot, the front toward -z.
 */
final class TownWorks {
    static final int GUILD_W = 30, GUILD_D = 38;

    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, W = Direction.WEST;
    private static final String M = "mechanical:", COPING = M + "rampart_coping";

    private TownWorks() {}

    // ---------------------------------------------------------------- blocks

    private static void box(Medieval m, int x0, int y0, int z0, int x1, int y1, int z1, String spec) {
        for (int y = y0; y <= y1; y++) for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) m.put(x, y, z, spec);
    }

    /** The full block of a stair family: a mod stone or tile is its own, a wood's is its planks. */
    private static String full(String id) {
        return id.startsWith(M) ? id : id + "_planks";
    }

    private static void stair(Medieval m, int x, int y, int z, String id, Direction back, boolean top) {
        m.put(x, y, z, id + "_stairs[facing=" + back.getName() + ",half=" + (top ? "top" : "bottom") + "]");
    }

    private static void slab(Medieval m, int x, int y, int z, String id, boolean top) {
        m.put(x, y, z, id + "_slab[type=" + (top ? "top" : "bottom") + "]");
    }

    private static String beam(Direction.Axis a) {
        return M + "capital_beam[axis=" + a.getName() + "]";
    }

    private static void post(Medieval m, int x, int y0, int y1, int z) {
        box(m, x, y0, z, x, y1, z, beam(Direction.Axis.Y));
    }

    private static void casement(Medieval m, int x, int y, int z, Direction out, boolean lit) {
        for (int up = 0; up <= 1; up++)
            m.put(x, y + up, z, M + (lit ? "capital_casement_lit" : "capital_casement") + "[facing=" + out.getName() + ",half=" + (up == 0 ? "lower" : "upper") + "]");
    }

    /** A door in a wall, its leaf toward {@code out}. */
    private static void door(Medieval m, int x, int y, int z, Direction out, String wood) {
        for (int up = 0; up <= 1; up++) m.put(x, y + up, z, wood + "_door[facing=" + out.getName() + ",half=" + (up == 0 ? "lower" : "upper") + ",hinge=left]");
    }

    private static void pave(Medieval m, int x, int z, CapitalBlocks.Paving kind, int wear) {
        BlockPos p = m.world(x, -1, z);
        m.blocks.remove(p);
        m.blocks.put(p, CapitalBlocks.paving(kind, wear, p));
    }

    private static void flag(Medieval m, int x, int y, int z, Direction out) {
        m.put(x, y, z, m.arms.field().getSerializedName() + "_wall_banner[facing=" + out.getName() + "]");
        m.banners.add(m.world(x, y, z));
    }

    private static int noise(int x, int y, int z) {
        int h = x * 73428767 ^ y * 5237 ^ z * 912931;
        return ((h ^ (h >>> 13)) * 1274126177 >>> 8) % 100;
    }

    // ---------------------------------------------------------------- furniture

    /** A piece n blocks high, its parts from the floor up. */
    private static void tall(Medieval m, int x, int y, int z, String name, Direction f, int n) {
        for (int i = 0; i < n; i++) m.part(x, y + i, z, name, f, i);
    }

    /** A jointed piece (table, bench) of n blocks from x, z stepping {@code step}. */
    private static void run(Medieval m, int x, int y, int z, Direction step, int n, String name, Direction f) {
        boolean leftFirst = step == f.getClockWise();
        for (int i = 0; i < n; i++)
            m.part(x + step.getStepX() * i, y, z + step.getStepZ() * i, name, f, n == 1 ? 0 : i > 0 && i < n - 1 ? 2 : (i == 0) == leftFirst ? 1 : 3);
    }

    /** A bed with its head at x, z, the sleeper's head toward {@code head}, and who sleeps there. */
    private static void bed(Medieval m, int x, int y, int z, Direction head, String colour, String who) {
        m.put(x, y, z, colour + "_bed[part=head,facing=" + head.getName() + "]");
        m.put(x - head.getStepX(), y, z - head.getStepZ(), colour + "_bed[part=foot,facing=" + head.getName() + "]");
        m.post(x, y, z, "bed_" + who, head);
    }

    /** A fireplace three wide with its mantel, its middle at x, z, the fire looking {@code f}. */
    private static void hearth(Medieval m, int x, int y, int z, Direction f) {
        Direction left = f.getClockWise();
        for (int i = -1; i <= 1; i++) {
            int px = x + left.getStepX() * i, pz = z + left.getStepZ() * i;
            m.part(px, y, pz, "village_hearth", f, i + 1);
            m.part(px, y + 1, pz, "village_hearth", f, 3);
        }
    }

    // ---------------------------------------------------------------- walls and roofs

    /**
     * How a building is dressed: its wall stone, the cut stone of its corners, sills and steps (a stair family), its roof tile
     * and the family its gables' edges are laid in, the wood of its brackets, its limewash, and which storeys are stone.
     */
    private record Dress(String wall, String cut, String tile, String verge, String wood, int tint, boolean stoneBelow, boolean stoneAbove) {}

    /**
     * A storey's wall h high from y along x or z, a0..a1, at {@code at}: bays four wide, one letter each: w a window two
     * wide, b a braced bay, c one with curved braces. Stone, or a timber frame between posts (over a stone foot where h is 5).
     */
    private static void wall(Medieval m, Dress d, boolean stone, Direction out, int at, int a0, int a1, int y, int h, String bays) {
        boolean alongX = out.getAxis() == Direction.Axis.Z;
        for (int a = a0; a <= a1; a++) {
            int u = (a - a0) % 4, x = alongX ? a : at, z = alongX ? at : a;
            char bay = bays.charAt(Math.min((a - a0) / 4, bays.length() - 1));
            boolean end = a == a0 || a == a1, window = bay == 'w' && (u == 1 || u == 2) && a - u + 3 <= a1;
            for (int yy = y; yy < y + h; yy++) {
                int v = y + h - 1 - yy;
                if (window && (v == 1 || v == 2)) {
                    if (v == 2) casement(m, x, yy, z, out, noise(a - u, y, at) < 30);
                } else if (stone) m.put(x, yy, z, end || window ? d.cut : d.wall);
                else if (v == 4) m.put(x, yy, z, d.cut);
                else if (end) m.put(x, yy, z, beam(Direction.Axis.Y));
                else m.set(x, yy, z, TimberFrameBlock.of(d.tint, bay == 'w' ? 1 : bay == 'c' ? 2 : 0, u, v, alongX ? Direction.Axis.X : Direction.Axis.Z));
            }
            if (window && stone) slab(m, x + out.getStepX(), y + h - 4, z + out.getStepZ(), d.cut, true);
        }
    }

    /** How high course k of a roof lies over its eave: flared at the foot, then one and two up in turn. */
    private static int rise(int k) {
        return k + Math.max(0, k - 1) / 2;
    }

    /**
     * A steep gabled roof with its ridge along x or z from s0 to s1, its eaves in rows t0 and t1 at y. With {@code main} (the
     * eave's y and row z of a slope it runs into, and which way along z that climbs) only what shows over the slope is laid.
     * Returns the ridge's y.
     */
    private static int roof(Medieval m, Dress d, boolean ridgeX, int s0, int s1, int t0, int t1, int y, int[] main) {
        int half = (t1 - t0) / 2;
        for (int s = s0; s <= s1; s++) {
            String id = s == s0 && (main == null || main[2] > 0) || s == s1 && (main == null || main[2] < 0) ? d.verge : d.tile;
            int over = main == null || (s - main[1]) * main[2] < 0 ? Integer.MIN_VALUE : main[0] + rise((s - main[1]) * main[2]);
            for (int k = 0; k <= half; k++) {
                boolean ridge = k == half && (t1 - t0) % 2 == 0;
                int top = y + rise(k);
                if (top <= over) continue;
                for (int t : ridge ? new int[] {t0 + k} : new int[] {t0 + k, t1 - k}) {
                    int x = ridgeX ? s : t, z = ridgeX ? t : s;
                    for (int yy = k == 0 ? top : y + rise(k - 1); yy < top; yy++) if (yy > over) m.put(x, yy, z, full(id));
                    if (ridge) m.put(x, top, z, full(id));
                    else stair(m, x, top, z, id, ridgeX ? t == t0 + k ? S : N : t == t0 + k ? E : W, false);
                    if (k == half) slab(m, x, top + 1, z, id, false);
                }
            }
        }
        return y + rise(half);
    }

    /** The gable wall under {@link #roof}: the roof's rows t0..t1, the wall's a0..a1 at s, a window in its middle. */
    private static void gable(Medieval m, Dress d, boolean stone, Direction out, int s, int t0, int t1, int a0, int a1, int y) {
        boolean alongX = out.getAxis() == Direction.Axis.Z;
        for (int a = a0; a <= a1; a++) {
            int k = Math.min(a - t0, t1 - a), x = alongX ? a : s, z = alongX ? s : a;
            for (int yy = y; yy < y + rise(k - 1); yy++)
                if (stone) m.put(x, yy, z, yy == y ? d.cut : d.wall);
                else m.set(x, yy, z, TimberFrameBlock.of(d.tint, yy - y < 4 ? 0 : 2, a - a0, 3 - (yy - y) % 4, alongX ? Direction.Axis.X : Direction.Axis.Z));
        }
        for (int a = (a0 + a1) / 2; a <= (a0 + a1 + 1) / 2; a++) casement(m, alongX ? a : s, y + 2, alongX ? s : a, out, true);
    }

    /** A dormer three wide from x0 on the slope {@code main} (as in {@link #roof}): a lit window under its own gable. */
    private static void dormer(Medieval m, Dress d, int x0, int[] main) {
        int up = main[2], z0 = main[1] + 2 * up, y = main[0] + rise(2) + 1;
        for (int k = 2; main[0] + rise(k) < y + 2; k++)
            for (int x = x0; x <= x0 + 2; x += 2)
                for (int yy = Math.max(y, main[0] + rise(k) + 1); yy <= y + 1; yy++)
                    m.put(x, yy, main[1] + k * up, d.stoneAbove ? d.cut : k == 2 ? beam(Direction.Axis.Y) : full(d.wood));
        casement(m, x0 + 1, y, z0, up > 0 ? N : S, true);
        roof(m, d, false, Math.min(z0 - up, z0 + 6 * up), Math.max(z0 - up, z0 + 6 * up), x0 - 1, x0 + 3, y + 2, main);
        box(m, x0 + 1, y + 2, z0, x0 + 1, y + 3, z0, full(d.wood));
    }

    /** A four-sided roof over x0..x1, z0..z1 (square) from y up to its point. Returns its top. */
    private static int pyramid(Medieval m, String id, int x0, int x1, int z0, int z1, int y) {
        for (int k = 0; ; k++) {
            int ax = x0 + k, bx = x1 - k, az = z0 + k, bz = z1 - k, top = y + rise(k);
            for (int yy = k == 0 ? top : y + rise(k - 1); yy < top; yy++) box(m, ax, yy, az, bx, yy, bz, full(id));
            if (ax >= bx) {
                m.put(ax, top, az, full(id));
                return top;
            }
            for (int x = ax; x <= bx; x++)
                for (int z = az; z <= bz; z++) {
                    boolean ex = x == ax || x == bx, ez = z == az || z == bz;
                    if (ex && ez) m.put(x, top, z, id + "_stairs[facing=" + (z == az ? "south" : "north") + ",shape=" + ((x == ax) == (z == az) ? "outer_left" : "outer_right") + "]");
                    else if (ez) stair(m, x, top, z, id, z == az ? S : N, false);
                    else if (ex) stair(m, x, top, z, id, x == ax ? E : W, false);
                }
        }
    }

    private interface Cell {
        void at(int x, int z);
    }

    private static void disc(double r, double thick, Cell cell) {
        int n = (int) Math.ceil(r);
        for (int x = -n; x <= n; x++)
            for (int z = -n; z <= n; z++) {
                double far = Math.hypot(x, z);
                if (far <= r && far > r - thick) cell.at(x, z);
            }
    }

    private static Direction inward(int x, int z) {
        return Math.abs(x) >= Math.abs(z) ? x > 0 ? W : E : z > 0 ? N : S;
    }

    /** A pointed round roof over x, z from radius r at y to its tip h up, bent over by bx, bz at the top. */
    private static void hat(Medieval m, String tile, int x, int z, double r, int y, int h, int bx, int bz) {
        java.util.function.IntToDoubleFunction at = i -> i == 0 ? r : i > h ? 0 : 0.3 + (r - 1) * Math.pow(1 - i / (h + 1.0), 1.15);
        for (int i = 0; i <= h; i++) {
            double f = i / (double) h, next = at.applyAsDouble(i + 1);
            int cx = x + (int) Math.round(bx * f * f), cz = z + (int) Math.round(bz * f * f), yy = y + i;
            disc(at.applyAsDouble(i), r, (px, pz) -> { // a step where the next course lies further in, else straight up
                if (Math.hypot(px, pz) <= Math.max(next, 0.5)) m.put(cx + px, yy, cz + pz, tile);
                else stair(m, cx + px, yy, cz + pz, tile, inward(px, pz), false);
            });
        }
        m.put(x + bx, y + h + 1, z + bz, "lightning_rod");
    }

    /** A chimney stack of n blocks along z from y0 up to y1, its pots smoking. */
    private static void stack(Medieval m, Dress d, int x, int z, int n, int y0, int y1) {
        for (int i = 0; i < n; i++) {
            for (int y = y0; y < y1; y++) m.put(x, y, z + i, y == y1 - 2 ? d.cut : "bricks");
            m.put(x, y1, z + i, M + "capital_chimney_pot");
        }
    }

    /**
     * A stair winding up round a solid newel inside walls x0..x0+6, z0..z0+6, rising from the front left corner along the
     * front, three steps a side with a landing in every corner, to h over the floor (a multiple of three).
     */
    private static void winder(Medieval m, int x0, int z0, int h, String id, String newel) {
        box(m, x0 + 2, 0, z0 + 2, x0 + 4, h - 2, z0 + 4, newel);
        Direction step = E;
        int x = x0 + 1, z = z0 + 1;
        for (int up = 0; up < h; step = step.getClockWise()) {
            for (int i = 0; i < 3; i++, up++) {
                x += step.getStepX();
                z += step.getStepZ();
                stair(m, x, up, z, id, step, false);
                if (up > 0) stair(m, x, up - 1, z, id, step.getOpposite(), true);
            }
            x += step.getStepX();
            z += step.getStepZ();
            m.put(x, up - 1, z, full(id));
        }
    }

    /** The floor over a ground floor lies at UP, the eaves over an upper storey at EAVE (y 0: the ground floor). */
    private static final int UP = 5, EAVE = 9;

    /**
     * A house's shell within x0..x1, z0..z1 on its footing: the ground floor, with {@code eave} at EAVE a storey over it, stood
     * out {@code jetty} over the street, and a steep roof with its ridge along x or z, its eaves one out all round. {@code bays}:
     * the walls' (as in {@link #wall}) north, south, west and east below, then above. Returns the ridge's y.
     */
    private static int house(Medieval m, Dress d, int x0, int x1, int z0, int z1, int jetty, boolean ridgeX, int eave, String... bays) {
        int up = z0 - jetty;
        boolean over = eave > UP, stone = over ? d.stoneAbove : d.stoneBelow;
        box(m, x0, -3, z0, x1, -1, z1, d.wall);
        box(m, x0 + 1, -1, z0 + 1, x1 - 1, -1, z1 - 1, d.stoneBelow ? d.cut : "spruce_planks");
        box(m, x0, 0, z0, x1, eave, z1, "air");
        for (int i = 0; i < (over ? 8 : 4); i++) {
            Direction out = new Direction[] {N, S, W, E}[i % 4];
            int zn = i < 4 ? z0 : up;
            wall(m, d, i < 4 ? d.stoneBelow : d.stoneAbove, out, out == N ? zn : out == S ? z1 : out == W ? x0 : x1, i % 4 < 2 ? x0 : zn, i % 4 < 2 ? x1 : z1, i < 4 ? 0 : UP, i < 4 ? UP : eave - UP, bays[i]);
        }
        if (over) box(m, x0 + 1, UP, up + 1, x1 - 1, UP, z1 - 1, "spruce_planks");
        box(m, x0 + 1, eave, up + 1, x1 - 1, eave, z1 - 1, "spruce_planks");
        String bracket = stone ? d.cut : d.wood;
        int ridge = ridgeX ? roof(m, d, true, x0 - 1, x1 + 1, up - 1, z1 + 1, eave, null) : roof(m, d, false, up - 1, z1 + 1, x0 - 1, x1 + 1, eave, null);
        if (ridgeX) for (int x : new int[] {x0, x1}) gable(m, d, stone, x == x0 ? W : E, x, up - 1, z1 + 1, up, z1, eave);
        else for (int z : new int[] {up, z1}) gable(m, d, stone, z == up ? N : S, z, x0 - 1, x1 + 1, x0, x1, eave);
        for (int a = ridgeX ? x0 : up; a <= (ridgeX ? x1 : z1); a += 4) { // brackets under the eaves
            stair(m, ridgeX ? a : x0 - 1, eave - 1, ridgeX ? up - 1 : a, bracket, ridgeX ? S : E, true);
            stair(m, ridgeX ? a : x1 + 1, eave - 1, ridgeX ? z1 + 1 : a, bracket, ridgeX ? N : W, true);
        }
        if (over && jetty > 0) for (int x = x0; x <= x1; x += 4) stair(m, x, UP - 1, up, d.wood, S, true);
        return ridge;
    }

    /** A straight stair of UP + 1 steps from x, z along {@code step} to the floor over the ground floor, its well cut through that. */
    private static void flight(Medieval m, int x, int z, Direction step, String id) {
        for (int i = 0; i <= UP; i++, x += step.getStepX(), z += step.getStepZ()) {
            stair(m, x, i, z, id, step, false);
            if (i > 0) stair(m, x, i - 1, z, id, step.getOpposite(), true);
            box(m, x, i + 1, z, x, i + (i == UP ? 2 : 3), z, "air");
        }
    }

    // ---------------------------------------------------------------- the guild

    private static final Dress MAGIC = new Dress(M + "noble_ashlar", M + "noble_dressed", M + "arcane_tile", M + "noble_dressed", "dark_oak", 0, true, true);
    private static final Dress ARCHERS = new Dress(M + "rampart_ashlar_weathered", COPING, M + "capital_roof_tiles_green", "dark_oak", "dark_oak", 1, false, false);
    private static final Dress FIGHTERS = new Dress(M + "martial_rubble", M + "martial_dressed", M + "martial_tile", M + "martial_dressed", "spruce", 0, true, false);

    /** The top floor of the guild's tower. */
    private static final int DECK = 14;

    /**
     * The town's guild: 0 magic, 1 archery, 2 melee. A hall under a steep roof with a gabled porch bay, its stair in a
     * tower at the front corner, and behind it the walled training yard. Below: the hall, open to a gallery, with the board
     * of contracts, the guild's workroom and its store; above, the gallery, the dormitory and the master's room.
     */
    static void guild(Medieval m, int kind, long seed) {
        Dress d = kind == 0 ? MAGIC : kind == 1 ? ARCHERS : FIGHTERS;
        guildShell(m, d, kind);
        guildTower(m, d, kind);
        guildRooms(m, d, kind);
        guildYard(m, d, kind);
    }

    private static void guildShell(Medieval m, Dress d, int kind) {
        int up = kind == 1 ? 2 : 3; // the archers' upper floor stands out over the street
        int[] main = {EAVE, up - 1, 1};
        int ridge = house(m, d, 1, 28, 3, 16, 3 - up, true, EAVE, "wbwbbw", "wbwwbbw", "bwb", "bbwb", "wcwbww", "wcwwcww", "wcw", "bcwc");
        box(m, 28, EAVE, 2, 29, ridge + 1, 7, "air"); // the tower stands there
        stack(m, d, 9, 10, 2, 2, ridge + 4);
        for (int x = 1; x <= 21; x++) if (d.stoneBelow && (x < 12 || x > 18)) stair(m, x, 0, 2, d.cut, S, false);
        if (d.stoneAbove) {
            for (int x = 1; x <= 28; x++) {
                if (x < 22) m.put(x, UP, 3, M + "arcane_silvered");
                m.put(x, UP, 16, d.cut);
            }
            for (int z = 3; z <= 16; z++) for (int x : new int[] {1, 28}) m.put(x, UP, z, d.cut);
        }
        if (d.stoneBelow)
            for (int x : kind == 0 ? new int[] {1, 9} : new int[] {1, 5, 9}) {
                int top = kind == 0 ? UP + 1 : UP - 2;
                box(m, x, 0, 2, x, top, 2, d.wall);
                stair(m, x, top + 1, 2, d.cut, S, false);
            }
        bay(m, d, kind, up, main);
        dormer(m, d, 3, main);
        dormer(m, d, 7, main);
        for (int x : new int[] {4, 14, 22}) dormer(m, d, x, new int[] {EAVE, 17, -1});
        for (int x : new int[] {11, 19}) flag(m, x, UP + 2, up - 1, N);
    }

    /** The bay over the door: an open porch below, the guild's window above, its gable through the eaves. */
    private static void bay(Medieval m, Dress d, int kind, int up, int[] main) {
        int f = up - 1;
        box(m, 12, 0, 3, 18, 2, 3, d.stoneBelow ? d.wall : d.cut);
        box(m, 13, 3, 3, 17, 3, 3, d.stoneBelow ? d.wall : d.cut);
        for (int x : new int[] {12, 18}) {
            box(m, x, 0, f, x, 3, 2, d.cut);
            if (kind == 1) post(m, x, 1, 3, f);
        }
        box(m, 14, 0, 3, 16, 2, 3, d.cut);
        door(m, 15, 0, 3, N, "dark_oak");
        for (int x : new int[] {13, 17}) casement(m, x, 1, 3, N, true);
        for (int z = f; z <= 3; z++) { // the porch's arch, its ceiling the floor over it
            for (int x = 12; x <= 18; x++) m.put(x, 4, z, z == f ? d.stoneBelow ? d.cut : beam(Direction.Axis.X) : full(d.wood));
            if (z == 3) break;
            stair(m, 13, 3, z, d.stoneBelow ? d.cut : d.wood, W, true);
            stair(m, 17, 3, z, d.stoneBelow ? d.cut : d.wood, E, true);
        }
        box(m, 12, -1, f, 18, -1, 2, d.cut);
        for (int x = 13; x <= 17; x++) slab(m, x, -1, f - 1, d.cut, true);
        m.put(15, 3, 2, "lantern[hanging=true]");
        // the storey over it
        box(m, 13, UP, f + 1, 17, UP, up, "spruce_planks");
        box(m, 13, UP + 1, f + 1, 17, EAVE - 1, up, "air");
        for (int x = 12; x <= 18; x++)
            for (int y = UP; y < EAVE; y++) {
                boolean edge = x == 12 || x == 18;
                if (edge) for (int z = f; z <= up; z++) m.put(x, y, z, d.stoneAbove ? d.cut : beam(Direction.Axis.Y));
                else if (d.stoneAbove) m.put(x, y, f, y == UP ? d.cut : d.wall);
                else m.set(x, y, f, TimberFrameBlock.of(d.tint, 0, (x - 12) % 4, EAVE - 1 - y, Direction.Axis.X));
            }
        for (int x = 14; x <= 16; x++) casement(m, x, UP + 1, f, N, true);
        int tip = roof(m, d, false, f - 1, 12, 11, 19, EAVE, main);
        gable(m, d, d.stoneAbove, N, f, 11, 19, 12, 18, EAVE);
        // the guild's mark on the gable
        if (kind == 0) {
            m.put(15, tip + 1, f - 1, M + "arcane_crystal");
            for (int x : new int[] {14, 16}) m.part(x, 2, 2, "arcane_sconce", N, 0);
            for (int x : new int[] {6, 7}) for (int y = 1; y <= 3; y++) m.part(x, y, 2, "trellis", N, 2); // ivy on the blank bay
        }
        else if (kind == 1) m.put(15, tip + 2, f - 1, "lightning_rod");
        else m.part(15, UP, f - 1, "melee_trophy", N, 1);
    }

    /** The stair tower at the front corner, x 22..28, z 1..7: a mage's pointed hat, a lookout, or a battlemented keep. */
    private static void guildTower(Medieval m, Dress d, int kind) {
        int eave = DECK + 5;
        box(m, 23, 0, 2, 27, eave + 3, 6, "air");
        for (int x = 22; x <= 28; x++)
            for (int z = 1; z <= 7; z++) {
                boolean ex = x == 22 || x == 28, ez = z == 1 || z == 7;
                box(m, x, -3, z, x, -1, z, d.wall);
                if (!ex && !ez || kind == 0 && ex && ez) continue;
                for (int y = 0; y < (kind == 0 ? eave : DECK); y++)
                    if (kind == 1 && y > UP) {
                        if (ex && ez) m.put(x, y, z, beam(Direction.Axis.Y));
                        else m.set(x, y, z, TimberFrameBlock.of(d.tint, y > UP + 4 ? 2 : 0, ez ? x - 22 : z - 1, 3 - (y - UP - 1) % 4, ez ? Direction.Axis.X : Direction.Axis.Z));
                    } else m.put(x, y, z, ex && ez || y == 0 ? d.cut : y == UP || y == DECK ? kind == 0 ? M + "arcane_silvered" : d.cut : d.wall);
            }
        winder(m, 22, 1, DECK + 1, kind == 1 ? "spruce" : d.cut, d.wall);
        // into the hall below, onto the gallery's passage above
        door(m, 22, 0, 5, W, "dark_oak");
        box(m, 27, UP + 1, 7, 27, UP + 2, 7, "air");
        for (int y : new int[] {2, 8}) casement(m, 25, y, 1, N, true);
        for (int y : new int[] {3, 9}) casement(m, 28, y, 4, E, true);
        // the top floor, the stair's well along the front
        m.landings.add(m.world(27, DECK + 1, 2));
        box(m, 23, DECK, 3, 27, DECK, 6, "spruce_planks");
        m.put(23, DECK, 2, "air");
        for (int x = 23; x <= 26; x++) m.part(x, DECK + 1, 3, "rail", N, x == 23 ? 1 : x == 26 ? 3 : 2);
        if (kind == 0) hatTop(m, d, eave);
        else if (kind == 1) lookoutTop(m, d);
        else keepTop(m, d);
        if (kind == 0) for (int x : new int[] {24, 26}) tall(m, x, 10, 0, "arcane_tapestry", N, 2);
        if (kind != 2) flag(m, 25, 6, 0, N);
        else for (int i = 0; i < 4; i++) m.part(25, 4 + i, 0, "melee_great_banner", N, i);
    }

    private static void hatTop(Medieval m, Dress d, int eave) {
        for (int i = -1; i <= 1; i++) {
            casement(m, 25 + i, DECK + 2, 1, N, i != 0);
            casement(m, 28, DECK + 2, 4 + i, E, i != 0);
            casement(m, 22, DECK + 2, 4 + i, W, i != 0);
        }
        for (int x = 22; x <= 28; x++) for (int z = 1; z <= 7; z++) if ((x == 22 || x == 28) != (z == 1 || z == 7)) m.put(x, eave - 1, z, M + "arcane_silvered");
        hat(m, d.tile, 25, 4, 4.5, eave, 12, 0, 0);
        m.part(25, DECK + 1, 5, "telescope", N, 0);
        m.part(27, DECK + 1, 6, "arcane_desk", N, 0);
        tall(m, 23, DECK + 1, 6, "arcane_orrery", N, 2);
        m.part(25, DECK + 4, 5, "arcane_chandelier", N, 0);
    }

    private static void lookoutTop(Medieval m, Dress d) {
        for (int x = 22; x <= 28; x++)
            for (int z = 1; z <= 7; z++) {
                boolean ex = x == 22 || x == 28, ez = z == 1 || z == 7;
                if (!ex && !ez) continue;
                for (int y : new int[] {DECK, DECK + 4}) m.put(x, y, z, beam(ez ? Direction.Axis.X : Direction.Axis.Z));
                if (ex && ez) post(m, x, DECK + 1, DECK + 4, z);
                else m.part(x, DECK + 1, z, "rail", z == 1 ? N : z == 7 ? S : x == 22 ? W : E, 2);
            }
        for (int z : new int[] {1, 7}) {
            stair(m, 23, DECK + 3, z, d.wood, W, true);
            stair(m, 27, DECK + 3, z, d.wood, E, true);
        }
        for (int x : new int[] {22, 28}) {
            stair(m, x, DECK + 3, 2, d.wood, N, true);
            stair(m, x, DECK + 3, 6, d.wood, S, true);
        }
        int tip = pyramid(m, d.tile, 21, 29, 0, 8, DECK + 5);
        m.put(25, tip + 1, 4, "lightning_rod");
        m.part(27, DECK + 1, 6, "archery_arrow_barrel", N, 0);
        m.part(23, DECK + 1, 6, "archery_quiver_stand", N, 0);
        m.put(25, DECK + 5, 4, full(d.wood));
        m.put(25, DECK + 4, 4, "lantern[hanging=true]");
    }

    private static void keepTop(Medieval m, Dress d) {
        for (int x = 21; x <= 29; x++)
            for (int z = 0; z <= 8; z++) {
                boolean ex = x == 21 || x == 29, ez = z == 0 || z == 8;
                if (!ex && !ez) {
                    if (x == 22 || x == 28 || z == 1 || z == 7) m.put(x, DECK, z, d.cut);
                    continue;
                }
                if (!(ex && ez)) stair(m, x, DECK - 1, z, d.cut, z == 0 ? S : z == 8 ? N : x == 21 ? E : W, true);
                m.put(x, DECK, z, d.cut);
                m.put(x, DECK + 1, z, d.wall);
                boolean merlon = (x + z) % 2 == 1;
                if (merlon) m.put(x, DECK + 2, z, d.wall);
                slab(m, x, DECK + (merlon ? 3 : 2), z, d.cut, false);
            }
        m.part(25, DECK + 1, 5, "melee_brazier", N, 0);
        box(m, 27, DECK + 1, 6, 27, DECK + 6, 6, "spruce_fence");
        m.put(27, DECK + 7, 6, m.arms.field().getSerializedName() + "_banner[rotation=4]");
        m.banners.add(m.world(27, DECK + 7, 6));
        for (int i = 0; i < 3; i++) m.part(24 + i, DECK - 3, 0, "melee_shield_wall", N, i);
    }

    // ---------------------------------------------------------------- the guild's rooms

    private static void guildRooms(Medieval m, Dress d, int kind) {
        String table = kind == 0 ? "arcane_rite_table" : kind == 1 ? "archery_arrow_table" : "melee_hall_table";
        String bench = kind == 0 ? "arcane_bench" : kind == 1 ? "archery_lodge_bench" : "melee_hall_bench";
        String lamp = kind == 0 ? "arcane_chandelier" : kind == 1 ? "archery_lodge_chandelier" : "melee_chandelier";
        String cloth = kind == 0 ? "purple" : kind == 1 ? "green" : "red";
        // the cross walls: workroom | hall | store below; dormitory | gallery | master's room above
        String inner = d.stoneBelow ? d.wall : full(d.wood);
        box(m, 9, 0, 4, 9, UP - 1, 15, inner);
        box(m, 22, 0, 8, 22, UP - 1, 15, inner);
        for (int x : new int[] {9, 22}) box(m, x, UP + 1, x == 9 ? 4 : 8, x, EAVE - 1, 15, full(d.wood));
        box(m, 23, UP + 1, 9, 27, EAVE - 1, 9, full(d.wood));
        box(m, 22, UP + 1, 8, 22, UP + 2, 8, "air");
        door(m, 9, 0, 6, E, "spruce");
        door(m, 22, 0, 11, W, "spruce");
        door(m, 9, UP + 1, 6, E, "spruce");
        door(m, 25, UP + 1, 9, N, "spruce");
        box(m, 19, 0, 16, 21, 2, 16, d.stoneBelow ? d.cut : beam(Direction.Axis.Y)); // out to the yard
        box(m, 19, 3, 16, 21, 3, 16, d.stoneBelow ? d.cut : beam(Direction.Axis.X));
        door(m, 20, 0, 16, S, "dark_oak");
        // the hall, open to the gallery: a rail round the well between four posts, a beam over it for the lights
        box(m, 13, UP, 7, 18, UP, 12, "air");
        for (int z : new int[] {6, 13}) {
            for (int x = 13; x <= 18; x++) m.part(x, UP + 1, z, "rail", z == 6 ? N : S, 2);
            for (int x : new int[] {12, 19}) post(m, x, 0, EAVE - 1, z);
        }
        for (int z = 7; z <= 12; z++) for (int x : new int[] {12, 19}) m.part(x, UP + 1, z, "rail", x == 12 ? W : E, 2);
        box(m, 15, EAVE - 1, 4, 15, EAVE - 1, 15, beam(Direction.Axis.Z));
        for (int z : new int[] {8, 11}) m.part(15, EAVE - 2, z, lamp, N, 0);
        // the contracts on the board across the back, the long table, the fire
        String[] board = {"order_board", "order_board_b", "order_board_c", "order_board_d"};
        for (int i = 0; i < 15; i++) m.part(13 + i % 5, i / 5, 15, board[i / 4], N, i % 4);
        run(m, 14, 0, 9, E, 4, table, N);
        run(m, 14, 0, 8, E, 4, bench, S);
        run(m, 14, 0, 10, E, 4, bench, N);
        box(m, 14, 0, 4, 16, 0, 6, cloth + "_carpet");
        hearth(m, 10, 0, 10, E);
        m.part(10, 0, 13, "village_firewood", E, 0);
        m.post(18, 0, 13, "guild_master", N).post(11, 0, 10, "guild_member", W).post(15, 0, 7, "guild_member", S);
        // the master's room, the store under it
        bed(m, 24, UP + 1, 15, S, cloth, "guild");
        m.part(27, UP + 1, 12, kind == 0 ? "arcane_desk" : "desk", W, 0);
        m.part(26, UP + 1, 12, kind == 0 ? "arcane_chair" : "village_chair", E, 0);
        tall(m, 27, UP + 1, 15, "wardrobe", N, 2);
        tall(m, 27, UP + 1, 14, "bookcase", W, 2);
        m.part(23, UP + 1, 12, "coffer", E, 0);
        box(m, 25, UP + 1, 11, 25, UP + 1, 13, cloth + "_carpet");
        for (int[] l : new int[][] {{25, EAVE, 12}, {25, EAVE, 8}, {25, UP, 12}, {6, EAVE, 7}, {6, EAVE, 12}, {5, UP, 9}, {11, UP, 5}, {20, UP, 5}})
            m.put(l[0], l[1] - 1, l[2], "lantern[hanging=true]");
        m.part(27, 0, 15, "crate", W, 0);
        m.part(27, 1, 15, "crate", W, 0);
        m.part(27, 0, 14, "sacks", W, 0);
        m.part(27, 0, 13, "crate", W, 0);
        m.part(26, 0, 15, "keg", N, 1);
        m.part(25, 0, 15, "keg", N, 0);
        m.part(24, 0, 15, "village_chest", N, 0);
        m.part(23, 0, 15, "village_shelf", N, 0);
        // the dormitory: four beds along the end wall, a chest at each foot
        for (int i = 0; i < 4; i++) {
            int z = 6 + i * 3;
            bed(m, 2, UP + 1, z, W, cloth, "guild");
            m.part(2, UP + 1, z - 1, "village_bedside", E, i % 2);
            m.part(4, UP + 1, z, "village_chest", W, 0);
        }
        for (int i = 0; i < 2; i++) m.part(8, UP + 2, 10 + i * 2, "village_peg_rail", W, i);
        m.part(8, UP + 1, 14, "village_washtub", W, 0);
        run(m, 8, UP + 1, 9, S, 4, "village_bench", W);
        m.post(20, UP + 1, 14, "guild_member", S).post(5, 0, 13, "guild_member", S);
        if (kind == 0) magicRooms(m);
        else if (kind == 1) archeryRooms(m);
        else meleeRooms(m);
    }

    /** The study: books round the walls, the alchemist's bench, a crystal ball; more books along the gallery. */
    private static void magicRooms(Medieval m) {
        for (int z : new int[] {4, 5, 6, 10, 11, 12}) tall(m, 2, 0, z, "bookcase", E, 2);
        for (int x = 3; x <= 4; x++) tall(m, x, 0, 15, "bookcase", N, 2);
        m.part(5, 0, 14, "arcane_desk", N, 0);
        run(m, 8, 0, 9, S, 5, "arcane_alchemy_bench", W);
        for (int i = 0; i < 3; i++) m.part(8, 2, 10 + i, "arcane_potion_shelf", W, i);
        m.part(8, 0, 15, "arcane_scroll_rack", W, 1);
        m.part(5, 0, 8, "arcane_crystal_ball", N, 0);
        box(m, 4, 0, 10, 6, 0, 11, "purple_carpet");
        m.part(6, 0, 4, "arcane_tome_stand", S, 0);
        for (int x : new int[] {11, 12}) tall(m, x, 1, 15, "arcane_star_chart", N, 2);
        for (int z : new int[] {7, 14}) tall(m, 10, 2, z, "arcane_tapestry", E, 2);
        for (int x : new int[] {10, 21}) tall(m, x, 0, 4, "arcane_lamp", N, 3);
        tall(m, 21, 0, 14, "arcane_focus", W, 2);
        tall(m, 21, 0, 8, "arcane_staff_rack", W, 2);
        for (int x : new int[] {11, 12, 14, 17, 19}) tall(m, x, UP + 1, 15, "bookcase", N, 2);
        for (int z : new int[] {10, 12}) tall(m, 21, UP + 1, z, "bookcase", W, 2);
        m.part(20, UP + 1, 15, "arcane_tome_stand", N, 0);
        m.part(11, UP + 1, 4, "arcane_floating_books", S, 0);
        m.part(20, UP + 1, 4, "arcane_desk", S, 0);
        m.part(27, UP + 1, 10, "arcane_wand_case", W, 0);
        m.part(23, 0, 9, "arcane_geode", E, 0);
        m.part(23, 0, 13, "arcane_storm_jar", E, 0);
        tall(m, 27, 0, 9, "arcane_herb_rack", W, 2);
    }

    /** The fletcher's room: benches, staves, quivers and the stringing jig; trophies of the hunt in the hall. */
    private static void archeryRooms(Medieval m) {
        run(m, 3, 0, 15, E, 4, "archery_fletcher_bench", N);
        run(m, 2, 0, 5, S, 4, "archery_bowyer_bench", E);
        m.part(8, 0, 15, "archery_string_jig", N, 0);
        for (int z : new int[] {9, 11}) tall(m, 8, 0, z, "archery_bow_rack", W, 2);
        m.part(8, 0, 13, "archery_arrow_barrel", W, 0);
        m.part(2, 0, 11, "archery_quiver_stand", E, 0);
        m.part(2, 0, 13, "archery_arrow_barrel", E, 0);
        m.part(7, 0, 4, "craft_shaving_horse", S, 0);
        for (int x : new int[] {11, 18}) m.part(x, 3, 15, "archery_trophy", N, x == 11 ? 0 : 1);
        for (int z : new int[] {7, 14}) tall(m, 10, 1, z, "archery_banner", E, 2);
        for (int z : new int[] {8, 9}) tall(m, 21, 0, z, "archery_bow_rack", W, 2);
        m.part(21, 0, 4, "archery_quiver_stand", S, 0);
        m.part(10, 0, 4, "archery_arrow_barrel", S, 0);
        m.part(21, 0, 14, "archery_falcon_perch", W, 0);
        run(m, 12, UP + 1, 15, E, 4, "archery_lodge_bench", N);
        for (int x : new int[] {11, 17}) m.part(x, UP + 2, 15, "archery_trophy", N, 0);
        m.part(20, UP + 1, 15, "archery_string_jig", N, 0);
        m.part(21, UP + 1, 12, "archery_pavise", W, 0);
        m.part(20, UP + 1, 4, "library_map_table", S, 0);
        m.part(23, 0, 9, "archery_straw_bale", E, 0);
        m.part(23, 1, 9, "archery_straw_bale", S, 0);
        m.part(27, 0, 9, "archery_hide_rack", N, 0);
        m.part(23, 0, 13, "archery_arrow_barrel", E, 0);
    }

    /** The armoury: arms on the walls, harness on its stands, the armourer's bench and grindstone; shields in the hall. */
    private static void meleeRooms(Medieval m) {
        for (int z : new int[] {5, 10, 12}) tall(m, 2, 0, z, "melee_weapon_rack", E, 2);
        for (int z = 9; z <= 13; z += 2) tall(m, 8, 0, z, "melee_armour_stand", W, 2);
        m.part(8, 0, 4, "melee_grindstone", W, 0);
        run(m, 4, 0, 15, E, 3, "craft_workbench", N);
        m.part(2, 0, 15, "melee_arms_chest", N, 0);
        run(m, 4, 0, 10, E, 3, "melee_hall_table", N);
        m.part(8, 0, 15, "melee_practice_bin", N, 0);
        for (int x : new int[] {11, 18}) m.part(x, 2, 15, "melee_trophy", N, x == 11 ? 0 : 1);
        for (int z : new int[] {7, 14}) tall(m, 10, 1, z, "melee_banner", E, 2);
        for (int i = 0; i < 3; i++) m.part(21, 2, 8 + i, "melee_shield_wall", W, i);
        m.part(21, 0, 4, "melee_water_barrel", S, 0);
        tall(m, 10, 0, 4, "melee_spear_rack", S, 2);
        tall(m, 21, 0, 14, "melee_armour_stand", W, 2);
        run(m, 12, UP + 1, 15, E, 4, "melee_hall_bench", N);
        for (int i = 0; i < 3; i++) m.part(11 + i * 4, UP + 3, 15, "melee_shield_wall", N, i);
        m.part(20, UP + 1, 15, "melee_quartermaster_desk", N, 0);
        m.part(21, UP + 2, 12, "melee_tally_board", W, 0);
        m.part(20, UP + 1, 4, "library_map_table", S, 0);
        m.part(23, 0, 9, "melee_weights", E, 0);
        tall(m, 27, 0, 9, "melee_spear_rack", W, 2);
        m.part(23, 0, 13, "melee_arms_chest", E, 0);
    }

    // ---------------------------------------------------------------- the guild's yard

    /** The training yard, x 1..28, z 17..36, walled round, a gate in its far wall (the archers': in the side, at x 29). */
    private static void guildYard(Medieval m, Dress d, int kind) {
        for (int x = 1; x <= 28; x++)
            for (int z = 17; z <= 36; z++) {
                int n = noise(x / 2 + 7, 3, z / 2);
                double far = Math.hypot(x - 14.5, z - 27.5);
                if (kind == 0) {
                    if (far < 6.2 && far > 5.2) m.put(x, -1, z, M + "arcane_dressed");
                    else if (far <= 5.2 || Math.abs(x - 14.5) < 1.2 || Math.abs(z - 27.5) < 1.2 || z <= 18) pave(m, x, z, CapitalBlocks.Paving.FLAG, n < 30 ? 2 : 0);
                    else m.put(x, -1, z, "grass_block");
                } else if (kind == 1) m.put(x, -1, z, z <= 21 || Math.abs((x - 1) % 7 - 3) * 45 + noise(x, 5, z) < 88 ? M + "trodden_earth" : "grass_block");
                else m.put(x, -1, z, Math.abs(x - 19) <= 5 && Math.abs(z - 28) <= 5 ? M + "arena_sand" : noise(x, 5, z) < 78 ? M + "trodden_earth" : noise(x, 5, z) < 93 ? "coarse_dirt" : "gravel");
            }
        for (int x = 0; x <= 29; x++)
            for (int z = 17; z <= 37; z++) {
                if (x > 0 && x < 29 && z < 37) continue;
                boolean pier = z == 37 ? x % 7 == 0 || x == 29 : (z - 17) % 5 == 0;
                int high = kind == 1 && z == 37 ? 4 : 2; // boards behind the butts
                box(m, x, -3, z, x, -1, z, d.wall);
                for (int y = 0; y <= high; y++)
                    if (kind == 1) m.put(x, y, z, y == 0 ? d.wall : pier ? beam(Direction.Axis.Y) : "spruce_planks");
                    else m.put(x, y, z, pier ? d.cut : d.wall);
                if (pier) m.put(x, high + 1, z, kind == 1 ? beam(Direction.Axis.Y) : d.cut);
                if (pier && kind != 1 && (z == 37 ? x % 14 == 0 : (z - 17) % 10 == 0)) m.put(x, high + 2, z, "lantern");
                else slab(m, x, high + (pier ? 2 : 1), z, kind == 1 ? "dark_oak" : d.cut, false);
            }
        if (kind == 1) door(m, 29, 0, 19, E, "spruce"); // beside the shooting line, not behind the butts
        else for (int x = 11; x <= 12; x++)
            for (int up = 0; up <= 1; up++) m.put(x, up, 37, "spruce_door[facing=south,half=" + (up == 0 ? "lower,hinge=left]" : "upper,hinge=left]").replace("left", x == 11 ? "left" : "right"));
        if (kind == 0) magicYard(m);
        else if (kind == 1) archeryYard(m, d);
        else meleeYard(m, d);
    }

    private static void magicYard(Medieval m) {
        for (int i = 0; i < 4; i++) { // a quarter of the yard each
            m.part(14 + i % 2, 0, 27 + i / 2, "arcane_rune_circle", N, i);
            int sx = i % 2 == 0 ? -1 : 1, sz = i < 2 ? -1 : 1, x = i % 2 == 0 ? 14 : 15, z = i < 2 ? 27 : 28;
            tall(m, x + sx * 4, 0, z + sz * 4, "arcane_standing_stone", sx < 0 ? E : W, 3);
            m.part(x + sx * 2, 0, z + sz * 3, i % 3 == 0 ? "arcane_flame_brazier" : "arcane_frost_brazier", N, 0);
            run(m, i % 2 == 0 ? 3 : 23, 0, i < 2 ? 19 : 36, E, 4, "arcane_herb_planter", i < 2 ? S : N);
            tall(m, i % 2 == 0 ? 1 : 28, 0, i < 2 ? 22 : 33, "arcane_lamp", N, 3);
        }
        for (int x : new int[] {1, 28}) {
            tall(m, x, 0, 27, "arcane_focus", x == 1 ? E : W, 2);
            run(m, x, 0, 24, S, 2, "arcane_bench", x == 1 ? E : W);
            run(m, x, 0, 29, S, 2, "arcane_bench", x == 1 ? E : W);
        }
        for (int x : new int[] {9, 20}) tall(m, x, 0, 35, "arcane_target", N, 2);
        for (int x : new int[] {14, 17}) tall(m, x, 0, 35, "arcane_practice_dummy", N, 2);
        m.part(11, 0, 19, "arcane_moon_dial", S, 0);
        m.post(9, 0, 32, "guild_train", S).post(20, 0, 32, "guild_train", S).post(12, 0, 27, "guild_train", E).post(17, 0, 28, "guild_train", W);
    }

    private static void archeryYard(Medieval m, Dress d) {
        // the shooting line under its pent, four lanes to the butts before the boards
        for (int x = 1; x <= 28; x++) {
            if (x % 9 == 1) post(m, x, 0, 2, 21);
            m.put(x, 3, 21, beam(Direction.Axis.X));
            for (int z = 18; z <= 22; z++) slab(m, x, z <= 19 ? 4 : 3, z, d.tile, z == 18 || z == 20);
        }
        for (int x = 1; x <= 28; x++) for (int z = 21; z <= 22; z++) slab(m, x, 4, z, d.tile, false);
        for (int i = 0; i < 4; i++) {
            int x = 4 + i * 7;
            for (int p = 0; p < 2; p++) m.part(x, p, 34, "archery_target", N, i % 2 == 0 ? p + 2 : p);
            run(m, x - 1, 0, 36, E, 3, "archery_clout_butt", N);
            for (int s = -2; s <= 2; s += 4) {
                m.part(x + s, 0, 35, "archery_straw_bale", N, 0);
                if (i % 2 == 0) m.part(x + s, 1, 35, "archery_straw_bale", E, 0);
            }
            m.part(x + 1, 0, 20, "archery_arrow_barrel", S, 0);
            m.part(x - 1, 0, 20, "archery_quiver_stand", S, 0);
            if (i < 3) for (int z = 23; z <= 33; z += 5) m.part(x + 3, 0, z, "archery_line_post", N, 0);
            m.post(x, 0, 22, "guild_train", S);
        }
        for (int z : new int[] {24, 28}) {
            m.part(1, 0, z, "archery_falcon_perch", E, 0);
            m.part(28, 0, z, "archery_hide_rack", W, 0);
        }
    }

    private static void meleeYard(Medieval m, Dress d) {
        // the ring, 11 square, open toward the house
        int cx = 19, cz = 28, h = 5;
        Direction[] corners = {N, E, S, W};
        int[][] at = {{-h, -h}, {h, -h}, {h, h}, {-h, h}};
        for (int k = 0; k < 4; k++) m.part(cx + at[k][0], 0, cz + at[k][1], "melee_ring_corner", corners[k], 0);
        for (Direction side : corners)
            for (int t = -h + 1; t < h; t++) {
                boolean alongX = side.getAxis() == Direction.Axis.Z;
                int x = alongX ? cx + t : cx + side.getStepX() * h, z = alongX ? cz + side.getStepZ() * h : cz + t;
                if (side == N && Math.abs(t) <= 1) continue;
                boolean gate = side == N && Math.abs(t) == 2;
                if (gate || t % 3 == 0) m.part(x, 0, z, "melee_ring_post", alongX ? N : E, !gate ? 2 : t < 0 ? 3 : 1);
                else m.part(x, 0, z, "melee_ring_rope", alongX ? N : E, 0);
            }
        // the arms' pent along the west wall
        for (int z = 20; z <= 34; z++) {
            for (int x = 1; x <= 3; x++) slab(m, x, x == 1 ? 4 : 3, z, d.tile, x == 2);
            if (z % 7 == 6) post(m, 3, 0, 2, z);
        }
        for (int z = 21; z <= 33; z += 2) {
            tall(m, 1, 0, z, z % 4 == 1 ? "melee_weapon_rack" : "melee_spear_rack", E, 2);
            m.part(1, 1, z + 1, "melee_shield_wall", E, z % 3);
        }
        // dummies and a pell between, the weights by the house
        for (int i = 0; i < 3; i++) tall(m, 8, 0, 24 + i * 5, i == 1 ? "melee_pell" : "melee_training_dummy", N, 2);
        for (int x : new int[] {5, 14}) tall(m, x, 0, 35, "melee_sandbag_frame", N, 2);
        for (int i = 0; i < 3; i++) m.part(24 + i, 0, 18, "melee_weights", S, i);
        run(m, 21, 0, 18, E, 2, "melee_weight_bar", S);
        run(m, 27, 0, 24, S, 4, "melee_hall_bench", W);
        m.part(27, 0, 29, "melee_water_barrel", W, 0);
        m.part(27, 0, 31, "melee_practice_bin", W, 0);
        for (int x : new int[] {12, 26}) for (int z : new int[] {21, 35}) m.part(x, 0, z, "melee_brazier", N, 0);
        m.post(8, 0, 23, "guild_train", S).post(8, 0, 28, "guild_train", S).post(17, 0, 28, "guild_train", E).post(20, 0, 28, "guild_train", W);
    }

    // ---------------------------------------------------------------- the town mage

    static final int MAGE_W = 18, MAGE_D = 18;

    /** A small spiral stair round a post at x, z: from the floor at y up four to the next, a step and a landing in turn. */
    private static void spiral(Medieval m, int x, int z, int y, String id) {
        Direction step = S;
        int px = x - 1, pz = z - 1;
        for (int i = 0; i < 4; i++) { // each side: a step up its middle, level at its corner
            stair(m, px + step.getStepX(), y + i, pz + step.getStepZ(), id, step, false);
            if (i > 0) stair(m, px + step.getStepX(), y + i - 1, pz + step.getStepZ(), id, step.getOpposite(), true);
            px += 2 * step.getStepX();
            pz += 2 * step.getStepZ();
            m.put(px, y + i, pz, full(id));
            step = step.getCounterClockWise();
        }
        box(m, x, y, z, x, y + 4, z, beam(Direction.Axis.Y));
    }

    /**
     * The town mage's home: a crooked round tower, its top storey leaning out to one side under a bent hat of purple tiles,
     * in a fenced garden of herbs and flowers. Below the shop where the mage is asked for help, over it the study, on top
     * the bedchamber. The gate and the path to the door in columns 8 and 9.
     */
    static void mageTower(Medieval m, long seed) {
        int cx = 9, cz = 10;
        Dress d = new Dress(M + "rampart_ashlar_weathered", COPING, M + "arcane_tile", "dark_oak", "dark_oak", 0, true, false);
        // the garden: turf, the path of flags, the fence between stone posts
        for (int x = 0; x < MAGE_W; x++)
            for (int z = 0; z < MAGE_D; z++) {
                boolean rim = x == 0 || z == 0 || x == MAGE_W - 1 || z == MAGE_D - 1, gate = z == 0 && (x == 8 || x == 9);
                m.put(x, -1, z, "grass_block");
                if (z <= 5 && (x == 8 || x == 9) || Math.abs(Math.hypot(x - cx, z - cz) - 6.4) < 0.75 && noise(x, 2, z) < 80) pave(m, x, z, CapitalBlocks.Paving.FLAG, noise(x, 1, z) < 45 ? 2 : 0);
                if (!rim || gate) continue;
                boolean post = (x == 0 || x == MAGE_W - 1) && z % 17 == 0 || x == 7 && z == 0 || x == 10 && z == 0;
                box(m, x, -3, z, x, -2, z, "cobblestone");
                m.put(x, -1, z, "mossy_cobblestone");
                if (post) {
                    box(m, x, 0, z, x, 1, z, d.cut);
                    m.put(x, 2, z, "lantern");
                } else m.put(x, 0, z, "dark_oak_fence");
            }
        for (int x = 8; x <= 9; x++) m.put(x, 0, 0, "dark_oak_fence_gate[facing=north,open=true]");
        // the shaft: rough stone below, limewash and posts over it, the top storey one out on brackets and one to the side
        disc(5.3, 6, (x, z) -> box(m, cx + x, -3, cz + z, cx + x, -1, cz + z, Math.hypot(x, z) <= 4.3 ? "spruce_planks" : d.wall));
        for (int y = 0; y <= 7; y++) {
            int level = y;
            disc(5.3, 6, (x, z) -> {
                boolean in = Math.hypot(x, z) <= 4.3;
                String wall = level <= 2 || level == 3 && noise(x, 1, z) < 60 ? d.wall : level == 3 || level == 7 ? d.cut : (x + 20) % 3 == 2 && Math.abs(z) > 3 || (z + 20) % 3 == 2 && Math.abs(x) > 3 ? beam(Direction.Axis.Y) : M + "lime_plaster";
                m.put(cx + x, level, cz + z, in ? level % 4 == 3 ? "spruce_planks" : "air" : wall);
            });
        }
        int tx = cx + 1;
        disc(6.3, 1.4, (x, z) -> stair(m, tx + x, 6, cz + z, d.wood, inward(x, z), true));
        disc(5.3, 6, (x, z) -> { // the brackets reach out only past the shaft
            if (m.blocks.get(m.world(cx + x, 6, cz + z)).getBlock() instanceof net.minecraft.world.level.block.StairBlock) m.put(cx + x, 6, cz + z, Math.hypot(x, z) <= 4.3 ? "air" : M + "lime_plaster");
        });
        for (int y = 7; y <= 11; y++) {
            int level = y;
            disc(6.3, 7, (x, z) -> {
                boolean in = Math.hypot(x, z) <= 5.2, post = Math.abs(x) == 2 || Math.abs(z) == 2 || Math.abs(x) == 4 && Math.abs(z) == 4;
                m.put(tx + x, level, cz + z, in ? level == 7 ? "spruce_planks" : "air" : level == 7 || level == 11 ? beam(Math.abs(x) > Math.abs(z) ? Direction.Axis.Z : Direction.Axis.X) : post ? beam(Direction.Axis.Y) : M + "lime_plaster");
            });
        }
        disc(5.3, 6, (x, z) -> m.put(tx + x, 11, cz + z, "spruce_planks"));
        hat(m, d.tile, tx, cz, 7.3, 12, 11, 3, -2);
        // windows on three sides of each storey, boxes of flowers under the front ones
        for (int y : new int[] {1, 4}) {
            casement(m, cx - 5, y, cz, W, true);
            casement(m, cx + 5, y, cz - 1, E, y == 4);
            if (y == 4) for (int x = cx - 1; x <= cx + 1; x++) casement(m, x, y, cz - 5, N, true);
        }
        for (int i = -1; i <= 1; i++) {
            casement(m, tx + i, 9, cz - 6, N, true);
            m.part(tx + i, 8, cz - 7, "inn_window_box", N, (i + 1) % 2);
            casement(m, tx + 6, 9, cz + i, E, i != 0);
            casement(m, tx - 6, 9, cz + i, W, i == 0);
        }
        casement(m, tx, 9, cz + 6, S, true);
        // the door under its little hood
        door(m, cx, 0, cz - 5, N, "dark_oak");
        m.put(cx, 2, cz - 5, d.cut);
        for (int x = cx - 1; x <= cx + 1; x++) stair(m, x, 2, cz - 6, d.tile, S, false);
        for (int x : new int[] {cx - 1, cx + 1}) m.put(x, 1, cz - 6, "air");
        m.part(cx + 1, 1, cz - 6, "arcane_sconce", N, 0);
        // the stair, the chimney by the far wall with the shop's hearth in its foot
        for (int y : new int[] {0, 4}) {
            box(m, cx - 1, y + 3, cz + 1, cx + 1, y + 3, cz + 3, "air");
            spiral(m, cx, cz + 2, y, "dark_oak");
        }
        m.landings.add(m.world(cx - 1, 8, cz));
        box(m, cx + 4, 2, cz + 1, cx + 4, 19, cz + 1, "bricks");
        m.put(cx + 4, 20, cz + 1, M + "capital_chimney_pot");
        mageRooms(m, cx, cz);
        // the garden's beds: herbs along the front fence, flowers along the sides, the hive, the cauldron on its coals
        for (int x : new int[] {1, 12}) run(m, x, 0, 1, E, 5, "arcane_herb_planter", S);
        for (int x : new int[] {1, 2, 15, 16}) for (int z = 3; z <= 6; z++) m.part(x, 0, z, "flower_bed", N, x % 14 == 1 ? 3 : z % 2);
        for (int z = 11; z <= 14; z++) m.part(1, 0, z, "flower_bed", N, 2 + z % 2);
        run(m, 5, 0, 16, E, 6, "arcane_herb_planter", N);
        m.part(1, 0, 16, "beehive", E, 0);
        m.part(3, 0, 16, "library_bee_skep", N, 0);
        m.part(4, 0, 3, "arcane_cauldron", N, 0);
        m.part(4, 0, 5, "village_stool", N, 0);
        m.part(13, 0, 3, "arcane_moon_dial", N, 0);
        m.part(14, 0, 16, "village_firewood", N, 0);
        m.part(15, 0, 16, "street_gutter_barrel", N, 0);
        run(m, 16, 0, 8, S, 2, "garden_bench", W);
        for (int z : new int[] {2, 4}) for (int x : new int[] {7, 10}) if (z == 2) tall(m, x, 0, z, "arcane_lamp", N, 3);
        for (int[] f : new int[][] {{3, 8}, {15, 12}, {12, 2}, {2, 9}, {16, 14}, {5, 2}, {12, 4}, {14, 15}}) m.put(f[0], 0, f[1], (f[0] + f[1]) % 2 == 0 ? "allium" : "fern");
        for (int y = 1; y <= 5; y++) for (int z = cz - 1; z <= cz + 1; z++) if (z != cz && noise(y, 8, z) < 75) m.put(cx - 6, y, z, "vine[east=true]");
    }

    private static void mageRooms(Medieval m, int cx, int cz) {
        // the shop: the counter across from the door, potions behind it, a chair for who waits
        for (int i = -1; i <= 1; i++) {
            m.part(cx + 4, 0, cz + i, "village_hearth", W, i + 1);
            m.part(cx + 4, 1, cz + i, "village_hearth", W, 3);
        }
        run(m, cx - 2, 0, cz - 1, E, 3, "arcane_alchemy_bench", N);
        m.part(cx - 4, 0, cz, "arcane_scroll_rack", E, 0);
        tall(m, cx - 4, 0, cz + 1, "arcane_potion_shelf", E, 2);
        tall(m, cx - 4, 0, cz - 1, "arcane_herb_rack", E, 2);
        m.part(cx - 3, 0, cz - 3, "arcane_chair", S, 0);
        m.part(cx + 3, 0, cz - 3, "arcane_crystal_ball", N, 0);
        m.part(cx - 3, 0, cz + 3, "arcane_alembic", E, 0);
        m.part(cx + 3, 0, cz + 3, "crate", W, 0);
        m.part(cx, 2, cz - 2, "lantern", N, 0);
        m.post(cx - 1, 0, cz, "town_mage", N);
        // the study
        for (int i = -1; i <= 1; i += 2) tall(m, cx - 4, 4, cz + i, "bookcase", E, 2);
        for (int z : new int[] {cz - 1, cz}) tall(m, cx + 4, 4, z, "bookcase", W, 2);
        tall(m, cx - 3, 4, cz - 3, "bookcase", S, 2);
        m.part(cx, 4, cz - 3, "arcane_desk", N, 0);
        m.part(cx, 4, cz - 2, "arcane_chair", N, 0);
        m.part(cx + 3, 4, cz - 3, "arcane_floating_books", S, 0);
        m.part(cx - 3, 4, cz + 3, "arcane_tome_stand", E, 0);
        m.part(cx + 3, 4, cz + 3, "arcane_staff_bench", W, 0);
        m.part(cx + 2, 6, cz - 1, "lantern", N, 0);
        // the bedchamber
        bed(m, cx + 5, 8, cz, E, "purple", "mage");
        m.part(cx + 5, 8, cz - 1, "village_bedside", W, 0);
        tall(m, cx + 4, 8, cz - 3, "wardrobe", W, 2);
        m.part(cx + 1, 8, cz - 4, "telescope", N, 0);
        m.part(cx - 3, 8, cz - 2, "washstand", E, 0);
        m.part(cx - 1, 8, cz - 4, "coffer", S, 0);
        m.part(cx + 4, 8, cz + 3, "eldrin_books", W, 1);
        box(m, cx + 1, 8, cz - 2, cx + 2, 8, cz - 1, "purple_carpet");
        m.part(cx + 1, 10, cz - 1, "arcane_chandelier", N, 0);
    }

    // ---------------------------------------------------------------- the smithy

    static final int SMITHY_W = 16, SMITHY_D = 12;

    /**
     * The smithy: the forge behind two open arches on the street, its chimney up the gable, and beside it the shop with the
     * stair up to the smith's rooms, which stand out over the arches. Doors: the shop's at x 12, the arches x 2..4, 6..8.
     */
    static void smithy(Medieval m, long seed) {
        Dress d = new Dress(M + "rampart_ashlar_weathered", COPING, M + "royal_slate", "dark_oak", "dark_oak", 0, true, false);
        int[] main = {EAVE, 0, 1};
        int ridge = house(m, d, 1, 14, 2, 10, 1, true, EAVE, "bbbb", "bwbw", "bb", "bwb", "wcww", "wcww", "cbb", "bwb");
        for (int x = 0; x <= 15; x++) m.put(x, -1, 1, "cobblestone");
        // the arches
        for (int a : new int[] {2, 6}) {
            box(m, a, 0, 2, a + 2, 3, 2, "air");
            stair(m, a, 3, 2, d.cut, W, true);
            stair(m, a + 2, 3, 2, d.cut, E, true);
            box(m, a, 4, 2, a + 2, 4, 2, d.cut);
            box(m, a, -1, 2, a + 2, -1, 2, d.cut);
        }
        for (int x : new int[] {1, 5, 9}) {
            box(m, x, 0, 2, x, 4, 2, d.cut);
            m.put(x, 0, 1, d.cut);
            stair(m, x, 1, 1, d.cut, S, false);
        }
        door(m, 12, 0, 2, N, "dark_oak");
        box(m, 11, 0, 2, 11, 2, 2, d.cut);
        box(m, 13, 0, 2, 13, 2, 2, d.cut);
        m.put(12, 2, 2, d.cut);
        box(m, 11, 3, 2, 13, 3, 2, beam(Direction.Axis.X));
        m.part(10, 2, 1, "craft_sign", N, 0);
        m.part(1, 2, 1, "street_wall_lantern", N, 0);
        m.part(14, 1, 1, "stables_horseshoe_board", N, 0);
        m.part(14, 0, 1, "street_barrels", N, 1);
        // the chimney up the gable in three steps
        for (int y = -3; y < ridge + 3; y++) for (int z = y < 6 ? 4 : 5; z <= (y < 6 ? 8 : 7); z++) m.put(0, y, z, y < 11 ? d.wall : "bricks");
        for (int z : new int[] {4, 8}) stair(m, 0, 6, z, d.cut, z == 4 ? S : N, false);
        for (int y = EAVE; y < ridge + 3; y++) box(m, 1, y, 5, 1, y, 7, "bricks");
        box(m, 0, ridge + 1, 5, 1, ridge + 1, 7, d.cut);
        for (int z = 5; z <= 7; z++) for (int x = 0; x <= 1; x++) if (x == 0 || z == 6) m.put(x, ridge + 3, z, M + "capital_chimney_pot");
        dormer(m, d, 3, main);
        dormer(m, d, 10, main);
        dormer(m, d, 6, new int[] {EAVE, 11, -1});
        // the forge, under its hood against the chimney
        box(m, 2, -1, 3, 9, -1, 9, "cobblestone");
        box(m, 10, 0, 3, 10, UP - 1, 9, d.wall);
        door(m, 10, 0, 4, W, "spruce");
        tall(m, 2, 0, 6, "craft_forge", E, 2);
        box(m, 2, 2, 5, 2, 4, 7, "bricks");
        for (int z : new int[] {5, 7}) {
            m.put(2, 0, z, "bricks");
            stair(m, 2, 1, z, "brick", W, true);
        }
        for (int z = 5; z <= 7; z++) stair(m, 3, 4, z, "brick", W, true);
        m.part(2, 0, 8, "craft_bellows", S, 0);
        m.part(2, 0, 4, "craft_coal_bin", E, 0);
        m.part(2, 0, 3, "craft_coal_bin", E, 0);
        m.part(5, 0, 6, "craft_anvil", E, 0);
        m.part(7, 0, 4, "craft_anvil", S, 0);
        m.part(4, 0, 8, "craft_quench_tub", N, 0);
        m.part(9, 0, 7, "craft_grindstone", W, 0);
        run(m, 5, 0, 9, E, 4, "craft_workbench", N);
        for (int x : new int[] {5, 6}) m.part(x, 2, 9, "craft_tool_rack", N, 0);
        for (int z : new int[] {8, 9}) m.part(9, 0, z, "craft_bar_rack", W, 0);
        m.part(9, 1, 6, "craft_tool_rack", W, 0);
        m.part(5, 4, 5, "lantern", N, 0);
        m.part(7, 4, 7, "lantern", N, 0);
        m.post(6, 0, 6, "smith", W).post(3, 0, 8, "smith_help", W);
        // the shop and the stair
        flight(m, 13, 3, S, "spruce");
        m.part(11, 0, 9, "craft_bar_rack", N, 0);
        m.part(12, 0, 9, "village_chest", N, 0);
        m.part(11, 0, 7, "crate", E, 0);
        m.part(11, 1, 7, "crate", E, 0);
        m.part(11, 0, 8, "street_crates", E, 0);
        m.part(11, 0, 6, "weapon_stand", E, 0);
        m.put(12, 4, 6, "lantern[hanging=true]");
        // the rooms over: the hearth on the forge's chimney, the table, two beds behind a partition
        for (int z = 3; z <= 8; z++) m.part(12, UP + 1, z, "rail", W, 2);
        hearth(m, 2, UP + 1, 6, E);
        m.part(2, UP + 1, 8, "village_firewood", E, 0);
        m.part(3, UP + 1, 5, "cooking_pot", E, 0);
        run(m, 5, UP + 1, 5, E, 2, "village_table", N);
        m.part(5, UP + 1, 4, "village_chair", S, 0);
        m.part(6, UP + 1, 6, "village_chair", N, 0);
        for (int x = 2; x <= 4; x++) m.part(x, UP + 1, 9, x == 3 ? "village_dresser" : "village_shelf", N, x % 2);
        box(m, 8, UP + 1, 5, 8, EAVE - 1, 9, "spruce_planks");
        for (int x : new int[] {9, 11}) bed(m, x, UP + 1, 9, S, "brown", "smith");
        m.part(10, UP + 1, 9, "village_bedside", N, 0);
        m.part(9, UP + 1, 2, "village_chest", S, 0);
        m.part(10, UP + 1, 2, "village_washtub", S, 0);
        m.part(8, UP + 2, 4, "village_peg_rail", N, 0);
        m.put(5, EAVE - 1, 7, "lantern[hanging=true]");
        m.put(10, EAVE - 1, 5, "lantern[hanging=true]");
    }
}
