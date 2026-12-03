package com.mechanical.worldgen.region;

import java.awt.image.BufferedImage;
import java.io.File;
import java.util.Locale;
import java.util.stream.IntStream;

import javax.imageio.ImageIO;

/**
 * Renders region-engine maps without Minecraft (docs/region-engine-plan.md phase 0): shaded relief with water, and
 * prints timing and height statistics.
 * Usage: java RegionPreview seed centerX centerZ blocksPerPixel sizePx out.png [layer: relief|mountain|climate]
 */
public final class RegionPreview {
    public static void main(String[] a) throws Exception {
        long seed = Long.parseLong(a[0]);
        int cx = Integer.parseInt(a[1]), cz = Integer.parseInt(a[2]), bpp = Integer.parseInt(a[3]), size = Integer.parseInt(a[4]);
        String layer = a.length > 6 ? a[6] : "relief";
        RegionEngine.cacheSize = 100000;

        // timing of one region alone first
        WorldShape shape = new WorldShape(seed);
        RiverNetwork net = new RiverNetwork(shape, seed);
        long t0 = System.nanoTime();
        new RegionMap(shape, net, seed, 7, 3);
        long t1 = System.nanoTime();
        new RegionMap(shape, net, seed, 8, 3);
        long t2 = System.nanoTime();
        System.out.printf(Locale.ROOT, "one region: %.0f ms (cold, river tiles too), %.0f ms (warm)%n", (t1 - t0) / 1e6, (t2 - t1) / 1e6);

        RegionEngine engine = RegionEngine.of(seed);
        boolean[] wet = new boolean[size * size];
        float[] h = new float[size * size], m = new float[size * size], t = new float[size * size], w = new float[size * size];
        int x0 = cx - size * bpp / 2, z0 = cz - size * bpp / 2;
        long s0 = System.nanoTime();
        IntStream.range(0, size).parallel().forEach(py -> {
            for (int px = 0; px < size; px++) {
                double x = x0 + px * bpp, z = z0 + py * bpp;
                int i = py * size + px;
                h[i] = engine.get(RegionEngine.Field.HEIGHT, x, z);
                m[i] = engine.get(RegionEngine.Field.MOUNTAIN, x, z);
                int[] wl = new int[2];
                wet[i] = engine.water((int) x, (int) z, wl);
                if (!layer.equals("relief")) {
                    t[i] = engine.get(RegionEngine.Field.TEMPERATURE, x, z);
                    w[i] = engine.get(RegionEngine.Field.HUMIDITY, x, z);
                }
            }
        });
        System.out.printf(Locale.ROOT, "map %d x %d blocks: %.1f s%n", size * bpp, size * bpp, (System.nanoTime() - s0) / 1e9);

        long land = 0, over150 = 0, over200 = 0, over250 = 0;
        float max = -1e9f;
        for (float v : h) {
            if (v > WorldShape.SEA) land++;
            if (v > 150) over150++;
            if (v > 200) over200++;
            if (v > 250) over250++;
            max = Math.max(max, v);
        }
        double n = h.length;
        System.out.printf(Locale.ROOT, "land %.1f %%, over y150 %.2f %%, over y200 %.2f %%, over y250 %.3f %%, highest %.0f%n",
                100 * land / n, 100 * over150 / n, 100 * over200 / n, 100 * over250 / n, max);

        BufferedImage img = new BufferedImage(size, size, BufferedImage.TYPE_INT_RGB);
        for (int py = 0; py < size; py++) {
            for (int px = 0; px < size; px++) {
                int i = py * size + px;
                float v = h[i];
                int rgb;
                if (layer.equals("climate")) {
                    rgb = climate(t[i], w[i], v);
                } else {
                    double hx = h[py * size + Math.min(size - 1, px + 1)] - h[py * size + Math.max(0, px - 1)];
                    double hz = h[Math.min(size - 1, py + 1) * size + px] - h[Math.max(0, py - 1) * size + px];
                    double scale = 1.0 / (2 * bpp);
                    double nx = -hx * scale, nz = -hz * scale;
                    double len = Math.sqrt(nx * nx + nz * nz + 1);
                    double light = Math.max(0, (nx * -0.6 + nz * -0.6 + 0.55) / len) * 1.25;
                    rgb = colour(v, light);
                    if (wet[i]) rgb = rgb(40, 120, 220, 0.8 + 0.2 * light);
                    if (layer.equals("mountain") && m[i] > 0.02) rgb = mixRgb(rgb, 0xFF2020, Math.min(1, m[i]) * 0.6);
                }
                img.setRGB(px, py, rgb);
            }
        }
        if (System.getProperty("grid") != null)
            for (int py = 0; py < size; py++) for (int px = 0; px < size; px++) {
                if (Math.floorMod(x0 + px * bpp, RegionMap.SIZE) < bpp || Math.floorMod(z0 + py * bpp, RegionMap.SIZE) < bpp)
                    img.setRGB(px, py, 0xFF0000);
            }
        // spawn marker
        int sx = (0 - x0) / bpp, sz = (0 - z0) / bpp;
        for (int d = -4; d <= 4; d++) {
            set(img, sx + d, sz, 0xFF00FF);
            set(img, sx, sz + d, 0xFF00FF);
        }
        ImageIO.write(img, "png", new File(a[5]));
    }

    private static void set(BufferedImage img, int x, int y, int rgb) {
        if (x >= 0 && y >= 0 && x < img.getWidth() && y < img.getHeight()) img.setRGB(x, y, rgb);
    }

    private static int colour(float h, double light) {
        if (h <= WorldShape.SEA) {
            double d = Math.min(1, (WorldShape.SEA - h) / 40);
            return rgb(40 - 20 * d, 110 - 60 * d, 190 - 80 * d, 0.85 + 0.15 * light);
        }
        double[][] stops = {{63, 205, 195, 140}, {66, 96, 150, 70}, {90, 120, 165, 80}, {120, 165, 160, 95},
                {160, 150, 125, 90}, {200, 125, 110, 100}, {240, 160, 155, 150}, {275, 245, 245, 250}, {400, 255, 255, 255}};
        for (int k = 1; k < stops.length; k++) {
            if (h <= stops[k][0]) {
                double f = (h - stops[k - 1][0]) / (stops[k][0] - stops[k - 1][0]);
                return rgb(lerp(stops[k - 1][1], stops[k][1], f), lerp(stops[k - 1][2], stops[k][2], f),
                        lerp(stops[k - 1][3], stops[k][3], f), light);
            }
        }
        return 0xFFFFFF;
    }

    private static int climate(float t, float w, float h) {
        if (h <= WorldShape.SEA) return 0x20407A;
        double tt = Math.max(0, Math.min(1, (t + 1) / 2)), ww = Math.max(0, Math.min(1, (w + 1) / 2));
        return rgb(60 + 190 * tt, 60 + 150 * ww, 220 - 180 * tt, 1);
    }

    private static double lerp(double a, double b, double f) {
        return a + (b - a) * f;
    }

    private static int rgb(double r, double g, double b, double light) {
        int ri = (int) Math.max(0, Math.min(255, r * light)), gi = (int) Math.max(0, Math.min(255, g * light)),
                bi = (int) Math.max(0, Math.min(255, b * light));
        return ri << 16 | gi << 8 | bi;
    }

    private static int mixRgb(int a, int b, double f) {
        int r = (int) lerp(a >> 16 & 255, b >> 16 & 255, f), g = (int) lerp(a >> 8 & 255, b >> 8 & 255, f),
                bl = (int) lerp(a & 255, b & 255, f);
        return r << 16 | g << 8 | bl;
    }
}
