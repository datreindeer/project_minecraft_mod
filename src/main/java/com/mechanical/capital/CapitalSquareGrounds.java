package com.mechanical.capital;

import static com.mechanical.capital.CapitalSquareShape.*;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

/**
 * What lies on the Great Square (docs/capital-plan.md, "Great Square: bygget"), as pure geometry like
 * {@link CapitalSquareShape}: the paving (a fan of setts round the terrace, the gate roads' pale bands running in to its
 * four ways up, a cobbled promenade along the houses, cobbles under the market), the market (aisles of booths in the
 * square's east and west halves, the pavilion), the trees (the linden ring on the terrace, the allees before the arcades,
 * the promenade's), lamps in lines, benches, banner poles and the statues at the south road. Where the square is, is
 * asked of a {@link Land}; how far each of its cells lies from the houses is measured once ({@link Field}).
 */
final class CapitalSquareGrounds {
    /** What the plan has at a place: 0 the houses' ground (or anything else), 1 the square, 2 a street (or the castle road's ramp) running into it. */
    interface Land {
        int kind(int x, int z);
    }

    /** Where the four gate roads run in: north-west from the castle (the ramp's foot), east, south and west. */
    static final int[][] MOUTHS = {{-81, 91}, {16, 121}, {-62, 188}, {-131, 136}};
    /** Where each road meets the terrace: the way up on its side (north, east, south, west). */
    static final int[][] ENTRIES = {{CX, CZ - 28}, {CX + 28, CZ}, {CX, CZ + 28}, {CX - 28, CZ}};
    /** The terrace's foot (its lowest step's edge), and the ring of lindens on it. */
    static final double FOOT = 26.0, LINDENS = 18;
    /** The market pavilion: its posts' corners (x0, z0, x1, z1), the long table down its middle. */
    static final int[] PAVILION = {-22, 136, -10, 142};
    /** Woods (a log's b, a leaf's a); a log's a: 0 upright, 1 along x, 2 along z; c 1: bark all round. */
    static final int LINDEN = 0, CHESTNUT = 1;

    /** The square measured: each cell's kind and how far it lies from the houses' ground, the promenade's trees and lamps, and the market's booths. */
    static final class Field {
        private final byte[] kind = new byte[(X1 - X0 + 1) * (Z1 - Z0 + 1)];
        private final float[] edge = new float[kind.length];
        final List<int[]> trees = new ArrayList<>(), lamps = new ArrayList<>(), booths = new ArrayList<>();
        /** The cells the market keeps: its booths, their sellers' rows and the goods between them, with the customers' room before them. */
        final Set<Long> market = new HashSet<>();

