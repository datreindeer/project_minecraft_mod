package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.rift.RiftLift;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.Model;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Unit;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Draws the chain lift's cage and the chain it hangs by (RiftLiftGeometry, scripts/gen_rift_lift.py). */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class RiftLiftClient {
    private static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "rift_lift"), "main");
    private static final Identifier TEXTURE = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/rift_lift.png");

    private static boolean riding;

    /** The game says "press Shift to dismount" when you get on; here that is not so, so say what is. */
    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        boolean now = mc.player != null && mc.player.getVehicle() instanceof RiftLift.Car;
        if (now && !riding) mc.gui.hud.setOverlayMessage(Component.translatable("message.mechanical.rift.lift_ride"), false);
        riding = now;
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(RiftLift.CAR.get(), Cage::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, RiftLiftGeometry::cage);
    }

    private static final class Cage extends EntityRenderer<RiftLift.Car, EntityRenderState> {
        private final Model.Simple model;

        Cage(EntityRendererProvider.Context context) {
            super(context);
            model = new Model.Simple(context.bakeLayer(LAYER), RenderTypes::entityCutout);
        }

        @Override
        public EntityRenderState createRenderState() {
            return new EntityRenderState();
        }

        /** The chain stands far above the cage's own little box: never culled by it. */
        @Override
        protected boolean affectedByCulling(RiftLift.Car car) {
            return false;
        }

        @Override
        public void submit(EntityRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            pose.pushPose();
            pose.scale(-1.0F, -1.0F, 1.0F); // model y points down
            collector.submitModel(model, Unit.INSTANCE, pose, TEXTURE, state.lightCoords, OverlayTexture.NO_OVERLAY, state.outlineColor);
            pose.popPose();
            super.submit(state, pose, collector, camera);
        }
    }

    private RiftLiftClient() {}
}
