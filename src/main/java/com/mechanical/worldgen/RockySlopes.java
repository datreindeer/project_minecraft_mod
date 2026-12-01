package com.mechanical.worldgen;

import java.util.Map;
import java.util.Set;

import com.mechanical.EarthBlocks;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.synth.SimplexNoise;

/**
 * Rock by steepness (docs/terrain-v2-plan.md phase 2): runs first of the features (raw_generation), before trees and
 * plants, and {@link SmoothGround} later lays its half steps. The ground on top is never taken, so slopes stay as green
 * as before. Slope is measured the same in every direction (blocks of rise per block, over 2 each way):
 * <ul>
 * <li>from {@link #ROCK}: the earth in the faces (what the drop to a lower neighbour lays bare under the top block)
 * turns to rock in layers;</li>
 * <li>bare Stone there, on top too, gets the same layers;</li>
 * <li>at the foot of a cliff: talus of Gravel and Cobblestone.</li>
 * </ul>
 * Each chunk writes only its own columns and reads 2 beyond; the neighbours' ground heights don't change during features
 * (the scan looks through trees and plants), so both sides of a chunk border agree.
 */
public final class RockySlopes extends StoneAgeFeature {
    static final MapCodec<RockySlopes> CODEC = MapCodec.unit(RockySlopes::new);
    static final double ROCK = 1.35;
    private static final SimplexNoise NOISE = new SimplexNoise(RandomSource.create(7123));
    /** A neighbour within 2 that stands this much higher makes the column the foot of a cliff. */
    private static final int CLIFF = 4;
    private static final int R = 2, SCAN = 48, NONE = Integer.MIN_VALUE, MAX_DEPTH = 12;
    /** Dev only: the environment variable MECHANICAL_NOROCK turns the pass off, for before-pictures of the same seed. */
    private static final boolean OFF = System.getenv("MECHANICAL_NOROCK") != null;

    /** Biomes with a rock of their own. */
    private static final Map<String, String> OWN = Map.of(
            "mechanical:slate_highlands", "mechanical:slate",
            "mechanical:chalk_downs", "mechanical:chalk_block",
            "mechanical:limestone_karst", "mechanical:limestone",
            "mechanical:soapstone_valley", "mechanical:soapstone",
            "mechanical:marble_gorge", "mechanical:marble",
            "mechanical:basalt_coast", "mechanical:coastal_basalt");
    /** Biomes whose ground already suits a slope (their own bands, soft soil or wet ground), left as they are. */
    private static final Set<String> KEEP = Set.of(
            "minecraft:badlands", "minecraft:eroded_badlands", "minecraft:wooded_badlands", "mechanical:ochre_badlands",
            "mechanical:scorched_barrens", "mechanical:gypsum_flats", "mechanical:mammoth_steppe", "mechanical:reed_delta",
            "mechanical:glacial_moraine", "mechanical:shingle_beach", "mechanical:peat_bog", "minecraft:swamp", "minecraft:mangrove_swamp");

