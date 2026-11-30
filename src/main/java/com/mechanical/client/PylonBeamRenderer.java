package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.worldgen.Waystones;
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
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import org.jspecify.annotations.Nullable;
import org.joml.Quaternionf;

/**
 * The beam from each corner pylon's crystal into its waystone's gem: a thin bright core in a soft, wider sheath, light
 * scrolling toward the stone, breathing gently. Steady on purpose: it is what holds the stone.
 */
public class PylonBeamRenderer implements BlockEntityRenderer<Waystones.PylonBlockEntity, PylonBeamRenderer.State> {
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/waystone_beam.png");

    public static class State extends BlockEntityRenderState {
        /** From the block's corner: the crystal to the gem; null when no stone stands there. */
        Vec3 way;
        float time;
        int colour;
    }

    public PylonBeamRenderer(BlockEntityRendererProvider.Context context) {}

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(Waystones.PylonBlockEntity pylon, State state, float partialTicks, Vec3 camera,
            ModelFeatureRenderer.@Nullable CrumblingOverlay breakProgress) {
        BlockEntityRenderer.super.extractRenderState(pylon, state, partialTicks, camera, breakProgress);
        Vec3 to = pylon.getLevel() == null ? null : Waystones.beamTarget(pylon.getLevel(), pylon.getBlockPos());
        state.way = to == null ? null : to.subtract(Vec3.atLowerCornerOf(pylon.getBlockPos()).add(0.5, Waystones.PylonBlock.CRYSTAL, 0.5));
        state.time = (pylon.getLevel() == null ? 0 : pylon.getLevel().getGameTime() % 24000) + partialTicks;
        state.colour = pylon.getBlockState().getValue(Waystones.LOOK).glow;
    }

    @Override
    public void submit(State state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
        if (state.way == null) return;
        float length = (float) state.way.length(), breath = 1.0F + 0.12F * Mth.sin(state.time * 0.11F);
        Vec3 dir = state.way.normalize();
        pose.pushPose();
        pose.translate(0.5, Waystones.PylonBlock.CRYSTAL, 0.5);
        pose.rotate(new Quaternionf().rotationTo(0, 1, 0, (float) dir.x, (float) dir.y, (float) dir.z));
        pose.rotate(new Quaternionf().rotationY(state.time * 0.08F));
        float scroll = -Mth.frac(state.time * 0.05F); // toward the stone
        // the core nearly white, the sheath in the stone's colour
        tube(pose, collector, false, 0.022F * breath, length, scroll, ARGB.color(255, mixWhite(state.colour, 0.55F)));
        tube(pose, collector, true, 0.065F * breath, length, scroll, ARGB.color(90, state.colour));
        pose.popPose();
    }

    private static int mixWhite(int rgb, float t) {
        return ARGB.color((int) Mth.lerp(t, ARGB.red(rgb), 255), (int) Mth.lerp(t, ARGB.green(rgb), 255), (int) Mth.lerp(t, ARGB.blue(rgb), 255));
    }

    /** A square tube of radius {@code r} along +y. */
    static void tube(PoseStack pose, SubmitNodeCollector collector, boolean translucent, float r, float length, float scroll, int colour) {
        collector.submitCustomGeometry(pose, RenderTypes.beaconBeam(TEXTURE, translucent), (last, buffer) -> {
            float[][] c = {{-r, -r}, {r, -r}, {r, r}, {-r, r}};
            for (int i = 0; i < 4; i++) {
                float[] a = c[i], b = c[(i + 1) % 4];
                vertex(last, buffer, colour, a[0], length, a[1], 0, scroll + length);
                vertex(last, buffer, colour, a[0], 0, a[1], 0, scroll);
                vertex(last, buffer, colour, b[0], 0, b[1], 1, scroll);
                vertex(last, buffer, colour, b[0], length, b[1], 1, scroll + length);
            }
        });
    }

    private static void vertex(PoseStack.Pose pose, VertexConsumer buffer, int colour, float x, float y, float z, float u, float v) {
        buffer.addVertex(pose, x, y, z).setColor(colour).setUv(u, v).setOverlay(OverlayTexture.NO_OVERLAY).setLight(15728880).setNormal(pose, 0, 1, 0);
    }

    /** The beam reaches two blocks over and two up from its pylon. */
    @Override
    public AABB getRenderBoundingBox(Waystones.PylonBlockEntity pylon) {
        return new AABB(pylon.getBlockPos()).inflate(2.5, 2.0, 2.5);
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void register(EntityRenderersEvent.RegisterRenderers event) {
            event.registerBlockEntityRenderer(Waystones.PYLON_ENTITY.get(), PylonBeamRenderer::new);
        }
    }
}
