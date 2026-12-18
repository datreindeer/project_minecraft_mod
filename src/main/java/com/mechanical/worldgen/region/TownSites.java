package com.mechanical.worldgen.region;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.Supplier;

import com.mechanical.worldgen.BareWorld;
import com.mechanical.worldgen.WardLine;

/**
 * Where the walled town lands stand (docs/town-lands-plan.md), from the seed alone: the world in cells of {@link #CELL}
 * blocks, at most one town to a cell, on the gentlest dry ground in it clear of rivers, and never two within
 * {@link #APART} of each other; a third of them the large town, the rest the smaller one. Between them, on a finer grid of
 * {@link #VILLAGE_CELL}, the poor villages: one on the best ground of most cells, well clear of every town and of each other.
 * Chosen from the world's shape and the river network, so no region map is needed (the terrain asks for the sites while it
 * is made).
 */
public final class TownSites {
    /**
     * A town land: the middle of its castle (a village's: its green), its own seed, how its drawn plan is turned (0-3 quarter
     * turns, +4 mirrored first), its size: {@link #LARGE}, {@link #SMALL} or {@link #VILLAGE}, the climate it is built for, and
     * how warm its middle is (the router's temperature with height, as {@link #climate} reads it: what its fields grow, TownCrops).
     */
    public record Site(int x, int z, long seed, int turn, int size, com.mechanical.village.Medieval.Style style, float warmth) {
        public Site(int x, int z, long seed, int turn, int size) {
            this(x, z, seed, turn, size, com.mechanical.village.Medieval.Style.TEMPERATE);
        }

        public Site(int x, int z, long seed, int turn, int size, com.mechanical.village.Medieval.Style style) {
            this(x, z, seed, turn, size, style, style == com.mechanical.village.Medieval.Style.TEMPERATE ? 0 : 0.6F);
        }

        /** The same site built for another climate. */
        public Site in(com.mechanical.village.Medieval.Style s) {
            return s == style ? this : new Site(x, z, seed, turn, size, s);
        }

        public double distance(double bx, double bz) {
            return Math.hypot(bx - x, bz - z);
        }

        /** Farther out than this from its middle the land changes nothing. */
        public int reach() {
            return size == LARGE ? REACH : size == SMALL ? SMALL_REACH : VILLAGE_REACH;
        }

        public boolean village() {
            return size == VILLAGE;
        }
    }

    public static final int VILLAGE = 0, SMALL = 1, LARGE = 2;

    static final int CELL = 3584;
    /** The least between two towns' castles: about 2 000 blocks from wall to wall. */
    static final int APART = 2700;
    /** Farther out than this from its castle a large town changes nothing; the smaller town, a village. */
    public static final int REACH = 400, SMALL_REACH = 280, VILLAGE_REACH = 150;
    /** The villages' grid, and how near they may come to a town's middle, to each other, to spawn and to the Capital. */
    static final int VILLAGE_CELL = 1152, VILLAGE_OFF_TOWN = REACH + 420, VILLAGE_APART = 700, VILLAGE_SPAWN = 900, VILLAGE_CAPITAL = 1900;
    /** How much the ground may rise over a site (the middle nine tenths of it). */
    private static final int RISE = 34;
    private static final int SPAWN = 2600, CAPITAL = 2600;
    private static final double CALM = REACH + 40;

    private record Found(Site site, double rank) {}

    private static final Found NONE = new Found(null, 0);

    private final WorldShape shape;
    private final RiverNetwork rivers;
    private final long seed;
    /** The best ground of each cell, before its neighbours are asked; and the towns that stand. */
    private final Map<Long, Found> best = new ConcurrentHashMap<>(), towns = new ConcurrentHashMap<>(), villageBest = new ConcurrentHashMap<>(), villages = new ConcurrentHashMap<>();

    TownSites(WorldShape shape, RiverNetwork rivers, long seed) {
        this.shape = shape;
        this.rivers = rivers;
        this.seed = seed;
    }

