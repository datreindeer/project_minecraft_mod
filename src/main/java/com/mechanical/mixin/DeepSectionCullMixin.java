package com.mechanical.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.mechanical.worldgen.Deep;

import net.minecraft.client.renderer.SectionOcclusionGraph;
import net.minecraft.client.renderer.chunk.SectionRenderDispatcher;
import net.minecraft.core.Direction;
import net.minecraft.core.SectionPos;

/**
 * Fas 7 (spike): the client draws only the world it is in. The occlusion graph walks from the camera's section to its
 * neighbours; this cuts the walk at the Deep Rock band, which is solid, so nothing visibly goes missing: with the camera in
 * the Underworld (below y -96) no section from the old bottom (-64) up is reached, and with the camera above y -32 no
 * section below -96. Sections never reached are never compiled either.
 */
@Mixin(SectionOcclusionGraph.class)
public abstract class DeepSectionCullMixin {
    private static final int UNDER = (Deep.UNDERWORLD_TOP - 16) >> 4, OLD = Deep.OLD_BOTTOM >> 4, ABOVE = -32 >> 4;

    @Inject(method = "getRelativeFrom", at = @At("HEAD"), cancellable = true)
    private void mechanical$otherWorld(long cameraSectionNode, SectionRenderDispatcher.RenderSection renderSection, Direction direction,
            CallbackInfoReturnable<SectionRenderDispatcher.RenderSection> cir) {
        if (direction.getAxis() != Direction.Axis.Y) return;
        int cam = SectionPos.y(cameraSectionNode), to = SectionPos.y(renderSection.getNeighborSectionNode(direction));
        if (cam < UNDER && to >= OLD || cam >= ABOVE && to < UNDER) cir.setReturnValue(null);
    }
}
