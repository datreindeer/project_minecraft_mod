package com.mechanical.worldgen.region;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

/**
 * The river network of one world (docs/region-engine-plan.md section 3). Water runs on a global grid of {@link #CELL}
 * -block cells over the smooth drainage height ({@link WorldShape#drainHeight}): each cell drains to its lowest
 * neighbour, or over a low pass out of a sink (a lake). That rule is local, so the network is seamless and paths that
 * meet merge by themselves. Sources sit on a jittered grid in wet, raised land; each is traced downhill for at most
 * {@link #MAX_STEPS} cells. A cell's river size is the number of sources whose paths pass it; its water level is the
 * lowest ground passed since the source (never rising downstream, in whole blocks), so rivers are flat stretches with
 * rapids and falls, and bumps on the way are cut through as gorges rather than damming the water up.
 */
final class RiverNetwork {
    static final int CELL = 64, TILE = 128, MAX_STEPS = 400, SOURCE_STEP = 6;
    /** How far below the ground the water sits (blocks). */
    static final double BANK = 2.0;
    /** A sink drains over the lowest lower cell within this many cells (the pass out of a lake). */
    static final int PASS = 4;
    static final int SEA_CELL = Integer.MIN_VALUE;

    private final WorldShape shape;
    private final long seed;
    private final Simplex meander;
    private final Map<Long, float[]> heightTiles = new ConcurrentHashMap<>();
    private final Map<Long, long[][]> pathTiles = new ConcurrentHashMap<>();
    private final Map<Long, Integer> groundLevels = new ConcurrentHashMap<>();

    RiverNetwork(WorldShape shape, long seed) {
        this.shape = shape;
        this.seed = seed;
        this.meander = new Simplex(Simplex.mix(seed + 101));
    }

    static long key(int x, int z) {
        return ((long) x << 32) ^ (z & 0xFFFFFFFFL);
    }

    static int kx(long k) {
        return (int) (k >> 32);
    }

    static int kz(long k) {
        return (int) k;
    }

    /** Smooth drainage height of a cell (blocks), from a cached tile of them. */
    float height(int cx, int cz) {
        int tx = Math.floorDiv(cx, TILE), tz = Math.floorDiv(cz, TILE);
        float[] t = heightTiles.computeIfAbsent(key(tx, tz), k -> {
            float[] a = new float[TILE * TILE];
            for (int z = 0; z < TILE; z++)
                for (int x = 0; x < TILE; x++)
                    a[z * TILE + x] = (float) shape.drainHeight(centreX(tx * TILE + x, tz * TILE + z), centreZ(tx * TILE + x, tz * TILE + z));
            return a;
        });
        if (heightTiles.size() > 600) heightTiles.clear(); // shortcut: crude cap, recomputed on demand; upgrade to LRU if it ever thrashes
        return t[(cz - tz * TILE) * TILE + cx - tx * TILE];
    }

    /** Cell centre, jittered by up to a quarter cell so rivers don't run along grid lines. */
    double centreX(int cx, int cz) {
        return cx * CELL + CELL / 2.0 + (hash(cx, cz, 1) - 0.5) * CELL * 0.5;
    }

    double centreZ(int cx, int cz) {
        return cz * CELL + CELL / 2.0 + (hash(cx, cz, 2) - 0.5) * CELL * 0.5;
    }

    private double hash(int x, int z, int salt) {
        return (Simplex.mix(seed ^ key(x, z) * 0x9E3779B97F4A7C15L + salt) >>> 11) / (double) (1L << 53);
    }

