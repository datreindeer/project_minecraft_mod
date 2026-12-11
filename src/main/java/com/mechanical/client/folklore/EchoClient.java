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
 * The Echo on the client: a warden of light drawn see-through (no depth, lit by himself), with an additive glow layer
 * (eyes, hands, spear head, crest and edges). He fades in as he comes and out as he goes ({@link Echo#fading}). Boxes and
 * skins: scripts/gen_echo.py (EchoGeometry); the motion here: floating with the spear upright, the cloak and the mist
 * tails he has for legs streaming and rippling behind.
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
        /** Strands of mist (gen_echo.py TAILS, CWISPS), each SEGS segments: [strand][segment]. */
        private static final int TAILS = 3, CWISPS = 3, SEGS = 3;
        private final ModelPart hover, head, rightArm, leftArm, spear;
        private final ModelPart[] cloak = new ModelPart[3];
        private final ModelPart[][] tails = new ModelPart[TAILS + CWISPS][SEGS];

        Model(ModelPart root) {
            // see-through, lit by himself and drawing no depth, so every part of him shows through the rest
            super(root, RenderTypes::entityTranslucentEmissive);
            hover = root.getChild("hover");
            ModelPart body = hover.getChild("body");
            head = hover.getChild("head");
            rightArm = hover.getChild("right_arm");
            leftArm = hover.getChild("left_arm");
            spear = rightArm.getChild("spear");
            cloak[0] = body.getChild("cloak0");
            for (int i = 1; i < 3; i++) cloak[i] = cloak[i - 1].getChild("cloak" + i);
            ModelPart skirt = body.getChild("skirt");
            for (int s = 0; s < TAILS + CWISPS; s++) {
                ModelPart prev = s < TAILS ? skirt : cloak[2];
                String name = s < TAILS ? "tail" + s : "cwisp" + (s - TAILS);
                for (int k = 0; k < SEGS; k++) prev = tails[s][k] = prev.getChild(name + "_" + k);
            }
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float t = s.ageInTicks, spd = Math.min(s.walkAnimationSpeed, 1.0F), swing = Mth.cos(s.walkAnimationPos * 0.6662F) * spd;
            // floating a little over the ground, drifting up and down and leaning into his walk
            hover.y += Mth.sin(t * 0.05F) * 0.7F - 2.5F;
            hover.xRot = 0.08F * spd;
            head.yRot = Mth.clamp(s.yRot, -60.0F, 60.0F) * Mth.DEG_TO_RAD;
            head.xRot = s.xRot * Mth.DEG_TO_RAD;
            // the spear upright at his side, the left arm swinging
            rightArm.xRot = -0.35F + 0.05F * swing;
            rightArm.zRot = 0.06F;
            spear.xRot = -rightArm.xRot;
            spear.zRot = -rightArm.zRot;
            leftArm.xRot = 0.5F * swing + Mth.sin(t * 0.04F) * 0.04F;
            leftArm.zRot = -0.08F;
            // the cloak lifts a little behind him as he walks and sways like something under water
            for (int i = 0; i < 3; i++) {
                cloak[i].xRot += 0.12F * spd + Mth.sin(t * 0.07F - i * 0.8F) * 0.06F;
                cloak[i].zRot = Mth.sin(t * 0.05F - i * 0.9F) * 0.05F * (i + 1);
            }
            // the mist tails stream back as he goes and ripple, a wave running down each one
            for (int j = 0; j < TAILS + CWISPS; j++)
                for (int k = 0; k < SEGS; k++) {
                    float ph = t * 0.11F - k * 1.1F + j * 1.7F;
                    tails[j][k].xRot += (0.18F + 0.06F * k) * spd + Mth.sin(ph) * 0.09F * (k + 1);
                    tails[j][k].zRot = Mth.sin(ph * 0.8F + 0.6F) * 0.08F * (k + 1);
                }
        }
    }

    private static final class Renderer extends MobRenderer<Echo, State, Model> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(LAYER)), 0.0F);
            // additive light: eyes, hands, crest, spear head and edges stay bright however dark the dusk
            RenderType glow = RenderTypes.energySwirl(GLOW, 0.0F, 0.0F);
            addLayer(new RenderLayer<State, Model>(this) {
                @Override
                public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State state, float yRot, float xRot) {
                    collector.order(1).submitModel(getParentModel(), state, pose, glow, light, OverlayTexture.NO_OVERLAY,
                            ARGB.colorFromFloat(1.0F, state.alpha, state.alpha, state.alpha), null, state.outlineColor);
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
