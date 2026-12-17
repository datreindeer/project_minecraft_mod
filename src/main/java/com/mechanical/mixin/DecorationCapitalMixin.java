package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mechanical.capital.CapitalFeature;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/** Keeps every surface decoration, the mod's and vanilla's, out of the Capital (CapitalFeature.keepsOut) and the town lands. */
@Mixin(ChunkGenerator.class)
public abstract class DecorationCapitalMixin {
    @WrapOperation(method = "applyBiomeDecoration", at = @At(value = "INVOKE", target = "Lnet/minecraft/world/level/levelgen/placement/FeaturePlacer;"
            + "placeWithBiomeCheck(Lnet/minecraft/world/level/levelgen/placement/PlacedFeature;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Z"))
    private boolean mechanical$keepOutOfCapital(FeaturePlacer placer, PlacedFeature feature, RandomSource random, BlockPos origin, Operation<Boolean> original,
            @Local(argsOnly = true) WorldGenLevel level) {
        return !CapitalFeature.keepsOut(level, feature, origin) && !com.mechanical.village.TownLandFeature.keepsOut(level, feature, origin) && original.call(placer, feature, random, origin);
    }
}
