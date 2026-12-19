package com.mechanical.client.ritual.boss;

import com.mechanical.Mechanical;
import com.mechanical.ritual.boss.Stonehewn;
import com.mechanical.ritual.boss.StonehewnBoulder;
import com.mechanical.ritual.boss.StonehewnImp;
import com.mechanical.ritual.boss.StonehewnPillar;
import com.mechanical.ritual.boss.StonehewnSetup;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Stonehewn and its brood on screen (ritual.boss.Stonehewn). Boxes and skins: scripts/gen_stonehewn.py. One model for
 * every level: buried in rubble at I, armour until it sheds it, wings from IV, the core flaring in the Heartstone phase.
 * Every tell has its pose: a raised foot (raised fists, buried), a boulder held overhead, arms raised to call imps or
 * rocks, a crouch with wings spread before the Dive Slam.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class StonehewnClient {
    static final ModelLayerLocation BOSS = layer("stonehewn"), PILLAR = layer("stonehewn_pillar"), IMP = layer("stonehewn_imp"),
            BOULDER = layer("stonehewn_boulder");

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(id(name), "main");
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, path);
    }

    private static Identifier tex(String name) {
        return id("textures/entity/ritual/" + name + ".png");
    }

    /** 0 before {@code a}, 1 after {@code b}, smooth between. */
    static float up(float t, float a, float b) {
        float x = Mth.clamp((t - a) / (b - a), 0, 1);
        return x * x * (3 - 2 * x);
    }

    /** Rises over a..b, holds, falls over c..d. */
    static float env(float t, float a, float b, float c, float d) {
        return up(t, a, b) * (1 - up(t, c, d));
    }

    // ------------------------------------------------------------------ the Stonehewn

    public static class State extends LivingEntityRenderState {
        int level = 1, action;
        float time;
        boolean armour = true, heart;
    }

    static class Model extends EntityModel<State> {
        private final ModelPart body, core, plate, head, jaw, rubble;
        private final ModelPart[] arm = new ModelPart[2], fore = new ModelPart[2], pauldron = new ModelPart[2], leg = new ModelPart[2],
                wing = new ModelPart[2], tip = new ModelPart[2];
        private final ModelPart[][] finger = new ModelPart[2][3];

        Model(ModelPart root) {
            super(root, RenderTypes::entityCutout);
            body = root.getChild("body");
            core = body.getChild("core");
            plate = body.getChild("chest_plate");
            head = body.getChild("head");
            jaw = head.getChild("jaw");
            rubble = root.getChild("rubble");
            for (int i = 0; i < 2; i++) {
                String side = i == 0 ? "left" : "right";
                arm[i] = body.getChild(side + "_arm");
                fore[i] = arm[i].getChild(side + "_fore");
                pauldron[i] = arm[i].getChild(side + "_pauldron");
                leg[i] = root.getChild(side + "_leg");
                wing[i] = body.getChild(side + "_wing");
                tip[i] = wing[i].getChild(side + "_wing_tip");
                for (int f = 0; f < 3; f++) finger[i][f] = tip[i].getChild(side + "_finger_" + f);
            }
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            boolean buried = s.level == 1;
            float t = s.time, age = s.ageInTicks, walk = Math.min(1, s.walkAnimationSpeed);
            rubble.visible = buried;
            plate.visible = s.armour;
            for (int i = 0; i < 2; i++) {
                leg[i].visible = !buried;
                pauldron[i].visible = s.armour;
                wing[i].visible = s.level >= 4;
            }
            // breathing stone, the head following its prey
            if (buried) body.y += 11;
            body.y += Mth.sin(age * 0.05F) * 0.3F;
            head.yRot = Mth.clamp(s.yRot, -40, 40) * Mth.DEG_TO_RAD;
            head.xRot = s.xRot * Mth.DEG_TO_RAD * 0.4F;
            jaw.xRot = 0.04F + Mth.sin(age * 0.03F) * 0.02F;
            // the core: hidden under the plate, it grows at V and blazes when the Heartstone is open
            float pulse = 1 + Mth.sin(age * (s.heart ? 0.35F : 0.12F)) * 0.08F;
            float c = (s.level >= 5 && !s.armour ? 1.45F : 1.0F) * (s.action == Stonehewn.STUNNED ? 1.4F : 1.0F) * pulse;
            core.xScale = core.yScale = c;
            // walking: heavy steps, the body rolling from side to side, arms swinging
            float stride = Mth.cos(s.walkAnimationPos * 0.45F);
            for (int i = 0; i < 2; i++) {
                float sg = i == 0 ? 1 : -1;
                leg[i].xRot = stride * 0.55F * walk * sg;
                arm[i].xRot = -stride * 0.3F * walk * sg + Mth.sin(age * 0.05F + i) * 0.03F;
                if (buried) { // fists resting on the rubble
                    arm[i].xRot -= 0.35F;
                    arm[i].zRot -= 0.5F * sg;
                    fore[i].xRot -= 0.3F;
                }
                wing[i].zRot -= Mth.sin(age * 0.04F) * 0.04F * sg;
            }
            body.zRot += stride * 0.05F * walk;
            switch (s.action) {
                case Stonehewn.STOMP -> stomp(t, buried);
                case Stonehewn.THROW -> {
                    float lift = env(t, 0, 10, Stonehewn.THROW_TELL, Stonehewn.THROW_TELL + 5), hurl = env(t, Stonehewn.THROW_TELL, Stonehewn.THROW_TELL + 3,
                            Stonehewn.THROW_TELL + 4, Stonehewn.THROW_END);
                    arms(-2.9F * lift - 1.0F * hurl, 0.15F * lift, -0.35F * lift);
                    body.xRot += -0.15F * lift + 0.3F * hurl;
                    head.xRot -= 0.25F * lift;
                }
                case Stonehewn.CALL -> {
                    float raise = env(t, 0, 8, Stonehewn.CALL_TELL, Stonehewn.CALL_TELL + 3), slam = env(t, Stonehewn.CALL_TELL, Stonehewn.CALL_TELL + 2,
                            Stonehewn.CALL_TELL + 4, Stonehewn.CALL_END);
                    arms(-1.2F * raise - 1.0F * slam, 1.0F * raise, -0.2F);
                    head.xRot -= 0.45F * raise;
                    jaw.xRot += 0.5F * raise;
                    body.xRot += 0.35F * slam;
                }
                case Stonehewn.ROCKS -> {
                    float raise = env(t, 0, 8, Stonehewn.ROCKS_TELL, Stonehewn.ROCKS_TELL + 4);
                    float shake = Mth.sin(age * 2.2F) * 0.05F * raise;
                    arms(-2.7F * raise + shake, 0.3F * raise, -0.2F * raise);
                    head.xRot -= 0.5F * raise;
                    jaw.xRot += 0.45F * raise;
                    body.zRot += shake;
                    float slam = env(t, Stonehewn.ROCKS_TELL, Stonehewn.ROCKS_TELL + 3, Stonehewn.ROCKS_TELL + 5, Stonehewn.ROCKS_END);
                    arms(-0.9F * slam, 0, 0);
                    body.xRot += 0.3F * slam;
                }
                case Stonehewn.SHED -> {
                    float w = env(t, 0, 4, Stonehewn.SHED_END - 6, Stonehewn.SHED_END);
                    body.zRot += Mth.sin(age * 1.6F) * 0.08F * w;
                    head.xRot -= 0.5F * w;
                    jaw.xRot += 0.6F * w;
                    arms(0.2F * w, 0.7F * w, 0);
                }
                case Stonehewn.LEAP -> {
                    float crouch = up(t, 0, Stonehewn.LEAP_TELL);
                    body.y += 3 * crouch;
                    body.xRot += 0.3F * crouch;
                    arms(0.7F * crouch, 0.2F * crouch, 0);
                    spread(1.0F * crouch, age);
                    for (ModelPart l : leg) l.xRot -= 0.4F * crouch;
                }
                case Stonehewn.AIR -> {
                    spread(1.1F, age * 3);
                    arms(-1.6F, 0.3F, -0.4F);
                    for (ModelPart l : leg) l.xRot -= 0.7F;
                    body.xRot += 0.2F;
                }
                case Stonehewn.SLAM -> {
                    float w = env(t, 0, 1, 4, Stonehewn.SLAM_END);
                    body.y += 3 * w;
                    body.xRot += 0.45F * w;
                    arms(-1.3F * w, 0.25F * w, 0);
                    spread(0.6F * w, age);
                }
                case Stonehewn.STUNNED -> { // slumped, its core blazing open
                    float w = up(t, 0, 8);
                    body.xRot += 0.35F * w;
                    head.xRot += 0.5F * w;
                    jaw.xRot += 0.35F * w;
                    arms(-0.4F * w, 0.25F * w, 0.2F * w);
                    body.y += 2 * w;
                    spread(-0.3F * w, age);
                }
                case Stonehewn.RISE -> {
                    float w = env(t, 0, 8, 22, 30);
                    head.xRot -= 0.6F * w;
                    jaw.xRot += 0.6F * w;
                    arms(-0.6F * w, 1.0F * w, 0);
                    spread(0.9F * w, age);
                }
                default -> {}
            }
        }

        /** Both arms: raised forward ({@code raise} &lt; 0 up), spread out sideways, the forearm bent. */
        private void arms(float raise, float out, float bend) {
            for (int i = 0; i < 2; i++) {
                float sg = i == 0 ? 1 : -1;
                arm[i].xRot += raise;
                arm[i].zRot -= out * sg;
                fore[i].xRot += bend;
            }
        }

        /** Wings opened wide ({@code w} 1) with a beat. */
        private void spread(float w, float beat) {
            for (int i = 0; i < 2; i++) {
                float sg = i == 0 ? 1 : -1;
                wing[i].zRot += (0.55F + Mth.sin(beat * 0.3F) * 0.15F) * w * sg;
                wing[i].yRot += 0.3F * w * sg;
                tip[i].zRot += 0.35F * w * sg;
                for (int f = 1; f < 3; f++) finger[i][f].zRot += 0.12F * f * w * sg; // the fingers fan wider as it opens
            }
        }

        private void stomp(float t, boolean buried) {
            int tell = Stonehewn.STOMP_TELL;
            float raise = up(t, 0, tell - 4) * (1 - up(t, tell - 1, tell));
            float down = env(t, tell - 1, tell, tell + 3, Stonehewn.STOMP_END);
            if (buried) { // both fists overhead, then hammered into the rubble
                arms(-2.6F * raise - 0.9F * down, 0.2F * raise, -0.4F * raise);
                head.xRot -= 0.3F * raise;
                body.xRot += 0.3F * down;
                jaw.xRot += 0.4F * raise;
                return;
            }
            leg[1].xRot -= 1.1F * raise;
            leg[1].z -= 2 * raise;
            body.zRot -= 0.12F * raise;
            body.xRot -= 0.1F * raise - 0.15F * down;
            arms(0.15F * raise - 0.5F * down, 0.4F * raise, 0);
            jaw.xRot += 0.3F * raise;
        }
    }

    static class Renderer extends MobRenderer<Stonehewn, State, Model> {
        private static final Identifier SKIN = tex("stonehewn");
        private static final RenderType GLOW = RenderTypes.eyes(tex("stonehewn_glow"));

        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(BOSS)), 1.0F);
            addLayer(new EyesLayer<>(this) {
                @Override
                public RenderType renderType() {
                    return GLOW;
                }
            });
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public Identifier getTextureLocation(State state) {
            return SKIN;
        }

        @Override
        public void extractRenderState(Stonehewn boss, State state, float partial) {
            super.extractRenderState(boss, state, partial);
            state.level = boss.ritualLevel();
            state.action = boss.action();
            state.time = boss.clientActionTime(partial);
            state.armour = boss.armour();
            state.heart = boss.heart();
        }
    }

    // ------------------------------------------------------------------ the imps and gargoyles

    public static class ImpState extends LivingEntityRenderState {
        boolean elite;
    }

    static class ImpModel extends EntityModel<ImpState> {
        private final ModelPart body, head;
        private final ModelPart[] wing = new ModelPart[2], legs = new ModelPart[4];

        ImpModel(ModelPart root) {
            super(root, RenderTypes::entityCutout);
            body = root.getChild("body");
            head = body.getChild("head");
            wing[0] = body.getChild("left_wing");
            wing[1] = body.getChild("right_wing");
            String[] names = {"left_front_leg", "right_front_leg", "left_hind_leg", "right_hind_leg"};
            for (int i = 0; i < 4; i++) legs[i] = root.getChild(names[i]);
        }

        @Override
        public void setupAnim(ImpState s) {
            super.setupAnim(s);
            float walk = Math.min(1, s.walkAnimationSpeed), p = s.walkAnimationPos * 0.9F;
            head.yRot = Mth.clamp(s.yRot, -50, 50) * Mth.DEG_TO_RAD;
            head.xRot = s.xRot * Mth.DEG_TO_RAD;
            for (int i = 0; i < 4; i++) legs[i].xRot = Mth.cos(p + (i == 0 || i == 3 ? 0 : Mth.PI)) * 0.9F * walk;
            body.y += Math.abs(Mth.sin(p)) * -0.6F * walk;
            for (int i = 0; i < 2; i++) {
                wing[i].visible = s.elite;
                wing[i].zRot += Mth.sin(s.ageInTicks * (walk > 0.2F ? 0.9F : 0.15F)) * 0.35F * (i == 0 ? -1 : 1);
            }
        }
    }

    static class ImpRenderer extends MobRenderer<StonehewnImp, ImpState, ImpModel> {
        private static final Identifier SKIN = tex("stonehewn_imp");
        private static final RenderType GLOW = RenderTypes.eyes(tex("stonehewn_imp_glow"));

        ImpRenderer(EntityRendererProvider.Context context) {
            super(context, new ImpModel(context.bakeLayer(IMP)), 0.35F);
            addLayer(new EyesLayer<>(this) {
                @Override
                public RenderType renderType() {
                    return GLOW;
                }
            });
        }

        @Override
        public ImpState createRenderState() {
            return new ImpState();
        }

        @Override
        public Identifier getTextureLocation(ImpState state) {
            return SKIN;
        }

        @Override
        public void extractRenderState(StonehewnImp imp, ImpState state, float partial) {
            super.extractRenderState(imp, state, partial);
            state.elite = imp.elite();
        }
    }

    // ------------------------------------------------------------------ pillars and boulders: plain models, drawn by hand

    static class Plain extends EntityModel<EntityRenderState> {
        Plain(ModelPart root) {
            super(root, RenderTypes::entityCutout);
        }
    }

    public static class PillarState extends EntityRenderState {
        float yaw, fall;
        int hits;
    }

    static class PillarRenderer extends EntityRenderer<StonehewnPillar, PillarState> {
        private static final RenderType BODY = RenderTypes.entityCutout(tex("stonehewn_pillar")), GLOW = RenderTypes.eyes(tex("stonehewn_pillar_glow"));
        private final Plain model;

        PillarRenderer(EntityRendererProvider.Context context) {
            super(context);
            model = new Plain(context.bakeLayer(PILLAR));
            shadowRadius = 0.7F;
        }

        @Override
        public PillarState createRenderState() {
            return new PillarState();
        }

        /** Lying down it reaches far past its standing box. */
        @Override
        protected boolean affectedByCulling(StonehewnPillar pillar) {
            return !pillar.falling();
        }

        @Override
        public void extractRenderState(StonehewnPillar pillar, PillarState state, float partial) {
            super.extractRenderState(pillar, state, partial);
            state.yaw = pillar.getYRot();
            state.fall = pillar.fall(partial);
            state.hits = pillar.hits();
        }

        @Override
        public void submit(PillarState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            pose.pushPose();
            pose.rotateDegrees(Axis.YP, 180 - state.yaw);
            // each blow loosens it: it rocks, more with every crack; then it goes over towards the Stonehewn
            float rock = state.fall > 0 ? 0 : Mth.sin(state.ageInTicks * 0.9F) * 0.6F * state.hits;
            pose.rotateDegrees(Axis.XP, -90 * state.fall + rock);
            pose.scale(-1, -1, 1);
            pose.translate(0, EntityModel.MODEL_Y_OFFSET, 0);
            collector.submitModel(model, state, pose, BODY, state.lightCoords, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
            float glow = 0.6F + 0.4F * Math.min(1, state.hits / (float) StonehewnPillar.HITS + state.fall);
            int g = Mth.floor(glow * 255);
            collector.order(1).submitModel(model, state, pose, GLOW, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    0xFF000000 | g << 16 | g << 8 | g, null, state.outlineColor);
            pose.popPose();
            super.submit(state, pose, collector, camera);
        }
    }

    public static class BoulderState extends EntityRenderState {
        float size, spin;
    }

    static class BoulderRenderer extends EntityRenderer<StonehewnBoulder, BoulderState> {
        private static final RenderType BODY = RenderTypes.entityCutout(tex("stonehewn_boulder")), GLOW = RenderTypes.eyes(tex("stonehewn_boulder_glow"));
        private final Plain model;

        BoulderRenderer(EntityRendererProvider.Context context) {
            super(context);
            model = new Plain(context.bakeLayer(BOULDER));
            shadowRadius = 0.5F;
        }

        @Override
        public BoulderState createRenderState() {
            return new BoulderState();
        }

        @Override
        public void extractRenderState(StonehewnBoulder boulder, BoulderState state, float partial) {
            super.extractRenderState(boulder, state, partial);
            state.size = boulder.size();
            state.spin = boulder.held() ? 0 : (boulder.tickCount + partial) * 14;
        }

        @Override
        public void submit(BoulderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            pose.pushPose();
            pose.translate(0, 0.45F * state.size, 0);
            pose.rotateDegrees(Axis.XP, state.spin);
            pose.rotateDegrees(Axis.ZP, state.spin * 0.6F);
            pose.scale(-state.size, -state.size, state.size);
            collector.submitModel(model, state, pose, BODY, state.lightCoords, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
            collector.order(1).submitModel(model, state, pose, GLOW, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1, null, state.outlineColor);
            pose.popPose();
            super.submit(state, pose, collector, camera);
        }
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(StonehewnSetup.STONEHEWN.get(), Renderer::new);
        event.registerEntityRenderer(StonehewnSetup.IMP.get(), ImpRenderer::new);
        event.registerEntityRenderer(StonehewnSetup.PILLAR.get(), PillarRenderer::new);
        event.registerEntityRenderer(StonehewnSetup.BOULDER.get(), BoulderRenderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(BOSS, StonehewnGeometry::stonehewn);
        event.registerLayerDefinition(PILLAR, StonehewnGeometry::pillar);
        event.registerLayerDefinition(IMP, StonehewnGeometry::imp);
        event.registerLayerDefinition(BOULDER, StonehewnGeometry::boulder);
    }

    private StonehewnClient() {}
}