    /** How far every town's and village's land keeps off The Old Ward's line, outside it. */
    public static final int WARD_MARGIN = com.mechanical.worldgen.WardensClearing.WIDEST + 24; // off the Wardens' Clearing too, the cursed bare ring just outside the wall
    /** The Old Ward's line of this seed's world (WardLine binds it before the world's first chunk), waiting for it; null: none known. */
    private volatile Supplier<WardLine> ward;
    private final Map<Site, Boolean> warded = new ConcurrentHashMap<>();

    /**
     * Binds The Old Ward's line: from then on no town or village whose land (and {@link #WARD_MARGIN}) reaches into The
     * Warded Wood stands, for every caller (the sites are only ever handed out through {@link #stands}). The line comes
     * from the climate alone, which never asks the sites (RouterValues.calm), so there is no cycle.
     */
    public void ward(Supplier<WardLine> line) {
        ward = line;
    }

    /** The site, or null where The Old Ward keeps it out. Waits for the line the first time a site is asked. */
    Site stands(Site s) {
        Supplier<WardLine> w = ward;
        if (s == null || w == null) return s;
        Boolean in = warded.get(s);
        if (in == null) warded.put(s, in = inWard(w.get(), s));
        return in ? null : s;
    }

    /** Whether the site's land, {@link #WARD_MARGIN} wider, reaches inside the line (its middle's distance to the line, and 256 points on each of two rings). */
    static boolean inWard(WardLine line, Site s) {
        if (line == null) return false;
        if (line.inside(s.x, s.z)) return true;
        double r = s.reach() + WARD_MARGIN;
        if (line.distance(s.x, s.z) < r) return true; // exact near the wall; far off a radial gap, so the rings below too
        for (double rr : new double[] {r / 2, r})
            for (int i = 0; i < 256; i++) { // dense: the line may cut a shallow chord through the edge between coarse points
                double a = Math.PI * i / 128;
                if (line.inside(s.x + rr * Math.cos(a), s.z + rr * Math.sin(a))) return true;
            }
        return false;
    }

    /** The town or village whose land reaches within {@code margin} of x, z, or null. {@code margin} at most VILLAGE_CELL - REACH. */
    public Site near(double x, double z, double margin) {
        Site s = town(x, z, margin);
        return s != null ? s : village(x, z, margin);
    }

    /** The town (not village) whose land reaches within {@code margin} of x, z, or null. */
    public Site town(double x, double z, double margin) {
        return town(x, z, margin, false);
    }

    /** As {@link #town(double, double, double)}; {@code raw} also a town The Old Ward keeps out (villages stay clear of its ground all the same). */
    private Site town(double x, double z, double margin, boolean raw) {
        double r = REACH + margin;
        for (int cx = Math.floorDiv((int) Math.floor(x - r), CELL); cx <= Math.floorDiv((int) Math.floor(x + r), CELL); cx++)
            for (int cz = Math.floorDiv((int) Math.floor(z - r), CELL); cz <= Math.floorDiv((int) Math.floor(z + r), CELL); cz++) {
                Site s = town(cx, cz);
                if (s != null && s.distance(x, z) < s.reach() + margin && (raw || stands(s) != null)) return s;
            }
        return null;
    }

    private Site village(double x, double z, double margin) {
        double r = VILLAGE_REACH + margin;
        for (int cx = Math.floorDiv((int) Math.floor(x - r), VILLAGE_CELL); cx <= Math.floorDiv((int) Math.floor(x + r), VILLAGE_CELL); cx++)
            for (int cz = Math.floorDiv((int) Math.floor(z - r), VILLAGE_CELL); cz <= Math.floorDiv((int) Math.floor(z + r), VILLAGE_CELL); cz++) {
                Site s = village(cx, cz);
                if (s != null && s.distance(x, z) < r && stands(s) != null) return s;
            }
        return null;
    }

    /** Every village whose middle lies in the box. */
    public List<Site> villages(int minX, int minZ, int maxX, int maxZ) {
        return villages(minX, minZ, maxX, maxZ, false);
    }

