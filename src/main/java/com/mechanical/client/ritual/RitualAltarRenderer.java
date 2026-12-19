package com.mechanical.client.ritual;

import org.joml.Quaternionf;
import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.ritual.Ritual;
import com.mechanical.ritual.RitualAltarBlockEntity;
import com.mechanical.ritual.RitualBlocks;
import com.mechanical.ritual.RitualProps;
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
 * Over a Ritual Circle's altar, two blocks over its bowl: the Eye, turned to whoever looks at it and drawn for him alone: shut while the circle
 * waits (a closed eye: a heavy veined upper lid shut down over the lower, lashes hanging off the seam, light leaking from it,
 * tied to the bowl under it by a haze and rising motes), open on the same outline (the lid pulled back, a wet veined ball, a
 * burning iris with a slit pupil, a beam of light up out of the pupil) while a ritual runs, dark, cracked through and sunk askew once he has won it,
 * ash sifting off it. While the
 * ritual is sealed, the barrier: a translucent wall in the circle's glow (its boss's colour) round the circle at {@link Ritual#BARRIER}, {@link Ritual#HEIGHT}
 * high, bright at the foot and fading up, with a dashed edge along its top and a faint lid.
 */
public class RitualAltarRenderer implements BlockEntityRenderer<RitualAltarBlockEntity, RitualAltarRenderer.State> {
    private static final Identifier SHUT = art("ritual_eye_shut"), OPEN = art("ritual_eye_open"), CRACKED = art("ritual_eye_cracked"), WALL = art("ritual_barrier");
    /** By the circle's glow (RitualProps.GLOW: 0 the Rift's ember, then Ritual.Group order): the open Eye's burning iris and the shut one's leaking light. */
    private static final Identifier[] OPEN_GLOW = new Identifier[7], SHUT_GLOW = new Identifier[7];
    /**
     * The glow's deep and light colour (RGB), each group its boss's: ember; Hoarwight's ice blue; the Sun-Scoured King's
     * amber; the Rootmother's sickly yellow-green; the Drowned Mother's drowned green; the Stonehewn's forge orange; the
     * Barrow King's grave-green. Kept in step with GLOWS in scripts/gen_ritual_blocks.py.
     */
    private static final int[][] GLOW = {{0xFF4A1A, 0xFF8A4A}, {0x2E86FF, 0x9AD4FF}, {0xE88A14, 0xFFD27A}, {0x8AB814, 0xDCFA6E},
            {0x46B030, 0xA6FF78}, {0xFF5A12, 0xFFAA50}, {0x3F9A64, 0xA0FFBE}};

    static {
        for (int i = 0; i < 7; i++) {
            OPEN_GLOW[i] = art(i == 0 ? "ritual_eye_open_glow" : "ritual_eye_open_glow_" + i);
            SHUT_GLOW[i] = art(i == 0 ? "ritual_eye_shut_glow" : "ritual_eye_shut_glow_" + i);
        }
    }

    /** The glow colour {@code k} (0 deep, 1 light) of glow {@code look} at alpha {@code a}. */
    private static int glow(int look, int k, int a) {
        return ARGB.color(a, GLOW[look][k]);
    }
    private static final int FULL = 15728880, SIDES = 72;
    /** The Eye's height over the altar block, and the blood's in its bowl; the pupil's height in the open Eye's quad (its texture's row 15.4 of 32). */
    private static final float EYE_Y = 3.9F, BOWL_Y = 1.93F, PUPIL = 0.5F - 15.4F / 32;

    private static Identifier art(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/" + name + ".png");
    }

    public static class State extends BlockEntityRenderState {
        /** 0 shut, 1 open, 2 cracked. */
        int eye;
        boolean sealed;
        float time;
        int look;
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
        state.look = RitualProps.look(altar.group());
        state.time = (altar.getLevel() == null ? 0 : altar.getLevel().getGameTime() % 24000) + partialTicks;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        float t = state.time;
        // the Eye: a billboard facing the camera, bobbing a little; once broken, sunk lower and hanging askew
        float y = state.eye == 2 ? EYE_Y - 0.35F : EYE_Y + Mth.sin(t * 0.05F) * 0.06F;
        pose.pushPose();
        pose.translate(0.5F, y, 0.5F);
        pose.rotate(new Quaternionf(camera.orientation));
        if (state.eye == 2) pose.rotate(new Quaternionf().rotationZ(0.24F));
        float w = 1.0F, h = 0.5F; // shut, open and spent alike: two blocks wide, one outline
        if (state.eye != 2) {
            // the flesh, solid; then its light (shut: leaking out of the seam, pulsing slowly; open: the iris burning), a hair in front, either side
            boolean open = state.eye == 1;
            quad(pose, collector, RenderTypes.entityCutout(open ? OPEN : SHUT), w, h, 0, -1);
            int glow = open ? (int) (215 + 40 * Mth.sin(t * 0.25F)) : (int) (170 + 85 * Mth.sin(t * 0.06F));
            for (float z : new float[] {0.015F, -0.015F})
                quad(pose, collector, RenderTypes.eyes((open ? OPEN_GLOW : SHUT_GLOW)[state.look]), w, h, z, ARGB.color(255, glow, glow, glow));
        } else quad(pose, collector, RenderTypes.entityCutout(CRACKED), w, h, 0, ARGB.color(255, 170, 165, 160));
        pose.popPose();
        if (state.eye == 0) tether(pose, collector, camera, t, y, state.look);
        if (state.eye == 2) ash(pose, collector, camera, t, y);
        if (state.eye == 1) beam(pose, collector, t, y + PUPIL, state.look);
        if (state.sealed) wall(pose, collector, t, state.look);
    }

    private static void quad(PoseStack pose, SubmitNodeCollector collector, net.minecraft.client.renderer.rendertype.RenderType type, float w, float h,
            float z, int c) {
        collector.submitCustomGeometry(pose, type, (last, buffer) -> {
            vertex(last, buffer, -w, -h, z, 0, 1, c);
            vertex(last, buffer, w, -h, z, 1, 1, c);
            vertex(last, buffer, w, h, z, 1, 0, c);
            vertex(last, buffer, -w, h, z, 0, 0, c);
            vertex(last, buffer, -w, h, z, 0, 0, c); // and the back, whichever way the camera's quad winds
            vertex(last, buffer, w, h, z, 1, 0, c);
            vertex(last, buffer, w, -h, z, 1, 1, c);
            vertex(last, buffer, -w, -h, z, 0, 1, c);
        });
    }

    /** What ties the shut Eye to its bowl: a faint haze rising from the blood, and embers drifting up it into the lid. */
    private static void tether(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, float t, float eyeY, int look) {
        float top = eyeY - 0.25F;
        pose.pushPose();
        pose.translate(0.5F, BOWL_Y, 0.5F);
        float pulse = 0.75F + 0.25F * Mth.sin(t * 0.06F);
        collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(WALL, true), (last, buffer) -> {
            int foot = glow(look, 0, (int) (70 * pulse)), head = glow(look, 1, (int) (26 * pulse));
            float scroll = -t * 0.02F, hh = top - BOWL_Y;
            for (int i = 0; i < 2; i++) { // two crossed sheets, seen from anywhere
                float ax = i == 0 ? 1 : 0, az = 1 - ax;
                for (float side : new float[] {1, -1}) {
                    wallVertex(last, buffer, -0.42F * ax * side, 0, -0.42F * az * side, 0, scroll, foot);
                    wallVertex(last, buffer, 0.42F * ax * side, 0, 0.42F * az * side, 1, scroll, foot);
                    wallVertex(last, buffer, 0.16F * ax * side, hh, 0.16F * az * side, 1, scroll + 1, head);
                    wallVertex(last, buffer, -0.16F * ax * side, hh, -0.16F * az * side, 0, scroll + 1, head);
                }
            }
        });
        pose.popPose();
        motes(pose, collector, camera, t, BOWL_Y + 0.05F, top, 0.03F, ARGB.red(GLOW[look][1]), ARGB.green(GLOW[look][1]), ARGB.blue(GLOW[look][1]));
    }

    /** Over a broken Eye: grey ash sifting down off it into the dead bowl. */
    private static void ash(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, float t, float eyeY) {
        motes(pose, collector, camera, t, eyeY - 0.1F, BOWL_Y + 0.05F, 0.025F, 150, 140, 132);
    }

    /** Six small specks travelling from {@code from} to {@code to} on a loop, swaying, fading in and out at the ends. */
    private static void motes(PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera, float t, float from, float to, float size,
            int r, int g, int b) {
        for (int i = 0; i < 6; i++) {
            float phase = (t * 0.012F + i / 6.0F) % 1F;
            float swayX = Mth.sin(t * 0.07F + i * 2.1F) * 0.22F, swayZ = Mth.cos(t * 0.05F + i * 1.3F) * 0.22F;
            pose.pushPose();
            pose.translate(0.5F + swayX, from + (to - from) * phase, 0.5F + swayZ);
            pose.rotate(new Quaternionf(camera.orientation));
            int c = ARGB.color((int) (230 * Mth.sin(phase * Mth.PI)), r, g, b);
            collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(WALL, true), (last, buffer) -> {
                wallVertex(last, buffer, -size, -size, 0, 0, 0, c);
                wallVertex(last, buffer, size, -size, 0, 1, 0, c);
                wallVertex(last, buffer, size, size, 0, 1, 1, c);
                wallVertex(last, buffer, -size, size, 0, 0, 1, c);
                wallVertex(last, buffer, -size, size, 0, 0, 1, c);
                wallVertex(last, buffer, size, size, 0, 1, 1, c);
                wallVertex(last, buffer, size, -size, 0, 1, 0, c);
                wallVertex(last, buffer, -size, -size, 0, 0, 0, c);
            });
            pose.popPose();
        }
    }

    private static void vertex(PoseStack.Pose last, VertexConsumer buffer, float x, float y, float z, float u, float v, int colour) {
        buffer.addVertex(last, x, y, z).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(FULL).setNormal(last, 0, 0, 1);
    }

    /** A soft beam out of the open Eye's pupil up into the sky, slit-thin at the pupil, widening as it climbs. */
    private static void beam(PoseStack pose, SubmitNodeCollector collector, float t, float from, int look) {
        pose.pushPose();
        pose.translate(0.5F, from, 0.5F);
        pose.rotate(new Quaternionf().rotationY(t * 0.02F));
        collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(WALL, true), (last, buffer) -> {
            int foot = glow(look, 1, 110), top = glow(look, 0, 0);
            for (int i = 0; i < 6; i++) {
                double a = i / 6.0 * Math.PI * 2, b = (i + 1) / 6.0 * Math.PI * 2;
                float x0 = (float) Math.cos(a), z0 = (float) Math.sin(a), x1 = (float) Math.cos(b), z1 = (float) Math.sin(b);
                wallVertex(last, buffer, x0 * 0.08F, 0, z0 * 0.08F, 0, 0, foot);
                wallVertex(last, buffer, x1 * 0.08F, 0, z1 * 0.08F, 1, 0, foot);
                wallVertex(last, buffer, x1 * 1.4F, 40, z1 * 1.4F, 1, 4, top);
                wallVertex(last, buffer, x0 * 1.4F, 40, z0 * 1.4F, 0, 4, top);
            }
        });
        pose.popPose();
    }

    /** The barrier: a ring of faces, bright at the foot, fading up, a dashed bright band along the top, a faint lid. */
    private static void wall(PoseStack pose, SubmitNodeCollector collector, float t, int look) {
        pose.pushPose();
        pose.translate(0.5F, 0, 0.5F);
        float r = (float) Ritual.BARRIER, hgt = (float) Ritual.HEIGHT, scroll = t * 0.01F;
        float pulse = 0.85F + 0.15F * Mth.sin(t * 0.12F);
        collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(WALL, true), (last, buffer) -> {
            int foot = glow(look, 0, (int) (115 * pulse)), top = glow(look, 1, 8);
            int dash = glow(look, 1, (int) (230 * pulse));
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
                int lid = glow(look, 0, 14);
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
