package com.mechanical.client.village;

import java.util.function.Function;
import java.util.function.ToIntFunction;

import com.mechanical.Mechanical;
import com.mechanical.village.Heraldry;
import com.mechanical.village.TownWatch;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.model.geom.ModelLayers;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * A town land's watchman: a man of the town on the player model (scripts/gen_town_watch.py), kettle helmet, mail and boots in
 * his skin, and over it the tabard in his town's arms: the cloth tinted with the field, its edge and charge with the metal.
 * Draws his bow, winds his crossbow and holds his spear as the old town guards do.
 */
public class TownWatchRenderer extends HumanoidMobRenderer<TownWatch, TownWatchRenderer.State, HumanoidModel<TownWatchRenderer.State>> {
    private static final Identifier[] FACES = new Identifier[TownWatch.FACES];
    private static final Identifier TABARD = tex("watchman_tabard"), TRIM = tex("watchman_trim");
    private static final Identifier[] CHARGES = java.util.Arrays.stream(Heraldry.CHARGES).map(c -> tex("watchman_charge_" + c)).toArray(Identifier[]::new);

    static {
        for (int i = 0; i < FACES.length; i++) FACES[i] = tex("watchman_" + i);
    }

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/" + name + ".png");
    }

    public static class State extends HumanoidRenderState {
        Heraldry arms;
        int face;
    }

    public TownWatchRenderer(EntityRendererProvider.Context context) {
        super(context, new HumanoidModel<>(context.bakeLayer(ModelLayers.PLAYER)), 0.5F);
        addLayer(new Tint(this, arms -> TABARD, Heraldry::fieldRgb, 3));
        addLayer(new Tint(this, arms -> TRIM, Heraldry::metalRgb, 4));
        addLayer(new Tint(this, arms -> CHARGES[arms.charge()], Heraldry::metalRgb, 5));
    }

    @Override
    public State createRenderState() {
        return new State();
    }

    @Override
    public void extractRenderState(TownWatch watchman, State state, float partialTicks) {
        super.extractRenderState(watchman, state, partialTicks);
        state.arms = watchman.arms();
        state.face = Math.floorMod(watchman.face(), FACES.length);
    }

    @Override
    public Identifier getTextureLocation(State state) {
        return FACES[state.face];
    }

    @Override
    protected HumanoidModel.ArmPose getArmPose(TownWatch watchman, HumanoidArm arm) {
        ItemStack held = watchman.getItemHeldByArm(arm);
        if (held.isEmpty()) return HumanoidModel.ArmPose.EMPTY;
        if (watchman.getMainArm() == arm) {
            if (held.getItem() instanceof BowItem && watchman.isAggressive()) return HumanoidModel.ArmPose.BOW_AND_ARROW;
            if (held.getItem() instanceof net.minecraft.world.item.CrossbowItem) // wound while he winds it, levelled while he aims
                return watchman.isUsingItem() ? HumanoidModel.ArmPose.CROSSBOW_CHARGE : watchman.isAggressive() ? HumanoidModel.ArmPose.CROSSBOW_HOLD : HumanoidModel.ArmPose.ITEM;
        }
        if (usesSpearPose(held, arm, watchman)) return HumanoidModel.ArmPose.SPEAR;
        return held.getItem() instanceof net.minecraft.world.item.ShieldItem && watchman.isBlocking() ? HumanoidModel.ArmPose.BLOCK : HumanoidModel.ArmPose.ITEM;
    }

    /** A part of the tabard in grey or white, tinted with a colour of his town's arms (red and gold until they are known). */
    private static final class Tint extends RenderLayer<State, HumanoidModel<State>> {
        private final Function<Heraldry, Identifier> texture;
        private final ToIntFunction<Heraldry> colour;
        private final int order;

        Tint(RenderLayerParent<State, HumanoidModel<State>> parent, Function<Heraldry, Identifier> texture, ToIntFunction<Heraldry> colour, int order) {
            super(parent);
            this.texture = texture;
            this.colour = colour;
            this.order = order;
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, State state, float yRot, float xRot) {
            if (state.isInvisible) return;
            Heraldry arms = state.arms != null ? state.arms : Heraldry.DEFAULT;
            renderColoredCutoutModel(getParentModel(), texture.apply(arms), poseStack, collector, light, state, colour.applyAsInt(arms), order);
        }
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(TownWatch.TYPE.get(), TownWatchRenderer::new);
        }
    }
}
