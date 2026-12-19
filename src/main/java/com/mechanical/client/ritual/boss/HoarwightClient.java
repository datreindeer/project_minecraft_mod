package com.mechanical.client.ritual.boss;

import java.util.function.Function;

import com.mechanical.Mechanical;
import com.mechanical.ritual.boss.Hoarwight;
import com.mechanical.ritual.boss.HoarwightBoss;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Hoarwight on the client (ritual.boss.Hoarwight). Geometry and the four textures: scripts/gen_hoarwight.py.
 * Per level: chains to the floor on I-III; broken chain stubs, ice antlers and spiked ice pauldrons from IV; a crown of
 * ice spikes, spikes from the back and a light from within (the core layer) at V. The ice heart in its chest and its
 * throat light up as Frost Breath winds up. Every move has its own pose, blended in over {@link Hoarwight#BLEND} ticks.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class HoarwightClient {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(id("hoarwight"), "main");
    private static final Identifier SKIN = id("textures/entity/ritual/hoarwight.png");
    private static final RenderType EYES = RenderTypes.eyes(id("textures/entity/ritual/hoarwight_glow.png")),
            BREATH = RenderTypes.eyes(id("textures/entity/ritual/hoarwight_breath.png")),
            CORE = RenderTypes.eyes(id("textures/entity/ritual/hoarwight_core.png"));

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, path);
    }

    static class State extends LivingEntityRenderState {
        int level = 1, action, lastAction;
        float blend = 1, time, breath;
    }

    static class Model extends EntityModel<State> {
        private final ModelPart hips, torso, head, jaw, cape, tabard, crownPoints, iceCrown, backSpikes, waistChain;
        private final ModelPart[] arm = new ModelPart[2], forearm = new ModelPart[2], thigh = new ModelPart[2], shin = new ModelPart[2],
                chain = new ModelPart[2], tether = new ModelPart[2], chainStake = new ModelPart[2], tetherStake = new ModelPart[2], stub = new ModelPart[2], antler = new ModelPart[2], frost = new ModelPart[2], pauldron = new ModelPart[2];
        private final float[] armX = new float[2], armZ = new float[2];

        Model(ModelPart root) {
            super(root);
            Function<String, ModelPart> p = root.createPartLookup()::apply;
            hips = p.apply("hips");
            torso = p.apply("torso");
            head = p.apply("head");
            jaw = p.apply("jaw");
            cape = p.apply("cape");
            tabard = p.apply("tabard");
            crownPoints = p.apply("crown_points");
            iceCrown = p.apply("ice_crown");
            backSpikes = p.apply("back_spikes");
            waistChain = p.apply("waist_chain");
            for (int i = 0; i < 2; i++) {
                String s = i == 0 ? "left_" : "right_";
                arm[i] = p.apply(s + "arm");
                forearm[i] = p.apply(s + "forearm");
                thigh[i] = p.apply(s + "thigh");
                shin[i] = p.apply(s + "shin");
                chain[i] = p.apply(s + "chain");
                tether[i] = p.apply(s + "tether");
                chainStake[i] = p.apply(s + "chain_stake");
                tetherStake[i] = p.apply(s + "tether_stake");
                stub[i] = p.apply(s + "stub");
                antler[i] = p.apply(s + "antler");
                frost[i] = p.apply(s + "frost_pauldron");
                pauldron[i] = p.apply(s + "pauldron");
                armX[i] = arm[i].getInitialPose().xRot();
                armZ[i] = arm[i].getInitialPose().zRot();
            }
        }

        /** Which parts this level shows (kept in step with gen_hoarwight.py's shown()). */
        private void show(int level) {
            boolean bound = level < 4, truth = level >= 5;
            waistChain.visible = bound;
            for (int i = 0; i < 2; i++) {
                chain[i].visible = tether[i].visible = chainStake[i].visible = tetherStake[i].visible = bound;
                stub[i].visible = antler[i].visible = frost[i].visible = !bound;
            }
            crownPoints.visible = !truth;
            iceCrown.visible = backSpikes.visible = truth;
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            show(s.level);
            float t = s.ageInTicks;
            boolean bound = s.level < 4;
            // breathing, the jaw working, cloth stirring, the head following its prey
            // bound (kept in step with gen_hoarwight.py's BOUND, where the stakes stand): hunched on bent knees, glaring up
            torso.xRot += Mth.sin(t * 0.06F) * 0.025F + (bound ? 0.34F : 0.04F);
            head.xRot += Mth.sin(t * 0.06F + 0.8F) * 0.03F + (bound ? -0.12F : 0) + s.xRot * Mth.DEG_TO_RAD * 0.6F;
            if (bound) hips.y += 1.6F;
            head.yRot += Mth.clamp(s.yRot, -50, 50) * Mth.DEG_TO_RAD;
            jaw.xRot += (Mth.sin(t * 0.045F) * 0.5F + 0.5F) * 0.08F;
            cape.xRot += 0.04F + Mth.sin(t * 0.07F) * 0.035F + s.walkAnimationSpeed * 0.35F;
            tabard.xRot += Mth.sin(t * 0.09F + 1) * 0.03F;
            for (int i = 0; i < 2; i++) {
                float side = i == 0 ? -1 : 1; // + rolls an arm out from the body
                if (bound) { // the chains pull its arms down and out
                    arm[i].zRot += side * -0.18F;
                    arm[i].xRot += 0.25F;
                    thigh[i].xRot += -0.5F;
                    thigh[i].zRot += side * 0.12F;
                    shin[i].xRot += 0.8F;
                }
                stub[i].zRot += Mth.sin(t * 0.13F + i * 2) * 0.22F;
                stub[i].xRot += Mth.cos(t * 0.11F + i) * 0.18F + s.walkAnimationSpeed * 0.4F;
            }
            walk(s);
            pose(s, s.lastAction, 1 - s.blend, 1000);
            pose(s, s.action, s.blend, s.time);
            for (int i = 0; i < 2; i++) { // the pauldron turns back most of the arm's swing: it rides the shoulder, clear of the head
                pauldron[i].xRot -= (arm[i].xRot - armX[i]) * 0.4F;
                pauldron[i].zRot -= (arm[i].zRot - armZ[i]) * 0.8F;
            }
        }

        private void walk(State s) {
            float pos = s.walkAnimationPos * 0.55F, spd = Math.min(1, s.walkAnimationSpeed * 1.6F);
            if (spd < 0.01F) return;
            for (int i = 0; i < 2; i++) {
                float ph = i == 0 ? 0 : Mth.PI;
                thigh[i].xRot += Mth.cos(pos + ph) * 0.75F * spd;
                shin[i].xRot += Math.max(0, -Mth.sin(pos + ph)) * 0.8F * spd;
                arm[i].xRot += -Mth.cos(pos + ph) * 0.45F * spd;
                forearm[i].xRot -= 0.25F * spd;
            }
            hips.y += -Math.abs(Mth.sin(pos)) * 0.9F * spd; // heavy steps
            torso.yRot += Mth.sin(pos) * 0.06F * spd;
        }

        private static float ease(float x) {
            x = Mth.clamp(x, 0, 1);
            return x * x * (3 - 2 * x);
        }

        /** One move's pose on top of the rest, weighted w; t: ticks into it (large: the end of it, blending out). */
        private void pose(State s, int action, float w, float t) {
            if (w <= 0) return;
            switch (action) {
                case Hoarwight.SPIKES -> { // both fists up high, then a slam down at the floor as the spikes burst
                    float up = ease(t / 10), slam = ease((t - (Hoarwight.SPIKE_TELL - 4)) / 4);
                    for (int i = 0; i < 2; i++) {
                        arm[i].xRot += (-2.7F * up + 2.2F * slam) * w;
                        arm[i].zRot += (i == 0 ? 0.5F : -0.5F) * up * (1 - slam) * w;
                        forearm[i].xRot += (-0.35F * up + 0.1F * slam) * w;
                    }
                    torso.xRot += (-0.2F * up + 0.6F * slam) * w;
                    head.xRot += (-0.35F * up + 0.4F * slam) * w;
                    jaw.xRot += 0.35F * up * w;
                }
                case Hoarwight.BREATH_WIND -> { // rearing back, chest out, arms flung back, the jaw shut tight
                    float e = ease(t / 12);
                    torso.xRot -= 0.32F * e * w;
                    head.xRot -= 0.3F * e * w;
                    for (int i = 0; i < 2; i++) {
                        arm[i].xRot += 0.5F * e * w;
                        arm[i].zRot += (i == 0 ? -0.45F : 0.45F) * e * w;
                    }
                    jaw.xRot -= 0.05F * e * w;
                }
                case Hoarwight.BREATH -> { // thrown forward, jaw wide, the head sweeping a little
                    torso.xRot += 0.22F * w;
                    head.xRot += 0.12F * w;
                    head.yRot += Mth.sin(t * 0.3F) * 0.12F * w;
                    jaw.xRot += 0.85F * w;
                    for (int i = 0; i < 2; i++) arm[i].zRot += (i == 0 ? -0.3F : 0.3F) * w;
                }
                case Hoarwight.SUMMON -> { // one arm raised to call them up out of the snow
                    float e = ease(t / 10);
                    arm[1].xRot -= 2.9F * e * w;
                    arm[1].zRot -= 0.5F * e * w;
                    arm[0].zRot -= 0.5F * e * w;
                    head.xRot -= 0.3F * e * w;
                    jaw.xRot += 0.4F * e * w;
                }
                case Hoarwight.WALL -> { // arms out and forward, pushing the ice up
                    float e = ease(t / 8), push = ease((t - Hoarwight.WALL_TELL + 5) / 5);
                    for (int i = 0; i < 2; i++) {
                        arm[i].xRot += (-1.3F * e - 0.3F * push) * w;
                        arm[i].zRot += (i == 0 ? -0.6F : 0.6F) * e * w;
                        forearm[i].xRot += -0.4F * e * w;
                    }
                    torso.xRot += 0.25F * push * w;
                }
                case Hoarwight.CROUCH -> { // sinks on bent knees, arms swung back: the leap is coming
                    float e = ease(t / 14);
                    hips.y += 3.8F * e * w;
                    for (int i = 0; i < 2; i++) {
                        thigh[i].xRot -= 1.0F * e * w;
                        shin[i].xRot += 1.6F * e * w;
                        arm[i].xRot += 0.9F * e * w;
                    }
                    torso.xRot += 0.55F * e * w;
                    head.xRot -= 0.35F * e * w;
                }
                case Hoarwight.LEAP -> { // fists up, legs tucked, to come down on its prey
                    for (int i = 0; i < 2; i++) {
                        arm[i].xRot -= 2.5F * w;
                        arm[i].zRot += (i == 0 ? 0.5F : -0.5F) * w;
                        thigh[i].xRot -= 0.6F * w;
                        shin[i].xRot += 0.9F * w;
                    }
                    torso.xRot -= 0.1F * w;
                    jaw.xRot += 0.5F * w;
                }
                case Hoarwight.ROAR -> { // arms wide, head back, roaring, shaking
                    float e = ease(t / 8), shake = Mth.sin(t * 2.1F) * 0.03F;
                    for (int i = 0; i < 2; i++) {
                        arm[i].zRot += (i == 0 ? -1.2F : 1.2F) * e * w;
                        arm[i].xRot -= 0.4F * e * w;
                    }
                    torso.xRot += (-0.25F * e + shake) * w;
                    head.xRot -= 0.55F * e * w;
                    jaw.xRot += 0.95F * e * w;
                }
                case Hoarwight.WHITEOUT -> { // arms high and wide, calling the storm
                    float e = ease(t / 15);
                    for (int i = 0; i < 2; i++) {
                        arm[i].zRot += (i == 0 ? -2.1F : 2.1F) * e * w;
                        forearm[i].zRot += (i == 0 ? -0.3F : 0.3F) * e * w;
                    }
                    head.xRot -= 0.45F * e * w;
                    jaw.xRot += (0.55F + Mth.sin(t * 0.2F) * 0.1F) * e * w;
                    torso.xRot -= 0.12F * e * w;
                }
                default -> {}
            }
        }
    }

    /** The heart and throat as Frost Breath winds up, and at V the light from within, pulsing. */
    static class Lights extends RenderLayer<State, Model> {
        Lights(RenderLayerParent<State, Model> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State s, float yRot, float xRot) {
            if (s.isInvisible) return;
            if (s.breath > 0.01F) collector.order(1).submitModel(getParentModel(), s, pose, BREATH, LightCoordsUtil.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, ARGB.colorFromFloat(1, s.breath, s.breath, s.breath), null, s.outlineColor);
            if (s.level >= 5) {
                float g = 0.65F + 0.25F * Mth.sin(s.ageInTicks * 0.09F) + 0.1F * Mth.sin(s.ageInTicks * 0.31F);
                collector.order(1).submitModel(getParentModel(), s, pose, CORE, LightCoordsUtil.FULL_BRIGHT,
                        OverlayTexture.NO_OVERLAY, ARGB.colorFromFloat(1, g, g, g), null, s.outlineColor);
            }
        }
    }

    static class Renderer extends MobRenderer<Hoarwight, State, Model> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(LAYER)), 0.7F);
            addLayer(new RenderLayer<>(this) {
                @Override
                public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State s, float yRot, float xRot) {
                    if (!s.isInvisible) collector.order(1).submitModel(getParentModel(), s, pose, EYES, LightCoordsUtil.FULL_BRIGHT,
                            OverlayTexture.NO_OVERLAY, -1, null, s.outlineColor);
                }
            });
            addLayer(new Lights(this));
        }

        @Override
        public Identifier getTextureLocation(State state) {
            return SKIN;
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public void extractRenderState(Hoarwight entity, State state, float partial) {
            super.extractRenderState(entity, state, partial);
            state.level = entity.ritualLevel();
            state.action = entity.action();
            state.lastAction = entity.lastAction();
            state.blend = entity.blend(partial);
            state.time = entity.actionTime(partial);
            float b = 0;
            if (state.action == Hoarwight.BREATH_WIND) b = Mth.clamp(state.time / Hoarwight.BREATH_TELL, 0, 1);
            else if (state.action == Hoarwight.BREATH) b = 1;
            else if (state.lastAction == Hoarwight.BREATH) b = 1 - state.blend;
            state.breath = b * (0.85F + 0.15F * Mth.sin(state.ageInTicks * 0.8F));
        }
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(HoarwightBoss.HOARWIGHT.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, HoarwightGeometry::createBodyLayer);
    }

    private HoarwightClient() {}
}
