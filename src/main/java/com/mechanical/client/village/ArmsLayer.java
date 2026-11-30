package com.mechanical.client.village;

import java.util.function.Function;
import java.util.function.ToIntFunction;

import com.mechanical.village.Heraldry;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.Identifier;

/**
 * A part of the town's clothes painted in grey or white on the villager layout and tinted with a colour of the wearer's town
 * arms (the field, or the metal): a guard's tabard, its edge and charge, the mayor's robe and cape. Red and gold until the
 * arms are known.
 */
public class ArmsLayer<S extends VillagerArmsRenderState> extends RenderLayer<S, VillagerArmsModel<S>> {
    private final Function<Heraldry, Identifier> texture;
    private final ToIntFunction<Heraldry> colour;
    private final int order;

    public ArmsLayer(RenderLayerParent<S, VillagerArmsModel<S>> parent, Function<Heraldry, Identifier> texture, ToIntFunction<Heraldry> colour, int order) {
        super(parent);
        this.texture = texture;
        this.colour = colour;
        this.order = order;
    }

    @Override
    public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, S state, float yRot, float xRot) {
        if (state.isInvisible) return;
        Heraldry arms = state.arms != null ? state.arms : Heraldry.DEFAULT;
        renderColoredCutoutModel(getParentModel(), texture.apply(arms), poseStack, collector, light, state, colour.applyAsInt(arms), order);
    }
}
