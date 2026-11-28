package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.injector.wrapoperation.Operation;
import com.llamalad7.mixinextras.injector.wrapoperation.WrapOperation;
import com.llamalad7.mixinextras.sugar.Local;
import com.mechanical.ArrowParts;
import com.mechanical.equipment.Quiver;

import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;

/** Arrows stuck in the ground go into a worn quiver first when picked up ({@link Quiver#pickUp}). */
@Mixin(AbstractArrow.class)
public abstract class AbstractArrowMixin {
    /** A heavy arrow sinks faster, a light one slower ({@link ArrowParts}); both sides, so the client predicts the same arc. */
    @ModifyReturnValue(method = "getDefaultGravity", at = @At("RETURN"))
    private double mechanical$weight(double original) {
        ItemStack shot = ((AbstractArrow) (Object) this).getExistingDataOrNull(ArrowParts.SHOT.get());
        return shot == null || shot.isEmpty() ? original : original * ArrowParts.stats(shot).gravity();
    }

    @WrapOperation(method = "tryPickup", at = @At(value = "INVOKE",
            target = "Lnet/minecraft/world/entity/player/Inventory;add(Lnet/minecraft/world/item/ItemStack;)Z"))
    private boolean mechanical$quiverFirst(Inventory inventory, ItemStack stack, Operation<Boolean> original, @Local(argsOnly = true) Player player) {
        return Quiver.pickUp(player, stack, s -> original.call(inventory, s));
    }
}
