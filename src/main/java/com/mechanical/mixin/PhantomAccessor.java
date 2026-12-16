package com.mechanical.mixin;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.monster.Phantom;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Accessor;

/** The point an idle phantom wheels round: the Mother Phantom keeps her brood about her (hostile.MotherPhantom). */
@Mixin(Phantom.class)
public interface PhantomAccessor {
    @Accessor("anchorPoint")
    void mechanical$setAnchor(BlockPos pos);
}
