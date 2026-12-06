package com.mechanical.capital;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

/**
 * The ways up between the Capital's terraces: wherever a street, main street or square of the plan meets paving of
 * another level across a terrace edge (a crossing), a way is laid along the street's own direction through the edge. Main
 * streets get a long even ramp of fan setts and slabs, a half block every block or two (about 1 in 3.5); ordinary streets
 * a stairway as wide as the street, two blocks a step with a landing between flights of up to six; squares a broad stair.
 * Each way's rise is shared between a cutting into the upper terrace and a bank built out onto the lower one, between
 * ashlar side walls coped flush with the terrace above them and standing a parapet over the terrace below.
 * <p>
 * A way's floor rows run square to one of the four compass directions (its axis, the one nearest the street's), and
 * follow the street sideways as it slants (a shear), so the steps and slab rows are straight while the way keeps to the
 * street. Everything is found once from the plan alone, the same in every world and whatever order chunks are made in:
 * each column is kept by its plan block ({@link #at}) and CapitalGround shapes every chunk's share from it.
 * <p>
 * Left out: crossings at a bridge head (built with the bridges) and the castle's inner bailey edge, where its curtain
 * wall will stand, but for the long stair up at the inner gate.
 */
final class CapitalWays {
    enum Kind { RAMP, STAIR, SQUARE }

    /** What a way column carries: a floor of paving (or a slab over it at an odd half), a stair block, or a side wall. */
    static final int FLOOR = 0, RISER = 1, WALL = 2;

    /**
     * A column of a way: its walk height in half blocks over the river (a floor at an even y2 is a full block at level
     * y2 / 2, at an odd one a slab over the full block below), what it carries, the way's up direction, and for a floor
     * how far it lies in from the way's side (for the paving's wear).
     */
    record Col(int y2, int type, int ax, int az, Kind kind, double in) {}

    /** Where paving of two levels meets in the plan, and the index of the way built for it (or -1, and why not). */
    record Crossing(int x, int z, int low, int high, Kind kind, int way, String why) {}

    /**
     * A way: centre (plan x, z), axis (low to high), levels, its rows from qa to qb along the axis, its width, and its
     * middle across the rows (c0 + shear * q).
     */
    record Way(Kind kind, int x, int z, int ax, int az, int low, int high, int qa, int qb, double width, double c0, double shear) {
        /** The plan point q rows up the way and c across from its middle. */
        double[] point(double q, double c) {
            double cc = c0 + shear * q + c;
            return new double[] {x + q * ax - cc * az, z + q * az + cc * ax};
        }
    }

    /** Where the palace's axis meets the inner bailey's edge: the castle's long stair (the inner gate). */
    private static final int[] INNER_GATE = {CapitalCastle.AXIS, -363};

    static final CapitalWays WAYS = new CapitalWays(CapitalPlan.PLAN);

    final List<Crossing> crossings = new ArrayList<>();
    final List<Way> ways = new ArrayList<>();
    private final Map<Long, Col> cols = new HashMap<>();
    private final CapitalPlan plan;
    private final int street, main, square, bridge, pier, castle;

