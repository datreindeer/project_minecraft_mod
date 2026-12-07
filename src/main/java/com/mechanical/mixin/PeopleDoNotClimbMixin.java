package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.npc.Npc;

/**
 * Villagers and other people never plan a route up a ladder or vine, but the game still hauled them up any they pushed
 * against, and there they hung. They no longer climb.
 */
@Mixin(LivingEntity.class)
public abstract class PeopleDoNotClimbMixin {
    @Inject(method = "onClimbable", at = @At("HEAD"), cancellable = true)
    private void mechanical$peopleStayDown(CallbackInfoReturnable<Boolean> cir) {
        Object self = this;
        if (self instanceof Npc || self.getClass().getName().startsWith("com.mechanical.capital.")) cir.setReturnValue(false);
    }
}
