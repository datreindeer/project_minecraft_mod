package com.mechanical.client.village;

import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.village.TownFolk;
import com.mechanical.village.TownMayor;
import com.mechanical.village.TownWorker;
import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.renderer.SubmitNodeCollector;
import net.minecraft.client.renderer.entity.EntityRendererProvider;
import net.minecraft.client.renderer.entity.RenderLayerParent;
import net.minecraft.client.renderer.entity.layers.RenderLayer;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;

/**
 * The mayor and the town workers on {@link VillagerArmsModel}: a plains villager with their clothes as an overlay painted to
 * the villager layout (scripts/gen_town_folk.py): the mayor's crimson fur-trimmed robe, chain of office and velvet cap; each
 * worker the dress of his trade. The workers hold their tools (TownWorker sets them in hand).
 */
public final class TownFolkRenderers {
    private static final Identifier PLAINS = Identifier.withDefaultNamespace("textures/entity/villager/type/plains.png");

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/entity/town/" + name + ".png");
    }

    public static class Mayor extends VillagerArmsRenderer<TownMayor, VillagerArmsRenderState> {
        public Mayor(EntityRendererProvider.Context context) {
            super(context);
            addLayer(new Overlays<>(this, List.of(PLAINS, tex("mayor"))));
            addLayer(new ArmsLayer<>(this, arms -> ROBE, com.mechanical.village.Heraldry::fieldRgb, 3)); // his robe in the town's colour
            addLayer(new MayorCapeLayer(this, context));
        }

        private static final Identifier ROBE = tex("mayor_cloth");

        @Override
        public void extractRenderState(TownMayor mayor, VillagerArmsRenderState state, float partialTicks) {
            super.extractRenderState(mayor, state, partialTicks);
            state.arms = mayor.arms();
        }

        @Override
        public Identifier getTextureLocation(VillagerArmsRenderState state) {
            return VILLAGER_BASE;
        }

        @Override
        public VillagerArmsRenderState createRenderState() {
            return new VillagerArmsRenderState();
        }
    }

    /** A worker's state: which trade's clothes to draw. */
    public static class WorkerState extends VillagerArmsRenderState {
        public int role;
    }

    public static class Worker extends VillagerArmsRenderer<TownWorker, WorkerState> {
        private static final Identifier MESSENGER_FIELD = tex("worker_messenger_field"), MESSENGER_METAL = tex("worker_messenger_metal");
        private static final List<Identifier> CLOTHES = java.util.Arrays.stream(TownWorker.Role.values()).map(r -> tex("worker_" + r.id())).toList();

        public Worker(EntityRendererProvider.Context context) {
            super(context);
            addLayer(new Overlays<>(this, List.of(PLAINS)));
            addLayer(new RenderLayer<WorkerState, VillagerArmsModel<WorkerState>>(this) {
                @Override
                public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, WorkerState state, float yRot, float xRot) {
                    if (!state.isInvisible) renderColoredCutoutModel(getParentModel(), CLOTHES.get(state.role), poseStack, collector, light, state, -1, 2);
                }
            });
            // the messenger in his town's arms: the tunic in the field, the quarters in the metal
            addLayer(new ArmsLayer<WorkerState>(this, arms -> MESSENGER_FIELD, com.mechanical.village.Heraldry::fieldRgb, 3) {
                @Override
                public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, WorkerState state, float yRot, float xRot) {
                    if (state.role == TownWorker.Role.MESSENGER.ordinal()) super.submit(poseStack, collector, light, state, yRot, xRot);
                }
            });
            addLayer(new ArmsLayer<WorkerState>(this, arms -> MESSENGER_METAL, com.mechanical.village.Heraldry::metalRgb, 4) {
                @Override
                public void submit(PoseStack poseStack, SubmitNodeCollector collector, int light, WorkerState state, float yRot, float xRot) {
                    if (state.role == TownWorker.Role.MESSENGER.ordinal()) super.submit(poseStack, collector, light, state, yRot, xRot);
                }
            });
        }

        @Override
        public void extractRenderState(TownWorker worker, WorkerState state, float partialTicks) {
            super.extractRenderState(worker, state, partialTicks);
            state.role = worker.role().ordinal();
            state.arms = worker.arms();
        }

        @Override
        public Identifier getTextureLocation(WorkerState state) {
            return VILLAGER_BASE;
        }

        @Override
        public WorkerState createRenderState() {
            return new WorkerState();
        }
    }

    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Registration {
        @SubscribeEvent
        static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
            event.registerEntityRenderer(TownFolk.MAYOR.get(), Mayor::new);
            event.registerEntityRenderer(TownFolk.WORKER.get(), Worker::new);
            event.registerEntityRenderer(com.mechanical.people.Wizards.TOWN_WIZARD.get(), TownWizardRenderer.Renderer::new);
        }

        @SubscribeEvent
        static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
            event.registerLayerDefinition(MayorCapeLayer.LAYER, MayorCapeLayer::createLayer);
            event.registerLayerDefinition(TownWizardRenderer.LAYER, TownWizardGeometry::extras);
        }
    }

    private TownFolkRenderers() {}
}
