package com.mechanical.client;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.mechanical.Mechanical;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;

/**
 * The boss bars at the top of the screen (HpBarsClient cancels vanilla's). The substance is pixel art made by
 * scripts/gen_boss_bars.py (textures/gui/bossbar: per boss a frame with ornaments, a back and a scrolling fill strip, plus a shared
 * trail strip); this class only crops the fill by health and adds the life on top: glints, embers, pulsing eyes, a damage trail,
 * shaking when hurt or low, and a slide-in. The style comes from the bar's name (the boss's translation key); other bosses
 * (vanilla's) get the plain steel frame tinted with the vanilla bar colour.
 */
final class BossBarArt {
    static final int LINE = 48;
    private static final int W = 256, H = 44, WX = 22, WY = 21, WW = 212, WH = 12, CAP = 19;

    private enum Look { SURT, FROST, SUNLESS, GATE, ELKWIGHT, DEER, MAMMOTH, LINDWORM, PHANTOM, PLAIN }

    /** Per boss: texture prefix, name colour and shadow, fill scroll speed (px per tick), trail tint, sheen colour. */
    private record Style(String tex, int name, int shadow, float scroll, int trail, int sheen) {
        Identifier frame() { return part("frame"); }
        Identifier back() { return part("back"); }
        Identifier fill() { return part("fill"); }
        private Identifier part(String part) { return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/gui/bossbar/" + tex + "_" + part + ".png"); }
    }

    private static final Identifier TRAIL = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/gui/bossbar/trail.png");
    private static final Identifier SHEEN = Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/gui/bossbar/sheen.png");
    private static final int GHOST_LIFE = 28;
    private static final Style SURT = new Style("surt", 0xFFFFB347, 0xFF3A0800, 0.35F, 0xFFFFD890, 0xFFFFE0A0);
    private static final Style FROST = new Style("frost", 0xFFE8FAFF, 0xFF0A3A66, 0.12F, 0xFF9CE4FF, 0xFFFFFFFF);
    private static final Style SUNLESS = new Style("sunless", 0xFFE0B8FF, 0xFF2A0050, 0.3F, 0xFFD09CFF, 0xFFC898FF);
    private static final Style GATE = new Style("gate", 0xFFE8E8F0, 0xFF202028, 0, 0xFFFFC080, 0xFFFFD890);
    private static final Style ELK = new Style("elkwight", 0xFFD8FFB0, 0xFF0C2008, 0.1F, 0xFFC8FF90, 0xFFE0FFC0);
    private static final Style DEER = new Style("deer", 0xFFFFE9A8, 0xFF3A2008, 0, 0xFFFFE078, 0xFFFFF0B8);
    private static final Style MAMMOTH = new Style("mammoth", 0xFFF5EEDF, 0xFF2A1C10, 0.08F, 0xFFFFE8C8, 0xFFFFFFFF);
    private static final Style WORM = new Style("lindworm", 0xFFD0F890, 0xFF04200A, 0, 0xFFD0FF80, 0xFFE8FFB0);
    private static final Style PHANTOM = new Style("phantom", 0xFFC8D4FF, 0xFF0C0E2C, 0.12F, 0xFFA8B8FF, 0xFFD8FFD0);
    private static final Style PLAIN = new Style("plain", 0xFFFFFFFF, 0xFF101010, 0, 0xFFFFFFFF, 0xFFFFFFFF);

    /** What the client remembers of one bar: when it appeared, the trail of lost health and when it was last hit. */
    private static final class State {
        float first, hit = -1000, seen, trail, last, scale = 1;
        Component name;
        BossEvent.BossBarColor color = BossEvent.BossBarColor.WHITE;
        int cx, y;
    }

    private static final Map<UUID, State> STATES = new HashMap<>();

    private static Look lookOf(Component name) {
        String key = name.getContents() instanceof TranslatableContents t ? t.getKey() : "";
        return switch (key.substring(key.lastIndexOf('.') + 1)) {
            case "surt" -> Look.SURT;
            case "ember_enderman" -> Look.SURT; // shortcut: shares Surt's fire bar, give it its own art in gen_boss_bars.py later
            case "frost_giant" -> Look.FROST;
            case "sunless_one" -> Look.SUNLESS;
            case "gatewarden" -> Look.GATE;
            case "elkwight" -> Look.ELKWIGHT;
            case "giant_deer" -> Look.DEER;
            case "woolly_mammoth" -> Look.MAMMOTH;
            case "lindworm" -> Look.LINDWORM;
            case "mother_phantom" -> Look.PHANTOM;
            default -> Look.PLAIN;
        };
    }

