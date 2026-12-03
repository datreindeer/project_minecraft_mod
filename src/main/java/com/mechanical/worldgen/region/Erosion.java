package com.mechanical.worldgen.region;

/**
 * Hydraulic erosion with droplets on a height grid (after Hans Beyer's "Implementation of a method for hydraulic erosion"
 * and Sebastian Lague's version, with the speed sign fixed): each droplet runs downhill, picks up ground where it runs
 * fast and drops it where it slows, so mountains get gullies and sharp ridges and the lowland gets soft sediment fans.
 * Heights are in cell units (blocks / cell size), so slopes mean what they look like.
 */
final class Erosion {
    static double inertia = 0.05, capacity = 4.0, minCapacity = 0.01, deposition = 0.3, erosion = 0.3,
            evaporation = 0.02, gravity = 6.0;
    static int maxLife = 32, radius = 3;

    private static final int[] BRUSH_DX, BRUSH_DY;
    private static final double[] BRUSH_W;
    static {
        int r = radius, n = 0;
        int[] dx = new int[(2 * r + 1) * (2 * r + 1)], dy = new int[dx.length];
        double[] w = new double[dx.length];
        double sum = 0;
        for (int y = -r; y <= r; y++) for (int x = -r; x <= r; x++) {
            double d = Math.sqrt(x * x + y * y);
            if (d > r) continue;
            dx[n] = x;
            dy[n] = y;
            w[n] = 1 - d / r;
            sum += w[n++];
        }
        BRUSH_DX = java.util.Arrays.copyOf(dx, n);
        BRUSH_DY = java.util.Arrays.copyOf(dy, n);
        BRUSH_W = java.util.Arrays.copyOf(w, n);
        for (int i = 0; i < n; i++) BRUSH_W[i] /= sum;
    }

    /** Erodes {@code h} (size w x w, row-major) in place with {@code drops} droplets from {@code seed}. */
    static void run(float[] h, int w, int drops, long seed) {
        long s = seed;
        int lim = w - 2 - radius;
        for (int d = 0; d < drops; d++) {
            s = Simplex.mix(s + 0x9E3779B97F4A7C15L);
            double px = radius + 1 + (s >>> 40) / (double) (1L << 24) * (lim - radius - 1);
            double py = radius + 1 + ((s >>> 16) & 0xFFFFFF) / (double) (1L << 24) * (lim - radius - 1);
            double dirX = 0, dirY = 0, speed = 1, water = 1, sediment = 0;
            for (int life = 0; life < maxLife; life++) {
                int nx = (int) px, ny = (int) py;
                double ox = px - nx, oy = py - ny;
                int i = ny * w + nx;
                double hNW = h[i], hNE = h[i + 1], hSW = h[i + w], hSE = h[i + w + 1];
                double gx = (hNE - hNW) * (1 - oy) + (hSE - hSW) * oy;
                double gy = (hSW - hNW) * (1 - ox) + (hSE - hNE) * ox;
                double height = hNW * (1 - ox) * (1 - oy) + hNE * ox * (1 - oy) + hSW * (1 - ox) * oy + hSE * ox * oy;

                dirX = dirX * inertia - gx * (1 - inertia);
                dirY = dirY * inertia - gy * (1 - inertia);
                double len = Math.sqrt(dirX * dirX + dirY * dirY);
                if (len < 1e-9) break;
                dirX /= len;
                dirY /= len;
                px += dirX;
                py += dirY;
                if (px < radius + 1 || py < radius + 1 || px >= lim || py >= lim) break;

                double newHeight = sample(h, w, px, py);
                double dh = newHeight - height;
                double cap = Math.max(-dh * speed * water * capacity, minCapacity);
                if (sediment > cap || dh > 0) {
                    double amount = dh > 0 ? Math.min(dh, sediment) : (sediment - cap) * deposition;
                    sediment -= amount;
                    h[i] += amount * (1 - ox) * (1 - oy);
                    h[i + 1] += amount * ox * (1 - oy);
                    h[i + w] += amount * (1 - ox) * oy;
                    h[i + w + 1] += amount * ox * oy;
                } else {
                    double amount = Math.min((cap - sediment) * erosion, -dh);
                    for (int b = 0; b < BRUSH_W.length; b++) {
                        int j = (ny + BRUSH_DY[b]) * w + nx + BRUSH_DX[b];
                        double take = amount * BRUSH_W[b];
                        h[j] -= take;
                        sediment += take;
                    }
                }
                speed = Math.sqrt(Math.max(0, speed * speed - dh * gravity));
                water *= 1 - evaporation;
            }
        }
    }

    private static double sample(float[] h, int w, double x, double y) {
        int nx = (int) x, ny = (int) y;
        double ox = x - nx, oy = y - ny;
        int i = ny * w + nx;
        return h[i] * (1 - ox) * (1 - oy) + h[i + 1] * ox * (1 - oy) + h[i + w] * (1 - ox) * oy + h[i + w + 1] * ox * oy;
    }
}
