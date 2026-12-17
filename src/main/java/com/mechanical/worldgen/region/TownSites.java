package com.mechanical.worldgen.region;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import com.mechanical.worldgen.BareWorld;

/**
 * Where the walled town lands stand (docs/town-lands-plan.md), from the seed alone: the world in cells of {@link #CELL}
 * blocks, at most one town to a cell, on the gentlest dry ground in it clear of rivers, and never two within
 * {@link #APART} of each other. Chosen from the world's shape and the river network, so no region map is needed (the
 * terrain asks for the sites while it is made).
 */
public final class TownSites {
    /** A town land: the middle of its castle, its own seed, and how its drawn plan is turned (0-3 quarter turns, +4 mirrored first). */
    public record Site(int x, int z, long seed, int turn) {
        public double distance(double bx, double bz) {
            return Math.hypot(bx - x, bz - z);
        }
    }

    static final int CELL = 3584;
    /** The least between two towns' castles: about 2 000 blocks from wall to wall. */
    static final int APART = 2700;
    /** Farther out than this from its castle a town changes nothing. */
    public static final int REACH = 400;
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
    private final Map<Long, Found> best = new ConcurrentHashMap<>(), towns = new ConcurrentHashMap<>();

    TownSites(WorldShape shape, RiverNetwork rivers, long seed) {
        this.shape = shape;
        this.rivers = rivers;
        this.seed = seed;
    }

    /** The town whose land reaches within {@code margin} of x, z, or null. {@code margin} at most CELL - REACH. */
    public Site near(double x, double z, double margin) {
        double r = REACH + margin;
        for (int cx = Math.floorDiv((int) Math.floor(x - r), CELL); cx <= Math.floorDiv((int) Math.floor(x + r), CELL); cx++)
            for (int cz = Math.floorDiv((int) Math.floor(z - r), CELL); cz <= Math.floorDiv((int) Math.floor(z + r), CELL); cz++) {
                Site s = town(cx, cz);
                if (s != null && s.distance(x, z) < r) return s;
            }
        return null;
    }

    /** Every town whose castle lies in the box. */
    public List<Site> within(int minX, int minZ, int maxX, int maxZ) {
        List<Site> out = new ArrayList<>();
        for (int cx = Math.floorDiv(minX, CELL); cx <= Math.floorDiv(maxX, CELL); cx++)
            for (int cz = Math.floorDiv(minZ, CELL); cz <= Math.floorDiv(maxZ, CELL); cz++) {
                Site s = town(cx, cz);
                if (s != null && s.x >= minX && s.x <= maxX && s.z >= minZ && s.z <= maxZ) out.add(s);
            }
        return out;
    }

    /** How calm the 3D noise is at x, z: 1 over a town's land, so its ground is the engine's height and no cave opens in it. */
    float calm(double x, double z) {
        Site s = near(x, z, CALM - REACH);
        return s == null ? 0 : (float) (1 - WorldShape.smooth(REACH, CALM, s.distance(x, z)));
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
            double s = fit(x, z);
            if (s < score) {
                score = s;
                won = new Site(x, z, h, (int) (h >>> 40 & 7));
            }
        }
        return won == null ? NONE : new Found(won, 1 / score + (won.seed & 0xFFFF) * 1e-9);
    }

    /** How uneven the land is round x, z (lower is better), or MAX_VALUE where no town can stand. */
    private double fit(int x, int z) {
        WorldShape.Sample s = new WorldShape.Sample();
        // a quick look first: most spots are sea, peaks or the wrong climate
        double lo = 1e9, hi = -1e9;
        for (int i = 0; i < 9; i++) {
            shape.sample(x + (i % 3 - 1) * 250, z + (i / 3 - 1) * 250, s);
            double t = RouterValues.temperature(s.temperature, s.height);
            if (s.height < WorldShape.SEA + 3 || s.height > 150 || s.mountain > 0.3 || t < -0.35 || t > 0.35) return Double.MAX_VALUE;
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
