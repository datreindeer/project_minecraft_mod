package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;

import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.tags.BiomeTags;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.Climate;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;

/**
 * The Wardens' Clearing (docs/wardens-clearing-plan.md §1): a dry, treeless ring 80 to 130 blocks wide just outside The
 * Old Ward, where the old kings had the forest cut back. Only the biome changes (MultiNoiseBiomeSourceMixin through
 * {@link #resolver}); the terrain is the noise's as before. Rivers, seas and coasts keep their own biomes.
 * <p>
 * The ring: {@code 0 < d <= width} with d = {@link WardLine#distance}. The width swings smoothly along the ring's arc
 * length (a periodic noise, knots about every 220 blocks) and the edge is ragged with a little 2D noise.
 * Everything here follows from the seed and the line, so every chunk, /locate and the map agree.
 */
public final class WardensClearing {
    static final double MEAN = 105, SWING = 20, RAGGED = 5;
    /** The narrowest and widest the ring ever is. */
    public static final int NARROWEST = 80, WIDEST = 130;
    /** No column farther out than this from 0,0 (or closer in than WardLine.MIN) is ever looked at: it costs nothing elsewhere. */
    static final int REACH = WardLine.MAX + WIDEST + 8;

    // ---- the ring ----

    /** The ring's width at arc length s on the line (blocks), for the column x,z. */
    static double width(WardLine line, double s, double x, double z) {
        return MEAN + SWING * along(line, s) + RAGGED * ragged(line.seed, x, z);
    }

    /** The ring's width by x,z (people.WardCurse's band reaches across it). */
    public static double width(WardLine line, double x, double z) {
        double[] at = new double[4];
        line.nearest(x, z, at);
        return width(line, at[0], x, z);
    }

    /** Smooth periodic noise round the ring, -1..1: a coarse octave (knots every ~220 blocks) and a finer third. */
    static double along(WardLine line, double s) {
        double len = line.length();
        int n = Math.max(4, (int) Math.round(len / 220));
        double a = knots(line.seed, s / len * n, n, 0x3A11L), b = knots(line.seed, s / len * 3 * n, 3 * n, 0x5E77L);
        return Math.clamp((a + 0.35 * b) / 1.35, -1, 1);
    }

    private static double knots(long seed, double t, int n, long salt) {
        int i = (int) Math.floor(t);
        double f = t - i;
        f = f * f * (3 - 2 * f);
        double a = unit(Trails.mix(seed ^ salt ^ Math.floorMod(i, n) * 0x9E3779B97F4A7C15L)),
                b = unit(Trails.mix(seed ^ salt ^ Math.floorMod(i + 1, n) * 0x9E3779B97F4A7C15L));
        return a + (b - a) * f;
    }

    /** A hash as -1..1. */
    static double unit(long h) {
        return (h >>> 11) * 0x1.0p-53 * 2 - 1;
    }

    /** Smooth 2D value noise on a 14-block lattice, -1..1: the ring's ragged edge. */
    static double ragged(long seed, double x, double z) {
        double fx = x / 14, fz = z / 14;
        int ix = (int) Math.floor(fx), iz = (int) Math.floor(fz);
        double tx = fx - ix, tz = fz - iz;
        tx = tx * tx * (3 - 2 * tx);
        tz = tz * tz * (3 - 2 * tz);
        double a = corner(seed, ix, iz), b = corner(seed, ix + 1, iz), c = corner(seed, ix, iz + 1), d = corner(seed, ix + 1, iz + 1);
        return a + (b - a) * tx + (c - a) * tz + (a - b - c + d) * tx * tz;
    }

    private static double corner(long seed, int x, int z) {
        return unit(Trails.mix(seed ^ 0x7C1EA2L ^ x * 341873128712L ^ z * 132897987541L));
    }

    /**
     * Signed distance to the ring's border, negative inside the ring: max(-d, d - width). So in The Warded Wood it is
     * the depth into the wood, outside the ring the distance past its outer edge (place titles, the biome, tests).
     */
    public static double ring(WardLine line, double x, double z) {
        double radial = Math.hypot(x, z) - line.radiusAt(x, z);
        if (radial < -16) return -radial; // deep in the wood
        if (radial > WIDEST + 48) return radial - WIDEST; // far out
        double[] at = new double[4];
        double d = Math.copySign(line.nearest(x, z, at), radial);
        return Math.max(-d, d - width(line, at[0], x, z));
    }

    /** Whether x,z is in the ring (the biome may still be a river or the sea there: {@link #keeps}). */
    public static boolean inRing(WardLine line, double x, double z) {
        return ring(line, x, z) < 0;
    }

    /** Raw surface biomes the ring never turns: water, coasts, and other special places (Scorched Barrens, Kingsreach). */
    public static boolean keeps(Holder<Biome> h) {
        return h.is(BiomeTags.IS_OCEAN) || h.is(BiomeTags.IS_RIVER) || h.is(BiomeTags.IS_BEACH) || h.is(Biomes.STONY_SHORE)
                || h.is(Biomes.MUSHROOM_FIELDS) || h.is(ModBiomes.SCORCHED_BARRENS) || h.is(ModBiomes.CAPITAL) || h.is(ModBiomes.WARDENS_CLEARING)
                || h.is(BASALT_COAST);
    }

