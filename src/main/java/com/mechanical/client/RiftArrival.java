package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.rift.ArrivalPayload;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/**
 * The first ten seconds in the Rift. Black, and a heart beating somewhere far down; the dark draws back between two
 * black bars on the road to the Keep, under a shut Eye; the Eye opens with a roar, swells as it finds you, the ground
 * shakes, and the Rift's name comes up. It only plays: you can move and look the whole time.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class RiftArrival {
    /** In ticks: the dark lifts, the Eye opens, the name comes and goes, all is over. */
    private static final int LIFT = 40, LIFTED = 80, OPEN = 90, OPENED = 104, NAME = 118, NAME_GONE = 186, END = 200;

    /** How far, in degrees, the camera (not the player) is tipped up toward the Eye. */
    private static final float LOOK_UP = 22;

    /** Ticks into the arrival, or -1 when none is playing. */
    private static int age = -1;

    @SubscribeEvent
    static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(ArrivalPayload.TYPE, (payload, context) -> age = 0);
    }

    @SubscribeEvent
    static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAboveAll(Identifier.fromNamespaceAndPath(Mechanical.MODID, "rift_arrival"), RiftArrival::render);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        age = -1;
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        // it waits behind the loading screen, and stands still while the game is paused
        if (age < 0 || mc.player == null || mc.level == null || mc.gui.screen() != null || !RiftSky.here()) return;
        if (age == 1 || age == 24) sound(SoundEvents.WARDEN_HEARTBEAT, 0.6F, 3.0F);
        if (age == 4) sound(SoundEvents.AMBIENT_CAVE.value(), 0.5F, 1.0F);
        if (age == 40 || age == 60) sound(SoundEvents.WARDEN_HEARTBEAT, 0.7F, 2.0F);
        if (age == OPEN) {
            sound(SoundEvents.WARDEN_ROAR, 0.5F, 0.9F);
            sound(SoundEvents.LIGHTNING_BOLT_THUNDER, 0.5F, 0.8F);
        }
        if (age == NAME) sound(SoundEvents.WITHER_SPAWN, 0.5F, 0.35F);
        if (++age > END) age = -1;
    }

    private static void sound(SoundEvent sound, float pitch, float volume) {
        Minecraft.getInstance().player.playSound(sound, volume, pitch);
    }

    private static float now(float partial) {
        return age < 0 ? END : age + partial;
    }

    /** From 0 to 1 as {@code t} goes from {@code from} to {@code to}, easing at both ends. */
    private static float ease(float t, float from, float to) {
        float k = Mth.clamp((t - from) / (to - from), 0, 1);
        return k * k * (3 - 2 * k);
    }

    /** How far the Eye is open (RiftSky): shut until it wakes. */
    static float eyeOpen(float partial) {
        return age < 0 ? 1 : Math.max(0.03F, ease(now(partial), OPEN, OPENED));
    }

    /** How much larger the Eye is than usual: it swells as it finds you, then settles. */
    static float eyeSwell(float partial) {
        float t = now(partial);
        return age < 0 ? 1 : 1 + 0.5F * ease(t, OPEN, OPENED) * (1 - ease(t, NAME, END));
    }

    @SubscribeEvent
    static void shake(ViewportEvent.ComputeCameraAngles event) {
        if (age < 0) return;
        float t = now((float) event.getPartialTick()), hard = ease(t, OPEN - 1, OPEN) * (1 - ease(t, OPEN, OPEN + 36));
        // the gaze is drawn up to the Eye as it wakes, and let down again once the name has been read
        float up = LOOK_UP * ease(t, LIFTED - 16, OPENED) * (1 - ease(t, NAME_GONE - 20, END));
        event.setRoll(event.getRoll() + Mth.sin(t * 2.9F) * 1.6F * hard);
        event.setPitch(Math.max(-85, event.getPitch() - up) + Mth.sin(t * 3.7F) * 0.9F * hard);
    }

    private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        if (age < 0) return;
        float t = now(delta.getGameTimeDeltaPartialTick(false));
        int w = g.guiWidth(), h = g.guiHeight();
        int dark = Math.round(255 * (1 - ease(t, LIFT, LIFTED)));
        if (dark > 0) g.fill(0, 0, w, h, ARGB.color(dark, 0, 0, 0));
        int bar = Math.round(h * 0.13F * (1 - ease(t, NAME_GONE - 10, END)));
        g.fill(0, 0, w, bar, 0xFF000000);
        g.fill(0, h - bar, w, h, 0xFF000000);
        // the name, with the red coming off it
        int alpha = Math.round(255 * ease(t, NAME, NAME + 16) * (1 - ease(t, NAME_GONE - 16, NAME_GONE)));
        if (alpha < 8) return;
        Font font = Minecraft.getInstance().font;
        title(g, font, Component.translatable("gui.mechanical.rift.arrival"), w / 2, h * 3 / 5, 4 + 0.4F * ease(t, NAME, NAME_GONE),
                ARGB.color(alpha, 236, 226, 220), ARGB.color(alpha / 2, 190, 20, 10));
        title(g, font, Component.translatable("gui.mechanical.rift.arrival.sub"), w / 2, h * 3 / 5 + 40, 1,
                ARGB.color(alpha, 232, 96, 70), ARGB.color(alpha / 2, 40, 0, 0));
    }

    private static void title(GuiGraphicsExtractor g, Font font, Component text, int x, int y, float scale, int colour, int under) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(x, y);
        pose.scale(scale, scale);
        int left = -font.width(text) / 2;
        g.text(font, text, left + 1, 1, under, false);
        g.text(font, text, left, 0, colour, false);
        pose.popMatrix();
    }

    private RiftArrival() {}
}
