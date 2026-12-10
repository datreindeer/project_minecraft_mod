package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.people.PlaceTitles;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/**
 * A place's name as you walk in or out (people/PlaceTitles): small "You are now leaving" over the name in large type,
 * fading in over a second, standing three, fading out over one. Calmer than vanilla's /title: smaller, no shadow box.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class PlaceTitleOverlay {
    private static final int FADE = 20, STAND = 60, END = FADE + STAND + FADE;
    private static int age = -1;
    private static Component line, name;

    @SubscribeEvent
    static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(PlaceTitles.PlaceTitlePayload.TYPE, (payload, context) -> {
            line = Component.translatable(payload.entering() ? "gui.mechanical.place.entering" : "gui.mechanical.place.leaving");
            name = Component.translatable("place.mechanical." + payload.place());
            age = 0;
        });
    }

    @SubscribeEvent
    static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(Identifier.fromNamespaceAndPath(Mechanical.MODID, "place_title"), PlaceTitleOverlay::render);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        age = -1;
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        if (age >= 0 && ++age > END) age = -1;
    }

    private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (age < 0 || Minecraft.getInstance().gui.hud.isHidden()) return;
        float t = age + delta.getGameTimeDeltaPartialTick(false);
        float a = Mth.clamp(Math.min(t / FADE, (END - t) / FADE), 0, 1);
        int alpha = Math.round(255 * a * a * (3 - 2 * a));
        if (alpha < 8) return;
        Font font = Minecraft.getInstance().font;
        int w = g.guiWidth(), y = g.guiHeight() / 4;
        text(g, font, line, w / 2, y, 1.25F, ARGB.color(alpha, 225, 218, 200));
        text(g, font, name, w / 2, y + 16, 3, ARGB.color(alpha, 245, 238, 214));
    }

    private static void text(GuiGraphicsExtractor g, Font font, Component c, int x, int y, float scale, int colour) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        int left = -font.width(c) / 2;
        g.text(font, c, left + 1, 1, ARGB.color(ARGB.alpha(colour) / 2, 20, 16, 10), false);
        g.text(font, c, left, 0, colour, false);
        pose.popMatrix();
    }

    private PlaceTitleOverlay() {}
}