    private static final net.minecraft.resources.ResourceKey<Biome> BASALT_COAST = net.minecraft.resources.ResourceKey.create(
            net.minecraft.core.registries.Registries.BIOME, net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "basalt_coast"));

    /** Whether the block x,z could be in the ring of some line (the cheap test before the line is asked for). */
    static boolean inReach(long x, long z) {
        long r2 = x * x + z * z;
        return r2 >= (long) (WardLine.MIN - 8) * (WardLine.MIN - 8) && r2 <= (long) REACH * REACH;
    }

    /**
     * The resolver MultiNoiseBiomeSourceMixin returns over the others: a surface biome in the ring becomes {@code clearing}.
     * Underground biomes stay (a column's surface biome is its raw biome at depth 0; only that one is turned). For a chunk
     * (sizeX > 0) each column is decided once; a resolver for anywhere may be shared between threads, so it keeps nothing.
     */
    public static BiomeResolver resolver(BiomeResolver inner, MultiNoiseBiomeSource source, Climate.Sampler sampler, Holder<Biome> clearing,
            int minX, int minZ, int sizeX, int sizeZ) {
        if (sizeX > 0) {
            long cx = (minX * 4L + sizeX * 2L), cz = (minZ * 4L + sizeZ * 2L), half = Math.max(sizeX, sizeZ) * 3L + 4;
            double r = Math.hypot(cx, cz);
            if (r + half < WardLine.MIN - 8 || r - half > REACH) return inner;
        }
        return new BiomeResolver() {
            private volatile @Nullable WardLine line;
            private volatile boolean asked;
            /** Per column of a chunk: 0 not yet decided, else 1 + whether in the ring; and that column's surface biome. */
            private final byte[] in = new byte[sizeX * sizeZ];
            @SuppressWarnings("unchecked")
            private final Holder<Biome>[] surface = new Holder[sizeX * sizeZ];

            @Override
            public Holder<Biome> getNoiseBiome(int x, int y, int z) {
                Holder<Biome> h = inner.getNoiseBiome(x, y, z);
                long bx = QuartPos.toBlock(x) + 2L, bz = QuartPos.toBlock(z) + 2L;
                if (!inReach(bx, bz) || keeps(h)) return h;
                if (!asked) {
                    line = WardLine.of(source, sampler);
                    asked = true;
                }
                WardLine l = line;
                if (l == null) return h;
                int i = x - minX + (z - minZ) * sizeX;
                boolean local = x >= minX && z >= minZ && x < minX + sizeX && z < minZ + sizeZ;
                if (!local) return inRing(l, bx, bz) && h == WardLine.biome(source, sampler, (int) bx, (int) bz) ? clearing : h;
                if (in[i] == 0) {
                    boolean ring = inRing(l, bx, bz);
                    if (ring) surface[i] = WardLine.biome(source, sampler, (int) bx, (int) bz);
                    in[i] = (byte) (ring ? 2 : 1);
                }
                return in[i] == 2 && h == surface[i] ? clearing : h;
            }
        };
    }

    // ---- the seed's spots along the ring ----

    /** A spot in the ring: arc length s on the line, out blocks outward from the wall, and its own hash. */
    public record Spot(double s, double x, double z, long hash) {}

    private static Spot spot(WardLine line, double s, double out, long hash) {
        double[] p = line.point(s);
        double l = Math.hypot(p[0], p[1]), k = (l + out) / l;
        return new Spot(s, p[0] * k, p[1] * k, hash);
    }

    private static final Map<Long, List<Spot>> CAIRNS = new ConcurrentHashMap<>(), POSTS = new ConcurrentHashMap<>();

    /** The Wardens' Cairns: old boundary marks every 150 to 250 blocks round the ring, 14 to 30 blocks out from the wall. */
    static List<Spot> cairns(WardLine line) {
        return CAIRNS.computeIfAbsent(line.seed, k -> {
            if (CAIRNS.size() > 8) CAIRNS.clear();
            List<Spot> out = new ArrayList<>();
            long h = Trails.mix(line.seed ^ 0xCA12_4E55L);
            double s = 60 + (h >>> 11) % 150, end = line.length() - 140;
            while (s < end) {
                h = Trails.mix(h + 1);
                out.add(spot(line, s, 14 + (h >>> 20) % 17, h));
                s += 150 + (h >>> 40) % 101;
            }
            return out;
        });
    }

    /** The Wardens' Posts: 4 to 8 round the whole ring, spread out, 28 to 64 blocks out from the wall. */
    static List<Spot> posts(WardLine line) {
        return POSTS.computeIfAbsent(line.seed, k -> {
            if (POSTS.size() > 8) POSTS.clear();
            List<Spot> out = new ArrayList<>();
            long h = Trails.mix(line.seed ^ 0x9057_0A7DL);
            int n = 4 + (int) ((h >>> 13) % 5);
            for (int i = 0; i < n; i++) {
                h = Trails.mix(h + 1);
                out.add(spot(line, (i + 0.2 + 0.6 * ((h >>> 11) % 1000) / 1000.0) * line.length() / n, 28 + (h >>> 30) % 37, h));
            }
            return out;
        });
    }

    /** Where The Last Wardens' Barrow would stand on a perfect ring: the builder walks on from here until the ground suits. */
    static Spot barrowStart(WardLine line) {
        long h = Trails.mix(line.seed ^ 0xBA22_0057L);
        return spot(line, ((h >>> 11) % 100_000) / 100_000.0 * line.length(), 50, h);
    }

    /** Where the map writes the clearing's name: 4 to 6 points spread round the ring, in the middle of its width. */
    public static List<double[]> labels(WardLine line) {
        int n = Math.clamp(Math.round(line.length() / 1500), 4, 6);
        List<double[]> out = new ArrayList<>();
        for (int i = 0; i < n; i++) {
            Spot s = spot(line, (i + 0.5) * line.length() / n, MEAN / 2, 0);
            out.add(new double[] {s.x(), s.z()});
        }
        return out;
    }

    private WardensClearing() {}
}
