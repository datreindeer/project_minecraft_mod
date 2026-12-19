package com.mechanical.client.ritual.boss;

import com.mechanical.Mechanical;
import com.mechanical.ritual.boss.BarrowKing;
import com.mechanical.ritual.boss.BarrowKingMobs;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Barrow King on screen (ritual.boss.BarrowKing). Boxes and skins: scripts/gen_barrow_king.py. One model: the king,
 * and by level his throne (I-III), his lit sword (once he stands), his skeletal horse (IV); at V the crown's spikes grow.
 * Every tell has a pose: arms raised over the shaking ground, the sword arm drawn back, the head thrown back drawing
 * breath, the sword driven down at the bursting graves, the horse rearing, arms spread wide for the Call; kneeling when
 * the mound is sealed. The glowing grave slabs of the Call are drawn here too, where they lie.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class BarrowKingClient {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(id("barrow_king"), "main"), SLAB = new ModelLayerLocation(id("barrow_king_slab"), "main");
    private static final Identifier SKIN = id("textures/entity/ritual/barrow_king.png"), SLAB_SKIN = id("textures/entity/ritual/barrow_king_slab.png");
    private static final RenderType GLOW = RenderTypes.eyes(id("textures/entity/ritual/barrow_king_glow.png")),
            SLAB_GLOW = RenderTypes.eyes(id("textures/entity/ritual/barrow_king_slab_glow.png"));
    /** The horse is drawn smaller than the king's size would make it, so the rider fits under the ritual's lid. */
    static final float MOUNTED = 0.76F;

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, path);
    }

    static class State extends LivingEntityRenderState {
        int level = 1, action, lastAction, slabs;
        float blend = 1, time, lastTime, seat;
        boolean mounted;
        final double[][] slab = new double[2][3];
    }

    static class Model extends EntityModel<State> {
        private final ModelPart king, body, head, jaw, crown, cloak, sword, throne, horse, neck, horseHead, horseJaw, tail;
        private final ModelPart[] arm = new ModelPart[2], fore = new ModelPart[2], leg = new ModelPart[2], shin = new ModelPart[2],
                hoofUp = new ModelPart[4], hoofLow = new ModelPart[4], spikes;

        Model(ModelPart root) {
            super(root);
            king = root.getChild("king");
            body = king.getChild("body");
            head = body.getChild("head");
            jaw = head.getChild("jaw");
            crown = head.getChild("crown");
            cloak = body.getChild("cloak");
            for (int i = 0; i < 2; i++) {
                String s = i == 0 ? "right" : "left";
                arm[i] = body.getChild(s + "_arm");
                fore[i] = arm[i].getChild(s + "_forearm");
                leg[i] = king.getChild(s + "_leg");
                shin[i] = leg[i].getChild(s + "_shin");
            }
            sword = fore[0].getChild("right_hand").getChild("sword");
            spikes = crown.getAllParts().stream().filter(p -> p != crown).toArray(ModelPart[]::new);
            throne = root.getChild("throne");
            horse = root.getChild("horse");
            neck = horse.getChild("horse_neck");
            horseHead = neck.getChild("horse_head");
            horseJaw = horseHead.getChild("horse_jaw");
            tail = horse.getChild("horse_tail");
            String[] legs = {"right_front", "left_front", "right_back", "left_back"};
            for (int i = 0; i < 4; i++) {
                hoofUp[i] = horse.getChild("horse_" + legs[i] + "_leg");
                hoofLow[i] = hoofUp[i].getChild("horse_" + legs[i] + "_shin");
            }
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            boolean standing = s.seat < 1;
            throne.visible = s.level <= 3 && s.seat > 0; // left behind once he stands: it does not walk with him
            horse.visible = s.mounted;
            sword.visible = s.level >= 3 && standing;
            cloak.visible = s.seat < 0.5F;
            float t = s.ageInTicks, walk = s.walkAnimationPos, speed = Math.min(1, s.walkAnimationSpeed);
            // breathing, the cloak and the head moving a little
            body.xRot += Mth.sin(t * 0.06F) * 0.025F;
            head.yRot += Mth.clamp(s.yRot, -50, 50) * Mth.DEG_TO_RAD * 0.7F;
            head.xRot += s.xRot * Mth.DEG_TO_RAD * 0.5F;
            jaw.xRot += Math.max(0, Mth.sin(t * 0.045F)) * 0.08F;
            cloak.xRot += 0.04F + Mth.sin(t * 0.05F) * 0.04F + speed * 0.35F;
            if (s.level == 5) { // the true form: the crown's spikes grow
                for (ModelPart p : spikes) p.yScale = 1.35F + Mth.sin(t * 0.15F) * 0.05F;
                crown.xScale = crown.zScale = 1.06F;
            }
            if (s.mounted) mounted(s, walk, speed);
            else if (standing) walking(walk, speed * (1 - s.seat));
            if (s.seat > 0) seated(s.seat);
            pose(s, s.lastAction, 1 - s.blend, s.lastTime);
            pose(s, s.action, s.blend, s.time);
        }

        /** Hips on the seat, hands on the armrests, the head a little bowed. */
        private void seated(float w) {
            king.y += 3 * w;
            king.z += 1.5F * w;
            for (int i = 0; i < 2; i++) {
                float sd = i == 0 ? 1 : -1;
                leg[i].xRot += -1.5F * w;
                leg[i].zRot += 0.08F * sd * w;
                shin[i].xRot += 1.5F * w;
                arm[i].xRot += -0.5F * w;
                arm[i].zRot += 0.1F * sd * w;
                fore[i].xRot += -0.7F * w;
            }
            head.xRot += 0.15F * w;
        }

        private void walking(float walk, float speed) {
            for (int i = 0; i < 2; i++) {
                float swing = Mth.cos(walk * 0.6F + i * Mth.PI) * 0.9F * speed;
                leg[i].xRot += swing;
                shin[i].xRot += Math.max(0, -swing) * 0.8F;
                if (i == 1) arm[i].xRot -= swing * 0.6F;
            }
            arm[0].xRot += -0.35F;     // the sword held low and ready
            arm[0].zRot += 0.12F;
            fore[0].xRot += -0.5F;
            arm[1].zRot += -0.1F;
            body.xRot += 0.08F * speed;
        }

        /** In the saddle: legs round the horse's flanks; the horse gallops with his pace. */
        private void mounted(State s, float walk, float speed) {
            king.y -= 9.5F;
            king.z -= 0.5F;
            for (int i = 0; i < 2; i++) {
                float sd = i == 0 ? 1 : -1;
                leg[i].xRot += -1.0F;
                leg[i].zRot += 0.55F * sd;
                shin[i].xRot += 1.1F;
            }
            arm[0].xRot += -0.9F;
            fore[0].xRot += -0.4F;
            arm[1].xRot += -0.4F;
            fore[1].xRot += -0.6F;
            arm[1].zRot += -0.1F;
            float g = walk * 0.55F, bob = Mth.sin(g * 2) * speed;
            for (int i = 0; i < 4; i++) {
                float a = Mth.sin(g + (i < 2 ? 0 : 1.4F) + (i % 2) * 0.45F) * 0.75F * speed;
                hoofUp[i].xRot += a;
                hoofLow[i].xRot += Math.max(0, i < 2 ? -a : a) * 0.9F;
            }
            horse.y += bob * 0.8F;
            king.y += bob * 0.8F;
            neck.xRot += Mth.sin(g * 2 + 0.5F) * 0.08F * speed + Mth.sin(s.ageInTicks * 0.05F) * 0.03F;
            horseJaw.xRot += Math.max(0, Mth.sin(s.ageInTicks * 0.04F)) * 0.15F;
            tail.xRot += 0.2F * speed + Mth.sin(s.ageInTicks * 0.1F) * 0.06F;
            tail.yRot += Mth.sin(s.ageInTicks * 0.07F) * 0.12F;
        }

        /** One action's pose on top, weighted: the two weights of a blend sum to 1. */
        private void pose(State s, int action, float w, float at) {
            if (w <= 0) return;
            switch (action) {
                case BarrowKing.RAISE -> { // both arms up in a V, trembling, the head back: the ground answers
                    float shake = Mth.sin(s.ageInTicks * 2.1F) * 0.04F;
                    for (int i = 0; i < 2; i++) {
                        float sd = i == 0 ? 1 : -1;
                        arm[i].xRot += (-2.3F + shake) * w;
                        arm[i].zRot += -0.6F * sd * w; // raised, a - roll takes the right arm out: clear of the crown
                        fore[i].xRot += -0.1F * w;
                    }
                    head.xRot += -0.35F * w;
                    jaw.xRot += 0.45F * w;
                }
                case BarrowKing.SWING -> { // the arm goes up and back, then comes down across
                    float wind = Mth.clamp(at / BarrowKing.SWING_WIND, 0, 1), strike = Mth.clamp((at - BarrowKing.SWING_WIND) / 4, 0, 1);
                    arm[0].xRot += (-2.7F * wind + 2.4F * strike) * w;
                    arm[0].zRot += -0.45F * wind * (1 - strike) * w; // out to the side, the blade past the crown
                    fore[0].xRot += -0.4F * wind * w;
                    body.yRot += (0.35F * wind - 0.7F * strike) * w;
                    body.xRot += 0.25F * strike * w;
                    jaw.xRot += 0.3F * wind * w;
                }
                case BarrowKing.INHALE -> { // leaning back, the jaw open: the dust streams in
                    float p = Mth.clamp(at / BarrowKing.INHALE_TICKS, 0, 1);
                    body.xRot += -0.28F * p * w;
                    head.xRot += -0.45F * p * w;
                    jaw.xRot += 0.55F * w;
                    for (ModelPart a : arm) a.xRot += 0.15F * p * w;
                    body.xScale = body.zScale = 1 + 0.06F * p * w; // the chest swells
                }
                case BarrowKing.BREATH -> {
                    body.xRot += 0.28F * w;
                    head.xRot += 0.25F * w;
                    jaw.xRot += 0.95F * w;
                }
                case BarrowKing.GRAVES -> { // the sword (or both hands) driven down at the ground, the other hand spread over it
                    float p = Mth.clamp(at / BarrowKing.GRAVES_TELL, 0, 1);
                    arm[0].xRot += (-1.6F + 0.5F * p) * w;
                    fore[0].xRot += 0.3F * w;
                    sword.xRot += 3.1F * w; // turned point-down in the fist, to be driven into the ground
                    arm[1].xRot += -1.1F * w;
                    arm[1].zRot += -0.5F * w;
                    body.xRot += 0.3F * p * w;
                    head.xRot += 0.25F * w;
                }
                case BarrowKing.REAR -> { // the sword up; the horse rears (the renderer tips the whole of them back)
                    arm[0].xRot += -2.5F * w;
                    arm[0].zRot += -0.45F * w;
                    fore[0].xRot += -0.2F * w;
                    if (s.mounted) {
                        for (int i = 0; i < 2; i++) {
                            hoofUp[i].xRot += -1.1F * w;
                            hoofLow[i].xRot += 1.3F * w;
                        }
                        neck.xRot += -0.5F * w;
                        horseJaw.xRot += 0.5F * w;
                    } else { // on foot he crouches for the rush
                        body.xRot += 0.45F * w;
                        for (int i = 0; i < 2; i++) {
                            leg[i].xRot += -0.6F * w;
                            shin[i].xRot += 0.9F * w;
                        }
                        king.y += 2.5F * w;
                    }
                }
                case BarrowKing.CHARGE -> { // the sword held out like a lance, leaning into the run
                    arm[0].xRot += -1.45F * w;
                    fore[0].xRot += 0.2F * w;
                    body.xRot += 0.3F * w;
                    head.xRot += -0.2F * w;
                    if (s.mounted) {
                        float g = s.ageInTicks * 0.9F;
                        for (int i = 0; i < 4; i++) hoofUp[i].xRot += Mth.sin(g + (i < 2 ? 0 : 1.4F)) * 0.9F * w;
                        neck.xRot += 0.25F * w;
                    }
                }
                case BarrowKing.CALL -> { // arms spread wide and up, the head back, the crown lit
                    for (int i = 0; i < 2; i++) {
                        float sd = i == 0 ? 1 : -1;
                        arm[i].xRot += -0.5F * w;
                        arm[i].zRot += 1.25F * sd * w;
                        fore[i].xRot += -0.3F * w;
                    }
                    sword.yRot += 1.45F * w; // turned point-up beside the head, not across the face
                    head.xRot += -0.3F * w;
                    jaw.xRot += 0.5F * w;
                    for (ModelPart p : spikes) p.yScale += 0.25F * w;
                }
                case BarrowKing.STAGGER -> { // down on one knee, the head hanging
                    king.y += 5 * w;
                    leg[0].xRot += -1.5F * w;
                    shin[0].xRot += 1.5F * w;
                    leg[1].xRot += 0.3F * w;
                    shin[1].xRot += 1.6F * w;
                    body.xRot += 0.45F * w;
                    head.xRot += 0.5F * w;
                    for (ModelPart a : arm) a.xRot += -0.3F * w;
                }
                default -> { }
            }
        }
    }

    /** A grave slab of the Call: lies on the ground, its carving lit. */
    static class SlabModel extends EntityModel<State> {
        SlabModel(ModelPart root) {
            super(root);
        }
    }

    static class Renderer extends MobRenderer<BarrowKing, State, Model> {
        private final SlabModel slab;

        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(LAYER)), 0.9F);
            slab = new SlabModel(context.bakeLayer(SLAB));
            addLayer(new EyesLayer<>(this) {
                @Override
                public RenderType renderType() {
                    return GLOW;
                }
            });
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
        public void extractRenderState(BarrowKing king, State s, float partial) {
            super.extractRenderState(king, s, partial);
            s.level = king.ritualLevel();
            s.mounted = king.mounted();
            s.action = king.action();
            s.lastAction = king.lastAction();
            s.blend = king.blend(partial);
            s.time = king.actionTime(partial);
            s.lastTime = s.time + 10; // the pose he comes from is a finished one
            s.seat = king.seated() ? 1 : king.action() == BarrowKing.RISE ? 1 - Mth.clamp(s.time / BarrowKing.RISE_TICKS, 0, 1) : 0;
            s.slabs = king.slabs();
            for (int i = 0; i < s.slabs; i++) {
                BlockPos p = king.slab(i);
                s.slab[i][0] = p.getX() + 0.5 - s.x;
                s.slab[i][1] = p.getY() - s.y;
                s.slab[i][2] = p.getZ() + 0.5 - s.z;
            }
        }

        /** The slabs lie away from him: while they glow, he is in view if they are. */
        @Override
        protected boolean affectedByCulling(BarrowKing king) {
            return king.slabs() == 0;
        }

        @Override
        protected void scale(State s, PoseStack pose) {
            super.scale(s, pose);
            if (s.mounted) pose.scale(MOUNTED, MOUNTED, MOUNTED);
        }

        /** The horse rears on its hind legs. */
        @Override
        protected void setupRotations(State s, PoseStack pose, float bodyRot, float entityScale) {
            super.setupRotations(s, pose, bodyRot, entityScale);
            if (!s.mounted || s.deathTime > 0) return;
            float rear = s.action == BarrowKing.REAR ? Mth.clamp(s.time / 8, 0, 1) * s.blend
                    : s.lastAction == BarrowKing.REAR ? 1 - s.blend : 0;
            if (rear <= 0) return;
            float hind = 7.5F / 16 * MOUNTED;
            pose.translate(0, 0, hind);
            pose.rotateDegrees(Axis.XP, 32 * rear);
            pose.translate(0, 0, -hind);
        }

        @Override
        public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            super.submit(s, pose, collector, camera);
            float pulse = 0.75F + 0.25F * Mth.sin(s.ageInTicks * 0.25F);
            for (int i = 0; i < s.slabs; i++) {
                pose.pushPose();
                pose.translate(s.slab[i][0], s.slab[i][1], s.slab[i][2]);
                pose.scale(-1, -1, 1);
                pose.translate(0, -1.501F, 0);
                collector.submitModel(slab, s, pose, RenderTypes.entityCutout(SLAB_SKIN), s.lightCoords, OverlayTexture.NO_OVERLAY, -1, null, s.outlineColor);
                collector.order(1).submitModel(slab, s, pose, SLAB_GLOW, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                        ARGB.colorFromFloat(1, pulse, pulse, pulse), null, s.outlineColor);
                pose.popPose();
            }
        }
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(BarrowKingMobs.BARROW_KING.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, BarrowKingGeometry::king);
        event.registerLayerDefinition(SLAB, BarrowKingGeometry::slab);
    }

    private BarrowKingClient() {}
}