    private static Style styleOf(Look look) {
        return switch (look) {
            case SURT -> SURT;
            case FROST -> FROST;
            case SUNLESS -> SUNLESS;
            case GATE -> GATE;
            case ELKWIGHT -> ELK;
            case DEER -> DEER;
            case MAMMOTH -> MAMMOTH;
            case LINDWORM -> WORM;
            case PHANTOM -> PHANTOM;
            case PLAIN -> PLAIN;
        };
    }

    /** Vanilla's bar colour as the tint of the plain fill. */
    private static int vanillaTint(BossEvent.BossBarColor color) {
        return switch (color) {
            case PINK -> 0xFFFF70B0;
            case BLUE -> 0xFF5090FF;
            case RED -> 0xFFE03838;
            case GREEN -> 0xFF50D050;
            case YELLOW -> 0xFFF0D040;
            case PURPLE -> 0xFFA050E8;
            case WHITE -> 0xFFF0F0F0;
        };
    }

    private static UUID firstId;
    private static float frameT = -1, yAcc;
    private static int idx, lastCount;

    /**
     * Bar scale: 1 up to GUI scale 2, at most 40% of the GUI width above that, and smaller when more than three bars are up.
     * Always a whole number of screen pixels per art pixel so the pixel art stays crisp.
     */
    private static float scaleFor(GuiGraphicsExtractor g, boolean crowded) {
        double gs = net.minecraft.client.Minecraft.getInstance().getWindow().getGuiScale();
        int px = Math.max(1, (int) Math.floor(Math.min(1F, 0.4F * g.guiWidth() / W) * gs));
        if (crowded) px = Math.max(1, (int) Math.floor(px * 0.67));
        return (float) (px / gs);
    }

    /** Zero: this class stacks the bars itself (so vanilla's "only the top third of the screen" cut-off does not apply). */
    static int increment() {
        return 0;
    }

    /** Draws one boss bar centred over cx; y is vanilla's row for it. {@code t} is game time in ticks with the partial tick. */
    static void draw(GuiGraphicsExtractor g, Font font, int cx, int y, UUID id, Component name, BossEvent.BossBarColor color, float progress, float t) {
        float prog = Mth.clamp(progress, 0, 1);
        State st = STATES.computeIfAbsent(id, k -> {
            State fresh = new State();
            fresh.first = fresh.seen = t;
            fresh.trail = fresh.last = prog;
            return fresh;
        });
        float dt = Mth.clamp(t - st.seen, 0, 5);
        st.seen = t;
        if (prog < st.last - 0.001F) st.hit = t;
        st.last = prog;
        if (st.trail < prog) st.trail = prog;
        else if (t - st.hit > 14) st.trail = Math.max(prog, st.trail - 0.014F * dt);
        if (STATES.size() > 24) STATES.values().removeIf(o -> t - o.seen > 60 || o.seen > t + 40);
        if (firstId == null || id.equals(firstId) || t != frameT) { // the first bar of a new frame
            lastCount = idx;
            idx = 0;
            yAcc = 0;
            firstId = id;
            frameT = t;
        }
        idx++;
        float scale = scaleFor(g, lastCount > 3);
        y += Math.round(yAcc);
        yAcc += LINE * scale;
        st.name = name;
        st.color = color;
        st.cx = cx;
        st.y = y;
        st.scale = scale;
        if (y > g.guiHeight() * 0.65F) return; // no room left

        // slide in from above while fading in
        float in = Mth.clamp((t - st.first) / 18F, 0, 1);
        float ease = 1 - (1 - in) * (1 - in) * (1 - in);
        float alpha = Math.min(1, ease * 1.4F);

        // shake: a jolt when hit, a nervous tremble when low
        boolean low = prog < 0.25F && prog > 0;
        float hitAge = t - st.hit, amp = hitAge < 9 ? 2.2F * (1 - hitAge / 9) : 0;
        int dx = Math.round(Mth.sin(t * 3.7F) * amp), dy = Math.round(Mth.cos(t * 5.1F) * amp * 0.6F);
        if (low && (int) t % 36 < 3) dx += (int) t % 2 == 0 ? 1 : -1;

        g.pose().pushMatrix();
        g.pose().translate(cx, y);
        g.pose().scale(scale, scale);
        paint(g, font, lookOf(name), name, color, prog, st.trail, t, alpha, dx, dy + Math.round(-(1 - ease) * 40), low);
        g.pose().popMatrix();
    }