    /** As {@link #villages(int, int, int, int)}; {@code raw} also those The Old Ward keeps out (for its test). */
    public List<Site> villages(int minX, int minZ, int maxX, int maxZ, boolean raw) {
        List<Site> out = new ArrayList<>();
        for (int cx = Math.floorDiv(minX, VILLAGE_CELL); cx <= Math.floorDiv(maxX, VILLAGE_CELL); cx++)
            for (int cz = Math.floorDiv(minZ, VILLAGE_CELL); cz <= Math.floorDiv(maxZ, VILLAGE_CELL); cz++) {
                Site s = village(cx, cz);
                if (s != null && s.x >= minX && s.x <= maxX && s.z >= minZ && s.z <= maxZ && (raw || stands(s) != null)) out.add(s);
            }
        return out;
    }

    /** Every town (not village) whose castle lies in the box. */
    public List<Site> within(int minX, int minZ, int maxX, int maxZ) {
        List<Site> out = new ArrayList<>();
        for (int cx = Math.floorDiv(minX, CELL); cx <= Math.floorDiv(maxX, CELL); cx++)
            for (int cz = Math.floorDiv(minZ, CELL); cz <= Math.floorDiv(maxZ, CELL); cz++) {
                Site s = town(cx, cz);
                if (s != null && s.x >= minX && s.x <= maxX && s.z >= minZ && s.z <= maxZ && stands(s) != null) out.add(s);
            }
        return out;
    }

    /** How calm the 3D noise is at x, z: 1 over a town's land, so its ground is the engine's height and no cave opens in it. */
    float calm(double x, double z) {
        Site s = near(x, z, CALM - REACH);
        return s == null ? 0 : (float) (1 - WorldShape.smooth(s.reach(), s.reach() + CALM - REACH, s.distance(x, z)));
    }

    private Site town(int cx, int cz) {
        long key = RiverNetwork.key(cx, cz);
        Found f = towns.get(key);
        if (f == null) {
            Found mine = best(cx, cz);
            // of two grounds too near each other the better keeps its town (one cell round is enough: APART < CELL)
            for (int dx = -1; dx <= 1 && mine.site != null; dx++)
                for (int dz = -1; dz <= 1 && mine.site != null; dz++) {
                    Found o = dx == 0 && dz == 0 ? NONE : best(cx + dx, cz + dz);
                    if (o.site != null && o.rank > mine.rank && o.site.distance(mine.site.x, mine.site.z) < APART) mine = NONE;
                }
            towns.put(key, f = mine);
        }
        return f.site;
    }

    private Found best(int cx, int cz) {
        long key = RiverNetwork.key(cx, cz);
        Found f = best.get(key);
        if (f == null) best.put(key, f = search(cx, cz)); // two threads may both look: the same answer
        return f;
    }

    /** Every 448 blocks of the cell a likely spot, the gentlest that is fit. */
    private Found search(int cx, int cz) {
        Site won = null;
        double score = Double.MAX_VALUE;
        RiverNetwork.Capital cap = rivers.capital();
        for (int i = 0; i < 64; i++) {
            long h = Simplex.mix(seed ^ Simplex.mix(cx * 0x632BE59BD9B4E019L + cz * 0x9E3779B97F4A7C15L + i * 0xD6E8FEB86659FD93L + 0x746F776EL));
            int x = cx * CELL + (i & 7) * 448 + (int) (h >>> 8 & 0x1FF) * 448 / 512, z = cz * CELL + (i >> 3) * 448 + (int) (h >>> 24 & 0x1FF) * 448 / 512;
            if (Math.hypot(x, z) < SPAWN && !BareWorld.ON || Math.hypot(x, z) < 1000 || Math.hypot(x - cap.x0, z - cap.z0) < CAPITAL) continue;
            var style = climate(x, z, 250);
            double s = style == null ? Double.MAX_VALUE : fit(x, z);
            if (s < score) {
                score = s;
                won = new Site(x, z, h, (int) (h >>> 40 & 7), Math.floorMod(h >>> 44, 3) == 0 ? LARGE : SMALL, style, warmth(x, z));
            }
        }
        return won == null ? NONE : new Found(won, 1 / score + (won.seed & 0xFFFF) * 1e-9);
    }

