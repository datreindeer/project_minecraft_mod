package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.ModifyVariable;

import com.mechanical.worldgen.Deep;

import net.minecraft.world.level.levelgen.structure.pieces.StructurePiecesBuilder;

/**
 * Mineshafts and strongholds sink to a random height between the world's bottom and the sea; with the deep world that
 * would put them in the Deep Rock and the Underworld (and retrogen would add new ones under old chunks). They keep the old
 * bottom ({@link Deep#OLD_BOTTOM}) as their floor.
 */
@Mixin(StructurePiecesBuilder.class)
public abstract class StructureDepthMixin {
    @ModifyVariable(method = "moveBelowSeaLevel", at = @At("HEAD"), argsOnly = true, ordinal = 1)
    private int mechanical$oldBottom(int minY) {
        return Math.max(minY, Deep.OLD_BOTTOM);
    }
}
