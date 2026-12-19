package com.mechanical.client.village;

import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.village.TownTitles;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** The towns' Barons and Baronesses (village.TownTitles) in the name tags over players' heads. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class TownTitleClient {
    private static List<TownTitles.Titles.Entry> titles = List.of();

    private TownTitleClient() {}

    @SubscribeEvent
    static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(TownTitles.Titles.TYPE, (t, context) -> {
            titles = t.titles();
            var level = Minecraft.getInstance().level;
            if (level != null) level.players().forEach(Player::refreshDisplayName);
        });
    }

    @SubscribeEvent
    static void onName(PlayerEvent.NameFormat event) {
        if (!event.getEntity().level().isClientSide()) return;
        Component t = TownTitles.Titles.of(titles, event.getEntity().getUUID(), event.getDisplayname());
        if (t != null) event.setDisplayname(t);
    }
}