    /** Bars whose boss just died stay a moment longer: the trail collapses, the frame sinks and fades and the window bursts into shards. */
    static void drawGhosts(GuiGraphicsExtractor g, Font font, float t) {
        for (var it = STATES.values().iterator(); it.hasNext();) {
            State st = it.next();
            if (t < st.seen - 5) {
                it.remove(); // the world changed under us
                continue;
            }
            float age = t - st.seen - 3; // not drawn for three ticks: gone
            if (age < 0) continue;
            if (st.name == null || st.last > 0.2F || age > GHOST_LIFE) {
                if (age > 60 || st.name == null || st.last > 0.2F && age > 3) it.remove();
                continue;
            }
            float p = age / GHOST_LIFE;
            float alpha = 1 - p * p;
            int dx = age < 8 ? Math.round(Mth.sin(age * 3.1F) * 2.5F * (1 - age / 8)) : 0;
            g.pose().pushMatrix();
            g.pose().translate(st.cx, st.y);
            g.pose().scale(st.scale, st.scale);
            Look look = lookOf(st.name);
            paint(g, font, look, st.name, st.color, 0, st.trail * (1 - Math.min(1, age / 10)), t, alpha, dx, Math.round(p * p * 12), false);
            Style s = styleOf(look);
            for (int i = 0; i < 44; i++) { // shards of the window
                float x0 = WX + rnd(i * 3) * WW, y0 = WY + rnd(i * 5) * WH;
                float vx = (x0 - W / 2F) / W * 5 + (rnd(i * 11) - 0.5F) * 2, vy = -(0.6F + rnd(i * 13) * 2.6F);
                float px = x0 + vx * age * 0.8F, py = y0 + vy * age + 0.14F * age * age;
                int col = i % 3 == 0 ? s.name : i % 3 == 1 ? s.sheen : s.trail;
                int size = i % 4 == 0 ? 2 : 1;
                int sx = -W / 2 + Math.round(px), sy = -6 + Math.round(py);
                g.fill(sx, sy, sx + size, sy + size, withAlpha(col, Math.min(1, (1 - p) * 1.6F)));
            }
            g.pose().popMatrix();
        }
    }

    /** One bar at the origin (cx 0, y 0): back, trail, fill, frame, life and name. */
    private static void paint(GuiGraphicsExtractor g, Font font, Look look, Component name, BossEvent.BossBarColor color, float prog, float trail, float t, float alpha,
            int dx, int dy, boolean low) {
        Style s = styleOf(look);
        int tint = Mth.clamp(Math.round(alpha * 255), 0, 255) << 24 | 0xFFFFFF;
        int left = -W / 2 + dx, top = -6 + dy;
        int wx = left + WX, wy = top + WY;
        int fillW = Math.round(WW * prog), trailW = Math.round(WW * Mth.clamp(trail, 0, 1));
        float throb = 0.5F + 0.5F * Mth.sin(t * 0.6F);

        g.blit(RenderPipelines.GUI_TEXTURED, s.back(), wx, wy, 0, 0, WW, WH, WW, WH, tint);
        if (trailW > fillW) {
            int pulse = Mth.clamp(Math.round(alpha * (205 + 50 * Mth.sin(t * 0.5F))), 0, 255);
            g.blit(RenderPipelines.GUI_TEXTURED, TRAIL, wx + fillW, wy, fillW, 0, trailW - fillW, WH, WW, WH, pulse << 24 | mix(s.trail, 0xFFFFFFFF, 0.4F) & 0xFFFFFF);
        }
        if (fillW > 0) {
            int u = s.scroll == 0 ? 0 : (int) (t * s.scroll) % WW;
            int fillTint = look == Look.PLAIN ? withAlpha(vanillaTint(color), alpha) : tint;
            g.blit(RenderPipelines.GUI_TEXTURED, s.fill(), wx, wy, u, 0, fillW, WH, WW * 2, WH, fillTint);
            fillLife(g, look, s, wx, wy, fillW, t, alpha);
            if (low) g.fill(wx, wy, wx + fillW, wy + WH, withAlpha(0xFFFF1818, alpha * (0.12F + 0.38F * throb)));
            g.fill(wx + fillW - 1, wy, wx + fillW, wy + WH, withAlpha(0xFFFFFFFF, alpha * 0.55F)); // bright tip of the fill
            if (fillW < WW) g.fill(wx + fillW, wy, wx + fillW + 1, wy + WH, withAlpha(0xFF000000, alpha * 0.45F));
        }

        g.blit(RenderPipelines.GUI_TEXTURED, s.frame(), left, top, 0, 0, W, H, W, H, tint);
        frameLife(g, look, left, top, t, alpha);
        if (low) { // a red throb: round the window, a wider glow outside it, and a faint line round the whole body
            ring(g, wx - 1, wy - 1, wx + WW + 1, wy + WH + 1, withAlpha(0xFFFF3A2A, alpha * (0.25F + 0.6F * throb)));
            ring(g, wx - 2, wy - 2, wx + WW + 2, wy + WH + 2, withAlpha(0xFFFF2020, alpha * 0.55F * throb));
            ring(g, left + 14, top + 16, left + 242, top + 38, withAlpha(0xFFFF3030, alpha * 0.4F * throb));
            ring(g, left + 13, top + 15, left + 243, top + 39, withAlpha(0xFFFF3030, alpha * 0.2F * throb));
        }

        Component bold = name.copy().withStyle(ChatFormatting.BOLD);
        int tw = font.width(bold);
        float scale = tw > 104 ? 104F / tw : 1;
        g.pose().pushMatrix();
        g.pose().translate(dx, top + 12 + 0.5F);
        g.pose().scale(scale, scale);
        g.centeredText(font, bold, 1, -3, withAlpha(s.shadow, alpha));
        g.centeredText(font, bold, 0, -4, withAlpha(s.name, alpha));
        g.pose().popMatrix();
    }

