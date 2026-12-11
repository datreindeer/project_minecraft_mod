package com.mechanical.client;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.capital.FurnitureUse;
import com.mechanical.people.WardMemories;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FontDescription;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** Furniture on the client (capital.FurnitureUse): the stool's seat is never drawn, and notes, books and Weathered Letters open as a book. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class FurnitureClient {
    private static final FontDescription RUNE_FONT = new FontDescription.Resource(Identifier.withDefaultNamespace("alt"));

    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(FurnitureUse.SEAT.get(), NoopRenderer::new);
    }

    @SubscribeEvent
    static void handlers(RegisterClientPayloadHandlersEvent event) {
        event.register(FurnitureUse.Lore.TYPE, (payload, context) -> {
            // a Weathered Letter not yet translated (people.WardMemories): the same pages in the enchanting table's glyphs
            boolean runes = payload.key().startsWith(WardMemories.RUNES);
            String key = runes ? payload.key().substring(WardMemories.RUNES.length()) : payload.key();
            List<Component> pages = new ArrayList<>();
            for (int i = 1; Language.getInstance().has(key + ".page." + i); i++)
                pages.add(runes ? Component.translatable(key + ".page." + i).withStyle(s -> s.withFont(RUNE_FONT)) : Component.translatable(key + ".page." + i));
            if (!pages.isEmpty()) Minecraft.getInstance().gui.setScreen(new BookViewScreen(new BookViewScreen.BookAccess(pages)));
        });
    }

    private FurnitureClient() {}
}
