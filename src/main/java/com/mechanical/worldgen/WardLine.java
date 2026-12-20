package com.mechanical.worldgen;

import java.util.Arrays;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.stream.IntStream;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.densityfunction.DensitySampler;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;

/**
 * The line of The Old Ward (docs/warded-wood-plan.md §1): a closed polygon a little inside the edge of the big Deciduous
 * Forest the region engine always grows round 0,0 (The Warded Wood). Worked out from the seed alone: {@link #RAYS} rays
 * from 0,0 sample the raw surface biome every {@link #STEP} blocks until the forest has ended for {@link #RUN} blocks;
 * the wall stands {@link #INSET} inside that edge. The radii are then smoothed round the ring (a median, then a mean)
 * and no radius may differ from its neighbour's by more than {@link #SLOPE}, so the wall runs in long calm arcs.
 * Computed once per seed, on whatever thread asks first (any worldgen thread; the rays run in parallel).
 */
public final class WardLine {
    static final int RAYS = 256, STEP = 16, MAX = 3000, RUN = 48, INSET = 24, MIN = 500, WIDE = 9;
    static final double SLOPE = 0.03;

    final long seed;
    /** Radius per ray (ray i points at angle 2 pi i / RAYS, x = r cos, z = r sin), and the vertices. */
    final double[] radius = new double[RAYS], vx = new double[RAYS], vz = new double[RAYS];
    /** Arc length from vertex 0 to vertex i (along the wall), and the whole ring's. */
    final double[] along = new double[RAYS + 1];
    /** How long the computation took (ms), for the report and the logs. */
    final long millis;

    private WardLine(long seed, double[] r, long millis) {
        this.seed = seed;
        this.millis = millis;
        System.arraycopy(r, 0, radius, 0, RAYS);
        for (int i = 0; i < RAYS; i++) {
            double a = angle(i);
            vx[i] = r[i] * Math.cos(a);
            vz[i] = r[i] * Math.sin(a);
        }
        for (int i = 0; i < RAYS; i++) along[i + 1] = along[i] + Math.hypot(vx[(i + 1) % RAYS] - vx[i], vz[(i + 1) % RAYS] - vz[i]);
    }

    private volatile @Nullable WardLine outer;

    /**
     * The outer wall's line (docs/wardens-clearing-plan.md §10): round the outer edge of The Wardens' Clearing, where each
     * ray is the ring's smooth width (without its ragged edge) from this line, measured as the biome measures it. Its own
     * seed, so its stretches, towers and gates are its own. Only of the inner line.
     */
    public WardLine outer() {
        WardLine o = outer;
        if (o == null) {
            double[] r = new double[RAYS], at = new double[4];
            for (int i = 0; i < RAYS; i++) {
                double c = Math.cos(angle(i)), s = Math.sin(angle(i)), lo = radius[i], hi = radius[i] + WardensClearing.WIDEST * 3;
                for (int k = 0; k < 24; k++) {
                    double m = (lo + hi) / 2, d = nearest(m * c, m * s, at);
                    if (d < WardensClearing.MEAN + WardensClearing.SWING * WardensClearing.along(this, at[0])) lo = m;
                    else hi = m;
                }
                r[i] = hi;
            }
            outer = o = new WardLine(seed ^ 0x0A7E_12A11L, r, 0);
        }
        return o;
    }

    static double angle(int ray) {
        return 2 * Math.PI * ray / RAYS;
    }

    // ---- queries ----

    /** The wall's radius in the direction of x,z (linear between the two rays round it). */
    double radiusAt(double x, double z) {
        double t = (Math.atan2(z, x) / (2 * Math.PI) + 1) % 1 * RAYS;
        int i = (int) t % RAYS;
        double f = t - Math.floor(t);
        return radius[i] * (1 - f) + radius[(i + 1) % RAYS] * f;
    }

    /** Whether x,z lies inside the wall (in The Warded Wood). */
    public boolean inside(double x, double z) {
        return Math.hypot(x, z) < radiusAt(x, z);
    }

