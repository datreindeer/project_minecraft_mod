package com.mechanical.village;

import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutionException;
import java.util.concurrent.FutureTask;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.dashboard.Villages;
import com.mechanical.worldgen.CapitalSite;
import com.mechanical.worldgen.region.RegionCheck;
import com.mechanical.worldgen.region.RegionEngine;
import com.mechanical.worldgen.region.TownSites;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.WorldGenLevel;

/** The town lands of a world: each planned once, the first time one of its chunks (or its people) asks for it. */
public final class TownLands {
    private static final Map<Long, FutureTask<TownLand>> PLANS = new ConcurrentHashMap<>();

    private TownLands() {}

    /** The town whose land reaches within {@code margin} blocks of x, z, or null; also null in a world without them (not the overworld, a flat world). */
    public static TownSites.@Nullable Site site(WorldGenLevel level, int x, int z, int margin) {
        return CapitalSite.hasRoads(level) ? engine(level).towns().near(x, z, margin) : null;
    }

    private static RegionEngine engine(WorldGenLevel level) {
        return RegionEngine.of(RegionCheck.engineSeed(level.getSeed()));
    }

    /** The town whose wall holds pos (a village: within its edge), or null. */
    public static TownSites.@Nullable Site at(ServerLevel level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD) return null;
        TownSites.Site s = site(level, pos.getX(), pos.getZ(), 0);
        if (s == null) return null;
        double d = s.distance(pos.getX(), pos.getZ());
        TownLand t = planned(engine(level), s);
        if (t == null) return d <= TownLand.inner(s) ? s : null; // being planned off this thread: only the ring surely inside counts meanwhile
        return d > t.outer() || d > t.inner() && !t.inside(pos.getX(), pos.getZ()) ? null : s;
    }

    public static String name(long seed, TownSites.Site site) {
        return Villages.name(seed, start(site), site.village() ? "plains" : Villages.kind("medieval_town"));
    }

    /** The nearest town (or with {@code villages}, poor village) whose middle lies within {@code reach} of x, z, or null. */
    public static TownSites.@Nullable Site nearest(ServerLevel level, int x, int z, int reach, boolean villages) {
        if (!CapitalSite.hasRoads(level)) return null;
        TownSites sites = engine(level).towns();
        return (villages ? sites.villages(x - reach, z - reach, x + reach, z + reach) : sites.within(x - reach, z - reach, x + reach, z + reach)).stream()
                .min(java.util.Comparator.comparingDouble(s -> s.distance(x, z))).orElse(null);
    }

    /** Builds a town's land again over what stands, as {@code later} work a chunk at a time; returns how many chunks. Its folk stay. */
    public static int rebuild(ServerLevel level, TownSites.Site site, java.util.function.Consumer<java.util.function.BooleanSupplier> later) {
        TownLand land = plan(level, site);
        java.util.function.BiPredicate<Integer, Integer> keep = TownTitles.keep(level, site.seed()); // a lord's own house stays as he made it
        int n = 0;
        int r = site.reach();
        for (int x = site.x() - r >> 4; x <= site.x() + r >> 4; x++)
            for (int z = site.z() - r >> 4; z <= site.z() + r >> 4; z++) {
                ChunkPos c = new ChunkPos(x, z);
                if (site.distance(c.getMiddleBlockX(), c.getMiddleBlockZ()) > r + 12) continue;
                n++;
                later.accept(() -> {
                    TownLandFeature.build(level, land, c, keep);
                    return true;
                });
            }
        return n;
    }

    /** The plan of a site; worked out on the thread that asks first, the others wait for it. Not for the server thread: see {@link #planned}. */
    public static TownLand plan(WorldGenLevel level, TownSites.Site site) {
        return plan(engine(level), site);
    }

    public static TownLand plan(RegionEngine engine, TownSites.Site site) {
        FutureTask<TownLand> task = task(engine, site);
        task.run();
        try {
            return task.get();
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            throw new IllegalStateException(e);
        } catch (ExecutionException e) {
            PLANS.remove(site.seed(), task);
            throw new IllegalStateException("town land failed", e.getCause());
        }
    }

    /** Plans made ahead, for callers that must not wait (the server thread). */
    private static final java.util.concurrent.ExecutorService AHEAD = java.util.concurrent.Executors.newSingleThreadExecutor(r -> {
        Thread t = new Thread(r, "mechanical-town-planner");
        t.setDaemon(true);
        t.setPriority(Thread.MIN_PRIORITY);
        return t;
    });
    private static final java.util.Set<Long> QUEUED = ConcurrentHashMap.newKeySet();

    /** The plan of a site if it is made; else null, and it is set to be made on a thread of its own (never waits). */
    static @Nullable TownLand planned(RegionEngine engine, TownSites.Site site) {
        FutureTask<TownLand> task = task(engine, site);
        if (task.isDone()) try {
            return task.get();
        } catch (InterruptedException | ExecutionException e) {
            PLANS.remove(site.seed(), task);
            return null;
        }
        if (QUEUED.add(site.seed())) AHEAD.execute(() -> {
            try {
                task.run(); // a no-op if another thread is making it already
            } finally {
                QUEUED.remove(site.seed());
            }
        });
        return null;
    }

    private static FutureTask<TownLand> task(RegionEngine engine, TownSites.Site site) {
        if (PLANS.size() > 24) PLANS.clear(); // a town's plan is a few MB (a village's a tenth of that) and made again in a second or two
        return PLANS.computeIfAbsent(site.seed(), k -> new FutureTask<>(() -> {
            long t0 = System.nanoTime();
            TownLand land = new TownLand(site, Heraldry.of(Towns.id(start(site))), (x, z) -> Math.round(engine.get(RegionEngine.Field.HEIGHT, x, z)) + 1);
            Mechanical.LOGGER.info("{} land at {} {}: {} buildings, {} trees, planned in {} ms", land.layoutName(), site.x(), site.z(), land.buildings.size(), land.trees.size(), (System.nanoTime() - t0) / 1_000_000);
            return land;
        }));
    }

    /** The whole chunks whose middle lies inside a land's wall (a village: its edge), as the map shows it; null while its plan is still being made. */
    public static java.util.@Nullable Set<Long> chunks(ServerLevel level, TownSites.Site site) {
        TownLand t = planned(engine(level), site);
        if (t == null) return null;
        java.util.Set<Long> out = new java.util.HashSet<>();
        int r = site.reach();
        for (int x = site.x() - r >> 4; x <= site.x() + r >> 4; x++)
            for (int z = site.z() - r >> 4; z <= site.z() + r >> 4; z++) if (t.inside((x << 4) + 8, (z << 4) + 8)) out.add(ChunkPos.pack(x, z));
        return out;
    }

    /** The chunk a town is known by (its castle's): what its name, arms and standing hang on. */
    public static ChunkPos start(TownSites.Site site) {
        return ChunkPos.containing(new BlockPos(site.x(), 0, site.z()));
    }
}
