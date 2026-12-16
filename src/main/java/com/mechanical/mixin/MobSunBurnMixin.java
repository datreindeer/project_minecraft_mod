package com.mechanical.mixin;

import com.mechanical.hostile.MotherPhantom;

import net.minecraft.world.entity.Mob;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** The Mother Phantom's brood does not burn in the sun while she lives. */
@Mixin(Mob.class)
public abstract class MobSunBurnMixin {
    @Inject(method = "isSunBurnTick", at = @At("HEAD"), cancellable = true)
    private void mechanical$broodDoesNotBurn(CallbackInfoReturnable<Boolean> cir) {
        if (MotherPhantom.isBrood((Mob) (Object) this)) cir.setReturnValue(false);
    }
}
