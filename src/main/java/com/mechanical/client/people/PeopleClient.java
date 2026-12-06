package com.mechanical.client.people;

import com.mechanical.Mechanical;
import com.mechanical.people.People;
import com.mechanical.people.TribeDialog;

import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class PeopleClient {
    private static final OakQuestScreen.Style MAYOR = new OakQuestScreen.Style(com.mechanical.village.MayorQuests.QUESTS, "quest.mechanical.mayor.",
            "gui.mechanical.mayor_quests.", () -> new net.minecraft.world.item.ItemStack(com.mechanical.village.MayorQuests.TOWN_SIGNET.get()),
            new int[] {0xEE2A1416, 0xFFB0883C, 0xFFE8C66A, 0x30FFE0B0, 0xFF1C0E0F, 0xFF5A2A26, 0xFF2A1618, 0xFFF0D8A0, 0xFFEFE4D2,
                    0xFFD8C8AE, 0xFF9C8A78, 0xFFB8D07A, 0xFFF2C64A, 0xFF5E4A44, 0xFFE07A5A, 0xFF140A0A, 0xFF180C0C, 0xFF341A1A, 0xFF402222});

    @SubscribeEvent
    static void registerRenderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(People.TRIBESPERSON.get(), TribespersonRenderer::new);
        event.registerEntityRenderer(People.MINER.get(), TribespersonRenderer::new);
    }

    @SubscribeEvent
    static void registerLayers(EntityRenderersEvent.RegisterLayerDefinitions event) {
        event.registerLayerDefinition(TribeCapeModel.ELDER, TribeCapeModel::createElder);
        event.registerLayerDefinition(TribeCapeModel.TRADER, TribeCapeModel::createTrader);
        event.registerLayerDefinition(TribeCapeModel.OAK, TribeCapeModel::createOak);
    }

    /** Tribespeople are drawn by the player renderers (their state is an AvatarRenderState): the cape layer goes on those. */
    @SubscribeEvent
    static void addLayers(EntityRenderersEvent.AddLayers event) {
        for (var skin : event.getSkins()) {
            var renderer = event.getPlayerRenderer(skin);
            if (renderer != null) renderer.addLayer(new TribeCapeLayer((net.minecraft.client.renderer.entity.player.AvatarRenderer<?>) renderer, event.getEntityModels()));
        }
    }

    /** An envoy speaks: show the talk screen (payload handlers run on the main thread). */
    @SubscribeEvent
    static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(TribeDialog.Open.TYPE, (payload, context) -> Minecraft.getInstance().gui.setScreen(new TribeDialogScreen(payload)));
        event.register(com.mechanical.people.SpawnIntro.Open.TYPE, (payload, context) -> {
            var gui = Minecraft.getInstance().gui;
            if (payload.points() <= 0) {
                if (gui.screen() instanceof SpawnIntroScreen) gui.setScreen(null);
            } else if (!(gui.screen() instanceof SpawnIntroScreen)) gui.setScreen(new SpawnIntroScreen(payload.world(), payload.points()));
        });
        event.register(com.mechanical.people.SpawnIntro.ChoiceOpen.TYPE, (payload, context) -> {
            var gui = Minecraft.getInstance().gui;
            if (payload.blocks().isEmpty()) {
                if (gui.screen() instanceof SpawnChoiceScreen) gui.setScreen(null);
            } else if (gui.screen() instanceof SpawnChoiceScreen s) s.update(payload.blocks());
            else gui.setScreen(new SpawnChoiceScreen(payload.blocks()));
        });
        event.register(com.mechanical.people.CaravanTrade.Open.TYPE, (payload, context) -> {
            if (Minecraft.getInstance().gui.screen() instanceof CaravanTradeScreen s && s.entity() == payload.entity()) s.update(payload);
            else Minecraft.getInstance().gui.setScreen(new CaravanTradeScreen(payload));
        });
        event.register(com.mechanical.people.OakQuests.Open.TYPE, (payload, context) -> {
            Minecraft.getInstance().gui.setScreen(new OakQuestScreen(payload));
        });
        // the mayor's line, in the same screen dressed in the town's burgundy and gold
        event.register(com.mechanical.village.MayorQuests.Open.TYPE, (payload, context) -> {
            Minecraft.getInstance().gui.setScreen(new OakQuestScreen(payload.open(),
                    MAYOR, () -> net.neoforged.neoforge.client.network.ClientPacketDistributor.sendToServer(new com.mechanical.village.MayorQuests.HandIn(payload.open().entity()))));
        });
    }

    @SubscribeEvent
    static void registerQuestSync(RegisterClientPayloadHandlersEvent event) {
        event.register(com.mechanical.people.QuestSync.Lines.TYPE, (payload, context) -> NpcQuestLines.set(payload.lines(), MAYOR));
    }

    @SubscribeEvent
    static void onLogout(net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent.LoggingOut event) {
        NpcQuestLines.clear();
    }

    private PeopleClient() {}
}
