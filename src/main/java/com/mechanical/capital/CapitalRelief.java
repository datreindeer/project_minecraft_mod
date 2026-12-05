package com.mechanical.capital;

/**
 * How far the Capital's open land (plan kinds ground and green) stands over or under its plan level, so it is not a stack
 * of flat terraces: grassy banks where two open terraces meet, a glacis up to the castle's outer bailey, and gentle relief
 * (low rises and knolls, never pits) on the open land between.
 * <p>
 * Banks: A is the lowest land at most one block up per block from any open block's level, B the highest at most one down;
 * each open block stands at (A + B) / 2, so an edge between open terraces becomes a bank of about 1 in 2, shared half and
 * half between the upper and the lower terrace. Round the castle the land rises as a glacis, {@link #GLACIS} under the
 * bailey's edge at its foot and falling a half block a block, so the castle stands on a green hill over a low wall. Within {@link #CLEAR} blocks of anything
 * that keeps its level (streets, squares, quays, plots, ways, water, bridges) nothing moves, and past that a bank may move
 * the land at most a half block per block further, so the retaining wall there sinks into the bank a block at a time.
 * Relief is a smooth noise of up to {@link #RELIEF} blocks, kept the same way clear of the fixed things and of the banks.
 * The wall's line counts {@link #WALL} blocks further in. So the offset is 0 on every fixed block and moves at most a half
 * block per block across open land of one level.
 * <p>
 * A pure function of the plan, worked out once: every chunk reads the same land whatever order they are made in. Only
 * CapitalGround adds it; CapitalRing.ground (the wall, gates and shots) and the region engine keep the plan levels, which
 * agree with it wherever they build, since the offset is 0 on fixed blocks and within the wall's band.
 */
final class CapitalRelief {
    static final CapitalRelief RELIEF_MAP = new CapitalRelief(CapitalPlan.PLAN, CapitalWays.WAYS);
    /** Blocks round fixed ground that keep their level; the wall's band; the relief's height. */
    static final int CLEAR = 3, WALL = 12, RELIEF = 3;
    /** How far under the castle's levels its glacis starts, falling a half block a block from there. */
    private static final int GLACIS = 3;
    private static final float INF = 1e9f, DIAG = 1.4142f;

    private final CapitalPlan plan;
    private final int w, h;
    /** Per plan block from (x0, z0): the bank's offset, the relief's, and whether the block is open land. */
    private final float[] bank, relief;
    private final boolean[] open;

    private CapitalRelief(CapitalPlan plan, CapitalWays ways) {
        this.plan = plan;
        w = plan.width;
        h = plan.height;
        int n = w * h, ground = plan.kinds.indexOf("ground"), building = plan.kinds.indexOf("building"), green = plan.kinds.indexOf("green"), castle = plan.districts.indexOf("castle");
        open = new boolean[n];
        float[] a = new float[n], b = new float[n], g = new float[n], fixed = new float[n], foot = new float[n];
        boolean[] plot = new boolean[n];
        for (int j = 0; j < h; j++)
            for (int i = 0; i < w; i++) {
                int x = i + plan.x0, z = j + plan.z0, k = j * w + i;
                plot[k] = plan.kind(x, z) == building;
                foot[k] = plot[k] && plan.level(x, z) >= 0 && plan.district(x, z) == castle ? 0 : INF;
            }
        spread(foot, plot, 1); // the castle's towers: plots joined to its own, reaching out over the bailey's edge
        for (int j = 0; j < h; j++)
            for (int i = 0; i < w; i++) {
                int x = i + plan.x0, z = j + plan.z0, k = j * w + i, l = plan.level(x, z), kd = plan.kind(x, z);
                boolean in = l >= 0, high = in && plan.district(x, z) == castle;
                // a castle tower's foot outside the bailey takes the glacis, not a pit in it (the tower will stand over both)
                open[k] = in && (kd == ground || kd == green || !high && foot[k] < INF) && ways.at(x, z) == null;
                a[k] = open[k] ? l : INF;
                b[k] = open[k] ? -l : INF; // B and the glacis by their negatives, so all are a least-cost spread
                g[k] = high ? GLACIS - l : INF;
                fixed[k] = !in ? -WALL : open[k] || high ? INF : 0; // the castle is no bar to its own glacis
            }
        spread(a, open, 1);
        spread(b, open, 1);
        spread(g, open, 0.5f);
        spread(fixed, null, 1);
        bank = new float[n];
        float[] still = new float[n]; // like fixed, but the banks count as fixed too
        for (int k = 0; k < n; k++) {
            int l = plan.level(k % w + plan.x0, k / w + plan.z0);
            if (l < 0) still[k] = -WALL;
            if (l < 0 || !open[k]) continue;
            float cap = Math.max(0, (fixed[k] - CLEAR) / 2);
            bank[k] = Math.clamp(Math.max((a[k] - b[k]) / 2, -g[k]) - l, -cap, cap);
            still[k] = Math.abs(bank[k]) > 0.01f ? 0 : INF;
        }
        spread(still, null, 1);
        relief = new float[n];
        for (int k = 0; k < n; k++) {
            if (!open[k]) continue;
            float cap = Math.max(0, (still[k] - CLEAR) / 2);
            relief[k] = Math.min(cap, rise(k % w + plan.x0, k / w + plan.z0));
        }
    }

