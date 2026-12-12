package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.magic.Runes;
import com.mechanical.magic.SwitchRunePayload;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.Minecraft;
import net.minecraft.util.Util;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RegisterKeyMappingsEvent;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;
import net.neoforged.neoforge.client.settings.KeyConflictContext;

/** Switching between a staff's two runes ({@link Runes#switchRune}): sneak + scroll with the staff in the main hand, or a key (default V). */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class SwitchRuneClient {
    public static final KeyMapping KEY = new KeyMapping("key.mechanical.switch_rune", KeyConflictContext.IN_GAME, InputConstants.Type.KEYBOARD,
            InputConstants.KEY_V, KeyMapping.Category.GAMEPLAY);
    /** One flick of the wheel is several notches: the rest of them within this many ms are swallowed. */
    private static final long FLICK = 200;
    private static long last;

    @SubscribeEvent
    static void registerKeys(RegisterKeyMappingsEvent event) {
        event.register(KEY);
    }

    @SubscribeEvent
    static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        while (KEY.consumeClick())
            if (mc.player != null && mc.gui.screen() == null && (Runes.canSwitch(mc.player.getMainHandItem()) || Runes.canSwitch(mc.player.getOffhandItem())))
                ClientPacketDistributor.sendToServer(new SwitchRunePayload());
    }

    // only fired with no screen open; every other item, and a player who does not sneak, keep the hotbar's scroll
    @SubscribeEvent
    static void onScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.player.isSpectator() || !mc.player.isShiftKeyDown() || !Runes.canSwitch(mc.player.getMainHandItem())) return;
        event.setCanceled(true);
        long now = Util.getMillis();
        if (now - last >= FLICK) ClientPacketDistributor.sendToServer(new SwitchRunePayload());
        last = now;
    }

    private SwitchRuneClient() {}
}