    private Site village(int cx, int cz) {
        long key = RiverNetwork.key(cx, cz);
        Found f = villages.get(key);
        if (f == null) {
            Found mine = villageBest(cx, cz);
            for (int dx = -1; dx <= 1 && mine.site != null; dx++)
                for (int dz = -1; dz <= 1 && mine.site != null; dz++) {
                    Found o = dx == 0 && dz == 0 ? NONE : villageBest(cx + dx, cz + dz);
                    if (o.site != null && o.rank > mine.rank && o.site.distance(mine.site.x, mine.site.z) < VILLAGE_APART) mine = NONE;
                }
            villages.put(key, f = mine);
        }
        return f.site;
    }

    private Found villageBest(int cx, int cz) {
        long key = RiverNetwork.key(cx, cz);
        Found f = villageBest.get(key);
        if (f == null) villageBest.put(key, f = villageSearch(cx, cz));
        return f;
    }

    /** Most cells get a village (one in five none), on the gentlest of sixteen spots of the cell well off every town. */
    private Found villageSearch(int cx, int cz) {
        long cell = Simplex.mix(seed ^ Simplex.mix(cx * 0x632BE59BD9B4E019L + cz * 0x9E3779B97F4A7C15L + 0x76696C6CL));
        if ((cell >>> 12 & 7) < 2) return NONE;
        Site won = null;
        double score = Double.MAX_VALUE;
        RiverNetwork.Capital cap = rivers.capital();
        int step = VILLAGE_CELL / 4;
        for (int i = 0; i < 16; i++) {
            long h = Simplex.mix(cell + i * 0xD6E8FEB86659FD93L);
            int x = cx * VILLAGE_CELL + (i & 3) * step + 40 + (int) ((h >>> 8 & 0x3FF) * (step - 80) / 1024), z = cz * VILLAGE_CELL + (i >> 2) * step + 40 + (int) ((h >>> 24 & 0x3FF) * (step - 80) / 1024);
            if (Math.hypot(x, z) < VILLAGE_SPAWN && !BareWorld.ON || Math.hypot(x - cap.x0, z - cap.z0) < VILLAGE_CAPITAL || town(x, z, VILLAGE_OFF_TOWN - REACH, true) != null) continue;
            var style = climate(x, z, 100);
            double s = style == null ? Double.MAX_VALUE : villageFit(x, z);
            if (s < score) {
                score = s;
                won = new Site(x, z, h, (int) (h >>> 40 & 7), VILLAGE, style, warmth(x, z));
            }
        }
        return won == null ? NONE : new Found(won, 1 / score + (won.seed & 0xFFFF) * 1e-9);
    }

    /** As {@link #fit}, over a village's smaller ground; the climate may be any but desert, savanna, snow and jungle. */
    private double villageFit(int x, int z) {
        WorldShape.Sample s = new WorldShape.Sample();
        shape.sample(x, z, s);
        if (s.height < WorldShape.SEA + 3 || s.height > 140 || s.mountain > 0.25) return Double.MAX_VALUE;
        RegionRivers near = rivers.near(x - 130, z - 130, x + 130, z + 130, (int) RegionRivers.REACH);
        RegionRivers.Hit hit = new RegionRivers.Hit();
        double lo = 1e9, hi = -1e9, steep = 0;
        int n = 0;
        for (int dz = -112; dz <= 112; dz += 16) {
            double last = Double.NaN;
            for (int dx = -112; dx <= 112; dx += 16) {
                if (dx * dx + dz * dz > 112 * 112) continue;
                double g = shape.groundHeight(x + dx, z + dz);
                if (g < WorldShape.SEA + 2) return Double.MAX_VALUE;
                if (!near.isEmpty()) {
                    near.nearest(x + dx, z + dz, hit);
                    if (hit.dist < 16) return Double.MAX_VALUE;
                }
                lo = Math.min(lo, g);
                hi = Math.max(hi, g);
                if (!Double.isNaN(last)) steep += (g - last) * (g - last);
                last = g;
                n++;
            }
        }
        return hi - lo > 18 ? Double.MAX_VALUE : 1 + hi - lo + steep / n;
    }

