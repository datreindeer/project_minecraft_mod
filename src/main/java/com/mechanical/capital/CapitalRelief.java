package com.mechanical.capital;

/**
 * How far the Capital's open land (plan kinds ground and green) stands over or under its plan level, so it is not a stack
 * of flat terraces: grassy banks where two open terraces meet, a glacis up to the castle's outer bailey, and gentle relief
 * (low rises and knolls, never pits) on the open land between.
 * <p>
 * Banks: A is the lowest land at most two blocks up per three from any open block's level, B the highest at most two
 * down; each open block stands at (A + B) / 2, so an edge between open terraces becomes a bank of about 1 in 3, shared half
 * and half between the upper and the lower terrace. Round the castle the land rises as a glacis, {@link #GLACIS} under the
 * bailey's edge at its foot and falling about a block in three, at a rate that wanders round the hill and leaned by two
 * wobbles ({@link #glacis}), so the castle stands on a green hill over a low wall and its steps never read as even rings. The Magic Guild's hill ({@link #hillAt}) is shaped the same way, as a field the land may not lie under: a shelf
 * round the guild of uneven breadth, then a fall of uneven length, rounded at the shoulder and the foot. Within {@link #CLEAR} blocks of anything that keeps its level (streets, squares, quays, plots, ways,
 * water, bridges) nothing moves, and past that a bank may move the land at most a half block per block further (so 1 in 2
 * where there is no room), so the retaining wall there sinks into the bank a block at a time. Relief is a broad smooth
 * noise of up to {@link #RELIEF} blocks, kept the same way clear of the fixed things and of the banks. The wall's line
 * counts {@link #WALL} blocks further in. Rounded to whole blocks, a lone column standing over (or under) three of its
 * four neighbours is brought in line with them (two passes), so the steps run as smooth lines, not teeth. So the land
 * moves only on open ground and never steps more than one block between neighbours of one level.
 * <p>
 * A pure function of the plan, worked out once: every chunk reads the same land whatever order they are made in. Only
 * CapitalGround adds it; CapitalRing.ground (the wall, gates and shots) and the region engine keep the plan levels, which
 * agree with it wherever they build, since the offset is 0 on fixed blocks and within the wall's band.
 */
final class CapitalRelief {
    static final CapitalRelief RELIEF_MAP = new CapitalRelief(CapitalPlan.PLAN, CapitalWays.WAYS);
    /** Blocks round fixed ground that keep their level; the wall's band; the relief's height. */
    static final int CLEAR = 3, WALL = 12, RELIEF = 2;
    /** How far under the castle's levels its glacis starts, falling about a block in three from there. */
    private static final int GLACIS = 3;
    private static final float INF = 1e9f, DIAG = 1.4142f;

    private final CapitalPlan plan;
    private final int w, h;
    /** Per plan block from (x0, z0): the bank's offset, the whole blocks the land is moved, whether it is open land, and wild (open ground or green, clear of the wall's band and of fixed ground: plants may grow). */
    private final float[] bank;
    private final byte[] lift;
    private final boolean[] open, wild, hill;

