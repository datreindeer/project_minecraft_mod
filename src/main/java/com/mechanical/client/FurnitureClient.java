package com.mechanical.client;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.capital.FurnitureUse;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.inventory.BookViewScreen;
import net.minecraft.client.renderer.entity.NoopRenderer;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.EntityRenderersEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/** Furniture on the client (capital.FurnitureUse): the stool's seat is never drawn, and notes and books open as a book. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class FurnitureClient {
    @SubscribeEvent
    static void renderers(EntityRenderersEvent.RegisterRenderers event) {
        event.registerEntityRenderer(FurnitureUse.SEAT.get(), NoopRenderer::new);
    }

    @SubscribeEvent
    static void handlers(RegisterClientPayloadHandlersEvent event) {
        event.register(FurnitureUse.Lore.TYPE, (payload, context) -> {
            List<Component> pages = new ArrayList<>();
            for (int i = 1; Language.getInstance().has(payload.key() + ".page." + i); i++) pages.add(Component.translatable(payload.key() + ".page." + i));
            if (!pages.isEmpty()) Minecraft.getInstance().gui.setScreen(new BookViewScreen(new BookViewScreen.BookAccess(pages)));
        });
    }

    private FurnitureClient() {}
}
