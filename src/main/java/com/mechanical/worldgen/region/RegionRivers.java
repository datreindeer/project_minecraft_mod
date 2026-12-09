package com.mechanical.worldgen.region;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

/**
 * The river stretches near one region (docs/region-engine-plan.md section 3), from {@link RiverNetwork#near}: segments
 * between cell centres with their water levels and size, indexed in {@link #BUCKET}-block buckets. Carves the valley
 * into the region grid before erosion ({@link #valley}) and the channel at full resolution when the world asks for a
 * column ({@link #channel}); {@link #water} tells the water feature what to fill.
 */
final class RegionRivers {
    static final int BUCKET = 64;
    /** Furthest a river reaches sideways (its valley), in blocks. */
    static final double REACH = 200;

    /** Meanders: the query point is warped by up to MEANDER blocks, which bends the straight cell-to-cell stretches. */
    static final double MEANDER = 22;
    private final Simplex warp;
    private final List<double[]> segs = new ArrayList<>();

    RegionRivers(Simplex warp) {
        this.warp = warp;
    }
    private final Map<Long, int[]> buckets = new HashMap<>();

    /** One segment: x0 z0 x1 z1 level0 level1 count sink, its width from its count, meandering freely. */
    void add(double x0, double z0, double x1, double z1, int level0, int level1, int count, boolean sink) {
        add(x0, z0, x1, z1, level0, level1, count, sink, 0, 0, 1, 1);
    }

    /** A segment with its own width from end to end (0: from its count) and its meander's share from end to end (1: full). */
    void add(double x0, double z0, double x1, double z1, int level0, int level1, int count, boolean sink, double width0, double width1,
            double meander0, double meander1) {
        segs.add(new double[] {x0, z0, x1, z1, level0, level1, count, sink ? 1 : 0, width0, width1, meander0, meander1});
    }

    void index() {
        Map<Long, List<Integer>> tmp = new HashMap<>();
        for (int i = 0; i < segs.size(); i++) {
            double[] s = segs.get(i);
            double r = REACH + lakeRadius(s[6]);
            int bx0 = (int) Math.floor((Math.min(s[0], s[2]) - r) / BUCKET), bx1 = (int) Math.floor((Math.max(s[0], s[2]) + r) / BUCKET);
            int bz0 = (int) Math.floor((Math.min(s[1], s[3]) - r) / BUCKET), bz1 = (int) Math.floor((Math.max(s[1], s[3]) + r) / BUCKET);
            for (int bz = bz0; bz <= bz1; bz++)
                for (int bx = bx0; bx <= bx1; bx++)
                    tmp.computeIfAbsent(RiverNetwork.key(bx, bz), k -> new ArrayList<>()).add(i);
        }
        tmp.forEach((k, v) -> buckets.put(k, v.stream().mapToInt(Integer::intValue).toArray()));
    }

    static double width(double count) {
        return 3 + 2.2 * Math.sqrt(count);
    }

    static double depth(double count) {
        return 1.5 + 0.35 * Math.sqrt(count);
    }

    static double lakeRadius(double count) {
        return 14 + 5 * Math.sqrt(count);
    }

    /** The nearest river to a spot. */
    static final class Hit {
        double dist = Double.MAX_VALUE, width, depth;
        int level;
        boolean lake;
    }

