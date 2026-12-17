package com.mechanical.mixin;

import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.monster.zombie.Zombie;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.ModifyVariable;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

/** A Draugr without legs is low (pose SITTING, hostile.DraugrGoals). No baby zombies, husks, drowned or zombie villagers (and so no chicken jockeys); piglins keep their young. */
@Mixin(Zombie.class)
public abstract class ZombieMixin {
    @Inject(method = "getSpawnAsBabyOdds", at = @At("HEAD"), cancellable = true)
    private static void mechanical$noBabies(RandomSource random, CallbackInfoReturnable<Boolean> cir) {
        cir.setReturnValue(false);
    }

    @Inject(method = "getDefaultDimensions", at = @At("HEAD"), cancellable = true)
    private void mechanical$crawlerIsLow(Pose pose, CallbackInfoReturnable<EntityDimensions> cir) {
        if (pose == Pose.SITTING) cir.setReturnValue(EntityDimensions.scalable(0.6F, 0.7F).withEyeHeight(0.5F));
    }

    @ModifyVariable(method = "setBaby", at = @At("HEAD"), argsOnly = true)
    private boolean mechanical$staysGrown(boolean baby) {
        return baby && ((Zombie) (Object) this).getType() == EntityTypes.ZOMBIFIED_PIGLIN;
    }
}
