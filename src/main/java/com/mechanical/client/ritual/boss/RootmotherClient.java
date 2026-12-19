package com.mechanical.client.ritual.boss;

import java.util.function.Function;

import com.mechanical.Mechanical;
import com.mechanical.ritual.boss.Rootmother;
import com.mechanical.ritual.boss.RootmotherHeart;
import com.mechanical.ritual.boss.RootmotherRoot;
import com.mechanical.ritual.boss.RootmotherSetup;
import com.mechanical.ritual.boss.RootmotherThornSpirit;
import com.mechanical.ritual.boss.RootmotherThornwarden;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.model.monster.zombie.ZombieModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.ArmedEntityRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.entity.state.VexRenderState;
import net.minecraft.client.renderer.entity.state.ZombieRenderState;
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
 * The Rootmother and her kin on the client (ritual.boss.Rootmother). Boxes and skins: scripts/gen_rootmother.py
 * (RootmotherGeometry). Levels I-III she is rooted (root skirt, binding roots), IV-V she stands on root legs; at V her
 * glow turns amber. Every move has its pose, blended in over {@link Rootmother#BLEND} ticks: the tells are what the
 * players read.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class RootmotherClient {
    static final ModelLayerLocation MOTHER = layer("rootmother"), ROOT = layer("rootmother_root"), HEART = layer("rootmother_heart"),
            SPIRIT = layer("thorn_spirit"), WARDEN = layer("thornwarden");

    private static ModelLayerLocation layer(String name) {
        return new ModelLayerLocation(id(name), "main");
    }

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, path);
    }

    private static Identifier tex(String name) {
        return id("textures/entity/ritual/" + name + ".png");
    }

    private static RenderType glow(String name) {
        return RenderTypes.eyes(tex(name + "_glow"));
    }

    private static float ease(float t) {
        return Mth.smoothstep(Mth.clamp(t, 0, 1));
    }

    // ================================================================== the Rootmother

    static class State extends LivingEntityRenderState {
        int level = 1, action, lastAction;
        float blend = 1, time, lastTime;
    }

    static class Model extends EntityModel<State> {
        private final ModelPart body, chest, neck, head, jaw, skirt, tatters, bind, bind2;
        private final ModelPart[] arm = new ModelPart[2], fore = new ModelPart[2], hand = new ModelPart[2], leg = new ModelPart[2],
                shin = new ModelPart[2], hair = new ModelPart[2], band = new ModelPart[2], antler = new ModelPart[2];
        private final ModelPart[][] fingers = new ModelPart[2][3], ribs = new ModelPart[2][3];
        private final ModelPart[] roots = new ModelPart[9];

        Model(ModelPart root) {
            super(root);
            Function<String, ModelPart> p = root.createPartLookup();
            body = p.apply("body");
            chest = p.apply("chest");
            neck = p.apply("neck");
            head = p.apply("head");
            jaw = p.apply("jaw");
            skirt = p.apply("skirt");
            tatters = p.apply("tatters");
            bind = p.apply("bind");
            bind2 = p.apply("bind2");
            for (int i = 0; i < 2; i++) {
                String s = i == 0 ? "left" : "right";
                arm[i] = p.apply(s + "_arm");
                fore[i] = p.apply(s + "_forearm");
                hand[i] = p.apply(s + "_hand");
                leg[i] = p.apply(s + "_leg");
                shin[i] = p.apply(s + "_shin");
                hair[i] = p.apply(s + "_hair");
                band[i] = p.apply(s + "_arm_band");
                antler[i] = p.apply(s + "_antler");
                for (int f = 0; f < 3; f++) {
                    fingers[i][f] = p.apply(s + "_finger_" + f);
                    ribs[i][f] = p.apply(s + "_rib_" + f);
                }
            }
            for (int n = 0; n < roots.length; n++) roots[n] = p.apply("root_" + n);
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            boolean walks = s.level >= 4;
            skirt.visible = bind.visible = bind2.visible = band[0].visible = band[1].visible = !walks;
            leg[0].visible = leg[1].visible = tatters.visible = walks;
            idle(s, walks);
            pose(s, s.lastAction, s.lastTime, 1 - s.blend);
            pose(s, s.action, s.time, s.blend);
            head.yRot += Mth.clamp(Mth.wrapDegrees(s.yRot - s.bodyRot), -50, 50) * Mth.DEG_TO_RAD * 0.6F;
        }

        /** Breath, sway, the hair and roots astir; on legs, the heavy walk. */
        private void idle(State s, boolean walks) {
            float t = s.ageInTicks, breath = Mth.sin(t * 0.06F);
            chest.xRot += breath * 0.025F;
            neck.xRot -= breath * 0.02F;
            head.zRot += Mth.sin(t * 0.031F) * 0.05F;
            head.xRot += Mth.sin(t * 0.047F) * 0.04F;
            jaw.xRot += 0.05F + Math.max(0, Mth.sin(t * 0.09F)) * 0.06F;
            for (int i = 0; i < 2; i++) {
                float side = i == 0 ? 1 : -1, ph = i * 1.7F;
                arm[i].zRot += side * Mth.sin(t * 0.04F + ph) * 0.04F;
                arm[i].xRot += Mth.sin(t * 0.035F + ph) * 0.05F;
                fore[i].xRot += Mth.sin(t * 0.05F + ph) * 0.06F;
                hair[i].zRot += side * (Mth.sin(t * 0.05F + ph) * 0.05F + 0.02F);
                hair[i].xRot += Mth.sin(t * 0.043F + ph) * 0.04F;
                for (int f = 0; f < 3; f++) fingers[i][f].xRot += Mth.sin(t * 0.08F + f + ph) * 0.08F; // the fingers never quite rest
            }
            for (int n = 0; n < roots.length; n++) roots[n].xRot += Mth.sin(t * 0.07F + n * 1.3F) * 0.025F;
            if (!walks) return;
            float pos = s.walkAnimationPos * 0.45F, amt = Math.min(1, s.walkAnimationSpeed * 1.4F);
            for (int i = 0; i < 2; i++) {
                float swing = Mth.cos(pos + i * Mth.PI) * amt;
                leg[i].xRot += swing * 0.55F;
                shin[i].xRot += Math.max(0, -swing) * 0.7F;
                arm[i].xRot -= swing * 0.3F;
            }
            body.y += Math.abs(Mth.cos(pos)) * -0.8F * amt;
            body.zRot += Mth.cos(pos) * 0.05F * amt;
            chest.xRot += 0.08F * amt;
        }

        private void arms(float w, float xRot, float zRot, float foreX) {
            for (int i = 0; i < 2; i++) {
                float side = i == 0 ? 1 : -1;
                arm[i].xRot += xRot * w;
                arm[i].zRot += side * zRot * w;
                fore[i].xRot += foreX * w;
            }
        }

        private void spread(float w, float amount) {
            for (int i = 0; i < 2; i++) for (int f = 0; f < 3; f++) fingers[i][f].zRot += (i == 0 ? 1 : -1) * (f - 1) * amount * w;
        }

        /** One action's pose on top of the rest, weighted; {@code time} is how long the action has run. */
        private void pose(State s, int action, float time, float w) {
            if (w <= 0) return;
            float shiver = Mth.sin(s.ageInTicks * 1.6F) * 0.04F;
            switch (action) {
                case Rootmother.LASH_TELL -> { // the right hand raised, fingers spread and trembling, the head down at her prey
                    float up = ease(time / 8);
                    arm[1].xRot += (-2.3F + shiver) * up * w;
                    arm[1].zRot -= 0.35F * up * w;
                    fore[1].xRot -= 0.4F * up * w;
                    spread(w * up, 0.5F);
                    head.xRot += 0.3F * w;
                    chest.xRot -= 0.1F * up * w;
                }
                case Rootmother.LASH -> { // and down it whips
                    float down = ease(time / 3);
                    arm[1].xRot += Mth.lerp(down, -2.3F, -0.5F) * w;
                    arm[1].zRot -= 0.35F * (1 - down) * w;
                    fore[1].xRot -= Mth.lerp(down, 0.4F, 0.1F) * w;
                    chest.xRot += 0.25F * down * w;
                    head.xRot += 0.35F * w;
                    spread(w, 0.3F);
                }
                case Rootmother.TRAP -> { // a low sweep of the left hand, palm to the floor
                    float sweep = ease(time / 5);
                    arm[0].xRot -= 0.9F * sweep * w;
                    arm[0].zRot += Mth.lerp(sweep, 0.5F, -0.2F) * w;
                    fore[0].xRot -= 0.5F * w;
                    chest.xRot += 0.18F * w;
                    chest.yRot += 0.25F * sweep * w;
                    spread(w, 0.6F);
                }
                case Rootmother.CALL -> { // the chest opens: arms wide, ribs apart, the head thrown back
                    float open = ease(time / 12);
                    arms(w * open, -0.3F, 0.9F, -0.2F);
                    head.xRot -= 0.45F * open * w;
                    jaw.xRot += 0.45F * open * w;
                    for (int i = 0; i < 2; i++) for (ModelPart r : ribs[i]) r.zRot += (i == 0 ? 1 : -1) * 0.35F * open * w;
                    chest.xRot -= 0.15F * open * w;
                }
                case Rootmother.SPORE_TELL -> { // she draws breath: head back, chest swelling, the jaw opening slowly
                    float draw = ease(time / Rootmother.SPORE_WIND);
                    head.xRot -= 0.55F * draw * w;
                    neck.xRot -= 0.2F * draw * w;
                    jaw.xRot += 0.5F * draw * w;
                    chest.xRot -= 0.15F * draw * w;
                    for (int i = 0; i < 2; i++) for (ModelPart r : ribs[i]) r.zRot += (i == 0 ? 1 : -1) * 0.2F * draw * w;
                    arms(w * draw, 0.25F, 0.3F, 0);
                }
                case Rootmother.SPORES -> { // and breathes it out, the head thrust at the spot
                    head.xRot += 0.4F * w;
                    neck.xRot += 0.2F * w;
                    jaw.xRot += 0.8F * w;
                    chest.xRot += 0.15F * w;
                    arms(w, 0.3F, 0.2F, 0);
                }
                case Rootmother.WALLS -> { // hands out over the ground, then pressed down: the roots rise
                    float press = ease((time - 16) / 4);
                    arms(w, Mth.lerp(press, -1.4F, -0.6F) + shiver, 0.55F, -0.3F);
                    spread(w, 0.7F);
                    head.xRot += 0.25F * w;
                    chest.xRot += 0.2F * press * w;
                }
                case Rootmother.SLAM_TELL -> { // both arms high over the head, leaning back: the slam is coming
                    float up = ease(time / 10);
                    arms(w * up, -2.8F + shiver, 0.2F, -0.3F);
                    chest.xRot -= 0.25F * up * w;
                    head.xRot -= 0.3F * up * w;
                    jaw.xRot += 0.3F * up * w;
                    spread(w * up, 0.6F);
                }
                case Rootmother.SLAM -> { // crashing down into the ground
                    float down = ease(time / 2.5F);
                    arms(w, Mth.lerp(down, -2.8F, -0.4F), 0.2F, -0.2F);
                    chest.xRot += 0.5F * down * w;
                    body.xRot += 0.12F * down * w;
                    head.xRot += 0.3F * down * w;
                }
                case Rootmother.BLOOM -> { // open to the sky, swaying, the hair lifting: the Bloom
                    float open = ease(time / 15), sway = Mth.sin(s.ageInTicks * 0.08F);
                    arms(w * open, -0.5F + sway * 0.08F, 1.25F, -0.3F);
                    head.xRot -= 0.5F * open * w;
                    jaw.xRot += 0.35F * open * w;
                    chest.xRot -= 0.2F * open * w;
                    for (int i = 0; i < 2; i++) {
                        hair[i].zRot += (i == 0 ? 1 : -1) * (0.35F + sway * 0.1F) * open * w;
                        for (ModelPart r : ribs[i]) r.zRot += (i == 0 ? 1 : -1) * 0.3F * open * w;
                    }
                    spread(w * open, 0.7F);
                }
                case Rootmother.STUNNED -> { // slumped, limp and shaking: the time to strike
                    chest.xRot += (0.5F + shiver) * w;
                    head.xRot += 0.5F * w;
                    head.zRot += 0.2F * w;
                    jaw.xRot += 0.25F * w;
                    arms(w, -0.25F, -0.1F, 0.1F);
                    for (int i = 0; i < 2; i++) antler[i].zRot += shiver * w;
                }
                default -> {}
            }
        }
    }

    static class Renderer extends MobRenderer<Rootmother, State, Model> {
        private static final Identifier SKIN = tex("rootmother"), BLOOM_SKIN = tex("rootmother_bloom");
        private static final RenderType GLOW = glow("rootmother"), BLOOM_GLOW = glow("rootmother_bloom");

        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(MOTHER)), 0.9F);
            addLayer(new RenderLayer<>(this) {
                @Override
                public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State s, float yRot, float xRot) {
                    if (s.isInvisible) return;
                    float pulse = 0.8F + 0.2F * Mth.sin(s.ageInTicks * (s.action == Rootmother.BLOOM ? 0.3F : 0.09F));
                    if (s.action == Rootmother.STUNNED) pulse = 0.35F + 0.15F * Mth.sin(s.ageInTicks * 0.9F);
                    if (s.action == Rootmother.SPORE_TELL || s.action == Rootmother.CALL) pulse = 1;
                    float dying = 1 - Mth.clamp(s.deathTime / 20, 0, 1);
                    float k = pulse * dying;
                    collector.order(1).submitModel(getParentModel(), s, pose, s.level >= 5 ? BLOOM_GLOW : GLOW, LightCoordsUtil.FULL_BRIGHT,
                            OverlayTexture.NO_OVERLAY, ARGB.colorFromFloat(1, k, k, k), null, s.outlineColor);
                }
            });
        }

        @Override
        public Identifier getTextureLocation(State s) {
            return s.level >= 5 ? BLOOM_SKIN : SKIN;
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        @Override
        public void extractRenderState(Rootmother m, State s, float partial) {
            super.extractRenderState(m, s, partial);
            s.level = m.ritualLevel();
            s.action = m.action();
            s.lastAction = m.lastAction();
            s.blend = m.blend(partial);
            s.time = m.actionTime(partial);
            s.lastTime = s.time + 40; // the pose she comes from is long under way
        }

        /** Her antlers and arms reach far outside her box. */
        @Override
        protected boolean affectedByCulling(Rootmother m) {
            return false;
        }

        @Override
        protected float getShadowRadius(State s) {
            return super.getShadowRadius(s) * (s.level >= 4 ? 1.0F : 1.5F); // the root skirt spreads wide
        }
    }

    // ================================================================== her roots in the floor

    static class RootState extends EntityRenderState {
        int kind;
        float age, yRot;
    }

    static class RootModel extends EntityModel<RootState> {
        private final ModelPart lash, lash2, lash3, ring;
        private final ModelPart[] claw = new ModelPart[5], tip = new ModelPart[5];
        private final ModelPart[] thorns;

        RootModel(ModelPart root) {
            super(root, RenderTypes::entityCutout);
            Function<String, ModelPart> p = root.createPartLookup();
            lash = p.apply("lash");
            lash2 = p.apply("lash2");
            lash3 = p.apply("lash3");
            ring = p.apply("ring");
            thorns = new ModelPart[] {p.apply("lash_thorn"), p.apply("lash_thorn2"), p.apply("lash_thorn3")};
            for (int n = 0; n < 5; n++) {
                claw[n] = p.apply("claw_" + n);
                tip[n] = p.apply("claw_" + n + "_tip");
            }
        }

        @Override
        public void setupAnim(RootState s) {
            super.setupAnim(s);
            float t = s.age;
            boolean isLash = s.kind == RootmotherRoot.LASH;
            lash.visible = isLash;
            ring.visible = !isLash && t < RootmotherRoot.SNARE_TELL + 2;
            for (ModelPart c : claw) c.visible = !isLash;
            if (isLash) {
                float rise; // under the floor, tips twitching; then it spears up, curls, and sinks
                if (t < RootmotherRoot.LASH_TELL) rise = 0.12F + 0.06F * Mth.sin(t * 1.7F) + 0.04F * t / RootmotherRoot.LASH_TELL;
                else if (t < RootmotherRoot.LASH_TELL + 4) rise = Mth.lerp(ease((t - RootmotherRoot.LASH_TELL) / 3), 0.16F, 1.08F);
                else if (t < RootmotherRoot.LASH_TELL + 14) rise = 1.0F + 0.08F * Mth.sin((t - RootmotherRoot.LASH_TELL - 4) * 0.7F) * (1 - (t - 24) / 10);
                else rise = 1 - ease((t - RootmotherRoot.LASH_TELL - 14) / 10);
                lash.y += 23 * (1 - rise);
                float curl = t < RootmotherRoot.LASH_TELL ? 0.3F : 0.3F * (1 - ease((t - RootmotherRoot.LASH_TELL) / 4));
                lash.xRot += Mth.sin(t * 0.9F) * 0.06F;
                lash2.xRot += curl + Mth.sin(t * 0.7F + 1) * 0.08F;
                lash3.xRot += curl * 1.6F + Mth.sin(t * 0.8F + 2) * 0.15F;
                for (ModelPart th : thorns) th.xScale = th.yScale = th.zScale = t < RootmotherRoot.LASH_TELL ? 0.5F : 1;
                return;
            }
            float close, rise;
            int snap = RootmotherRoot.SNARE_TELL, hold = snap + RootmotherRoot.SNARE_HOLD;
            if (t < snap) {
                close = -0.5F + 0.05F * Mth.sin(t * 1.4F);
                rise = 0.25F + 0.1F * t / snap;
            } else if (t < hold) {
                close = Mth.lerp(ease((t - snap) / 2.5F), -0.5F, 0.75F);
                rise = Mth.lerp(ease((t - snap) / 2.5F), 0.35F, 1);
            } else {
                close = Mth.lerp(ease((t - hold) / 6), 0.75F, -0.3F);
                rise = 1 - ease((t - hold) / 14);
            }
            for (int n = 0; n < 5; n++) {
                claw[n].y += 11 * (1 - rise);
                claw[n].xRot += close + Mth.sin(t * 0.6F + n) * 0.03F;
                tip[n].xRot += Math.max(0, close) * 0.8F;
            }
        }
    }

    static class RootRenderer extends EntityRenderer<RootmotherRoot, RootState> {
        private static final Identifier SKIN = tex("rootmother_root");
        private static final RenderType GLOW = glow("rootmother_root");
        private final RootModel model;

        RootRenderer(EntityRendererProvider.Context context) {
            super(context);
            model = new RootModel(context.bakeLayer(ROOT));
        }

        @Override
        public RootState createRenderState() {
            return new RootState();
        }

        @Override
        public void extractRenderState(RootmotherRoot e, RootState s, float partial) {
            super.extractRenderState(e, s, partial);
            s.kind = e.kind();
            s.age = e.tickCount + partial;
            s.yRot = e.getYRot();
        }

        @Override
        public void submit(RootState s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            pose.pushPose();
            pose.rotateDegrees(Axis.YP, 180 - s.yRot);
            pose.scale(-1, -1, 1);
            pose.translate(0, -1.501F, 0);
            collector.submitModel(model, s, pose, SKIN, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
            float g = s.kind == RootmotherRoot.SNARE && s.age < RootmotherRoot.SNARE_TELL
                    ? 0.55F + 0.45F * Mth.sin(s.age * (0.3F + s.age * 0.02F)) // the ring throbs faster as it comes
                    : 0.8F;
            collector.order(1).submitModel(model, s, pose, GLOW, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    ARGB.colorFromFloat(1, g, g, g), null, s.outlineColor);
            pose.popPose();
            super.submit(s, pose, collector, camera);
        }
    }

    // ================================================================== a Root-Heart

    static class HeartState extends EntityRenderState {
        float open, age, yRot;
    }

    static class HeartModel extends EntityModel<HeartState> {
        private final ModelPart heart;
        private final ModelPart[] cage = new ModelPart[4];

        HeartModel(ModelPart root) {
            super(root, RenderTypes::entityCutout);
            heart = root.getChild("heart");
            for (int n = 0; n < 4; n++) cage[n] = heart.getChild("cage_" + n);
        }

        @Override
        public void setupAnim(HeartState s) {
            super.setupAnim(s);
            float beat = Mth.sin(s.age * (0.25F + s.open * 0.35F));
            heart.xScale = heart.zScale = 1 + 0.04F * beat + 0.06F * s.open;
            heart.yScale = 1 + 0.03F * beat;
            for (ModelPart c : cage) c.xRot -= 0.35F * s.open; // the cage of roots draws back from the open heart
        }
    }

    static class HeartRenderer extends EntityRenderer<RootmotherHeart, HeartState> {
        private static final Identifier SKIN = tex("rootmother_heart");
        private static final RenderType GLOW = glow("rootmother_heart");
        private final HeartModel model;

        HeartRenderer(EntityRendererProvider.Context context) {
            super(context);
            model = new HeartModel(context.bakeLayer(HEART));
        }

        @Override
        public HeartState createRenderState() {
            return new HeartState();
        }

        @Override
        public void extractRenderState(RootmotherHeart e, HeartState s, float partial) {
            super.extractRenderState(e, s, partial);
            s.open = e.openness(partial);
            s.age = e.tickCount + partial;
            s.yRot = e.getYRot();
        }

        @Override
        public void submit(HeartState s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            pose.pushPose();
            pose.rotateDegrees(Axis.YP, 180 - s.yRot);
            pose.scale(-1, -1, 1);
            pose.translate(0, -1.501F, 0);
            collector.submitModel(model, s, pose, SKIN, s.lightCoords, OverlayTexture.NO_OVERLAY, s.outlineColor);
            float g = 0.25F + 0.75F * s.open;
            collector.order(1).submitModel(model, s, pose, GLOW, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    ARGB.colorFromFloat(1, g, g, g), null, s.outlineColor);
            pose.popPose();
            super.submit(s, pose, collector, camera);
        }
    }

    // ================================================================== a Thorn Spirit (a vex underneath)

    static class SpiritModel extends EntityModel<VexRenderState> {
        private final ModelPart body;
        private final ModelPart[] wing = new ModelPart[2];

        SpiritModel(ModelPart root) {
            super(root, RenderTypes::entityCutout);
            body = root.getChild("body");
            wing[0] = body.getChild("left_wing");
            wing[1] = body.getChild("right_wing");
        }

        @Override
        public void setupAnim(VexRenderState s) {
            super.setupAnim(s);
            float t = s.ageInTicks;
            body.y += Mth.sin(t * 0.15F) * 1.2F;
            body.yRot += s.isCharging ? t * 0.6F : Mth.sin(t * 0.05F) * 0.2F; // charging: it spins like a thorned seed
            float flap = Mth.sin(t * (s.isCharging ? 2.2F : 1.3F)) * 0.6F;
            wing[0].zRot += flap;
            wing[1].zRot -= flap;
            body.xScale = body.yScale = body.zScale = s.isCharging ? 1.15F : 1;
        }
    }

    static class SpiritRenderer extends MobRenderer<RootmotherThornSpirit, VexRenderState, SpiritModel> {
        private static final Identifier SKIN = tex("thorn_spirit");
        private static final RenderType GLOW = glow("thorn_spirit");

        SpiritRenderer(EntityRendererProvider.Context context) {
            super(context, new SpiritModel(context.bakeLayer(SPIRIT)), 0.2F);
            addLayer(new RenderLayer<>(this) {
                @Override
                public void submit(PoseStack pose, SubmitNodeCollector collector, int light, VexRenderState s, float yRot, float xRot) {
                    float g = s.isCharging ? 1 : 0.75F;
                    collector.order(1).submitModel(getParentModel(), s, pose, GLOW, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                            ARGB.colorFromFloat(1, g, g, g), null, s.outlineColor);
                }
            });
        }

        @Override
        protected int getBlockLightLevel(RootmotherThornSpirit e, BlockPos pos) {
            return 15;
        }

        @Override
        public Identifier getTextureLocation(VexRenderState s) {
            return SKIN;
        }

        @Override
        public VexRenderState createRenderState() {
            return new VexRenderState();
        }

        @Override
        public void extractRenderState(RootmotherThornSpirit e, VexRenderState s, float partial) {
            super.extractRenderState(e, s, partial);
            ArmedEntityRenderState.extractArmedEntityRenderState(e, s, itemModelResolver, partial);
            s.isCharging = e.isCharging();
        }
    }

    // ================================================================== a Thornwarden (a zombie underneath)

    static class WardenRenderer extends HumanoidMobRenderer<RootmotherThornwarden, ZombieRenderState, ZombieModel<ZombieRenderState>> {
        private static final Identifier SKIN = tex("thornwarden");
        private static final RenderType GLOW = glow("thornwarden");

        WardenRenderer(EntityRendererProvider.Context context) {
            super(context, new ZombieModel<>(context.bakeLayer(WARDEN)), 0.6F);
            addLayer(new RenderLayer<>(this) {
                @Override
                public void submit(PoseStack pose, SubmitNodeCollector collector, int light, ZombieRenderState s, float yRot, float xRot) {
                    if (s.deathTime > 8 || s.isInvisible) return;
                    collector.order(1).submitModel(getParentModel(), s, pose, GLOW, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, s.outlineColor);
                }
            });
        }

        @Override
        public Identifier getTextureLocation(ZombieRenderState s) {
            return SKIN;
        }

        @Override
        public ZombieRenderState createRenderState() {
            return new ZombieRenderState();
        }

        @Override
        public void extractRenderState(RootmotherThornwarden e, ZombieRenderState s, float partial) {
            super.extractRenderState(e, s, partial);
            s.isAggressive = e.isAggressive();
        }

        @Override
        protected void scale(ZombieRenderState s, PoseStack pose) {
            super.scale(s, pose);
            pose.scale(1.1F, 1.1F, 1.1F);
        }
    }

    // ================================================================== registration

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(RootmotherSetup.ROOTMOTHER.get(), Renderer::new);
        event.registerEntityRenderer(RootmotherSetup.ROOT.get(), RootRenderer::new);
        event.registerEntityRenderer(RootmotherSetup.HEART.get(), HeartRenderer::new);
        event.registerEntityRenderer(RootmotherSetup.THORN_SPIRIT.get(), SpiritRenderer::new);
        event.registerEntityRenderer(RootmotherSetup.THORNWARDEN.get(), WardenRenderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(MOTHER, RootmotherGeometry::createMother);
        event.registerLayerDefinition(ROOT, RootmotherGeometry::createRoot);
        event.registerLayerDefinition(HEART, RootmotherGeometry::createHeart);
        event.registerLayerDefinition(SPIRIT, RootmotherGeometry::createSpirit);
        event.registerLayerDefinition(WARDEN, RootmotherGeometry::createWarden);
    }

    private RootmotherClient() {}
}
