package com.mechanical.client.capital;

import java.util.WeakHashMap;

import com.mechanical.Mechanical;
import com.mechanical.capital.ArcherKind;
import com.mechanical.capital.CapitalArcher;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.client.renderer.state.level.CameraRenderState;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Archery Guild on the client: one renderer that picks the model of the kind and gender and its skin. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalArcherClient {
    private static final int KINDS = CapitalArcherPoses.KINDS.length, SKINS = ArcherKind.SKINS;
    private static final Identifier[][][] SKIN = new Identifier[KINDS][2][SKINS];

    static {
        for (int k = 0; k < KINDS; k++)
            for (int g = 0; g < 2; g++)
                for (int n = 0; n < SKINS; n++) // the straw target has one skin
                    SKIN[k][g][n] = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/capital/archer/"
                            + (k == ArcherKind.TARGET.ordinal() ? "target_m_0" : CapitalArcherPoses.KINDS[k] + (g == 0 ? "_m_" : "_f_") + n) + ".png");
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CapitalArcher.TYPE.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (int k = 0; k < KINDS; k++) {
            for (int g = 0; g < 2; g++) {
                int kind = k, gender = g;
                event.registerLayerDefinition(CapitalArcherModel.layer(kind, gender), () -> CapitalArcherGeometry.of(kind, gender));
            }
        }
    }

    private static final class Renderer extends MobRenderer<CapitalArcher, CapitalArcherModel.State, CapitalArcherModel> {
        private final CapitalArcherModel[] models = new CapitalArcherModel[KINDS * 2];
        /** Per archer: smoothed weights of the three modes and the age they were last updated at (NaN before the first frame). */
        private final WeakHashMap<CapitalArcher, float[]> blends = new WeakHashMap<>();

        Renderer(EntityRendererProvider.Context context) {
            super(context, new CapitalArcherModel(context.bakeLayer(CapitalArcherModel.layer(0, 0)), 0, 0), 0.45F);
            for (int k = 0; k < KINDS; k++)
                for (int g = 0; g < 2; g++) models[k * 2 + g] = new CapitalArcherModel(context.bakeLayer(CapitalArcherModel.layer(k, g)), k, g);
        }

        @Override
        public CapitalArcherModel.State createRenderState() {
            return new CapitalArcherModel.State();
        }

        @Override
        public void extractRenderState(CapitalArcher archer, CapitalArcherModel.State state, float partialTicks) {
            super.extractRenderState(archer, state, partialTicks);
            state.kind = archer.kind().ordinal();
            state.gender = archer.female() ? 1 : 0;
            state.skin = Math.floorMod(archer.skin(), SKINS);
            state.mode = archer.mode();
            state.phase = (archer.getId() * 0.6180339F) % 1.0F;
            float age = archer.tickCount + partialTicks;
            int mode = Mth.clamp(state.mode, 0, 2);
            float[] b = blends.computeIfAbsent(archer, key -> new float[] {0.0F, 0.0F, 0.0F, Float.NaN});
            if (Float.isNaN(b[3])) b[mode] = 1.0F;
            float dt = Float.isNaN(b[3]) ? 0.0F : Mth.clamp(age - b[3], 0.0F, 10.0F);
            b[3] = age;
            float k = 1.0F - (float) Math.exp(-dt / 5.0F);
            for (int i = 0; i < 3; i++) b[i] += ((i == mode ? 1.0F : 0.0F) - b[i]) * k;
            state.w0 = b[0];
            state.w1 = b[1];
            state.w2 = b[2];
        }

        @Override
        public void submit(CapitalArcherModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
            model = models[state.kind * 2 + state.gender];
            super.submit(state, poseStack, collector, camera);
        }

        @Override
        protected void scale(CapitalArcherModel.State state, PoseStack poseStack) {
            float s = state.kind == ArcherKind.RECRUIT.ordinal() ? 0.86F : 1.0F; // young
            poseStack.scale(s, s, s);
        }

        @Override
        public Identifier getTextureLocation(CapitalArcherModel.State state) {
            return SKIN[state.kind][state.gender][state.skin];
        }
    }

    private CapitalArcherClient() {}
}