    /** Signed distance to the wall: negative inside, positive outside. Exact near the wall, the radial gap far from it. */
    public double distance(double x, double z) {
        double radial = Math.hypot(x, z) - radiusAt(x, z);
        if (Math.abs(radial) > 96) return radial; // the ring bends gently: far off, the radial gap is near enough
        return Math.copySign(nearest(x, z, null), radial);
    }

    /**
     * Unsigned distance from x,z to the wall's line; with {@code out} (length 4) also the nearest point's arc length
     * ({@link #along}), and the wall's direction there (unit dx, dz, going round with rising angle).
     */
    double nearest(double x, double z, double @Nullable [] out) {
        int k = (int) ((Math.atan2(z, x) / (2 * Math.PI) + 1) % 1 * RAYS);
        double best = Double.MAX_VALUE;
        for (int o = -3; o <= 3; o++) {
            int i = Math.floorMod(k + o, RAYS), j = (i + 1) % RAYS;
            double ax = vx[i], az = vz[i], dx = vx[j] - ax, dz = vz[j] - az, len2 = dx * dx + dz * dz;
            double t = Math.clamp(((x - ax) * dx + (z - az) * dz) / len2, 0, 1);
            double d = Math.hypot(x - ax - t * dx, z - az - t * dz);
            if (d < best) {
                best = d;
                if (out != null) {
                    double len = Math.sqrt(len2);
                    out[0] = along[i] + t * len;
                    out[1] = dx / len;
                    out[2] = dz / len;
                    out[3] = i;
                }
            }
        }
        return best;
    }

    /** The whole ring's length (blocks). */
    double length() {
        return along[RAYS];
    }

    /** The point at arc length s (wrapping round), as {x, z}. */
    double[] point(double s) {
        s = ((s % length()) + length()) % length();
        int i = Arrays.binarySearch(along, s);
        if (i < 0) i = -i - 2;
        i = Math.min(i, RAYS - 1);
        int j = (i + 1) % RAYS;
        double t = (s - along[i]) / (along[i + 1] - along[i]);
        return new double[] {vx[i] + t * (vx[j] - vx[i]), vz[i] + t * (vz[j] - vz[i])};
    }

    /** Arc distance between two arc lengths, the short way round. */
    double gap(double a, double b) {
        double d = Math.abs(a - b) % length();
        return Math.min(d, length() - d);
    }

    // ---- watch towers ----

    private double[] towers;

    /** Arc lengths of the ruined watch towers: every 300 to 500 blocks round the ring, from the seed. */
    double[] towers() {
        double[] t = towers;
        if (t != null) return t;
        java.util.List<Double> out = new java.util.ArrayList<>();
        long h = Trails.mix(seed ^ 0x7A11_70E5L);
        double s = (h >>> 11) % 400;
        double end = length() - 300;
        while (s < end) {
            out.add(s);
            h = Trails.mix(h + 1);
            s += 300 + (h >>> 11) % 201;
        }
        return towers = out.stream().mapToDouble(Double::doubleValue).toArray();
    }

    // ---- where the Ward's Curse sets a player down (people.WardCurse) ----

    /** How far in from the wall a taken player wakes. */
    public static final double HOME_IN = 9;
    private volatile @Nullable CompletableFuture<java.util.List<WardGates.Gate>> gates;

    /** Every gate round the ring, worked out once in the background; empty until ready (or with {@code wait}, waits). */
    java.util.List<WardGates.Gate> gates(RoadNetwork net, boolean wait) {
        CompletableFuture<java.util.List<WardGates.Gate>> f = gates;
        if (f == null) {
            synchronized (this) {
                if ((f = gates) == null) gates = f = CompletableFuture.supplyAsync(() -> WardGates.all(net, this));
            }
        }
        return wait ? f.join() : f.getNow(java.util.List.of());
    }

    /**
     * Where a player taken at x,z wakes, as {x, z, yaw}: on the road at least {@link #HOME_IN} blocks inside the nearest gate,
     * facing in along it; with no gate known (yet), straight in from the nearest point of the wall, facing 0,0.
     */
    public double[] home(WorldGenLevel level, double x, double z) {
        RoadNetwork net = Trails.network(level, level.getLevel().getChunkSource().getGenerator());
        return home(net, x, z, false);
    }