    private static void ring(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int col) {
        g.fill(x0, y0, x1, y0 + 1, col);
        g.fill(x0, y1 - 1, x1, y1, col);
        g.fill(x0, y0 + 1, x0 + 1, y1 - 1, col);
        g.fill(x1 - 1, y0 + 1, x1, y1 - 1, col);
    }

    /** Life inside the fill: a sheen sweeping over it and what moves in this boss's material. */
    private static void fillLife(GuiGraphicsExtractor g, Look look, Style s, int wx, int wy, int fillW, float t, float alpha) {
        int band = (int) ((t * 1.7F) % (WW + 90)) - 45;
        int x0 = Math.max(0, band), x1 = Math.min(fillW, band + 40);
        if (x1 > x0) g.blit(RenderPipelines.GUI_TEXTURED, SHEEN, wx + x0, wy, x0 - band, 0, x1 - x0, WH, 40, WH, Mth.clamp(Math.round(alpha * 255), 0, 255) << 24 | s.sheen & 0xFFFFFF);
        switch (look) {
            case SURT -> motes(g, t, 7, 30, 1F, wx, wx + fillW, wy + WH - 3, 6, 0, 0xFFFFC040, alpha * 0.9F, 1, 11);
            case FROST, DEER -> {
                float rate = look == Look.FROST ? 0.03F : 0.045F;
                for (int i = 0; i < 4; i++) { // glints
                    float cyc = t * rate + i * 0.27F;
                    float k = Mth.sin((cyc % 1) * Mth.PI);
                    int x = (int) (rnd(i * 7 + (int) cyc * 13) * fillW);
                    if (k > 0.2F) star(g, wx + x, wy + 2 + (i * 3) % 7, withAlpha(look == Look.FROST ? 0xFFFFFFFF : 0xFFFFF4C0, alpha * k), k > 0.7F);
                }
            }
            case SUNLESS -> motes(g, t, 9, 60, 1F, wx, wx + fillW, wy + WH - 2, 9, -14, 0xFFD8A0FF, alpha * 0.8F, 1, 3);
            case GATE -> motes(g, t, 5, 26, 1F, wx, wx + fillW, wy + WH - 2, 9, 0, 0xFFFFE090, alpha * 0.9F, 1, 5);
            case ELKWIGHT -> motes(g, t, 8, 70, 1F, wx, wx + fillW, wy + WH - 1, 8, 0, 0xFFE8FFC0, alpha * 0.8F, 1, 17);
            case LINDWORM -> {
                for (int x = 0; x < fillW; x += 2) { // a slithering highlight
                    int yy = wy + 1 + Math.round(4 + 3.5F * Mth.sin(x * 0.12F - t * 0.22F));
                    g.fill(wx + x, yy, wx + x + 2, yy + 1, withAlpha(0xFFE8FFB0, alpha * 0.35F));
                }
            }
            default -> {}
        }
    }