    /** Where a cell drains: the steepest lower neighbour, else the lowest lower cell within PASS (out of a lake),
     *  {@link #SEA_CELL} packed if it is sea, or the cell itself if it is a closed sink. */
    long down(int cx, int cz) {
        float h = height(cx, cz);
        if (h <= WorldShape.SEA) return key(SEA_CELL, SEA_CELL);
        long best = key(cx, cz);
        double bestSlope = 0;
        for (int dz = -1; dz <= 1; dz++)
            for (int dx = -1; dx <= 1; dx++) {
                if (dx == 0 && dz == 0) continue;
                double slope = (h - height(cx + dx, cz + dz)) / (dx != 0 && dz != 0 ? 1.4142 : 1.0);
                if (slope > bestSlope) {
                    bestSlope = slope;
                    best = key(cx + dx, cz + dz);
                }
            }
        if (bestSlope > 0) return best;
        float lowest = h;
        for (int dz = -PASS; dz <= PASS; dz++)
            for (int dx = -PASS; dx <= PASS; dx++) {
                float o = height(cx + dx, cz + dz);
                if (o < lowest) {
                    lowest = o;
                    best = key(cx + dx, cz + dz);
                }
            }
        return best;
    }

    /** The source paths starting in a tile of SOURCE grid: each a list of cells, ending at the sea, a closed sink or MAX_STEPS. */
    long[][] paths(int tx, int tz) {
        return pathTiles.computeIfAbsent(key(tx, tz), k -> {
            List<long[]> out = new ArrayList<>();
            int span = TILE / SOURCE_STEP;
            for (int sz = 0; sz < span; sz++)
                for (int sx = 0; sx < span; sx++) {
                    int cx = tx * TILE + sx * SOURCE_STEP + (int) (hash(sx + tx * span, sz + tz * span, 3) * SOURCE_STEP);
                    int cz = tz * TILE + sz * SOURCE_STEP + (int) (hash(sx + tx * span, sz + tz * span, 4) * SOURCE_STEP);
                    float h = height(cx, cz);
                    if (h < 72) continue;
                    double wet = shape.humidityAt(centreX(cx, cz), centreZ(cx, cz));
                    if (hash(cx, cz, 5) > 0.35 + 0.5 * WorldShape.smooth(-0.6, 0.3, wet)) continue;
                    out.add(trace(cx, cz));
                }
            return out.toArray(new long[0][]);
        });
    }

    private long[][] pathsCapped(int tx, int tz) {
        if (pathTiles.size() > 400) pathTiles.clear(); // shortcut: crude cap, recomputed on demand; upgrade to LRU if it ever thrashes
        return paths(tx, tz);
    }

    private long[] trace(int cx, int cz) {
        long[] p = new long[MAX_STEPS];
        int n = 0;
        long c = key(cx, cz);
        java.util.HashSet<Long> seen = new java.util.HashSet<>();
        while (n < MAX_STEPS && seen.add(c)) {
            p[n++] = c;
            long d = down(kx(c), kz(c));
            if (d == c || kx(d) == SEA_CELL) break;
            c = d;
        }
        return java.util.Arrays.copyOf(p, n);
    }

