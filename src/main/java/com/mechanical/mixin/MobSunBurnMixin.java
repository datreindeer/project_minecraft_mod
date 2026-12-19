package com.mechanical.mixin;

import com.mechanical.hostile.MotherPhantom;
import com.mechanical.ritual.Ritual;

import net.minecraft.world.entity.Mob;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** No sun burns the Mother Phantom's brood while she lives, nor any monster of a Ritual Circle (waves, bosses, their adds). */
@Mixin(Mob.class)
public abstract class MobSunBurnMixin {
    @Inject(method = "isSunBurnTick", at = @At("HEAD"), cancellable = true)
    private void mechanical$broodDoesNotBurn(CallbackInfoReturnable<Boolean> cir) {
        Mob self = (Mob) (Object) this;
        if (self.entityTags().contains(Ritual.MOB_TAG) || MotherPhantom.isBrood(self)) cir.setReturnValue(false);
    }
}
