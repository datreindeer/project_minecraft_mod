package com.mechanical.client.capital;

import java.util.EnumMap;
import java.util.Map;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalGuard;
import com.mechanical.capital.GuardKind;

import net.minecraft.client.model.geom.builders.LayerDefinition;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.MobRenderer;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/** The Capital's guards on the client: one renderer, model layer and skin per {@link GuardKind}. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class CapitalGuardClient {
    private static final Map<GuardKind, Identifier> SKINS = new EnumMap<>(GuardKind.class);

    static {
        for (GuardKind k : GuardKind.values()) SKINS.put(k, Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/capital/" + k.id + ".png"));
    }

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        for (GuardKind k : GuardKind.values()) event.registerEntityRenderer(CapitalGuard.TYPES.get(k).get(), ctx -> new Renderer(ctx, k));
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        for (GuardKind k : GuardKind.values()) event.registerLayerDefinition(CapitalGuardModel.layer(k), () -> geometry(k));
    }

    private static LayerDefinition geometry(GuardKind k) {
        return switch (k) {
            case GUARD -> CapitalGuardGeometry.guard();
            case SPEARMAN -> CapitalGuardGeometry.spearman();
            case HALBERDIER -> CapitalGuardGeometry.halberdier();
            case CROSSBOWMAN -> CapitalGuardGeometry.crossbowman();
            case SERGEANT -> CapitalGuardGeometry.sergeant();
            case CAPTAIN -> CapitalGuardGeometry.captain();
            case ROYAL_GUARD -> CapitalGuardGeometry.royalGuard();
            case ROYAL_SHIELD -> CapitalGuardGeometry.royalShield();
            case ROYAL_CHAMPION -> CapitalGuardGeometry.royalChampion();
            case GENERAL -> CapitalGuardGeometry.general();
        };
    }

    private static final class Renderer extends MobRenderer<CapitalGuard, CapitalGuardModel.State, CapitalGuardModel> {
        private final GuardKind kind;

        Renderer(EntityRendererProvider.Context context, GuardKind kind) {
            super(context, new CapitalGuardModel(context.bakeLayer(CapitalGuardModel.layer(kind))), kind == GuardKind.GENERAL ? 0.85F : 0.5F);
            this.kind = kind;
        }

        @Override
        public CapitalGuardModel.State createRenderState() {
            return new CapitalGuardModel.State();
        }

        @Override
        public void extractRenderState(CapitalGuard guard, CapitalGuardModel.State state, float partialTicks) {
            super.extractRenderState(guard, state, partialTicks);
            state.kind = kind;
            state.mode = guard.mode();
            state.slot = guard.slot();
            state.phase = (guard.getId() * 0.6180339F) % 1.0F;
            state.turn = Mth.wrapDegrees(guard.yBodyRot - guard.yBodyRotO);
            state.clock = (guard.level().getGameTime() % 20L) + partialTicks;
        }

        @Override
        public Identifier getTextureLocation(CapitalGuardModel.State state) {
            return SKINS.get(state.kind);
        }
    }

    private CapitalGuardClient() {}
}
