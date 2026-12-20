package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.PriorityQueue;
import java.util.Set;
import java.util.function.LongPredicate;

/**
 * The slope-aware road planner (docs/terrain-v2-plan.md "Vägar"): a search over a coarse global grid ({@link #STEP}
 * blocks) in eight directions, and the height profile along the way it finds. Pure: it only sees the ground through
 * {@link Ground}, so it gives the same answer in any chunk order and can be tested on made-up terrain.
 *
 * <p>Water and ravines are never walked: they are crossed by a bridge move, straight along x or z, with one grid step of
 * straight road before and after the gap.
 */
final class RoadPlanner {
    static final int STEP = 8;
    /** Ground lower than this (top solid block) is under water. */
    static final float WET = 62.5F;
    /** The steepest road: blocks of rise per block walked. */
    static final double GRADE = 0.25;
    /** Bridge moves: longest in grid steps (approaches included) for a main road and a trail; a dry gap is this deep. */
    static final int MAIN_SPAN = 14, TRAIL_SPAN = 8, RAVINE = 7;

    /** The coarse ground: roughly the top solid block's y at x,z. */
    interface Ground {
        float at(int x, int z);
    }

    /** The grade the search aims at: a margin under {@link #GRADE}, since the real ground is rougher than the coarse map. */
    static final double AIM = 0.18;

    /** Extra price per block for walking into a grid point: where an earlier try needed too much digging. */
    interface Toll {
        double at(long key);

        Toll NONE = k -> 0;
    }

    /** Where a search may go, in blocks. */
    record Area(int minX, int minZ, int maxX, int maxZ) {
        boolean touches(int x0, int z0, int x1, int z1) {
            return x1 >= minX && x0 <= maxX && z1 >= minZ && z0 <= maxZ;
        }
    }

    /**
     * Grid points from the start to the end, in blocks; {@code bridge[i]}: the leg i -> i+1 is a bridge move.
     * {@code reached}: the goal was reached (else the path ends at the reached point closest to it).
     */
    record Way(int[] x, int[] z, boolean[] bridge, boolean reached, double cost) {
        int size() {
            return x.length;
        }

        double length() {
            double l = 0;
            for (int i = 1; i < x.length; i++) l += Math.hypot(x[i] - x[i - 1], z[i] - z[i - 1]);
            return l;
        }
    }

    static long key(int gx, int gz) {
        return ((long) gx << 32) ^ (gz & 0xFFFFFFFFL);
    }

    /** The grid point nearest a block position, as a key. */
    static long cell(int x, int z) {
        return key(Math.floorDiv(x + STEP / 2, STEP), Math.floorDiv(z + STEP / 2, STEP));
    }

