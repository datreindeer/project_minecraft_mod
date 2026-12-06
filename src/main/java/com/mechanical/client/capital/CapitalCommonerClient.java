package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalCommoner;
import com.mechanical.capital.CapitalCommonerLook;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Capital's common folk on the client: one renderer; the skin follows the variant (textures/entity/capital/commoner/&lt;group&gt;_&lt;n&gt;.png). */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalCommonerClient {
    private static final String[] GROUPS = {"man", "woman", "boy", "girl"};
    private static final Identifier[][] SKINS = new Identifier[4][CapitalCommonerLook.SKINS];
    /** 32 model units are two blocks at scale 1; the folk stand 1.85 tall at build 1. */
    private static final float SCALE = 0.925F;

    static {
        for (int g = 0; g < 4; g++)
            for (int s = 0; s < CapitalCommonerLook.SKINS; s++)
                SKINS[g][s] = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/capital/commoner/" + GROUPS[g] + "_" + s + ".png");
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CapitalCommoner.TYPE.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(CapitalCommonerModel.LAYER, CapitalCommonerGeometry::commoner);
    }

    private static final class Renderer extends MobRenderer<CapitalCommoner, CapitalCommonerModel.State, CapitalCommonerModel> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new CapitalCommonerModel(context.bakeLayer(CapitalCommonerModel.LAYER)), 0.35F);
        }

        @Override
        public CapitalCommonerModel.State createRenderState() {
            return new CapitalCommonerModel.State();
        }

        @Override
        public void extractRenderState(CapitalCommoner c, CapitalCommonerModel.State state, float partialTicks) {
            super.extractRenderState(c, state, partialTicks);
            state.variant = c.variant();
            state.act = c.act();
            state.phase = (c.getId() * 0.6180339F) % 1.0F;
            state.elder = CapitalCommoner.elder(state.variant);
        }

        @Override
        protected void scale(CapitalCommonerModel.State state, PoseStack poseStack) {
            int v = Math.max(0, state.variant), g = CapitalCommoner.group(v), b = Mth.clamp(CapitalCommoner.build(v), 0, CapitalCommonerLook.BUILDS - 1);
            float hs = CapitalCommonerLook.BUILD[b][0] * CapitalCommonerLook.BASE_H[g] * SCALE, ws = CapitalCommonerLook.BUILD[b][1] * SCALE;
            poseStack.scale(ws, hs, ws);
        }

        @Override
        public Identifier getTextureLocation(CapitalCommonerModel.State state) {
            int v = Math.max(0, state.variant);
            return SKINS[CapitalCommoner.group(v)][Mth.clamp(CapitalCommoner.skin(v), 0, CapitalCommonerLook.SKINS - 1)];
        }
    }

    private CapitalCommonerClient() {}
}
