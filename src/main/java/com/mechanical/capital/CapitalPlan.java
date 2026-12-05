package com.mechanical.capital;

import java.awt.image.BufferedImage;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.io.Reader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

import javax.imageio.ImageIO;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;

/**
 * The Capital's approved plan (docs/capital-plan.md, drawing 2), written by scripts/gen_capital_map.py: the same city in
 * every world. Blocks from the city's middle, x east, z south. Per block: the ground level over the river, the kind of
 * ground (street, water, building...) and the district.
 */
public final class CapitalPlan {
    public static final String JSON = "/data/mechanical/capital/plan.json", PNG = "/data/mechanical/capital/plan.png";
    /** The script's order for overlapping districts, first wins: a plot takes the first district any of its blocks lies in. */
    private static final List<String> FIRST = List.of("castle", "magic", "noble", "scholar", "craft", "east", "harbour", "slum", "common", "outside");
    public static final CapitalPlan PLAN = load();

    public record Gate(String name, int x, int z, int at) {}

    public record Landmark(int n, String name, int x, int z) {}

    /** Where the plan's river crosses a water gate's curtain: its middle on the wall line, the way out, its half width. */
    public record WaterGate(double x, double z, double nx, double nz, int half) {}

    /** The wall's corners in order (rising angle from +x towards +z). */
    public final List<int[]> wall = new ArrayList<>();
    public final List<Gate> gates = new ArrayList<>();
    /** Wall curtains (corner index pairs) the river passes through. */
    public final List<int[]> waterGates = new ArrayList<>();
    /** The river's line through each of them, in the same order. */
    public final List<WaterGate> waterGateLines = new ArrayList<>();
    public final List<Landmark> landmarks = new ArrayList<>();
    public final List<String> kinds = new ArrayList<>(), districts = new ArrayList<>();
    final int x0, z0, width, height;
    private final int[] rgb;
    /** Per block from (x0, z0): the district of the plot (a connected stretch of building ground) it lies on, -1 off plots. */
    private final byte[] plotDistrict;

    private CapitalPlan(JsonObject j, BufferedImage img) {
        x0 = j.get("x0").getAsInt();
        z0 = j.get("z0").getAsInt();
        width = j.get("width").getAsInt();
        height = j.get("height").getAsInt();
        if (img.getWidth() != width || img.getHeight() != height) throw new IllegalStateException("plan.png is not " + width + "x" + height);
        rgb = img.getRGB(0, 0, width, height, null, 0, width);
        for (JsonElement e : j.getAsJsonArray("wall")) wall.add(new int[] {e.getAsJsonArray().get(0).getAsInt(), e.getAsJsonArray().get(1).getAsInt()});
        for (JsonElement e : j.getAsJsonArray("gates")) {
            JsonObject g = e.getAsJsonObject();
            gates.add(new Gate(g.get("name").getAsString(), g.get("x").getAsInt(), g.get("z").getAsInt(), g.get("at").getAsInt()));
        }
        for (JsonElement e : j.getAsJsonArray("water_gates")) waterGates.add(new int[] {e.getAsJsonArray().get(0).getAsInt(), e.getAsJsonArray().get(1).getAsInt()});
        for (JsonElement e : j.getAsJsonArray("landmarks")) {
            JsonObject l = e.getAsJsonObject();
            landmarks.add(new Landmark(l.get("n").getAsInt(), l.get("name").getAsString(), l.get("x").getAsInt(), l.get("z").getAsInt()));
        }
        j.getAsJsonArray("kinds").forEach(e -> kinds.add(e.getAsString()));
        j.getAsJsonArray("districts").forEach(e -> districts.add(e.getAsString()));
        plotDistrict = plots();
        List<Integer> wet = List.of(kinds.indexOf("water"), kinds.indexOf("pier"), kinds.indexOf("bridge"));
        for (int[] wg : waterGates) {
            int[] a = wall.get(wg[0]), b = wall.get(wg[1]);
            double l = Math.hypot(b[0] - a[0], b[1] - a[1]), ux = (b[0] - a[0]) / l, uz = (b[1] - a[1]) / l, nx = uz, nz = -ux;
            if (nx * (a[0] + b[0]) + nz * (a[1] + b[1]) < 0) {
                nx = -nx;
                nz = -nz;
            }
            // read a few blocks in, where the drawing's river is whole
            double t0 = Double.MAX_VALUE, t1 = -Double.MAX_VALUE;
            for (double t = 0; t <= l; t += 0.5)
                if (wet.contains(kind((int) Math.round(a[0] + ux * t - nx * 3), (int) Math.round(a[1] + uz * t - nz * 3)))) {
                    t0 = Math.min(t0, t);
                    t1 = Math.max(t1, t);
                }
            if (t1 < t0) throw new IllegalStateException("plan.png has no river at water gate " + wg[0] + "-" + wg[1]);
            double tc = (t0 + t1) / 2;
            waterGateLines.add(new WaterGate(a[0] + ux * tc, a[1] + uz * tc, nx, nz, (int) Math.round((t1 - t0) / 2)));
        }
    }

