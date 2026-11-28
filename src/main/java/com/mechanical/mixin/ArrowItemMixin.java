package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;

import com.llamalad7.mixinextras.injector.ModifyReturnValue;
import com.llamalad7.mixinextras.sugar.Local;
import com.mechanical.ArrowParts;

import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;

/** A minecraft:arrow with its own shaft or fletching hits as its parts say ({@link ArrowParts}). */
@Mixin(ArrowItem.class)
public abstract class ArrowItemMixin {
    @ModifyReturnValue(method = "createArrow", at = @At("RETURN"))
    private AbstractArrow mechanical$parts(AbstractArrow arrow, @Local(argsOnly = true, ordinal = 0) ItemStack stack) { // createArrow also takes the weapon: the first stack is the arrow
        if (ArrowParts.isArrow(stack)) arrow.setBaseDamage(ArrowParts.stats(stack).damage());
        return arrow;
    }
}
