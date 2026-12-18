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
    final RiverNetwork rivers;
    private final TownSites towns;
    private final ConcurrentHashMap<Long, Entry> regions = new ConcurrentHashMap<>();
    private final AtomicLong clock = new AtomicLong();

    private record Entry(CompletableFuture<RegionMap> map, AtomicLong used) {}

    private RegionEngine(long seed) {
        this.seed = seed;
        this.shape = new WorldShape(seed);
        this.rivers = new RiverNetwork(shape, seed);
        this.towns = new TownSites(shape, rivers, seed);
    }

    public static RegionEngine of(long seed) {
        return ENGINES.computeIfAbsent(seed, RegionEngine::new);
    }

    /** Where this seed's walled town lands stand. */
    public TownSites towns() {
        return towns;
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
                    fresh.map.complete(new RegionMap(shape, rivers, seed, rx, rz));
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
        RouterValues.Column c = new RouterValues.Column();
        column(x, z, c);
        return switch (field) {
            case HEIGHT -> c.height;
            case MOUNTAIN -> c.mountain;
            case COAST -> c.coast;
            case HILLS -> c.hills;
            case TEMPERATURE -> c.temperature;
            case HUMIDITY -> c.humidity;
        };
    }

    /** Every field of one column at once, blended across region borders: up to four regions near a corner. */
    void column(double x, double z, RouterValues.Column out) {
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

        out.height = out.mountain = out.coast = out.hills = out.temperature = out.humidity = 0;
        RegionMap own = region(rx, rz);
        add(out, own, x, z, wx * wz);
        if (nx != 0) add(out, region(rx + nx, rz), x, z, (1 - wx) * wz);
        if (nz != 0) add(out, region(rx, rz + nz), x, z, wx * (1 - wz));
        if (nx != 0 && nz != 0) add(out, region(rx + nx, rz + nz), x, z, (1 - wx) * (1 - wz));
        // the river channel at full resolution, from this region's rivers (they cover its kept band too)
        own.rivers.nearest(x, z, out.river);
        out.height = (float) rivers.capital().lay(x, z, out.height, out); // the land round the Capital laid to its walls
        out.townCalm = false; // added only when the 3D noise asks (RouterValues.calm)
        out.ground = out.height;
        out.height = (float) RegionRivers.channel(out.height, out.river);
        out.x = x;
        out.z = z;
    }

    /**
     * Water the river feature should place in a column: {@code out[0]} the water level, {@code out[1]} the bed (the
     * first block of water is bed + 1). False where no river or lake water is.
     */
    public boolean water(int x, int z, int[] out) {
        RouterValues.Column c = new RouterValues.Column();
        column(x, z, c);
        if (c.river.dist >= 0 || c.river.dist == Double.MAX_VALUE) return false;
        // at sea level the water stops at y 62, Minecraft's sea surface (the aquifer fills the same): a block higher it
        // would stand above the sea and need walls; the stretch above spills into it
        out[0] = c.river.level <= WorldShape.SEA ? WorldShape.SEA - 1 : c.river.level;
        out[1] = (int) Math.floor(c.height);
        return out[1] < out[0];
    }

    /**
     * The Capital's site (docs/capital-plan.md): its middle, its base, the river's line (MIN_VALUE: no river runs through
     * it), and the ground its plan's levels stand on (the base, or without a river where the land round it meets the plan).
     */
    public record Capital(int x, int z, int base, int ground) {}

    /** This seed's Capital: on a river of the network, which is led in at its north water gate and out at its south one. */
    public Capital capital() {
        RiverNetwork.Capital c = rivers.capital();
        return new Capital(c.x0, c.z0, c.base, c.ground);
    }

    /** Is a river or lake (its water, not its banks) within {@code within} blocks? Roads cross those by bridge. */
    public boolean riverNear(int x, int z, double within) {
        RouterValues.Column c = new RouterValues.Column();
        column(x, z, c);
        return c.river.dist < within;
    }

    /** Lake middles (or river stretches at least {@code minWidth} wide) within {@code radius} of x, z, nearest first, as {x, z, level}. */
    public java.util.List<int[]> waters(int x, int z, int radius, boolean lakes, double minWidth) {
        return rivers.near(x - radius, z - radius, x + radius, z + radius, 0).spots(lakes, minWidth).stream()
                .filter(s -> Math.hypot(s[0] - x, s[1] - z) <= radius)
                .sorted(java.util.Comparator.<int[]>comparingDouble(s -> Math.hypot(s[0] - x, s[1] - z)).thenComparingInt(s -> s[0]))
                .toList();
    }

    private static void add(RouterValues.Column out, RegionMap m, double x, double z, double w) {
        out.height += (float) (w * m.at(m.height, x, z));
        out.mountain += (float) (w * m.at(m.mountain, x, z));
        out.coast += (float) (w * m.at(m.coast, x, z));
        out.hills += (float) (w * m.at(m.hills, x, z));
        out.temperature += (float) (w * m.at(m.temperature, x, z));
        out.humidity += (float) (w * m.at(m.humidity, x, z));
    }

    private static double blend(double t) {
        return t * t * (3 - 2 * t);
    }
}
