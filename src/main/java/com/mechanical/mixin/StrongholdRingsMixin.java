package com.mechanical.mixin;

import java.util.function.Predicate;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.mojang.datafixers.util.Pair;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeSource;
import net.minecraft.world.level.chunk.ChunkGeneratorStructureState;
import net.minecraft.world.level.levelgen.RandomState;

/**
 * Strongholds stay on their plain ring spots. Vanilla nudges each of the 128 towards a preferred biome as the world
 * starts, and here every biome asked for far away builds and erodes a whole region: minutes before the first chunk.
 */
@Mixin(ChunkGeneratorStructureState.class)
public abstract class StrongholdRingsMixin {
    @Redirect(method = "lambda$generateRingPositions$0", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/level/biome/BiomeSource;findBiomeHorizontal(IIIILjava/util/function/Predicate;Lnet/minecraft/util/RandomSource;Lnet/minecraft/world/level/levelgen/RandomState;)Lcom/mojang/datafixers/util/Pair;"))
    private Pair<BlockPos, Holder<Biome>> mechanical$noBiomeSearch(BiomeSource source, int x, int y, int z, int radius,
            Predicate<Holder<Biome>> preferred, RandomSource random, RandomState state) {
        return null; // vanilla's own fallback: the ring spot itself
    }
}
