package com.mechanical.worldgen;

import com.mechanical.Calendar;
import com.mechanical.Tropics;
import com.mojang.serialization.Codec;
import com.mojang.serialization.MapCodec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Banana, Coconut Palm and Papaya ({@link Tropics#grow}): the sapling's feature, and with {@code wild} the one worldgen
 * uses (fruit at the season's stage, bananas in clumps, coconut palms only on a warm coast).
 */
record TropicPlantFeature(String kind, boolean wild) implements net.minecraft.world.level.levelgen.feature.Feature {
    static final MapCodec<TropicPlantFeature> CODEC = RecordCodecBuilder.mapCodec(i -> i.group(
            Codec.STRING.fieldOf("kind").forGetter(TropicPlantFeature::kind),
            Codec.BOOL.optionalFieldOf("wild", false).forGetter(TropicPlantFeature::wild)).apply(i, TropicPlantFeature::new));
    /** How far from a beach the land must be warm for coconut palms: a beach of the temperate coasts has none. */
    private static final int COAST_REACH = 48;

    @Override
    public MapCodec<TropicPlantFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        var plant = Tropics.plant(kind);
        if (!wild) return Tropics.grow(level, origin, random, plant, 0);
        if (plant.herb() == Tropics.COCONUT_PALM && !warmCoast(level, origin)) return false;
        int age = plant.herb().target()[Calendar.season(level.getLevel().getOverworldClockTime())];
        int clump = plant.herb() == Tropics.BANANA ? 2 + random.nextInt(3) : 1;
        boolean any = false;
        for (int i = 0; i < clump; i++) {
            BlockPos at = origin;
            if (i > 0) {
                at = origin.offset(random.nextInt(7) - 3, 0, random.nextInt(7) - 3);
                at = new BlockPos(at.getX(), level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()), at.getZ());
            }
            if (plant.sapling().get().defaultBlockState().canSurvive(level, at)) any |= Tropics.grow(level, at, random, plant, age);
        }
        return any;
    }

    private static boolean warmCoast(WorldGenLevel level, BlockPos p) {
        for (Direction d : Direction.Plane.HORIZONTAL) {
            BlockPos q = p.relative(d, COAST_REACH);
            if (level.getUncachedNoiseBiome(q.getX() >> 2, q.getY() >> 2, q.getZ() >> 2).value().getBaseTemperature() >= 0.9F) return true;
        }
        return false;
    }
}
