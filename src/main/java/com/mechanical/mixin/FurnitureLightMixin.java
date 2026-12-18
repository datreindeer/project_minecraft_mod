package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Shadow;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.mechanical.capital.CapitalFurniture;
import com.mojang.blaze3d.vertex.QuadInstance;

import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.BlockQuadOutput;
import net.minecraft.client.renderer.block.ModelBlockRenderer;
import net.minecraft.core.BlockPos;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.world.level.block.state.BlockState;

/**
 * Lit furniture (braziers, lamps, the arcane pieces) shone as a whole: a block lights its own cell to its full level, so the
 * body was drawn as bright as the flame. Dim the block light on the body's quads to about half; the flames, runes and sparks
 * (elements with light_emission) are raised to their own level after this, so only they shine.
 */
@Mixin(ModelBlockRenderer.class)
public abstract class FurnitureLightMixin {
    @Shadow private QuadInstance quadInstance;

    @Inject(method = "putQuadWithTint", at = @At("HEAD"))
    private void mechanical$dimBody(BlockQuadOutput output, float x, float y, float z, BlockAndTintGetter level, BlockState state, BlockPos pos,
            BakedQuad quad, CallbackInfo ci) {
        if (!(state.getBlock() instanceof CapitalFurniture.Piece)) return;
        int emission = state.getLightEmission();
        if (emission == 0) return;
        int cap = (emission / 2 + 1) * 16; // block light is the low byte, 0..240
        for (int v = 0; v < 4; v++) {
            int c = quadInstance.getLightCoords(v);
            if ((c & 0xFF) > cap) quadInstance.setLightCoords(v, c & ~0xFF | cap);
        }
    }
}