    /** Fills {@code hit} with the nearest stretch within REACH (or leaves dist at MAX_VALUE); lakes count from their rim. */
    void nearest(double x, double z, Hit hit) {
        hit.dist = Double.MAX_VALUE;
        double ox = MEANDER * warp.fbm(x, z, 1 / 190.0, 2), oz = MEANDER * warp.fbm(x + 5000, z - 3000, 1 / 190.0, 2);
        int[] list = buckets.get(RiverNetwork.key((int) Math.floor((x + ox) / BUCKET), (int) Math.floor((z + oz) / BUCKET)));
        if (list == null) return;
        double rx = x, rz = z;
        for (int i : list) {
            double[] s = segs.get(i);
            double dx = s[2] - s[0], dz = s[3] - s[1];
            double len2 = dx * dx + dz * dz;
            double f = 1;
            if (s[10] != 1 || s[11] != 1) { // the Capital's reach: its bends die away towards a water gate
                double t0 = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((rx - s[0]) * dx + (rz - s[1]) * dz) / len2));
                f = s[10] + (s[11] - s[10]) * t0;
            }
            x = rx + f * ox;
            z = rz + f * oz;
            double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((x - s[0]) * dx + (z - s[1]) * dz) / len2));
            double w = s[8] > 0 ? s[8] + (s[9] - s[8]) * t : width(s[6]);
            double px = s[0] + t * dx - x, pz = s[1] + t * dz - z;
            double d = Math.sqrt(px * px + pz * pz);
            boolean lake = s[7] != 0;
            // how far down this stretch's fall the spot is: the level drops a block at a time along it, never in one jump
            double fall = t;
            if (lake) {
                // the lake sits on the sink cell; its rim wanders so it is no circle
                double lx = s[0] - x, lz = s[1] - z;
                double ld = Math.sqrt(lx * lx + lz * lz);
                double rim = lakeRadius(s[6]) * (0.75 + 0.25 * Math.sin(Math.atan2(lz, lx) * 3 + s[0] * 0.01));
                double inLake = ld - rim;
                double len = Math.sqrt(len2), flat = Math.min(rim, len / 2);
                fall = len == 0 ? 0 : Math.max(0, (t * len - flat) / (len - flat)); // the outflow stays level in the lake
                if (inLake < 0 || inLake < d - width(s[6]) / 2) {
                    if (inLake < hit.dist) {
                        hit.dist = inLake;
                        hit.level = (int) s[4];
                        hit.width = 0;
                        hit.depth = 2 + Math.sqrt(s[6]) * 0.5;
                        hit.lake = true;
                    }
                    continue;
                }
            }
            double edge = d - w / 2;
            if (edge < hit.dist) {
                hit.dist = edge;
                hit.level = (int) Math.round(s[4] + (s[5] - s[4]) * fall);
                hit.width = w;
                hit.depth = depth(s[6]);
                hit.lake = false;
            }
        }
    }

    /** Valley cut for the region grid, before erosion: a V from the water up, steeper in the mountains. */
    static double valley(double h, Hit hit, double mountain) {
        if (hit.dist == Double.MAX_VALUE) return h;
        double slope = 0.28 + 1.1 * mountain;
        return Math.min(h, hit.level + 1.5 + Math.max(0, hit.dist) * slope);
    }

    /** Channel and banks at full resolution: the bed below the water, banks from level + 1 easing into the land. */
    static double channel(double h, Hit hit) {
        if (hit.dist == Double.MAX_VALUE) return h;
        if (hit.dist < 0) {
            double inner = hit.lake ? Math.min(1, -hit.dist / 20) : Math.min(1, -hit.dist / (hit.width / 2));
            double bed = hit.level - hit.depth * (1 - (1 - inner) * (1 - inner));
            return Math.min(h, bed - 0.5);
        }
        if (hit.level <= WorldShape.SEA) return h; // the sea holds it: no banks out on the sea floor
        // the bank climbs from the water at most this steeply all the way up to the land (no cut-off, or a high valley
        // floor would end in a dirt cliff); only near the water is low ground raised to hold it
        double v = Math.min(h, hit.level + 1 + hit.dist * 0.9);
        return hit.dist < 4 + hit.width * 0.5 ? Math.max(hit.level + 1, v) : v;
    }

    /** Every lake's middle, or every stretch of river at least {@code minWidth} wide, as {x, z, water level}. */
    List<int[]> spots(boolean lakes, double minWidth) {
        List<int[]> out = new ArrayList<>();
        for (double[] s : segs) {
            if (lakes ? s[7] != 0 : s[7] == 0 && width(s[6]) >= minWidth)
                out.add(lakes ? new int[] {(int) s[0], (int) s[1], (int) s[4]}
                        : new int[] {(int) ((s[0] + s[2]) / 2), (int) ((s[1] + s[3]) / 2), (int) Math.round((s[4] + s[5]) / 2)});
        }
        return out;
    }

    boolean isEmpty() {
        return segs.isEmpty();
    }

    int size() {
        return segs.size();
    }
}
