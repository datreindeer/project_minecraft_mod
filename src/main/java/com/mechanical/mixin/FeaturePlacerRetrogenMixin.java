package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Redirect;

import com.mechanical.worldgen.Deep;
import com.mechanical.worldgen.RoadKeep;

import net.minecraft.core.BlockPos;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.FeaturePlacer;

/**
 * Retrogen re-runs the feature step of an old chunk, and the region refuses every write above the old bottom. Features
 * there are pointless and some (ThicketFeature) read back a block they just failed to set and crash, so a feature whose
 * spot is at or above {@link Deep#OLD_BOTTOM} is skipped while the chunk retrogenerates. The same place keeps every decoration, the
 * mod's and vanilla's, off the roads (RoadKeep.keepsOff): they are planned from the seed but drawn after the decorations.
 */
@Mixin(FeaturePlacer.class)
public abstract class FeaturePlacerRetrogenMixin {
    private static final String PLACE = "Lnet/minecraft/world/level/levelgen/feature/Feature;place(Lnet/minecraft/world/level/WorldGenLevel;"
            + "Lnet/minecraft/world/level/chunk/ChunkGenerator;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;)Z";

    @Redirect(method = "place(Lnet/minecraft/world/level/levelgen/placement/PlacedFeature;Lnet/minecraft/util/RandomSource;Lnet/minecraft/core/BlockPos;Z)Z",
            at = @At(value = "INVOKE", target = PLACE))
    private boolean mechanical$skipAboveOldBottom(Feature feature, WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos pos) {
        if (pos.getY() >= Deep.OLD_BOTTOM && level.getChunk(pos).isUpgrading()) return false;
        if (RoadKeep.keepsOff(level, generator, feature, pos)) return false; // nothing is placed on a road (it is drawn later)
        return feature.place(level, generator, random, pos);
    }
}
