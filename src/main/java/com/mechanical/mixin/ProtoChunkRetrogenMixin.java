package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mechanical.worldgen.Deep;

import net.minecraft.world.level.LevelHeightAccessor;
import net.minecraft.world.level.chunk.ProtoChunk;

/** A retrogenerating chunk may only be written below the old bottom ({@link Deep#RETROGEN_HEIGHT}), not vanilla's y -64..0. */
@Mixin(ProtoChunk.class)
public abstract class ProtoChunkRetrogenMixin {
    @Inject(method = "getHeightAccessorForGeneration", at = @At("HEAD"), cancellable = true)
    private void mechanical$deepRetrogen(CallbackInfoReturnable<LevelHeightAccessor> cir) {
        ProtoChunk self = (ProtoChunk) (Object) this;
        if (self.isUpgrading() && self.getMinY() == Deep.BOTTOM) cir.setReturnValue(Deep.RETROGEN_HEIGHT);
    }
}
