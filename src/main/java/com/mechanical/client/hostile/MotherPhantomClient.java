package com.mechanical.client.hostile;

import com.mechanical.Mechanical;
import com.mechanical.hostile.HostileMobs;
import com.mechanical.hostile.MotherPhantom;
import com.mechanical.hostile.PhantomFang;
import com.mechanical.magic.BroodSpirit;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;

import net.minecraft.client.Minecraft;
import net.minecraft.client.model.EntityModel;
import net.minecraft.client.model.geom.ModelLayerLocation;
import net.minecraft.client.model.geom.ModelPart;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.culling.Frustum;
import net.minecraft.client.renderer.entity.ArrowRenderer;
import net.minecraft.client.renderer.entity.EntityRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.entity.state.ArrowRenderState;
import net.minecraft.client.renderer.entity.state.EntityRenderState;
import net.minecraft.client.renderer.entity.state.PhantomRenderState;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.LightCoordsUtil;
import net.minecraft.util.Mth;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The Mother Phantom and her fangs on the client (hostile.MotherPhantom). Geometry and textures: scripts/gen_mother_phantom.py.
 * Her shadow lies on the ground however high she flies, also while she herself is out of view: the first sign of her.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class MotherPhantomClient {
    static final float SCALE = 1.4F;
    static final ModelLayerLocation LAYER = new ModelLayerLocation(id("mother_phantom"), "main");
    private static final Identifier SKIN = id("textures/entity/hostile/mother_phantom.png"), FANG = id("textures/entity/hostile/phantom_fang.png");
    private static final RenderType GLOW = RenderTypes.eyes(id("textures/entity/hostile/mother_phantom_glow.png"));

    private static Identifier id(String path) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, path);
    }

    /** A phantom's state, so her carcass droops its wings like one (CarcassRenderer). */
    static class State extends PhantomRenderState {
        int action, lastAction;
        float blend = 1, bank;
    }

    static class Model extends EntityModel<State> {
        private final ModelPart body, neck, head, jaw, tail1, tail2, tail3;
        private final ModelPart[] wing = new ModelPart[2], mid = new ModelPart[2], tip = new ModelPart[2], leg = new ModelPart[2];

        Model(ModelPart root) {
            super(root);
            body = root.getChild("body");
            neck = body.getChild("neck");
            head = neck.getChild("head");
            jaw = head.getChild("jaw");
            ModelPart hip = body.getChild("hip");
            tail1 = hip.getChild("tail1");
            tail2 = tail1.getChild("tail2");
            tail3 = tail2.getChild("tail3");
            for (int i = 0; i < 2; i++) {
                String side = i == 0 ? "left" : "right";
                wing[i] = body.getChild(side + "_wing");
                mid[i] = wing[i].getChild(side + "_wing_mid");
                tip[i] = mid[i].getChild(side + "_wing_tip");
                leg[i] = hip.getChild(side + "_leg");
            }
        }

        @Override
        public void setupAnim(State s) {
            super.setupAnim(s);
            pose(s, s.lastAction, 1 - s.blend);
            pose(s, s.action, s.blend);
        }

        /** Adds one action's pose on top of the rest pose, weighted: two weights that sum to 1 blend from pose to pose. */
        private void pose(State s, int action, float w) {
            if (w <= 0) return;
            float t = s.flapTime * Mth.TWO_PI / MotherPhantom.FLAP_TICKS;
            switch (action) {
                case MotherPhantom.WARN -> { // reared up in the air, wings spread high and shivering, screaming
                    float shiver = Mth.sin(s.flapTime * 1.9F) * 0.04F;
                    wings(w, -0.55F + shiver, -0.35F, -0.3F, 0.1F);
                    body.xRot -= 0.45F * w;
                    neck.xRot += 0.35F * w;
                    head.xRot += 0.2F * w;
                    jaw.xRot += 0.75F * w;
                    tail(w, 0.25F, t);
                    for (ModelPart l : leg) l.xRot -= 0.7F * w;
                }
                case MotherPhantom.DIVE -> { // a spear point: wings swept back, claws out
                    wings(w, -0.15F, 0.1F, 0.1F, -0.75F);
                    jaw.xRot += 0.55F * w;
                    head.xRot -= 0.1F * w;
                    tail(w, 0, 0);
                    for (ModelPart l : leg) l.xRot -= 0.9F * w;
                }
                case MotherPhantom.GROUNDED -> { // on her belly, stunned: the wings lie out and twitch, the head hangs
                    float twitch = Math.max(0, Mth.sin(s.flapTime * 0.45F)) * 0.12F;
                    wings(w, 0.16F - twitch, 0.02F, 0.05F - twitch, -0.15F);
                    neck.xRot += 0.15F * w;
                    neck.yRot += Mth.sin(s.flapTime * 0.2F) * 0.22F * w;
                    jaw.xRot += (0.12F + twitch) * w;
                    tail(w, 0.02F, 0);
                }
                default -> { // slow heavy strokes, each joint a little behind the one before; the body rides up and down
                    float a = Mth.cos(t), b = Mth.cos(t - 0.7F), c = Mth.cos(t - 1.4F);
                    wings(w, a * 0.36F - 0.06F, b * 0.3F, c * 0.34F, -0.04F - 0.05F * Mth.sin(t));
                    body.y += Mth.sin(t) * 1.4F * w;
                    neck.xRot += Mth.sin(t + 0.5F) * 0.06F * w;
                    tail(w, 0.04F, t);
                    if (action == MotherPhantom.SPIT) { // the throat opens and glows, the head thrown forward at every fang
                        jaw.xRot += (0.7F + Mth.sin(s.flapTime * Mth.TWO_PI / 4) * 0.12F) * w;
                        head.xRot -= 0.2F * w;
                        neck.xRot += 0.2F * w;
                    }
                }
            }
        }

        /** Positive roll lowers the wing; sweep turns it back along the body (negative: back). */
        private void wings(float w, float roll, float midRoll, float tipRoll, float sweep) {
            for (int i = 0; i < 2; i++) {
                float s = i == 0 ? w : -w;
                wing[i].zRot += roll * s;
                mid[i].zRot += midRoll * s;
                tip[i].zRot += tipRoll * s;
                wing[i].yRot += sweep * s;
                mid[i].yRot += sweep * 0.4F * s;
            }
        }

        private void tail(float w, float lift, float t) {
            float wave = t == 0 ? 0 : 0.08F;
            tail1.xRot += (lift + Mth.cos(t - 0.8F) * wave) * w;
            tail2.xRot += (lift + Mth.cos(t - 1.6F) * wave) * w;
            tail3.xRot += (lift + Mth.cos(t - 2.4F) * wave * 1.4F) * w;
        }
    }

    static class Renderer extends MobRenderer<MotherPhantom, State, Model> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new Model(context.bakeLayer(LAYER)), 0); // her shadow is her own, below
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

        /** Also when only her shadow may be in view. */
        @Override
        public boolean shouldRender(MotherPhantom entity, Frustum culler, double x, double y, double z, float partialTicks) {
            return entity.shouldRender(x, y, z);
        }

        @Override
        public void extractRenderState(MotherPhantom entity, State state, float partialTicks) {
            super.extractRenderState(entity, state, partialTicks);
            state.flapTime = state.ageInTicks;
            state.action = entity.action();
            state.lastAction = entity.lastAction();
            state.blend = entity.blend(partialTicks);
            state.bank = entity.bank(partialTicks);
        }

        /** Vanilla draws no shadow from more than a few blocks up: hers falls on the ground right below, wider and fainter the higher she is. */
        @Override
        protected void finalizeRenderState(MotherPhantom entity, State state) {
            super.finalizeRenderState(entity, state);
            if (!Minecraft.getInstance().options.entityShadows().get() || state.isInvisible) return;
            Level level = entity.level();
            int below = level.getHeight(Heightmap.Types.MOTION_BLOCKING, Mth.floor(state.x), Mth.floor(state.z));
            float up = (float) (state.y - below);
            if (up > 48) return;
            float radius = 3 + Math.max(0, up) * 0.06F, alpha = 0.42F - Math.max(0, up) * 0.005F;
            state.shadowRadius = radius;
            BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
            for (int x = Mth.floor(state.x - radius); x <= Mth.floor(state.x + radius); x++) {
                for (int z = Mth.floor(state.z - radius); z <= Mth.floor(state.z + radius); z++) {
                    int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING, x, z);
                    if (y > state.y + 1) continue;
                    BlockState ground = level.getBlockState(pos.set(x, y - 1, z));
                    VoxelShape shape = ground.getShape(level, pos);
                    if (!shape.isEmpty()) state.shadowPieces.add(new EntityRenderState.ShadowPiece(
                            (float) (x - state.x), (float) (y - state.y), (float) (z - state.z), shape, alpha));
                }
            }
        }

        @Override
        protected void scale(State state, PoseStack pose) {
            super.scale(state, pose);
            pose.scale(SCALE, SCALE, SCALE);
        }

        /** Nose up or down, and a lean into the turn, round the middle of her body. */
        @Override
        protected void setupRotations(State state, PoseStack pose, float bodyRot, float entityScale) {
            super.setupRotations(state, pose, bodyRot, entityScale);
            pose.translate(0, 0.75F, 0);
            pose.rotateDegrees(Axis.XP, -state.xRot);
            pose.rotateDegrees(Axis.ZP, state.bank);
            pose.translate(0, -0.75F, 0);
        }
    }

    static class SpiritState extends State {
        float shown;
    }

    /** A spirit of her brood (magic.BroodSpirit): her own shape a quarter the size, see-through and shining, with her burning eyes. */
    static class SpiritRenderer extends EntityRenderer<BroodSpirit, SpiritState> {
        private static final float SIZE = 0.34F, MIDDLE = 1.501F - 0.75F / SCALE;
        private static final RenderType BODY = RenderTypes.entityTranslucentEmissive(id("textures/entity/hostile/brood_spirit.png"));
        private final Model model;

        SpiritRenderer(EntityRendererProvider.Context context) {
            super(context);
            model = new Model(context.bakeLayer(LAYER));
        }

        @Override
        public SpiritState createRenderState() {
            return new SpiritState();
        }

        /** Its wings reach far outside its little box. */
        @Override
        protected boolean affectedByCulling(BroodSpirit spirit) {
            return false;
        }

        @Override
        public void extractRenderState(BroodSpirit spirit, SpiritState state, float partial) {
            super.extractRenderState(spirit, state, partial);
            state.yRot = spirit.getYRot(partial);
            state.xRot = spirit.getXRot(partial);
            state.bank = spirit.bank(partial);
            state.shown = spirit.shown(partial);
            state.flapTime = state.ageInTicks * 2.2F + spirit.getId() * 7; // quicker wings than hers, each in its own time
            state.lastAction = MotherPhantom.FLY;
            state.action = MotherPhantom.DIVE;
            state.blend = spirit.dive(partial);
        }

        @Override
        public void submit(SpiritState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            pose.pushPose();
            pose.translate(0, 0.25F, 0);
            pose.rotateDegrees(Axis.YP, 180 - state.yRot);
            pose.rotateDegrees(Axis.XP, -state.xRot);
            pose.rotateDegrees(Axis.ZP, state.bank);
            pose.scale(-SIZE, -SIZE, SIZE); // model y points down
            pose.translate(0, -MIDDLE, 0);
            float body = state.shown * (0.85F + 0.1F * Mth.sin(state.flapTime * 0.07F)), glow = state.shown;
            collector.submitModel(model, state, pose, BODY, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY, ARGB.white(body), null, state.outlineColor);
            collector.order(1).submitModel(model, state, pose, GLOW, LightCoordsUtil.FULL_BRIGHT, OverlayTexture.NO_OVERLAY,
                    ARGB.colorFromFloat(1, glow, glow, glow), null, state.outlineColor);
            pose.popPose();
            super.submit(state, pose, collector, camera);
        }
    }

    /** Vanilla's arrow shape on her fang's sheet, twice the size and a little lit, so a volley reads against the sky. */
    static class FangRenderer extends ArrowRenderer<PhantomFang, ArrowRenderState> {
        FangRenderer(EntityRendererProvider.Context context) {
            super(context);
        }

        @Override
        protected Identifier getTextureLocation(ArrowRenderState state) {
            return FANG;
        }

        @Override
        public ArrowRenderState createRenderState() {
            return new ArrowRenderState();
        }

        @Override
        protected int getBlockLightLevel(PhantomFang fang, BlockPos pos) {
            return Math.max(10, super.getBlockLightLevel(fang, pos));
        }

        @Override
        public void submit(ArrowRenderState state, PoseStack pose, SubmitNodeCollector collector, CameraRenderState camera) {
            pose.pushPose();
            pose.scale(2, 2, 2);
            super.submit(state, pose, collector, camera);
            pose.popPose();
        }
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(HostileMobs.MOTHER_PHANTOM.get(), Renderer::new);
        event.registerEntityRenderer(HostileMobs.PHANTOM_FANG.get(), FangRenderer::new);
        event.registerEntityRenderer(BroodSpirit.TYPE.get(), SpiritRenderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LAYER, MotherPhantomGeometry::createBodyLayer);
    }

    private MotherPhantomClient() {}
}
