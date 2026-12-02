package com.mechanical.client;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3f;

import com.mechanical.HpBars;
import com.mechanical.Mechanical;

import net.minecraft.ChatFormatting;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.CustomizeGuiOverlayEvent;
import net.neoforged.neoforge.client.event.RegisterGuiLayersEvent;
import net.neoforged.neoforge.client.gui.VanillaGuiLayers;
import net.neoforged.neoforge.client.network.event.RegisterClientPayloadHandlersEvent;

/**
 * HP bars over creatures that were just hurt (a plain bar for ordinary mobs, a gold-framed named one for the mini-bosses
 * in tag hp_miniboss), floating damage (red) and heal (green) numbers, and the hand-drawn boss bars at the top
 * (BossBarArt). Bars and numbers are projected from the world onto the GUI layer. See docs/hp-bars-plan.md.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class HpBarsClient {
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Mechanical.MODID, "hp_bars");
    /** Ticks a bar stays after the last hit (mini-bosses longer), with the last FADE of them fading out. */
    private static final int SHOW = 70, SHOW_MINI = 120, FADE = 15;
    private static final int MAX_NUMBERS = 64, NUMBER_LIFE = 26;
    private static final double RANGE = 32, RANGE_MINI = 56;

    private static final class Track {
        float health, trail;
        float hurtAt = -1000;
    }

    private record Number(int entity, double x, double y, double z, float amount, boolean heal, float born) {}

    private static final Map<Integer, Track> TRACKS = new HashMap<>();
    private static final List<Number> NUMBERS = new ArrayList<>();

    @SubscribeEvent
    static void registerHandlers(RegisterClientPayloadHandlersEvent event) {
        event.register(HpBars.Payload.TYPE, (payload, context) -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.level == null || !(mc.level.getEntity(payload.entity()) instanceof LivingEntity e)) return;
            float now = mc.level.getGameTime();
            if (!payload.heal()) TRACKS.computeIfAbsent(e.getId(), id -> new Track()).hurtAt = now;
            if (NUMBERS.size() >= MAX_NUMBERS) NUMBERS.remove(0);
            var r = mc.level.getRandom();
            NUMBERS.add(new Number(e.getId(), e.getX() + (r.nextDouble() - 0.5) * 0.7, e.getY() + e.getBbHeight() * (0.6 + 0.3 * r.nextDouble()),
                    e.getZ() + (r.nextDouble() - 0.5) * 0.7, payload.amount(), payload.heal(), now));
        });
    }

    @SubscribeEvent
    static void registerLayer(RegisterGuiLayersEvent event) {
        event.registerAbove(VanillaGuiLayers.CROSSHAIR, ID, HpBarsClient::render);
    }

    /** Vanilla's boss bars are replaced by BossBarArt's. */
    @SubscribeEvent
    static void bossBar(CustomizeGuiOverlayEvent.BossEventProgress event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) return;
        var boss = event.getBossEvent();
        float t = mc.level.getGameTime() + event.getPartialTick().getGameTimeDeltaPartialTick(false);
        BossBarArt.draw(event.getGuiGraphics(), mc.font, event.getGuiGraphics().guiWidth() / 2, event.getY(), boss.getId(), boss.getName(), boss.getColor(), boss.getProgress(), t);
        event.setCanceled(true);
        event.setIncrement(BossBarArt.increment());
    }

    private static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.gui.hud.isHidden()) {
            TRACKS.clear();
            NUMBERS.clear();
            return;
        }
        float t = mc.level.getGameTime() + delta.getGameTimeDeltaPartialTick(false);
        float pt = delta.getGameTimeDeltaPartialTick(false);
        BossBarArt.drawGhosts(g, mc.font, t);
        Vec3 cam = mc.gameRenderer.mainCamera().position();
        Vector3f fwd = new Vector3f(0, 0, -1).rotate(mc.gameRenderer.mainCamera().rotation());

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof LivingEntity e) || e == mc.player || e instanceof ArmorStand) continue;
            Track track = TRACKS.computeIfAbsent(e.getId(), id -> {
                Track fresh = new Track();
                fresh.health = fresh.trail = e.getHealth();
                return fresh;
            });
            if (e.getHealth() < track.health - 0.01F) track.hurtAt = Math.max(track.hurtAt, mc.level.getGameTime());
            track.health = e.getHealth();
            track.trail = track.trail > track.health ? Math.max(track.health, track.trail - e.getMaxHealth() * 0.008F) : track.health;
            int tier = tier(e);
            if (tier == 2 || e.isDeadOrDying() || e.isInvisible() || e.isSpectator() || mc.player.getVehicle() == e) continue;
            float age = t - track.hurtAt, life = tier == 1 ? SHOW_MINI : SHOW;
            if (age < 0 || age > life) continue;
            double range = tier == 1 ? RANGE_MINI : RANGE;
            if (e.distanceToSqr(cam) > range * range || !mc.player.hasLineOfSight(e)) continue;

            Vec3 head = e.getPosition(pt).add(0, e.getBbHeight() + (tier == 1 ? 0.75 : 0.35), 0);
            float alpha = Mth.clamp(Math.min(age / 4F, (life - age) / FADE), 0, 1);
            float pop = 0.7F + 0.3F * Mth.clamp(age / 4F, 0, 1);
            project(g, mc, head, cam, fwd, 10, 0.55F, 1.5F, pop, (x, y, s) -> {
                if (tier == 1) miniBar(g, mc, e.getDisplayName(), e.getHealth() / e.getMaxHealth(), track.trail / e.getMaxHealth(), alpha, t);
                else normalBar(g, e.getHealth() / e.getMaxHealth(), track.trail / e.getMaxHealth(), alpha);
            });
        }

        for (var it = NUMBERS.iterator(); it.hasNext();) {
            Number n = it.next();
            float u = (t - n.born) / NUMBER_LIFE;
            if (u >= 1) {
                it.remove();
                continue;
            }
            float rise = 1.2F * (1 - (1 - u) * (1 - u));
            float size = (1 + 0.8F * Mth.clamp(n.amount / 20F, 0, 1)) * (u < 0.12F ? 1.5F - u * 4F : 1);
            float alpha = u > 0.55F ? 1 - (u - 0.55F) / 0.45F : 1;
            String text = (n.heal ? "+" : "") + format(n.amount);
            int col = n.heal ? 0x55FF66 : 0xFF4040;
            project(g, mc, new Vec3(n.x, n.y + rise, n.z), cam, fwd, 8, 0.6F, 1.6F, size, (x, y, s) -> {
                int a = Mth.clamp((int) (alpha * 255), 5, 255) << 24;
                for (int[] o : new int[][] {{-1, 0}, {1, 0}, {0, -1}, {0, 1}}) g.centeredText(mc.font, text, o[0], -4 + o[1], a | 0x200808);
                g.centeredText(mc.font, text, 0, -4, a | col);
            });
        }
        if (mc.level.getGameTime() % 100 == 0) TRACKS.keySet().removeIf(id -> mc.level.getEntity(id) == null);
    }

    private interface Draw {
        void at(int x, int y, float scale);
    }

    /** Runs {@code draw} with the GUI origin at the screen position of a world point (skipped behind the camera), scaled by distance. */
    private static void project(GuiGraphicsExtractor g, Minecraft mc, Vec3 point, Vec3 cam, Vector3f fwd, float refDist, float min, float max, float extra, Draw draw) {
        Vec3 off = point.subtract(cam);
        double dist = off.length();
        if (dist < 0.5 || off.x * fwd.x + off.y * fwd.y + off.z * fwd.z < 0.3) return;
        Vec3 ndc = mc.gameRenderer.projectPointToScreen(point);
        if (Math.abs(ndc.x) > 1.2 || Math.abs(ndc.y) > 1.2) return;
        float sx = (float) (ndc.x + 1) / 2 * g.guiWidth(), sy = (float) (1 - ndc.y) / 2 * g.guiHeight();
        float scale = Mth.clamp((float) (refDist / dist), min, max) * extra;
        g.pose().pushMatrix();
        g.pose().translate(Math.round(sx), Math.round(sy));
        g.pose().scale(scale, scale);
        draw.at((int) sx, (int) sy, scale);
        g.pose().popMatrix();
    }

    /** Ordinary mob: 28 x 3 bar, green through amber to red, a pale chunk where the health just was. */
    private static void normalBar(GuiGraphicsExtractor g, float frac, float trail, float alpha) {
        int w = 26, x = -w / 2, y = -2;
        g.fill(x - 1, y - 1, x + w + 1, y + 4, BossBarArt.withAlpha(0xFF000000, alpha * 0.85F));
        g.fill(x, y, x + w, y + 3, BossBarArt.withAlpha(0xFF3A1010, alpha));
        int tw = Math.round(w * Mth.clamp(trail, 0, 1)), fw = Math.round(w * Mth.clamp(frac, 0, 1));
        g.fill(x, y, x + tw, y + 3, BossBarArt.withAlpha(0xFFF0E8D8, alpha));
        int c = healthColour(frac);
        g.fill(x, y, x + fw, y + 3, BossBarArt.withAlpha(c, alpha));
        g.fill(x, y, x + fw, y + 1, BossBarArt.withAlpha(BossBarArt.mix(c, 0xFFFFFFFF, 0.45F), alpha));
    }

    /** Mini-boss: 48 x 7 bar in a gold frame with corner studs, diamond end-caps, embers-red fill and the name over it. */
    private static void miniBar(GuiGraphicsExtractor g, Minecraft mc, Component name, float frac, float trail, float alpha, float t) {
        int w = 48, x = -w / 2, y = -3;
        int gold = 0xFFD8A83A, goldHi = 0xFFFFE9A0, goldLo = 0xFF7A5418;
        g.fill(x - 2, y - 2, x + w + 2, y + 9, BossBarArt.withAlpha(0xFF000000, alpha * 0.9F));
        g.outline(x - 2, y - 2, w + 4, 11, BossBarArt.withAlpha(gold, alpha));
        g.fill(x - 1, y - 1, x + w + 1, y, BossBarArt.withAlpha(goldHi, alpha * 0.8F));
        g.fill(x - 1, y + 8, x + w + 1, y + 9, BossBarArt.withAlpha(goldLo, alpha));
        g.fill(x, y, x + w, y + 7, BossBarArt.withAlpha(0xFF1E0808, alpha));
        int tw = Math.round(w * Mth.clamp(trail, 0, 1)), fw = Math.round(w * Mth.clamp(frac, 0, 1));
        g.fill(x, y, x + tw, y + 7, BossBarArt.withAlpha(0xFFF4E4C8, alpha));
        if (fw > 0) {
            g.fillGradient(x, y, x + fw, y + 7, BossBarArt.withAlpha(0xFFFF8A30, alpha), BossBarArt.withAlpha(0xFF9A1408, alpha));
            g.fill(x, y, x + fw, y + 1, BossBarArt.withAlpha(0xFFFFD890, alpha));
            int sheen = x + (int) ((t * 0.9F) % (w + 14)) - 7;
            g.fill(Math.max(x, sheen), y + 1, Math.min(x + fw, sheen + 5), y + 6, BossBarArt.withAlpha(0x38FFFFFF, alpha));
        }
        for (int i = 1; i < 4; i++) g.fill(x + w * i / 4, y, x + w * i / 4 + 1, y + 7, BossBarArt.withAlpha(0x88000000, alpha));
        for (int side = -1; side <= 1; side += 2) { // diamond caps with a bright centre
            int cx = side < 0 ? x - 4 : x + w + 4;
            for (int d = -3; d <= 3; d++) g.fill(cx - (3 - Math.abs(d)), y + 3 + d, cx + (3 - Math.abs(d)) + 1, y + 4 + d, BossBarArt.withAlpha(d <= 0 ? goldHi : gold, alpha));
            g.fill(cx, y + 3, cx + 1, y + 4, BossBarArt.withAlpha(0xFFB01818, alpha));
        }
        Component bold = name.copy().withStyle(ChatFormatting.BOLD);
        g.centeredText(mc.font, bold, 1, y - 11, BossBarArt.withAlpha(0xFF3A2008, alpha));
        g.centeredText(mc.font, bold, 0, y - 12, BossBarArt.withAlpha(0xFFFFE08A, alpha));
    }

    private static int healthColour(float frac) {
        return frac > 0.5F ? BossBarArt.mix(0xFFE8C030, 0xFF48D048, (frac - 0.5F) * 2) : BossBarArt.mix(0xFFD02828, 0xFFE8C030, frac * 2);
    }

    private static String format(float amount) {
        float rounded = Math.round(amount * 10) / 10F;
        return amount >= 10 || rounded == (int) rounded ? Integer.toString(Math.round(amount)) : Float.toString(rounded);
    }

    /** 2 boss (own screen bar, no bar over the head), 1 mini-boss, 0 ordinary mob. */
    static int tier(LivingEntity e) {
        return e.getType().builtInRegistryHolder().is(HpBars.BOSS) ? 2 : e.getType().builtInRegistryHolder().is(HpBars.MINIBOSS) ? 1 : 0;
    }

    private HpBarsClient() {}
}
