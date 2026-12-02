package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.people.Capling;
import com.mechanical.people.Caplings;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** Caplings on screen: one skin per cap colour, and a full-bright glow on the cap edge, the spots and the sparks in the eyes. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CaplingClient {
    private static final Identifier[] SKINS = new Identifier[Capling.VARIANTS];
    private static final RenderType[] GLOWS = new RenderType[Capling.VARIANTS];
    /** The model is drawn 21 units tall; this makes it about 0.65 block. */
    private static final float SCALE = 0.5F;

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Caplings.CAPLING.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(CaplingModel.LAYER, CaplingGeometry::capling);
    }

    private static Identifier skin(int v, String suffix) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/capling_" + v + suffix + ".png");
    }

    private static final class Renderer extends MobRenderer<Capling, CaplingModel.State, CaplingModel> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new CaplingModel(context.bakeLayer(CaplingModel.LAYER)), 0.2F);
            for (int v = 0; v < Capling.VARIANTS; v++) {
                SKINS[v] = skin(v, "");
                GLOWS[v] = RenderTypes.eyes(skin(v, "_glow"));
            }
            addLayer(new EyesLayer<CaplingModel.State, CaplingModel>(this) {
                @Override
                public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, CaplingModel.State state, float yRot, float xRot) {
                    collector.order(1).submitModel(getParentModel(), state, poseStack, renderType(state), light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                }

                private RenderType renderType(CaplingModel.State state) {
                    return GLOWS[state.variant];
                }

                @Override
                public RenderType renderType() {
                    return GLOWS[0];
                }
            });
        }

        @Override
        public CaplingModel.State createRenderState() {
            return new CaplingModel.State();
        }

        @Override
        public void extractRenderState(Capling capling, CaplingModel.State state, float partialTicks) {
            super.extractRenderState(capling, state, partialTicks);
            state.variant = capling.variant();
            state.happy = capling.happy();
        }

        @Override
        protected void scale(CaplingModel.State state, PoseStack poseStack) {
            poseStack.scale(SCALE, SCALE, SCALE);
        }

        @Override
        public Identifier getTextureLocation(CaplingModel.State state) {
            return SKINS[state.variant];
        }
    }

    private CaplingClient() {}
}
