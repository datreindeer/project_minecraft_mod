package com.mechanical.client.village;

import java.util.Arrays;

import com.mechanical.Mechanical;
import com.mechanical.village.Heraldry;
import com.mechanical.village.TownWatch;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.ItemInHandLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.CrossbowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.ShieldItem;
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

    public TownWatchRenderer(EntityRendererProvider.Context context) {
        this(context, new TownWatchModel[] {new TownWatchModel(context.bakeLayer(TownWatchModel.layer(0)), 0),
                new TownWatchModel(context.bakeLayer(TownWatchModel.layer(1)), 1)});
    }

    private TownWatchRenderer(EntityRendererProvider.Context context, TownWatchModel[] models) {
        super(context, models[0], 0.45F);
        this.models = models;
        addLayer(new Tint(this, 0));
        addLayer(new Tint(this, 1));
        addLayer(new Tint(this, 2));
        addLayer(new ItemInHandLayer<>(this));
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