    @Override
    public MapCodec<RockySlopes> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        if (OFF) return false;
        ChunkPos c = ChunkPos.containing(origin);
        return apply(level, c.getMinBlockX(), c.getMinBlockZ(), 16) > 0;
    }

    /** Rocks the steep faces of the size x size square at x0,z0; returns how many columns changed. */
    static int apply(WorldGenLevel level, int x0, int z0, int size) {
        int w = size + 2 * R;
        int[] h = new int[w * w];
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int i = 0; i < h.length; i++) h[i] = height(level, x0 - R + i % w, z0 - R + i / w, p);
        int changed = 0;
        for (int dz = 0; dz < size; dz++) {
            for (int dx = 0; dx < size; dx++) {
                int i = dx + R + (dz + R) * w, y = h[i];
                if (y == NONE) continue;
                double slope = Math.hypot(rise(h, i, R, y), rise(h, i, R * w, y));
                int high = y, low = y;
                for (int oz = -R; oz <= R; oz++) {
                    for (int ox = -R; ox <= R; ox++) {
                        int n = h[i + ox + oz * w];
                        if (n == NONE) continue;
                        high = Math.max(high, n);
                        if (Math.abs(ox) + Math.abs(oz) == 1) low = Math.min(low, n);
                    }
                }
                if (column(level, x0 + dx, y, z0 + dz, slope, high - y, y - low, p)) changed++;
            }
        }
        return changed;
    }

    /** Blocks of rise per block across the column, from the two neighbours R away (the other one's side if one is missing). */
    private static double rise(int[] h, int i, int step, int y) {
        int a = h[i - step], b = h[i + step];
        return ((b == NONE ? y : b) - (a == NONE ? y : a)) / (2.0 * R);
    }

    private static boolean column(WorldGenLevel level, int x, int y, int z, double slope, int above, int drop, BlockPos.MutableBlockPos p) {
        // the edge of the zone is ragged, not a contour line
        boolean steep = slope + noise(x, z, 0.11) * 0.22 + noise(x, z, 0.37) * 0.1 >= ROCK;
        if (!steep && above < CLIFF) return false;
        if (!level.getFluidState(p.set(x, y + 1, z)).isEmpty()) return false;
        BlockState top = level.getBlockState(p.set(x, y, z));
        String biome = biome(level, p);
        if (KEEP.contains(biome)) return false;
        boolean sand = top.is(BlockTags.SAND) || top.is(Blocks.SANDSTONE) || top.is(Blocks.RED_SANDSTONE);
        if (!steep) { // the foot of a cliff
            double patch = noise(x + 913, z - 517, 0.17);
            if (sand || !loose(top) || top.is(Blocks.SNOW_BLOCK) || top.is(Blocks.POWDER_SNOW) || patch < -0.25) return false;
            set(level, p, (patch > 0.35 ? Blocks.COBBLESTONE : Blocks.GRAVEL).defaultBlockState());
            return true;
        }
        int laid = 0;
        for (int d = 0; d < Math.min(MAX_DEPTH, Math.max(1, drop)); d++) {
            BlockState here = level.getBlockState(p.set(x, y - d, z));
            boolean bare = here.is(Blocks.STONE) && !sand; // ore and other rock stay
            if (!bare && (d == 0 || !loose(here))) continue; // the top keeps its ground
            BlockState to = sand ? Blocks.SANDSTONE.defaultBlockState() : rock(biome, x, y - d, z);
            if (here == to) continue;
            set(level, p, to);
            laid++;
        }
        return laid > 0;
    }

    /** The biome's own rock, else layers of Stone, Andesite and Tuff that tilt and wobble with the ground. */
    private static BlockState rock(String biome, int x, int y, int z) {
        String own = OWN.get(biome);
        if (own != null) {
            Block b = BuiltInRegistries.BLOCK.getValue(Identifier.parse(own));
            if (b != Blocks.AIR) return b.defaultBlockState();
        }
        int layer = Math.floorMod(y + (int) Math.round(noise(x, z, 0.02) * 5), 17);
        Block b = layer < 4 ? Blocks.TUFF : layer >= 8 && layer < 11 ? Blocks.ANDESITE : Blocks.STONE;
        return b.defaultBlockState();
    }

    /** Soil and other loose ground that rock replaces. */
    private static boolean loose(BlockState s) {
        return s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL) || s.is(Blocks.SNOW_BLOCK)
                || s.is(Blocks.POWDER_SNOW) || s.is(Blocks.SANDSTONE) || s.is(Blocks.CLAY) || s.is(EarthBlocks.LOESS);
    }

    /** The y of the ground block, looking down through air, plants, snow layers, leaves and logs; NONE under water. */
    private static int height(WorldGenLevel level, int x, int z, BlockPos.MutableBlockPos p) {
        var chunk = level.getChunk(x >> 4, z >> 4);
        Heightmap.Types type = chunk.hasPrimedHeightmap(Heightmap.Types.OCEAN_FLOOR_WG) ? Heightmap.Types.OCEAN_FLOOR_WG : Heightmap.Types.OCEAN_FLOOR;
        int top = chunk.getHeight(type, x & 15, z & 15);
        for (int y = top; y > top - SCAN && y > level.getMinY(); y--) {
            BlockState s = level.getBlockState(p.set(x, y, z));
            if (s.isAir() || !s.isSolid() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS)) continue;
            return y;
        }
        return NONE;
    }

    private static double noise(int x, int z, double scale) {
        return NOISE.get(x * scale, z * scale);
    }

    private static String biome(WorldGenLevel level, BlockPos at) {
        return level.getBiome(at).unwrapKey().map(k -> k.identifier().toString()).orElse("");
    }
}
