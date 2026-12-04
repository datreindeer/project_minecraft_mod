package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalBlocks;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.jspecify.annotations.Nullable;

/**
 * The Capital's pennant flying: the cloth, a strip of segments from the pole out, ripples in a wave that runs out to
 * its tail, growing towards the free end. On a still day it lifts lazily from the west and droops a little; on a windy
 * night ({@link WindClient}) it streams out straight the way the wind blows and snaps fast; in rain it flies harder.
 * Each flag has its own phase, so a row of towers never waves in step.
 */
public class PennantRenderer implements BlockEntityRenderer<CapitalBlocks.PennantBlockEntity, PennantRenderer.State> {
    private static final Identifier CLOTH = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/block/capital/capital_pennant_cloth.png");
    private static final int SEGMENTS = 16;
    /** The cloth in blocks: from the pole's edge out, and its foot and head at the pole. */
    private static final float START = 0.1F, LENGTH = 2.5F, FOOT = 3 / 16F, HEAD = 27 / 16F;

    public static class State extends BlockEntityRenderState {
        float time, strength, yaw, phase;
    }

    public PennantRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(CapitalBlocks.PennantBlockEntity flag, State state, float partialTicks, Vec3 camera,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(flag, state, partialTicks, camera, breakProgress);
        Level level = flag.getLevel();
        state.time = (level == null ? 0 : level.getGameTime() % 240000) + partialTicks;
        boolean windy = WindClient.windy();
        state.strength = windy ? 1.0F : level != null && level.isThundering() ? 0.85F : level != null && level.isRaining() ? 0.55F : 0.2F;
        state.yaw = windy ? (float) Math.atan2(WindClient.dirZ(), WindClient.dirX()) : 0; // still air: the usual breeze from the west
        long p = flag.getBlockPos().asLong() * 0x9E3779B97F4A7C15L;
        state.phase = (p >>> 40) / (float) (1 << 24) * Mth.TWO_PI;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        float s = state.strength, t = state.time;
        float amp = Mth.lerp(s, 0.10F, 0.24F), speed = Mth.lerp(s, 0.10F, 0.42F), droop = (1 - s) * 0.35F, shorten = (1 - s) * 0.18F;
        float cx = Mth.cos(state.yaw), cz = Mth.sin(state.yaw);
        float[] ax = new float[SEGMENTS + 1], az = new float[SEGMENTS + 1], dy = new float[SEGMENTS + 1];
        for (int i = 0; i <= SEGMENTS; i++) {
            float u = i / (float) SEGMENTS;
            float along = START + u * LENGTH * (1 - shorten * u);
            float side = amp * (float) Math.pow(u, 1.2) * Mth.sin(u * 5.5F - t * speed + state.phase)
                    + amp * 0.35F * u * Mth.sin(u * 11F - t * speed * 1.7F + state.phase * 2);
            ax[i] = along * cx - side * cz;
            az[i] = along * cz + side * cx;
            dy[i] = -droop * u * u + 0.04F * u * Mth.sin(u * 4F - t * speed * 0.8F + state.phase);
        }
        int light = state.lightCoords;
        pose.pushPose();
        pose.translate(-0.5, 0, 0.5); // the pole's axis, one block west of the flag's block
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(CLOTH), (last, buffer) -> {
            for (int i = 0; i < SEGMENTS; i++) {
                float u0 = i / (float) SEGMENTS, u1 = (i + 1) / (float) SEGMENTS;
                float nx = -(az[i + 1] - az[i]), nz = ax[i + 1] - ax[i], nl = Mth.sqrt(nx * nx + nz * nz) + 1e-4F;
                nx /= nl;
                nz /= nl;
                vertex(last, buffer, ax[i], HEAD + dy[i], az[i], u0, 0, light, nx, nz);
                vertex(last, buffer, ax[i], FOOT + dy[i], az[i], u0, 1, light, nx, nz);
                vertex(last, buffer, ax[i + 1], FOOT + dy[i + 1], az[i + 1], u1, 1, light, nx, nz);
                vertex(last, buffer, ax[i + 1], HEAD + dy[i + 1], az[i + 1], u1, 0, light, nx, nz);
            }
        });
        pose.popPose();
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, float x, float y, float z, float u, float v, int light, float nx, float nz) {
        buffer.addVertex(pose, x, y, z).setColor(-1).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(light).setNormal(pose, nx, 0, nz);
    }

    /** Seen from far: they fly on tower tops a long way off. */
    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public AABB getRenderBoundingBox(CapitalBlocks.PennantBlockEntity flag) {
        return new AABB(flag.getBlockPos()).inflate(3.0, 1.0, 3.0);
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(CapitalBlocks.PENNANT_ENTITY.get(), PennantRenderer::new);
        }
    }
}