        Field(Land land) {
            List<int[]> rim = new ArrayList<>();
            for (int x = X0; x <= X1; x++)
                for (int z = Z0; z <= Z1; z++) kind[i(x, z)] = (byte) land.kind(x, z);
            for (int x = X0; x <= X1; x++)
                for (int z = Z0; z <= Z1; z++) {
                    if (kind(x, z) != 0) continue;
                    boolean by = false;
                    for (int dx = -1; dx <= 1; dx++)
                        for (int dz = -1; dz <= 1; dz++) by |= kind(x + dx, z + dz) == 1;
                    if (by) rim.add(new int[] {x, z});
                }
            for (int x = X0; x <= X1; x++)
                for (int z = Z0; z <= Z1; z++) {
                    if (kind(x, z) != 1) continue;
                    int best = Integer.MAX_VALUE;
                    for (int[] r : rim) best = Math.min(best, (r[0] - x) * (r[0] - x) + (r[1] - z) * (r[1] - z));
                    edge[i(x, z)] = (float) Math.sqrt(best);
                }
            // the market: pairs of booths back to back (the north one looking north, the south one south, the sellers between),
            // five a row apart, a row of pairs every eight, a cross aisle every fourth column; only where the whole pair and its
            // customers' room lie on open square, clear of the terrace, the roads, the arcades and their allees, the civic places
            for (int[] half : new int[][] {{-32, 12}, {-132, -84}})
                for (int z = 90; z <= 176; z += 8)
                    for (int col = 0, x = half[0]; x <= half[1]; x += 5, col++) {
                        if (col % 4 == 3) continue;
                        boolean ok = true;
                        for (int xx = x - 1; xx <= x + 4 && ok; xx++)
                            for (int zz = z - 2; zz <= z + 5 && ok; zz++) ok = marketable(xx, zz);
                        if (!ok) continue;
                        booths.add(new int[] {x, z, N});
                        booths.add(new int[] {x, z + 3, S});
                        for (int xx = x - 1; xx <= x + 4; xx++)
                            for (int zz = z - 2; zz <= z + 5; zz++) market.add(key(xx, zz));
                    }
            for (int x = PAVILION[0] - 2; x <= PAVILION[2] + 2; x++)
                for (int z = PAVILION[1] - 2; z <= PAVILION[3] + 2; z++) market.add(key(x, z));
            // the promenade, set out round the square by angle so the spacing is even: a tree every ten or so, a lamp between
            List<int[]> round = new ArrayList<>();
            for (int x = X0; x <= X1; x++)
                for (int z = Z0; z <= Z1; z++) if (kind(x, z) == 1) round.add(new int[] {x, z});
            round.sort(java.util.Comparator.comparingDouble(p -> Math.atan2(p[1] - CZ, p[0] - CX)));
            for (int[] p : round) {
                double d = edge(p[0], p[1]);
                if (d >= 4 && d < 5 && lane(p[0], p[1]) >= 9 && !kept(p[0], p[1], 5) && !near(p[0], p[1], 3) && far(trees, p, 10) && kind(p[0] - 3, p[1] - 3) != 2 && kind(p[0] + 3, p[1] - 3) != 2
                        && kind(p[0] - 3, p[1] + 3) != 2 && kind(p[0] + 3, p[1] + 3) != 2 && !ordersDoor(p[0], p[1])) trees.add(p); // clear of the ramp too
            }
            for (int[] p : round) {
                double d = edge(p[0], p[1]);
                if (d >= 6 && d < 7 && lane(p[0], p[1]) >= 6 && !kept(p[0], p[1], 2) && !near(p[0], p[1], 1) && far(trees, p, 4) && far(lamps, p, 17)) lamps.add(p);
            }
        }

        private boolean marketable(int x, int z) {
            return kind(x, z) == 1 && edge(x, z) >= 5 && Math.hypot(x - CX, z - CZ) >= FOOT + 4 && lane(x, z) >= 5.5 && !kept(x, z, 2) && !allee(x, z)
                    && !(x >= PAVILION[0] - 3 && x <= PAVILION[2] + 3 && z >= PAVILION[1] - 3 && z <= PAVILION[3] + 3) && mouthFar(x, z, 9);
        }

        /** Whether (x, z) is the market's (a booth, its sellers, its customers' room, the pavilion). */
        boolean near(int x, int z, int margin) {
            for (int dx = -margin; dx <= margin; dx++)
                for (int dz = -margin; dz <= margin; dz++) if (market.contains(key(x + dx, z + dz))) return true;
            return false;
        }

        private static boolean far(List<int[]> from, int[] p, double d) {
            for (int[] q : from) if (Math.hypot(q[0] - p[0], q[1] - p[1]) < d) return false;
            return true;
        }

        private static int i(int x, int z) {
            return (x - X0) * (Z1 - Z0 + 1) + z - Z0;
        }

        int kind(int x, int z) {
            return x < X0 || x > X1 || z < Z0 || z > Z1 ? 0 : kind[i(x, z)];
        }

        /** How far the square's cell (x, z) lies from the houses' ground; 0 off the square. */
        double edge(int x, int z) {
            return kind(x, z) != 1 ? 0 : edge[i(x, z)];
        }
    }

    static long key(int x, int z) {
        return (long) x << 32 ^ z & 0xFFFFFFFFL;
    }

    private static Field field;
    private static Land fieldOf;

