package com.mechanical.client.clan;

import com.mechanical.Mechanical;
import com.mechanical.clan.ClanNetwork;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** G opens the tribe screen, J the Relations screen: both ask the server for the same view ({@link ClanScreen}, {@link RelationsScreen}). The roster feeds the Tab list ({@link TribeTabList}). */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class ClanClient {
    public static final KeyMapping OPEN = new KeyMapping("key.mechanical.tribe", com.mojang.blaze3d.platform.InputConstants.KEY_G, KeyMapping.Category.MULTIPLAYER);
    public static final KeyMapping RELATIONS = new KeyMapping("key.mechanical.relations", com.mojang.blaze3d.platform.InputConstants.KEY_J, KeyMapping.Category.MULTIPLAYER);
    /** The view asked for opens the Relations screen rather than the tribe page. */
    private static boolean wantRelations;

    @SubscribeEvent
    static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(OPEN);
        event.register(RELATIONS);
    }

    @SubscribeEvent
    static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(ClanNetwork.View.TYPE, (view, context) -> {
            Minecraft mc = Minecraft.getInstance();
            if (view.open()) mc.gui.setScreen(wantRelations ? new RelationsScreen(view.relations()) : new ClanScreen(view));
            else if (mc.gui.screen() instanceof ClanScreen screen) screen.update(view);
            else if (mc.gui.screen() instanceof RelationsScreen screen) screen.update(view.relations());
        });
        event.register(ClanNetwork.Roster.TYPE, (roster, context) -> {
            TribeTabList.roster = roster;
            var level = Minecraft.getInstance().level;
            if (level != null) level.players().forEach(net.minecraft.world.entity.player.Player::refreshDisplayName);
        });
        event.register(com.mechanical.clan.Lands.Entered.TYPE, (land, context) -> LandTitle.show(land));
    }

    /** The name tag over a tribe member's head, in the tribe's colour from the roster. */
    @SubscribeEvent
    static void onName(net.neoforged.neoforge.event.entity.player.PlayerEvent.NameFormat event) {
        var player = event.getEntity();
        if (!player.level().isClientSide() || TribeTabList.roster == null) return;
        for (ClanNetwork.Group tribe : TribeTabList.roster.tribes())
            if (tribe.members().stream().anyMatch(m -> m.id().equals(player.getUUID())))
                event.setDisplayname(event.getDisplayname().copy().withColor(ClanNetwork.readable(tribe.colour())));
    }

    @SubscribeEvent
    static void registerHud(net.neoforged.neoforge.client.event.RegisterGuiLayersEvent event) {
        event.registerBelow(net.neoforged.neoforge.client.gui.VanillaGuiLayers.TITLE, LandTitle.ID, LandTitle::render);
    }

    /** A new server may not send a roster: until it does, Tab shows vanilla's list. */
    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        TribeTabList.roster = null;
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (OPEN.consumeClick()) ask(mc, false);
        while (RELATIONS.consumeClick()) ask(mc, true);
    }

    private static void ask(Minecraft mc, boolean relations) {
        if (mc.player == null || mc.gui.screen() != null) return;
        wantRelations = relations;
        ClientPacketDistributor.sendToServer(new ClanNetwork.Request());
    }

    private ClanClient() {}
}
