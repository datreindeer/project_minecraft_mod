package com.mechanical.client.capital;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalFighter;
import com.mechanical.capital.MeleeKind;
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

import java.util.WeakHashMap;

/** The Melee Guild on the client: one renderer that picks the model of the fighter's kind and gender and its skin. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalFighterClient {
    private static final int KINDS = CapitalFighterPoses.KINDS.length;
    private static final Identifier[][][] SKIN = new Identifier[KINDS][2][MeleeKind.SKINS];

    static {
        for (int j = 0; j < KINDS; j++)
            for (int g = 0; g < 2; g++)
                for (int n = 0; n < MeleeKind.SKINS; n++)
                    SKIN[j][g][n] = Identifier.fromNamespaceAndPath(Mechanical.MODID,
                            "textures/entity/capital/melee/" + CapitalFighterPoses.KINDS[j] + (g == 0 ? "_m_" : "_f_") + n + ".png");
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(CapitalFighter.TYPE.get(), Renderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (int j = 0; j < KINDS; j++) {
            for (int g = 0; g < 2; g++) {
                int kind = j, gender = g;
                event.registerLayerDefinition(CapitalFighterModel.layer(kind, gender), () -> CapitalFighterGeometry.of(kind, gender));
            }
        }
    }

    private static final class Renderer extends MobRenderer<CapitalFighter, CapitalFighterModel.State, CapitalFighterModel> {
        private final CapitalFighterModel[] models = new CapitalFighterModel[KINDS * 2];
        /** Per fighter: smoothed weights of the three modes and the age they were last updated at (NaN before the first frame). */
        private final WeakHashMap<CapitalFighter, float[]> blends = new WeakHashMap<>();

        Renderer(EntityRendererProvider.Context context) {
            super(context, new CapitalFighterModel(context.bakeLayer(CapitalFighterModel.layer(0, 0)), 0, 0), 0.45F);
            for (int j = 0; j < KINDS; j++)
                for (int g = 0; g < 2; g++) models[j * 2 + g] = new CapitalFighterModel(context.bakeLayer(CapitalFighterModel.layer(j, g)), j, g);
        }

        @Override
        public CapitalFighterModel.State createRenderState() {
            return new CapitalFighterModel.State();
        }

        @Override
        public void extractRenderState(CapitalFighter fighter, CapitalFighterModel.State state, float partialTicks) {
            super.extractRenderState(fighter, state, partialTicks);
            state.kind = fighter.kind().ordinal();
            state.gender = fighter.female() ? 1 : 0;
            state.skin = Math.floorMod(fighter.skin(), MeleeKind.SKINS);
            state.act = fighter.act().ordinal();
            state.inStep = fighter.inStep();
            state.placed = fighter.placed();
            state.clock = fighter.level().getGameTime() % 4800 + partialTicks; // 4800: a whole number of the 48-tick loops
            state.phase = (fighter.getId() * 0.6180339F) % 1.0F;
            float age = fighter.tickCount + partialTicks;
            int mode = Mth.clamp(fighter.mode(), 0, 2);
            float[] b = blends.computeIfAbsent(fighter, key -> new float[] {0.0F, 0.0F, 0.0F, Float.NaN});
            if (Float.isNaN(b[3])) b[mode] = 1.0F; // one seen for the first time starts in its pose
            float dt = Float.isNaN(b[3]) ? 0.0F : Mth.clamp(age - b[3], 0.0F, 10.0F);
            b[3] = age;
            float k = 1.0F - (float) Math.exp(-dt / 5.0F);
            for (int i = 0; i < 3; i++) b[i] += ((i == mode ? 1.0F : 0.0F) - b[i]) * k;
            state.w0 = b[0];
            state.w1 = b[1];
            state.w2 = b[2];
        }

        @Override
        public void submit(CapitalFighterModel.State state, PoseStack poseStack, SubmitNodeCollector collector, CameraRenderState camera) {
            model = models[state.kind * 2 + state.gender];
            super.submit(state, poseStack, collector, camera);
        }

        @Override
        protected void scale(CapitalFighterModel.State state, PoseStack poseStack) {
            if (state.kind == MeleeKind.GUILDMASTER.ordinal()) poseStack.scale(1.06F, 1.04F, 1.06F); // broad
        }

        @Override
        public Identifier getTextureLocation(CapitalFighterModel.State state) {
            return SKIN[state.kind][state.gender][state.skin];
        }
    }

    private CapitalFighterClient() {}
}