    static synchronized Field field(Land land) {
        if (fieldOf != land) {
            field = new Field(land);
            fieldOf = land;
        }
        return field;
    }

    /** The booths (x, z, facing), as the field found them. */
    static List<int[]> booths(Land land) {
        return field(land).booths;
    }

    /** How far (x, z) lies from the nearest gate road's line, from its mouth to its way up the terrace. */
    static double lane(int x, int z) {
        double best = 1e9;
        for (int k = 0; k < 4; k++) best = Math.min(best, along(k, x, z)[1]);
        return best;
    }

    /** Road k's line from its mouth to the terrace: how far along it (x, z) lies from the mouth, and how far off it. */
    static double[] along(int k, int x, int z) {
        int[] m = MOUTHS[k], e = ENTRIES[k];
        double ux = e[0] - m[0], uz = e[1] - m[1], len = Math.hypot(ux, uz), t = Math.max(0, Math.min(len, ((x - m[0]) * ux + (z - m[1]) * uz) / len));
        return new double[] {t, Math.hypot(m[0] + ux * t / len - x, m[1] + uz * t / len - z)};
    }

    /** A place on road k's line, t from its mouth and {@code side} to its right. */
    static int[] onRoad(int k, double t, double side) {
        int[] m = MOUTHS[k], e = ENTRIES[k];
        double ux = e[0] - m[0], uz = e[1] - m[1], len = Math.hypot(ux, uz);
        return new int[] {(int) Math.round(m[0] + (ux * t - uz * side) / len), (int) Math.round(m[1] + (uz * t + ux * side) / len)};
    }

    private static boolean mouthFar(int x, int z, double d) {
        for (int[] m : MOUTHS) if (Math.hypot(x - m[0], z - m[1]) < d) return false;
        return true;
    }

    /** Whether (x, z) lies in an arcade's allee: the row of trees four cells out before its front. */
    static boolean allee(int x, int z) {
        for (int[] a : ARCADES) {
            int len = a[2] * 4, dx = a[3], dz = 1 - dx, ix = DIR[a[4]][0], iz = DIR[a[4]][1];
            int t = (x - a[0]) * dx + (z - a[1]) * dz, b = (x - a[0]) * ix + (z - a[1]) * iz;
            if (t >= -2 && t <= len + 2 && b >= 6 && b <= 11) return true;
        }
        return false;
    }

    /** Whether something built stands within {@code margin} of (x, z): the terrace, an arcade, the dais, the well, the pillory. */
    static boolean kept(int x, int z, int margin) {
        if (Math.hypot(x - CX, z - CZ) < FOOT + 1 + margin) return true;
        for (Piece p : BUILT) if (p.name().startsWith("square arcade") && x >= p.x0() - margin && x <= p.x1() + margin && z >= p.z0() - margin && z <= p.z1() + margin) return true;
        return civic(x, z, margin);
    }

    /** Whether the dais, the well or the pillory stands within {@code margin} of (x, z). */
    /** Before the Order Hall's great door: no tree hides it from the square. */
    static boolean ordersDoor(int x, int z) {
        return Math.abs(x - CapitalOrdersShape.XC) <= 5 && z >= CapitalOrdersShape.Z0 - 30 && z < CapitalOrdersShape.Z0;
    }

    static boolean civic(int x, int z, int margin) {
        return Math.abs(x - DAIS[0]) <= 4 + margin && Math.abs(z - DAIS[1]) <= 6 + margin || x >= WELL[0] - 3 - margin && x <= WELL[0] + 5 + margin && Math.abs(z - WELL[1]) <= 5 + margin
                || Math.abs(x - PILLORY[0]) <= 1 + margin && Math.abs(z - PILLORY[1]) <= 1 + margin;
    }

    private static final List<Piece> BUILT = CapitalSquareShape.pieces();
    private final Land land;

    private CapitalSquareGrounds(Land land) {
        this.land = land;
    }

