package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.levelgen.Heightmap;

import com.mechanical.worldgen.region.RegionEngine;

/**
 * The fixed points of The Warded Wood in a new world (docs/warded-wood-ruins-plan.md §2): the World Spawn, Eldrin's
 * house, Lindholt and Ashford. A pure function of the seed, worked out on any worldgen thread before a chunk exists (the
 * noise's base heights, the biome source, the region engine and the road network's structure starts), so the roads
 * inside the wall can be planned to them. Each keeps the rules its building used to probe the generated ground with.
 */
final class WardAnchors {
    /** {@code lindholtTurn}: the way Lindholt's drawing's south faces (towards its water). Missing anchors are null. */
    record Anchors(BlockPos spawn, @Nullable BlockPos eldrin, @Nullable BlockPos lindholt, Direction lindholtTurn, @Nullable BlockPos ashford) {}

    /** Ashford (§3): its distance from the spawn, its footprint's radius, how far from Eldrin and Lindholt. */
    static final int ASHFORD_NEAR = 600, ASHFORD_FAR = 1000, ASHFORD_R = 90, ASHFORD_APART = 300;
    /** The three roads leave the spawn this far apart (degrees) where the land allows. */
    static final double APART = 100;

    static @Nullable Anchors compute(RoadNetwork net) {
        WardLine line = WardLine.of(net);
        if (line == null) return null;
        BlockPos spawn = spawn(net, p -> true);
        BlockPos eldrin = eldrin(net, spawn);
        int[] l = lindholt(net, line, spawn, eldrin);
        BlockPos lindholt = l == null ? null : new BlockPos(l[0], 0, l[1]);
        BlockPos ashford = ashford(net, line, spawn, eldrin, lindholt);
        return new Anchors(spawn, eldrin, lindholt, l == null ? Direction.SOUTH : Direction.from2DDataValue(l[2]), ashford);
    }

    // ---- ground and room, from the seed ----

