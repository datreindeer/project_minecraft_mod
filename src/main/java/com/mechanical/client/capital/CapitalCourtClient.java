package com.mechanical.client.capital;

import java.util.EnumMap;
import java.util.Map;
import java.util.WeakHashMap;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalCourt;
import com.mechanical.capital.CourtKind;

import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Capital's court on the client: one renderer, model layer and skin per {@link CourtKind}. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalCourtClient {
    private static final Map<CourtKind, Identifier> SKINS = new EnumMap<>(CourtKind.class);

    static {
        for (CourtKind k : CourtKind.values()) SKINS.put(k, Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/capital/court_" + k.id + ".png"));
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        for (CourtKind k : CourtKind.values()) event.registerEntityRenderer(CapitalCourt.TYPES.get(k).get(), ctx -> new Renderer(ctx, k));
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (CourtKind k : CourtKind.values()) event.registerLayerDefinition(CapitalCourtModel.layer(k), () -> geometry(k));
    }

    private static LayerDefinition geometry(CourtKind k) {
        return switch (k) {
            case KING -> CapitalCourtGeometry.king();
            case QUEEN -> CapitalCourtGeometry.queen();
            case PRINCE -> CapitalCourtGeometry.prince();
            case PRINCESS -> CapitalCourtGeometry.princess();
            case STEWARD -> CapitalCourtGeometry.steward();
            case MAID -> CapitalCourtGeometry.maid();
            case FOOTMAN -> CapitalCourtGeometry.footman();
            case PAGE -> CapitalCourtGeometry.page();
        };
    }

    private static final class Renderer extends MobRenderer<CapitalCourt, CapitalCourtModel.State, CapitalCourtModel> {
        private final CourtKind kind;
        /** Per person: smoothed weight of the carry pose, of the work pose, and the time of the last update. */
        private final Map<CapitalCourt, float[]> blend = new WeakHashMap<>();

        Renderer(EntityRendererProvider.Context context, CourtKind kind) {
            super(context, new CapitalCourtModel(context.bakeLayer(CapitalCourtModel.layer(kind)), kind), kind.child ? 0.3F : 0.45F);
            this.kind = kind;
        }

        @Override
        public CapitalCourtModel.State createRenderState() {
            return new CapitalCourtModel.State();
        }

        @Override
        public void extractRenderState(CapitalCourt court, CapitalCourtModel.State state, float partialTicks) {
            super.extractRenderState(court, state, partialTicks);
            state.kind = kind;
            state.phase = court.getId();
            int mode = court.mode();
            float tc = mode == 1 ? 1.0F : 0.0F, tw = mode == 2 ? 1.0F : 0.0F;
            float now = court.level().getGameTime() + partialTicks;
            float[] b = blend.computeIfAbsent(court, c -> new float[] {tc, tw, now});
            float dt = Mth.clamp(now - b[2], 0.0F, 10.0F);
            b[2] = now;
            float k = 1.0F - (float) Math.exp(-dt * 0.15F);
            b[0] += (tc - b[0]) * k;
            b[1] += (tw - b[1]) * k;
            state.carry = b[0];
            state.work = b[1];
        }

        @Override
        public Identifier getTextureLocation(CapitalCourtModel.State state) {
            return SKINS.get(state.kind);
        }
    }

    private CapitalCourtClient() {}
}
