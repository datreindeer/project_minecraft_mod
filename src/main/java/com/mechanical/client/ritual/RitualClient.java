package com.mechanical.client.ritual;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.ritual.Ritual;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/**
 * The ritual on the client: the altar's screen, and the HUD a participant sees under the boss bar: the countdown while
 * the circle wakes, then "Wave x / y", the enemies left (or the boss) and the pause before the next wave.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class RitualClient {
    private static final Identifier HUD = Identifier.fromNamespaceAndPath(Mechanical.MODID, "ritual_hud");
    private static Ritual.@Nullable Hud hud;

    @SubscribeEvent
    static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(Ritual.Open.TYPE, (payload, context) -> Minecraft.getInstance().gui.setScreen(new RitualScreen(payload)));
        event.register(Ritual.Hud.TYPE, (payload, context) -> hud = payload.waves() == 0 ? null : payload);
    }

    @SubscribeEvent
    static void registerHud(RegisterGuiLayersEvent event) {
        event.registerBelow(VanillaGuiLayers.TITLE, HUD, RitualClient::render);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        hud = null;
    }

    static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Ritual.Hud h = hud;
        if (h == null || mc.gui.hud.isHidden()) return;
        var font = mc.font;
        Component main, sub = null;
        if (h.countdown() > 0) main = Component.translatable("gui.mechanical.ritual.hud.countdown", (h.countdown() + 19) / 20);
        else {
            main = Component.translatable("gui.mechanical.ritual.hud.wave", h.wave(), h.waves());
            if (h.next() > 0) sub = Component.translatable("gui.mechanical.ritual.hud.next", (h.next() + 19) / 20);
            else if (h.wave() >= h.waves()) sub = Component.translatable("gui.mechanical.ritual.hud.boss");
            else sub = Component.translatable("gui.mechanical.ritual.hud.left", h.left());
        }
        int y = h.wave() >= h.waves() && h.countdown() == 0 ? 34 : 12; // under the boss bar while it shows
        int w = Math.max(font.width(main), sub == null ? 0 : font.width(sub)) + 16, x = (g.guiWidth() - w) / 2;
        int hh = sub == null ? 16 : 27;
        g.fill(x, y, x + w, y + hh, 0xB0120808);
        g.fill(x, y + hh - 1, x + w, y + hh, 0xFFFF6A2A);
        g.centeredText(font, main, g.guiWidth() / 2, y + 4, 0xFFFFD27A);
        if (sub != null) g.centeredText(font, sub, g.guiWidth() / 2, y + 15, 0xFFE8D8C0);
    }

    private RitualClient() {}
}