    /** All river cells near a block rectangle: their size (source count), level and downstream cell. */
    RegionRivers near(int minX, int minZ, int maxX, int maxZ, int margin) {
        int reach = MAX_STEPS * CELL + margin;
        int t0x = Math.floorDiv(minX - reach, TILE * CELL), t1x = Math.floorDiv(maxX + reach, TILE * CELL);
        int t0z = Math.floorDiv(minZ - reach, TILE * CELL), t1z = Math.floorDiv(maxZ + reach, TILE * CELL);
        int c0x = Math.floorDiv(minX - margin, CELL) - 1, c1x = Math.floorDiv(maxX + margin, CELL) + 1;
        int c0z = Math.floorDiv(minZ - margin, CELL) - 1, c1z = Math.floorDiv(maxZ + margin, CELL) + 1;
        Map<Long, Integer> count = new HashMap<>();
        // water level: the lowest ground the river has passed since its source (never rising downstream; the valley
        // cut digs through bumps below it), the lowest over every path through a cell
        Map<Long, Integer> levels = new HashMap<>();
        for (int tz = t0z; tz <= t1z; tz++)
            for (int tx = t0x; tx <= t1x; tx++)
                for (long[] path : pathsCapped(tx, tz)) {
                    int last = -1;
                    for (int i = 0; i < path.length; i++) {
                        int x = kx(path[i]), z = kz(path[i]);
                        // the step into the box counts too, so segments crossing its edge are kept
                        boolean in = x >= c0x && x <= c1x && z >= c0z && z <= c1z;
                        boolean nextIn = i + 1 < path.length && kx(path[i + 1]) >= c0x && kx(path[i + 1]) <= c1x
                                && kz(path[i + 1]) >= c0z && kz(path[i + 1]) <= c1z;
                        if (in || nextIn) {
                            count.merge(path[i], 1, Integer::sum);
                            last = i;
                        }
                    }
                    int run = Integer.MAX_VALUE;
                    for (int i = 0; i <= Math.min(last + 1, path.length - 1) && last >= 0; i++) {
                        run = Math.min(run, groundLevel(path[i]));
                        levels.merge(path[i], run, Math::min);
                    }
                }
        RegionRivers r = new RegionRivers(meander);
        for (Map.Entry<Long, Integer> e : count.entrySet()) {
            long c = e.getKey();
            long d = down(kx(c), kz(c));
            int lc = levels.get(c);
            boolean sea = kx(d) == SEA_CELL;
            double x1, z1;
            int ld;
            if (sea || d == c) {
                // the last stretch: into the sea, or the middle of a closed lake
                x1 = centreX(kx(c), kz(c));
                z1 = centreZ(kx(c), kz(c));
                ld = lc;
                if (sea) {
                    // carry on one cell out to sea so the mouth opens into it
                    long out = seaward(kx(c), kz(c));
                    x1 = centreX(kx(out), kz(out));
                    z1 = centreZ(kx(out), kz(out));
                    ld = WorldShape.SEA;
                }
            } else {
                x1 = centreX(kx(d), kz(d));
                z1 = centreZ(kx(d), kz(d));
                // a pass out of a lake, or a cell past the box's paths: never above this one
                ld = Math.min(lc, levels.getOrDefault(d, lc));
            }
            boolean sink = d == c || Math.abs(kx(d) - kx(c)) > 1 || Math.abs(kz(d) - kz(c)) > 1;
            r.add(centreX(kx(c), kz(c)), centreZ(kx(c), kz(c)), x1, z1, lc, ld, e.getValue(), sink);
        }
        r.index();
        return r;
    }

    private long seaward(int cx, int cz) {
        long best = key(cx, cz);
        float lowest = Float.MAX_VALUE;
        for (int dz = -1; dz <= 1; dz++)
            for (int dx = -1; dx <= 1; dx++) {
                float h = height(cx + dx, cz + dz);
                if ((dx != 0 || dz != 0) && h < lowest) {
                    lowest = h;
                    best = key(cx + dx, cz + dz);
                }
            }
        return best;
    }

    /** BANK below the lowest ground along the stretch from this cell's centre to the next one's, so a dip on the way
     *  never leaves the water standing above the land (the valley cut handles the bumps). */
    private int groundLevel(long c) {
        Integer known = groundLevels.get(c);
        if (known != null) return known;
        if (groundLevels.size() > 400_000) groundLevels.clear(); // shortcut: crude cap, recomputed on demand
        int v = computeGroundLevel(c);
        groundLevels.put(c, v);
        return v;
    }

    private int computeGroundLevel(long c) {
        double x = centreX(kx(c), kz(c)), z = centreZ(kx(c), kz(c));
        long d = down(kx(c), kz(c));
        double tx = x, tz = z;
        if (kx(d) != SEA_CELL && d != c && Math.abs(kx(d) - kx(c)) <= 1 && Math.abs(kz(d) - kz(c)) <= 1) {
            tx = centreX(kx(d), kz(d));
            tz = centreZ(kx(d), kz(d));
        }
        double low = Double.MAX_VALUE;
        for (int i = 0; i <= 4; i++) low = Math.min(low, shape.groundHeight(x + (tx - x) * i / 4, z + (tz - z) * i / 4));
        return (int) Math.floor(Math.max(WorldShape.SEA, low - BANK));
    }
}