    double[] home(@Nullable RoadNetwork net, double x, double z, boolean wait) {
        WardGates.Gate best = null;
        double bd = Double.MAX_VALUE;
        if (net != null) for (WardGates.Gate g : gates(net, wait)) {
            double d = Math.hypot(g.x() - x, g.z() - z);
            if (d < bd) {
                bd = d;
                best = g;
            }
        }
        if (best != null) {
            int in = inside(best.x() + best.dx() * 8, best.z() + best.dz() * 8) ? 1 : -1;
            // along the road from the gate until well inside (a road crossing the wall at a slant needs further)
            for (double k = HOME_IN; k <= HOME_IN * 3; k += 1) {
                double hx = best.x() + best.dx() * in * k, hz = best.z() + best.dz() * in * k;
                if (distance(hx, hz) < -HOME_IN / 2) return new double[] {hx, hz, yaw(best.dx() * in, best.dz() * in)};
            }
        }
        double[] at = new double[4];
        nearest(x, z, at);
        double[] p = point(at[0]);
        double l = Math.hypot(p[0], p[1]);
        return new double[] {p[0] * (l - HOME_IN) / l, p[1] * (l - HOME_IN) / l, yaw(-p[0] / l, -p[1] / l)};
    }

    /**
     * Where a player taken from the outside wakes, as {x, z, yaw}: straight out from the nearest gate (with no gate known,
     * from the nearest point of the wall) until {@code past} blocks beyond the outer wall, facing out.
     */
    public double[] homeOutside(WorldGenLevel level, double x, double z, double past) {
        RoadNetwork net = Trails.network(level, level.getLevel().getChunkSource().getGenerator());
        return homeOutside(net, x, z, false, past);
    }

    double[] homeOutside(@Nullable RoadNetwork net, double x, double z, boolean wait, double past) {
        double ox, oz, dx, dz;
        WardGates.Gate best = null;
        double bd = Double.MAX_VALUE;
        if (net != null) for (WardGates.Gate g : gates(net, wait)) {
            double d = Math.hypot(g.x() - x, g.z() - z);
            if (d < bd) {
                bd = d;
                best = g;
            }
        }
        if (best != null) {
            int out = inside(best.x() + best.dx() * 8, best.z() + best.dz() * 8) ? -1 : 1;
            ox = best.x();
            oz = best.z();
            dx = best.dx() * out;
            dz = best.dz() * out;
        } else {
            double[] at = new double[4];
            nearest(x, z, at);
            double[] p = point(at[0]);
            double l = Math.hypot(p[0], p[1]);
            ox = p[0];
            oz = p[1];
            dx = p[0] / l;
            dz = p[1] / l;
        }
        WardLine o = outer();
        for (double k = 16; k < WardensClearing.WIDEST * 3; k += 2) {
            double hx = ox + dx * k, hz = oz + dz * k;
            if (o.distance(hx, hz) > past) return new double[] {hx, hz, yaw(dx, dz)};
        }
        // a gate road leaving at a slant that never clears the ring: straight out from 0,0 instead
        double l = Math.hypot(x, z), r = radiusAt(x, z);
        for (double end = r + WardensClearing.WIDEST * 3; r < end && o.distance(x / l * r, z / l * r) <= past; ) r += 2;
        return new double[] {x / l * r, z / l * r, yaw(x / l, z / l)};
    }

    /** Minecraft's yaw for looking along dx, dz. */
    static double yaw(double dx, double dz) {
        return Math.toDegrees(Math.atan2(-dx, dz));
    }

    // ---- the line of a world ----

    private static final Map<Long, CompletableFuture<Optional>> LINES = new ConcurrentHashMap<>();

    /** The line, or empty where the world has no spawn forest to wall in. */
    record Optional(@Nullable WardLine line) {}

    /** The line of the overworld being generated, or null (another dimension, a flat world, no forest round the spawn). */
    public static @Nullable WardLine of(WorldGenLevel level) {
        RoadNetwork net = Trails.network(level, level.getLevel().getChunkSource().getGenerator());
        return net == null ? null : of(net);
    }