    /** Life over the frame: glowing horn tips, pulsing eyes, embers and snow outside the bar. */
    private static void frameLife(GuiGraphicsExtractor g, Look look, int left, int top, float t, float alpha) {
        float pulse = 0.5F + 0.5F * Mth.sin(t * 0.14F);
        float flick = 0.6F + 0.4F * Mth.sin(t * 0.7F) * Mth.sin(t * 0.31F + 1);
        int right = left + W - 1;
        switch (look) {
            case SURT -> {
                for (int[] tip : new int[][] {{14, 1}, {32, 3}}) {
                    glowDot(g, left + tip[0], top + tip[1], 0xFFFFA030, alpha * flick);
                    glowDot(g, right - tip[0], top + tip[1], 0xFFFFA030, alpha * (1.2F - flick * 0.6F));
                }
                motes(g, t, 8, 36, 1F, left + 6, left + W - 6, top + 16, 20, 6, 0xFFFFB347, alpha, 1, 21);
                glowDot(g, left + CAP, top + 27, 0xFFFF7020, alpha * flick * 0.6F);
                glowDot(g, right - CAP, top + 27, 0xFFFF7020, alpha * (1.2F - flick * 0.6F) * 0.6F);
            }
            case FROST -> {
                motes(g, t, 10, 50, 1F, left + 24, left + W - 24, top + 14, -26, 5, 0xFFE8FAFF, alpha * 0.9F, 1, 9);
                star(g, left + 6, top + 9, withAlpha(0xFFFFFFFF, alpha * pulse), true);
                star(g, right - 6, top + 9, withAlpha(0xFFFFFFFF, alpha * (1 - pulse)), true);
                star(g, left + 27, top + 4, withAlpha(0xFFFFFFFF, alpha * (1 - pulse)), true);
                star(g, right - 27, top + 4, withAlpha(0xFFFFFFFF, alpha * pulse), true);
            }
            case SUNLESS -> {
                for (int side = 0; side < 2; side++) {
                    int sx = side == 0 ? left + CAP : right - CAP, sy = top + 27;
                    circle(g, sx, sy, 11, withAlpha(0xFFC070FF, alpha * (0.25F + 0.4F * pulse)));
                    circle(g, sx, sy, 12, withAlpha(0xFF9040FF, alpha * (0.1F + 0.2F * pulse)));
                    for (int k = 0; k < 4; k++) { // sparks circling the dead sun
                        float ang = t * (side == 0 ? 0.07F : -0.07F) + k * Mth.HALF_PI;
                        int px = sx + Math.round(Mth.cos(ang) * 14), py = sy + Math.round(Mth.sin(ang) * 14);
                        g.fill(px, py, px + 2, py + 2, withAlpha(0xFFE0B0FF, alpha * 0.85F));
                    }
                }
            }
            case GATE -> {
                for (int cx : new int[] {left + CAP, right - CAP}) {
                    g.fill(cx - 1, top + 17, cx + 1, top + 30, withAlpha(0xFFFFB048, alpha * (0.15F + 0.4F * flick)));
                    glowDot(g, cx, top + 23, 0xFFFF5020, alpha * flick * 0.7F);
                }
            }
            case ELKWIGHT, DEER -> {
                boolean boss = look == Look.ELKWIGHT;
                for (int cx : new int[] {left + CAP, right - CAP}) {
                    glowDot(g, cx, top + 27, boss ? 0xFFA8FF70 : 0xFFFFE070, alpha * (0.35F + 0.65F * pulse));
                    g.fill(cx - 1, top + 27, cx + 1, top + 28, withAlpha(boss ? 0xFFE0FFC0 : 0xFFFFF8D8, alpha * (0.5F + 0.5F * pulse)));
                }
                motes(g, t, boss ? 6 : 7, 60, 1F, left + 6, left + W - 6, top + 17, 15, 0, boss ? 0xFFB8FF80 : 0xFFFFE890, alpha * 0.85F, 1, 4);
            }
            case MAMMOTH -> motes(g, t, 12, 70, 1F, left + 4, left + W - 4, top + 8, -34, 7, 0xFFFFFFFF, alpha * 0.9F, 1, 12);
            case LINDWORM -> {
                boolean shut = t % 130 > 122;
                for (int cx : new int[] {left + CAP - 3, right - CAP + 3}) {
                    if (shut) g.fill(cx - 4, top + 22, cx + 5, top + 27, withAlpha(0xFF1C6A28, alpha));
                    else glowDot(g, cx, top + 24, 0xFFFFF060, alpha * (0.3F + 0.4F * pulse));
                }
            }
            default -> {}
        }
    }

