package com.mechanical.client;

import org.joml.Quaternionf;

import com.mechanical.Mechanical;
import com.mechanical.rift.Rift;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.SubmitCustomGeometryEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;

/**
 * The sky of the Rift, after the Oblivion realms: a burning horizon, two decks of black smoke sliding past each other, black
 * spires round the world, red lightning, and in the north a vortex round the great Eye, whose pupil goes after you. All of
 * it is glowing geometry in the world round the camera. A shader pack would draw it as pure light, so shaders are off in here
 * (RiftShaders).
 * Textures: scripts/gen_rift_sky.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class RiftSky {
    private static final Identifier DOME = art("dome"), LOW = art("clouds_low"), HIGH = art("clouds_high"), SPIRES = art("spires"),
            VORTEX = art("vortex"), HALO = art("halo"), EYE = art("eye"), PUPIL = art("pupil"), MIST = art("mist");

    /**
     * The Eye hangs over the Black Keep (docs/corrupt-dimension-plan.md): where its Great Tower stands, blocks north of the
     * island's centre, and how high over the Ichor its spires reach.
     */
    private static final int KEEP_NORTH = 518, KEEP_SPIRES = 250;
    /** How far over the spires the Eye keeps (radians), and the least and most it stands over the horizon. */
    private static final float EYE_OVER = 0.17F, EYE_LOW = 0.55F, EYE_HIGH = 1.1F;
    private static final int AROUND = 48, DOWN = 24;
    /** A bolt: where on the horizon, since when (game time), and its shape. */
    private static float strikeYaw;
    private static long strikeAt = -100, strikeSeed;

    private static Identifier art(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/environment/rift/" + name + ".png");
    }

    private static boolean here() {
        var level = Minecraft.getInstance().level;
        return level != null && level.dimension() == Rift.LEVEL;
    }

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.isPaused() || mc.player == null || !here()) return;
        long now = mc.level.getGameTime();
        var random = mc.level.getRandom();
        if (now - strikeAt > 30 && random.nextInt(90) == 0) {
            strikeAt = now;
            strikeSeed = random.nextLong();
            strikeYaw = random.nextFloat() * Mth.TWO_PI;
            mc.level.playLocalSound(mc.player.blockPosition(), SoundEvents.LIGHTNING_BOLT_THUNDER, SoundSource.WEATHER,
                    0.35F, 0.45F + random.nextFloat() * 0.2F, false);
        }
    }

    @SubscribeEvent
    static void submit(SubmitCustomGeometryEvent event) {
        if (!here()) return;
        Minecraft mc = Minecraft.getInstance();
        float time = (mc.level.getGameTime() % 240000) + mc.getDeltaTracker().getGameTimeDeltaPartialTick(false);
        // shortcut: it must lie inside the render distance's own fog, so it would hide land further off than this; when the
        // island is longer than that, draw it after the world's depth or through a render type without fog
        float far = Math.max(64, mc.options.getEffectiveRenderDistance() * 16 * 0.8F);
        PoseStack pose = event.getPoseStack();
        SubmitNodeCollector out = event.getSubmitNodeCollector();

        layer(pose, out, 0, DOME, time * 0.00004F, far, 0, Mth.PI, 255);
        layer(pose, out, 1, HIGH, time * 0.00022F, far * 0.99F, 0.04F, Mth.HALF_PI + 0.05F, 255);
        Vec3 camera = event.getLevelRenderState().cameraRenderState.pos;
        eye(pose, out, mc, camera, far * 0.97F, time);
        if (time - (strikeAt % 240000) < 7) lightning(pose, out, far * 0.96F, time);
        spires(pose, out, 6, far * 0.93F, time * 0.00001F); // nearest of all: solid against the low smoke
        layer(pose, out, 5, LOW, -time * 0.00045F, far * 0.94F, Mth.HALF_PI - 0.62F, Mth.HALF_PI + 0.02F, 235);
        mist(pose, out, 7, camera, Rift.SEA + 0.35F, time * 0.0009F, 0.031F, 150);
        mist(pose, out, 8, camera, Rift.SEA + 1.6F, -time * 0.0006F, 0.019F, 90);
    }

    /** A sheet of red mist lying over the sea round the camera, drifting, thinning to nothing at its rim. */
    private static void mist(PoseStack pose, SubmitNodeCollector out, int order, Vec3 camera, float height, float drift, float scale, int alpha) {
        final int cells = 16;
        final float reach = 72, step = reach * 2 / cells;
        // the texture is laid on the world, so it stays put while you walk through it
        final float u0 = (float) Mth.frac(camera.x * scale + drift), v0 = (float) Mth.frac(camera.z * scale + drift * 0.6);
        final float y = (float) (height - camera.y);
        out.order(order).submitCustomGeometry(pose, RenderTypes.eyes(MIST), (last, buffer) -> {
            for (int i = 0; i < cells; i++)
                for (int j = 0; j < cells; j++) {
                    int[][] corners = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
                    for (int side = 0; side < 2; side++)
                        for (int c = 0; c < 4; c++) {
                            int[] corner = corners[side == 0 ? c : 3 - c];
                            float x = corner[0] * step - reach, z = corner[1] * step - reach;
                            float fade = Mth.clamp(1 - Mth.sqrt(x * x + z * z) / reach, 0, 1);
                            vertex(buffer, last, x, y, z, u0 + x * scale, v0 + z * scale, ARGB.color((int) (alpha * fade), 255, 255, 255));
                        }
                }
        });
    }

    /** With your eyes in Ichor there is nothing to see but red dark. */
    private static boolean drowned(net.minecraft.client.Camera camera) {
        var level = Minecraft.getInstance().level;
        return level != null && level.getBlockState(net.minecraft.core.BlockPos.containing(camera.position())).is(Rift.ICHOR.get());
    }

    @SubscribeEvent
    static void thickFog(ViewportEvent.RenderFog event) {
        if (!drowned(event.getCamera())) return;
        event.setNearPlaneDistance(0);
        event.setFarPlaneDistance(2.5F);
    }

    @SubscribeEvent
    static void redDark(ViewportEvent.ComputeFogColor event) {
        if (!drowned(event.getCamera())) return;
        event.setRed(0.16F);
        event.setGreen(0.004F);
        event.setBlue(0.008F);
    }

    /** A band of the sphere round the camera between two angles from the zenith, its texture stretched over it. */
    private static void layer(PoseStack pose, SubmitNodeCollector out, int order, Identifier texture, float turn, float r, float from, float to,
            int alpha) {
        pose.pushPose();
        pose.rotate(new Quaternionf().rotationY(turn));
        int colour = ARGB.color(alpha, 255, 255, 255);
        out.order(order).submitCustomGeometry(pose, RenderTypes.eyes(texture), (last, buffer) -> {
            for (int i = 0; i < AROUND; i++)
                for (int j = 0; j < DOWN; j++) {
                    int[][] corners = {{i, j}, {i, j + 1}, {i + 1, j + 1}, {i + 1, j}};
                    for (int side = 0; side < 2; side++)
                        for (int k = 0; k < 4; k++) {
                            int[] c = corners[side == 0 ? k : 3 - k];
                            float u = (float) c[0] / AROUND, v = (float) c[1] / DOWN;
                            float yaw = u * Mth.TWO_PI, polar = from + (to - from) * v;
                            vertex(buffer, last, Mth.sin(polar) * Mth.sin(yaw) * r, Mth.cos(polar) * r, -Mth.sin(polar) * Mth.cos(yaw) * r, u, v, colour);
                        }
                }
        });
        pose.popPose();
    }

    private static void spires(PoseStack pose, SubmitNodeCollector out, int order, float r, float turn) {
        pose.pushPose();
        pose.rotate(new Quaternionf().rotationY(turn));
        float bottom = -r * 0.07F, top = r * 0.26F;
        out.order(order).submitCustomGeometry(pose, RenderTypes.eyes(SPIRES), (last, buffer) -> {
            for (int i = 0; i < AROUND; i++) {
                float a = (float) i / AROUND, b = (float) (i + 1) / AROUND;
                float[][] c = {{a, top, 0}, {a, bottom, 1}, {b, bottom, 1}, {b, top, 0}};
                for (int side = 0; side < 2; side++)
                    for (int k = 0; k < 4; k++) {
                        float[] p = c[side == 0 ? k : 3 - k];
                        float yaw = p[0] * Mth.TWO_PI;
                        vertex(buffer, last, Mth.sin(yaw) * r, p[1], -Mth.cos(yaw) * r, p[0] * 2, p[2], -1);
                    }
            }
        });
        pose.popPose();
    }

    /** The vortex, the glow, the Eye and its pupil, flat against the sky and facing the camera. */
    private static void eye(PoseStack pose, SubmitNodeCollector out, Minecraft mc, Vec3 camera, float r, float time) {
        double islandX = island(camera.x), keepZ = island(camera.z) - KEEP_NORTH;
        // aimed a little beyond the tower, so that it does not swing round when you stand on top of it
        float yaw = (float) Mth.atan2(islandX - camera.x, camera.z - (keepZ - 60));
        double away = Math.hypot(islandX - camera.x, keepZ - camera.z);
        // it climbs as you come nearer, or the Keep would grow up over it
        float pitch = Mth.clamp((float) Mth.atan2(Rift.SEA + KEEP_SPIRES - camera.y, away) + EYE_OVER, EYE_LOW, EYE_HIGH);
        pose.pushPose();
        pose.rotate(new Quaternionf().rotationY(-yaw));
        pose.rotate(new Quaternionf().rotationX(pitch)); // -Z now points at the Eye
        pose.translate(0, 0, -r);
        float throb = 1 + 0.025F * Mth.sin(time * 0.07F) + 0.012F * Mth.sin(time * 0.23F);

        pose.pushPose();
        pose.rotate(new Quaternionf().rotationZ(time * 0.0016F));
        card(pose, out, 2, VORTEX, r * 0.62F, r * 0.62F, 0, 0, -1);
        pose.popPose();
        card(pose, out, 3, HALO, r * 0.40F * throb, r * 0.25F * throb, 0, 0, -1);

        // now and then it shuts: lidless, but it narrows to a line and opens again
        float beat = time % 340, open = beat > 12 ? 1 : Math.max(0.04F, Math.abs(beat - 6) / 6);
        float wide = r * 0.25F * throb, high = r * 0.125F * throb * open;
        card(pose, out, 3, EYE, wide, high, 0, 0, -1);
        card(pose, out, 3, EYE, wide * 1.05F, high * (1.12F + 0.05F * Mth.sin(time * 0.31F)), 0, 0, ARGB.color(80, 255, 255, 255));

        // the pupil goes where you go, and darts a little of its own accord
        Vec3 eyes = mc.player.getEyePosition();
        double offX = eyes.x - island(eyes.x);
        float follow = (float) Mth.clamp(offX / 30.0, -1, 1);
        long glance = (long) (time / 47);
        float dart = ((glance * 0x9E3779B9L >>> 11 & 255) / 255.0F - 0.5F) * 0.5F;
        float px = Mth.clamp(follow + dart, -1, 1) * wide * 0.30F;
        card(pose, out, 4, PUPIL, wide * 0.085F * (1 + 0.25F * Mth.sin(time * 0.05F)), high * 0.82F, px, 0, -1);
        pose.popPose();
    }

    /** The coordinate of the centre of the island whose square of the grid ``at`` lies in (x and z alike). */
    private static double island(double at) {
        return Math.floor((at + Rift.SPACING / 2.0) / Rift.SPACING) * Rift.SPACING;
    }

    private static void card(PoseStack pose, SubmitNodeCollector out, int order, Identifier texture, float halfWide, float halfHigh, float x,
            float y, int colour) {
        out.order(order).submitCustomGeometry(pose, RenderTypes.eyes(texture), (last, buffer) -> {
            float[][] c = {{-1, 1, 0, 0}, {-1, -1, 0, 1}, {1, -1, 1, 1}, {1, 1, 1, 0}};
            for (int side = 0; side < 2; side++)
                for (int k = 0; k < 4; k++) {
                    float[] p = c[side == 0 ? k : 3 - k];
                    vertex(buffer, last, x + p[0] * halfWide, y + p[1] * halfHigh, 0, p[2], p[3], colour);
                }
        });
    }

    /** A crooked red bolt from high in the smoke down behind the spires. */
    private static void lightning(PoseStack pose, SubmitNodeCollector out, float r, float time) {
        pose.pushPose();
        pose.rotate(new Quaternionf().rotationY(strikeYaw));
        Vec3 from = new Vec3(0, r * 0.52, -r * 0.82), to = new Vec3(r * 0.14, r * 0.04, -r * 0.96);
        CorruptClient.bolt(pose, out, from, to, r * 0.05F, strikeSeed, r * 0.004F, time, 1, 0xFFE2A0, 0xFF3A08);
        pose.popPose();
    }

    private static void vertex(VertexConsumer buffer, PoseStack.Pose last, float x, float y, float z, float u, float v, int colour) {
        buffer.addVertex(last, x, y, z).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880)
                .setNormal(last, 0, 1, 0);
    }

    private RiftSky() {}
}
