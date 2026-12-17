package com.mechanical.capital;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;
import java.util.concurrent.atomic.AtomicLong;
import java.util.concurrent.atomic.AtomicReferenceArray;
import java.util.function.Consumer;

import org.jspecify.annotations.Nullable;

import com.mechanical.EarthBlocks;
import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalBlocks.ArrowLoopBlock;
import com.mechanical.capital.CapitalWall.Kind;
import com.mechanical.capital.CapitalWall.Tower;
import com.mechanical.worldgen.CapitalSite;
import com.mechanical.worldgen.StoneBridge;
import com.mechanical.worldgen.region.RegionCheck;
import com.mechanical.worldgen.region.RegionEngine;

import it.unimi.dsi.fastutil.ints.IntArrayList;
import it.unimi.dsi.fastutil.longs.Long2IntOpenHashMap;
import it.unimi.dsi.fastutil.longs.Long2ObjectOpenHashMap;
import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The Capital's wall round its city on real ground (docs/capital-plan.md): an irregular closed ring of straight curtains
 * between round towers, the curtains at any angle. Each curtain keeps one wall-walk height (the ground along it plus
 * {@link #HEIGHT}, and well over its highest point); the towers take up the steps between them. The wall stands on the
 * ground column by column with its footing three blocks down.
 *
 * <p>Made with the world ({@link CapitalFeature}): every height comes from the terrain generator, so each chunk's share is a
 * function of the seed alone, whatever order chunks generate in. The build is split into steps (a tower, a curtain, a
 * gatehouse...); a step is recorded once, its writes kept by chunk ({@link CapitalSink.Recorder}), and each chunk replays
 * its share of every step touching it, in build order. Nothing grows near the wall or inside it (the feature keeps the
 * decorations out), so nothing has to be cleared.
 *
 * <p>Curtain section across its line (s, outward positive, in layers of a four-connected digital line so that diagonal
 * runs never touch only at corners): layers 0..BODY-1 the body (0 inside, carrying the parados), BODY the parapet on
 * corbels with merlons, and from BODY outwards a battered foot stepping down four courses to the ground.
 */
public final class CapitalRing {
    /** The nominal size the plan is drawn at (docs/capital-plan.md, drawing 2: about 1170 across, the wall near 3,950 long). */
    public static final int FULL_RADIUS = 560;
    /** Wall walk over the ground along a curtain, the body's thickness, and the spacing of towers along the outline. */
    static final int HEIGHT = 40, BODY = 12, GAP = 72, GATE_PUSH = 9;
    /** How far out from the curtains' line nothing may grow: past the towers' feet (about 18) and a tree's crown leaning in. */
    static final int CLEAR = 42;
    /** Recorded steps kept at once (each a few hundred KB); one let go is recorded again if a chunk still needs it. */
    private static final int CACHE = 96;

    public record Ring(BlockPos centre, List<Tower> towers, int[] walks, int[] tops, int[] floors, List<Gate> gates, CapitalRing self) {}

    /** A gate: its passage's middle at (x, y, z) from the centre, y its floor; out the way it faces the field. */
    public record Gate(int x, int y, int z, Direction out) {}

    /** What the build needs of the ground, measured once (the first time a chunk of the Capital is made). */
    private record Heights(int[] walks, int[] tops, int[] floors, int[] avgs, List<Gate> gates, CapitalGround shaper) {}

    /** One piece of the build, with the world chunks it writes in. */
    record Step(LongOpenHashSet chunks, Consumer<Pen> run) {}

    private final BlockPos centre;
    private final long seed;
    private final ChunkGenerator gen;
    private final RandomState rs;
    private final LevelHeightAccessor heights;
    private final RegionEngine rivers;
    private final List<Tower> towers;
    private final List<Integer> gateAt;
    /** Per water gate (CapitalPlan.waterGates' order): the tower its curtain starts at. */
    private final List<Integer> waterAt;
    /** Per curtain i (tower i to i + 1): the angle of tower i round the centre, the angle the curtain spans, its inward normal. */
    private final double[] segAngle, segSpan, segNx, segNz;
    private final List<Step> steps;
    /** For each chunk the wall works in, its steps in build order. */
    private final Long2ObjectOpenHashMap<int[]> stepsAt = new Long2ObjectOpenHashMap<>();
    /** The chunks whose land is shaped to the plan, and those where nothing may grow (inside, the wall band, the gates). */
    private final LongOpenHashSet shaped = new LongOpenHashSet(), zone = new LongOpenHashSet();
    /** This world's decorations that put things on the land (lakes, boulders, small structures, springs, plants, trees, snow). */
    private final Set<PlacedFeature> surface = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
    /** Per step, once recorded: its chunks it writes nothing in (they need not wait for it). */
    private final AtomicReferenceArray<LongSet> idle;
    private volatile @Nullable Heights measured;
    private final Map<Integer, FutureTask<CapitalSink.Recorder>> recorded = new LinkedHashMap<>(16, 0.75F, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<Integer, FutureTask<CapitalSink.Recorder>> eldest) {
            return size() > CACHE;
        }
    };

    private static final AtomicLong CHUNKS = new AtomicLong(), CHUNK_NANOS = new AtomicLong(), STEPS = new AtomicLong(), STEP_NANOS = new AtomicLong();
    private static volatile @Nullable CapitalRing current;

    CapitalRing(WorldGenLevel level, BlockPos centre, int radius) {
        this.centre = new BlockPos(centre.getX(), 0, centre.getZ());
        this.seed = level.getSeed();
        this.gen = level.getLevel().getChunkSource().getGenerator();
        this.rs = level.getLevel().getChunkSource().randomState();
        this.heights = LevelHeightAccessor.create(level.getMinY(), level.getHeight());
        this.rivers = RegionEngine.of(RegionCheck.engineSeed(seed));
        Layout lay = layout(radius);
        towers = lay.towers();
        gateAt = lay.gateAt();
        waterAt = lay.waterAt();
        int n = towers.size();
        segAngle = new double[n];
        segSpan = new double[n];
        segNx = new double[n];
        segNz = new double[n];
        long full = Math.round(2 * Math.PI * 1e6);
        for (int i = 0; i < n; i++) {
            Tower a = towers.get(i), b = towers.get((i + 1) % n);
            segAngle[i] = Math.atan2(a.cz(), a.cx());
            segSpan[i] = Math.floorMod(Math.round((Math.atan2(b.cz(), b.cx()) - segAngle[i]) * 1e6), full) / 1e6;
            double l = Math.hypot(b.cx() - a.cx(), b.cz() - a.cz()), nx = -(b.cz() - a.cz()) / l, nz = (b.cx() - a.cx()) / l;
            if (nx * -a.cx() + nz * -a.cz() < 0) {
                nx = -nx;
                nz = -nz;
            }
            segNx[i] = nx;
            segNz[i] = nz;
        }
        Set<GenerationStep.Decoration> onLand = java.util.EnumSet.of(GenerationStep.Decoration.LAKES, GenerationStep.Decoration.LOCAL_MODIFICATIONS,
                GenerationStep.Decoration.SURFACE_STRUCTURES, GenerationStep.Decoration.FLUID_SPRINGS, GenerationStep.Decoration.VEGETAL_DECORATION,
                GenerationStep.Decoration.TOP_LAYER_MODIFICATION);
        for (var biome : gen.getBiomeSource().possibleBiomes()) {
            var bySteps = biome.value().getGenerationSettings().features();
            for (int s = 0; s < bySteps.size() && s < GenerationStep.Decoration.values().length; s++)
                if (onLand.contains(GenerationStep.Decoration.values()[s])) bySteps.get(s).forEach(f -> {
                    Feature type = f.value().feature().value();
                    if (!(type instanceof CapitalFeature) && !CapitalSite.runsInCapital(type)) surface.add(f.value());
                });
        }
        steps = steps();
        idle = new AtomicReferenceArray<>(steps.size());
        Map<Long, IntArrayList> at = new java.util.HashMap<>();
        for (int i = 0; i < steps.size(); i++)
            for (long c : steps.get(i).chunks()) at.computeIfAbsent(c, k -> new IntArrayList()).add(i);
        at.forEach((c, list) -> stepsAt.put((long) c, list.toIntArray()));
        int reach = (int) (radius * 1.2) + 2;
        for (long c : chunks(-reach, -reach, reach, reach)) {
            ChunkPos p = ChunkPos.unpack(c);
            if (inside(p.getMiddleBlockX() - this.centre.getX(), p.getMiddleBlockZ() - this.centre.getZ()) > -12) shaped.add(c);
        }
        // nothing grows within CLEAR of the line: tested at nine points a chunk, with the chunk's own reach to spare
        int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
        for (Tower t : towers) {
            x0 = Math.min(x0, t.cx());
            x1 = Math.max(x1, t.cx());
            z0 = Math.min(z0, t.cz());
            z1 = Math.max(z1, t.cz());
        }
        for (long c : chunks(x0 - CLEAR - 16, z0 - CLEAR - 16, x1 + CLEAR + 16, z1 + CLEAR + 16)) {
            ChunkPos p = ChunkPos.unpack(c);
            double best = Double.NEGATIVE_INFINITY;
            for (int i = 0; i <= 16; i += 8)
                for (int j = 0; j <= 16; j += 8)
                    best = Math.max(best, inside(p.getMinBlockX() + i - this.centre.getX(), p.getMinBlockZ() + j - this.centre.getZ()));
            if (best > -CLEAR - 12) zone.add(c);
        }
        for (int i : gateAt) zone.addAll(gateFrame(towers.get(i), towers.get((i + 1) % n), null).chunks());
        zone.addAll(shaped);
    }

    /** The Capital of the world being generated, made once per world; null where there is none (not the overworld, no roads). */
    static @Nullable CapitalRing of(WorldGenLevel level) {
        if (com.mechanical.worldgen.BareWorld.ON) return null;
        BlockPos site = CapitalSite.centre(level);
        if (site == null) return null;
        CapitalRing r = current;
        if (r != null && r.seed == level.getSeed() && r.centre.getX() == site.getX() && r.centre.getZ() == site.getZ()) return r;
        synchronized (CapitalRing.class) {
            r = current;
            if (r == null || r.seed != level.getSeed() || r.centre.getX() != site.getX() || r.centre.getZ() != site.getZ())
                current = r = new CapitalRing(level, site, FULL_RADIUS);
            return r;
        }
    }

    /** This world's Capital anew, nothing of it recorded or handed out yet, to build it again into the loaded world (CapitalRebuild); null where there is none. */
    static @Nullable CapitalRing fresh(ServerLevel level) {
        BlockPos site = CapitalSite.centre(level);
        return site == null ? null : new CapitalRing(level, site, FULL_RADIUS);
    }

    /** Every chunk the Capital writes in: its shaped land and the wall's steps. */
    LongSet chunks() {
        LongOpenHashSet all = new LongOpenHashSet(shaped);
        all.addAll(stepsAt.keySet());
        return all;
    }

    BlockPos centre() {
        return centre;
    }

    /** Builds a ring of about {@code radius} round {@code centre} (x, z) straight into a loaded world, with its guards. */
    public static Ring build(ServerLevel level, BlockPos centre, int radius) {
        CapitalRing r = new CapitalRing(level, centre, radius);
        CapitalSink.Live sink = new CapitalSink.Live(level);
        Heights h = r.heights();
        for (long c : r.shaped) h.shaper().shape(level, ChunkPos.unpack(c));
        for (Step st : r.steps) st.run().accept(r.new Pen(sink));
        sink.join();
        Ring ring = r.ring();
        CapitalGate.man(level, ring);
        return ring;
    }

    /** Whether decoration f may not be placed in chunk c: one that puts things on the land, inside the wall, within CLEAR of its line or on a gate's ground. */
    boolean keepsOut(PlacedFeature f, ChunkPos c) {
        return zone.contains(c.pack()) && surface.contains(f);
    }

    /**
     * Writes the Capital's share of chunk c into the world being generated: the land shaped to the plan, then every step
     * touching c in build order, then the guards whose post is in c. Each chunk is generated once, so each guard is set once.
     */
    boolean generate(WorldGenLevel level, ChunkPos c) {
        long key = c.pack();
        int[] mine = stepsAt.get(key);
        boolean shape = shaped.contains(key);
        if (mine == null && !shape) return false;
        long t0 = System.nanoTime();
        Heights h = heights();
        if (shape) h.shaper().shape(level, c);
        if (mine != null)
            for (int i : mine) {
                LongSet none = idle.get(i);
                if (none != null && none.contains(key)) continue;
                CapitalSink.Recorder r = recorded(i);
                var bucket = r.buckets.remove(key);
                if (bucket != null) bucket.apply(level, c);
                if (r.buckets.isEmpty()) synchronized (recorded) {
                    recorded.remove(i);
                }
            }
        CapitalGate.man(level, centre, h.gates(), c);
        // the other townspeople are not set out for now (spawn eggs only): call their Spawns.man here to turn them on
        long n = CHUNKS.incrementAndGet(), total = CHUNK_NANOS.addAndGet(System.nanoTime() - t0);
        if (n >= 64 && Long.bitCount(n) == 1)
            Mechanical.LOGGER.info("Capital: {} chunks made, {} ms each (recording included); {} steps recorded, {} ms each", n,
                    String.format("%.1f", total / 1e6 / n), STEPS.get(), String.format("%.0f", STEP_NANOS.get() / 1e6 / Math.max(1, STEPS.get())));
        return true;
    }

    /** Step i's writes, recorded by whichever thread asks first (the others wait for it), kept until every chunk has its share. */
    private CapitalSink.Recorder recorded(int i) {
        FutureTask<CapitalSink.Recorder> task;
        synchronized (recorded) {
            task = recorded.computeIfAbsent(i, k -> new FutureTask<>(() -> record(k)));
        }
        task.run();
        try {
            return task.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            synchronized (recorded) {
                recorded.remove(i, task);
            }
            throw new IllegalStateException("Capital step " + i + " failed", e.getCause());
        }
    }

    private CapitalSink.Recorder record(int i) {
        long t0 = System.nanoTime();
        Step st = steps.get(i);
        CapitalSink.Recorder r = new CapitalSink.Recorder(heights.getMinY(), st.chunks());
        st.run().accept(new Pen(r));
        LongOpenHashSet none = new LongOpenHashSet(st.chunks());
        none.removeAll(r.buckets.keySet());
        idle.set(i, none);
        if (r.lost > 0) Mechanical.LOGGER.warn("Capital step {} wrote {} blocks outside its chunks: they are left out", i, r.lost);
        STEPS.incrementAndGet();
        STEP_NANOS.addAndGet(System.nanoTime() - t0);
        return r;
    }

    /** The y at world x, z of the heightmap {@code type} as the terrain generator makes it (no features, no loaded chunk). */
    int height(int x, int z, Heightmap.Types type) {
        return gen.getBaseHeight(x, z, type, heights, rs);
    }

    /**
     * The y of the first free block over the land at (x, z) from the centre (under water: the bed): on and inside the
     * wall's line the land CapitalGround shapes to the plan, outside it the land as the terrain generator made it. Never
     * read from the world, so every chunk sees the same ground whenever it is made, and the wall stands on the city's
     * ground on its inner side and on the field's on its outer.
     */
    int ground(int x, int z) {
        int[] p = planPoint(x, z);
        if (p == null) return height(centre.getX() + x, centre.getZ() + z, Heightmap.Types.OCEAN_FLOOR_WG);
        return planWet(p) ? base() - CapitalGround.BED + 1 : base() + CapitalPlan.PLAN.level(p[0], p[1]) + 1;
    }

    /**
     * The plan's block standing for (x, z) on or inside the wall's line: itself, or where the plan's outline stops short
     * of the ring's line (rounding, a chord across a gate's corner), the nearest one in towards the middle. Null outside.
     */
    int @Nullable [] planPoint(int x, int z) {
        if (inside(x, z) < 0) return null;
        double r = Math.max(1, Math.hypot(x, z));
        for (int d = 0; d < 24; d++) {
            int px = (int) Math.round(x * (1 - d / r)), pz = (int) Math.round(z * (1 - d / r));
            if (CapitalPlan.PLAN.level(px, pz) >= 0) return new int[] {px, pz};
        }
        return null;
    }

    private static final int WATER = CapitalPlan.PLAN.kinds.indexOf("water"), PIER = CapitalPlan.PLAN.kinds.indexOf("pier"),
            BRIDGE = CapitalPlan.PLAN.kinds.indexOf("bridge");

    /** Whether the plan dug the city's river at plan block p (piers and bridges stand in it, built later). */
    static boolean planWet(int[] p) {
        int k = CapitalPlan.PLAN.kind(p[0], p[1]);
        return k == WATER || k == PIER || k == BRIDGE;
    }

    /** How far a water gate's walled basin runs out of the wall's line: past WALL_BAND, where the world's river draws again. */
    public static final int BASIN = 30;

    /** How far out of the wall's line the wall's foot and towers reach: no world river draws inside that. */
    private static final int WALL_BAND = 20;

    /** Whether no world river may draw at world x, z: inside the wall's line, or under the wall, its towers and their feet. */
    public boolean walled(int x, int z) {
        return zone.contains(ChunkPos.pack(x >> 4, z >> 4)) && inside(x - centre.getX(), z - centre.getZ()) > -WALL_BAND;
    }

    private volatile int base = Integer.MIN_VALUE;

    /**
     * The city's base: the river's line, the top of level 0. The median along the wall of the field's ground just outside
     * less the plan's level just inside, so the city meets the land round it as closely as the plan lets it (one fixed
     * offset for all of it); from the generator alone, like the rest of the ring's heights.
     */
    int base() {
        int b = base;
        if (b == Integer.MIN_VALUE) synchronized (this) {
            if ((b = base) == Integer.MIN_VALUE) base = b = measureBase();
        }
        return b;
    }

    private int measureBase() {
        RegionEngine.Capital c = rivers.capital();
        // the engine's own site: it laid the land round the walls to this ground (and led the world's river in at it)
        if (c.x() == centre.getX() && c.z() == centre.getZ() && c.ground() != Integer.MIN_VALUE) return c.ground();
        IntArrayList diffs = new IntArrayList();
        int n = towers.size(), off = 12;
        for (int i = 0; i < n; i++) {
            Tower a = towers.get(i), b = towers.get((i + 1) % n);
            double l = Math.hypot(b.cx() - a.cx(), b.cz() - a.cz());
            for (double t = 0; t <= l; t += 4) {
                double x = a.cx() + (b.cx() - a.cx()) * t / l, z = a.cz() + (b.cz() - a.cz()) * t / l;
                int[] in = planPoint((int) Math.round(x + segNx[i] * off), (int) Math.round(z + segNz[i] * off));
                if (in == null) continue;
                int field = height(centre.getX() + (int) Math.round(x - segNx[i] * off), centre.getZ() + (int) Math.round(z - segNz[i] * off),
                        Heightmap.Types.OCEAN_FLOOR_WG);
                diffs.add(field - 1 - CapitalPlan.PLAN.level(in[0], in[1]));
            }
        }
        if (diffs.isEmpty()) return 64;
        diffs.sort(null);
        return diffs.getInt(diffs.size() / 2);
    }

    /** Whether a river of the world runs through this ring: it is the seed's Capital and the engine found it a river. */
    private boolean river() {
        RegionEngine.Capital c = rivers.capital();
        return c.x() == centre.getX() && c.z() == centre.getZ() && c.base() != Integer.MIN_VALUE;
    }

    /**
     * The top water block over the land at world x, z, or MIN_VALUE: the sea's and lakes' as the generator makes them, a
     * river's as RiverWater fills it (to the engine's level, no higher than the ground of a dry neighbour).
     */
    int waterTop(int x, int z) {
        int floor = height(x, z, Heightmap.Types.OCEAN_FLOOR_WG), top = height(x, z, Heightmap.Types.WORLD_SURFACE_WG);
        if (top > floor) return top - 1;
        int[] w = new int[2];
        if (!rivers.water(x, z, w)) return Integer.MIN_VALUE;
        int t = w[0];
        for (Direction d : Direction.Plane.HORIZONTAL)
            if (!rivers.water(x + d.getStepX(), z + d.getStepZ(), w)) t = Math.min(t, height(x + d.getStepX(), z + d.getStepZ(), Heightmap.Types.OCEAN_FLOOR_WG) - 1);
        return t >= floor ? t : Integer.MIN_VALUE;
    }

    /** {@link StoneBridge#sample} from the generator: the top solid block per column along the line, then the water level. */
    private int[] sample(Direction.Axis axis, int x0, int z0, int length) {
        int[] out = new int[length + 1];
        int water = StoneBridge.DRY;
        for (int u = 0; u < length; u++) {
            int x = axis == Direction.Axis.X ? x0 + u : x0, z = axis == Direction.Axis.X ? z0 : z0 + u;
            out[u] = height(x, z, Heightmap.Types.OCEAN_FLOOR_WG) - 1;
            water = Math.max(water, waterTop(x, z));
        }
        out[length] = water;
        return out;
    }

    /** The ring's outline (the plan's wall line): its radius at angle a (radians, from +x towards +z) as a share of the nominal radius. */
    public static double radiusAt(double a) {
        return CapitalPlan.PLAN.radiusAt(a) / FULL_RADIUS;
    }

    /** The ring's plan (no terrain): the towers in order round it, the curtains with a gate, and those with a water gate. */
    record Layout(List<Tower> towers, List<Integer> gateAt, List<Integer> waterAt) {}

    /** How far along the wall either side of a gate's point (CapitalPlan) its towers stand, before they step back by GATE_PUSH. */
    static final int GATE_HALF = 36;

    /**
     * The towers along the plan's wall line, scaled to {@code radius}: a great tower on every corner, round ones between
     * at most about GAP apart (none on a water gate's curtain: the river passes there), and at each gate's corner two round
     * towers instead, the gate curtain between them.
     */
    static Layout layout(int radius) {
        CapitalPlan plan = CapitalPlan.PLAN;
        double k = radius / (double) FULL_RADIUS;
        int n = plan.wall.size();
        Set<Integer> gateCorners = new HashSet<>();
        for (CapitalPlan.Gate g : plan.gates) gateCorners.add(g.at());
        List<Tower> towers = new ArrayList<>();
        List<Integer> gateAt = new ArrayList<>();
        Integer[] waterAt = new Integer[plan.waterGates.size()];
        for (int i = 0; i < n; i++) {
            int[] a = plan.wall.get(i), b = plan.wall.get((i + 1) % n);
            double ax = a[0] * k, az = a[1] * k, l = Math.hypot(b[0] - a[0], b[1] - a[1]) * k, ux = (b[0] - a[0]) * k / l, uz = (b[1] - a[1]) * k / l;
            double from = gateCorners.contains(i) ? GATE_HALF : 0, to = gateCorners.contains((i + 1) % n) ? l - GATE_HALF : l;
            int m = Math.max(1, (int) Math.round((to - from) / GAP));
            for (int w = 0; w < waterAt.length; w++)
                if (plan.waterGates.get(w)[0] == i) {
                    waterAt[w] = towers.size();
                    m = 1;
                }
            for (int j = 0; j < m; j++) {
                double t = from + (to - from) * j / m;
                towers.add(new Tower((int) Math.round(ax + ux * t), (int) Math.round(az + uz * t), j == 0 && from == 0 ? Kind.BIG_GREAT : Kind.BIG_ROUND));
            }
            if (to < l) {
                gateAt.add(towers.size());
                towers.add(new Tower((int) Math.round(ax + ux * to), (int) Math.round(az + uz * to), Kind.BIG_ROUND));
            }
        }
        // the towers either side of a gate stand back from it, leaving the gatehouse room to stand alone
        int t = towers.size();
        for (int i : gateAt) {
            Tower a = towers.get(i), b = towers.get((i + 1) % t);
            double l = Math.hypot(b.cx() - a.cx(), b.cz() - a.cz()), ux = (b.cx() - a.cx()) / l, uz = (b.cz() - a.cz()) / l;
            towers.set(i, new Tower((int) Math.round(a.cx() - ux * GATE_PUSH), (int) Math.round(a.cz() - uz * GATE_PUSH), Kind.BIG_ROUND));
            towers.set((i + 1) % t, new Tower((int) Math.round(b.cx() + ux * GATE_PUSH), (int) Math.round(b.cz() + uz * GATE_PUSH), Kind.BIG_ROUND));
        }
        return new Layout(List.copyOf(towers), List.copyOf(gateAt), List.of(waterAt));
    }

    /**
     * The four land gates of a ring of this radius round (0, 0): for each, the point on the road just outside the gatehouse
     * and the way out, {x, z, dx, dz}. What the road network leads its roads to.
     */
    public static List<int[]> gateWays(int radius) {
        return gatePoints(radius, GateHouse.TOWER_FRONT + 3);
    }

    /**
     * Where each land gate's own road ends, {x, z, dx, dz} from the centre: straight out of the gate, its bends died away.
     * The world's roads begin exactly there (RoadNetwork's ports for the Capital), at the height both take from the
     * generator's ground at that column, heading the same way, so the gate's road runs on into the world's.
     */
    public static List<int[]> roadEnds(int radius) {
        return gatePoints(radius, GateHouse.END);
    }

    /** Where each land gate's floor is taken, {x, z, dx, dz} from the centre: the city's ground just inside its core (gateFloor). */
    public static List<int[]> gateInsides(int radius) {
        return gatePoints(radius, -(GateHouse.CORE_V + 1));
    }

    private static List<int[]> gatePoints(int radius, int far) {
        Layout l = layout(radius);
        List<int[]> out = new ArrayList<>();
        int n = l.towers().size();
        for (int i : l.gateAt()) {
            Tower a = l.towers().get(i), b = l.towers().get((i + 1) % n);
            int[] g = gateMid(a, b);
            Direction d = Direction.from2DDataValue(g[2]);
            out.add(new int[] {g[0] + d.getStepX() * far, g[1] + d.getStepZ() * far, d.getStepX(), d.getStepZ()});
        }
        return out;
    }

    /** A gate's middle on the wall line between towers a and b, and its outward facing as a 2D data value. */
    private static int[] gateMid(Tower a, Tower b) {
        int mx = (int) Math.round((a.cx() + b.cx()) / 2.0), mz = (int) Math.round((a.cz() + b.cz()) / 2.0);
        double nx = b.cz() - a.cz(), nz = -(b.cx() - a.cx());
        if (nx * mx + nz * mz < 0) {
            nx = -nx;
            nz = -nz;
        }
        return new int[] {mx, mz, cardinal(nx, nz).get2DDataValue()};
    }

    /** The ring with its heights (measured from the generator the first time). */
    Ring ring() {
        Heights h = heights();
        return new Ring(centre, towers, h.walks(), h.tops(), h.floors(), h.gates(), this);
    }

    private Heights heights() {
        Heights h = measured;
        if (h == null) synchronized (this) {
            if ((h = measured) == null) measured = h = measure();
        }
        return h;
    }

    /**
     * Each curtain's walk: HEIGHT over the field's ground along it, and well over the higher of the field's and the city's
     * ground either side of it. Each tower's floor (its lowest ground) and top, the gates' floors.
     */
    private Heights measure() {
        long t0 = System.nanoTime();
        int n = towers.size(), off = BODY;
        int[] walks = new int[n], tops = new int[n], floors = new int[n], avgs = new int[n];
        for (int i = 0; i < n; i++) {
            Tower a = towers.get(i), b = towers.get((i + 1) % n);
            double l = Math.hypot(b.cx() - a.cx(), b.cz() - a.cz()), sum = 0;
            int max = Integer.MIN_VALUE, count = 0;
            for (double t = 0; t <= l; t += 1) {
                double x = a.cx() + (b.cx() - a.cx()) * t / l, z = a.cz() + (b.cz() - a.cz()) * t / l;
                int field = ground((int) Math.round(x - segNx[i] * off), (int) Math.round(z - segNz[i] * off));
                int city = ground((int) Math.round(x + segNx[i] * off), (int) Math.round(z + segNz[i] * off));
                sum += field;
                count++;
                max = Math.max(max, Math.max(field, city));
            }
            avgs[i] = (int) Math.round(sum / count);
            walks[i] = Math.max(avgs[i] + HEIGHT, max + HEIGHT / 2);
        }
        for (int i = 0; i < n; i++) {
            Tower t = towers.get(i);
            int r = (int) Math.ceil(t.kind().size), low = Integer.MAX_VALUE;
            for (int x = t.cx() - r; x <= t.cx() + r; x++)
                for (int z = t.cz() - r; z <= t.cz() + r; z++) if (t.in(x, z, 0)) low = Math.min(low, ground(x, z));
            floors[i] = low;
            tops[i] = Math.max(walks[i], walks[(i + n - 1) % n]) + (t.kind() == Kind.BIG_GREAT ? 14 : 9);
        }
        List<Gate> gates = new ArrayList<>();
        for (int i : gateAt) {
            int[] g = gateMid(towers.get(i), towers.get((i + 1) % n));
            Direction out = Direction.from2DDataValue(g[2]);
            gates.add(new Gate(g[0], gateFloor(g[0], g[1], out), g[1], out));
        }
        CapitalGround shaper = new CapitalGround(this, centre);
        Mechanical.LOGGER.info("Capital at {} {}: {} towers, {} steps, heights measured in {} ms", centre.getX(), centre.getZ(), n, steps.size(),
                (System.nanoTime() - t0) / 1_000_000);
        return new Heights(walks, tops, floors, avgs, List.copyOf(gates), shaper);
    }

    /**
     * A gate's floor, for the gate in the wall's line at (mx, mz) facing out: the city's ground just inside the gate's
     * core, so the way in runs level into the town; the land outside was laid to it (the region engine's apron), and the
     * gate eases what little is left onto it.
     */
    private int gateFloor(int mx, int mz, Direction out) {
        return ground(mx - out.getStepX() * (GateHouse.CORE_V + 1), mz - out.getStepZ() * (GateHouse.CORE_V + 1));
    }

    /** The world chunks over the box x0..x1, z0..z1 (from the centre). */
    LongOpenHashSet chunks(int x0, int z0, int x1, int z1) {
        LongOpenHashSet out = new LongOpenHashSet();
        for (int cx = (centre.getX() + x0) >> 4; cx <= (centre.getX() + x1) >> 4; cx++)
            for (int cz = (centre.getZ() + z0) >> 4; cz <= (centre.getZ() + z1) >> 4; cz++) out.add(ChunkPos.pack(cx, cz));
        return out;
    }

    private LongOpenHashSet around(Tower t, int r) {
        return chunks(t.cx() - r, t.cz() - r, t.cx() + r, t.cz() + r);
    }

    private LongOpenHashSet along(Tower a, Tower b, int r) {
        return chunks(Math.min(a.cx(), b.cx()) - r, Math.min(a.cz(), b.cz()) - r, Math.max(a.cx(), b.cx()) + r, Math.max(a.cz(), b.cz()) + r);
    }

    /** The build in steps: the towers, the curtains, the fires, the gatehouses, then doors, windows and banners. */
    private List<Step> steps() {
        int n = towers.size();
        List<Step> st = new ArrayList<>();
        for (int k = 0; k < n; k++) {
            int i = k;
            st.add(new Step(around(towers.get(i), 20), p -> {
                Heights h = heights();
                List<Integer> fl = new ArrayList<>(List.of(h.walks()[i], h.walks()[(i + n - 1) % n]));
                for (int y = h.floors()[i] + 10; y < h.tops()[i] - 4; y += 10) fl.add(y); // storeys every ten blocks
                p.w.moss = mossLine(h.floors()[i] + 3);
                p.w.grime = mossLine(p.w.moss + 8);
                p.w.tower(towers.get(i), h.floors()[i], fl.stream().mapToInt(Integer::intValue).toArray(), h.tops()[i], p::ground);
                p.foot(towers.get(i));
                p.towerBands(towers.get(i), Math.min(h.walks()[i], h.walks()[(i + n - 1) % n]));
            }));
        }
        for (int k = 0; k < n; k++) {
            int i = k;
            st.add(new Step(along(towers.get(i), towers.get((i + 1) % n), 24),
                    p -> p.curtain(towers.get(i), towers.get((i + 1) % n), heights().walks()[i], heights().avgs()[i])));
        }
        for (int k = 0; k < n; k++) {
            int i = k;
            if (towers.get(i).kind() == Kind.BIG_ROUND) st.add(new Step(around(towers.get(i), 4), p -> p.beacon(towers.get(i), heights().tops()[i])));
        }
        for (int i : gateAt) {
            Tower a = towers.get(i), b = towers.get((i + 1) % n);
            st.add(new Step(gateFrame(a, b, null).chunks(), p -> gateFrame(a, b, p).build(heights().walks()[i])));
        }
        if (river())
            for (int k = 0; k < waterAt.size(); k++) {
                int i = waterAt.get(k);
                WaterGate g = new WaterGate(towers.get(i), towers.get((i + 1) % n), CapitalPlan.PLAN.waterGateLines.get(k));
                st.add(new Step(g.chunks(), p -> g.build(p, heights().walks()[i])));
            }
        for (int k = 0; k < n; k++) {
            int i = k;
            st.add(new Step(around(towers.get(i), 16), p -> {
                Heights h = heights();
                Tower t = towers.get(i);
                p.door(t, towers.get((i + 1) % n), h.walks()[i]);
                p.door(t, towers.get((i + n - 1) % n), h.walks()[(i + n - 1) % n]);
                p.openings(t, h.floors()[i], h.tops()[i]);
                p.banner(t, h.tops()[i]);
            }));
        }
        for (CapitalCastle.Part part : CapitalCastle.parts()) // the King's castle on its terraces, after the wall
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalMageGuild.parts()) // the Magic Guild on its hill
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalArcheryGuild.parts()) // the Archery Guild and its range
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalMeleeGuild.parts()) // the Melee Guild and its yard
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalCathedral.parts()) // the Cathedral
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalTemple.parts()) // the Temple and its park
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalLibrary.parts()) // the Library in its walls
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalSquare.parts()) // the Great Square
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalMarket.parts()) // the Market Hall
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalCrafts.parts()) // the Craft Streets
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalEastMarket.parts()) // the East Craft Market
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalBank.parts()) // the Bank
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalOrders.parts()) // the Order Hall
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalArena.parts()) // the Arena
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalInns.parts()) // the inns
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalBarracks.parts()) // the barracks
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalPrison.parts()) // the gaol
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalStables.parts()) // the stables
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalNobles.parts()) // the noble quarter
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalSlum.parts()) // the slum
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalForecourt.parts()) // the forecourt outside the south gate, on the field's own ground
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> {
                CapitalCastle c = new CapitalCastle(p.w, base());
                c.ground = p::ground;
                part.build().accept(c);
            }));
        for (CapitalCastle.Part part : CapitalCatacombs.parts()) // the catacombs under the Cathedral's parvis, after the parvis
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        for (CapitalCastle.Part part : CapitalSewers.parts()) // the sewers and the Thieves' Market, last: under the streets, the slum and the bank
            st.add(new Step(chunks(part.x0(), part.z0(), part.x1(), part.z1()), p -> part.build().accept(new CapitalCastle(p.w, base()))));
        return List.copyOf(st);
    }

    /**
     * How far (x, z) from the centre lies inside the ring's curtains: the distance in from the line between the two towers
     * either side of it (negative outside).
     */
    double inside(int x, int z) {
        double ang = Math.atan2(z, x);
        long full = Math.round(2 * Math.PI * 1e6);
        for (int i = 0; i < towers.size(); i++) {
            if (Math.floorMod(Math.round((ang - segAngle[i]) * 1e6), full) / 1e6 > segSpan[i]) continue;
            Tower a = towers.get(i);
            return (x - a.cx()) * segNx[i] + (z - a.cz()) * segNz[i];
        }
        return -1;
    }

    /** Whether (x, z) from the centre lies under the wall's masonry or near a tower's foot: no earthwork digs there. */
    private boolean underWall(int x, int z) {
        if (inside(x, z) > -13) return true; // the curtain and its battered foot
        for (Tower t : towers) if (Math.abs(x - t.cx()) < 24 && Math.abs(z - t.cz()) < 24 && t.in(x, z, 5)) return true;
        return false;
    }

    /**
     * The first y at or over {@code y} where the mossy ashlar can stop on a course joint: the ashlar picture's courses
     * meet block edges everywhere but below y % 8 == 3 and 6, so the weathered foot ends in one clean line.
     */
    static int mossLine(int y) {
        while (Math.floorMod(y, 8) == 3 || Math.floorMod(y, 8) == 6) y++;
        return y;
    }

    private boolean inTower(int x, int z) {
        for (Tower t : towers) if (Math.abs(x - t.cx()) <= 15 && Math.abs(z - t.cz()) <= 15 && t.in(x, z, 0)) return true;
        return false;
    }

    /** The heights of the string courses for a walk at y {@code walk}: fourteen and twenty-eight below it. */
    private static int[] bands(int walk) {
        return new int[] {walk - 14, walk - 28};
    }

    /** Which ring round tower t (x, z) is in: 0 the tower, 1 the first ring out, ... 5 beyond its foot. */
    private static int ring(Tower t, int x, int z) {
        for (int i = 0; i <= 4; i++) if (t.in(x, z, i)) return i;
        return 5;
    }

    /**
     * Which way a ledge stair at (x, z) faces, (ix, iz) the way in to the wall: along the main axis where the next block
     * in that way ranks further in, else along the other. On a slanted line the corner stairs so turn, and the join pass
     * makes each pair one stepped edge instead of one stair standing in front of another.
     */
    private static Direction ledge(int x, int z, double ix, double iz, java.util.function.IntBinaryOperator rank) {
        Direction main = cardinal(ix, iz);
        Direction other = Math.abs(ix) > Math.abs(iz) ? (iz > 0 ? Direction.SOUTH : Direction.NORTH) : (ix > 0 ? Direction.EAST : Direction.WEST);
        return rank.applyAsInt(x + main.getStepX(), z + main.getStepZ()) < rank.applyAsInt(x, z) ? main : other;
    }

    private static Direction cardinal(double x, double z) {
        return Math.abs(x) > Math.abs(z) ? (x > 0 ? Direction.EAST : Direction.WEST) : (z > 0 ? Direction.SOUTH : Direction.NORTH);
    }

    /** Which layer of the curtain from a (0 the inner face, BODY the parapet line) column x, z is in. */
    private static int layerAt(int x, int z, Tower a, double nx, double nz, double k) {
        return (int) Math.floor(((x - a.cx()) * nx + (z - a.cz()) * nz) / k + BODY / 2.0);
    }

    private GateHouse gateFrame(Tower a, Tower b, @Nullable Pen p) {
        int[] g = gateMid(a, b);
        return new GateHouse(p, g[0], g[1], Direction.from2DDataValue(g[2]));
    }

    /** The ground under a trodden strip or a gate's earth road: grass, dirt or podzol. */
    private static final CapitalSink.When EARTH = (level, p) -> {
        BlockState s = level.getBlockState(p);
        return s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.PODZOL);
    };

    /** An empty or loose block: where a cut's floor would hang over a cave. */
    private static final CapitalSink.When HOLLOW = (level, p) -> !level.getBlockState(p).isSolid();

    /** The natural ground a gate's road is laid on. */
    private static boolean roadBed(BlockState s) {
        return s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.DIRT) || s.is(Blocks.PODZOL) || s.is(Blocks.COARSE_DIRT) || s.is(Blocks.GRAVEL) || s.is(Blocks.SAND)
                || s.is(Blocks.MOSS_BLOCK) || s.is(Blocks.ROOTED_DIRT);
    }

    /** One run of a step: its writes go to the sink, its lookups of the ground are kept for the run. */
    final class Pen {
        final CapitalWall w;
        private final Long2IntOpenHashMap grounds = new Long2IntOpenHashMap(), waters = new Long2IntOpenHashMap();

        Pen(CapitalSink sink) {
            w = new CapitalWall(sink, centre, 0); // x, z from the centre; y absolute
            grounds.defaultReturnValue(Integer.MIN_VALUE);
            waters.defaultReturnValue(Integer.MAX_VALUE);
        }

        int ground(int x, int z) {
            long k = ((long) x << 32) ^ (z & 0xffffffffL);
            int g = grounds.get(k);
            if (g == Integer.MIN_VALUE) grounds.put(k, g = CapitalRing.this.ground(x, z));
            return g;
        }

        /** Whether water stands over the ground at (x, z) from the centre (inside the wall: only the plan's river). */
        boolean wet(int x, int z) {
            long k = ((long) x << 32) ^ (z & 0xffffffffL);
            int t = waters.get(k);
            if (t == Integer.MAX_VALUE) {
                int[] p = planPoint(x, z);
                t = p != null ? (planWet(p) ? Integer.MAX_VALUE - 1 : Integer.MIN_VALUE) : waterTop(centre.getX() + x, centre.getZ() + z);
                waters.put(k, t);
            }
            return t >= ground(x, z);
        }

        /** The curtain's string courses carried round the tower: a drip ledge one out, where it clears the battered foot. */
        void towerBands(Tower t, int walk) {
            BlockState copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
            int r = (int) Math.ceil(t.kind().size) + 1;
            for (int x = t.cx() - r; x <= t.cx() + r; x++)
                for (int z = t.cz() - r; z <= t.cz() + r; z++) {
                    if (ring(t, x, z) != 1) continue;
                    Direction face = ledge(x, z, t.cx() - x, t.cz() - z, (xx, zz) -> ring(t, xx, zz));
                    for (int y : bands(walk)) if (y > ground(x, z) + 5) w.set(x, y, z, CapitalWall.stairs(copingStairs, face, true));
                }
        }

        /**
         * The y of tower t's battered foot's stair at (x, z) (MIN_VALUE off it): a course down from the tower for every ring
         * out, all from the ground at the tower's face on that side, so a slope never lays two courses on one level.
         */
        private int footLevel(Tower t, int x, int z) {
            int ring = ring(t, x, z);
            if (ring < 1 || ring > 4) return Integer.MIN_VALUE;
            double dx = x - t.cx(), dz = z - t.cz(), l = Math.hypot(dx, dz), r = t.kind().size + 0.5;
            return ground(t.cx() + (int) Math.round(dx / l * r), t.cz() + (int) Math.round(dz / l * r)) + 4 - ring;
        }

        /** A battered foot round the tower like the curtain's: three courses stepping out and down to the ground. */
        void foot(Tower t) {
            BlockState copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
            int r = (int) Math.ceil(t.kind().size) + 4;
            for (int x = t.cx() - r; x <= t.cx() + r; x++)
                for (int z = t.cz() - r; z <= t.cz() + r; z++) {
                    int top = footLevel(t, x, z), g = ground(x, z);
                    if (top < g) continue; // off the foot, or under rising ground
                    for (int y = g - 3; y < top; y++) w.set(x, y, z, CapitalWall.ashlar());
                    w.set(x, top, z, CapitalWall.stairs(copingStairs, ledge(x, z, t.cx() - x, t.cz() - z, (xx, zz) -> ring(t, xx, zz)), false));
                }
        }

        /**
         * The curtain from tower a to tower b, its walk at y {@code walk}, the ground along it about {@code base}. The lower
         * wall is laid grimy and its foot mossy, each bay between buttresses to its own height (the change of height hidden
         * in the buttress's corner).
         */
        void curtain(Tower a, Tower b, int walk, int base) {
            Set<Integer> fires = new HashSet<>(), sconces = new HashSet<>();
            double l = Math.hypot(b.cx() - a.cx(), b.cz() - a.cz()), ux = (b.cx() - a.cx()) / l, uz = (b.cz() - a.cz()) / l;
            double nx = uz, nz = -ux;
            if (nx * (a.cx() + b.cx()) + nz * (a.cz() + b.cz()) < 0) {
                nx = -nx;
                nz = -nz;
            }
            double k = Math.abs(nx) + Math.abs(nz);
            Direction outward = cardinal(nx, nz), inward = outward.getOpposite();
            BlockState coping = CapitalBlocks.COPING.get().defaultBlockState(), copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
            BlockState corbel = CapitalBlocks.CORBEL.get().defaultBlockState().setValue(CapitalBlocks.Facing.FACING, outward);
            BlockState loop = CapitalBlocks.ARROW_LOOP.get().defaultBlockState();
            int m = BODY + 10;
            int x0 = Math.min(a.cx(), b.cx()) - m, x1 = Math.max(a.cx(), b.cx()) + m, z0 = Math.min(a.cz(), b.cz()) - m, z1 = Math.max(a.cz(), b.cz()) + m;
            for (int x = x0; x <= x1; x++)
                for (int z = z0; z <= z1; z++) {
                    double dx = x - a.cx(), dz = z - a.cz(), t = dx * ux + dz * uz;
                    if (t < 0 || t > l) continue;
                    int layer = layerAt(x, z, a, nx, nz, k);
                    if (layer < 0 || layer > BODY + 6) continue;
                    if (inTower(x, z)) continue;
                    int g = ground(x, z);
                    int along = (int) Math.floor(t * k);
                    // buttresses three wide every 24 along, kept clear of the towers; arrow loops midway between them
                    double clearA = a.kind().size + 5, clearB = b.kind().size + 5;
                    int bay = Math.floorMod(along, 24);
                    boolean free = t > clearA && t < l - clearB;
                    boolean buttress = free && bay < 3, loopHere = free && bay == 13;
                    int j = free && layer >= BODY - 1 ? Math.floorDiv(along, 24) : -1;
                    long hash = (j * 0x9E3779B97F4A7C15L + a.cx() * 31L + a.cz()) * 0xBF58476D1CE4E5B9L;
                    w.moss = mossLine(base + 2 + (int) ((hash >>> 40) % 6));
                    w.grime = mossLine(w.moss + 6 + (int) ((hash >>> 50) % 6));
                    if (layer < BODY) {
                        for (int y = g - 3; y <= walk; y++) w.set(x, y, z, CapitalWall.ashlar());
                        if (layer == 0) w.set(x, walk + 1, z, coping);
                        if (layer == BODY - 2 && free && Math.floorMod(along, 12) == 6 && fires.add(Math.floorDiv(along, 12)))
                            w.set(x, walk + 1, z, CapitalBlocks.BRAZIER.get().defaultBlockState()); // a fire by the parapet every half bay
                        if (layer == BODY - 1 && loopHere)
                            for (int y0 : new int[] {walk - 8, walk - 22})
                                if (y0 > g + 6) for (int y = y0; y < y0 + 3; y++) w.set(x, y, z, loop.setValue(ArrowLoopBlock.FACING, outward));
                        continue;
                    }
                    if (layer >= BODY + 4) { // a trodden strip of gravel and bare earth along the foot
                        long h = (x * 341873128712L ^ z * 132897987541L) & 15;
                        if (layer == BODY + 4 || h < 7)
                            w.setIf(x, g - 1, z, (h & 1) == 0 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState(), EARTH);
                        continue;
                    }
                    if (buttress && layer <= BODY + 1) {
                        // a buttress: one out up to the corbels, two out to half height, each set-off weathered with a stair
                        int up = layer == BODY ? walk - 1 : g + (walk - g) / 2;
                        for (int y = g - 3; y < up; y++) w.set(x, y, z, CapitalWall.ashlar());
                        w.set(x, up, z, layer == BODY ? CapitalWall.ashlar() : CapitalWall.stairs(copingStairs, inward, false));
                        // a fire basket on the buttress's face above the set-off, hung only where the wall behind is the buttress
                        int sy = walk - 9;
                        if (layer == BODY + 1 && bay == 1 && sy > up + 2 && layerAt(x + inward.getStepX(), z + inward.getStepZ(), a, nx, nz, k) == BODY
                                && sconces.add(Math.floorDiv(along, 24)))
                            w.set(x, sy, z, CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.SconceBlock.FACING, outward));
                        if (layer == BODY + 1) continue;
                    } else {
                        // the battered foot: three courses at the parapet's line, stepping down to one stair on the ground, all
                        // from the ground at the parapet's line behind (on a slope no two courses lie level); where a tower's foot
                        // stands as high it is left, so the two feet meet as one
                        int d = layer - BODY, top = ground((int) Math.round(x - nx * k * d), (int) Math.round(z - nz * k * d)) + 3 - d;
                        double fnx = nx, fnz = nz;
                        Direction face = ledge(x, z, -nx, -nz, (xx, zz) -> inTower(xx, zz) ? Integer.MIN_VALUE : layerAt(xx, zz, a, fnx, fnz, k));
                        if (top >= g && Math.max(footLevel(a, x, z), footLevel(b, x, z)) < top) {
                            for (int y = g - 3; y < top; y++) w.set(x, y, z, CapitalWall.ashlar());
                            w.set(x, top, z, CapitalWall.stairs(copingStairs, face, false));
                        }
                        if (layer == BODY && ring(a, x, z) > 1 && ring(b, x, z) > 1) // string courses, the towers' own round them
                            for (int y : bands(walk)) if (y > g + 5) w.set(x, y, z, CapitalWall.stairs(copingStairs, face, true));
                    }
                    if (layer == BODY) {
                        w.set(x, walk, z, corbel);
                        boolean embrasure = Math.floorMod(along, 3) == 2;
                        w.set(x, walk + 1, z, embrasure ? coping : CapitalWall.ashlar());
                        if (!embrasure) {
                            w.set(x, walk + 2, z, CapitalWall.merlon(outward));
                            w.set(x, walk + 3, z, CapitalWall.merlon(outward));
                        }
                    }
                }
        }

        /**
         * A signal fire on the round tower's roof, standing clear above the merlons so it is seen far off: a brazier on a
         * plinth of ashlar three by three, capped with coping, stepped down on each side with a stair.
         */
        void beacon(Tower t, int top) {
            BlockState coping = CapitalBlocks.COPING.get().defaultBlockState(), steps = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
            for (int x = -1; x <= 1; x++)
                for (int z = -1; z <= 1; z++) {
                    for (int y = top + 1; y <= top + 2; y++) w.set(t.cx() + x, y, t.cz() + z, CapitalWall.ashlar());
                    w.set(t.cx() + x, top + 3, t.cz() + z, coping);
                }
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int s = -1; s <= 1; s++) {
                    Direction side = d.getClockWise();
                    w.set(t.cx() + d.getStepX() * 2 + side.getStepX() * s, top + 1, t.cz() + d.getStepZ() * 2 + side.getStepZ() * s,
                            CapitalWall.stairs(steps, d.getOpposite(), false));
                }
            // a great fire: one brazier raised in the middle, four round it on the plinth's corners
            for (int x = -1; x <= 1; x += 2)
                for (int z = -1; z <= 1; z += 2) w.set(t.cx() + x, top + 4, t.cz() + z, CapitalBlocks.BRAZIER.get().defaultBlockState());
            w.set(t.cx(), top + 4, t.cz(), coping);
            w.set(t.cx(), top + 5, t.cz(), CapitalBlocks.BRAZIER.get().defaultBlockState());
        }

        /** A great banner of the Capital Emblem down the tower's face away from the centre, hung under the crown's corbels. */
        void banner(Tower t, int top) {
            Direction f = cardinal(t.cx(), t.cz());
            int x = t.cx(), z = t.cz();
            while (t.in(x, z, 0)) {
                x += f.getStepX();
                z += f.getStepZ();
            }
            w.set(x, top - 1, z, CapitalBlocks.BANNER.get().defaultBlockState().setValue(CapitalBlocks.BannerBlock.FACING, f));
        }

        /** A passage three wide and three high through tower t at the walk height towards tower b. */
        void door(Tower t, Tower b, int walk) {
            double l = Math.hypot(b.cx() - t.cx(), b.cz() - t.cz()), ux = (b.cx() - t.cx()) / l, uz = (b.cz() - t.cz()) / l;
            int r = (int) Math.ceil(t.kind().size);
            for (int x = t.cx() - r; x <= t.cx() + r; x++)
                for (int z = t.cz() - r; z <= t.cz() + r; z++) {
                    double dx = x - t.cx(), dz = z - t.cz();
                    if (!t.in(x, z, 0) || dx * ux + dz * uz < 0 || Math.abs(dx * uz - dz * ux) > 1.0) continue;
                    for (int y = walk + 1; y <= walk + 3; y++) w.set(x, y, z, Blocks.AIR.defaultBlockState());
                }
        }

        /** Arrow loops low down and a window on each storey up to the top, on the side facing away from the centre. */
        void openings(Tower t, int floor, int top) {
            Direction f = cardinal(t.cx(), t.cz());
            BlockState window = CapitalBlocks.WINDOW.get().defaultBlockState(), lit = CapitalBlocks.WINDOW_LIT.get().defaultBlockState();
            BlockState loop = CapitalBlocks.ARROW_LOOP.get().defaultBlockState();
            int[] offs = t.kind() == Kind.BIG_GREAT ? new int[] {-4, 0, 4} : new int[] {-3, 3};
            for (int off : offs) w.opening(t, f, off, floor + 2, 3, loop);
            // about two rooms in three have someone in them: their windows glow
            for (int y = floor + 13; y <= top - 4; y += 10)
                for (int off : offs) {
                    if (off == 0 && y + 1 >= top - CapitalBlocks.BannerBlock.LENGTH) continue; // behind the banner
                    long h = (t.cx() * 73856093L ^ t.cz() * 19349663L ^ y * 83492791L ^ off * 2654435761L) & 0xFFFF;
                    w.opening(t, f, off, y, 2, h % 3 != 0 ? lit : window);
                }
        }
    }

    /**
     * A gatehouse astride a curtain, square to the compass (the curtain, lying near that way, ends inside it), after the
     * old town gates: two tall square towers flank the way in and stand three out past the gate front between them. The
     * towers' faces are sunk in tall pointed panels holding their windows, a string course runs round them at the walk,
     * and their tops stand out on corbels under battlements, a steep slate pyramid raised over each on posts with a
     * pennant at the point. Between them the lower gate front carries its parapet on corbels with a slate gable behind;
     * the way in is a deep pointed porch, the arch inside it framed in dressed stone with the portcullis just behind.
     * Behind, the gatehouse runs on through the wall to a second arch on the town side. The wall walk passes through it in
     * a corridor with doors into the towers' guard rooms and a passage forward to the windlass room over the arch. In
     * local terms u runs along the wall and v out to the field, both from the passage's middle at the wall's line.
     * Without a pen it only knows where it stands (its chunks).
     */
    private final class GateHouse {
        static final int ROAD = 120, END = ROAD - 8, HALF = 5, HIGH = 15, CORE_U = 20, CORE_V = 7, MID_U = 7, FRONT = 16,
                GRILLE_V = 13, TOWER_IN = 8, TOWER_FRONT = 19, TOWER_C = 14, TOWER_R = 6, RISE = 22;
        /** How far either side of the middle its work reaches: the gatehouse, its ground eased onto the land, its road's bends. */
        static final int REACH = 48;
        final @Nullable Pen p;
        final CapitalWall w;
        final int mx, mz;
        final Direction out, along;
        /** The ground the gatehouse laid on the field side (forecourt, ease, bank), by column (u, v). */
        final Map<Long, Integer> eased = new java.util.HashMap<>();
        /** The forecourt's wall columns, by (u, v). */
        final Set<Long> court = new HashSet<>();

        GateHouse(@Nullable Pen p, int mx, int mz, Direction out) {
            this.p = p;
            this.w = p == null ? null : p.w;
            this.mx = mx;
            this.mz = mz;
            this.out = out;
            this.along = out.getClockWise();
        }

        int x(int u, int v) {
            return mx + along.getStepX() * u + out.getStepX() * v;
        }

        int z(int u, int v) {
            return mz + along.getStepZ() * u + out.getStepZ() * v;
        }

        void set(int u, int y, int v, BlockState s) {
            w.set(x(u, v), y, z(u, v), s);
        }

        int ground(int u, int v) {
            return p.ground(x(u, v), z(u, v));
        }

        /** Whether water stands over the ground at (u, v). */
        boolean wet(int u, int v) {
            return p.wet(x(u, v), z(u, v));
        }

        /** The world direction of a local step. */
        Direction dir(int du, int dv) {
            return du > 0 ? along : du < 0 ? along.getOpposite() : dv > 0 ? out : out.getOpposite();
        }

        boolean tower(int u, int v) {
            int a = Math.abs(u);
            return a >= TOWER_IN && a <= CORE_U && v >= CORE_V && v <= TOWER_FRONT;
        }

        /** The masonry up to the low roof: through the wall, over the gate, and the towers' feet. */
        boolean low(int u, int v) {
            return Math.abs(u) <= CORE_U && Math.abs(v) <= CORE_V || tower(u, v) || Math.abs(u) <= MID_U && v >= CORE_V && v <= FRONT;
        }

        /** The first y over the passage at column u: a pointed head rising five over its springing. */
        int head(int g0, int u) {
            return Math.abs(u) > HALF ? g0 + HIGH : g0 + HIGH + (int) Math.round(5.0 * Math.max(0, 1 - Math.abs(u) / (HALF + 0.5)));
        }

        /** The same for the porch in front of the arch, wider and higher. */
        int porch(int g0, int u) {
            return Math.abs(u) > MID_U ? g0 + HIGH + 3 : g0 + HIGH + 3 + (int) Math.round(5.0 * Math.max(0, 1 - Math.abs(u) / (MID_U + 0.5)));
        }

        /** The chunks the gatehouse, its road out and its bridge work in. */
        LongOpenHashSet chunks() {
            int x0 = Math.min(x(-REACH, -ROAD), x(REACH, ROAD)), x1 = Math.max(x(-REACH, -ROAD), x(REACH, ROAD));
            int z0 = Math.min(z(-REACH, -ROAD), z(REACH, ROAD)), z1 = Math.max(z(-REACH, -ROAD), z(REACH, ROAD));
            return CapitalRing.this.chunks(x0, z0, x1, z1);
        }

        /** A square course of a pyramid roof at y, half-size rk round world cx, cz: stairs facing in round its edge (if given). */
        void course(int cx, int cz, int rk, int y, BlockState slate, BlockState edge) {
            for (int x = cx - rk; x <= cx + rk; x++)
                for (int z = cz - rk; z <= cz + rk; z++) {
                    boolean e = edge != null && rk > 0 && Math.max(Math.abs(x - cx), Math.abs(z - cz)) == rk;
                    w.set(x, y, z, e ? CapitalWall.stairs(edge, CapitalWall.out(x, z, cx, cz).getOpposite(), false) : slate);
                }
        }

        /**
         * The gate's floor at (u, v): worn paving of mixed stone, dressed slabs and stone bricks with cracked ones among
         * them, andesite and cobbles patched in, moss only out in the weather beyond the porch.
         */
        BlockState paving(int u, int v) {
            long h = (x(u, v) * 668265263L ^ z(u, v) * 374761393L ^ 0x2545F491L) * 0x9E3779B97F4A7C15L >>> 40;
            double r = (h & 0xFFFF) / 65536.0;
            boolean weather = v > FRONT || v < -CORE_V;
            if (weather && r < 0.12) return (r < 0.06 ? Blocks.MOSSY_STONE_BRICKS : Blocks.MOSSY_COBBLESTONE).defaultBlockState();
            return (r < 0.30 ? Blocks.STONE_BRICKS : r < 0.42 ? Blocks.CRACKED_STONE_BRICKS : r < 0.58 ? CapitalBlocks.COPING.get()
                    : r < 0.72 ? Blocks.POLISHED_ANDESITE : r < 0.82 ? Blocks.ANDESITE : r < 0.92 ? Blocks.COBBLESTONE : Blocks.STONE).defaultBlockState();
        }

        /** How far either side of the middle the forecourt reaches at v: the gap between the towers, then flaring out. */
        int courtHalf(int v) {
            return v <= TOWER_FRONT ? TOWER_IN - 1 : TOWER_IN - 1 + (v - TOWER_FRONT);
        }

        /**
         * The forecourt before the gate, from the porch to where the road begins: level with the passage and paved like it,
         * between dressed walls coped flush with the higher side: retaining the land where it is cut into rising ground,
         * facing the field where it is banked over a dip, so no bare earth stands in the way in.
         */
        void forecourt(int g0) {
            int last = TOWER_FRONT + 6;
            BlockState air = Blocks.AIR.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState();
            for (int v = FRONT + 1; v <= last + 1; v++) {
                int reach = courtHalf(Math.min(v, last)) + 1, before = courtHalf(Math.min(v - 1, last)) + 1;
                for (int u = -reach; u <= reach; u++) {
                    if (low(u, v) || tower(u, v) || v > TOWER_FRONT && wet(u, v)) continue;
                    int g = ground(u, v);
                    // where the court widens the wall takes the row's old edge too, so the land never meets the court at a corner
                    boolean wall = Math.abs(u) == reach || Math.abs(u) == before || v == last + 1;
                    if (wall) {
                        if (v == last + 1 && Math.abs(u) <= HALF) continue; // the road goes on out
                        int top = Math.max(g, g0);
                        for (int y = Math.min(g, g0) - 1; y < top; y++) {
                            long hh = (x(u, v) * 31L + y * 17L + z(u, v) * 13L) & 7;
                            set(u, y, v, y == top - 1 ? CapitalBlocks.COPING.get().defaultBlockState()
                                    : (hh == 0 ? CapitalBlocks.ASHLAR_MOSSY : hh < 3 ? CapitalBlocks.ASHLAR_WEATHERED : CapitalBlocks.ASHLAR).get().defaultBlockState());
                        }
                        court.add(key(u, v));
                        continue;
                    }
                    for (int y = g0; y <= Math.max(g + 2, g0 + 4); y++) set(u, y, v, air);
                    for (int y = g - 1; y < g0 - 1; y++) set(u, y, v, dirt);
                    set(u, g0 - 1, v, paving(u, v));
                    eased.put(key(u, v), g0);
                }
            }
        }

        /**
         * The way in from the town: from the gate's floor straight on to the city's ground (shaped by CapitalGround) in
         * steps of a block, one every two rows where the gate's square has room, a coping stair on each riser, between
         * dressed walls coped flush with the higher side, so the city's terraces meet it in masonry, never in bare earth.
         */
        void townRamp(int g0) {
            BlockState air = Blocks.AIR.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState();
            BlockState coping = CapitalBlocks.COPING.get().defaultBlockState(), copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
            BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
            int v0 = -CORE_V - 1, rows = 0, target = g0;
            for (int i = 0; i < 2; i++) { // the city's ground where the ramp would end, and the ramp's length for that rise
                target = ground(0, v0 - rows);
                int d = Math.abs(target - g0);
                rows = Math.min(2 * d, Math.max(d, 44));
            }
            int prev = g0;
            for (int k = 0; k <= rows; k++) {
                int v = v0 - k, y = rows == 0 ? g0 : g0 + (int) Math.round((target - g0) * k / (double) rows);
                for (int u = -HALF - 1; u <= HALF + 1; u++) {
                    int g = ground(u, v);
                    if (Math.abs(u) > HALF) {
                        int top = Math.max(g, y);
                        for (int yy = Math.min(g, y) - 3; yy < top - 1; yy++) set(u, yy, v, CapitalWall.ashlar());
                        set(u, top - 1, v, coping);
                        continue;
                    }
                    for (int yy = y; yy <= Math.max(g, y) + 1; yy++) set(u, yy, v, air);
                    for (int yy = g - 1; yy < y - 1; yy++) set(u, yy, v, dirt);
                    // fan setts like the main street it runs into, so the town side has no seam
                    set(u, y - 1, v, CapitalGround.paving(CapitalBlocks.Paving.FAN, x(u, v), z(u, v), HALF + 1.5 - Math.abs(u), 0, 0.8, at));
                    if (y > prev) set(u, prev, v + 1, CapitalWall.stairs(copingStairs, dir(0, -1), false));
                    else if (y < prev) set(u, y, v, CapitalWall.stairs(copingStairs, dir(0, 1), false));
                }
                prev = y;
            }
        }

        /** Whether (u, v) is in the plinth ring round a gate tower's foot, outside the low masonry. */
        boolean plinth(int u, int v) {
            int cv = (CORE_V + TOWER_FRONT) / 2;
            return !low(u, v) && v >= CORE_V && Math.max(Math.abs(Math.abs(u) - TOWER_C), Math.abs(v - cv)) == TOWER_R + 1;
        }

        /**
         * Lays the field round the gate's earthworks (the forecourt, the road's ease) back to them at a block in two at
         * most, so no cut or bank ends in a raw face or a pit: every other column is held between the worked columns'
         * heights less and more half its way from them, the way going round masonry (the gatehouse, the forecourt's walls,
         * the wall and its towers), never through it. What it lays is added to {@link #eased}.
         */
        void bank() {
            int v0 = CORE_V + 1, nu = 2 * REACH + 1, nv = ROAD - v0 + 1, dev = 0;
            double[][] hi = new double[nu][nv], lo = new double[nu][nv];
            boolean[][] fixed = new boolean[nu][nv], solid = new boolean[nu][nv];
            for (int a = 0; a < nu; a++)
                for (int b = 0; b < nv; b++) {
                    int u = a - REACH, v = b + v0;
                    Integer t = eased.get(key(u, v));
                    fixed[a][b] = t != null;
                    hi[a][b] = t != null ? t : Double.POSITIVE_INFINITY;
                    lo[a][b] = t != null ? t : Double.NEGATIVE_INFINITY;
                    if (t != null) dev = Math.max(dev, Math.abs(t - ground(u, v)));
                    else solid[a][b] = low(u, v) || tower(u, v) || plinth(u, v) || court.contains(key(u, v)) || underWall(x(u, v), z(u, v));
                }
            if (dev == 0) return;
            // a chamfer sweep each way, twice over to find the ways round the masonry
            double side = 0.5, diag = 0.5 * Math.sqrt(2);
            for (int pass = 0; pass < 4; pass++) {
                int sg = pass % 2 == 0 ? -1 : 1;
                for (int i = 0; i < nu; i++)
                    for (int j = 0; j < nv; j++) {
                        int a = sg < 0 ? i : nu - 1 - i, b = sg < 0 ? j : nv - 1 - j;
                        if (fixed[a][b] || solid[a][b]) continue;
                        int[][] from = {{a + sg, b - 1}, {a + sg, b}, {a + sg, b + 1}, {a, b + sg}};
                        for (int[] f : from) {
                            int na = f[0], nb = f[1];
                            if (na < 0 || nb < 0 || na >= nu || nb >= nv || solid[na][nb]) continue;
                            boolean slant = na != a && nb != b;
                            if (slant && solid[na][b] && solid[a][nb]) continue; // no slipping between two masonry corners
                            double cost = slant ? diag : side;
                            hi[a][b] = Math.min(hi[a][b], hi[na][nb] + cost);
                            lo[a][b] = Math.max(lo[a][b], lo[na][nb] - cost);
                        }
                    }
            }
            BlockState air = Blocks.AIR.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState();
            int reach = Math.min(40, 2 * dev + 8);
            for (int a = 0; a < nu; a++)
                for (int b = 0; b < nv; b++) {
                    // hi - lo is the way to the nearest worked column: past twice the deepest work the land is left alone
                    if (fixed[a][b] || solid[a][b] || hi[a][b] - lo[a][b] > reach) continue;
                    int u = a - REACH, v = b + v0, nat = ground(u, v);
                    int h = Math.max(Math.min(nat, (int) Math.floor(hi[a][b] + 1e-6)), (int) Math.ceil(lo[a][b] - 1e-6));
                    if (h == nat || wet(u, v)) continue;
                    if (h < nat) {
                        for (int y = h; y < nat; y++) set(u, y, v, air);
                        plug(u, v, h);
                    } else for (int y = nat - 1; y < h - 1; y++) set(u, y, v, dirt);
                    set(u, h - 1, v, grass);
                    eased.put(key(u, v), h);
                }
        }

        /** Under a cut down to ground y at (u, v): stone where a cave or a hole would open just below. */
        void plug(int u, int v, int y) {
            for (int yy = y - 5; yy < y - 1; yy++) w.setIf(x(u, v), yy, z(u, v), Blocks.STONE.defaultBlockState(), HOLLOW);
        }

        /**
         * The road out to the field: from the gate it wanders off in easy bends, paved first in a ragged mix of cobbles,
         * andesite and the odd dressed stone, worn to gravel and moss at its edges, the paving giving out into a trodden
         * way as narrow as the world's roads. Its bends die away before its end (roadEnds), where the world's road runs on
         * from it straight out. Where it crosses water it runs straight over a humped stone arch.
         */
        void road(int g0) {
            int v0 = TOWER_FRONT + 4, paved = 58;
            double ph = Math.floorMod(mx * 31 + mz * 17, 628) / 100.0;
            double[] c = new double[ROAD + 1];
            for (int v = v0; v <= END; v++) {
                double ramp = Math.min(1, (v - v0) / 22.0);
                c[v] = ramp * (2.4 * Math.sin(v * 0.065 + ph) + 1.1 * Math.sin(v * 0.17 + 2 * ph));
            }
            // a crossing: the road straightens over it, easing back into its bends either side
            int s0 = -1;
            List<int[]> spans = new ArrayList<>();
            for (int v = TOWER_FRONT + 1; v <= END; v++) {
                boolean w = wet((int) Math.round(c[v]), v);
                if (w && s0 < 0) s0 = v;
                if (!w && s0 >= 0) {
                    spans.add(new int[] {s0, v - 1});
                    s0 = -1;
                }
            }
            for (int[] sp : spans) {
                int a = Math.max(TOWER_FRONT + 1, sp[0] - 4), b = Math.min(END, sp[1] + 4);
                double k = c[(sp[0] + sp[1]) / 2];
                for (int v = Math.max(TOWER_FRONT + 1, a - 8); v <= Math.min(END, b + 8); v++) {
                    double t = v < a ? (a - v) / 8.0 : v > b ? (v - b) / 8.0 : 0;
                    c[v] = k + (c[v] - k) * t;
                }
            }
            for (int v = END - 24; v <= END; v++) {
                double t = (END - v) / 24.0;
                c[v] *= t * t * (3 - 2 * t);
            }
            ease(g0, TOWER_FRONT + 7, c, paved - TOWER_FRONT - 7);
            bank();
            BlockState air = Blocks.AIR.defaultBlockState();
            Map<Long, Integer> top = new java.util.HashMap<>();
            Map<Long, BlockState> laid = new java.util.HashMap<>();
            for (int v = v0; v <= END; v++) {
                int hw = v < v0 + 10 ? 5 - (v - v0) / 5 : v > paved ? 2 : 3;
                for (int du = -hw - 1; du <= hw + 1; du++) {
                    int u = (int) Math.round(c[v]) + du;
                    long h = (x(u, v) * 341873128712L ^ z(u, v) * 132897987541L ^ 0x5DEECE66DL) * 0x9E3779B97F4A7C15L >>> 40;
                    double r = (h & 0xFFFF) / 65536.0, r2 = (h >>> 16 & 0xFF) / 256.0;
                    int edge = Math.abs(du) - hw; // 1 just outside, 0 the edge row
                    if (edge == 1 && r > 0.18 || edge == 0 && r > 0.65) continue;
                    if (wet(u, v)) continue;
                    int g = eased.getOrDefault(key(u, v), ground(u, v));
                    boolean rim = edge >= 0;
                    BlockState pave;
                    if (v > paved || rim && r2 < 0.5) // the worn edge and the trodden way beyond the paving
                        pave = r2 < 0.35 ? Blocks.GRAVEL.defaultBlockState() : r2 < 0.6 ? Blocks.COARSE_DIRT.defaultBlockState()
                                : EarthBlocks.TRODDEN_EARTH.get().defaultBlockState();
                    else pave = r2 < 0.38 ? Blocks.COBBLESTONE.defaultBlockState() : r2 < 0.6 ? Blocks.ANDESITE.defaultBlockState()
                            : r2 < 0.72 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : r2 < 0.84 ? Blocks.STONE_BRICKS.defaultBlockState()
                            : r2 < 0.92 ? Blocks.GRAVEL.defaultBlockState() : Blocks.CRACKED_STONE_BRICKS.defaultBlockState();
                    // only on natural ground; what grows on it goes (tested first: the paving changes the ground)
                    w.setIf(x(u, v), g, z(u, v), air, (lv, at) -> {
                        BlockState above = lv.getBlockState(at);
                        return roadBed(lv.getBlockState(at.below())) && !above.isAir() && above.canBeReplaced() && above.getFluidState().isEmpty();
                    });
                    w.setIf(x(u, v), g - 1, z(u, v), pave, (lv, at) -> roadBed(lv.getBlockState(at)));
                    top.put(key(u, v), g);
                    laid.put(key(u, v), pave);
                }
            }
            // where the way climbs a block from one column to the next, a slab of its own stuff on the lower one halves the step
            for (Map.Entry<Long, Integer> e : top.entrySet()) {
                int u = (int) (e.getKey() >> 32), v = (int) (long) e.getKey(), g = e.getValue();
                boolean step = false;
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) step |= top.getOrDefault(key(u + d[0], v + d[1]), g) == g + 1;
                BlockState pave = laid.get(e.getKey()), slab = slabOf(pave);
                if (step && slab != null)
                    w.setIf(x(u, v), g, z(u, v), slab, (lv, at) -> lv.getBlockState(at.below()) == pave && lv.getBlockState(at).canBeReplaced() && lv.getFluidState(at).isEmpty());
            }
            for (int[] sp : spans) bridge(Math.max(TOWER_FRONT + 1, sp[0] - 4), Math.min(END, sp[1] + 4), (int) Math.round(c[(sp[0] + sp[1]) / 2]));
        }

        static long key(int u, int v) {
            return ((long) u << 32) ^ (v & 0xffffffffL);
        }

        /** The slab of a gate road's paving or trodden ground, null for none. */
        static @Nullable BlockState slabOf(BlockState pave) {
            net.minecraft.world.level.block.Block b = pave.getBlock();
            net.minecraft.world.level.block.Block s = b == Blocks.COBBLESTONE ? Blocks.COBBLESTONE_SLAB : b == Blocks.ANDESITE ? Blocks.ANDESITE_SLAB
                    : b == Blocks.MOSSY_COBBLESTONE ? Blocks.MOSSY_COBBLESTONE_SLAB : b == Blocks.STONE_BRICKS || b == Blocks.CRACKED_STONE_BRICKS ? Blocks.STONE_BRICK_SLAB
                    : b == Blocks.GRAVEL ? EarthBlocks.GRAVEL_SLAB.get() : b == Blocks.COARSE_DIRT ? EarthBlocks.COARSE_DIRT_SLAB.get()
                    : b == EarthBlocks.TRODDEN_EARTH.get() ? EarthBlocks.TRODDEN_EARTH_SLAB.get() : null;
            return s == null ? null : s.defaultBlockState();
        }

        /**
         * Eases the land from the gate's floor g0 at row v0 out onto the natural ground along the road's line c: cut into a
         * rise or banked over a dip, at most a block in three along and its sides falling off a block in two, so no step
         * stands between the gate's floor and the land. At most rows long.
         */
        void ease(int g0, int v0, double[] c, int rows) {
            int d = Math.abs(ground(0, v0) - g0);
            rows = Math.min(rows, 3 * d);
            BlockState air = Blocks.AIR.defaultBlockState(), dirt = Blocks.DIRT.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState();
            for (int k = 0; k < rows; k++) {
                int v = v0 + k, mid = (int) Math.round(c[v]);
                double t = (k + 1) / (rows + 1.0);
                t = t * t * (3 - 2 * t);
                for (int du = -8 - 2 * d; du <= 8 + 2 * d; du++) {
                    int u = mid + du;
                    // the forecourt's end wall keeps its row beside the way through it
                    if (low(u, v) || tower(u, v) || k == 0 && Math.abs(u) > HALF || wet(u, v)) continue;
                    int nat = ground(u, v), deck = (int) Math.round(g0 + (nat - g0) * t), side = Math.max(0, Math.abs(du) - 6) / 2;
                    int want = deck > nat ? Math.max(nat, deck - side) : Math.min(nat, deck + side);
                    if (want == nat) continue;
                    for (int y = want; y < nat; y++) set(u, y, v, air);
                    if (want < nat) plug(u, v, want);
                    for (int y = nat - 1; y < want - 1; y++) set(u, y, v, dirt);
                    set(u, want - 1, v, grass);
                    eased.put(key(u, v), want);
                }
            }
        }

        /** A stone arch bridge carrying the road at column u from v a to b (the water between), straight along out. */
        void bridge(int a, int b, int u) {
            int n = b - a + 1;
            if (n < 7) return;
            boolean pos = out.getAxisDirection() == Direction.AxisDirection.POSITIVE;
            int sv = pos ? a : b;
            int x0 = centre.getX() + x(u, sv), z0 = centre.getZ() + z(u, sv);
            int[] smp = sample(out.getAxis(), x0, z0, n);
            try {
                StoneBridge.Plan plan = StoneBridge.plan(StoneBridge.Type.STREAM, out.getAxis(), x0, z0, java.util.Arrays.copyOf(smp, n), smp[n],
                        StoneBridge.Palette.STONE);
                BoundingBox bb = plan.bounds();
                w.sink.op(bb.minX(), bb.minZ(), bb.maxX(), bb.maxZ(), (level, clip) -> StoneBridge.build(level, plan, clip));
            } catch (IllegalArgumentException e) { // banks too uneven for a bridge this short: the road fords it
                Mechanical.LOGGER.debug("capital gate bridge v {}..{} failed: {}", a, b, e.getMessage());
            }
        }

        void build(int walk) {
            BlockState air = Blocks.AIR.defaultBlockState(), coping = CapitalBlocks.COPING.get().defaultBlockState();
            BlockState slab = CapitalBlocks.COPING_SLAB.get().defaultBlockState(), copingStairs = CapitalBlocks.COPING_STAIRS.get().defaultBlockState();
            BlockState slate = CapitalBlocks.SLATE.get().defaultBlockState(), slateStairs = CapitalBlocks.SLATE_STAIRS.get().defaultBlockState();
            BlockState corbel = CapitalBlocks.CORBEL.get().defaultBlockState();
            BlockState lit = CapitalBlocks.WINDOW_LIT.get().defaultBlockState(), window = CapitalBlocks.WINDOW.get().defaultBlockState();
            BlockState loop = CapitalBlocks.ARROW_LOOP.get().defaultBlockState();
            int g0 = gateFloor(mx, mz, out), top = walk + 5, tTop = walk + RISE, ridge = (CORE_V + 1 + FRONT + 2) / 2;
            w.moss = mossLine(g0 + 3);
            w.grime = mossLine(w.moss + 8);
            // the masonry: the low block through the wall and over the gate, the towers on up
            for (int u = -CORE_U; u <= CORE_U; u++)
                for (int v = -CORE_V; v <= TOWER_FRONT; v++)
                    if (low(u, v)) for (int y = Math.min(ground(u, v), g0) - 3; y <= (tower(u, v) ? tTop : top); y++) set(u, y, v, CapitalWall.ashlar());
            // battlements round the low roof: one out on corbels along the gate front, on the edge elsewhere
            for (int u = -CORE_U; u <= CORE_U; u++)
                for (int v = -CORE_V; v <= FRONT; v++) {
                    if (!low(u, v) || tower(u, v) || v == FRONT || low(u + 1, v) && low(u - 1, v) && low(u, v + 1) && low(u, v - 1)) continue;
                    Direction face = !low(u, v + 1) ? out : !low(u, v - 1) ? out.getOpposite() : !low(u + 1, v) ? along : along.getOpposite();
                    boolean embrasure = Math.floorMod(u + v, 3) == 2;
                    set(u, top + 1, v, embrasure ? coping : CapitalWall.ashlar());
                    if (!embrasure) {
                        set(u, top + 2, v, CapitalWall.merlon(face));
                        set(u, top + 3, v, CapitalWall.merlon(face));
                    }
                }
            // over the gate front: stone brackets with the drop holes between them, carrying a timber gallery
            BlockState log = Blocks.DARK_OAK_LOG.defaultBlockState(), planks = Blocks.DARK_OAK_PLANKS.defaultBlockState();
            BlockState fence = Blocks.DARK_OAK_FENCE.defaultBlockState();
            for (int u = -MID_U; u <= MID_U; u++) {
                int pv = FRONT + 1;
                set(u, walk, pv, CapitalWall.stairs(copingStairs, out.getOpposite(), true)); // the string course, on with the towers'
                if (Math.floorMod(u, 2) == 1) set(u, top - 2, pv, corbel.setValue(CapitalBlocks.Facing.FACING, out));
                set(u, top - 1, pv, CapitalWall.stairs(copingStairs, out.getOpposite(), true));
                set(u, top, pv, CapitalWall.ashlar());
                boolean post = Math.abs(u) == MID_U || Math.abs(u) == 4 || u == 0;
                set(u, top + 1, pv, post ? log : planks);
                set(u, top + 2, pv, post ? log : fence);
                set(u, top + 3, pv, post ? log : air);
                set(u, top + 4, pv, planks);
            }
            // a slate roof over the gate front and its gallery between the towers, the ridge along the wall, eaves one out
            for (int u = -MID_U; u <= MID_U; u++)
                for (int v = CORE_V + 1; v <= FRONT + 2; v++) {
                    int d = Math.abs(v - ridge), h = top + 5 + (ridge - CORE_V - 1) - d;
                    for (int y = v > FRONT ? top + 5 : top + 1; y < h; y++) set(u, y, v, y < top + 5 ? CapitalWall.ashlar() : slate);
                    set(u, h, v, d == 0 ? slate : CapitalWall.stairs(slateStairs, v < ridge ? out : out.getOpposite(), false));
                }
            // the towers
            int cv = (CORE_V + TOWER_FRONT) / 2;
            for (int su = -1; su <= 1; su += 2) {
                int cu = su * TOWER_C;
                // the ring one out: plinth and string course where it stands free, and the crown on corbels all round
                for (int du = -TOWER_R - 1; du <= TOWER_R + 1; du++)
                    for (int dv = -TOWER_R - 1; dv <= TOWER_R + 1; dv++) {
                        if (Math.max(Math.abs(du), Math.abs(dv)) != TOWER_R + 1) continue;
                        int u = cu + du, v = cv + dv;
                        boolean corner = Math.abs(du) == Math.abs(dv);
                        Direction face = Math.abs(du) > Math.abs(dv) ? dir(du, 0) : dir(0, dv);
                        set(u, tTop - 1, v, corner ? CapitalWall.ashlar() : corbel.setValue(CapitalBlocks.Facing.FACING, face));
                        set(u, tTop, v, CapitalWall.ashlar());
                        boolean embrasure = !corner && Math.floorMod(du + dv, 3) == 0;
                        set(u, tTop + 1, v, embrasure ? coping : CapitalWall.ashlar());
                        if (!embrasure) {
                            set(u, tTop + 2, v, CapitalWall.merlon(face));
                            set(u, tTop + 3, v, CapitalWall.merlon(face));
                        }
                        if (low(u, v) || v < CORE_V) continue;
                        set(u, walk, v, CapitalWall.stairs(copingStairs, face.getOpposite(), true));
                        int g = ground(u, v);
                        for (int y = g - 3; y <= g + 1; y++) set(u, y, v, CapitalWall.ashlar());
                        set(u, g + 2, v, slab);
                    }
                // tall pointed panels sunk one into each face, a sill of dressed stone under each, windows in the middle
                int[][] faces = {{0, 1}, {su, 0}, {-su, 0}, {0, -1}};
                for (int fi = 0; fi < faces.length; fi++) {
                    int f0 = faces[fi][0], f1 = faces[fi][1], fu = cu + f0 * TOWER_R, fv = cv + f1 * TOWER_R, tu = Math.abs(f1), tv = Math.abs(f0);
                    Direction facing = dir(f0, f1);
                    int y0 = Math.max(g0, ground(fu + f0, fv + f1)) + 3;
                    List<int[]> tiers = new ArrayList<>();
                    if (fi < 2) { // the field faces from the ground; the others show only above the low roof
                        tiers.add(new int[] {y0, g0 + HIGH + 4});
                        tiers.add(new int[] {g0 + HIGH + 8, walk - 3});
                    }
                    tiers.add(new int[] {walk + 9, tTop - 4});
                    for (int ti = 0; ti < tiers.size(); ti++) {
                        int a = tiers.get(ti)[0], b = tiers.get(ti)[1];
                        if (b - a < 6) continue;
                        for (int c = -3; c <= 3; c++) {
                            set(fu + tu * c, a - 1, fv + tv * c, coping);
                            for (int y = a; y <= b - Math.max(0, Math.abs(c) - 1); y++) set(fu + tu * c, y, fv + tv * c, air);
                        }
                        if (fi == 0 && ti == tiers.size() - 1) continue; // behind the banner
                        long h = (x(fu, fv) * 73856093L ^ z(fu, fv) * 19349663L ^ a * 83492791L) & 0xFFFF;
                        BlockState glass = (fi < 2 && ti == 0 ? loop : h % 3 != 0 ? lit : window).setValue(ArrowLoopBlock.FACING, facing);
                        int wy = ti == 0 && fi < 2 ? a + 4 : (a + b) / 2 - 1;
                        for (int y = wy; y < wy + (glass.is(loop.getBlock()) ? 3 : 2); y++) set(fu - f0, y, fv - f1, glass);
                    }
                }
                // a great banner of the emblem down the field face, from under the crown's corbels
                set(cu, tTop - 2, cv + TOWER_R + 1, CapitalBlocks.BANNER.get().defaultBlockState().setValue(CapitalBlocks.BannerBlock.FACING, out)
                        .setValue(CapitalBlocks.BannerBlock.LARGE, true));
                // a steep slate pyramid raised on four posts over the battlements, the pennant on its point
                for (int du = -TOWER_R; du <= TOWER_R; du++)
                    for (int dv = -TOWER_R; dv <= TOWER_R; dv++) {
                        if (Math.max(Math.abs(du), Math.abs(dv)) != TOWER_R) continue;
                        set(cu + du, tTop + 4, cv + dv, planks); // a beam under the eaves, on posts at the corners and mid-sides
                        if (Math.abs(du) % TOWER_R == 0 && Math.abs(dv) % TOWER_R == 0)
                            for (int y = tTop + 1; y <= tTop + 3; y++) set(cu + du, y, cv + dv, log);
                    }
                int wx = x(cu, cv), wz = z(cu, cv), y = tTop + 5;
                for (int rk = TOWER_R + 2; rk >= 0; rk--) {
                    course(wx, wz, rk, y++, slate, slateStairs);
                    if (rk > 0) course(wx, wz, rk - 1, y++, slate, null);
                }
                w.flag(wx, y, wz);
                // a guard room at the walk, its door off the walk's corridor
                for (int u = 10; u <= 18; u++)
                    for (int v = cv - 4; v <= cv + 4; v++) for (int yy = walk + 1; yy <= walk + 5; yy++) set(su * u, yy, v, air);
                for (int u = TOWER_C - 1; u <= TOWER_C + 1; u++)
                    for (int v = 2; v <= cv - 5; v++) for (int yy = walk + 1; yy <= walk + 3; yy++) set(su * u, yy, v, air);
                // a fire basket on each tower's inner face either side of the porch
                set(su * (TOWER_IN - 1), g0 + HIGH - 4, (FRONT + TOWER_FRONT + 1) / 2,
                        CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.SconceBlock.FACING, dir(-su, 0)));
            }
            // the passage through the gate and on out through the forecourt, at the gate's floor
            for (int u = -HALF; u <= HALF; u++)
                for (int v = -CORE_V; v <= TOWER_FRONT + 6; v++) {
                    int g = ground(u, v), open = v > GRILLE_V + 1 && v <= FRONT ? porch(g0, u) : head(g0, u);
                    if (v > TOWER_FRONT && wet(u, v)) continue; // the stream in front: road() bridges it
                    for (int y = g0; y < open; y++) set(u, y, v, air);
                    if (!low(u, v)) for (int y = open; y <= g + 2; y++) set(u, y, v, air); // a cutting through rising ground
                    for (int y = g - 1; y < g0 - 1; y++) set(u, y, v, Blocks.DIRT.defaultBlockState()); // and a bank over a dip
                    long h = (x(u, v) * 341873128712L ^ z(u, v) * 132897987541L) & 15;
                    BlockState road = h < 9 ? Blocks.GRAVEL.defaultBlockState() : Blocks.COARSE_DIRT.defaultBlockState();
                    set(u, g0 - 1, v, v <= TOWER_FRONT + 3 ? paving(u, v) : road);
                }
            forecourt(g0);
            townRamp(g0);
            road(g0);
            // the porch's sides out to the towers
            for (int u = HALF + 1; u <= MID_U; u++)
                for (int v = GRILLE_V + 2; v <= FRONT; v++)
                    for (int su = -1; su <= 1; su += 2) {
                        for (int y = g0; y < porch(g0, u); y++) set(su * u, y, v, air);
                        set(su * u, g0 - 1, v, paving(su * u, v));
                    }
            // fire baskets low by the way in, so the guards before the grille never stand in the dark: on the towers'
            // inner faces beside them, and on the towers' fronts either side of the forecourt
            for (int su = -1; su <= 1; su += 2) {
                set(su * (TOWER_IN - 1), g0 + 3, GRILLE_V + 2,
                        CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.SconceBlock.FACING, dir(-su, 0)));
                set(su * TOWER_IN, g0 + 4, TOWER_FRONT + 1,
                        CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.SconceBlock.FACING, dir(0, 1)));
            }
            // dressed stone framing both arches and the porch: jambs and a stepped ring round each pointed head
            for (int v : new int[] {GRILLE_V + 1, -CORE_V}) {
                for (int u = -HALF - 1; u <= HALF + 1; u++) {
                    int here = head(g0, u), hi = Math.max(here, Math.max(head(g0, u - 1), head(g0, u + 1)));
                    if (Math.abs(u) > HALF) for (int y = g0; y < here; y++) set(u, y, v, coping);
                    for (int y = here; y <= hi; y++) set(u, y, v, coping);
                }
            }
            for (int u = -MID_U; u <= MID_U; u++) {
                int here = porch(g0, u), hi = Math.max(here, Math.max(porch(g0, u - 1), porch(g0, u + 1)));
                for (int y = here; y <= hi; y++) set(u, y, FRONT, coping);
            }
            for (int su = -1; su <= 1; su += 2)
                set(su * (HALF + 2), g0 + HIGH - 3, -CORE_V - 1,
                        CapitalBlocks.SCONCE.get().defaultBlockState().setValue(CapitalBlocks.SconceBlock.FACING, out.getOpposite()));
            // the portcullis, wound up into its slot over the passage just inside the arch: as tall as the arch to its
            // point, so let down it shuts the pointed head too
            int grille = head(g0, 0) - g0;
            for (int u = -HALF; u <= HALF; u++)
                for (int k = 0; k < grille; k++)
                    set(u, g0 + HIGH + k, GRILLE_V, CapitalBlocks.PORTCULLIS.get().defaultBlockState()
                            .setValue(CapitalBlocks.PortcullisBlock.AXIS, along.getAxis()).setValue(CapitalBlocks.PortcullisBlock.BOTTOM, k == 0));
            // the walk's corridor through the gatehouse, and a way forward to the windlass room over the arch
            for (int u = -CORE_U; u <= CORE_U; u++)
                for (int v = -1; v <= 1; v++) for (int y = walk + 1; y <= walk + 4; y++) set(u, y, v, air);
            for (int u = -1; u <= 1; u++)
                for (int v = 2; v <= CORE_V; v++) for (int y = walk + 1; y <= walk + 3; y++) set(u, y, v, air);
            for (int u = -4; u <= 4; u++)
                for (int v = CORE_V + 1; v <= GRILLE_V - 1; v++) for (int y = walk + 1; y <= walk + 4; y++) set(u, y, v, air);
            set(0, walk + 1, GRILLE_V - 1, CapitalBlocks.GATE_WINCH.get().defaultBlockState());
            // the windlass works the grille, and keeps it let down: the Capital is closed for now (CapitalGate)
            BlockPos winch = centre.offset(x(0, GRILLE_V - 1), walk + 1, z(0, GRILLE_V - 1)), foot = centre.offset(x(-HALF, GRILLE_V), g0, z(-HALF, GRILLE_V));
            Direction way = along;
            w.sink.op(winch.getX(), winch.getZ(), winch.getX(), winch.getZ(), (level, clip) -> {
                if (level.getBlockEntity(winch) instanceof GateWinchBlockEntity be) {
                    be.configure(foot, way, 2 * HALF + 1, grille, HIGH);
                    be.locked = true;
                } else Mechanical.LOGGER.warn("No gate windlass at {}", winch);
            });
            set(0, walk + 1, CORE_V + 2, CapitalBlocks.BRAZIER.get().defaultBlockState());
            // narrow lit windows in the gate front: a row over the porch, another under the string course's parapet
            int pa = g0 + HIGH + 11, pb = walk - 2;
            if (pb - pa >= 8) { // a tall pointed panel sunk over the porch holding three lit lancets
                for (int c = -5; c <= 5; c++) {
                    set(c, pa - 1, FRONT, coping);
                    for (int y = pa; y <= pb - Math.max(0, Math.abs(c) - 2); y++) set(c, y, FRONT, air);
                }
                int wy = (pa + pb) / 2 - 2;
                for (int u : new int[] {-3, 0, 3})
                    for (int y = wy; y < wy + 4 + (u == 0 ? 1 : 0); y++) set(u, y, FRONT - 1, lit.setValue(ArrowLoopBlock.FACING, out));
            }
            for (int u : new int[] {-3, 3})
                for (int y = walk + 1; y <= walk + 2; y++) set(u, y, FRONT, lit.setValue(ArrowLoopBlock.FACING, out));
        }
    }

    /**
     * A water gate: the curtain carried over the river on two pointed arches, a pier between them with a cutwater out in
     * the stream, both faces' arches ringed in dressed stone, and a portcullis let down in the wall's middle from the
     * arches' heads into the water to the bed, so nobody swims in. Out to the field the river runs on between quay walls
     * coped in dressed stone to where the world's river takes it (RiverNetwork.QUAY_RUN), at the city's water, base - 1;
     * inside, CapitalGround's quays meet it. In the curtain's own terms: t along it from tower a, d out from its line.
     */
    private final class WaterGate {
        /** The pier's half width, the quays' width, how far out the basin runs. */
        static final double PIER = 2.5;
        static final int QUAY = 6, OUT = BASIN;
        final Tower a;
        final double ux, uz, nx, nz, k, tc;
        final int half;

        WaterGate(Tower a, Tower b, CapitalPlan.WaterGate g) {
            this.a = a;
            double l = Math.hypot(b.cx() - a.cx(), b.cz() - a.cz());
            ux = (b.cx() - a.cx()) / l;
            uz = (b.cz() - a.cz()) / l;
            double x = uz, z = -ux;
            if (x * (a.cx() + b.cx()) + z * (a.cz() + b.cz()) < 0) {
                x = -x;
                z = -z;
            }
            nx = x;
            nz = z;
            k = Math.abs(nx) + Math.abs(nz);
            tc = (g.x() - a.cx()) * ux + (g.z() - a.cz()) * uz;
            half = g.half();
        }

        /** The chunks it works in: the river's width, its quays and the field eased to them, from the wall's inner face out past the basin's end. */
        LongOpenHashSet chunks() {
            int x0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z0 = Integer.MAX_VALUE, z1 = Integer.MIN_VALUE;
            for (double t : new double[] {tc - half - QUAY - EASE - 2, tc + half + QUAY + EASE + 2})
                for (double d : new double[] {-BODY, OUT + EASE + 2}) {
                    int x = (int) Math.round(a.cx() + ux * t + nx * d), z = (int) Math.round(a.cz() + uz * t + nz * d);
                    x0 = Math.min(x0, x);
                    x1 = Math.max(x1, x);
                    z0 = Math.min(z0, z);
                    z1 = Math.max(z1, z);
                }
            return CapitalRing.this.chunks(x0, z0, x1, z1);
        }

        /** The first y over the water under an arch at dt from the river's middle: an equilateral pointed head over spring. */
        int head(int spring, double dt) {
            double hs = (half - PIER) / 2, x = Math.abs(Math.abs(dt) - (PIER + half) / 2), r = 2 * hs;
            return spring + (int) Math.floor(Math.sqrt(Math.max(0, r * r - (hs + x) * (hs + x))));
        }

        /** How far past the quays the field is eased down (or up) to them, a block in two at most. */
        static final int EASE = 10;

        void build(Pen p, int walk) {
            CapitalWall w = p.w;
            int base = base(), water = base - 1, bed = base - 5, spring = Math.min(base + 3, walk - 24);
            int quay = base + 1; // every quay of the basin coped at one level, two over the water (the land round was laid to it)
            w.moss = mossLine(base + 1);
            w.grime = mossLine(w.moss + 6);
            BlockState air = Blocks.AIR.defaultBlockState(), coping = CapitalBlocks.COPING.get().defaultBlockState();
            BlockState waterState = Blocks.WATER.defaultBlockState(), stone = Blocks.STONE.defaultBlockState();
            BlockState grille = CapitalBlocks.PORTCULLIS.get().defaultBlockState().setValue(CapitalBlocks.PortcullisBlock.AXIS,
                    Math.abs(ux) > Math.abs(uz) ? Direction.Axis.X : Direction.Axis.Z);
            int reach = (int) Math.ceil(half + QUAY + EASE + BODY + OUT + 4);
            int cx = (int) Math.round(a.cx() + ux * tc), cz = (int) Math.round(a.cz() + uz * tc);
            for (int x = cx - reach; x <= cx + reach; x++)
                for (int z = cz - reach; z <= cz + reach; z++) {
                    double dt = (x - a.cx()) * ux + (z - a.cz()) * uz - tc, d = (x - a.cx()) * nx + (z - a.cz()) * nz;
                    int layer = layerAt(x, z, a, nx, nz, k);
                    if (layer < 0 || inTower(x, z)) continue;
                    int g = p.ground(x, z);
                    if (layer >= BODY && (d > OUT || Math.abs(dt) > half + QUAY)) { // the field round the basin, eased to its quays
                        double far = Math.max(Math.abs(dt) - half - QUAY, d - OUT);
                        if (far > EASE || underWall(x, z) || p.wet(x, z)) continue;
                        int h = (int) Math.round(quay + 1 + (g - quay - 1) * Math.max(0, far - 1) / EASE);
                        if (h == g) continue;
                        for (int y = h; y < g; y++) w.set(x, y, z, air);
                        for (int y = g - 1; y < h - 1; y++) w.set(x, y, z, Blocks.DIRT.defaultBlockState());
                        w.set(x, h - 1, z, Blocks.GRASS_BLOCK.defaultBlockState());
                        continue;
                    }
                    if (d > OUT || Math.abs(dt) > half + QUAY) continue;
                    boolean channel = Math.abs(dt) <= half, pier = Math.abs(dt) <= PIER, face = layer == 0 || layer == BODY - 1;
                    if (layer < BODY) { // in the wall
                        if (!channel) {
                            // the quay's jamb either side of the arches
                            if (face && Math.abs(dt) <= half + 1) for (int y = base; y < spring; y++) w.set(x, y, z, coping);
                            continue;
                        }
                        if (pier) {
                            for (int y = bed - 3; y <= walk; y++) w.set(x, y, z, face && y >= base && y < spring ? coping : CapitalWall.ashlar());
                            continue;
                        }
                        int head = head(spring, dt);
                        for (int y = Math.min(g - 1, bed - 3); y <= bed; y++) w.set(x, y, z, CapitalWall.ashlar()); // the sill
                        for (int y = bed + 1; y < head; y++) {
                            BlockState s = y <= water ? waterState : air;
                            // the portcullis is square-headed, up to the arches' springing (the head over it is open)
                            if (layer == BODY / 2 && y < spring) s = grille.setValue(CapitalBlocks.PortcullisBlock.BOTTOM, y == bed + 1)
                                    .setValue(CapitalBlocks.PortcullisBlock.WATERLOGGED, y <= water);
                            w.set(x, y, z, s);
                        }
                        if (face) for (int y = head; y <= head + 1; y++) w.set(x, y, z, coping); // the arch's ring
                        continue;
                    }
                    // out in the field: the basin between its quays
                    int top = layer <= BODY + 3 ? walk - 1 : Math.max(g, base) + 4; // under the parapet's corbels: the foot comes away
                    if (channel) {
                        boolean cutwater = layer <= BODY + 2 && Math.abs(dt) <= PIER - (layer - BODY + 1) * 0.9;
                        for (int y = Math.min(g - 1, bed - 3); y < bed; y++) w.set(x, y, z, stone);
                        w.set(x, bed, z, cutwater ? CapitalWall.ashlar() : Blocks.GRAVEL.defaultBlockState());
                        for (int y = bed + 1; y <= top; y++)
                            w.set(x, y, z, cutwater ? (y <= base ? CapitalWall.ashlar() : y == base + 1 ? coping : air) : y <= water ? waterState : air);
                        continue;
                    }
                    // a quay: its edge a wall from under the bed, coped; behind it paving, all at the one level
                    boolean edge = Math.abs(dt) <= half + 1;
                    if (layer > BODY + 3) for (int y = quay + 1; y <= Math.max(g, quay + 1) + 2; y++) w.set(x, y, z, air); // not the wall's foot
                    for (int y = edge ? Math.min(g - 1, bed - 3) : Math.min(g - 1, quay - 3); y < quay; y++) w.set(x, y, z, CapitalWall.ashlar());
                    w.set(x, quay, z, edge ? coping : CapitalWall.ashlar());
                }
        }
    }
}