    /** Deterministic noise in 0..1 from a number. */
    private static float rnd(int seed) {
        float f = Mth.sin(seed * 12.9898F + 1.3F) * 43758.547F;
        return f - Mth.floor(f);
    }

    /**
     * Specks that live for {@code life} ticks: born at row y0, travelling {@code rise} pixels up (negative: down) and {@code drift} sideways,
     * fading in and out. They stay between x0 and x1.
     */
    private static void motes(GuiGraphicsExtractor g, float t, int count, float life, float speed, int x0, int x1, int y0, float rise, float drift, int col, float alpha, int size, int seed) {
        for (int i = 0; i < count; i++) {
            float age = t * speed + rnd(i + seed) * life + i * life / count;
            int cycle = (int) Math.floor(age / life);
            float p = (age - cycle * life) / life;
            int x = x0 + (int) (rnd(i * 31 + cycle * 17 + seed) * (x1 - x0) + drift * p);
            if (x < x0 || x >= x1) continue;
            int y = y0 - Math.round(rise * p);
            g.fill(x, y, x + size, y + size, withAlpha(col, alpha * Mth.sin(p * Mth.PI)));
        }
    }

    /** A soft light: bright core, dimmer squares round it. */
    private static void glowDot(GuiGraphicsExtractor g, int x, int y, int col, float alpha) {
        alpha = Mth.clamp(alpha, 0, 1);
        g.fill(x - 2, y - 2, x + 3, y + 3, withAlpha(col, alpha * 0.14F));
        g.fill(x - 1, y - 1, x + 2, y + 2, withAlpha(col, alpha * 0.35F));
        g.fill(x, y, x + 1, y + 1, withAlpha(mix(col, 0xFFFFFFFF, 0.7F), alpha));
    }

    /** A 4-point glint. */
    private static void star(GuiGraphicsExtractor g, int x, int y, int col, boolean big) {
        g.fill(x, y, x + 1, y + 1, col);
        int soft = withAlpha(col, 0.55F);
        g.fill(x - 1, y, x, y + 1, soft);
        g.fill(x + 1, y, x + 2, y + 1, soft);
        g.fill(x, y - 1, x + 1, y, soft);
        g.fill(x, y + 1, x + 1, y + 2, soft);
        if (big) {
            int far = withAlpha(col, 0.3F);
            g.fill(x - 2, y, x - 1, y + 1, far);
            g.fill(x + 2, y, x + 3, y + 1, far);
            g.fill(x, y - 2, x + 1, y - 1, far);
            g.fill(x, y + 2, x + 1, y + 3, far);
        }
    }

    /** A circle outline about one pixel thick. */
    private static void circle(GuiGraphicsExtractor g, int cx, int cy, int r, int col) {
        for (int dy = -r; dy <= r; dy++) {
            int half = (int) Math.round(Math.sqrt(r * r - dy * dy));
            int next = (int) Math.round(Math.sqrt(Math.max(0, r * r - (Math.abs(dy) + 1) * (Math.abs(dy) + 1))));
            int run = Math.abs(dy) == r ? half : Math.max(1, half - next);
            g.fill(cx - half, cy + dy, cx - half + run, cy + dy + 1, col);
            g.fill(cx + half - run + 1, cy + dy, cx + half + 1, cy + dy + 1, col);
        }
    }

    static int mix(int a, int b, float f) {
        int out = 0xFF000000;
        for (int shift = 0; shift <= 16; shift += 8) out |= Math.round(Mth.lerp(f, a >> shift & 0xFF, b >> shift & 0xFF)) << shift;
        return out;
    }

    static int withAlpha(int argb, float alpha) {
        return Mth.clamp(Math.round((argb >>> 24) * alpha), 0, 255) << 24 | argb & 0xFFFFFF;
    }

    private BossBarArt() {}
}