    /** Labels each plot by flood fill and gives all its blocks its first district (see {@link #FIRST}). */
    private byte[] plots() {
        int n = width * height, building = kinds.indexOf("building");
        byte[] out = new byte[n];
        java.util.Arrays.fill(out, (byte) -1);
        boolean[] seen = new boolean[n];
        int[] queue = new int[n];
        for (int s = 0; s < n; s++) {
            if (seen[s] || (rgb[s] >> 8 & 0xff) != building) continue;
            int head = 0, tail = 0, best = Integer.MAX_VALUE;
            queue[tail++] = s;
            seen[s] = true;
            while (head < tail) {
                int k = queue[head++], x = k % width;
                best = Math.min(best, FIRST.indexOf(districts.get(rgb[k] & 0xff)));
                for (int m : new int[] {x > 0 ? k - 1 : -1, x < width - 1 ? k + 1 : -1, k - width, k + width})
                    if (m >= 0 && m < n && !seen[m] && (rgb[m] >> 8 & 0xff) == building) {
                        seen[m] = true;
                        queue[tail++] = m;
                    }
            }
            byte d = (byte) districts.indexOf(FIRST.get(best));
            for (int t = 0; t < tail; t++) out[queue[t]] = d;
        }
        return out;
    }

    /** The district of the plot at (x, z) (see {@link #plotDistrict}), -1 off plots. */
    public int plotDistrict(int x, int z) {
        int px = x - x0, pz = z - z0;
        return px < 0 || pz < 0 || px >= width || pz >= height ? -1 : plotDistrict[pz * width + px];
    }

    /** Whether (x, z) is on a plot's 1-block border ring: on a plot with a side neighbour off it. */
    public boolean plotBorder(int x, int z) {
        return plotDistrict(x, z) >= 0 && (plotDistrict(x + 1, z) < 0 || plotDistrict(x - 1, z) < 0 || plotDistrict(x, z + 1) < 0 || plotDistrict(x, z - 1) < 0);
    }

    private static CapitalPlan load() {
        try (InputStream png = Objects.requireNonNull(CapitalPlan.class.getResourceAsStream(PNG), PNG);
             Reader json = new InputStreamReader(Objects.requireNonNull(CapitalPlan.class.getResourceAsStream(JSON), JSON), StandardCharsets.UTF_8)) {
            return new CapitalPlan(JsonParser.parseReader(json).getAsJsonObject(), ImageIO.read(png));
        } catch (Exception e) {
            throw new IllegalStateException("could not read the Capital's plan", e);
        }
    }

    private int at(int x, int z, int shift) {
        int px = x - x0, pz = z - z0;
        if (px < 0 || pz < 0 || px >= width || pz >= height) return shift == 16 ? 255 : 0;
        return rgb[pz * width + px] >> shift & 0xff;
    }

    /** Ground level in blocks over the river at (x, z), or -1 outside the wall. */
    public int level(int x, int z) {
        int v = at(x, z, 16);
        return v == 255 ? -1 : v;
    }

    /** The kind of ground at (x, z): an index into {@link #kinds}, 0 outside. */
    public int kind(int x, int z) {
        return at(x, z, 8);
    }

    public String kindName(int x, int z) {
        return kinds.get(kind(x, z));
    }

    /** The district at (x, z): an index into {@link #districts}, 0 outside. */
    public int district(int x, int z) {
        return at(x, z, 0);
    }

    public String districtName(int x, int z) {
        return districts.get(district(x, z));
    }

    /** How far out from the middle the wall line runs at angle a (radians, from +x towards +z). */
    public double radiusAt(double a) {
        double dx = Math.cos(a), dz = Math.sin(a), best = 0;
        for (int i = 0; i < wall.size(); i++) {
            int[] p = wall.get(i), q = wall.get((i + 1) % wall.size());
            double ex = q[0] - p[0], ez = q[1] - p[1], den = dx * ez - dz * ex;
            if (Math.abs(den) < 1e-9) continue;
            double t = (p[0] * ez - p[1] * ex) / den, s = (p[0] * dz - p[1] * dx) / den; // ray length, share along the edge
            if (t > 0 && s >= 0 && s <= 1) best = Math.max(best, t);
        }
        return best;
    }
}
