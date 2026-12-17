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

    /** The town whose wall holds pos, or null. */
    public static TownSites.@Nullable Site at(ServerLevel level, BlockPos pos) {
        if (level.dimension() != Level.OVERWORLD) return null;
        TownSites.Site s = site(level, pos.getX(), pos.getZ(), 0);
        // every stretch of the wall lies between 325 and 365 from the castle
        return s == null || s.distance(pos.getX(), pos.getZ()) > 365 || s.distance(pos.getX(), pos.getZ()) > 325 && !plan(level, s).inside(pos.getX(), pos.getZ()) ? null : s;
    }

    public static String name(long seed, TownSites.Site site) {
        return Villages.name(seed, start(site), Villages.kind("medieval_town"));
    }

    /** The nearest town whose castle lies within {@code reach} of x, z, or null. */
    public static TownSites.@Nullable Site nearest(ServerLevel level, int x, int z, int reach) {
        return CapitalSite.hasRoads(level) ? engine(level).towns().within(x - reach, z - reach, x + reach, z + reach).stream()
                .min(java.util.Comparator.comparingDouble(s -> s.distance(x, z))).orElse(null) : null;
    }

    /** Builds a town's land again over what stands, as {@code later} work a chunk at a time; returns how many chunks. Its folk stay. */
    public static int rebuild(ServerLevel level, TownSites.Site site, java.util.function.Consumer<java.util.function.BooleanSupplier> later) {
        TownLand land = plan(level, site);
        int n = 0;
        for (int x = site.x() - TownSites.REACH >> 4; x <= site.x() + TownSites.REACH >> 4; x++)
            for (int z = site.z() - TownSites.REACH >> 4; z <= site.z() + TownSites.REACH >> 4; z++) {
                ChunkPos c = new ChunkPos(x, z);
                if (site.distance(c.getMiddleBlockX(), c.getMiddleBlockZ()) > TownSites.REACH + 12) continue;
                n++;
                later.accept(() -> {
                    TownLandFeature.build(level, land, c);
                    return true;
                });
            }
        return n;
    }

    /** The plan of a site; worked out on the thread that asks first, the others wait for it. */
    public static TownLand plan(WorldGenLevel level, TownSites.Site site) {
        return plan(engine(level), site);
    }

    public static TownLand plan(RegionEngine engine, TownSites.Site site) {
        if (PLANS.size() > 12) PLANS.clear(); // a plan is a few MB and made again in a second or two
        FutureTask<TownLand> task = PLANS.computeIfAbsent(site.seed(), k -> new FutureTask<>(() -> {
            long t0 = System.nanoTime();
            TownLand land = new TownLand(site, Heraldry.of(Towns.id(start(site))), (x, z) -> Math.round(engine.get(RegionEngine.Field.HEIGHT, x, z)) + 1);
            Mechanical.LOGGER.info("Town land at {} {}: {} buildings, {} trees, planned in {} ms", site.x(), site.z(), land.buildings.size(), land.trees.size(), (System.nanoTime() - t0) / 1_000_000);
            return land;
        }));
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

    /** The chunk a town is known by (its castle's): what its name, arms and standing hang on. */
    public static ChunkPos start(TownSites.Site site) {
        return ChunkPos.containing(new BlockPos(site.x(), 0, site.z()));
    }
}