    static List<Piece> pieces(Land land) {
        CapitalSquareGrounds g = new CapitalSquareGrounds(land);
        return List.of(new Piece("square paving", X0, Z0, X1, Z1, g::paving),
                new Piece("square market east", -36, 84, X1, 184, s -> g.market(s, true)),
                new Piece("square market west", X0, 84, -80, 184, s -> g.market(s, false)),
                new Piece("square terrace", CX - 24, CZ - 24, CX + 24, CZ + 24, g::terrace),
                new Piece("square promenade", X0, Z0, X1, Z1, g::promenade));
    }

    // ------------------------------------------------------------------------------------------------ the paving

    /**
     * The paving of the square's cell (x, z), d from the houses. No rings drawn on the ground: under the terrace pale
     * stone; round its foot a fan of setts whose edge is frayed; each gate road a straight pale band three wide running
     * up to its way onto the terrace, in a wider strip of worn setts, both edges frayed; the market cobbled; along the
     * houses a cobbled promenade, its inner edge frayed. The rest is flags.
     */
    static int pave(int x, int z, double d, boolean market) {
        double r = Math.hypot(x - CX, z - CZ), n = h(x, z, 31) - 0.5;
        if (r < FOOT + 0.5) return PALE;
        double lane = lane(x, z);
        if (lane + n * 0.9 < 1.6) return h(x, z, 37) < 0.05 ? RED : PALE;
        if (r + n * 5 < FOOT + 5) return c(FAN, 1);
        if (lane + n * 2.4 < 4.5) return c(FAN, 2);
        if (market) return c(COBBLE, 1);
        if (d + n * 2 < 6) return c(COBBLE, d < 3.5 ? 0 : 1);
        return c(FLAG, lane < 10 ? 2 : 1);
    }

    /** Every cell of the square two or more from the houses: the edge itself stays as the city's ground laid it, kerb and mossy stones. */
    private void paving(CapitalSquareShape s) {
        Field f = field(land);
        for (int x = X0; x <= X1; x++)
            for (int z = Z0; z <= Z1; z++) if (f.edge(x, z) >= 2) s.put(x, 0, z, pave(x, z, f.edge(x, z), f.market.contains(key(x, z))));
    }

    // ------------------------------------------------------------------------------------------------ the market

    private static final String[] WARES = {"produce", "bread", "cloth", "pots"}, CLOTHS = {"madder", "ochre", "moss"}, GOODS = {"street_barrels", "street_crates", "street_sacks"};

    /** A booth three cells wide from (x, z) toward +x, its front looking {@code facing}: the table with its wares, the awning over it. */
    private static void booth(CapitalSquareShape s, int x, int z, int facing, int n) {
        s.run("square_stall_" + WARES[n % 4], x, 1, z, 3, facing, STANDS);
        String cloth = CLOTHS[(n + n / 4) % 3];
        boolean lowFirst = facing == N || facing == E; // as run() lays a run of three: the west end, the middle (here with its lantern), the east end
        s.set("square_awning_" + cloth, x, 2, z, facing, lowFirst ? 1 : 3, STANDS);
        s.set("square_awning_lantern_" + cloth, x + 1, 2, z, facing, 0, STANDS);
        s.set("square_awning_" + cloth, x + 2, 2, z, facing, lowFirst ? 3 : 1, STANDS);
    }

    /**
     * One half's booths, two and two back to back with the sellers' row between them and their goods in the gap to the
     * next pair, each booth lit by the lantern under its awning; a hand cart at some aisles' ends. The east half has the pavilion.
     */
    private void market(CapitalSquareShape s, boolean east) {
        Field f = field(land);
        List<int[]> booths = f.booths;
        for (int n = 0; n < booths.size(); n++) {
            int[] b = booths.get(n);
            if (b[0] > -60 != east) continue;
            booth(s, b[0], b[1], b[2], n);
            if (b[2] != N) continue;
            s.set(GOODS[n % 3], b[0] + 3, 1, b[1] + 1, N, n % 3, STANDS); // what the sellers keep behind them, between two pairs
            if (n % 3 != 1) s.set(GOODS[(n + 1) % 3], b[0] + 3, 1, b[1] + 2, S, (n + 1) % 3, STANDS);
            int az = b[1] + 6; // the aisle south of the pair
            if (n / 2 % 5 == 3 && free(f, b[0] - 1, az) && !(n >= 2 && booths.get(n - 2)[0] + 4 == b[0] - 1 && booths.get(n - 2)[1] == b[1])) s.set("street_handcart", b[0] - 1, 1, az, E);
        }
        if (east) pavilion(s);
    }