    private CapitalWays(CapitalPlan plan) {
        this.plan = plan;
        street = plan.kinds.indexOf("street");
        main = plan.kinds.indexOf("main_street");
        square = plan.kinds.indexOf("square");
        bridge = plan.kinds.indexOf("bridge");
        pier = plan.kinds.indexOf("pier");
        castle = plan.districts.indexOf("castle");
        int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
        for (int[] w : plan.wall) {
            x0 = Math.min(x0, w[0]);
            x1 = Math.max(x1, w[0]);
            z0 = Math.min(z0, w[1]);
            z1 = Math.max(z1, w[1]);
        }
        // paved blocks with a paved neighbour of another level
        Set<Long> edge = new HashSet<>();
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                int l = plan.level(x, z);
                if (l < 0 || !paved(plan.kind(x, z))) continue;
                for (int[] d : new int[][] {{1, 0}, {0, 1}}) {
                    int l2 = plan.level(x + d[0], z + d[1]);
                    if (l2 >= 0 && l2 != l && paved(plan.kind(x + d[0], z + d[1]))) {
                        edge.add(key(x, z));
                        edge.add(key(x + d[0], z + d[1]));
                    }
                }
            }
        // gathered into crossings (blocks within 3 of each other), in a fixed order so the ways are the same every time
        List<Long> order = new ArrayList<>(edge);
        order.sort(null);
        Set<Long> seen = new HashSet<>();
        for (long start : order) {
            if (!seen.add(start)) continue;
            List<int[]> cells = new ArrayList<>();
            ArrayDeque<Long> todo = new ArrayDeque<>(List.of(start));
            while (!todo.isEmpty()) {
                long k = todo.pop();
                int x = (int) (k >> 32), z = (int) k;
                cells.add(new int[] {x, z});
                for (int a = -3; a <= 3; a++)
                    for (int b = -3; b <= 3; b++) {
                        long n = key(x + a, z + b);
                        if (edge.contains(n) && seen.add(n)) todo.push(n);
                    }
            }
            crossing(cells);
        }
    }

    private boolean paved(int k) {
        return k == street || k == main || k == square;
    }

    static long key(int x, int z) {
        return (long) x << 32 | (z & 0xffffffffL);
    }

    /** The way column at plan block (x, z), or null. */
    @Nullable Col at(int x, int z) {
        return cols.get(key(x, z));
    }

    private void crossing(List<int[]> cells) {
        int low = Integer.MAX_VALUE, high = Integer.MIN_VALUE, mains = 0, streets = 0;
        double sx = 0, sz = 0;
        boolean inCastle = false, atGate = false, atBridge = false;
        for (int[] c : cells) {
            int l = plan.level(c[0], c[1]), k = plan.kind(c[0], c[1]);
            low = Math.min(low, l);
            high = Math.max(high, l);
            if (k == main) mains++;
            if (k == street) streets++;
            sx += c[0];
            sz += c[1];
            inCastle |= plan.district(c[0], c[1]) == castle;
            atGate |= Math.abs(c[0] - INNER_GATE[0]) <= 3 && Math.abs(c[1] - INNER_GATE[1]) <= 3;
            for (int a = -10; a <= 10 && !atBridge; a += 2)
                for (int b = -10; b <= 10 && !atBridge; b += 2) {
                    int k2 = plan.kind(c[0] + a, c[1] + b);
                    atBridge = k2 == bridge || k2 == pier;
                }
        }
        Kind kind = mains > 0 ? Kind.RAMP : streets > 0 ? Kind.STAIR : Kind.SQUARE;
        int cx = (int) Math.round(sx / cells.size()), cz = (int) Math.round(sz / cells.size());
        String why = null;
        if (atBridge) why = "a bridge head: built with the bridges";
        else if (kind == Kind.SQUARE && inCastle && !atGate) why = "the castle's inner bailey edge: its curtain wall stands here";
        else if (kind == Kind.SQUARE && inCastle) {
            cx = INNER_GATE[0];
            cz = INNER_GATE[1];
        }
        int way = -1;
        if (why == null) {
            why = build(cells, kind, low, high, cx, cz);
            if (why == null) way = ways.size() - 1;
        }
        crossings.add(new Crossing(cx, cz, low, high, kind, way, why == null ? "" : why));
    }

    /** The main axis (unit x, z) of the points, by their spread. */
    private static double[] axis(List<int[]> pts) {
        double mx = 0, mz = 0;
        for (int[] p : pts) {
            mx += p[0];
            mz += p[1];
        }
        mx /= pts.size();
        mz /= pts.size();
        double xx = 0, zz = 0, xz = 0;
        for (int[] p : pts) {
            double dx = p[0] - mx, dz = p[1] - mz;
            xx += dx * dx;
            zz += dz * dz;
            xz += dx * dz;
        }
        double a = 0.5 * Math.atan2(2 * xz, xx - zz);
        return new double[] {Math.cos(a), Math.sin(a)};
    }

    /** Lays the way for a crossing; null when laid, else why not. */
    private @Nullable String build(List<int[]> cells, Kind kind, int low, int high, int cx, int cz) {
        int d = high - low;
        double[] t;
        if (kind == Kind.SQUARE) {
            double[] e = axis(cells);
            t = new double[] {-e[1], e[0]};
        } else {
            // the street's own direction: the spread of its paving round the crossing
            int k = kind == Kind.RAMP ? main : street, reach = kind == Kind.RAMP ? 40 : 24;
            List<int[]> area = new ArrayList<>();
            Set<Long> seen = new HashSet<>();
            ArrayDeque<int[]> todo = new ArrayDeque<>();
            for (int[] c : cells)
                if (plan.kind(c[0], c[1]) == k && seen.add(key(c[0], c[1]))) todo.push(c);
            while (!todo.isEmpty()) {
                int[] c = todo.pop();
                area.add(c);
                for (int[] dd : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int x = c[0] + dd[0], z = c[1] + dd[1];
                    if ((x - cx) * (x - cx) + (z - cz) * (z - cz) <= reach * reach && plan.kind(x, z) == k && seen.add(key(x, z)))
                        todo.push(new int[] {x, z});
                }
            }
            if (area.size() < 20) return "too little street round it";
            t = axis(area);
        }
        // up from the low side to the high
        double lo = 0, hi = 0;
        int nl = 0, nh = 0;
        for (int[] c : cells) {
            double s = (c[0] - cx) * t[0] + (c[1] - cz) * t[1];
            if (plan.level(c[0], c[1]) == high) {
                hi += s;
                nh++;
            } else {
                lo += s;
                nl++;
            }
        }
        if (nh > 0 && nl > 0 && hi / nh < lo / nl) t = new double[] {-t[0], -t[1]};
        int ax = Math.abs(t[0]) >= Math.abs(t[1]) ? (int) Math.signum(t[0]) : 0, az = ax == 0 ? (int) Math.signum(t[1]) : 0;
        int px = -az, pz = ax;
        double tq = t[0] * ax + t[1] * az, tc = t[0] * px + t[1] * pz;
        // the street's middle and width across the rows, a few rows each way (squares: a stair of modest width at the middle)
        double c0 = 0, shear = 0, half;
        int k = kind == Kind.RAMP ? main : kind == Kind.STAIR ? street : square;
        if (kind == Kind.SQUARE) {
            int run = Integer.MAX_VALUE;
            for (int q : new int[] {-3, 3}) {
                int[] r = run(k, cx, cz, ax, az, q, 0);
                if (r != null) run = Math.min(run, r[1] - r[0] + 1);
            }
            if (run == Integer.MAX_VALUE) return "no square across the edge";
            half = Math.min(8, (run - 4) / 2.0);
            if (half < 2) return "the square is too narrow there";
        } else {
            List<double[]> mids = new ArrayList<>();
            double g = tc / tq;
            for (int q = -20; q <= 20; q += 2) {
                int[] r = run(k, cx, cz, ax, az, q, (int) Math.round(g * q));
                if (r != null) mids.add(new double[] {q, (r[0] + r[1]) / 2.0, r[1] - r[0] + 1});
            }
            if (mids.size() < 5) return "the street is not found across the edge";
            double[] ws = mids.stream().mapToDouble(m -> m[2]).sorted().toArray();
            double wm = ws[ws.length / 2];
            mids.removeIf(m -> m[2] > wm + 2); // a side street joining
            double n = mids.size(), sq = 0, sc = 0, sqq = 0, sqc = 0;
            for (double[] m : mids) {
                sq += m[0];
                sc += m[1];
                sqq += m[0] * m[0];
                sqc += m[0] * m[1];
            }
            shear = Math.clamp((n * sqc - sq * sc) / (n * sqq - sq * sq), -1, 1);
            c0 = (sc - shear * sq) / n;
            half = 0;
            for (double[] m : mids) if (Math.abs(m[0]) <= 12) half = Math.max(half, m[2] / 2);
            if (half == 0) half = wm / 2;
        }
        final double fc0 = c0, fshear = shear, fhalf = half;
        java.util.function.BiPredicate<Integer, Integer> foot = (q, c) -> Math.abs(c - fc0 - fshear * q) <= fhalf + 1e-6;
        // the rows the edge takes up across the way
        int e0 = Integer.MAX_VALUE, e1 = Integer.MIN_VALUE;
        for (int[] c : cells) {
            int q = (c[0] - cx) * ax + (c[1] - cz) * az, cc = (c[0] - cx) * px + (c[1] - cz) * pz;
            if (!foot.test(q, cc)) continue;
            e0 = Math.min(e0, q);
            e1 = Math.max(e1, q);
        }
        if (e0 > e1) return "the edge is not across the way";
        // the profile up: walk height (half blocks) and what each row carries
        List<int[]> prof = new ArrayList<>();
        if (kind == Kind.RAMP) {
            int len = (int) Math.round(3.5 * d);
            for (int i = 0; i < len; i++) prof.add(new int[] {2 * low + (int) Math.round((i + 1) * 2.0 * d / len), FLOOR}); // the last row at the top, flush with the street
        } else {
            int flights = (d + 5) / 6, level = low;
            for (int f = 0; f < flights; f++) {
                int steps = d / flights + (f < d % flights ? 1 : 0);
                for (int s = 0; s < steps; s++) {
                    level++;
                    prof.add(new int[] {2 * level, RISER});
                    prof.add(new int[] {2 * level, FLOOR});
                }
                if (f < flights - 1) for (int s = 0; s < 2; s++) prof.add(new int[] {2 * level, FLOOR}); // a landing
            }
        }
        int len = prof.size();
        // shared between the cutting and the bank, moved along (a little) where that keeps the floor on the paving
        int s0 = (int) Math.round((e0 + e1) / 2.0 - len / 2.0), best = Integer.MAX_VALUE, start = s0;
        for (int i = 0; i <= 24; i++) {
            int s = s0 + (i % 2 == 0 ? i / 2 : -(i + 1) / 2), qa = Math.min(s, e0 - 1), qb = Math.max(s + len - 1, e1 + 1), score = 0;
            for (int q = qa; q <= qb; q++)
                for (int c = (int) Math.floor(c0 + shear * q - half) - 1; c <= c0 + shear * q + half + 1; c++) {
                    int x = cx + q * ax + c * px, z = cz + q * az + c * pz;
                    if (foot.test(q, c) && (!paved(plan.kind(x, z)) || cols.containsKey(key(x, z)))) score++;
                    if (cols.containsKey(key(x, z))) score += 1000;
                }
            if (score < best) {
                best = score;
                start = s;
            }
        }
        if (best >= 1000) return "it would overlap another way";
        int qa = Math.min(start, e0 - 1), qb = Math.max(start + len - 1, e1 + 1);
        int idx = ways.size();
        Map<Long, Col> mine = new HashMap<>();
        for (int q = qa; q <= qb; q++)
            for (int c = (int) Math.floor(c0 + shear * q - half) - 1; c <= c0 + shear * q + half + 1; c++) {
                if (!foot.test(q, c)) continue;
                int i = q - start;
                int[] pr = i < 0 ? new int[] {2 * low, FLOOR} : i >= len ? new int[] {2 * high, FLOOR} : prof.get(i);
                mine.put(key(cx + q * ax + c * px, cz + q * az + c * pz), new Col(pr[0], pr[1], ax, az, kind, half + 0.5 - Math.abs(c - c0 - shear * q)));
            }
        // the side walls: every block beside the floor along the way's rows
        Map<Long, Col> walls = new HashMap<>();
        for (int q = qa; q <= qb; q++)
            for (int c = (int) Math.floor(c0 + shear * q - half) - 2; c <= c0 + shear * q + half + 2; c++) {
                if (foot.test(q, c)) continue;
                int y2 = -1;
                for (int[] dd : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int nq = q + dd[0];
                    if (nq < qa || nq > qb || !foot.test(nq, c + dd[1])) continue;
                    Col f = mine.get(key(cx + nq * ax + (c + dd[1]) * px, cz + nq * az + (c + dd[1]) * pz));
                    if (f != null) y2 = Math.max(y2, f.y2());
                }
                if (y2 >= 0) walls.put(key(cx + q * ax + c * px, cz + q * az + c * pz), new Col(y2, WALL, ax, az, kind, 0));
            }
        mine.putAll(walls);
        for (long key : mine.keySet()) if (cols.containsKey(key)) return "it would overlap another way";
        cols.putAll(mine);
        ways.add(new Way(kind, cx, cz, ax, az, low, high, qa, qb, 2 * half, c0, shear));
        return null;
    }

    /** The run of kind k across row q (from x, z along ax, az) through c (or within 3 of it): its ends, or null. */
    private int @Nullable [] run(int k, int x, int z, int ax, int az, int q, int c) {
        int px = -az, pz = ax;
        for (int o = 0; o <= 6; o++) {
            int c1 = c + (o % 2 == 0 ? o / 2 : -(o + 1) / 2);
            if (plan.kind(x + q * ax + c1 * px, z + q * az + c1 * pz) != k) continue;
            int a = c1, b = c1;
            while (a > c1 - 40 && plan.kind(x + q * ax + (a - 1) * px, z + q * az + (a - 1) * pz) == k) a--;
            while (b < c1 + 40 && plan.kind(x + q * ax + (b + 1) * px, z + q * az + (b + 1) * pz) == k) b++;
            return new int[] {a, b};
        }
        return null;
    }
}
