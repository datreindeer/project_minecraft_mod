package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.people.LindholtFolk;

import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The folk of Lindholt on the client: one renderer, the body set follows the kind and the skin the kind and look
 * (textures/entity/lindholt/&lt;kind&gt;_&lt;look&gt;.png, scripts/gen_lindholt_art.py).
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class LindholtClient {
    /** Skins per kind: hunters, gatherers, children, Aldric. */
    static final int[] LOOKS = {3, 3, 2, 1};
    private static final String[] KINDS = {"hunter", "gatherer", "child", "elder"};
    private static final Identifier[][] SKINS = new Identifier[4][];
    private static final float[] SHADOW = {0.42F, 0.38F, 0.24F, 0.4F};

    static {
        for (int k = 0; k < 4; k++) {
            SKINS[k] = new Identifier[LOOKS[k]];
            for (int v = 0; v < LOOKS[k]; v++)
                SKINS[k][v] = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/lindholt/" + KINDS[k] + "_" + v + ".png");
        }
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(LindholtFolk.TYPE.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(LindholtModel.LAYER, LindholtGeometry::lindholtFolk);
    }

    private static final class Renderer extends MobRenderer<LindholtFolk, LindholtModel.State, LindholtModel> {
        Renderer(EntityRendererProvider.Context context) {
            super(context, new LindholtModel(context.bakeLayer(LindholtModel.LAYER)), 0.4F);
        }

        @Override
        public LindholtModel.State createRenderState() {
            return new LindholtModel.State();
        }

        @Override
        public void extractRenderState(LindholtFolk f, LindholtModel.State state, float partialTicks) {
            super.extractRenderState(f, state, partialTicks);
            state.kind = f.kind();
            state.look = f.look();
            state.task = f.task();
            state.swing = f.getSwingAnimation(partialTicks);
            state.phase = (f.getId() * 0.6180339F) % 1.0F;
            state.shadowRadius = SHADOW[Mth.clamp(state.kind, 0, 3)];
        }

        @Override
        public Identifier getTextureLocation(LindholtModel.State state) {
            Identifier[] skins = SKINS[Mth.clamp(state.kind, 0, 3)];
            return skins[Math.floorMod(state.look, skins.length)];
        }
    }

    private LindholtClient() {}
}
