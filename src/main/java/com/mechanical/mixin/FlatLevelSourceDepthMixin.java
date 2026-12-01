package com.mechanical.mixin;

import java.util.List;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mechanical.worldgen.Deep;

import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkAccess;
import net.minecraft.world.level.levelgen.FlatLevelSource;
import net.minecraft.world.level.levelgen.flat.FlatLevelGeneratorSettings;

/**
 * A superflat world stacks its layers from the dimension's bottom. With the overworld down to {@link Deep#BOTTOM} that
 * would sink every flat world's ground 192 blocks (and leave old flat chunks on a cliff): the layers start at the old
 * bottom ({@link Deep#OLD_BOTTOM}) again, with air under them ({@link Deep#flatLayers}).
 */
@Mixin(FlatLevelSource.class)
public abstract class FlatLevelSourceDepthMixin {
    private static final String LAYERS = "Lnet/minecraft/world/level/levelgen/flat/FlatLevelGeneratorSettings;getLayers()Ljava/util/List;";

    @WrapOperation(method = "buildTerrain", at = @At(value = "INVOKE", target = LAYERS))
    private List<BlockState> mechanical$terrain(FlatLevelGeneratorSettings settings, Operation<List<BlockState>> original,
            @Local(argsOnly = true) ChunkAccess chunk) {
        return Deep.flatLayers(original.call(settings), chunk);
    }

    @WrapOperation(method = {"getBaseHeight", "getBaseColumn", "getSpawnHeight"}, at = @At(value = "INVOKE", target = LAYERS))
    private List<BlockState> mechanical$columns(FlatLevelGeneratorSettings settings, Operation<List<BlockState>> original,
            @Local(argsOnly = true) LevelHeightAccessor level) {
        return Deep.flatLayers(original.call(settings), level);
    }
}
