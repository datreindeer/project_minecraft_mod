package com.mechanical.capital;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * The Capital made with the world (docs/capital-plan.md): once per overworld chunk, in the last decoration step, it writes
 * that chunk's share of the shaped land, the wall, the gates and their guards ({@link CapitalRing#generate}). Placed by
 * neoforge/biome_modifier/capital.json.
 */
public final class CapitalFeature implements Feature {
    public static final MapCodec<CapitalFeature> CODEC = MapCodec.unit(CapitalFeature::new);

    @Override
    public MapCodec<CapitalFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        CapitalRing ring = CapitalRing.of(level);
        if (ring == null) return false;
        ChunkPos c = ChunkPos.containing(origin);
        try {
            return ring.generate(level, c);
        } catch (RuntimeException e) { // a broken piece of wall is no reason to stop the world
            Mechanical.LOGGER.error("The Capital failed in chunk {}", c, e);
            return false;
        }
    }

    /** The Capital of the world being generated, or null (not the overworld, no road network). */
    public static @Nullable CapitalRing ring(WorldGenLevel level) {
        return CapitalRing.of(level);
    }

    /**
     * Whether a decoration may not be placed at origin: nothing grows or stands inside the Capital, on its wall's band or on
     * a gate's ground, so the wall is built on bare land and nothing has to be torn down. Ores and caves go on as anywhere.
     */
    public static boolean keepsOut(WorldGenLevel level, PlacedFeature placed, BlockPos origin) {
        CapitalRing ring = CapitalRing.of(level);
        return ring != null && ring.keepsOut(placed, ChunkPos.containing(origin));
    }
}
