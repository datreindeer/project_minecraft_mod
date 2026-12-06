package com.mechanical.client.capital;

import java.util.WeakHashMap;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalMage;
import com.mechanical.capital.MageKind;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.entity.layers.EyesLayer;
import net.minecraft.client.renderer.rendertype.RenderType;
import net.minecraft.client.renderer.rendertype.RenderTypes;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Mage Guild on the client: one renderer that picks the model of the mage's kind and gender, its skin and the glow over it. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalMageClient {
    private static final int KINDS = CapitalMageGeometry.KINDS.length;
    private static final Identifier[][][] SKIN = new Identifier[KINDS][2][MageKind.SKINS];
    private static final RenderType[][][] GLOW = new RenderType[KINDS][2][MageKind.SKINS];

    static {
        for (int k = 0; k < KINDS; k++)
            for (int g = 0; g < 2; g++)
                for (int n = 0; n < MageKind.SKINS; n++) {
                    String base = "textures/entity/capital/mage/" + CapitalMageGeometry.KINDS[k] + (g == 0 ? "_m_" : "_f_") + n;
                    SKIN[k][g][n] = Identifier.fromNamespaceAndPath(Mechanical.MODID, base + ".png");
                    GLOW[k][g][n] = RenderTypes.eyes(Identifier.fromNamespaceAndPath(Mechanical.MODID, base + "_glow.png"));
                }
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CapitalMage.TYPE.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (int k = 0; k < KINDS; k++) {
            for (int g = 0; g < 2; g++) {
                int kind = k, gender = g;
                event.registerLayerDefinition(CapitalMageModel.layer(kind, gender), () -> CapitalMageGeometry.of(kind, gender));
            }
        }
    }

    private static final class Renderer extends MobRenderer<CapitalMage, CapitalMageModel.State, CapitalMageModel> {
        private final CapitalMageModel[] models = new CapitalMageModel[KINDS * 2];
        /** Per mage: smoothed weights of the three modes, the age they were last updated at (NaN before the first frame). */
        private final WeakHashMap<CapitalMage, float[]> blends = new WeakHashMap<>();

        Renderer(EntityRendererProvider.Context context) {
            super(context, new CapitalMageModel(context.bakeLayer(CapitalMageModel.layer(0, 0)), 0, 0), 0.45F);
            for (int k = 0; k < KINDS; k++)
                for (int g = 0; g < 2; g++) models[k * 2 + g] = new CapitalMageModel(context.bakeLayer(CapitalMageModel.layer(k, g)), k, g);
            addLayer(new EyesLayer<CapitalMageModel.State, CapitalMageModel>(this) {
                @Override
                public RenderType renderType() {
                    return GLOW[0][0][0];
                }

                @Override
                public void submit(PoseStack pose, SubmitNodeCollector collector, int light, CapitalMageModel.State state, float yRot, float xRot) {
                    collector.order(1).submitModel(getParentModel(), state, pose, GLOW[state.kind][state.gender][state.skin], light, OverlayTexture.NO_OVERLAY, state.outlineColor);
                }
            });
        }

        @Override
        public CapitalMageModel.State createRenderState() {
            return new CapitalMageModel.State();
        }

        @Override
        public void extractRenderState(CapitalMage mage, CapitalMageModel.State state, float partialTicks) {
            super.extractRenderState(mage, state, partialTicks);
            state.kind = mage.kind().ordinal();
            state.gender = mage.female() ? 1 : 0;
            state.skin = Math.floorMod(mage.skin(), MageKind.SKINS);
            state.phase = (mage.getId() * 0.6180339F) % 1.0F;
            float age = mage.tickCount + partialTicks;
            int mode = Mth.clamp(mage.mode(), 0, 2);
            float[] b = blends.computeIfAbsent(mage, key -> new float[] {0.0F, 0.0F, 0.0F, Float.NaN});
            if (Float.isNaN(b[3])) b[mode] = 1.0F; // seen for the first time: starts in its pose
            float dt = Float.isNaN(b[3]) ? 0.0F : Mth.clamp(age - b[3], 0.0F, 10.0F);
            b[3] = age;
            float k = 1.0F - (float) Math.exp(-dt / 6.0F);
            for (int i = 0; i < 3; i++) b[i] += ((i == mode ? 1.0F : 0.0F) - b[i]) * k;
            state.w0 = b[0];
            state.w1 = b[1];
            state.w2 = b[2];
        }

        @Override
        public void submit(CapitalMageModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
            model = models[state.kind * 2 + state.gender];
            super.submit(state, poseStack, collector, camera);
        }

        @Override
        protected void scale(CapitalMageModel.State state, PoseStack poseStack) {
            float s = state.kind == MageKind.APPRENTICE.ordinal() ? 0.86F : 1.0F; // young; keep in step with the script's SCALE
            poseStack.scale(s, s, s);
        }

        @Override
        public Identifier getTextureLocation(CapitalMageModel.State state) {
            return SKIN[state.kind][state.gender][state.skin];
        }
    }

    private CapitalMageClient() {}
}
