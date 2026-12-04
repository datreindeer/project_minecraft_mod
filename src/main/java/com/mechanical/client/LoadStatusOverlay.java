package com.mechanical.client;

import com.mechanical.LoadStatus;
import com.mechanical.Mechanical;

import net.minecraft.client.gui.screens.LevelLoadingScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;

/** Under vanilla's loading screen: what the world is busy with ({@link LoadStatus}), and how far it has come. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
final class LoadStatusOverlay {
    @SubscribeEvent
    static void draw(ScreenEvent.Render.Post event) {
        LoadStatus status = LoadStatus.current();
        if (status == null || !(event.getScreen() instanceof LevelLoadingScreen screen)) return;
        var g = event.getGuiGraphics();
        var font = screen.getFont();
        int mid = screen.width / 2, y = screen.height - 40;
        g.centeredText(font, Component.translatable(status.key()), mid, y, -1);
        if (status.total() <= 0) return;
        float part = Math.min(1F, status.done() / (float) status.total());
        g.fill(mid - 101, y + 12, mid + 101, y + 18, 0xFF000000);
        g.fill(mid - 100, y + 13, mid - 100 + Math.round(200 * part), y + 17, 0xFFFFD27A);
        g.centeredText(font, Component.literal((int) (part * 100) + " %"), mid, y + 22, 0xFFC0C0C0);
    }
}