    private CapitalRelief(CapitalPlan plan, CapitalWays ways) {
        this.plan = plan;
        w = plan.width;
        h = plan.height;
        int n = w * h, ground = plan.kinds.indexOf("ground"), building = plan.kinds.indexOf("building"), green = plan.kinds.indexOf("green"), castle = plan.districts.indexOf("castle");
        open = new boolean[n];
        hill = new boolean[n];
        int magic = plan.districts.indexOf("magic");
        float[] a = new float[n], b = new float[n], g = new float[n], gd = new float[n], fixed = new float[n], foot = new float[n], hf = new float[n], up = new float[n], dn = new float[n], out = new float[n];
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
                open[k] = in && (kd == ground || kd == green || turf(plan, x, z) || !high && foot[k] < INF) && ways.at(x, z) == null
                        && !CapitalCathedral.plot(x, z) && !CapitalTemple.plot(x, z) && !CapitalLibrary.plot(x, z) && !CapitalMarket.plot(x, z) && !CapitalCrafts.plot(x, z) && !CapitalEastMarket.plot(x, z) && !CapitalBank.plot(x, z) && !CapitalOrders.plot(x, z) && !CapitalArena.plot(x, z) && !CapitalInns.plot(x, z) && !CapitalBarracks.plot(x, z) && !CapitalPrison.plot(x, z) && !CapitalStables.plot(x, z) && !CapitalNobles.plot(x, z) && !CapitalSlum.plot(x, z) && !CapitalForecourt.plot(x, z); // the Cathedral's ground and the Temple's park are level: no bank, rise or wild plant on them
                // the guild's hill top counts as the town's level under it: its fall is the hill's own field, not a bank from a terrace's edge
                int le = open[k] && l == CapitalMageGuild.TOP && plan.district(x, z) == magic ? CapitalMageGuild.FOOT : l;
                hf[k] = open[k] ? hillAt(x, z) : INF;
                hill[k] = hf[k] < INF;
                a[k] = open[k] ? le : INF;
                b[k] = open[k] ? -le : INF; // B and the glacis by their negatives, so all are a least-cost spread
                g[k] = high ? GLACIS - l : INF;
                gd[k] = high ? 0 : INF;
                fixed[k] = !in ? -WALL : open[k] || high ? INF : 0; // the castle is no bar to its own glacis
                // for the guild's hill: what keeps its level (paving, plots, a way's own floor), and the wall's line
                CapitalWays.Col way = in ? ways.at(x, z) : null;
                float held = way != null ? way.y2() / 2f : l;
                up[k] = in && !open[k] ? held : INF;
                dn[k] = in && !open[k] ? -held : INF;
                out[k] = in ? INF : 0;
            }
        spread(a, open, 2f / 3);
        spread(b, open, 2f / 3);
        spread(g, open, 1f / 3);
        spread(gd, open, 1);
        spread(fixed, null, 1);
        spread(hf, hill, 0.85f); // no steeper than a block's step, so the turf holds
        spread(up, null, 0.5f);
        spread(dn, null, 0.5f);
        spread(out, null, 1);
        bank = new float[n];
        float[] still = new float[n]; // like fixed, but the banks count as fixed too
        for (int k = 0; k < n; k++) {
            int l = plan.level(k % w + plan.x0, k / w + plan.z0);
            if (l < 0) still[k] = -WALL;
            if (l < 0 || !open[k]) continue;
            float cap = Math.max(0, (fixed[k] - CLEAR) / 2);
            float glacis = g[k] < INF ? glacis(k % w, k / w, g[k] - gd[k] / 3, gd[k]) : -INF;
            hill[k] &= hf[k] > (a[k] - b[k]) / 2 - 0.5f;
            if (hill[k]) {
                // the hill meets whatever keeps its level at that thing's own level (the guild's paving over it, the houses
                // under it, a stair's floor beside it), not at the plan's terrace: half a block a block from each, as a bank does
                float hi = up[k] - CLEAR / 2f, lo = -dn[k] + CLEAR / 2f, s = lo > hi ? (lo + hi) / 2 : Math.clamp(Math.max(hf[k], (a[k] - b[k]) / 2), lo, hi);
                float off = Math.max(0, (out[k] - WALL - CLEAR) / 2); // but by the wall as all land: at its plan level
                bank[k] = Math.clamp(s - l, -off, off);
            } else bank[k] = Math.clamp(Math.max((a[k] - b[k]) / 2, glacis) - l, -cap, cap);
            still[k] = Math.abs(bank[k]) > 0.01f ? 0 : INF;
        }
        spread(still, null, 1);
        int[] top = new int[n];
        boolean[] moved = new boolean[n];
        wild = new boolean[n];
        for (int k = 0; k < n; k++) {
            int x = k % w + plan.x0, z = k / w + plan.z0, l = plan.level(x, z);
            if (!open[k]) {
                top[k] = l < 0 ? -1000 : l;
                continue;
            }
            float off = bank[k] + Math.min(Math.max(0, (still[k] - CLEAR) / 2), rise(x, z));
            top[k] = l + Math.round(off);
            moved[k] = Math.abs(off) > 0.01f;
            int kd = plan.kind(x, z);
            wild[k] = (kd == ground || kd == green || turf(plan, x, z)) && fixed[k] > 1;
        }
        for (int pass = 0; pass < 2; pass++) top = tidy(top, moved);
        lift = new byte[n];
        for (int k = 0; k < n; k++) if (open[k]) lift[k] = (byte) (top[k] - plan.level(k % w + plan.x0, k / w + plan.z0));
        // shortcut: tidy() could in theory leave a 2-block step between two moved columns; CapitalTest checks it never does
    }

    /**
     * One pass over the whole-block tops: a moved column over three or more of its neighbours (none over it) comes down a
     * block, one under three or more (none under it) goes up one. Neighbours more than two blocks off (across a wall) don't count.
     */
    private int[] tidy(int[] top, boolean[] moved) {
        int[] out = top.clone();
        for (int j = 1; j < h - 1; j++)
            for (int i = 1; i < w - 1; i++) {
                int k = j * w + i, over = 0, under = 0;
                if (!moved[k]) continue;
                for (int d : new int[] {1, -1, w, -w}) {
                    int dt = top[k + d] - top[k];
                    if (Math.abs(dt) > 2) continue;
                    if (dt < 0) over++;
                    if (dt > 0) under++;
                }
                if (over >= 3 && under == 0) out[k]--;
                else if (under >= 3 && over == 0) out[k]++;
            }
        return out;
    }

    /**
     * The glacis' height at plan block (i, j) from the plan's corner, src (GLACIS under the castle level it falls from, as a
     * negative) and d blocks out from the bailey: it falls between a block in four and a block in two and a half, the rate
     * wandering slowly round the hill, and two wobbles of unlike size lean it, so its steps run at uneven spacing and never
     * as rings parallel to the bailey's edge. Its slope stays under a block a block, as a bank's must.
     */
    private static float glacis(int i, int j, float src, float d) {
        double rate = 0.25 + 0.15 * noise(i / 70.0 - 3.3, j / 70.0 + 9.4);
        double lean = 3 * (noise(i / 30.0 + 5.1, j / 30.0 - 7.7) - 0.5) + (noise(i / 12.0 - 21.7, j / 12.0 + 4.2) - 0.5);
        return (float) (-src - d * rate + lean);
    }

    /** How many blocks the land at plan block (x, z) stands over its plan level (0 off open land). */
    int lift(int x, int z) {
        int i = x - plan.x0, j = z - plan.z0;
        return i < 0 || j < 0 || i >= w || j >= h ? 0 : lift[j * w + i];
    }

    /** Whether plants may grow at (x, z): open ground or green, clear of paving, plots, ways and the wall. */
    boolean wild(int x, int z) {
        int i = x - plan.x0, j = z - plan.z0;
        return i >= 0 && j >= 0 && i < w && j < h && wild[j * w + i];
    }

    /** Whether (x, z) lies on a bank (moved by the meeting of two levels, not by relief). */
    boolean onBank(int x, int z) {
        int i = x - plan.x0, j = z - plan.z0;
        return i >= 0 && j >= 0 && i < w && j < h && Math.abs(bank[j * w + i]) > 0.25f;
    }

    /**
     * Whether the plan's paved hill top at (x, z) is turf instead: the plan draws a round paved disc, but only the guild's
     * own square, its towers' feet and a forecourt before the gate are paved, so grass runs up to the walls.
     */
    static boolean turf(CapitalPlan plan, int x, int z) {
        if (!"square".equals(plan.kindName(x, z)) || !"magic".equals(plan.districtName(x, z))) return false;
        int dx = Math.abs(x - CapitalMageGuild.CX), dz = Math.abs(z - CapitalMageGuild.CZ);
        if (dx <= 52 && dz <= 52 || Math.hypot(dx - CapitalMageGuild.T, dz - CapitalMageGuild.T) <= 11) return false;
        double fx = (x - CapitalMageGuild.CX - 55) / 13.0, fz = (z - CapitalMageGuild.CZ - 7) / 17.0;
        return fx * fx + fz * fz > 1;
    }

    /** Whether (x, z) is open land of the Magic Guild's hill: its shelf and its fall. */
    boolean hill(int x, int z) {
        int i = x - plan.x0, j = z - plan.z0;
        return i >= 0 && j >= 0 && i < w && j < h && hill[j * w + i];
    }

    /**
     * How high the Magic Guild's hill stands at (x, z), in plan levels (INF off it): the guild's level on a shelf round
     * its walls 3 to 16 blocks broad, then a fall 30 to 46 long to the town's level, rounded at both ends, with a spur
     * east under the street to the gate, a level terrace west to the city wall (the gardens) and a slow wobble on the fall. So its outline is no circle and no two sides fall alike.
     */
    static float hillAt(int x, int z) {
        double dx = Math.abs(x - CapitalMageGuild.CX), dz = Math.abs(z - CapitalMageGuild.CZ);
        if (dx > 150 || dz > 150) return INF;
        double e = Math.min(Math.hypot(Math.max(dx - 52, 0), Math.max(dz - 52, 0)), Math.hypot(dx - CapitalMageGuild.T, dz - CapitalMageGuild.T) - 11);
        double off = (z - CapitalMageGuild.CZ - 12) / 13.0;
        if (x > CapitalMageGuild.CX) e -= 22 * Math.exp(-off * off / 2);
        double west = Math.clamp((CapitalMageGuild.CX - 30 - x) / 30.0, 0, 1); // west the hill runs level into the city wall: the guild's gardens
        double span = Math.clamp((82 - dz) / 24.0, 0, 1); // as long as the guild is, no further
        e -= 60 * west * west * (3 - 2 * west) * span * span * (3 - 2 * span);
        double shelf = 3 + 13 * noise(x / 37.0 + 3.3, z / 37.0 + 8.1), width = 30 + 16 * noise(x / 53.0 - 9.2, z / 53.0 + 1.7);
        double u = (e - shelf) / width;
        if (u >= 1) return INF;
        u = Math.max(u, 0);
        int fall = CapitalMageGuild.TOP - CapitalMageGuild.FOOT;
        return (float) (CapitalMageGuild.TOP - fall * u * u * (3 - 2 * u) + 3 * (noise(x / 16.0 + 40.4, z / 16.0 - 3.1) - 0.5) * 4 * u * (1 - u));
    }

    boolean open(int x, int z) {
        int i = x - plan.x0, j = z - plan.z0;
        return i >= 0 && j >= 0 && i < w && j < h && open[j * w + i];
    }

    /** The relief's wish at (x, z): smooth noise, mostly low rises, flat between them. */
    static float rise(int x, int z) {
        double n = noise(x / 90.0, z / 90.0) * 0.7 + noise(x / 31.0 + 31.7, z / 31.0 - 12.3) * 0.3;
        return (float) (RELIEF * Math.clamp((n - 0.36) / 0.4, 0, 1));
    }

    /** Value noise in 0..1 with smooth (quintic) blending between lattice points. */
    private static double noise(double x, double z) {
        int ix = (int) Math.floor(x), iz = (int) Math.floor(z);
        double fx = x - ix, fz = z - iz, sx = fx * fx * fx * (fx * (fx * 6 - 15) + 10), sz = fz * fz * fz * (fz * (fz * 6 - 15) + 10);
        double a = hash(ix, iz), b = hash(ix + 1, iz), c = hash(ix, iz + 1), d = hash(ix + 1, iz + 1);
        return a + (b - a) * sx + (c - a) * sz + (a - b - c + d) * sx * sz;
    }

    /** A number in 0..1 fixed by x, z alone. */
    static double hash(int x, int z) {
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
