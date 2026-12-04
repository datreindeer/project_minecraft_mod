package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalBlocks;
import com.mechanical.capital.CapitalBlocks.BannerBlock;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.mojang.math.Axis;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.blockentity.BlockEntityRenderer;
import net.minecraft.client.renderer.blockentity.BlockEntityRendererProvider;
import net.minecraft.client.renderer.blockentity.state.BlockEntityRenderState;
import net.minecraft.client.renderer.feature.ModelFeatureRenderer;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.jspecify.annotations.Nullable;

/**
 * The Capital's great banner hanging from its rod: the cloth, a grid of a few cells per block, hangs flat off the wall at
 * the rod and stirs more the lower it gets: a slow sway along the wall, the foot lifting off the stone, and soft folds
 * running across it. Still air barely moves it; wind and rain swing it out ({@link WindClient}). Each banner has its own
 * phase, and the light is taken block by block down its length, so a banner past a lit window glows only there.
 */
public class CapitalBannerRenderer implements BlockEntityRenderer<CapitalBlocks.BannerBlockEntity, CapitalBannerRenderer.State> {
    private static final Identifier CLOTH = id("capital_banner_cloth"), CLOTH_LARGE = id("capital_banner_cloth_large"), ROD = id("capital_banner_rod");
    private static final int CELLS = 2;
    /** In blocks: the rod's axis (above the block's foot, out from the wall), the cloth hanging from it. */
    private static final float ROD_Y = 13 / 16F, OFF = 3 / 16F, PX = 1 / 16F;
    /** The rod texture's parts (u0, v0, u1, v1 in texels): wood, gold, iron. */
    private static final float[] WOOD = {0, 0, 16, 4}, GOLD = {0, 4, 8, 8}, IRON = {8, 4, 16, 8};

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/block/capital/" + name + ".png");
    }

    public static class State extends BlockEntityRenderState {
        float time, strength, phase, yaw;
        int width, length;
        boolean large;
        final int[] lights = new int[BannerBlock.LENGTH_LARGE + 2];
    }

    public CapitalBannerRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(CapitalBlocks.BannerBlockEntity banner, State state, float partialTicks, Vec3 camera,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(banner, state, partialTicks, camera, breakProgress);
        Level level = banner.getLevel();
        BlockState block = banner.getBlockState();
        state.large = block.getValue(BannerBlock.LARGE);
        state.width = BannerBlock.width(block);
        state.length = BannerBlock.length(block);
        state.yaw = block.getValue(BannerBlock.FACING).toYRot();
        state.time = (level == null ? 0 : level.getGameTime() % 240000) + partialTicks;
        boolean windy = WindClient.windy();
        state.strength = windy ? 1.0F : level != null && level.isThundering() ? 0.8F : level != null && level.isRaining() ? 0.5F : 0.15F;
        long p = banner.getBlockPos().asLong() * 0x9E3779B97F4A7C15L;
        state.phase = (p >>> 40) / (float) (1 << 24) * Mth.TWO_PI;
        for (int k = 0; k <= state.length + 1; k++)
            state.lights[k] = level == null ? state.lightCoords : LightCoordsUtil.getLightCoords(level, banner.getBlockPos().below(k));
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        int w = state.width, l = state.length, nx = w * CELLS, ny = l * CELLS;
        float s = state.strength, t = state.time, ph = state.phase, big = state.large ? 1.25F : 1F;
        float amp = Mth.lerp(s, 0.05F, 0.30F) * big, speed = Mth.lerp(s, 0.035F, 0.16F), lift = Mth.lerp(s, 0.03F, 0.42F) * big,
                rip = Mth.lerp(s, 0.02F, 0.07F);
        float[][] px = new float[ny + 1][nx + 1], py = new float[ny + 1][nx + 1], pz = new float[ny + 1][nx + 1];
        for (int j = 0; j <= ny; j++) {
            float v = j / (float) ny, down = v * l;
            float sway = amp * (float) Math.pow(v, 1.6) * Mth.sin(t * speed + ph) + amp * 0.25F * v * v * Mth.sin(t * speed * 2.1F + ph * 1.3F);
            float out = lift * (float) Math.pow(v, 1.4) * (0.55F + 0.45F * Mth.sin(t * speed * 0.7F + ph + 1.3F));
            float fold = rip * (0.15F + v) * Math.min(1, down); // held flat at the rod
            for (int i = 0; i <= nx; i++) {
                float u = i / (float) nx;
                px[j][i] = (u - 0.5F) * w + sway;
                py[j][i] = ROD_Y - down;
                pz[j][i] = Math.max(0.04F, OFF + out + fold * Mth.sin(u * Mth.PI * w * 0.8F + down * 0.35F - t * speed * 1.6F + ph * 2));
            }
        }
        pose.pushPose();
        pose.translate(0.5, 0, 0.5);
        pose.rotate(Axis.YP.rotationDegrees(-state.yaw));
        pose.translate(0, 0, -0.5); // z 0 the wall's face, out along +z
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(state.large ? CLOTH_LARGE : CLOTH), (last, buffer) -> {
            for (int j = 0; j < ny; j++)
                for (int i = 0; i < nx; i++) {
                    corner(last, buffer, px, py, pz, i, j, nx, ny, state, l);
                    corner(last, buffer, px, py, pz, i, j + 1, nx, ny, state, l);
                    corner(last, buffer, px, py, pz, i + 1, j + 1, nx, ny, state, l);
                    corner(last, buffer, px, py, pz, i + 1, j, nx, ny, state, l);
                }
        });
        int light = state.lights[0];
        collector.submitCustomGeometry(pose, RenderTypes.entityCutout(ROD), (last, buffer) -> {
            float end = w / 2F + 0.15F;
            box(last, buffer, -end, ROD_Y - PX, OFF - PX, end, ROD_Y + PX, OFF + PX, WOOD, light);
            for (int side = -1; side <= 1; side += 2) {
                // a gold knob on each end, a point beyond it
                box(last, buffer, side * end, ROD_Y - 1.5F * PX, OFF - 1.5F * PX, side * (end + 3 * PX), ROD_Y + 1.5F * PX, OFF + 1.5F * PX, GOLD, light);
                box(last, buffer, side * (end + 3 * PX), ROD_Y - 0.75F * PX, OFF - 0.75F * PX, side * (end + 5 * PX), ROD_Y + 0.75F * PX, OFF + 0.75F * PX, GOLD, light);
                // an iron bracket: a plate on the wall, an arm out over the rod and a hook down round it
                float bx = side * (w / 2F - 0.35F);
                box(last, buffer, bx - 1.5F * PX, ROD_Y - 2 * PX, 0, bx + 1.5F * PX, ROD_Y + 4 * PX, 0.5F * PX, IRON, light);
                box(last, buffer, bx - 0.75F * PX, ROD_Y + PX, 0, bx + 0.75F * PX, ROD_Y + 2.5F * PX, OFF + 2 * PX, IRON, light);
                box(last, buffer, bx - 0.75F * PX, ROD_Y - 1.75F * PX, OFF + PX, bx + 0.75F * PX, ROD_Y + PX, OFF + 2 * PX, IRON, light);
            }
        });
        pose.popPose();
    }

    /** One corner of the cloth's grid: its normal from the neighbours, its light between the blocks it lies between. */
    private static void corner(PoseStack.Pose pose, VertexConsumer buffer, float[][] px, float[][] py, float[][] pz, int i, int j, int nx, int ny,
            State state, int l) {
        int i0 = Math.max(0, i - 1), i1 = Math.min(nx, i + 1), j0 = Math.max(0, j - 1), j1 = Math.min(ny, j + 1);
        float ux = px[j][i1] - px[j][i0], uy = py[j][i1] - py[j][i0], uz = pz[j][i1] - pz[j][i0];
        float vx = px[j1][i] - px[j0][i], vy = py[j1][i] - py[j0][i], vz = pz[j1][i] - pz[j0][i];
        float nxv = vy * uz - vz * uy, nyv = vz * ux - vx * uz, nzv = vx * uy - vy * ux, n = Mth.sqrt(nxv * nxv + nyv * nyv + nzv * nzv) + 1e-5F;
        float down = j / (float) ny * l + (1 - ROD_Y);
        int k = Math.min(l, (int) down);
        float f = down - k;
        int a = state.lights[k], b = state.lights[k + 1];
        int light = LightCoordsUtil.smoothPack(Math.round(Mth.lerp(f, LightCoordsUtil.smoothBlock(a), LightCoordsUtil.smoothBlock(b))),
                Math.round(Mth.lerp(f, LightCoordsUtil.smoothSky(a), LightCoordsUtil.smoothSky(b))));
        buffer.addVertex(pose, px[j][i], py[j][i], pz[j][i]).setColor(-1).setUv(i / (float) nx, j / (float) ny).setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(light).setNormal(pose, nxv / n, nyv / n, nzv / n);
    }

    /** An axis-aligned box, every face showing the part {@code uv} of the rod texture. */
    private static void box(PoseStack.Pose pose, VertexConsumer buffer, float xa, float y0, float z0, float xb, float y1, float z1, float[] uv, int light) {
        float x0 = Math.min(xa, xb), x1 = Math.max(xa, xb);
        quad(pose, buffer, light, uv, 0, 0, -1, x1, y1, z0, x1, y0, z0, x0, y0, z0, x0, y1, z0);
        quad(pose, buffer, light, uv, 0, 0, 1, x0, y1, z1, x0, y0, z1, x1, y0, z1, x1, y1, z1);
        quad(pose, buffer, light, uv, -1, 0, 0, x0, y1, z0, x0, y0, z0, x0, y0, z1, x0, y1, z1);
        quad(pose, buffer, light, uv, 1, 0, 0, x1, y1, z1, x1, y0, z1, x1, y0, z0, x1, y1, z0);
        quad(pose, buffer, light, uv, 0, 1, 0, x0, y1, z0, x0, y1, z1, x1, y1, z1, x1, y1, z0);
        quad(pose, buffer, light, uv, 0, -1, 0, x0, y0, z1, x0, y0, z0, x1, y0, z0, x1, y0, z1);
    }

    private static void quad(PoseStack.Pose pose, VertexConsumer buffer, int light, float[] uv, float nx, float ny, float nz, float... p) {
        float[] us = {uv[0] / 16, uv[0] / 16, uv[2] / 16, uv[2] / 16}, vs = {uv[1] / 16, uv[3] / 16, uv[3] / 16, uv[1] / 16};
        for (int c = 0; c < 4; c++)
            buffer.addVertex(pose, p[c * 3], p[c * 3 + 1], p[c * 3 + 2]).setColor(-1).setUv(us[c], vs[c]).setOverlay(OverlayTexture.NO_OVERLAY)
                    .setLight(light).setNormal(pose, nx, ny, nz);
    }

    /** Seen from far: they hang on towers a long way off. */
    @Override
    public int getViewDistance() {
        return 256;
    }

    @Override
    public AABB getRenderBoundingBox(CapitalBlocks.BannerBlockEntity banner) {
        BlockState block = banner.getBlockState();
        double r = BannerBlock.width(block) / 2.0 + 1;
        return new AABB(banner.getBlockPos()).inflate(r, 0, r).expandTowards(0, -BannerBlock.length(block) - 1, 0);
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(CapitalBlocks.BANNER_ENTITY.get(), CapitalBannerRenderer::new);
        }
    }
}