    /** Like {@link #of(WorldGenLevel)} but never waits: null until the line is ready (it starts the work in the background). */
    public static @Nullable WardLine ready(WorldGenLevel level) {
        RoadNetwork net = Trails.network(level, level.getLevel().getChunkSource().getGenerator());
        if (net == null) return null;
        CompletableFuture<Optional> f = future(net);
        return f == null ? null : f.isDone() && !f.isCompletedExceptionally() ? f.join().line : null;
    }

    /**
     * Whether x,z may lie inside the wall, never waiting: the line's answer, or anywhere within {@link #MAX} of 0,0 while
     * the line is still being worked out; false where the world has no wall.
     */
    public static boolean mayBeInside(WorldGenLevel level, double x, double z) {
        RoadNetwork net = Trails.network(level, level.getLevel().getChunkSource().getGenerator());
        return net != null && mayBeInside(future(net), x, z);
    }

    static boolean mayBeInside(CompletableFuture<Optional> f, double x, double z) {
        if (!f.isDone()) return x * x + z * z < (double) MAX * MAX;
        WardLine line = f.isCompletedExceptionally() ? null : f.join().line;
        return line != null && line.inside(x, z);
    }

    /** The line of a world from its seed, generator and RandomState (waits for it), or null where it has none. */
    public static @Nullable WardLine of(long seed, net.minecraft.world.level.chunk.ChunkGenerator generator,
            net.minecraft.world.level.levelgen.RandomState randomState) {
        if (!(generator.getBiomeSource() instanceof MultiNoiseBiomeSource source)) return null;
        return future(seed, source, randomState.createClimateSampler(SamplerContext.EMPTY_UNCACHED)).join().line;
    }

    static @Nullable WardLine of(RoadNetwork net) {
        CompletableFuture<Optional> f = future(net);
        return f == null ? null : f.join().line;
    }

    /** Starts working the line out in the background (never waits), which binds it to the seed's town sites. */
    static void start(RoadNetwork net) {
        future(net);
    }

    private static @Nullable CompletableFuture<Optional> future(RoadNetwork net) {
        if (!(net.world.gen().getBiomeSource() instanceof MultiNoiseBiomeSource source)) return null;
        return future(net.world.state().getLevelSeed(), source, net.world.rs().createClimateSampler(SamplerContext.EMPTY_UNCACHED));
    }

    // ---- the line from the biome source (MultiNoiseBiomeSourceMixin, which knows no seed) ----

    /** Seed of each RandomState, by its compiled temperature sampler (RandomStateSeedMixin): the one thing every climate sampler of it shares. */
    private static final Map<DensitySampler, Long> SEEDS = java.util.Collections.synchronizedMap(new java.util.WeakHashMap<>());
    private static final java.util.Set<Long> WAITED = ConcurrentHashMap.newKeySet();

    public static void noteSeed(DensitySampler temperature, long seed) {
        SEEDS.put(temperature, seed);
    }

    /**
     * The line for a biome source and any climate sampler of its world, or null (unknown RandomState, no forest round
     * the spawn). Waits for the line the first time (once per seed), and logs the wait.
     */
    public static @Nullable WardLine of(MultiNoiseBiomeSource source, Climate.Sampler sampler) {
        Long seed = SEEDS.get(sampler.temperature().sampler());
        if (seed == null) return null;
        CompletableFuture<Optional> f = LINES.get(seed);
        if (f != null && f.isDone()) return f.join().line;
        long t = System.currentTimeMillis();
        WardLine line = future(seed, source, uncached(sampler)).join().line;
        if (WAITED.add(seed))
            Mechanical.LOGGER.info("The Wardens' Clearing: the first biomes near the ring waited {} ms for the Old Ward's line (seed {})",
                    System.currentTimeMillis() - t, seed);
        return line;
    }