    /** The walking height at x,z by the noise, or MIN_VALUE where water stands there (sea, lake or one of the engine's rivers). */
    static int dry(RoadNetwork net, int x, int z) {
        var w = net.world;
        int floor = w.gen().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, w.heights(), w.rs());
        int top = w.gen().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, w.heights(), w.rs());
        return top > floor || net.rivers.water(x, z, new int[2]) ? Integer.MIN_VALUE : floor;
    }

    /** No connected structure (town, Tribe Village, Ancient Oak, ...) within r of x,z. */
    static boolean clear(RoadNetwork net, int x, int z, int r) {
        for (boolean towns : new boolean[] {true, false})
            for (RoadNetwork.Place p : net.places(x - r - 200, z - r - 200, x + r + 200, z + r + 200, towns)) {
                int[] b = p.wall();
                double d = b != null ? Math.hypot(Math.max(0, Math.max(b[0] - x, x - b[2])), Math.max(0, Math.max(b[1] - z, z - b[3])))
                        : Math.hypot(p.x() - x, p.z() - z) - p.radius();
                if (d < r) return false;
            }
        return true;
    }

    static double bearing(BlockPos from, int x, int z) {
        return Math.atan2(z - from.getZ(), x - from.getX());
    }

    /** The angle between two bearings, degrees 0-180. */
    static double apart(double a, double b) {
        double d = Math.abs(Math.toDegrees(a - b)) % 360;
        return Math.min(d, 360 - d);
    }

    // ---- the World Spawn (SpawnMonument) ----

    /** {@code free}: what else a site's column must pass (RoadNetwork.planSpawn: off the main roads). */
    static BlockPos spawn(RoadNetwork net, Predicate<BlockPos> free) {
        var source = net.world.gen().getBiomeSource().createUncachedResolver(net.world.rs());
        int sea = net.world.gen().getSeaLevel();
        Predicate<BlockPos> forest = p -> SpawnMonument.isForest(source.getNoiseBiome(p.getX() >> 2, sea >> 2, p.getZ() >> 2));
        // the nearest forest to 0,0, as SpawnMonument.forestNear (32 apart)
        BlockPos near = null;
        for (int r = 0; r <= SpawnMonument.FOREST_RADIUS && near == null; r += 32)
            for (int dx = -r; dx <= r && near == null; dx += 32)
                for (int dz = -r; dz <= r; dz += 32)
                    if (Math.max(Math.abs(dx), Math.abs(dz)) == r && forest.test(new BlockPos(dx, 0, dz))) {
                        near = new BlockPos(dx, 0, dz);
                        break;
                    }
        if (near == null) near = BlockPos.ZERO;
        BlockPos from = near;
        Predicate<BlockPos> all = p -> forest.test(p) && Direction.Plane.HORIZONTAL.stream().allMatch(d -> forest.test(p.relative(d, 20)));
        BlockPos at = site(net, from, all.and(free));
        if (at == null) at = site(net, from, forest.and(free));
        if (at == null) at = site(net, from, free);
        if (at == null) at = site(net, from, p -> true);
        return at != null ? at : from;
    }

    /** As SpawnMonument.site: spiralling out 8 apart, the first column with dry ground even within 2 under the whole ruin. */
    private static @Nullable BlockPos site(RoadNetwork net, BlockPos near, Predicate<BlockPos> ok) {
        BlockPos best = null;
        int bestSpread = Integer.MAX_VALUE;
        for (int ring = 0; ring <= 8; ring++)
            for (int dx = -ring; dx <= ring; dx++)
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int x = near.getX() + dx * 8, z = near.getZ() + dz * 8, lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                    if (!ok.test(new BlockPos(x, 0, z))) continue;
                    boolean dry = true;
                    for (int sx = -8; sx <= 8 && dry; sx += 4)
                        for (int sz = -8; sz <= 8 && dry; sz += 4) {
                            int g = dry(net, x + sx, z + sz);
                            dry = g != Integer.MIN_VALUE;
                            lo = Math.min(lo, g);
                            hi = Math.max(hi, g);
                        }
                    if (!dry || hi - lo >= bestSpread || !clear(net, x, z, 24)) continue;
                    if (hi - lo <= 2) return new BlockPos(x, 0, z);
                    bestSpread = hi - lo;
                    best = new BlockPos(x, 0, z);
                }
        return best;
    }

    // ---- Eldrin's house (EldrinHouse.establishNear) ----

    private static @Nullable BlockPos eldrin(RoadNetwork net, BlockPos monument) {
        RandomSource r = RandomSource.create(net.world.state().getLevelSeed() ^ 0x454C4452494EL);
        List<BlockPos> spots = new ArrayList<>();
        for (int cx = -EldrinHouse.FAR; cx <= EldrinHouse.FAR; cx += 48)
            for (int cz = -EldrinHouse.FAR; cz <= EldrinHouse.FAR; cz += 48) {
                BlockPos p = new BlockPos(((monument.getX() + cx) >> 4) * 16 + 8, 0, ((monument.getZ() + cz) >> 4) * 16 + 8);
                double d = Math.hypot(p.getX() - monument.getX(), p.getZ() - monument.getZ());
                if (d >= EldrinHouse.NEAR && d <= EldrinHouse.FAR) spots.add(p);
            }
        Collections.shuffle(spots, new java.util.Random(r.nextLong()));
        BlockPos best = null;
        int bestSpread = Integer.MAX_VALUE;
        for (int i = 0; i < spots.size() && bestSpread > 3 && (i < 40 || best == null); i++) {
            BlockPos p = spots.get(i);
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
            boolean dry = true;
            for (int dx = -10; dx <= 10 && dry; dx += 5)
                for (int dz = -8; dz <= 8 && dry; dz += 4) {
                    int g = dry(net, p.getX() + dx, p.getZ() + dz);
                    dry = g != Integer.MIN_VALUE;
                    lo = Math.min(lo, g);
                    hi = Math.max(hi, g);
                }
            if (dry && hi - lo < bestSpread && clear(net, p.getX(), p.getZ(), 30)) {
                bestSpread = hi - lo;
                best = p;
            }
        }
        return best;
    }

    // ---- Lindholt (Lindholt.establishNear) ----

    /** {x, z, turn} of the village, or null; away from Eldrin's bearing where the seed has such a site. */
    private static int @Nullable [] lindholt(RoadNetwork net, WardLine line, BlockPos spawn, @Nullable BlockPos eldrin) {
        RegionEngine engine = net.rivers;
        List<int[]> all = new ArrayList<>(Lindholt.sites(engine, line, spawn.getX(), spawn.getZ(), eldrin, false));
        for (int[] s : Lindholt.sites(engine, line, spawn.getX(), spawn.getZ(), eldrin, true))
            if (all.stream().noneMatch(t -> t[0] == s[0] && t[1] == s[1])) all.add(s);
        double away = eldrin == null ? Double.NaN : bearing(spawn, eldrin.getX(), eldrin.getZ());
        for (boolean wide : new boolean[] {true, false}) {
            List<int[]> tried = new ArrayList<>();
            int[] best = null;
            int bestSpread = Lindholt.MAX_SPREAD + 1;
            for (int[] s : all) {
                if (bestSpread <= 4 || tried.size() >= 40) break;
                if (wide && !Double.isNaN(away) && apart(bearing(spawn, s[0], s[1]), away) < APART) continue;
                if (tried.stream().anyMatch(t -> Math.abs(t[0] - s[0]) < 64 && Math.abs(t[1] - s[1]) < 64)) continue;
                tried.add(s);
                int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
                boolean dry = true;
                for (int u = -24; u <= 24 && dry; u += 8)
                    for (int v = -24; v <= 24 && dry; v += 8) {
                        int g = dry(net, s[0] + u, s[1] + v);
                        dry = g != Integer.MIN_VALUE;
                        lo = Math.min(lo, g);
                        hi = Math.max(hi, g);
                    }
                if (dry && hi - lo < bestSpread && clear(net, s[0], s[1], 40)) {
                    best = s;
                    bestSpread = hi - lo;
                }
            }
            if (best != null) return new int[] {(best[0] >> 4) * 16 + 8, (best[1] >> 4) * 16 + 8, best[2]};
        }
        return null;
    }

    // ---- Ashford (§3, built in a later phase: only its site now) ----

    /**
     * Ashford's middle: inside the wall with its whole footprint, {@link #ASHFORD_NEAR}-{@link #ASHFORD_FAR} from the
     * spawn, {@link #ASHFORD_APART} from Eldrin and Lindholt and off their bearings, on the flattest dry land found.
     */
    private static @Nullable BlockPos ashford(RoadNetwork net, WardLine line, BlockPos spawn, @Nullable BlockPos eldrin, @Nullable BlockPos lindholt) {
        RegionEngine engine = net.rivers;
        List<Double> taken = new ArrayList<>();
        for (BlockPos p : new BlockPos[] {eldrin, lindholt}) if (p != null) taken.add(bearing(spawn, p.getX(), p.getZ()));
        int[] water = new int[2];
        for (double wide : new double[] {APART, 70}) {
            List<int[]> found = new ArrayList<>(); // {x, z, spread}
            for (int x = spawn.getX() - ASHFORD_FAR; x <= spawn.getX() + ASHFORD_FAR; x += 40)
                for (int z = spawn.getZ() - ASHFORD_FAR; z <= spawn.getZ() + ASHFORD_FAR; z += 40) {
                    double d = Math.hypot(x - spawn.getX(), z - spawn.getZ());
                    if (d < ASHFORD_NEAR || d > ASHFORD_FAR || line.distance(x, z) > -(ASHFORD_R + 40)) continue;
                    if (eldrin != null && Math.hypot(x - eldrin.getX(), z - eldrin.getZ()) < ASHFORD_APART) continue;
                    if (lindholt != null && Math.hypot(x - lindholt.getX(), z - lindholt.getZ()) < ASHFORD_APART) continue;
                    double b = bearing(spawn, x, z);
                    if (taken.stream().anyMatch(t -> apart(t, b) < wide)) continue;
                    float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
                    boolean dry = true;
                    for (int u = -ASHFORD_R; u <= ASHFORD_R && dry; u += 18)
                        for (int v = -ASHFORD_R; v <= ASHFORD_R && dry; v += 18) {
                            if (u * u + v * v > ASHFORD_R * ASHFORD_R) continue;
                            if (engine.water(x + u, z + v, water) || net.coarse(x + u, z + v) < RoadPlanner.WET + 1) dry = false;
                            float h = engine.get(RegionEngine.Field.HEIGHT, x + u, z + v);
                            lo = Math.min(lo, h);
                            hi = Math.max(hi, h);
                        }
                    if (dry) found.add(new int[] {x, z, Math.round(hi - lo)});
                }
            found.sort(java.util.Comparator.<int[]>comparingInt(s -> s[2]).thenComparingDouble(s -> Math.abs(Math.hypot(s[0] - spawn.getX(), s[1] - spawn.getZ()) - 800))
                    .thenComparingInt(s -> s[0]).thenComparingInt(s -> s[1]));
            for (int i = 0; i < Math.min(found.size(), 20); i++)
                if (clear(net, found.get(i)[0], found.get(i)[1], ASHFORD_R)) return new BlockPos(found.get(i)[0], 0, found.get(i)[1]);
        }
        return null;
    }

    private WardAnchors() {}
}
