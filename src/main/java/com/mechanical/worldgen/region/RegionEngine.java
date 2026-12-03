package com.mechanical.worldgen.region;

import java.util.Iterator;
import java.util.Map;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.atomic.AtomicLong;

/**
 * The region engine of one world seed (docs/region-engine-plan.md): builds {@link RegionMap}s on demand, keeps the
 * most recently used ones, and answers field values at any block position, cross-fading neighbouring regions over
 * their shared {@link RegionMap#BAND} so region borders never show. Thread-safe: worldgen threads share one engine.
 */
public final class RegionEngine {
    public enum Field { HEIGHT, MOUNTAIN, COAST, HILLS, TEMPERATURE, HUMIDITY }

    /** Regions kept in memory per engine (about 1.9 MB each). */
    static int cacheSize = 48;
    private static final Map<Long, RegionEngine> ENGINES = new ConcurrentHashMap<>();

    final long seed;
    final WorldShape shape;
    private final ConcurrentHashMap<Long, Entry> regions = new ConcurrentHashMap<>();
    private final AtomicLong clock = new AtomicLong();

    private record Entry(CompletableFuture<RegionMap> map, AtomicLong used) {}

    private RegionEngine(long seed) {
        this.seed = seed;
        this.shape = new WorldShape(seed);
    }

    public static RegionEngine of(long seed) {
        return ENGINES.computeIfAbsent(seed, RegionEngine::new);
    }

    RegionMap region(int rx, int rz) {
        long key = ((long) rx << 32) ^ (rz & 0xFFFFFFFFL);
        long now = clock.incrementAndGet();
        Entry e = regions.get(key);
        if (e == null) {
            Entry fresh = new Entry(new CompletableFuture<>(), new AtomicLong(now));
            e = regions.putIfAbsent(key, fresh);
            if (e == null) {
                e = fresh;
                try {
                    fresh.map.complete(new RegionMap(shape, seed, rx, rz));
                } catch (Throwable t) {
                    regions.remove(key);
                    fresh.map.completeExceptionally(t);
                }
                if (regions.size() > cacheSize) evict();
            }
        }
        e.used.set(now);
        return e.map.join();
    }

    private synchronized void evict() {
        while (regions.size() > cacheSize) {
            long oldest = Long.MAX_VALUE, oldestKey = 0;
            for (Iterator<Map.Entry<Long, Entry>> it = regions.entrySet().iterator(); it.hasNext();) {
                Map.Entry<Long, Entry> en = it.next();
                if (en.getValue().map.isDone() && en.getValue().used.get() < oldest) {
                    oldest = en.getValue().used.get();
                    oldestKey = en.getKey();
                }
            }
            if (oldest == Long.MAX_VALUE) return;
            regions.remove(oldestKey);
        }
    }

    /** The value of a field at a block position, blended across region borders. */
    public float get(Field field, double x, double z) {
        double band = RegionMap.BAND * RegionMap.CELL;
        int rx = Math.floorDiv((int) Math.floor(x), RegionMap.SIZE), rz = Math.floorDiv((int) Math.floor(z), RegionMap.SIZE);
        double ux = x - rx * (double) RegionMap.SIZE, uz = z - rz * (double) RegionMap.SIZE;
        // per axis: the neighbour on the near side and the weight of this region (1 away from the band)
        int nx = 0, nz = 0;
        double wx = 1, wz = 1;
        if (ux < band) { nx = -1; wx = blend(0.5 + ux / (2 * band)); }
        else if (ux > RegionMap.SIZE - band) { nx = 1; wx = blend(0.5 + (RegionMap.SIZE - ux) / (2 * band)); }
        if (uz < band) { nz = -1; wz = blend(0.5 + uz / (2 * band)); }
        else if (uz > RegionMap.SIZE - band) { nz = 1; wz = blend(0.5 + (RegionMap.SIZE - uz) / (2 * band)); }

        double v = wx * wz * value(region(rx, rz), field, x, z);
        if (nx != 0) v += (1 - wx) * wz * value(region(rx + nx, rz), field, x, z);
        if (nz != 0) v += wx * (1 - wz) * value(region(rx, rz + nz), field, x, z);
        if (nx != 0 && nz != 0) v += (1 - wx) * (1 - wz) * value(region(rx + nx, rz + nz), field, x, z);
        return (float) v;
    }

    private static double blend(double t) {
        return t * t * (3 - 2 * t);
    }

    private static float value(RegionMap m, Field f, double x, double z) {
        return m.at(switch (f) {
            case HEIGHT -> m.height;
            case MOUNTAIN -> m.mountain;
            case COAST -> m.coast;
            case HILLS -> m.hills;
            case TEMPERATURE -> m.temperature;
            case HUMIDITY -> m.humidity;
        }, x, z);
    }
}