    /** The same noises bound without caches or a chunk's buffers, so the line's worker threads may share it. */
    private static Climate.Sampler uncached(Climate.Sampler s) {
        SamplerContext c = SamplerContext.EMPTY_UNCACHED;
        return new Climate.Sampler(s.temperature().sampler().bind(c), s.humidity().sampler().bind(c), s.continentalness().sampler().bind(c),
                s.erosion().sampler().bind(c), s.depth().sampler().bind(c), s.weirdness().sampler().bind(c));
    }

    private static CompletableFuture<Optional> future(long seed, MultiNoiseBiomeSource source, Climate.Sampler sampler) {
        CompletableFuture<Optional> f = LINES.get(seed);
        if (f != null) return f;
        CompletableFuture<Optional> fresh = new CompletableFuture<>();
        f = LINES.putIfAbsent(seed, fresh);
        if (f != null) return f;
        // no town or village stands in The Warded Wood: the sites wait for this line (a rebind after eviction is the same line)
        com.mechanical.worldgen.region.RegionEngine.of(com.mechanical.worldgen.region.RegionCheck.engineSeed(seed)).towns().ward(() -> fresh.join().line);
        if (LINES.size() > 8) LINES.keySet().removeIf(k -> k != seed); // shortcut: only the test seeds ever pile up
        CompletableFuture.runAsync(() -> {
            try {
                fresh.complete(new Optional(compute(seed, source, sampler)));
            } catch (Throwable t) {
                Mechanical.LOGGER.error("The Old Ward's line failed for seed " + seed, t);
                fresh.complete(new Optional(null));
            }
        });
        return fresh;
    }

    /** Works the line out (no caching): the rays, the fill-in of rays without an edge, the smoothing. */
    static @Nullable WardLine compute(RoadNetwork net) {
        if (!(net.world.gen().getBiomeSource() instanceof MultiNoiseBiomeSource source)) return null;
        return compute(net.world.state().getLevelSeed(), source, net.world.rs().createClimateSampler(SamplerContext.EMPTY_UNCACHED));
    }

    static @Nullable WardLine compute(long seed, MultiNoiseBiomeSource source, Climate.Sampler sampler) {
        if (!MainQuestSetting.enabled) return null; // no Warded Wood in this world, so no wall (every caller takes null as "none")
        long start = System.currentTimeMillis();
        double[] raw = new double[RAYS];
        IntStream.range(0, RAYS).parallel().forEach(i -> raw[i] = edge(source, sampler, angle(i)));
        int missing = 0;
        for (double r : raw) if (Double.isNaN(r)) missing++;
        if (missing > RAYS / 4) {
            Mechanical.LOGGER.warn("The Old Ward: seed {} has no forest edge on {} of {} rays, no wall", seed, missing, RAYS);
            return null;
        }
        // a ray without an edge takes its neighbours' radius (linear between the nearest found on each side)
        double[] r = raw.clone();
        for (int i = 0; i < RAYS; i++) {
            if (!Double.isNaN(raw[i])) continue;
            int a = 1, b = 1;
            while (Double.isNaN(raw[Math.floorMod(i - a, RAYS)])) a++;
            while (Double.isNaN(raw[(i + b) % RAYS])) b++;
            r[i] = (raw[Math.floorMod(i - a, RAYS)] * b + raw[(i + b) % RAYS] * a) / (a + b);
        }
        r = smooth(r);
        pullIn(r, source, sampler);
        WardLine line = new WardLine(seed, r, System.currentTimeMillis() - start);
        Mechanical.LOGGER.info("The Old Ward: seed {}, {} rays without an edge, radius {}-{}, {} blocks round, {} ms", seed, missing,
                (int) Arrays.stream(r).min().orElse(0), (int) Arrays.stream(r).max().orElse(0), (int) line.length(), line.millis);
        return line;
    }

