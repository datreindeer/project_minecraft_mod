package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mechanical.AnimalSettings;

import net.minecraft.world.entity.MobCategory;

/** Raises vanilla's mob caps for land animals (10 -> 50) and monsters (70 -> 140), both the world and the per-player cap; see {@link AnimalSettings}. */
@Mixin(MobCategory.class)
public abstract class MobCategoryMixin {
    @Inject(method = "getMaxInstancesPerChunk", at = @At("RETURN"), cancellable = true)
    private void mechanical$raiseCap(CallbackInfoReturnable<Integer> cir) {
        MobCategory self = (MobCategory) (Object) this;
        if (self == MobCategory.CREATURE) cir.setReturnValue(AnimalSettings.creatureCap);
        else if (self == MobCategory.MONSTER) cir.setReturnValue(AnimalSettings.monsterCap);
    }
}
