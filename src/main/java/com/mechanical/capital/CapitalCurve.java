package com.mechanical.capital;

/**
 * The Arena's curve stones' rule (docs/capital-plan.md, "Arena: bygget"), number for number as scripts/arena_curve.py
 * (which draws their models): a block cut by an upright plane. State: facing (quarter turn: north 0 .. west 3), angle
 * (0..15) and fill (1..15). In plan coordinates (x east, z south) the plane's outward normal (out of the stone) points at
 * theta = facing * 90 + (angle + 0.5) * 90 / 16 degrees (0 east, 90 south); the stone is every point p of the cell with
 * n . (p - centre) <= s + push(y), s = smin + (smax - smin) * fill / 16. The profiled stone pushes its face out by
 * height (a band, a cornice, a plinth); the bench is a band of oak BENCH_W deep from s outward, BENCH_H high.
 */
final class CapitalCurve {
    static final int ANGLES = 16, FILLS = 16;
    /** Profiles of the dressed stone: rows (from, to, push out) in blocks, bottom up: 0 plain, 1 band, 2 cornice, 3 plinth. */
    static final double[][][] PROFILES = {
            {{0, 1, 0}},
            {{0, 4 / 16.0, 0}, {4 / 16.0, 6 / 16.0, 2 / 16.0}, {6 / 16.0, 13 / 16.0, 5 / 16.0}, {13 / 16.0, 1, 3 / 16.0}},
            {{0, 4 / 16.0, 1 / 16.0}, {4 / 16.0, 8 / 16.0, 3 / 16.0}, {8 / 16.0, 12 / 16.0, 6 / 16.0}, {12 / 16.0, 1, 9 / 16.0}},
            {{0, 6 / 16.0, 4 / 16.0}, {6 / 16.0, 9 / 16.0, 2 / 16.0}, {9 / 16.0, 1, 0}}};
    static final double BENCH_W = 10 / 16.0, BENCH_H = 7 / 16.0;
    static final int PLAIN = 0, BAND = 1, CORNICE = 2, PLINTH = 3;

    private CapitalCurve() {}

    static double theta(int angle) {
        return (angle + 0.5) * (Math.PI / 2) / ANGLES;
    }

    static double half(int angle) {
        double t = theta(angle);
        return (Math.abs(Math.cos(t)) + Math.abs(Math.sin(t))) / 2;
    }

    /** {smin, smax}: the plane's offsets a fill runs between. */
    static double[] range(int angle, int profile, boolean bench) {
        double h = half(angle);
        if (bench) return new double[] {-h, h + BENCH_W}; // the band [s - W, s] meets the cell for s in (-h, h + W)
        double lo = Double.MAX_VALUE, hi = -Double.MAX_VALUE;
        for (double[] r : PROFILES[profile]) {
            lo = Math.min(lo, r[2]);
            hi = Math.max(hi, r[2]);
        }
        return new double[] {-h - hi, h - lo};
    }

    static double offset(int angle, int fill, int profile, boolean bench) {
        double[] r = range(angle, profile, bench);
        return r[0] + (r[1] - r[0]) * fill / FILLS;
    }

    /** {facing, angle, fill} for a plane with outward normal at th (radians, plan coordinates) s from the cell's centre; fill 0: no stone, FILLS: all of it. */
    static int[] quantize(double th, double s, int profile, boolean bench) {
        double t = th % (2 * Math.PI);
        if (t < 0) t += 2 * Math.PI;
        int q = (int) Math.floor(t / (Math.PI / 2)) % 4;
        int a = Math.min(ANGLES - 1, (int) ((t - q * Math.PI / 2) / (Math.PI / 2) * ANGLES));
        double[] r = range(a, profile, bench);
        int f = (int) Math.round((s - r[0]) / (r[1] - r[0]) * FILLS);
        return new int[] {q, a, Math.max(0, Math.min(FILLS, f))};
    }

    /** Whether the north-facing state's stone holds the point (x, y, z), blocks within its cell. */
    static boolean solid(int angle, int fill, int profile, boolean bench, double x, double y, double z) {
        double t = theta(angle), d = Math.cos(t) * (x - 0.5) + Math.sin(t) * (z - 0.5), s = offset(angle, fill, profile, bench);
        if (bench) return d <= s && d >= s - BENCH_W && y < BENCH_H;
        double push = 0;
        for (double[] r : PROFILES[profile]) if (y >= r[0] && y < r[1]) push = r[2];
        return d <= s + push;
    }
}
