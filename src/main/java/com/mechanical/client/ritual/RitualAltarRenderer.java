package com.mechanical.client.ritual;

import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.ritual.Ritual;
import com.mechanical.ritual.RitualAltarBlockEntity;
import com.mechanical.ritual.RitualBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * Over a Ritual Circle's altar: the Eye, turned to whoever looks at it and drawn for him alone: shut while the circle
 * waits, open (bigger, a beam of light up from it) while a ritual runs, dark and cracked once he has won it. While the
 * ritual is sealed, the barrier: a translucent ember wall round the circle at {@link Ritual#BARRIER}, {@link Ritual#HEIGHT}
 * high, bright at the foot and fading up, with a dashed edge along its top and a faint lid.
 */
public class RitualAltarRenderer implements BlockEntityRenderer<RitualAltarBlockEntity, RitualAltarRenderer.State> {
    private static final Identifier SHUT = art("ritual_eye_shut"), OPEN = art("ritual_eye_open"), CRACKED = art("ritual_eye_cracked"),
            WALL = art("ritual_barrier");
    private static final int FULL = 15728880, SIDES = 72;
    private static final float EYE_Y = 2.4F;

    private static Identifier art(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/" + name + ".png");
    }

    public static class State extends BlockEntityRenderState {
        /** 0 shut, 1 open, 2 cracked. */
        int eye;
        boolean sealed;
        float time;
    }

    public RitualAltarRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(RitualAltarBlockEntity altar, State state, float partialTicks, Vec3 camera,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(altar, state, partialTicks, camera, breakProgress);
        var me = Minecraft.getInstance().player;
        state.eye = me != null && altar.usedBy().contains(me.getUUID()) ? 2 : altar.running() ? 1 : 0;
        state.sealed = altar.sealed();
        state.time = (altar.getLevel() == null ? 0 : altar.getLevel().getGameTime() % 24000) + partialTicks;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        float t = state.time;
        // the Eye: a billboard facing the camera, bobbing a little
        pose.pushPose();
        pose.translate(0.5F, EYE_Y + Mth.sin(t * 0.05F) * 0.06F, 0.5F);
        pose.rotate(new Quaternionf(camera.orientation));
        float w = state.eye == 1 ? 1.5F : 1.15F, h = w / 2;
        int glow = state.eye == 2 ? 255 : (int) (200 + 55 * Mth.sin(t * (state.eye == 1 ? 0.25F : 0.06F)));
        Identifier art = state.eye == 1 ? OPEN : state.eye == 2 ? CRACKED : SHUT;
        collector.submitCustomGeometry(pose, state.eye == 2 ? RenderTypes.entityCutout(art) : RenderTypes.eyes(art), (last, buffer) -> {
            int c = ARGB.color(255, glow, glow, glow);
            vertex(last, buffer, -w, -h, 0, 1, c);
            vertex(last, buffer, w, -h, 1, 1, c);
            vertex(last, buffer, w, h, 1, 0, c);
            vertex(last, buffer, -w, h, 0, 0, c);
            vertex(last, buffer, -w, h, 0, 0, c); // and the back, whichever way the camera's quad winds
            vertex(last, buffer, w, h, 1, 0, c);
            vertex(last, buffer, w, -h, 1, 1, c);
            vertex(last, buffer, -w, -h, 0, 1, c);
        });
        pose.popPose();
        if (state.eye == 1) beam(pose, collector, t);
        if (state.sealed) wall(pose, collector, t);
    }

    private static void vertex(PoseStack.Pose last, VertexConsumer buffer, float x, float y, float u, float v, int colour) {
        buffer.addVertex(last, x, y, 0).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL).setNormal(last, 0, 0, 1);
    }

    /** A wide soft beam from the open Eye up into the sky. */
    private static void beam(PoseStack pose, SubmitNodeCollector collector, float t) {
        pose.pushPose();
        pose.translate(0.5F, EYE_Y + 0.4F, 0.5F);
        pose.rotate(new Quaternionf().rotationY(t * 0.02F));
        collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(WALL, true), (last, buffer) -> {
            int foot = ARGB.color(110, 255, 106, 58), top = ARGB.color(0, 255, 58, 26);
            for (int i = 0; i < 6; i++) {
                double a = i / 6.0 * Math.PI * 2, b = (i + 1) / 6.0 * Math.PI * 2;
                float x0 = (float) Math.cos(a) * 0.35F, z0 = (float) Math.sin(a) * 0.35F, x1 = (float) Math.cos(b) * 0.35F, z1 = (float) Math.sin(b) * 0.35F;
                wallVertex(last, buffer, x0, 0, z0, 0, 0, foot);
                wallVertex(last, buffer, x1, 0, z1, 1, 0, foot);
                wallVertex(last, buffer, x1 * 4, 40, z1 * 4, 1, 4, top);
                wallVertex(last, buffer, x0 * 4, 40, z0 * 4, 0, 4, top);
            }
        });
        pose.popPose();
    }

    /** The barrier: a ring of faces, bright at the foot, fading up, a dashed bright band along the top, a faint lid. */
    private static void wall(PoseStack pose, SubmitNodeCollector collector, float t) {
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        float r = (float) Ritual.BARRIER, hgt = (float) Ritual.HEIGHT, scroll = t * 0.01F;
        float pulse = 0.85F + 0.15F * Mth.sin(t * 0.12F);
        collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(WALL, true), (last, buffer) -> {
            int foot = ARGB.color((int) (115 * pulse), 255, 74, 26), top = ARGB.color(8, 255, 122, 58);
            int dash = ARGB.color((int) (230 * pulse), 255, 138, 74);
            for (int i = 0; i < SIDES; i++) {
                double a = i / (double) SIDES * Math.PI * 2, b = (i + 1) / (double) SIDES * Math.PI * 2;
                float x0 = (float) Math.cos(a) * r, z0 = (float) Math.sin(a) * r, x1 = (float) Math.cos(b) * r, z1 = (float) Math.sin(b) * r;
                float u0 = i / 8.0F, u1 = (i + 1) / 8.0F;
                // the wall, both faces (seen from in and out)
                for (int side = 0; side < 2; side++) {
                    float[][] q = side == 0 ? new float[][] {{x0, z0, u0}, {x1, z1, u1}} : new float[][] {{x1, z1, u1}, {x0, z0, u0}};
                    wallVertex(last, buffer, q[0][0], 0, q[0][1], q[0][2], scroll, foot);
                    wallVertex(last, buffer, q[1][0], 0, q[1][1], q[1][2], scroll, foot);
                    wallVertex(last, buffer, q[1][0], hgt, q[1][1], q[1][2], scroll + 4, top);
                    wallVertex(last, buffer, q[0][0], hgt, q[0][1], q[0][2], scroll + 4, top);
                }
                // dashes along the top edge: every other face, turning slowly
                if ((i + (int) (t * 0.1F)) % 2 == 0)
                    for (int side = 0; side < 2; side++) {
                        float[][] q = side == 0 ? new float[][] {{x0, z0}, {x1, z1}} : new float[][] {{x1, z1}, {x0, z0}};
                        wallVertex(last, buffer, q[0][0], hgt - 0.12F, q[0][1], 0, 0, dash);
                        wallVertex(last, buffer, q[1][0], hgt - 0.12F, q[1][1], 1, 0, dash);
                        wallVertex(last, buffer, q[1][0], hgt, q[1][1], 1, 0.1F, dash);
                        wallVertex(last, buffer, q[0][0], hgt, q[0][1], 0, 0.1F, dash);
                    }
                // a bright seam where it meets the floor
                for (int side = 0; side < 2; side++) {
                    float[][] q = side == 0 ? new float[][] {{x0, z0}, {x1, z1}} : new float[][] {{x1, z1}, {x0, z0}};
                    wallVertex(last, buffer, q[0][0], 0.02F, q[0][1], 0, 0, dash);
                    wallVertex(last, buffer, q[1][0], 0.02F, q[1][1], 1, 0, dash);
                    wallVertex(last, buffer, q[1][0], 0.3F, q[1][1], 1, 0.1F, foot);
                    wallVertex(last, buffer, q[0][0], 0.3F, q[0][1], 0, 0.1F, foot);
                }
                // the lid: a faint fan over the circle
                int lid = ARGB.color(14, 255, 90, 42);
                wallVertex(last, buffer, 0, hgt, 0, 0.5F, 0.5F, lid);
                wallVertex(last, buffer, 0, hgt, 0, 0.5F, 0.5F, lid);
                wallVertex(last, buffer, x1, hgt, z1, 1, 0, lid);
                wallVertex(last, buffer, x0, hgt, z0, 0, 0, lid);
                wallVertex(last, buffer, x0, hgt, z0, 0, 0, lid); // seen from under it too
                wallVertex(last, buffer, x1, hgt, z1, 1, 0, lid);
                wallVertex(last, buffer, 0, hgt, 0, 0.5F, 0.5F, lid);
                wallVertex(last, buffer, 0, hgt, 0, 0.5F, 0.5F, lid);
            }
        });
        pose.popPose();
    }

    private static void wallVertex(PoseStack.Pose last, VertexConsumer buffer, float x, float y, float z, float u, float v, int colour) {
        buffer.addVertex(last, x, y, z).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL).setNormal(last, 0, 1, 0);
    }

    @Override
    public AABB getRenderBoundingBox(RitualAltarBlockEntity altar) {
        return new AABB(altar.getBlockPos()).inflate(Ritual.BARRIER + 1, 1, Ritual.BARRIER + 1).expandTowards(0, 44, 0);
    }

    @Override
    public boolean shouldRenderOffScreen() {
        return true;
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(RitualBlocks.ALTAR_ENTITY.get(), RitualAltarRenderer::new);
        }
    }
}
