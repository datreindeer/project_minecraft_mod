package com.mechanical.worldgen.region;

/**
 * Seeded 2D simplex noise (Gustavson's formulation), roughly in [-1, 1]. Pure Java, so the region engine runs without
 * Minecraft (RegionPreview renders maps from the command line).
 */
final class Simplex {
    private static final double F2 = 0.5 * (Math.sqrt(3.0) - 1.0), G2 = (3.0 - Math.sqrt(3.0)) / 6.0;
    private static final double[] GX = new double[16], GY = new double[16];
    static {
        for (int i = 0; i < 16; i++) {
            double a = (i + 0.5) * Math.PI * 2 / 16;
            GX[i] = Math.cos(a);
            GY[i] = Math.sin(a);
        }
    }

    private final short[] perm = new short[512];

    Simplex(long seed) {
        short[] p = new short[256];
        for (short i = 0; i < 256; i++) p[i] = i;
        long s = seed;
        for (int i = 255; i > 0; i--) {
            s = mix(s + 0x9E3779B97F4A7C15L);
            int j = (int) Long.remainderUnsigned(s, i + 1);
            short t = p[i];
            p[i] = p[j];
            p[j] = t;
        }
        for (int i = 0; i < 512; i++) perm[i] = p[i & 255];
    }

    /** SplitMix64 finaliser: a good 64-bit hash, used for every seed derived in the engine. */
    static long mix(long z) {
        z = (z ^ (z >>> 30)) * 0xBF58476D1CE4E5B9L;
        z = (z ^ (z >>> 27)) * 0x94D049BB133111EBL;
        return z ^ (z >>> 31);
    }

    double get(double x, double y) {
        double s = (x + y) * F2;
        int i = floor(x + s), j = floor(y + s);
        double t = (i + j) * G2;
        double x0 = x - (i - t), y0 = y - (j - t);
        int i1 = x0 > y0 ? 1 : 0, j1 = 1 - i1;
        double x1 = x0 - i1 + G2, y1 = y0 - j1 + G2;
        double x2 = x0 - 1.0 + 2.0 * G2, y2 = y0 - 1.0 + 2.0 * G2;
        int ii = i & 255, jj = j & 255;
        return 70.0 * (corner(perm[ii + perm[jj]], x0, y0) + corner(perm[ii + i1 + perm[jj + j1]], x1, y1)
                + corner(perm[ii + 1 + perm[jj + 1]], x2, y2));
    }

    private static double corner(int h, double x, double y) {
        double t = 0.5 - x * x - y * y;
        if (t < 0) return 0;
        t *= t;
        h &= 15;
        return t * t * (GX[h] * x + GY[h] * y);
    }

    private static int floor(double v) {
        int i = (int) v;
        return v < i ? i - 1 : i;
    }

    /** Fractal sum, normalised so the result stays in about [-1, 1] whatever the octave count. */
    double fbm(double x, double y, double freq, int octaves) {
        double sum = 0, amp = 1, norm = 0;
        for (int o = 0; o < octaves; o++) {
            sum += amp * get(x * freq + o * 31.7, y * freq - o * 17.3);
            norm += amp;
            amp *= 0.5;
            freq *= 2.0;
        }
        return sum / norm;
    }

    /** Ridged multifractal in [0, 1]: sharp crests where the noise crosses zero, each octave weighted by the last. */
    double ridged(double x, double y, double freq, int octaves) {
        double sum = 0, amp = 1, norm = 0, weight = 1;
        for (int o = 0; o < octaves; o++) {
            double r = 1.0 - Math.abs(get(x * freq + o * 13.1, y * freq + o * 47.9));
            r *= r * weight;
            weight = Math.min(1.0, r * 2.0);
            sum += amp * r;
            norm += amp;
            amp *= 0.5;
            freq *= 2.0;
        }
        return sum / norm;
    }
}