    /** Whether (x, z) is open square for a lamp or a cart: no booth, no goods, no seller's place. */
    private static boolean free(Field f, int x, int z) {
        if (f.kind(x, z) != 1 || f.edge(x, z) < 3) return false;
        for (int[] b : f.booths) if (x >= b[0] - 1 && x <= b[0] + 4 && z >= Math.min(b[1], b[1] + (b[2] == N ? 1 : -1)) - 1 && z <= Math.max(b[1], b[1] + (b[2] == N ? 1 : -1)) + 1) return false;
        return true;
    }

    /**
     * The market pavilion: eight oak posts on stone feet under tie beams, a slate roof pitched along its length, a long
     * trading table down the middle with the goods behind it, a lamp at either end.
     */
    private static void pavilion(CapitalSquareShape s) {
        int x0 = PAVILION[0], z0 = PAVILION[1], x1 = PAVILION[2], z1 = PAVILION[3], zm = (z0 + z1) / 2;
        for (int x = x0; x <= x1; x += 4)
            for (int z : new int[] {z0, z1}) s.tall("square_pavilion_post", x, 1, z, N, 0, 1, 2);
        for (int x = x0; x <= x1; x++)
            for (int z : new int[] {z0, z1}) s.put(x, 4, z, c(BEAM, 1));
        for (int x = x0; x <= x1; x += 4)
            for (int z = z0 + 1; z < z1; z++) s.put(x, 4, z, c(BEAM, 2));
        for (int x = x0 - 1; x <= x1 + 1; x++)
            for (int z = z0 - 1; z <= z1 + 1; z++) {
                int up = 4 - Math.abs(z - zm); // the roof's rows rise a block each from the eaves to the ridge
                if (up == 4) s.put(x, 9, z, c(SLATE_SLAB, 0, 0));
                else s.put(x, 5 + up, z, c(STAIRS, z < zm ? S : N));
            }
        s.run("street_stall_counter", x0 + 2, 1, zm, 9, N, STANDS);
        for (int i = 0; i < 9; i += 2) s.set(GOODS[i % 3], x0 + 2 + i, 1, zm + 2, N, i % 3, STANDS);
        s.lamp(x0 - 2, 1, z0 - 1, false);
        s.lamp(x1 + 2, 1, z1 + 1, false);
        s.set("street_handcart", x0 - 3, 1, zm, E);
    }

    // ------------------------------------------------------------------------------------------------ the terrace