    /**
     * The climate a town at x, z is built for, as vanilla's biome table reads the router's climate there (ModBiomes): hot
     * (temperature band 4) is desert or badlands, warm and dry (band 3, humidity under -0.1) savanna, the mild bands the
     * temperate town; null for cold or warm and wet (jungle) land, or where the land {@code span} round it is not all one.
     */
    private com.mechanical.village.Medieval.Style climate(int x, int z, int span) {
        WorldShape.Sample s = new WorldShape.Sample();
        com.mechanical.village.Medieval.Style style = null;
        for (int i = 0; i < 9; i++) {
            int px = x + (i % 3 - 1) * span, pz = z + (i / 3 - 1) * span;
            shape.sample(px, pz, s);
            double t = RouterValues.temperature(s.temperature, s.height);
            double wet = RouterValues.humidity(s.humidity + shape.rain(px, pz, s.height), s.continent);
            var here = t >= 0.6 ? com.mechanical.village.Medieval.Style.DESERT : t >= 0.2 && wet < -0.15 ? com.mechanical.village.Medieval.Style.SAVANNA
                    : t >= -0.35 && t <= 0.35 && (t < 0.2 || wet > -0.05) ? com.mechanical.village.Medieval.Style.TEMPERATE : null;
            if (here == null || style != null && here != style) return null;
            style = here;
        }
        return style;
    }

    /** The router's temperature at x, z with its height, as {@link #climate} reads it. */
    private float warmth(int x, int z) {
        WorldShape.Sample s = new WorldShape.Sample();
        shape.sample(x, z, s);
        return (float) RouterValues.temperature(s.temperature, s.height);
    }

    /** How uneven the land is round x, z (lower is better), or MAX_VALUE where no town can stand. */
    private double fit(int x, int z) {
        WorldShape.Sample s = new WorldShape.Sample();
        // a quick look first: most spots are sea, peaks or the wrong climate
        double lo = 1e9, hi = -1e9;
        for (int i = 0; i < 9; i++) {
            shape.sample(x + (i % 3 - 1) * 250, z + (i / 3 - 1) * 250, s);
            if (s.height < WorldShape.SEA + 3 || s.height > 150 || s.mountain > 0.3) return Double.MAX_VALUE;
            lo = Math.min(lo, s.height);
            hi = Math.max(hi, s.height);
        }
        if (hi - lo > RISE) return Double.MAX_VALUE;
        RegionRivers near = rivers.near(x - REACH, z - REACH, x + REACH, z + REACH, (int) RegionRivers.REACH);
        RegionRivers.Hit hit = new RegionRivers.Hit();
        double[] heights = new double[33 * 33];
        int n = 0;
        double steep = 0;
        for (int dz = -384; dz <= 384; dz += 24) {
            double last = Double.NaN;
            for (int dx = -384; dx <= 384; dx += 24) {
                if (dx * dx + dz * dz > 384 * 384) continue;
                double g = shape.groundHeight(x + dx, z + dz);
                if (g < WorldShape.SEA + 2) return Double.MAX_VALUE;
                if (!near.isEmpty()) {
                    near.nearest(x + dx, z + dz, hit);
                    if (hit.dist < 20) return Double.MAX_VALUE;
                }
                heights[n++] = g;
                if (!Double.isNaN(last)) steep += (g - last) * (g - last);
                last = g;
            }
        }
        java.util.Arrays.sort(heights, 0, n);
        double rise = heights[n - 1 - n / 20] - heights[n / 20];
        return rise > RISE ? Double.MAX_VALUE : 1 + rise + steep / n;
    }
}
