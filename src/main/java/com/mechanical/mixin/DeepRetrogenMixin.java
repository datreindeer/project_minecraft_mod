package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mechanical.worldgen.Deep;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.PalettedContainerFactory;
import net.minecraft.world.level.chunk.storage.SerializableChunkData;

/** Chunks saved before the world was deepened get vanilla's below-zero retrogen marker as they load ({@link Deep#markForRetrogen}). */
@Mixin(SerializableChunkData.class)
public abstract class DeepRetrogenMixin {
    @Inject(method = "parse", at = @At("HEAD"))
    private static void mechanical$markOld(LevelHeightAccessor levelHeight, PalettedContainerFactory containerFactory, CompoundTag chunkData,
            CallbackInfoReturnable<SerializableChunkData> cir) {
        Deep.markForRetrogen(levelHeight, chunkData);
    }
}
