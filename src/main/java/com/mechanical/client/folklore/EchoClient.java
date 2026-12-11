package com.mechanical.client.folklore;

import com.mechanical.Mechanical;
import com.mechanical.folklore.Echo;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Echo on the client: a warden of light drawn see-through, lit by his own glow, with a full-bright glow layer (eyes,
 * hands, spear head, crest and edges). He fades in as he comes and out as he goes ({@link Echo#fading}). Boxes and skins:
 * scripts/gen_echo.py (EchoGeometry); the motion here: a slow walk with the spear upright, the cloak swaying behind.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class EchoClient {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(Identifier.fromNamespaceAndPath(Mechanical.MODID, "echo"), "main");
    private static final Identifier SKIN = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/echo.png");
    private static final Identifier GLOW = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/echo_glow.png");

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(Echo.ECHO.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, EchoGeometry::echo);
    }

    public static class State extends LivingEntityRenderState {
        /** How much of him is there: 0 gone to 1 whole. */
        public float alpha = 1;
    }

    static final class Model extends EntityModel<State> {
        private final ModelPart hover, head, rightArm, leftArm, spear, rightLeg, leftLeg;
        private final ModelPart[] cloak = new ModelPart[4];

        Model(ModelPart root) {
            super(root, RenderTypes::entityTranslucent);
            hover = root.getChild("hover");
            ModelPart body = hover.getChild("body");
            head = hover.getChild("head");
            rightArm = hover.getChild("right_arm");
            leftArm = hover.getChild("left_arm");
            spear = rightArm.getChild("spear");
            rightLeg = hover.getChild("right_leg");
            leftLeg = hover.getChild("left_leg");
            cloak[0] = body.getChild("cloak0");
            for (int i = 1; i < 4; i++) cloak[i] = cloak[i - 1].getChild("cloak" + i);
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks, spd = Math.min(s.walkAnimationSpeed, 1.0F), swing = Mth.cos(s.walkAnimationPos * 0.6662F) * spd;
            hover.y += Mth.sin(t * 0.05F) * 0.6F - 1.0F; // a hand's breadth over the ground, drifting
            head.yRot = Mth.clamp(s.yRot, -60.0F, 60.0F) * Mth.DEG_TO_RAD;
            head.xRot = s.xRot * Mth.DEG_TO_RAD;
            // slow, measured steps; the legs are half mist and swing little
            rightLeg.xRot = 0.45F * swing;
            leftLeg.xRot = -0.45F * swing;
            // the spear upright at his side, the left arm swinging
            rightArm.xRot = -0.35F + 0.05F * swing;
            rightArm.zRot = 0.06F;
            spear.xRot = -rightArm.xRot;
            spear.zRot = -rightArm.zRot;
            leftArm.xRot = 0.5F * swing + Mth.sin(t * 0.04F) * 0.04F;
            leftArm.zRot = -0.08F;
            // the cloak lifts a little behind him as he walks and sways like something under water
            for (int i = 0; i < 4; i++) {
                cloak[i].xRot += 0.12F * spd + Mth.sin(t * 0.07F - i * 0.8F) * 0.06F;
                cloak[i].zRot = Mth.sin(t * 0.05F - i * 0.9F) * 0.05F * (i + 1);
            }
        }
    }

    private static final class Renderer extends MobRenderer<Echo, State, Model> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(LAYER)), 0.0F);
            RenderType glow = RenderTypes.entityTranslucentEmissive(GLOW);
            addLayer(new RenderLayer<State, Model>(this) {
                @Override
                public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State state, float yRot, float xRot) {
                    collector.order(1).submitModel(getParentModel(), state, pose, glow, light, OverlayTexture.NO_OVERLAY,
                            ARGB.white(state.alpha), null, state.outlineColor);
                }
            });
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public void extractRenderState(Echo echo, State state, float partialTicks) {
            super.extractRenderState(echo, state, partialTicks);
            float in = Math.min(1.0F, (echo.tickCount + partialTicks) / 30.0F);
            float out = echo.fading() <= 0 ? 1.0F : Math.max(0.0F, 1.0F - (echo.fading() + partialTicks) / Echo.FADE_TICKS);
            state.alpha = in * out;
        }

        @Override
        protected int getModelTint(State state) {
            return ARGB.white(state.alpha);
        }

        /** His own light: never dark. */
        @Override
        protected int getBlockLightLevel(Echo echo, BlockPos pos) {
            return 15;
        }

        @Override
        public Identifier getTextureLocation(State state) {
            return SKIN;
        }
    }

    private EchoClient() {}
}
