package com.mechanical.client.village;

import java.util.List;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.model.HumanoidModel;
import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.AgeableMobRenderer;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.HumanoidMobRenderer;
import net.minecraft.client.renderer.entity.VillagerRenderer;
import net.minecraft.client.renderer.entity.layers.CustomHeadLayer;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.resources.Identifier;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemDisplayContext;
import net.minecraft.world.item.ItemStack;

/**
 * Base renderer for anyone drawn with {@link VillagerArmsModel}: villagers, town guards, and later the mayor and town workers.
 * Gives the custom head layer, items in the hands, adult/baby models and half shadow for babies. A subclass picks the base
 * texture ({@link #getTextureLocation}), adds overlay layers (VillagerProfessionLayer, or {@link Overlays} for a fixed list of
 * textures painted to the villager layout) and can name the tool shown in an empty main hand ({@link #tool}).
 */
public abstract class VillagerArmsRenderer<T extends Mob, S extends VillagerArmsRenderState> extends AgeableMobRenderer<T, S, VillagerArmsModel<S>> {
    public static final Identifier VILLAGER_BASE = Identifier.withDefaultNamespace("textures/entity/villager/villager.png");
    public static final Identifier VILLAGER_BABY = Identifier.withDefaultNamespace("textures/entity/villager/villager_baby.png");

    protected VillagerArmsRenderer(EntityRendererProvider.Context context) {
        super(context, new VillagerArmsModel<>(context.bakeLayer(VillagerArmsModel.ADULT)), new VillagerArmsModel<>(context.bakeLayer(VillagerArmsModel.BABY)), 0.5F);
        addLayer(new CustomHeadLayer<>(this, context.getModelSet(), context.getPlayerSkinRenderCache(), VillagerRenderer.CUSTOM_HEAD_TRANSFORMS));
        addLayer(new VillagerItemLayer<>(this));
    }

    /** With models of a subclass of VillagerArmsModel (own poses), baked from the same layers. */
    protected VillagerArmsRenderer(EntityRendererProvider.Context context, VillagerArmsModel<S> adult, VillagerArmsModel<S> baby) {
        super(context, adult, baby, 0.5F);
        addLayer(new CustomHeadLayer<>(this, context.getModelSet(), context.getPlayerSkinRenderCache(), VillagerRenderer.CUSTOM_HEAD_TRANSFORMS));
        addLayer(new VillagerItemLayer<>(this));
    }

    /** The tool of the trade, shown in the main hand when that is empty (never for babies or sleepers); EMPTY for none. */
    protected ItemStack tool(T entity) {
        return ItemStack.EMPTY;
    }

    /** ITEM for a hand that holds something, as illagers and zombies do; override for bows and the like. */
    protected HumanoidModel.ArmPose armPose(T entity, S state, HumanoidArm arm) {
        return (arm == HumanoidArm.RIGHT ? state.rightHandItemState : state.leftHandItemState).isEmpty() ? HumanoidModel.ArmPose.EMPTY : HumanoidModel.ArmPose.ITEM;
    }

    @Override
    public void extractRenderState(T entity, S state, float partialTicks) {
        super.extractRenderState(entity, state, partialTicks);
        HumanoidMobRenderer.extractHumanoidRenderState(entity, state, partialTicks, itemModelResolver);
        if (entity.getMainHandItem().isEmpty() && !state.isBaby && !entity.isSleeping()) {
            ItemStack tool = tool(entity);
            if (!tool.isEmpty()) {
                boolean right = state.mainArm == HumanoidArm.RIGHT;
                itemModelResolver.updateForLiving(right ? state.rightHandItemState : state.leftHandItemState, tool,
                        right ? ItemDisplayContext.THIRD_PERSON_RIGHT_HAND : ItemDisplayContext.THIRD_PERSON_LEFT_HAND, entity);
                if (right) state.rightHandItemStack = tool;
                else state.leftHandItemStack = tool;
            }
        }
        state.rightArmPose = armPose(entity, state, HumanoidArm.RIGHT);
        state.leftArmPose = armPose(entity, state, HumanoidArm.LEFT);
    }

    @Override
    protected float getShadowRadius(S state) {
        float radius = super.getShadowRadius(state);
        return state.isBaby ? radius * 0.5F : radius;
    }

    /** Textures painted to the villager layout drawn over the base one, in order (a biome type, then clothes...). */
    public static class Overlays<S extends VillagerArmsRenderState> extends RenderLayer<S, VillagerArmsModel<S>> {
        private final List<Identifier> textures;

        public Overlays(RenderLayerParent<S, VillagerArmsModel<S>> renderer, List<Identifier> textures) {
            super(renderer);
            this.textures = textures;
        }

        @Override
        public void submit(PoseStack poseStack, SubmitNodeCollector collector, int lightCoords, S state, float yRot, float xRot) {
            if (state.isInvisible) return;
            for (int i = 0; i < textures.size(); i++) {
                renderColoredCutoutModel(getParentModel(), textures.get(i), poseStack, collector, lightCoords, state, -1, i + 1);
            }
        }
    }
}
