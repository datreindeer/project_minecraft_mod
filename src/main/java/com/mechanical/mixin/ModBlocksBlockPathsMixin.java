package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.EmptyBlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.PathComputationType;
import net.minecraft.world.phys.shapes.VoxelShape;

/**
 * Vanilla's default calls every block that is not a full cube walkable, so mobs planned routes through the mod's furniture,
 * posts and fittings and stuck on them. A mod block you collide with now counts as in the way, unless it is low (a mat) or a
 * thin panel at one side with room to pass.
 */
@Mixin(BlockBehaviour.class)
public abstract class ModBlocksBlockPathsMixin {
    @Inject(method = "isPathfindable", at = @At("HEAD"), cancellable = true)
    private void mechanical$solidInTheWay(BlockState state, PathComputationType type, CallbackInfoReturnable<Boolean> cir) {
        if (type != PathComputationType.LAND || !state.getBlock().getClass().getName().startsWith("com.mechanical.")) return;
        VoxelShape shape = state.getCollisionShape(EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        if (shape.isEmpty()) return;
        var b = shape.bounds();
        if (b.maxY <= 0.25 || b.maxX <= 0.375 || b.minX >= 0.625 || b.maxZ <= 0.375 || b.minZ >= 0.625) return;
        cir.setReturnValue(false);
    }
}