    /** On the terrace: the ring of twelve lindens, benches either side of each way in, and lamps flanking the ways and at the four diagonals. */
    private void terrace(CapitalSquareShape s) {
        for (int k = 0; k < 12; k++) {
            int x = CX + (int) Math.round(LINDENS * Math.cos((k + 0.5) * Math.PI / 6)), z = CZ + (int) Math.round(LINDENS * Math.sin((k + 0.5) * Math.PI / 6));
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) s.put(x + dx, 2, z + dz, dx == 0 && dz == 0 ? COARSE : PALE);
            tree(s, x, 2, z, LINDEN, 6, 3.6, 200 + k * 17);
        }
        for (int k = 0; k < 4; k++) {
            int ux = DIR[k][0], uz = DIR[k][1], px = -uz, pz = ux; // out along the way, and across it
            for (int side = -1; side <= 1; side += 2) {
                int bx = CX + ux * 15 + px * 3 * side, bz = CZ + uz * 15 + pz * 3 * side;
                int[] from = {Math.min(bx, bx + ux * 2), Math.min(bz, bz + uz * 2)};
                s.run("street_bench", from[0], 3, from[1], 3, ux != 0 ? (side * pz > 0 ? N : S) : (side * px > 0 ? W : E), STANDS);
                s.lamp(CX + ux * 21 + px * 3 * side, 3, CZ + uz * 21 + pz * 3 * side, true);
            }
        }
    }

    // ------------------------------------------------------------------------------------------------ the promenade

    private void promenade(CapitalSquareShape s) {
        Field f = field(land);
        for (int[] l : f.lamps) s.lamp(l[0], 1, l[1], true);
        for (int i = 0; i < f.trees.size(); i++) { // a bench before every other tree, looking in over the square
            int[] t = f.trees.get(i);
            boolean alongZ = Math.abs(CX - t[0]) > Math.abs(CZ - t[1]);
            int sx = alongZ ? Integer.signum(CX - t[0]) * 2 : -1, sz = alongZ ? -1 : Integer.signum(CZ - t[1]) * 2, facing = alongZ ? (CX > t[0] ? E : W) : CZ > t[1] ? S : N;
            boolean free = i % 2 == 0;
            for (int k = 0; k < 3 && free; k++) free = f.edge(t[0] + sx + (alongZ ? 0 : k), t[1] + sz + (alongZ ? k : 0)) >= 2 && lane(t[0] + sx, t[1] + sz) > 7 && !f.near(t[0] + sx + (alongZ ? 0 : k), t[1] + sz + (alongZ ? k : 0), 0);
            if (free) s.run("street_bench", t[0] + sx, 1, t[1] + sz, 3, facing, STANDS);
        }
        // each road: lamps in pairs along it from its mouth to the terrace, banner poles and tubs of flowers framing it where it comes in
        for (int k = 0; k < 4; k++) {
            double len = along(k, ENTRIES[k][0], ENTRIES[k][1])[0];
            for (double t = 11; t < len - 4; t += 11)
                for (int side = -1; side <= 1; side += 2) {
                    int[] p = onRoad(k, t, side * 5.5);
                    if (f.edge(p[0], p[1]) >= 3 && !kept(p[0], p[1], 0) && !f.near(p[0], p[1], 0) && !allee(p[0], p[1])) s.lamp(p[0], 1, p[1], false);
                }
            int facing = Math.abs(ENTRIES[k][0] - MOUTHS[k][0]) > Math.abs(ENTRIES[k][1] - MOUTHS[k][1]) ? (ENTRIES[k][0] > MOUTHS[k][0] ? E : W) : ENTRIES[k][1] > MOUTHS[k][1] ? S : N;
            for (int side = -1; side <= 1; side += 2) {
                int[] p = onRoad(k, 7, side * 6.5), q = onRoad(k, 7, side * 8);
                if (f.edge(p[0], p[1]) >= 3 && !kept(p[0], p[1], 1)) s.banner(p[0], 1, p[1], facing, side > 0);
                if (f.edge(q[0], q[1]) >= 2 && !kept(q[0], q[1], 0) && !f.near(q[0], q[1], 0)) s.set("street_planter", q[0], 1, q[1], facing, (k + side + 2) & 3, STANDS);
            }
        }
        // the south road comes in between two bronze urns on dressed stone plinths
        for (int side = -1; side <= 1; side += 2) {
            int[] p = onRoad(2, 13, side * 6);
            s.tall("square_urn", p[0], 1, p[1], S, 0, 1);
        }
        s.lamp(-94, 1, 94, false); // either side of the castle road's ramp, at its foot
        s.lamp(-67, 1, 94, false);
        // a ring of lamps round the terrace's foot, between its four ways
        for (int k = 0; k < 8; k++) s.lamp(CX + (int) Math.round(29 * Math.cos((k * 2 + 1) * Math.PI / 8)), 1, CZ + (int) Math.round(29 * Math.sin((k * 2 + 1) * Math.PI / 8)), true);
        // the allees: a tree every six before each arcade, four out from its front (the arcades' lanterns light them)
        int n = 0;
        for (int[] a : ARCADES) {
            int len = a[2] * 4, dx = a[3], dz = 1 - dx, ix = DIR[a[4]][0], iz = DIR[a[4]][1];
            for (int t = 2; t <= len - 2; t += 6) {
                int x = a[0] + dx * t + ix * 9, z = a[1] + dz * t + iz * 9;
                boolean clear = true; // of the ramp, crown and pit
                for (int ddx = -3; ddx <= 3; ddx++)
                    for (int ddz = -3; ddz <= 3; ddz++) clear &= f.kind(x + ddx, z + ddz) != 2;
                if (!clear || f.edge(x, z) < 3 || lane(x, z) < 5 || f.near(x, z, 1) || civic(x, z, 5) || ordersDoor(x, z)) continue;
                for (int ddx = -1; ddx <= 1; ddx++)
                    for (int ddz = -1; ddz <= 1; ddz++) s.put(x + ddx, 0, z + ddz, ddx == 0 && ddz == 0 ? COARSE : PALE);
                tree(s, x, 0, z, n % 4 == 1 ? CHESTNUT : LINDEN, 5 + n % 2, 3.2 + (n * 7 % 4) * 0.12, 400 + n * 13);
                n++;
            }
        }
        for (int i = 0; i < f.trees.size(); i++) {
            int[] t = f.trees.get(i);
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) s.put(t[0] + dx, 0, t[1] + dz, dx == 0 && dz == 0 ? COARSE : PALE);
            tree(s, t[0], 0, t[1], i % 5 == 3 ? CHESTNUT : LINDEN, 5 + i % 2, 3.3 + (i * 7 % 5) * 0.15, 60 + i * 13);
        }
    }

    // ------------------------------------------------------------------------------------------------ trees

    /** A clump of leaves round (x, y, z), rx to a side and ry high, its edge broken. */
    private static void clump(List<int[]> leaves, int x, int y, int z, double rx, double ry, int wood, int salt) {
        int R = (int) Math.ceil(rx), H = (int) Math.ceil(ry);
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++)
                for (int dy = -H; dy <= H; dy++)
                    if (dx * dx / (rx * rx) + dz * dz / (rx * rx) + dy * dy / (ry * ry) + (h(x + dx * 7 + dy * 3, z + dz * 5 - dy, salt) - 0.5) * 0.5 <= 1) leaves.add(new int[] {x + dx, y + dy, z + dz, wood});
    }

    /**
     * A street tree on the ground block at y: a bole {@code t} high going straight into its paved pit, four short boughs that leave it high, inside the crown (each cell on a face of the last), and
     * a full crown: a clump at each bough's end, one in the middle and one over the top.
     */
    static void tree(CapitalSquareShape s, int x, int y, int z, int wood, int t, double r, int salt) {
        List<int[]> leaves = new ArrayList<>(), logs = new ArrayList<>(); // the leaves go in first, so wood is never hidden under a write of leaves
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int dy = 1; dy <= t + 2; dy++) logs.add(new int[] {x, y + dy, z, 0, 0});
        for (int i = 0; i < 4; i++) {
            int d = (i + salt) & 3, px = x, py = y + t + i % 2, pz = z, len = 1 + i % 2;
            for (int k = 1; k <= len; k++) {
                px += dirs[d][0];
                pz += dirs[d][1];
                logs.add(new int[] {px, py, pz, dirs[d][0] != 0 ? 1 : 2, 1});
                if (k >= 2) {
                    py++;
                    logs.add(new int[] {px, py, pz, 0, 1});
                }
            }
            clump(leaves, px, py + 1, pz, r * 0.8, r * 0.6, wood, salt + i);
        }
        clump(leaves, x, y + t + 2, z, r * 0.75, r * 0.5, wood, salt + 9);
        clump(leaves, x, y + t + 3 + (int) (r * 0.5), z, r * 0.6, r * 0.45, wood, salt + 11);
        for (int[] p : leaves) s.put(p[0], p[1], p[2], c(LEAF, p[3]));
        for (int[] p : logs) s.put(p[0], p[1], p[2], c(LOG, p[3], wood) | p[4] << 16);
    }
}
