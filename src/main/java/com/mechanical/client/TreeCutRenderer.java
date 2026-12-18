package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.TreeCutBlock;
import com.mechanical.TreeCutBlockEntity;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.TextureAtlas;
import net.minecraft.world.level.CardinalLighting;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.jspecify.annotations.Nullable;

/** A standing log being cut through ({@link TreeCutBlock}): the log with its level kerf ({@link LogMesh}). */
public class TreeCutRenderer implements BlockEntityRenderer<TreeCutBlockEntity, TreeCutRenderer.State> {
    public static class State extends BlockEntityRenderState {
        BlockState log;
        int code;
        float[] bounds, depths;
        CardinalLighting shade;
    }

    /**
     * The kerf's slices from the bottom up: their bounds (in the block's height) and how far through the trunk each
     * reaches. A saw's is one thin slot; an axe's a stepped V, wide at the mouth and narrowing to its deepest point.
     */
    private static final float[] SAW_BOUNDS = {0, 7 / 16F, 9 / 16F, 1}, SAW_REACH = {0, 1, 0},
            AXE_BOUNDS = {0, 3 / 16F, 4.5F / 16F, 6 / 16F, 8 / 16F, 9.5F / 16F, 11 / 16F, 1}, AXE_REACH = {0, 0.25F, 0.6F, 1, 0.65F, 0.3F, 0};

    public TreeCutRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TreeCutBlockEntity cut, State state, float partialTicks, Vec3 camera,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(cut, state, partialTicks, camera, breakProgress);
        state.log = cut.original();
        state.shade = ((ClientLevel) cut.getLevel()).cardinalLighting();
        state.code = LogMesh.code(LogMesh.LEVEL, cut.side());
        state.bounds = cut.notch() ? AXE_BOUNDS : SAW_BOUNDS;
        float[] reach = cut.notch() ? AXE_REACH : SAW_REACH;
        state.depths = new float[reach.length];
        for (int i = 0; i < reach.length; i++) state.depths[i] = cut.depth(reach[i]);
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.log == null || state.log.isAir()) return;
        BlockState log = state.log;
        int code = state.code, light = state.lightCoords;
        float[] bounds = state.bounds, depths = state.depths;
        CardinalLighting shade = state.shade;
        boolean palm = log.getBlock() instanceof com.mechanical.DatePalm.Trunk;
        if (palm) { // the mesh is a whole block: drawn into the slender trunk's own column, which keeps its uvs
            pose.pushPose();
            pose.translate((log.getValue(com.mechanical.DatePalm.Trunk.X) - 4) / 16F, 0, (log.getValue(com.mechanical.DatePalm.Trunk.Z) - 4) / 16F);
            pose.scale(0.5F, 1, 0.5F);
        }
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(TextureAtlas.LOCATION_BLOCKS),
                (p, buffer) -> LogMesh.carve(p, buffer, log, code, bounds, depths, light, shade));
        if (palm) pose.popPose();
    }

    @Override
    public int getViewDistance() {
        return 256; // it stands in for a block of the world: never gone while the tree is in sight
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(TreeCutBlock.ENTITY.get(), TreeCutRenderer::new);
        }
    }
}