    /** Median then mean over WIDE rays round the ring, then no step between neighbours over SLOPE (only ever lowered). */
    static double[] smooth(double[] r) {
        int n = r.length, h = WIDE / 2;
        double[] med = new double[n], mean = new double[n], w = new double[WIDE];
        for (int i = 0; i < n; i++) {
            for (int o = -h; o <= h; o++) w[o + h] = r[Math.floorMod(i + o, n)];
            Arrays.sort(w);
            med[i] = w[h];
        }
        for (int i = 0; i < n; i++) {
            double s = 0;
            for (int o = -h; o <= h; o++) s += med[Math.floorMod(i + o, n)];
            mean[i] = s / WIDE;
        }
        clamp(mean);
        for (int i = 0; i < n; i++) mean[i] = Math.clamp(mean[i], MIN, MAX);
        return mean;
    }

    /** No step between neighbours over SLOPE: the higher of two is lowered (which keeps the wall inside the forest). */
    static void clamp(double[] mean) {
        int n = mean.length;
        for (boolean changed = true; changed; ) {
            changed = false;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                if (mean[i] > mean[j] * (1 + SLOPE)) {
                    mean[i] = mean[j] * (1 + SLOPE);
                    changed = true;
                } else if (mean[j] > mean[i] * (1 + SLOPE)) {
                    mean[j] = mean[i] * (1 + SLOPE);
                    changed = true;
                }
            }
        }
    }

    /**
     * Smoothing leaves some vertices (and the middles between them) in the open where the forest's edge has a notch:
     * those are pulled in a step at a time, and the neighbour rule keeps the ring calm, until it stands in the forest.
     */
    static void pullIn(double[] r, MultiNoiseBiomeSource source, Climate.Sampler sampler) {
        int n = r.length;
        for (int pass = 0; pass < 60; pass++) {
            boolean[] out = new boolean[n];
            boolean any = false;
            for (int i = 0; i < n; i++) {
                int j = (i + 1) % n;
                double a = angle(i), b = angle(i) + Math.PI / n;
                double mid = (r[i] + r[j]) / 2;
                if (!forestNear(source, sampler, r[i] * Math.cos(a), r[i] * Math.sin(a))) out[i] = any = true;
                if (!forestNear(source, sampler, mid * Math.cos(b), mid * Math.sin(b))) out[i] = out[j] = any = true;
            }
            if (!any) return;
            for (int i = 0; i < n; i++) if (out[i]) r[i] = Math.max(MIN, r[i] - STEP);
            clamp(r);
        }
    }

    /** Forest at x,z and 8 blocks further out (the wall's outer face and its rubble stand in the wood too). */
    private static boolean forestNear(MultiNoiseBiomeSource source, Climate.Sampler sampler, double x, double z) {
        double l = Math.hypot(x, z), k = (l + 8) / l;
        return forest(source, sampler, (int) Math.round(x), (int) Math.round(z)) && forest(source, sampler, (int) Math.round(x * k), (int) Math.round(z * k));
    }

    /** The first radius along the ray where the forest has ended for RUN blocks, minus INSET; NaN if it never ends by MAX. */
    private static double edge(MultiNoiseBiomeSource source, Climate.Sampler sampler, double a) {
        double c = Math.cos(a), s = Math.sin(a);
        int out = 0, first = -1;
        for (int d = STEP; d <= MAX + RUN; d += STEP) {
            if (forest(source, sampler, (int) Math.round(d * c), (int) Math.round(d * s))) {
                out = 0;
                first = -1;
                continue;
            }
            if (out++ == 0) first = d;
            if ((out - 1) * STEP >= RUN) return Math.max(MIN, first - INSET);
        }
        return Double.NaN;
    }

    /** Whether the raw surface biome (climate at depth 0) at block x,z is Deciduous Forest. */
    static boolean forest(MultiNoiseBiomeSource source, Climate.Sampler sampler, int x, int z) {
        return biome(source, sampler, x, z).is(ModBiomes.DECIDUOUS_FOREST);
    }

    static Holder<Biome> biome(MultiNoiseBiomeSource source, Climate.Sampler sampler, int x, int z) {
        Climate.TargetPoint p = sampler.sample(QuartPos.fromBlock(x), 0, QuartPos.fromBlock(z));
        return source.getNoiseBiome(new Climate.TargetPoint(p.temperature(), p.humidity(), p.continentalness(), p.erosion(), 0L, p.weirdness()));
    }
}
