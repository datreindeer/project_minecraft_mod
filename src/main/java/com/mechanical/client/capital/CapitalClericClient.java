package com.mechanical.client.capital;

import java.util.WeakHashMap;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalCleric;
import com.mechanical.capital.ClericKind;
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

/** The Cathedral's and Temple's people on the client: one renderer that picks the model of the kind and gender and its skin. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalClericClient {
    private static final ClericKind[] KINDS = ClericKind.values();
    private static final Identifier[][][] SKIN = new Identifier[KINDS.length][2][ClericKind.SKINS];

    static {
        for (ClericKind k : KINDS)
            for (int g = 0; g < 2; g++)
                for (int n = 0; n < ClericKind.SKINS; n++)
                    SKIN[k.ordinal()][g][n] = Identifier.fromNamespaceAndPath(Mechanical.MODID,
                            "textures/entity/capital/cleric/" + k.id + (g == 0 ? "_m_" : "_f_") + n + ".png");
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CapitalCleric.TYPE.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (ClericKind k : KINDS) {
            for (int g = 0; g < 2; g++) {
                int gender = g;
                if (k.has(g == 1)) event.registerLayerDefinition(CapitalClericModel.layer(k, g), () -> CapitalClericGeometry.of(k.ordinal(), gender));
            }
        }
    }

    private static final class Renderer extends MobRenderer<CapitalCleric, CapitalClericModel.State, CapitalClericModel> {
        private final CapitalClericModel[] models = new CapitalClericModel[KINDS.length * 2];
        /** Per cleric: smoothed weights of the three modes and the age they were last updated at (NaN before the first frame). */
        private final WeakHashMap<CapitalCleric, float[]> blends = new WeakHashMap<>();

        Renderer(EntityRendererProvider.Context context) {
            super(context, new CapitalClericModel(context.bakeLayer(CapitalClericModel.layer(ClericKind.ARCHBISHOP, 0)), ClericKind.ARCHBISHOP, 0), 0.45F);
            for (ClericKind k : KINDS)
                for (int g = 0; g < 2; g++)
                    if (k.has(g == 1)) models[k.ordinal() * 2 + g] = new CapitalClericModel(context.bakeLayer(CapitalClericModel.layer(k, g)), k, g);
        }

        @Override
        public CapitalClericModel.State createRenderState() {
            return new CapitalClericModel.State();
        }

        @Override
        public void extractRenderState(CapitalCleric cleric, CapitalClericModel.State state, float partialTicks) {
            super.extractRenderState(cleric, state, partialTicks);
            state.kind = cleric.kind();
            state.gender = cleric.female() ? 1 : 0;
            state.skin = Math.floorMod(cleric.skin(), ClericKind.SKINS);
            state.activity = Math.floorMod(cleric.activity(), state.kind.activities);
            state.placed = cleric.placed();
            state.phase = (cleric.getId() * 0.6180339F) % 1.0F;
            float age = cleric.tickCount + partialTicks;
            int mode = Mth.clamp(cleric.mode(), 0, 2);
            float[] b = blends.computeIfAbsent(cleric, key -> new float[] {0.0F, 0.0F, 0.0F, Float.NaN});
            if (Float.isNaN(b[3])) b[mode] = 1.0F; // seen for the first time: starts in its pose
            float dt = Float.isNaN(b[3]) ? 0.0F : Mth.clamp(age - b[3], 0.0F, 10.0F);
            b[3] = age;
            float k = 1.0F - (float) Math.exp(-dt / 7.0F); // unhurried: they kneel and rise slowly
            for (int i = 0; i < 3; i++) b[i] += ((i == mode ? 1.0F : 0.0F) - b[i]) * k;
            state.w0 = b[0];
            state.w1 = b[1];
            state.w2 = b[2];
        }

        @Override
        public void submit(CapitalClericModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
            model = models[state.kind.ordinal() * 2 + state.gender];
            super.submit(state, poseStack, collector, camera);
        }

        @Override
        protected void scale(CapitalClericModel.State state, PoseStack poseStack) {
            float s = state.kind.scale();
            poseStack.scale(s, s, s);
        }

        @Override
        public Identifier getTextureLocation(CapitalClericModel.State state) {
            return SKIN[state.kind.ordinal()][state.gender][state.skin];
        }
    }

    private CapitalClericClient() {}
}