    /** How far the land at plan block (x, z) stands over its plan level (0 off open land). */
    float offset(int x, int z) {
        int i = x - plan.x0, j = z - plan.z0;
        if (i < 0 || j < 0 || i >= w || j >= h) return 0;
        return bank[j * w + i] + relief[j * w + i];
    }

    /** Whether (x, z) lies on a bank (moved by the meeting of two levels, not by relief). */
    boolean onBank(int x, int z) {
        int i = x - plan.x0, j = z - plan.z0;
        return i >= 0 && j >= 0 && i < w && j < h && Math.abs(bank[j * w + i]) > 0.25f;
    }

    boolean open(int x, int z) {
        int i = x - plan.x0, j = z - plan.z0;
        return i >= 0 && j >= 0 && i < w && j < h && open[j * w + i];
    }

    /** The relief's wish at (x, z): smooth noise, mostly low rises, flat between them. */
    static float rise(int x, int z) {
        double n = noise(x / 46.0, z / 46.0) * 0.75 + noise(x / 17.0 + 31.7, z / 17.0 - 12.3) * 0.25;
        return (float) (RELIEF * Math.clamp((n - 0.42) / 0.45, 0, 1));
    }

    /** Value noise in 0..1 with smooth (quintic) blending between lattice points. */
    private static double noise(double x, double z) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz, sx = fx * fx * fx * (fx * (fx * 6 - 15) + 10), sz = fz * fz * fz * (fz * (fz * 6 - 15) + 10);
        double a = hash(ix, iz), b = hash(ix + 1, iz), c = hash(ix, iz + 1), d = hash(ix + 1, iz + 1);
        return a + (b - a) * sx + (c - a) * sz + (a - b - c + d) * sx * sz;
    }

    private static double hash(int x, int z) {
        long s = x * 0x9E3779B97F4A7C15L ^ z * 0xC2B2AE3D27D4EB4FL ^ 2410;
        s = (s ^ s >>> 31) * 0xBF58476D1CE4E5B9L;
        s = (s ^ s >>> 29) * 0x94D049BB133111EBL;
        return ((s ^ s >>> 32) >>> 11) * 0x1.0p-53;
    }

    /** Spreads f as a least cost (s a side step, 1.41 s a diagonal) into the cells of dom (all if null), until it settles. */
    private void spread(float[] f, boolean[] dom, float s) {
        int[][] fwd = {{-1, 0}, {-1, -1}, {0, -1}, {1, -1}}, back = {{1, 0}, {1, 1}, {0, 1}, {-1, 1}};
        for (boolean changed = true; changed; ) {
            changed = false;
            for (int pass = 0; pass < 2; pass++) {
                int[][] nb = pass == 0 ? fwd : back;
                for (int jj = 0; jj < h; jj++)
                    for (int ii = 0; ii < w; ii++) {
                        int i = pass == 0 ? ii : w - 1 - ii, j = pass == 0 ? jj : h - 1 - jj, k = j * w + i;
                        if (dom != null && !dom[k]) continue;
                        float v = f[k];
                        for (int[] d : nb) {
                            int i2 = i + d[0], j2 = j + d[1];
                            if (i2 < 0 || j2 < 0 || i2 >= w || j2 >= h) continue;
                            v = Math.min(v, f[j2 * w + i2] + (d[0] != 0 && d[1] != 0 ? DIAG * s : s));
                        }
                        if (v < f[k] - 1e-4f) {
                            f[k] = v;
                            changed = true;
                        }
                    }
            }
        }
    }
}
