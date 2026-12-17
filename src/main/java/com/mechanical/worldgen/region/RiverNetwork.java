package com.mechanical.worldgen.region;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mechanical.capital.CapitalPlan;
import com.mechanical.capital.CapitalRing;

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
        Capital cap = capital();
        Map<Long, Integer> count = new HashMap<>(), levels = new HashMap<>();
        tally(minX - margin, minZ - margin, maxX + margin, maxZ + margin, cap, count, levels);
        RegionRivers r = new RegionRivers(meander);
        for (Map.Entry<Long, Integer> e : count.entrySet()) {
            long c = e.getKey();
            if (c == cap.e) continue; // it leaves the network for the north water gate: cap.reach below
            int size = Math.max(e.getValue(), cap.wider.getOrDefault(c, 0));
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
            double x0 = centreX(kx(c), kz(c)), z0 = centreZ(kx(c), kz(c));
            if (cap.outAlong(x0, z0, x1, z1) < cap.room(c, d)) {
                r.add(x0, z0, x0, z0, lc, lc, size, true); // it would run at the Capital's wall: it ends in a lake short of it
                continue;
            }
            boolean sink = d == c || Math.abs(kx(d) - kx(c)) > 1 || Math.abs(kz(d) - kz(c)) > 1;
            r.add(x0, z0, x1, z1, lc, ld, size, sink);
        }
        cap.reach(r, minX - margin, minZ - margin, maxX + margin, maxZ + margin);
        r.index();
        return r;
    }

    /**
     * Counts the sources through every cell of a block box and sets each one's water level, along every path that touches
     * it. A path that would run at the Capital's wall ends where it would (its last cell a lake), unless it is the
     * Capital's river: that one leaves the network at cap.e and comes back at cap.x, its water no higher there than the
     * reach out of the south gate left it (cap.lX).
     */
    private void tally(int minX, int minZ, int maxX, int maxZ, Capital cap, Map<Long, Integer> count, Map<Long, Integer> levels) {
        int reach = MAX_STEPS * CELL;
        int t0x = Math.floorDiv(minX - reach, TILE * CELL), t1x = Math.floorDiv(maxX + reach, TILE * CELL);
        int t0z = Math.floorDiv(minZ - reach, TILE * CELL), t1z = Math.floorDiv(maxZ + reach, TILE * CELL);
        int c0x = Math.floorDiv(minX, CELL) - 1, c1x = Math.floorDiv(maxX, CELL) + 1;
        int c0z = Math.floorDiv(minZ, CELL) - 1, c1z = Math.floorDiv(maxZ, CELL) + 1;
        // water level: the lowest ground the river has passed since its source (never rising downstream; the valley
        // cut digs through bumps below it), the lowest over every path through a cell
        for (int tz = t0z; tz <= t1z; tz++)
            for (int tx = t0x; tx <= t1x; tx++)
                for (long[] path : pathsCapped(tx, tz)) {
                    // the cells counted: 0..end-1 but those between ie and ix (the Capital's river inside its walls)
                    int end = path.length, ie = -1, ix = -1;
                    for (int i = 0; i < path.length; i++) {
                        long c = path[i];
                        if (c == cap.e) {
                            ie = i;
                            for (int j = i + 1; j < path.length && ix < 0; j++) if (path[j] == cap.x) ix = j;
                            if (ix < 0) end = i + 1;
                            break; // on from here it is the Capital's river, clear of the wall
                        }
                        if (i == 0 && !clear(cap, c, c)) {
                            end = 0;
                            break;
                        }
                        if (i + 1 < path.length && !clear(cap, c, path[i + 1])) {
                            end = i + 1;
                            break;
                        }
                    }
                    int last = -1;
                    for (int i = 0; i < end; i++) {
                        if (i > ie && i < ix) continue;
                        int x = kx(path[i]), z = kz(path[i]);
                        // the step into the box counts too, so segments crossing its edge are kept
                        boolean in = x >= c0x && x <= c1x && z >= c0z && z <= c1z;
                        boolean nextIn = i + 1 < end && kx(path[i + 1]) >= c0x && kx(path[i + 1]) <= c1x
                                && kz(path[i + 1]) >= c0z && kz(path[i + 1]) <= c1z;
                        if (in || nextIn) {
                            count.merge(path[i], 1, Integer::sum);
                            last = i;
                        }
                    }
                    int run = Integer.MAX_VALUE;
                    for (int i = 0; i <= Math.min(last + 1, end - 1) && last >= 0; i++) {
                        if (i > ie && i < ix) continue;
                        if (i == ix) run = Math.min(run, cap.lX);
                        run = Math.min(run, groundLevel(path[i]));
                        levels.merge(path[i], run, Math::min);
                    }
                }
    }

    /** Whether the step from cell c to d keeps its room from the Capital's wall. */
    private boolean clear(Capital cap, long c, long d) {
        // far off (a step is at most a pass out of a lake, PASS cells): no need to look closer
        double fx = kx(c) * (double) CELL - cap.x0, fz = kz(c) * (double) CELL - cap.z0, far = OUTLINE_MAX + TRUNK_ROOM + LAKE_ROOM + (PASS + 4) * CELL;
        if (fx * fx + fz * fz > far * far) return true;
        return cap.outAlong(centreX(kx(c), kz(c)), centreZ(kx(c), kz(c)), centreX(kx(d), kz(d)), centreZ(kx(d), kz(d))) >= cap.room(c, d);
    }

    // ---- the Capital and its river (docs/capital-plan.md) ----

    /** Room between the Capital's wall line and its river (the towers' feet, the river's half width, its meanders); and
     *  further out, for any other river, room for the lake it ends in. */
    static final double TRUNK_ROOM = 60, LAKE_ROOM = 90;
    /** How far out of the wall line the river runs round the walls (and where a water gate's straight run in begins), and
     *  where the gate's own walled basin (CapitalRing) hands it to the river. */
    static final double ARC_OUT = TRUNK_ROOM + 30, QUAY_RUN = CapitalRing.BASIN - 4;
    /** The wall line's furthest reach from the middle. */
    private static final double OUTLINE_MAX = CapitalPlan.PLAN.wall.stream().mapToDouble(p -> Math.hypot(p[0], p[1])).max().orElse(700);

    /**
     * The Capital's site and its river. The river is one of the network's: it leaves it at cell e, runs round the walls
     * and in straight at the north water gate, and out of the south one round to cell x, where it rejoins the network.
     * Between the gates the city digs its own river (CapitalGround), at base - 1.
     */
    static final class Capital {
        final int x0, z0;
        /** The river's line in the city (MIN_VALUE: none runs through it); the reach's sources. */
        int base = Integer.MIN_VALUE, count;
        long e = Long.MIN_VALUE, x = Long.MIN_VALUE;
        /** The level the river comes back to the network at, from the south gate. */
        int lX = Integer.MAX_VALUE;
        /** How many cells the river runs on past x, and whether it ends in the sea (else a lake, or MAX_STEPS). */
        int tail;
        boolean toSea;
        final java.util.Set<Long> trunk = new java.util.HashSet<>();
        /** The size (source count) the river's own cells are given at least, so it is as wide outside the walls as in them. */
        final Map<Long, Integer> wider = new HashMap<>();
        /** The reach's vertices, in to the north gate then out of the south one: x z level width meander. */
        List<double[]> in = List.of(), out = List.of();

        Capital(int x0, int z0) {
            this.x0 = x0;
            this.z0 = z0;
        }

        /** How far (x, z) lies out of the wall line (negative inside), along the ray from the middle: the outline is star-shaped round it. */
        double out(double x, double z) {
            double dx = x - x0, dz = z - z0;
            return Math.hypot(dx, dz) - CapitalPlan.PLAN.radiusAt(Math.atan2(dz, dx));
        }

        /** The least out() along the straight stretch (ax, az)..(bx, bz). */
        double outAlong(double ax, double az, double bx, double bz) {
            double dx = bx - ax, dz = bz - az, len2 = dx * dx + dz * dz;
            double t = len2 == 0 ? 0 : Math.max(0, Math.min(1, ((x0 - ax) * dx + (z0 - az) * dz) / len2));
            double near = Math.hypot(ax + t * dx - x0, az + t * dz - z0);
            if (near - OUTLINE_MAX > TRUNK_ROOM + LAKE_ROOM) return Double.MAX_VALUE;
            int n = Math.max(1, (int) Math.ceil(Math.sqrt(len2) / 8));
            double min = Double.MAX_VALUE;
            for (int i = 0; i <= n; i++) min = Math.min(min, out(ax + dx * i / n, az + dz * i / n));
            return min;
        }

        /** The room a step from cell c to d must keep from the wall: less on the river itself. */
        double room(long c, long d) {
            return trunk.contains(c) || trunk.contains(d) ? TRUNK_ROOM : TRUNK_ROOM + LAKE_ROOM;
        }

        // ---- the land round the walls (docs/capital-plan.md, "Marken runt muren") ----

        /** Angle steps round the middle of the tables below. */
        static final int STEPS = 2048;
        /** The land is laid to the apron up to FLAT out of the wall line and eased back to the world's by BLEND (long, so
         *  even a big step from the city to the field is a gentle slope); the Capital's biome reaches BIOME out. */
        static final double FLAT = 30, BLEND = 190, BIOME = 110;
        /** The ground the city stands on: its base, or where no river runs through it, where the land round the walls meets the plan. */
        int ground = Integer.MIN_VALUE;
        /** Per angle step: the wall line's radius, and the level over ground the land just outside is laid to (the plan's
         *  level just inside, smoothed along the wall so it never steps, held to the city's own at each gate). */
        private final float[] radius = new float[STEPS], apron = new float[STEPS];

        /** Fills the tables, once the city's ground is known. */
        void lay(int ground) {
            this.ground = ground;
            float[] raw = new float[STEPS];
            for (int i = 0; i < STEPS; i++) {
                double a = i * 2 * Math.PI / STEPS, r = CapitalPlan.PLAN.radiusAt(a);
                radius[i] = (float) r;
                raw[i] = Math.max(0, levelIn(Math.cos(a) * (r - 12), Math.sin(a) * (r - 12)));
            }
            // two passes of a running mean about 40 blocks either way along the wall
            int k = (int) Math.round(40 / (2 * Math.PI * 560 / STEPS));
            for (int pass = 0; pass < 2; pass++) {
                float[] s = new float[STEPS];
                for (int i = 0; i < STEPS; i++) {
                    double sum = 0;
                    for (int j = -k; j <= k; j++) sum += raw[Math.floorMod(i + j, STEPS)];
                    s[i] = (float) (sum / (2 * k + 1));
                }
                raw = s;
            }
            // at each land gate the land outside lies level with the city's ground inside it, easing to the mean 24..120 blocks away
            List<double[]> pins = new ArrayList<>();
            for (int[] g : CapitalRing.gateInsides(CapitalRing.FULL_RADIUS)) pins.add(new double[] {Math.atan2(g[1], g[0]), Math.max(0, levelIn(g[0], g[1]))});
            // and at each water gate a block over the city's level: a low river meadow the gate's basin runs out through
            for (CapitalPlan.WaterGate g : CapitalPlan.PLAN.waterGateLines) pins.add(new double[] {Math.atan2(g.z(), g.x()), 1});
            for (int i = 0; i < STEPS; i++) {
                double a = i * 2 * Math.PI / STEPS, v = raw[i];
                for (double[] p : pins) {
                    double s = Math.abs(wrap(a - p[0])) * radius[i], w = 1 - WorldShape.smooth(24, 120, s);
                    v += (p[1] - v) * w;
                }
                apron[i] = (float) v;
            }
        }

        /** The plan's level at (x, z) from the middle, or the first one in towards the middle (-1: none within 24). */
        private static int levelIn(double x, double z) {
            double r = Math.max(1, Math.hypot(x, z));
            for (int d = 0; d < 24; d++) {
                int lv = CapitalPlan.PLAN.level((int) Math.round(x * (1 - d / r)), (int) Math.round(z * (1 - d / r)));
                if (lv >= 0) return lv;
            }
            return -1;
        }

        /** A table's value at angle a, between its steps. */
        private static double at(float[] t, double a) {
            double f = (a / (2 * Math.PI) + 1) * STEPS;
            int i = (int) Math.floor(f);
            double w = f - i;
            return t[Math.floorMod(i, STEPS)] * (1 - w) + t[Math.floorMod(i + 1, STEPS)] * w;
        }

        /**
         * The land round and inside the walls: h (the engine's height at x, z) laid to the city's ground and its apron.
         * Sets {@code col.calm} (for calm 3D noise over the laid land) and {@code col.capital} (in the Capital's
         * biome). Never lower than a river nearby needs for its banks (its level was set from the land as it was).
         */
        double lay(double x, double z, double h, RouterValues.Column col) {
            col.calm = 0;
            col.capital = false;
            if (ground == Integer.MIN_VALUE) return h;
            double dx = x - x0, dz = z - z0, d2 = dx * dx + dz * dz, far = OUTLINE_MAX + BLEND;
            if (d2 > far * far) return h;
            double a = Math.atan2(dz, dx), out = Math.sqrt(d2) - at(radius, a);
            if (out >= BLEND) return h;
            col.capital = out < BIOME;
            double laid = 1 - WorldShape.smooth(FLAT, BLEND, out);
            col.calm = (float) (1 - WorldShape.smooth(BLEND - 20, BLEND, out)); // calm 3D noise over the whole slope: a clean surface
            int lv = out < 0 ? CapitalPlan.PLAN.level((int) Math.round(dx), (int) Math.round(dz)) : -1;
            double target = ground + 1 + (lv >= 0 ? lv : at(apron, a)), v = h + (target - h) * laid;
            RegionRivers.Hit r = col.river;
            // a river round the walls keeps a bank over its water, the land falling away from it a block in two at most
            if (out > 0 && r.dist != Double.MAX_VALUE && r.level > WorldShape.SEA) v = Math.max(v, Math.min(h, r.level + 1 - Math.max(0, r.dist - 6) * 0.5));
            return v;
        }

        /** Adds the reach's segments to r if they come near the block box. */
        void reach(RegionRivers r, int minX, int minZ, int maxX, int maxZ) {
            for (List<double[]> line : List.of(in, out))
                for (int i = 0; i + 1 < line.size(); i++) {
                    double[] a = line.get(i), b = line.get(i + 1);
                    double m = RegionRivers.REACH + 60;
                    if (Math.max(a[0], b[0]) < minX - m || Math.min(a[0], b[0]) > maxX + m || Math.max(a[1], b[1]) < minZ - m || Math.min(a[1], b[1]) > maxZ + m) continue;
                    r.add(a[0], a[1], b[0], b[1], (int) a[2], (int) b[2], count, false, a[3], b[3], a[4], b[4]);
                }
        }
    }

    private volatile Capital capital;

    /** The Capital of this seed: chosen once, from the network and the world's shape alone (no region map needs it). */
    Capital capital() {
        Capital c = capital;
        if (c == null) synchronized (this) {
            if ((c = capital) == null) {
                boolean none = com.mechanical.worldgen.BareWorld.ON;
                c = none ? new Capital(com.mechanical.worldgen.BareWorld.NOWHERE, com.mechanical.worldgen.BareWorld.NOWHERE) : findCapital();
                c.lay(none ? (int) WorldShape.SEA : c.base != Integer.MIN_VALUE ? c.base : shapeBase(c));
                capital = c;
            }
        }
        return c;
    }

    /** The fewest sources a river must gather to be the Capital's: any, since it is widened to the city's river (Capital.wider). */
    private static final int MIN_SOURCES = 1;
    /** Where it may stand: 3 000–8 000 blocks from the spawn. How many cells its river must run on past it (unless it
     *  reaches the sea) and come from above it, how many places along the plan's river it is tried at (FS - 1), the most a run round the walls may
     *  turn (degrees). How far round its middle its land is tested for sea and slope. */
    private static final int NEAR = 3000, FAR = 8000, TAIL = 12, HEAD = 10, FS = 16, BEND = 120, AROUND = (int) (CapitalRing.FULL_RADIUS * 1.2) + 30;

    /**
     * The Capital stands on a river of the network: its plan's river (the north water gate to the south one) laid on a
     * river cell, so that river comes to the walls from the north side and leaves them on the south side. Of those
     * sites, on dry and level land, the one whose river needs the least leading round the walls to its gates; failing
     * any, a dry, level site with no river through it.
     */
    private Capital findCapital() {
        List<CapitalPlan.WaterGate> gates = CapitalPlan.PLAN.waterGateLines;
        CapitalPlan.WaterGate gn = gates.get(0), gs = gates.get(1);
        double aN = Math.atan2(gn.z(), gn.x()), aS = Math.atan2(gs.z(), gs.x());
        List<long[]> paths = new ArrayList<>();
        for (int tz = -2; tz <= 1; tz++)
            for (int tx = -2; tx <= 1; tx++) paths.addAll(java.util.Arrays.asList(paths(tx, tz)));
        Map<Long, Integer> sources = new HashMap<>();
        for (long[] p : paths) for (long c : p) sources.merge(c, 1, Integer::sum);
        paths.sort((u, v) -> v.length - u.length); // a cell is tried once, with the longest path through it (the river from furthest up)
        java.util.Set<Long> tried = new java.util.HashSet<>();
        Capital best = null;
        long[] bestPath = null;
        int bestE = 0, bestX = 0;
        double bestScore = Double.MAX_VALUE;
        for (long[] path : paths)
            for (long p : path)
                for (int f = 1; f < FS; f++) { // the river laid across the plan's river at fifteen places along it
                    if (sources.get(p) < MIN_SOURCES || !tried.add(p << 4 | f)) continue; // a stream too small to carry a city's river
                    double along = f / (double) FS, mx = gn.x() + (gs.x() - gn.x()) * along, mz = gn.z() + (gs.z() - gn.z()) * along;
                    int cx = (int) Math.round(centreX(kx(p), kz(p)) - mx), cz = (int) Math.round(centreZ(kx(p), kz(p)) - mz);
                    double d = Math.hypot(cx, cz);
                    if (d < NEAR || d > FAR) continue;
                    Capital c = new Capital(cx, cz);
                    int j0 = -1, j1 = -1;
                    for (int j = 0; j + 1 < path.length; j++)
                        if (c.outAlong(centreX(kx(path[j]), kz(path[j])), centreZ(kx(path[j]), kz(path[j])), centreX(kx(path[j + 1]), kz(path[j + 1])),
                                centreZ(kx(path[j + 1]), kz(path[j + 1]))) < TRUNK_ROOM) {
                            if (j0 < 0) j0 = j;
                            j1 = j + 1;
                        }
                    // a river above the walls, and one below them: on, or ending in a lake well clear of them
                    if (j0 < HEAD || j1 >= path.length || j1 == path.length - 1
                            && c.outAlong(centreX(kx(path[j1]), kz(path[j1])), centreZ(kx(path[j1]), kz(path[j1])), centreX(kx(path[j1]), kz(path[j1])),
                            centreZ(kx(path[j1]), kz(path[j1]))) < TRUNK_ROOM + LAKE_ROOM) continue;
                    if (path.length - 1 - j1 < TAIL && !endsInSea(path)) continue; // a broad river runs on past the city, never ends in a pond below it
                    int size = sources.get(path[j0]); // what reaches the walls: streams joining it inside them end short of them
                    if (size < MIN_SOURCES) continue;
                    double aE = Math.atan2(centreZ(kx(path[j0]), kz(path[j0])) - cz, centreX(kx(path[j0]), kz(path[j0])) - cx);
                    double aX = Math.atan2(centreZ(kx(path[j1]), kz(path[j1])) - cz, centreX(kx(path[j1]), kz(path[j1])) - cx);
                    double bendN = wrap(aE - aN), bendS = wrap(aX - aS);
                    // in from the north side, out on the south side, and the two runs round the walls never meet
                    if (Math.abs(bendN) > Math.toRadians(BEND) || Math.abs(bendS) > Math.toRadians(BEND)) continue;
                    double upHi = aN + Math.max(0, bendN), downLo = aS + Math.min(0, bendS);
                    if (upHi + Math.toRadians(15) > downLo) continue;
                    double rough = rough(cx, cz);
                    if (Double.isNaN(rough)) continue;
                    double score = rough + 2 * Math.toDegrees(Math.abs(bendN) + Math.abs(bendS)) + Math.abs(d - 5000) * 0.02 + 300 / Math.sqrt(size);
                    // a run round the walls past a land gate crosses its road (bridged, but better not)
                    for (CapitalPlan.Gate g : CapitalPlan.PLAN.gates) {
                        double ag = Math.atan2(g.z(), g.x());
                        if (between(ag, aN, bendN) || between(ag, aS, bendS)) score += 150;
                    }
                    if (score < bestScore) {
                        bestScore = score;
                        best = c;
                        bestPath = path;
                        bestE = j0;
                        bestX = j1;
                    }
                }
        if (best == null) return dryCapital();
        river(best, bestPath, bestE, bestX, gn, gs);
        return best;
    }

    /** Whether path runs into the sea: its last cell drains to it, and the land one cell on really is under the sea. */
    private boolean endsInSea(long[] path) {
        long last = path[path.length - 1];
        if (kx(down(kx(last), kz(last))) != SEA_CELL) return false;
        long out = seaward(kx(last), kz(last));
        return shape.groundHeight(centreX(kx(out), kz(out)), centreZ(kx(out), kz(out))) < WorldShape.SEA;
    }

    private static double wrap(double a) {
        return Math.atan2(Math.sin(a), Math.cos(a));
    }

    /** Whether angle a lies on the arc from `from` turning by `by` (signed). */
    private static boolean between(double a, double from, double by) {
        double d = wrap(a - from);
        return by >= 0 ? d >= 0 && d <= by : d <= 0 && d >= by;
    }

    /** How rough the land round (x, z) is (the sum of its departures from the middle's height), NaN where it is sea or mountain. */
    private double rough(int x, int z) {
        double c = shape.groundHeight(x, z);
        if (c < WorldShape.SEA + 1.5 || c > 110) return Double.NaN;
        double rough = 0;
        for (int q = 0; q < 24; q++)
            for (double f : new double[] {0.45, 0.8, 1.0}) {
                double g = shape.groundHeight(x + Math.cos(q * Math.PI / 12) * AROUND * f, z + Math.sin(q * Math.PI / 12) * AROUND * f);
                if (g < WorldShape.SEA + 0.5 || g > 125) return Double.NaN;
                rough += Math.abs(g - c);
            }
        return rough;
    }

    /** No river fits: the driest, most level of a ring of sites round the spawn, no river through it (other rivers keep off). */
    private Capital dryCapital() {
        double a0 = (Simplex.mix(seed + 0xCA9174L) & 0xFFFF) / 65536.0 * 2 * Math.PI;
        int[] best = {(int) (Math.cos(a0) * 5000), (int) (Math.sin(a0) * 5000)};
        double bestScore = Double.MAX_VALUE;
        for (int d : new int[] {5000, 4300, 5700, 3600, 6500, 7400})
            for (int k = 0; k < 12; k++) {
                double a = a0 + k * Math.PI / 6;
                int x = (int) (Math.cos(a) * d), z = (int) (Math.sin(a) * d);
                double score = rough(x, z) + Math.abs(d - 5000) * 0.02;
                if (score < bestScore) { // NaN never is
                    bestScore = score;
                    best = new int[] {x, z};
                }
            }
        return new Capital(best[0], best[1]);
    }

    /**
     * Leads the chosen river through the Capital: it leaves the network at path[ie], runs round the walls ARC_OUT out to
     * the north gate's line and straight in along it, widening to the city's river; out of the south gate the same way
     * back to path[ix]. The water falls a block at a time from the river's level at e to the city's (base - 1) by the
     * gate, and on from it to the level at x; never above the land it passes. The city's base is where the land round
     * the walls meets the plan (as the ring measures it, from the world's shape), lowered to the river if it comes lower.
     */
    private void river(Capital c, long[] path, int ie, int ix, CapitalPlan.WaterGate gn, CapitalPlan.WaterGate gs) {
        c.e = path[ie];
        c.x = path[ix];
        c.tail = path.length - 1 - ix;
        c.toSea = endsInSea(path);
        for (int i = 0; i < path.length; i++) if (i <= ie || i >= ix) c.trunk.add(path[i]);
        double ex = centreX(kx(c.e), kz(c.e)), ez = centreZ(kx(c.e), kz(c.e)), xx = centreX(kx(c.x), kz(c.x)), xz = centreZ(kx(c.x), kz(c.x));
        Map<Long, Integer> count = new HashMap<>(), levels = new HashMap<>();
        tally((int) Math.min(ex, xx), (int) Math.min(ez, xz), (int) Math.max(ex, xx), (int) Math.max(ez, xz), c, count, levels);
        c.count = count.getOrDefault(c.e, 1);
        int lE = levels.getOrDefault(c.e, groundLevel(c.e)), lX = levels.getOrDefault(c.x, groundLevel(c.x));
        // as wide as the city's river all the way out of the south gate and on downstream; upstream of the north gate it
        // narrows back to its own size over WIDE_TAPER cells
        double wide = Math.max(RegionRivers.width(c.count), Math.max(gn.half(), gs.half()) * 2);
        c.count = Math.max(c.count, sizeFor(wide));
        for (int i = 0; i < path.length; i++) {
            double w = i >= ix ? wide : i <= ie ? wide * (1 - Math.min(1, (ie - i) / (double) WIDE_TAPER)) : 0;
            if (w > 3) c.wider.put(path[i], sizeFor(w));
        }
        List<double[]> in = new ArrayList<>();
        in.add(new double[] {ex, ez, 0, wide, 1});
        double[] nFar = gateRun(c, gn);
        arc(c, in, Math.atan2(ez - c.z0, ex - c.x0), Math.atan2(nFar[1] - c.z0, nFar[0] - c.x0), wide, false);
        in.add(new double[] {nFar[0], nFar[1], 0, wide, 0});
        double[] q = gatePoint(c, gn, QUAY_RUN), g = gatePoint(c, gn, 0);
        in.add(new double[] {q[0], q[1], 0, 2 * gn.half(), 0});
        in.add(new double[] {g[0], g[1], 0, 2 * gn.half(), 0});
        List<double[]> out = new ArrayList<>();
        g = gatePoint(c, gs, 0);
        q = gatePoint(c, gs, QUAY_RUN);
        double[] sFar = gateRun(c, gs);
        out.add(new double[] {g[0], g[1], 0, 2 * gs.half(), 0});
        out.add(new double[] {q[0], q[1], 0, 2 * gs.half(), 0});
        out.add(new double[] {sFar[0], sFar[1], 0, wide, 0});
        arc(c, out, Math.atan2(sFar[1] - c.z0, sFar[0] - c.x0), Math.atan2(xz - c.z0, xx - c.x0), wide, true);
        out.add(new double[] {xx, xz, 0, wide, 1});
        // the bends die away from e to the north gate's straight run, and come back from the south one's to x
        fade(in, 0, in.size() - 3, false);
        fade(out, 2, out.size() - 1, true);
        // the levels: in from e no higher than the land passed, falling evenly along the way to the city's water by the
        // gate's basin; out of it the same way down to the level at x
        int[] up = falls(in, lE, 0, in.size() - 2);
        int water = Math.min(shapeBase(c) - 1, up[in.size() - 2]);
        if (water <= WorldShape.SEA) water = WorldShape.SEA - 1; // where RegionEngine.water holds a river at sea level
        c.base = water + 1;
        double[] s = along(in, in.size() - 3); // level through the gate's whole straight run, so no fall stands by it
        for (int i = 0; i < in.size(); i++)
            in.get(i)[2] = i >= in.size() - 3 ? water : Math.max(water, Math.min(up[i], (int) Math.ceil(lE + (water - lE) * s[i])));
        int[] down = falls(out, water, 1, out.size() - 1); // from the end of the gate's own basin
        c.lX = Math.min(lX, down[out.size() - 1]);
        s = along(out, out.size() - 1);
        double s2 = s[2];
        for (int i = 0; i < out.size(); i++)
            out.get(i)[2] = i <= 2 ? water : Math.max(c.lX, Math.min(down[i], (int) Math.ceil(water + (c.lX - water) * (s[i] - s2) / Math.max(1e-9, 1 - s2))));
        c.in = List.copyOf(in);
        c.out = List.copyOf(out);
    }

    /** Cells upstream of the Capital over which its river narrows back to its own size. */
    private static final int WIDE_TAPER = 24;

    /** The size (source count) whose river is w wide (RegionRivers.width backwards). */
    private static int sizeFor(double w) {
        return (int) Math.ceil(Math.pow(Math.max(0, w - 3) / 2.2, 2));
    }

    /** Each vertex's share of the way along line, by length, to vertex `last`. */
    private static double[] along(List<double[]> line, int last) {
        double[] s = new double[line.size()];
        for (int i = 1; i < line.size(); i++) s[i] = s[i - 1] + Math.hypot(line.get(i)[0] - line.get(i - 1)[0], line.get(i)[1] - line.get(i - 1)[1]);
        double total = s[last];
        for (int i = 0; i < s.length; i++) s[i] = total == 0 ? 1 : Math.min(1, s[i] / total);
        return s;
    }

    /** A point on a water gate's middle line, `away` blocks out of the wall line, in world blocks. */
    private static double[] gatePoint(Capital c, CapitalPlan.WaterGate g, double away) {
        return new double[] {c.x0 + g.x() + g.nx() * away, c.z0 + g.z() + g.nz() * away};
    }

    /** Where a water gate's straight run begins: on its middle line, as far out of the wall line as the run round the walls. */
    private static double[] gateRun(Capital c, CapitalPlan.WaterGate g) {
        double away = QUAY_RUN;
        double[] p = gatePoint(c, g, away);
        while (c.out(p[0], p[1]) < ARC_OUT && away < 400) p = gatePoint(c, g, away += 2);
        return p;
    }

    /** Vertices round the walls about ARC_OUT out from angle a to b the shorter way, a few degrees apart; the one at a (from a
     *  gate's run) or at b (onto it) left out, the run's own point standing there. Between its ends the run swings in and
     *  out of ARC_OUT in loops of unlike length ({@link #swing}), so it meanders round the walls, not along an even ring. */
    private static void arc(Capital c, List<double[]> line, double a, double b, double wide, boolean fromGate) {
        double turn = wrap(b - a);
        int n = Math.max(1, (int) Math.ceil(Math.abs(turn) / Math.toRadians(3)));
        double ph = Math.floorMod(c.x0 * 31L + c.z0 * 17L, 628) / 100.0;
        for (int i = fromGate ? 1 : 0; i <= (fromGate ? n : n - 1); i++) {
            double t = a + turn * i / n, r = CapitalPlan.PLAN.radiusAt(t) + ARC_OUT + swing(t, Math.sin(Math.PI * i / n), ph);
            line.add(new double[] {c.x0 + Math.cos(t) * r, c.z0 + Math.sin(t) * r, 0, wide, 1});
        }
    }

    /**
     * How far out of ARC_OUT the run round the walls swings at angle t (radians round the middle): two waves of unlike
     * length (about 800 and 330 blocks round), phase ph from the site, faded by {@code fade} (0 at the run's ends, so it
     * meets e and the gate's straight run where it did). From 11 in to 35 out: the river keeps its room from the wall.
     */
    static double swing(double t, double fade, double ph) {
        return fade * (12 + 15 * Math.sin(5 * t + ph) + 8 * Math.sin(12 * t + 2.3 * ph + 1.1));
    }

    /** Sets the meander share along line from vertex i0 to i1 (by length): 1 to 0, or 0 to 1 if rising. */
    private static void fade(List<double[]> line, int i0, int i1, boolean rising) {
        double total = 0;
        for (int i = i0; i < i1; i++) total += Math.hypot(line.get(i + 1)[0] - line.get(i)[0], line.get(i + 1)[1] - line.get(i)[1]);
        double s = 0;
        for (int i = i0; i <= i1; i++) {
            if (i > i0) s += Math.hypot(line.get(i)[0] - line.get(i - 1)[0], line.get(i)[1] - line.get(i - 1)[1]);
            double t = total == 0 ? 1 : s / total;
            line.get(i)[4] = rising ? t : 1 - t;
        }
    }

    /** The water level at each vertex up to `last` from `start`: the lowest of it and the land passed from vertex `from` on (BANK under it). */
    private int[] falls(List<double[]> line, int start, int from, int last) {
        int[] out = new int[line.size()];
        int run = start;
        java.util.Arrays.fill(out, 0, from + 1, run);
        for (int i = from + 1; i <= last; i++) {
            double[] a = line.get(i - 1), b = line.get(i);
            int n = Math.max(1, (int) Math.ceil(Math.hypot(b[0] - a[0], b[1] - a[1]) / 16));
            for (int k = 1; k <= n; k++)
                run = Math.min(run, (int) Math.floor(Math.max(WorldShape.SEA, shape.groundHeight(a[0] + (b[0] - a[0]) * k / n, a[1] + (b[1] - a[1]) * k / n) - BANK)));
            out[i] = run;
        }
        return out;
    }

    /**
     * Where the land round the walls meets the plan: the median along the wall line of the ground just outside less the
     * plan's level just inside (CapitalRing measured the same from the finished terrain; the world's shape stands in for
     * it here, before rivers and erosion, since those follow from this).
     */
    private int shapeBase(Capital c) {
        List<int[]> wall = CapitalPlan.PLAN.wall;
        List<Integer> diffs = new ArrayList<>();
        for (int i = 0; i < wall.size(); i++) {
            int[] a = wall.get(i), b = wall.get((i + 1) % wall.size());
            double l = Math.hypot(b[0] - a[0], b[1] - a[1]), nx = -(b[1] - a[1]) / l, nz = (b[0] - a[0]) / l;
            if (nx * (a[0] + b[0]) + nz * (a[1] + b[1]) > 0) { // inward
                nx = -nx;
                nz = -nz;
            }
            for (double t = 0; t <= l; t += 8) {
                double x = a[0] + (b[0] - a[0]) * t / l, z = a[1] + (b[1] - a[1]) * t / l;
                int level = CapitalPlan.PLAN.level((int) Math.round(x + nx * 12), (int) Math.round(z + nz * 12));
                if (level < 0) continue;
                diffs.add((int) Math.floor(shape.groundHeight(c.x0 + x - nx * 12, c.z0 + z - nz * 12)) - level);
            }
        }
        if (diffs.isEmpty()) return 64;
        java.util.Collections.sort(diffs);
        return diffs.get(diffs.size() / 2);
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
