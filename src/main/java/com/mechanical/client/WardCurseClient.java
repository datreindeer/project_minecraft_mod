package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.people.WardCurse;

import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.AbstractTickableSoundInstance;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.ARGB;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.event.ViewportEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/**
 * The Ward's Curse as the player feels it (people.WardCurse sends how dark it is): darkness creeping in from the screen's
 * edges in the cold blue of soul light, faces and hands of the dead reaching in from the edges and pulling back (hands
 * clutch as they go), soul wisps in the air drifting in, whispers from every side, a slow drone and at its worst a
 * heartbeat, while every other sound fades and the view sways and narrows. When it takes you the souls close in and the
 * screen goes black; you wake inside the wall with your eyes opening (DownedClient's eyelids).
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class WardCurseClient {
    static final Identifier HUD = Identifier.fromNamespaceAndPath(Mechanical.MODID, "ward_curse");
    private static final Identifier VIGNETTE = Identifier.withDefaultNamespace("textures/misc/vignette.png");
    private static final Identifier[] FACES = new Identifier[3], HANDS = new Identifier[2];
    private static final int WAKE = 70;
    /** Every sound but these fades as the dark grows (the curse's own sounds play as VOICE). */
    private static final SoundSource[] DAMPED = {SoundSource.WEATHER, SoundSource.BLOCKS, SoundSource.HOSTILE, SoundSource.NEUTRAL, SoundSource.PLAYERS,
            SoundSource.AMBIENT, SoundSource.RECORDS};

    static {
        for (int i = 0; i < FACES.length; i++) FACES[i] = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/gui/ward_curse/face_" + i + ".png");
        for (int i = 0; i < HANDS.length; i++) HANDS[i] = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/gui/ward_curse/hand_" + i + ".png");
    }

    private static float target, dark, prevDark, gain = 1;
    private static int takeAge = -1, wokeAge = -1, nextWhisper, nextBeat;
    private static Drone drone;
    /** Dev only: a shots harness holds the curse at a strength (-1: off). */
    public static float harnessDark = -1;

    @SubscribeEvent
    static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(WardCurse.CursePayload.TYPE, (payload, context) -> {
            target = payload.dark();
            if (payload.phase() == WardCurse.TAKING) {
                if (takeAge < 0) takeAge = 0;
            } else takeAge = -1;
            if (payload.phase() == WardCurse.WOKE) {
                wokeAge = 0;
                dark = prevDark = target = 0;
            }
        });
    }

    @SubscribeEvent
    static void registerHud(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CAMERA_OVERLAYS, HUD, WardCurseClient::render);
    }

    @SubscribeEvent
    static void onLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        target = dark = prevDark = 0;
        takeAge = wokeAge = -1;
        setGain(1);
    }

    /** How dark it is now (0..1), for anything else that wants to know. */
    public static float strength() {
        return dark;
    }

    @SubscribeEvent
    static void onTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null || mc.level == null) return;
        if (harnessDark >= 0) target = harnessDark;
        prevDark = dark;
        float goal = takeAge >= 0 ? 1 : target;
        dark += (goal - dark) * 0.1F;
        if (Math.abs(goal - dark) < 0.003F) dark = goal;
        if (takeAge >= 0) takeAge++;
        if (wokeAge >= 0 && ++wokeAge > WAKE) wokeAge = -1;
        sounds(mc, mc.player);
        if (dark > 0.05F && !mc.isPaused()) wisps(mc, mc.player);
    }

    private static void setGain(float g) {
        if (Math.abs(g - gain) < 0.01F && g != 1) return;
        if (g == gain) return;
        gain = g;
        for (SoundSource s : DAMPED) Minecraft.getInstance().getSoundManager().updateCategoryVolume(s, g);
    }

    private static void sounds(Minecraft mc, Player p) {
        float t = dark;
        setGain(takeAge >= 0 ? Math.max(0.05F, 1 - 0.85F - 0.1F * Math.min(1, takeAge / 20F)) : 1 - 0.85F * t);
        if (mc.isPaused()) return;
        var sm = mc.getSoundManager();
        RandomSource r = p.getRandom();
        if (t > 0.02F && (drone == null || !sm.isActive(drone))) sm.play(drone = new Drone());
        if (t > 0.05F && --nextWhisper <= 0) {
            double a = r.nextDouble() * Math.PI * 2;
            sm.play(new SimpleSoundInstance(SoundEvents.AMBIENT_SOUL_SAND_VALLEY_ADDITIONS.value(), SoundSource.VOICE, 0.35F + 0.65F * t, 0.75F + r.nextFloat() * 0.3F,
                    r, p.getX() + Math.cos(a) * 3, p.getEyeY(), p.getZ() + Math.sin(a) * 3));
            nextWhisper = 14 + r.nextInt(20 + (int) (90 * (1 - t)));
        }
        if (t > 0.45F && --nextBeat <= 0) {
            sm.play(SimpleSoundInstance.forUI(SoundEvents.WARDEN_HEARTBEAT, 0.8F, 0.4F + 0.5F * t));
            nextBeat = 30 - (int) (12 * t);
        }
        if (takeAge == 1) {
            sm.play(SimpleSoundInstance.forUI(SoundEvents.SOUL_ESCAPE.value(), 0.6F, 1.0F));
            sm.play(SimpleSoundInstance.forUI(SoundEvents.AMBIENT_SOUL_SAND_VALLEY_MOOD.value(), 0.8F, 1.0F));
        }
    }

    /** Soul wisps in the air round the player, drifting in towards them. */
    private static void wisps(Minecraft mc, Player p) {
        RandomSource r = p.getRandom();
        int n = r.nextFloat() < dark * 0.8F ? 1 + (int) (dark * 2) : 0;
        for (int i = 0; i < n; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = 2.5 + r.nextDouble() * 3;
            double x = p.getX() + Math.cos(a) * d, z = p.getZ() + Math.sin(a) * d, y = p.getY() + r.nextDouble() * 2.2;
            mc.level.addParticle(r.nextInt(3) == 0 ? ParticleTypes.SCULK_SOUL : ParticleTypes.SOUL, x, y, z, -Math.cos(a) * 0.04, 0.01, -Math.sin(a) * 0.04);
        }
    }

    @SubscribeEvent
    static void onCameraAngles(ViewportEvent.ComputeCameraAngles event) {
        if (dark <= 0 || Minecraft.getInstance().player == null) return;
        float t = (float) ((Minecraft.getInstance().player.tickCount + event.getPartialTick()) * 0.05);
        event.setRoll(event.getRoll() + Mth.sin(t * 1.3F) * 3.5F * dark);
        event.setYaw(event.getYaw() + Mth.sin(t * 0.7F + 1) * 1.2F * dark);
        event.setPitch(event.getPitch() + Mth.sin(t * 0.9F + 2) * 0.8F * dark);
    }

    @SubscribeEvent
    static void onFov(ViewportEvent.ComputeFov event) {
        if (dark > 0) event.setFOV(event.getFOV() * (1 - 0.14F * dark));
    }

    // ---------------------------------------------------------------- the screen

    static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) return;
        int w = g.guiWidth(), h = g.guiHeight();
        float pt = delta.getGameTimeDeltaPartialTick(false);
        if (wokeAge >= 0) {
            DownedClient.eyelids(g, (wokeAge + pt) / WAKE, w, h);
            return;
        }
        float t = Mth.lerp(pt, prevDark, dark);
        if (t <= 0.003F) return;
        float age = mc.player.tickCount + pt;
        // the dark from the edges: the vignette blend takes red most, then green, so what is left is a cold soul blue
        float e = 0.35F + 0.65F * t;
        int vig = ARGB.colorFromFloat(1, Math.min(1, e), Math.min(1, e * 0.78F), Math.min(1, e * 0.5F));
        for (int i = 0; i < 1 + (int) (t * 4); i++) g.blit(RenderPipelines.VIGNETTE, VIGNETTE, 0, 0, 0, 0, w, h, w, h, vig);
        g.fill(0, 0, w, h, ARGB.colorFromFloat(0.42F * t, 0.01F, 0.05F, 0.07F));
        souls(g, t, age, w, h);
        if (takeAge >= 0) {
            float k = Mth.clamp((takeAge + pt) / WardCurse.FADE, 0, 1);
            g.fill(0, 0, w, h, ARGB.colorFromFloat(k * k * (3 - 2 * k), 0, 0, 0));
        }
    }

    /**
     * The dead at the edges: each one's anchor lies round the screen (spread by the golden angle, drifting slowly); it
     * reaches in, further the darker it is, then sinks back and fades, and comes again elsewhere. One in three is a hand,
     * pointing at the middle, that clutches as it pulls back.
     */
    private static void souls(GuiGraphicsExtractor g, float t, float age, int w, int h) {
        int n = 3 + (int) (t * 15);
        float cx = w / 2F, cy = h / 2F;
        boolean taking = takeAge >= 0;
        for (int i = 0; i < n; i++) {
            long hsh = mix(i * 0x9E3779B97F4A7C15L + 17);
            float period = 80 + (hsh & 63), off = (hsh >>> 8) % 997;
            float life = ((age + off) % period) / period;
            float vis = Mth.sin((float) Math.PI * life);
            int cycle = (int) ((age + off) / period);
            double a = i * 2.39996 + cycle * 0.9 + age * 0.002 * (i % 2 == 0 ? 1 : -1);
            float reach = 1.05F - (0.1F + 0.3F * t + (taking ? 0.25F : 0)) * vis;
            float px = cx + (float) Math.cos(a) * w * 0.55F * reach, py = cy + (float) Math.sin(a) * h * 0.58F * reach;
            float alpha = vis * Math.min(1, t * 1.6F) * (taking ? 1 : 0.8F);
            if (alpha < 0.03F) continue;
            boolean hand = i % 3 == 2;
            float size = h * (0.14F + 0.08F * ((hsh >>> 16) % 10) / 10F) * (0.8F + 0.5F * t);
            var pose = g.pose();
            pose.pushMatrix();
            pose.translate(px, py);
            int tint = ARGB.color(Math.round(alpha * 255), 255, 255, 255);
            if (hand) {
                pose.rotate((float) Math.atan2(cy - py, cx - px) + (float) Math.PI / 2);
                int hw = Math.round(size * 0.9F), hh = Math.round(size * 1.5F);
                g.blit(RenderPipelines.GUI_TEXTURED, HANDS[life > 0.55F ? 1 : 0], -hw / 2, -hh / 3, 0, 0, hw, hh, 24, 40, 24, 40, tint);
            } else {
                pose.rotate(Mth.sin(age * 0.03F + i) * 0.25F);
                int s = Math.round(size);
                g.blit(RenderPipelines.GUI_TEXTURED, FACES[(int) ((hsh >>> 24) % FACES.length)], -s / 2, -s / 2, 0, 0, s, s, 32, 32, 32, 32, tint);
            }
            pose.popMatrix();
        }
    }

    private static long mix(long z) {
        z = (z ^ (z >>> 33)) * 0xff51afd7ed558ccdL;
        z = (z ^ (z >>> 33)) * 0xc4ceb9fe1a85ec53L;
        return (z ^ (z >>> 33)) & Long.MAX_VALUE;
    }

    /** The low moan of the dark, following its strength, till it lifts. */
    static final class Drone extends AbstractTickableSoundInstance {
        Drone() {
            super(SoundEvents.AMBIENT_SOUL_SAND_VALLEY_LOOP.value(), SoundSource.VOICE, SoundInstance.createUnseededRandom());
            looping = true;
            delay = 0;
            relative = true;
            attenuation = SoundInstance.Attenuation.NONE;
            volume = 0.05F;
            pitch = 0.8F;
        }

        @Override
        public void tick() {
            volume = Math.max(0.01F, dark);
            if (dark <= 0.01F) stop();
        }
    }

    private WardCurseClient() {}
}
