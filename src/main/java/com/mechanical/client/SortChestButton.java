package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.SortChest;

import net.minecraft.client.gui.components.Button;
import net.minecraft.client.gui.components.Tooltip;
import net.minecraft.client.gui.screens.inventory.ContainerScreen;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ScreenEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/** The Sort button in a chest's title bar: the first press sorts by amount, the next by name, and so on in turn. */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class SortChestButton {
    private static final int WIDTH = 40, HEIGHT = 12;

    @SubscribeEvent
    static void onInit(ScreenEvent.Init.Post event) {
        if (!(event.getScreen() instanceof ContainerScreen screen)) return;
        // a town's notice board is no chest: nothing to sort, and its title runs under the button
        if (screen.getTitle().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t && t.getKey().equals("container.mechanical.notice_board")) return;
        boolean[] byName = {false}; // what the next press does; a newly opened chest starts with amount
        Button button = Button.builder(Component.translatable("gui.mechanical.sort"), b -> {
            ClientPacketDistributor.sendToServer(new SortChest(screen.getMenu().containerId, byName[0]));
            byName[0] = !byName[0];
            b.setTooltip(tooltip(byName[0]));
        }).bounds(screen.getLeftPos() + screen.getImageWidth() - WIDTH - 7, screen.getTopPos() + 4, WIDTH, HEIGHT).tooltip(tooltip(false)).build();
        event.addListener(button);
    }

    private static Tooltip tooltip(boolean byName) {
        return Tooltip.create(Component.translatable(byName ? "gui.mechanical.sort.name" : "gui.mechanical.sort.amount"));
    }

    private SortChestButton() {}
}
