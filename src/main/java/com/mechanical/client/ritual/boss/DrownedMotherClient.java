package com.mechanical.client.ritual.boss;

import com.mechanical.Mechanical;
import com.mechanical.ritual.boss.DrownedMother;
import com.mechanical.ritual.boss.DrownedMotherLantern;
import com.mechanical.ritual.boss.DrownedMotherMobs;
import com.mechanical.ritual.boss.DrownedMotherWisp;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.SilverfishRenderer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.LivingEntityRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Drowned Mother on the client (ritual.boss.DrownedMother), her wisps, lanterns and leeches. Geometry and textures:
 * scripts/gen_drowned_mother.py. One model for every level: the throne shows up to III, the tendril replaces her right
 * arm from II, the glow layer gains her veins at V. The mire over the arena is drawn by her renderer, so it is there as
 * long as she is.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class DrownedMotherClient {
    static final ModelLayerLocation LAYER = new ModelLayerLocation(id("drowned_mother"), "main"),
            WISP_LAYER = new ModelLayerLocation(id("drowned_mother_wisp"), "main"), LANTERN_LAYER = new ModelLayerLocation(id("drowned_mother_lantern"), "main");
    private static final Identifier SKIN = tex("drowned_mother"), LEECH = tex("drowned_mother_leech"), LANTERN = tex("drowned_mother_lantern");
    private static final RenderType GLOW = RenderTypes.eyes(tex("drowned_mother_glow")), TRUE_GLOW = RenderTypes.eyes(tex("drowned_mother_true")),
            WISP = RenderTypes.eyes(tex("drowned_mother_wisp")), LANTERN_GLOW = RenderTypes.eyes(tex("drowned_mother_lantern_glow")),
            MIRE = RenderTypes.entityTranslucent(tex("drowned_mother_mire"));

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, path);
    }

    private static Identifier tex(String name) {
        return id("textures/entity/ritual/" + name + ".png");
    }

    static class State extends LivingEntityRenderState {
        int level = 1, action, lastAction;
        float blend = 1, time, seated = 1, mire;
        boolean risen;
        Vec3 toCentre = Vec3.ZERO;
    }

    static class Model extends EntityModel<State> {
        private final ModelPart throne, hips, belly, torso, head, jaw;
        private final ModelPart[] arm = new ModelPart[2], forearm = new ModelPart[2], hand = new ModelPart[2], thigh = new ModelPart[2],
                shin = new ModelPart[2], tendril = new ModelPart[7], hair = new ModelPart[10], veil = new ModelPart[4], drool = new ModelPart[3], shroud = new ModelPart[4];
        private final ModelPart[][] claw = new ModelPart[2][4];

        Model(ModelPart root) {
            super(root);
            throne = root.getChild("throne");
            hips = root.getChild("hips");
            belly = hips.getChild("belly");
            torso = hips.getChild("torso");
            head = torso.getChild("head");
            jaw = head.getChild("jaw");
            for (int i = 0; i < 2; i++) {
                String s = i == 0 ? "right" : "left";
                arm[i] = torso.getChild(s + "_arm");
                forearm[i] = arm[i].getChild(s + "_forearm");
                hand[i] = forearm[i].getChild(s + "_hand");
                for (int c = 0; c < 4; c++) claw[i][c] = hand[i].getChild(s + "_claw_" + c);
                thigh[i] = hips.getChild(s + "_thigh");
                shin[i] = thigh[i].getChild(s + "_shin");
            }
            ModelPart t = torso;
            for (int i = 0; i < tendril.length; i++) t = tendril[i] = t.getChild("tendril_" + i);
            for (int i = 0; i < hair.length; i++) hair[i] = head.getChild("hair_" + i);
            for (int i = 0; i < veil.length; i++) veil[i] = head.getChild("veil_" + i);
            for (int i = 0; i < drool.length; i++) drool[i] = jaw.getChild("drool_" + i);
            for (int i = 0; i < shroud.length; i++) shroud[i] = hips.getChild("shroud_" + i);
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            float age = s.ageInTicks;
            throne.visible = s.level <= 3;
            tendril[0].visible = s.level >= 2;
            arm[0].visible = s.level < 2;
            // sitting, or crouched in the mire before she rises (IV-V)
            float w = s.seated;
            hips.y += (7 + (s.level >= 4 ? 7 : 0)) * w;
            hips.z += 2 * w;
            torso.xRot += 0.15F * w;
            for (int i = 0; i < 2; i++) {
                float side = i == 0 ? 1 : -1;
                thigh[i].xRot -= 1.45F * w;
                thigh[i].yRot += 0.15F * side * w;
                shin[i].xRot += 1.3F * w;
                arm[i].xRot += 0.35F * w; // forearms down along the armrests
                arm[i].zRot += 0.1F * side * w;
            }
            float breath = Mth.sin(age * 0.07F);
            if (s.level >= 5) { // true form: swollen, the belly heaving
                belly.xScale = belly.zScale = 1.3F + 0.04F * breath;
                belly.yScale = 1.2F;
                torso.xScale = torso.zScale = 1.12F;
            }
            // breath, and the weed and veil stirring as in water
            torso.xRot += breath * 0.03F;
            belly.xRot += breath * 0.04F;
            jaw.xRot += 0.06F * Mth.sin(age * 0.11F);
            for (int i = 0; i < hair.length; i++) {
                hair[i].xRot += Mth.sin(age * 0.06F + i * 1.3F) * 0.06F;
                hair[i].zRot += Mth.sin(age * 0.05F + i * 0.7F) * 0.05F;
            }
            for (int i = 0; i < veil.length; i++) veil[i].xRot += Mth.sin(age * 0.05F + i) * 0.07F;
            for (int i = 0; i < shroud.length; i++) shroud[i].xRot += Mth.sin(age * 0.045F + i * 1.7F) * 0.06F;
            for (int i = 0; i < drool.length; i++) drool[i].xRot += Mth.sin(age * 0.09F + i * 2) * 0.1F;
            for (int i = 1; i < tendril.length; i++) {
                tendril[i].xRot += Mth.sin(age * 0.09F - i * 0.7F) * 0.12F;
                tendril[i].zRot += Mth.sin(age * 0.06F - i * 0.5F) * 0.1F;
            }
            for (int[] c = {0}; c[0] < 2; c[0]++) for (ModelPart p : claw[c[0]]) p.xRot += Mth.sin(age * 0.13F + c[0]) * 0.05F;
            // head turns to her prey
            head.yRot += Mth.clamp(s.yRot, -60, 60) * Mth.DEG_TO_RAD * 0.7F;
            head.xRot += s.xRot * Mth.DEG_TO_RAD * 0.5F;
            // walking: a heavy lurch, the arms dragging
            if (w < 1) {
                float pos = s.walkAnimationPos * 0.55F, sp = Math.min(1, s.walkAnimationSpeed) * (1 - w);
                for (int i = 0; i < 2; i++) {
                    float ph = i == 0 ? 0 : Mth.PI;
                    thigh[i].xRot += Mth.cos(pos + ph) * 0.8F * sp;
                    shin[i].xRot += Math.max(0, Mth.sin(pos + ph)) * 0.9F * sp;
                    arm[i].xRot -= Mth.cos(pos + ph) * 0.35F * sp;
                }
                hips.zRot += Mth.cos(pos) * 0.08F * sp;
                torso.yRot += Mth.cos(pos) * 0.1F * sp;
            }
            pose(s, s.lastAction, 1 - s.blend, 99);
            pose(s, s.action, s.blend, s.time);
        }

        /** One action's pose on top of the rest pose, weighted (the old one fades out as the new one comes in). */
        private void pose(State s, int action, float w, float t) {
            if (w <= 0) return;
            int right = s.level >= 2 ? -1 : 0; // the tendril or the right arm
            switch (action) {
                case DrownedMother.POOLS -> { // both arms rise, claws spread; then down they come and the pools burst
                    float up = t < DrownedMother.POOL_TELL - 4 ? Math.min(1, t / 10) : Math.max(0, 1 - (t - DrownedMother.POOL_TELL + 4) / 4);
                    for (int i = 0; i < 2; i++) {
                        arm[i].xRot -= 1.9F * up * w;
                        arm[i].zRot += (i == 0 ? 0.5F : -0.5F) * up * w;
                        for (int c = 0; c < 4; c++) claw[i][c].zRot += (c - 1.5F) * 0.27F * up * w; // fingers splayed
                    }
                    tendril[0].xRot -= 1.9F * up * w;
                    head.xRot -= 0.35F * up * w;
                    jaw.xRot += 0.45F * up * w;
                    torso.xRot -= 0.2F * up * w;
                }
                case DrownedMother.PULL -> { // the tendril rears up behind her, coiling, shivering
                    float up = Math.min(1, t / 8), shiver = Mth.sin(t * 2.3F) * 0.06F;
                    tendril[0].xRot -= (2.6F + shiver) * up * w;
                    for (int i = 1; i < tendril.length; i++) tendril[i].xRot -= (0.35F + shiver) * up * w;
                    head.yRot += 0.2F * w;
                    jaw.xRot += 0.3F * w;
                }
                case DrownedMother.DRAG -> { // lashed out and reeling in: straight at him, leaning back
                    tendril[0].xRot -= 1.45F * w;
                    for (int i = 1; i < tendril.length; i++) tendril[i].xRot -= 0.18F * w;
                    torso.xRot -= 0.3F * w;
                    jaw.xRot += 0.4F * w;
                }
                case DrownedMother.SWIPE -> { // the left arm drawn far back and up, then raked across
                    float back = t < DrownedMother.SWIPE_TELL ? Math.min(1, t / 6) : 0, rake = t < DrownedMother.SWIPE_TELL ? 0 : Math.min(1, (t - DrownedMother.SWIPE_TELL) / 3);
                    arm[1].xRot -= (2.5F * back + 1.2F * rake * (1 - Math.min(1, (t - DrownedMother.SWIPE_TELL - 3) / 8))) * w;
                    arm[1].zRot -= 0.6F * back * w;
                    arm[1].yRot += (0.5F * back - 0.9F * rake) * w;
                    torso.yRot += (0.35F * back - 0.5F * rake) * w;
                    for (ModelPart c : claw[1]) c.xRot -= 0.5F * back * w;
                    jaw.xRot += 0.3F * w;
                }
                case DrownedMother.GRASP_TELL, DrownedMother.GRASP -> { // the left hand out and up, open; then closed round him
                    boolean holds = action == DrownedMother.GRASP;
                    float out = holds ? 1 : Math.min(1, t / 10);
                    arm[1].xRot -= 2.1F * out * w;
                    forearm[1].xRot += 0.3F * out * w;
                    for (int c = 0; c < 4; c++) claw[1][c].xRot += (holds ? 0.9F : -0.4F) * out * w;
                    if (right < 0) tendril[0].zRot += 0.4F * out * w;
                    head.xRot -= 0.15F * w;
                    jaw.xRot += (holds ? 0.55F : 0.3F) * w;
                }
                case DrownedMother.SCREAM -> { // reared up, arms flung wide, the mouth torn open
                    float shake = Mth.sin(t * 2.7F) * 0.05F;
                    torso.xRot -= 0.45F * w;
                    head.xRot -= (0.5F + shake) * w;
                    jaw.xRot += 0.8F * w;
                    for (int i = 0; i < 2; i++) arm[i].zRot += (i == 0 ? 1.1F : -1.1F) * w;
                    tendril[0].zRot += 1.0F * w;
                }
                case DrownedMother.REEL -> { // slumped, stunned: the chance to strike
                    torso.xRot += 0.35F * w;
                    head.xRot += 0.4F * w;
                    head.zRot += Mth.sin(t * 0.15F) * 0.15F * w;
                    jaw.xRot += 0.2F * w;
                    for (int i = 0; i < 2; i++) arm[i].xRot += 0.4F * w;
                }
                case DrownedMother.RISE -> { // hands pushing up out of the mire
                    for (int i = 0; i < 2; i++) arm[i].xRot -= 0.8F * w;
                    jaw.xRot += 0.4F * w;
                }
                default -> {}
            }
        }
    }

    /** Her glow: eyes, mouth, drool, belly cracks, the tendril's suckers; at Level V the veins too. */
    static class GlowLayer extends RenderLayer<State, Model> {
        GlowLayer(Renderer parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack pose, SubmitNodeCollector collector, int light, State s, float yRot, float xRot) {
            float pulse = s.level >= 5 ? 0.85F + 0.15F * Mth.sin(s.ageInTicks * 0.15F) : 1;
            collector.order(1).submitModel(getParentModel(), s, pose, s.level >= 5 ? TRUE_GLOW : GLOW, LightCoordsUtil.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, ARGB.colorFromFloat(1, pulse, pulse, pulse), null, s.outlineColor);
        }
    }

    static class Renderer extends MobRenderer<DrownedMother, State, Model> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(LAYER)), 0.9F);
            addLayer(new GlowLayer(this));
        }

        @Override
        public Identifier getTextureLocation(State state) {
            return SKIN;
        }

        @Override
        public State createRenderState() {
            return new State();
        }

        /** The mire she lays over the arena must stay while she is behind you. */
        @Override
        public boolean shouldRender(DrownedMother entity, Frustum culler, double x, double y, double z, float partialTicks) {
            return entity.shouldRender(x, y, z);
        }

        @Override
        public void extractRenderState(DrownedMother m, State s, float partial) {
            super.extractRenderState(m, s, partial);
            s.level = m.ritualLevel();
            s.action = m.action();
            s.lastAction = m.lastAction();
            s.blend = m.blend(partial);
            s.time = m.actionTime(partial);
            s.seated = m.action() == DrownedMother.RISE ? 1 - Mth.clamp(s.time / DrownedMother.RISE_TICKS, 0, 1) : m.seated() ? 1 : 0;
            s.mire = m.mireShown(partial);
            Vec3 c = Vec3.atBottomCenterOf(m.centre());
            s.toCentre = c.subtract(m.getPosition(partial));
        }

        @Override
        public void submit(State s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            super.submit(s, pose, collector, camera);
            if (s.mire > 0.02F) mire(s, pose, collector);
        }

        /** The mire: a flat murky sheet over the arena floor, block by block within its circle, swelling a little. */
        private static void mire(State s, PoseStack pose, SubmitNodeCollector collector) {
            pose.pushPose();
            pose.translate(s.toCentre.x, s.toCentre.y + s.mire + 0.02F * Mth.sin(s.ageInTicks * 0.05F), s.toCentre.z);
            int r = Mth.ceil(DrownedMother.ARENA);
            float shade = 0.85F + 0.1F * Mth.sin(s.ageInTicks * 0.04F);
            int colour = ARGB.colorFromFloat(1, shade, shade, shade), light = s.lightCoords;
            collector.submitCustomGeometry(pose, MIRE, (last, buffer) -> {
                for (int x = -r; x < r; x++)
                    for (int z = -r; z < r; z++) {
                        if (Math.hypot(x + 0.5, z + 0.5) > DrownedMother.ARENA) continue;
                        float[][] q = {{x, z, 0, 0}, {x, z + 1, 0, 1}, {x + 1, z + 1, 1, 1}, {x + 1, z, 1, 0}};
                        for (int side = 0; side < 2; side++) // from above, and from below for one wading in it
                            for (int i = 0; i < 4; i++) {
                                float[] c = q[side == 0 ? i : 3 - i];
                                buffer.addVertex(last, c[0], 0, c[1]).setColor(colour).setUv(c[2], c[3]).setOverlay(OverlayTexture.NO_OVERLAY)
                                        .setLight(light).setNormal(last, 0, side == 0 ? 1 : -1, 0);
                            }
                    }
            });
            pose.popPose();
        }
    }

    // ---- the will-o'-wisp

    static class WispState extends EntityRenderState {
        float fuse;
    }

    static class WispModel extends EntityModel<WispState> {
        WispModel(ModelPart root) {
            super(root);
        }
    }

    /** A spinning light (its two crossed halos read as a ball), bobbing; flaring and swelling before it bursts. */
    static class WispRenderer extends EntityRenderer<DrownedMotherWisp, WispState> {
        private final WispModel model;

        WispRenderer(EntityRendererProvider.Context context) {
            super(context);
            model = new WispModel(context.bakeLayer(WISP_LAYER));
        }

        @Override
        public WispState createRenderState() {
            return new WispState();
        }

        @Override
        public void extractRenderState(DrownedMotherWisp wisp, WispState state, float partial) {
            super.extractRenderState(wisp, state, partial);
            state.fuse = wisp.fuse() > 0 ? Math.min(1, (wisp.fuse() + partial) / DrownedMotherWisp.FUSE) : 0;
        }

        @Override
        public void submit(WispState s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            pose.pushPose();
            float size = 0.9F + 0.08F * Mth.sin(s.ageInTicks * 0.3F) + s.fuse * 0.9F, flicker = s.fuse > 0 ? 0.7F + 0.3F * Mth.sin(s.ageInTicks * 2.1F) : 1;
            pose.translate(0, 0.25F + 0.1F * Mth.sin(s.ageInTicks * 0.12F), 0);
            pose.rotateDegrees(Axis.YP, s.ageInTicks * 6);
            pose.scale(-size, -size, size);
            pose.translate(0, -1.25F, 0); // the model's middle (y 20 px) to the origin
            collector.submitModel(model, s, pose, WISP, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    ARGB.colorFromFloat(1, flicker, flicker, flicker), null, s.outlineColor);
            pose.popPose();
            super.submit(s, pose, collector, camera);
        }
    }

    // ---- the lantern

    static class LanternState extends EntityRenderState {
        boolean lit, open;
    }

    static class LanternModel extends EntityModel<LanternState> {
        private final ModelPart flame;

        LanternModel(ModelPart root) {
            super(root, RenderTypes::entityTranslucent);
            flame = root.getChild("lantern").getChild("flame");
        }

        @Override
        public void setupAnim(LanternState s) {
            super.setupAnim(s);
            flame.visible = s.lit;
            flame.yRot = s.ageInTicks * 0.2F;
        }
    }

    static class LanternRenderer extends EntityRenderer<DrownedMotherLantern, LanternState> {
        private final LanternModel model;

        LanternRenderer(EntityRendererProvider.Context context) {
            super(context);
            model = new LanternModel(context.bakeLayer(LANTERN_LAYER));
            shadowRadius = 0.4F;
        }

        @Override
        public LanternState createRenderState() {
            return new LanternState();
        }

        @Override
        public void extractRenderState(DrownedMotherLantern lantern, LanternState state, float partial) {
            super.extractRenderState(lantern, state, partial);
            state.lit = lantern.lit();
            state.open = lantern.open();
        }

        @Override
        public void submit(LanternState s, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            pose.pushPose();
            pose.scale(-1, -1, 1);
            pose.translate(0, -1.501F, 0);
            model.setupAnim(s);
            // guttering while the tide surges: the cage glints, so you see which ones want lighting
            float glint = s.open && !s.lit ? 0.75F + 0.25F * Mth.sin(s.ageInTicks * 0.5F) : 1;
            collector.submitModel(model, s, pose, model.renderType(LANTERN), s.lightCoords, OverlayTexture.NO_OVERLAY,
                    ARGB.colorFromFloat(1, glint, glint, glint), null, s.outlineColor);
            if (s.lit) collector.order(1).submitModel(model, s, pose, LANTERN_GLOW, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, -1, null, s.outlineColor);
            pose.popPose();
            super.submit(s, pose, collector, camera);
        }

        @Override
        protected int getBlockLightLevel(DrownedMotherLantern lantern, net.minecraft.core.BlockPos pos) {
            return lantern.lit() ? 15 : super.getBlockLightLevel(lantern, pos);
        }
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(DrownedMotherMobs.MOTHER.get(), Renderer::new);
        event.registerEntityRenderer(DrownedMotherMobs.WISP.get(), WispRenderer::new);
        event.registerEntityRenderer(DrownedMotherMobs.LANTERN.get(), LanternRenderer::new);
        event.registerEntityRenderer(DrownedMotherMobs.LEECH.get(), context -> new SilverfishRenderer(context) {
            @Override
            public Identifier getTextureLocation(LivingEntityRenderState state) {
                return LEECH;
            }
        });
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, DrownedMotherGeometry::createBodyLayer);
        event.registerLayerDefinition(WISP_LAYER, DrownedMotherGeometry::createWispLayer);
        event.registerLayerDefinition(LANTERN_LAYER, DrownedMotherGeometry::createLanternLayer);
    }

    private DrownedMotherClient() {}
}
