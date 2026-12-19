package com.mechanical.client.village;

import java.util.Arrays;

import com.mechanical.Mechanical;
import com.mechanical.village.Heraldry;
import com.mechanical.village.TownWatch;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.math.Axis;
import org.joml.Vector3f;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EndermanRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ShieldItem;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * A town land's watchman on the town's people's body ({@link TownWatchModel}, scripts/gen_town_watch.py): four men's and two women's
 * faces under a kettle hat, mail, bracers and boots in the skin, and over it the tabard in his town's arms: the cloth tinted with the
 * field, its edge and charge with the metal. Draws his bow, winds his crossbow and holds his spear and shield as the old town guards do.
 */
public class TownWatchRenderer extends MobRenderer<TownWatch, TownWatchModel.State, TownWatchModel> {
    /** Faces of men first, then of women (TownWatch.FACES in all). */
    private static final int MEN = 4;
    private static final Identifier[][] SKIN = {new Identifier[MEN], new Identifier[TownWatch.FACES - MEN]};
    private static final Identifier[] TABARD = {tex("m_tabard"), tex("f_tabard")}, TRIM = {tex("m_trim"), tex("f_trim")};
    private static final Identifier[][] CHARGES = {charges("m"), charges("f")};

    static {
        for (int g = 0; g < 2; g++)
            for (int n = 0; n < SKIN[g].length; n++) SKIN[g][n] = tex((g == 0 ? "m_" : "f_") + n);
    }

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/watchman_" + name + ".png");
    }

    private static Identifier[] charges(String gender) {
        return Arrays.stream(Heraldry.CHARGES).map(c -> tex(gender + "_charge_" + c)).toArray(Identifier[]::new);
    }

    private final TownWatchModel[] models;
    private final net.minecraft.client.renderer.block.BlockModelResolver blocks;

    public TownWatchRenderer(EntityRendererProvider.Context context) {
        this(context, new TownWatchModel[] {new TownWatchModel(context.bakeLayer(TownWatchModel.layer(0)), 0),
                new TownWatchModel(context.bakeLayer(TownWatchModel.layer(1)), 1)});
    }

    private TownWatchRenderer(EntityRendererProvider.Context context, TownWatchModel[] models) {
        super(context, models[0], 0.45F);
        this.models = models;
        this.blocks = context.getBlockModelResolver();
        addLayer(new Tint(this, 0));
        addLayer(new Tint(this, 1));
        addLayer(new Tint(this, 2));
        addLayer(new ItemInHandLayer<>(this));
        addLayer(new Lantern(this));
        addLayer(new Spear(this));
    }

    @Override
    public TownWatchModel.State createRenderState() {
        return new TownWatchModel.State();
    }

    @Override
    public void extractRenderState(TownWatch watchman, TownWatchModel.State state, float partialTicks) {
        super.extractRenderState(watchman, state, partialTicks);
        HumanoidMobRenderer.extractHumanoidRenderState(watchman, state, partialTicks, itemModelResolver);
        state.leftArmPose = armPose(watchman, HumanoidArm.LEFT);
        state.rightArmPose = armPose(watchman, HumanoidArm.RIGHT);
        state.arms = watchman.arms();
        int face = Math.floorMod(watchman.face(), TownWatch.FACES);
        state.gender = face < MEN ? 0 : 1;
        state.skin = face < MEN ? face : face - MEN;
        state.lantern.clear();
        state.spear.clear();
        ItemStack main = watchman.getMainHandItem();
        if (main.is(net.minecraft.tags.ItemTags.SPEARS) && !watchman.isAggressive() && watchman.getCurrentSwing() == null) { // at rest: stood upright, not slanted through him
            state.spearArm = watchman.getMainArm();
            // the long in-hand sprite (the context matches none of the item's icon cases), placed by the Spear layer, not by its slant
            itemModelResolver.updateForLiving(state.spear, main, net.minecraft.world.item.ItemDisplayContext.NONE, watchman);
            if (state.spearArm == HumanoidArm.RIGHT) {
                state.rightHandItemState.clear();
                state.rightArmPose = HumanoidModel.ArmPose.ITEM;
            } else {
                state.leftHandItemState.clear();
                state.leftArmPose = HumanoidModel.ArmPose.ITEM;
            }
        }
        for (HumanoidArm arm : HumanoidArm.values())
            if (watchman.getItemHeldByArm(arm).is(Items.LANTERN)) { // hung from the fist as the block, not the flat item in the hand
                blocks.update(state.lantern, Blocks.LANTERN.defaultBlockState(), EndermanRenderer.BLOCK_DISPLAY_CONTEXT); // the standing one: no chain, its handle in the fist
                state.lanternArm = arm;
                (arm == HumanoidArm.RIGHT ? state.rightHandItemState : state.leftHandItemState).clear();
            }
    }

    @Override
    public void submit(TownWatchModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
        model = models[state.gender];
        super.submit(state, poseStack, collector, camera);
    }

    @Override
    public Identifier getTextureLocation(TownWatchModel.State state) {
        return SKIN[state.gender][state.skin];
    }

    private static HumanoidModel.ArmPose armPose(TownWatch watchman, HumanoidArm arm) {
        ItemStack held = watchman.getItemHeldByArm(arm);
        if (held.isEmpty()) return HumanoidModel.ArmPose.EMPTY;
        if (watchman.getMainArm() == arm) {
            if (held.getItem() instanceof BowItem && watchman.isAggressive()) return HumanoidModel.ArmPose.BOW_AND_ARROW;
            if (held.getItem() instanceof CrossbowItem) // wound while he winds it, levelled while he aims
                return watchman.isUsingItem() ? HumanoidModel.ArmPose.CROSSBOW_CHARGE : watchman.isAggressive() ? HumanoidModel.ArmPose.CROSSBOW_HOLD : HumanoidModel.ArmPose.ITEM;
        }
        if (HumanoidMobRenderer.usesSpearPose(held, arm, watchman)) return HumanoidModel.ArmPose.SPEAR;
        return held.getItem() instanceof ShieldItem && watchman.isBlocking() ? HumanoidModel.ArmPose.BLOCK : HumanoidModel.ArmPose.ITEM;
    }

    /** The lantern held up by its handle in the fist, upright whatever the arm does, lit: its glass and flame at full light. */
    private static final class Lantern extends RenderLayer<TownWatchModel.State, TownWatchModel> {
        Lantern(RenderLayerParent<TownWatchModel.State, TownWatchModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, TownWatchModel.State state, float yRot, float xRot) {
            if (state.lantern.isEmpty() || state.isInvisible) return;
            PoseStack.Pose body = poseStack.last().copy();
            poseStack.pushPose();
            getParentModel().translateToHand(state, state.lanternArm, poseStack);
            poseStack.translate(0.0F, 10.5F / 16.0F, -0.5F / 16.0F); // the end of the fist
            Vector3f at = poseStack.last().pose().getTranslation(new Vector3f());
            poseStack.last().set(body); // the body's frame again (y down), kept at the fist
            poseStack.last().pose().setTranslation(at);
            poseStack.rotateDegrees(Axis.XP, 180.0F + 10.0F * Mth.sin(state.walkAnimationPos * 0.6662F) * Math.min(1.0F, state.walkAnimationSpeed)); // y up, swinging with the stride
            poseStack.scale(1.1F, 1.1F, 1.1F); // a lantern a hand across, read at a glance
            poseStack.translate(-0.5F, -10.5F / 16.0F, -0.5F); // gripped by its handle (10.5 of the standing lantern's 11 px up): hung close under the fist, no chain
            state.lantern.submit(poseStack, collector, 0xF000F0, OverlayTexture.NO_OVERLAY, state.outlineColor);
            poseStack.popPose();
        }
    }

    /**
     * The spear at rest: grounded beside him, upright under the fist of the arm hanging at his side, its butt on the ground by his
     * foot and its head a little over his helmet; the long in-hand sprite turned edge-on to his front, so from before him it reads as
     * a shaft beside his body, never a broad blade in front of his face.
     */
    private static final class Spear extends RenderLayer<TownWatchModel.State, TownWatchModel> {
        private static final float SCALE = 1.7F, HALF = 0.665F; // the sprite's diagonal half-length (its corner pixel), unscaled

        Spear(RenderLayerParent<TownWatchModel.State, TownWatchModel> parent) {
            super(parent);
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, TownWatchModel.State state, float yRot, float xRot) {
            if (state.spear.isEmpty() || state.isInvisible) return;
            PoseStack.Pose body = poseStack.last().copy();
            poseStack.pushPose();
            getParentModel().translateToHand(state, state.spearArm, poseStack);
            poseStack.translate(0.0F, 10.0F / 16.0F, 0.0F); // the middle of the fist
            Vector3f fist = new org.joml.Matrix4f(body.pose()).invert().transformPosition(poseStack.last().pose().getTranslation(new Vector3f()));
            poseStack.last().set(body); // the body's frame (y down, the feet at 1.5): on the ground straight under the fist
            poseStack.translate(fist.x, 1.5F, fist.z);
            poseStack.rotateDegrees(Axis.XP, 180.0F); // y up
            poseStack.translate(0.0F, HALF * SCALE, 0.0F); // the butt down on the ground
            poseStack.rotateDegrees(Axis.YP, 90.0F); // its flat side to his side: edge-on from before him
            poseStack.rotateDegrees(Axis.ZP, -45.0F); // the sprite's slant (head top left, butt bottom right) stood upright
            poseStack.scale(SCALE, SCALE, SCALE * 0.5F); // about 2.3 blocks, a hand over his helmet; no thicker than vanilla's
            state.spear.submit(poseStack, collector, light, OverlayTexture.NO_OVERLAY, state.outlineColor);
            poseStack.popPose();
        }
    }

    /** A part of the tabard in grey or white on his layout, tinted with a colour of his town's arms (red and gold until they are known). */
    private static final class Tint extends RenderLayer<TownWatchModel.State, TownWatchModel> {
        private final int part; // 0 the cloth (field), 1 the edge (metal), 2 the charge (metal)

        Tint(RenderLayerParent<TownWatchModel.State, TownWatchModel> parent, int part) {
            super(parent);
            this.part = part;
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, TownWatchModel.State state, float yRot, float xRot) {
            if (state.isInvisible) return;
            Heraldry arms = state.arms != null ? state.arms : Heraldry.DEFAULT;
            int g = state.gender;
            Identifier texture = part == 0 ? TABARD[g] : part == 1 ? TRIM[g] : CHARGES[g][arms.charge()];
            renderColoredCutoutModel(getParentModel(), texture, poseStack, collector, light, state, part == 0 ? arms.fieldRgb() : arms.metalRgb(), 3 + part);
        }
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(TownWatch.TYPE.get(), TownWatchRenderer::new);
        }

        @SubscribeEvent
        static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            for (int g = 0; g < 2; g++) {
                int gender = g;
                event.registerLayerDefinition(TownWatchModel.layer(gender), () -> TownWatchGeometry.of(gender));
            }
        }
    }
}