    private static final int[][] DIRS = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}, {-1, 0}, {-1, -1}, {0, -1}, {1, -1}};

    /**
     * The cheapest way from sx,sz to the target tx,tz (A*), or with {@code goals} to the first of those cells reached
     * (Dijkstra; the target is then ignored). {@code reuse}: legs already walked by another road ({@link #leg}), at half
     * price, so roads going the same way share them. A main road may climb steeper ground than {@link #GRADE} at a high
     * price (it is cut into a pass later); a trail never more than twice it. {@code blocked}: cells no road enters.
     */
    static Way search(Ground ground, LongPredicate blocked, Area area, int sx, int sz, int tx, int tz, Set<Long> goals,
            boolean main, Set<Long> reuse) {
        return search(ground, blocked, area, sx, sz, tx, tz, goals, main, reuse, Toll.NONE);
    }

    static Way search(Ground ground, LongPredicate blocked, Area area, int sx, int sz, int tx, int tz, Set<Long> goals,
            boolean main, Set<Long> reuse, Toll toll) {
        int gx0 = Math.floorDiv(area.minX, STEP), gz0 = Math.floorDiv(area.minZ, STEP);
        int w = Math.floorDiv(area.maxX, STEP) - gx0 + 1, d = Math.floorDiv(area.maxZ, STEP) - gz0 + 1;
        int sgx = Math.floorDiv(sx + STEP / 2, STEP) - gx0, sgz = Math.floorDiv(sz + STEP / 2, STEP) - gz0;
        int tgx = Math.floorDiv(tx + STEP / 2, STEP) - gx0, tgz = Math.floorDiv(tz + STEP / 2, STEP) - gz0;
        if (sgx < 0 || sgz < 0 || sgx >= w || sgz >= d) return null;
        float[] height = new float[w * d];
        Arrays.fill(height, Float.NaN);
        float[] cost = new float[w * d];
        Arrays.fill(cost, Float.MAX_VALUE);
        int[] from = new int[w * d];
        boolean[] jumped = new boolean[w * d], done = new boolean[w * d];
        // a little greedy (a plain block of road costs at least 1): far fewer points looked at, ways a few per cent from the
        // cheapest. Not where it may walk another road's legs at a fraction of the price: a greedy search never looks aside
        // far enough to find them, and the two roads then run side by side to the same place
        double floor = goals != null ? 0 : reuse.isEmpty() ? 1.15 : FOLLOW * 1.15;
        PriorityQueue<long[]> queue = new PriorityQueue<>((a, b) -> a[0] != b[0] ? Long.compare(a[0], b[0]) : Long.compare(a[1], b[1]));
        int start = sgx + sgz * w;
        cost[start] = 0;
        from[start] = -1;
        queue.add(new long[] {0, start});
        int best = start, end = -1;
        double bestAway = Double.MAX_VALUE;
        while (!queue.isEmpty()) {
            int at = (int) queue.poll()[1];
            if (done[at]) continue;
            done[at] = true;
            int cx = at % w, cz = at / w;
            double away = Math.hypot(cx - tgx, cz - tgz);
            if (away < bestAway) {
                bestAway = away;
                best = at;
            }
            if (goals != null ? goals.contains(key(cx + gx0, cz + gz0)) : cx == tgx && cz == tgz) {
                end = at;
                break;
            }
            float h = height(ground, height, w, gx0, gz0, cx, cz);
            for (int i = 0; i < 8; i++) {
                int[] dir = DIRS[i];
                int nx = cx + dir[0], nz = cz + dir[1];
                if (nx < 0 || nz < 0 || nx >= w || nz >= d) continue;
                boolean diagonal = (i & 1) == 1;
                // a step on foot
                float nh = height(ground, height, w, gx0, gz0, nx, nz);
                if (nh >= WET && !blocked.test(key(nx + gx0, nz + gz0))
                        && !(diagonal && (height(ground, height, w, gx0, gz0, nx, cz) < WET || height(ground, height, w, gx0, gz0, cx, nz) < WET))) {
                    double len = diagonal ? STEP * Math.sqrt(2) : STEP;
                    double grade = Math.abs(nh - h) / len;
                    if (main || grade <= 2 * GRADE) {
                        // across the slope: the ground left and right of the way
                        int lx = Math.clamp(nx - dir[1], 0, w - 1), lz = Math.clamp(nz + dir[0], 0, d - 1);
                        int rx = Math.clamp(nx + dir[1], 0, w - 1), rz = Math.clamp(nz - dir[0], 0, d - 1);
                        double cross = Math.abs(height(ground, height, w, gx0, gz0, lx, lz) - height(ground, height, w, gx0, gz0, rx, rz))
                                / (2 * len);
                        double price = len * (1 + 3 * grade + 200 * Math.max(0, grade - AIM) + 4 * Math.max(0, cross - 0.15)
                                + 0.012 * Math.max(0, nh - 100) + BRUSH * brush((nx + gx0) * STEP, (nz + gz0) * STEP)
                                + toll.at(key(nx + gx0, nz + gz0)));
                        price *= shared(reuse, cx + gx0, cz + gz0, nx + gx0, nz + gz0, FOLLOW);
                        relax(queue, cost, from, jumped, done, at, nx + nz * w, price, false, floor, nx - tgx, nz - tgz);
                    }
                }
                if (diagonal) continue;
                // a bridge move: dry road, the gap, dry road
                int span = main ? MAIN_SPAN : TRAIL_SPAN;
                for (int k = 3; k <= span; k++) {
                    int ex = cx + dir[0] * k, ez = cz + dir[1] * k;
                    if (ex < 0 || ez < 0 || ex >= w || ez >= d) break;
                    float eh = height(ground, height, w, gx0, gz0, ex, ez);
                    if (eh < WET || Math.abs(eh - h) > k * STEP * GRADE || blocked.test(key(ex + gx0, ez + gz0))) continue;
                    if (!crossing(ground, height, w, gx0, gz0, cx, cz, dir, k, h, eh)) continue;
                    double price = k * STEP * (main ? 2.0 : 2.5) + (main ? 40 : 60);
                    price *= shared(reuse, cx + gx0, cz + gz0, ex + gx0, ez + gz0, 0.2);
                    relax(queue, cost, from, jumped, done, at, ex + ez * w, price, true, floor, ex - tgx, ez - tgz);
                }
            }
        }
        boolean reached = end >= 0;
        if (!reached) {
            if (goals != null) return null;
            end = best;
        }
        List<int[]> back = new ArrayList<>();
        for (int at = end; at >= 0; at = from[at]) back.add(new int[] {(at % w + gx0) * STEP, (at / w + gz0) * STEP, at});
        int n = back.size();
        int[] x = new int[n], z = new int[n];
        boolean[] bridge = new boolean[n];
        for (int i = 0; i < n; i++) {
            int[] p = back.get(n - 1 - i);
            x[i] = p[0];
            z[i] = p[1];
            if (i > 0) bridge[i - 1] = jumped[p[2]];
        }
        return new Way(x, z, bridge, reached, cost[end]);
    }

    private static void relax(PriorityQueue<long[]> queue, float[] cost, int[] from, boolean[] jumped, boolean[] done, int at, int to,
            double price, boolean jump, double floor, int dx, int dz) {
        float c = (float) (cost[at] + price);
        if (done[to] || c >= cost[to]) return;
        cost[to] = c;
        from[to] = at;
        jumped[to] = jump;
        queue.add(new long[] {(long) ((c + floor * STEP * Math.hypot(dx, dz)) * 64), to});
    }

    /** Whether k steps from cx,cz hold a bridgeable gap: dry approaches, nothing above the deck, water or a ravine between. */
    private static boolean crossing(Ground ground, float[] height, int w, int gx0, int gz0, int cx, int cz, int[] dir, int k,
            float h, float eh) {
        boolean gap = false;
        for (int j = 1; j < k; j++) {
            float m = height(ground, height, w, gx0, gz0, cx + dir[0] * j, cz + dir[1] * j);
            float line = h + (eh - h) * j / k;
            if (m > line + 2) return false;
            boolean open = m < WET || m < line - RAVINE;
            if (open && (j == 1 || j == k - 1)) return false;
            gap |= open;
        }
        return gap;
    }

    private static float height(Ground ground, float[] cache, int w, int gx0, int gz0, int x, int z) {
        int i = x + z * w;
        float h = cache[i];
        if (Float.isNaN(h)) cache[i] = h = ground.at((x + gx0) * STEP, (z + gz0) * STEP);
        return h;
    }

    /** Extra price per block in the worst brush: on open flat land roads bend round thickets and soft ground instead of
     *  running ruler-straight between towns. */
    static final double BRUSH = 0.6;
    private static final int BRUSH_CELL = 160;

    /** 0..1 patches of brush about BRUSH_CELL blocks across, fixed to the world (smoothed value noise, two octaves). */
    static double brush(int x, int z) {
        double v = 0.65 * value(x, z, BRUSH_CELL, 0) + 0.35 * value(x, z, BRUSH_CELL / 3, 1);
        return Math.max(0, Math.min(1, (v - 0.45) * 2.5));
    }

    private static double value(int x, int z, int cell, int salt) {
        int gx = Math.floorDiv(x, cell), gz = Math.floorDiv(z, cell);
        double fx = (x - gx * cell) / (double) cell, fz = (z - gz * cell) / (double) cell;
        fx = fx * fx * (3 - 2 * fx);
        fz = fz * fz * (3 - 2 * fz);
        double a = corner(gx, gz, salt), b = corner(gx + 1, gz, salt), c = corner(gx, gz + 1, salt), d = corner(gx + 1, gz + 1, salt);
        return a + (b - a) * fx + (c - a) * fz + (a - b - c + d) * fx * fz;
    }

    private static double corner(int x, int z, int salt) {
        return (Trails.mix(key(x, z) * 0x9E3779B97F4A7C15L + salt) >>> 11) / (double) (1L << 53);
    }

    /** The price of a leg another road walked already, and of one in the lanes right beside such a leg, as factors. */
    static final double FOLLOW = 0.3, BESIDE = 1.7;

    /**
     * Price factor for a leg: {@code exact} on a leg another road walked, so roads going the same way share it; dearer
     * than open land in the lanes within 24 blocks on either side of such a leg, going the same way. A road joins the one it follows,
     * crosses it or keeps well away: it never shadows it a few blocks off.
     */
    private static double shared(Set<Long> reuse, int ax, int az, int bx, int bz, double exact) {
        if (reuse.isEmpty()) return 1;
        if (reuse.contains(leg(ax, az, bx, bz))) return exact;
        int dx = bx - ax, dz = bz - az;
        if (Math.abs(dx) > 1 || Math.abs(dz) > 1) return 1; // a bridge move
        if (dx != 0 && dz != 0) { // a diagonal's neighbours lie half a step off: the lanes up to 23 blocks to either side
            for (int s = -1; s <= 1; s += 2)
                for (int m = 1; m <= 2; m++)
                    if (reuse.contains(leg(ax + s * m * dx, az - s * (m - 1) * dz, bx + s * m * dx, bz - s * (m - 1) * dz))
                            || reuse.contains(leg(ax + s * (m - 1) * dx, az - s * m * dz, bx + s * (m - 1) * dx, bz - s * m * dz))
                            || reuse.contains(leg(ax + s * m * dx, az - s * m * dz, bx + s * m * dx, bz - s * m * dz)))
                        return BESIDE;
        } else { // the lanes up to 24 blocks to either side
            for (int m = -3; m <= 3; m++) if (m != 0 && reuse.contains(leg(ax - m * dz, az + m * dx, bx - m * dz, bz + m * dx))) return BESIDE;
        }
        return 1;
    }

    /** The key of the leg between two grid points, the same both ways. */
    static long leg(int ax, int az, int bx, int bz) {
        long a = key(ax, az), b = key(bx, bz);
        return Trails.mix(Math.min(a, b)) * 31 + Math.max(a, b);
    }

    /** Where between the all-cut (0) and all-bank (1) profiles a road runs; both keep the grade, so any blend does too. */
    static final float FILL = 0.9F;
    /**
     * The steepest a laid road climbs: half a block a block, a ramp of slabs, so it follows the land instead of running in
     * a cut below it. The search still aims at gentler ways ({@link #GRADE}).
     */
    static final float STEEP = 0.5F;

    /**
     * Road heights along a line of samples one block apart, never steeper than {@link #STEEP}: between the lowest and the
     * highest such profile that stays below and above {@code target} ({@link #FILL} of the way up: more bank than cut), then pulled to
     * the pins (index, height: where the road must meet a gate, a bridge deck or another road). Returned in half blocks;
     * over any 4 samples it changes by at most 4 (two blocks).
     */
    static int[] profile(float[] target, int[] pinAt, float[] pinY) {
        int n = target.length;
        float step = STEEP;
        float[] low = target.clone(), high = target.clone();
        for (int i = 1; i < n; i++) {
            low[i] = Math.min(low[i], low[i - 1] + step);
            high[i] = Math.max(high[i], high[i - 1] - step);
        }
        for (int i = n - 2; i >= 0; i--) {
            low[i] = Math.min(low[i], low[i + 1] + step);
            high[i] = Math.max(high[i], high[i + 1] - step);
        }
        int[] out = new int[n];
        for (int i = 0; i < n; i++) {
            float v = low[i] + FILL * (high[i] - low[i]); // rather over the land on a low bank than dug into it
            float floor = -1e9F, ceil = 1e9F;
            for (int k = 0; k < pinAt.length; k++) {
                float reach = STEEP * Math.abs(i - pinAt[k]);
                floor = Math.max(floor, pinY[k] - reach);
                ceil = Math.min(ceil, pinY[k] + reach);
            }
            // pins too far apart in height for the distance between them: split the difference (still within the grade)
            v = floor > ceil ? (floor + ceil) / 2 : Math.clamp(v, floor, ceil);
            out[i] = Math.round(v * 2);
        }
        return out;
    }

    private RoadPlanner() {}
}
