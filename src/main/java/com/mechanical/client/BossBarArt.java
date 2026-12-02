package com.mechanical.client;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;

/**
 * The boss bars at the top of the screen, drawn by hand (HpBarsClient cancels vanilla's): each boss has its own frame,
 * fill, name colours and a decoration that moves. The style comes from the bar's name (the boss's translation key);
 * other bosses (vanilla's) get {@link #plain} from the vanilla bar colour. Everything is plain fills, no textures.
 */
final class BossBarArt {
    static final int WIDTH = 200, HEIGHT = 9, LINE = 30;

    private enum Look { FIRE, EMBER, FROST, VOID, GATE, ANTLER, DEER, MAMMOTH, WORM, PLAIN }

    /** Colours (ARGB, opaque) of one boss's bar. */
    private record Style(Look look, int back, int frame, int frameHi, int top, int bottom, int name, int glow, int notches) {}

    private static final Style SURT = new Style(Look.FIRE, 0xFF1A0500, 0xFF5A1400, 0xFFFF7A18, 0xFFFFB020, 0xFFC01800, 0xFFFFB347, 0xFF601000, 10);
    private static final Style EMBER = new Style(Look.EMBER, 0xFF0C0608, 0xFF3A1A14, 0xFFFF8A2A, 0xFFFFA834, 0xFFB0300A, 0xFFFFB866, 0xFF3A0C00, 10);
    private static final Style FROST = new Style(Look.FROST, 0xFF06182A, 0xFF5FB4E6, 0xFFE8FAFF, 0xFFE8FAFF, 0xFF3FA9E8, 0xFFCFF3FF, 0xFF0A3A66, 10);
    private static final Style SUNLESS = new Style(Look.VOID, 0xFF05000A, 0xFF4A1580, 0xFFC36BFF, 0xFF8A33E0, 0xFF1B0638, 0xFFD9A8FF, 0xFF2A0050, 6);
    private static final Style GATE = new Style(Look.GATE, 0xFF101012, 0xFF4A4A52, 0xFF9A9AA6, 0xFFE0602F, 0xFF5A1A10, 0xFFD8D8E0, 0xFF202028, 0);
    private static final Style ELK = new Style(Look.ANTLER, 0xFF0C1408, 0xFFB8AE90, 0xFFF4EEDA, 0xFF9BE070, 0xFF2F6B2A, 0xFFC6F0A0, 0xFF14300F, 10);
    private static final Style DEER = new Style(Look.DEER, 0xFF140E04, 0xFF9A6E28, 0xFFFFE08A, 0xFFF0C050, 0xFF9A5A18, 0xFFFFE9A8, 0xFF4A2C08, 0);
    private static final Style MAMMOTH = new Style(Look.MAMMOTH, 0xFF150F0A, 0xFF6B4A32, 0xFFE8D8C0, 0xFFF5EEDF, 0xFFA88C6A, 0xFFF5EEDF, 0xFF3A2A1C, 10);
    private static final Style WORM = new Style(Look.WORM, 0xFF04120A, 0xFF3E6B2A, 0xFFA8E05A, 0xFF9BE04A, 0xFF1F5A18, 0xFFC8F090, 0xFF0E2A08, 10);

    private static Style styleOf(Component name, BossEvent.BossBarColor color) {
        String key = name.getContents() instanceof TranslatableContents t ? t.getKey() : "";
        return switch (key.substring(key.lastIndexOf('.') + 1)) {
            case "surt" -> SURT;
            case "frost_giant" -> FROST;
            case "ember_enderman" -> EMBER;
            case "sunless_one" -> SUNLESS;
            case "gatewarden" -> GATE;
            case "elkwight" -> ELK;
            case "giant_deer" -> DEER;
            case "woolly_mammoth" -> MAMMOTH;
            case "lindworm" -> WORM;
            default -> plain(color);
        };
    }

    private static Style plain(BossEvent.BossBarColor color) {
        int c = switch (color) {
            case PINK -> 0xFFE060A0;
            case BLUE -> 0xFF4080E0;
            case RED -> 0xFFD03030;
            case GREEN -> 0xFF40B040;
            case YELLOW -> 0xFFE0C030;
            case PURPLE -> 0xFF9040D0;
            case WHITE -> 0xFFE0E0E0;
        };
        return new Style(Look.PLAIN, 0xFF101010, mix(c, 0xFF000000, 0.5F), mix(c, 0xFFFFFFFF, 0.5F), mix(c, 0xFFFFFFFF, 0.3F), mix(c, 0xFF000000, 0.35F), 0xFFFFFFFF, 0xFF202020, 10);
    }

    /** Draws one boss bar with its name centred over cx; y is vanilla's row for the name. */
    static void draw(GuiGraphicsExtractor g, Font font, int cx, int y, Component name, BossEvent.BossBarColor color, float progress, float t) {
        Style s = styleOf(name, color);
        int left = cx - WIDTH / 2, top = y + 3, right = left + WIDTH, bottom = top + HEIGHT;
        int fillEnd = left + 2 + Math.round((WIDTH - 4) * Mth.clamp(progress, 0, 1));

        g.fill(left, top, right, bottom, s.back);
        if (fillEnd > left + 2) {
            g.fillGradient(left + 2, top + 2, fillEnd, bottom - 2, s.top, s.bottom);
            g.fill(left + 2, top + 2, fillEnd, top + 3, mix(s.top, 0xFFFFFFFF, 0.45F)); // lit upper edge
            texture(g, s, left + 2, top + 2, fillEnd, bottom - 2, t);
            float band = left + (t * 1.6F) % (WIDTH + 60) - 30;
            g.fill(Math.max(left + 2, (int) band), top + 2, Math.min(fillEnd, (int) band + 10), bottom - 2, 0x2CFFFFFF); // moving sheen
        }
        for (int i = 1; i < s.notches; i++) {
            int nx = left + 2 + (WIDTH - 4) * i / s.notches;
            g.fill(nx, top + 2, nx + 1, bottom - 2, 0x66000000);
        }
        frame(g, left, top, right, bottom, s);
        decorate(g, s, left, top, right, bottom, fillEnd, t);

        Component bold = name.copy().withStyle(ChatFormatting.BOLD);
        g.centeredText(font, bold, cx + 1, y - 8, s.glow);
        g.centeredText(font, bold, cx, y - 9, s.name);
    }

    /** Frame: dark outer line, bright highlight along the top edge. */
    private static void frame(GuiGraphicsExtractor g, int l, int t, int r, int b, Style s) {
        g.outline(l, t, r - l, b - t, s.frame);
        g.fill(l + 1, t + 1, r - 1, t + 2, withAlpha(s.frameHi, 0.55F));
        g.fill(l, t, r, t + 1, mix(s.frame, s.frameHi, 0.4F));
        g.fill(l, b - 1, r, b, mix(s.frame, 0xFF000000, 0.4F));
    }

    /** Pattern drawn on the filled part, per boss. */
    private static void texture(GuiGraphicsExtractor g, Style s, int x0, int y0, int x1, int y1, float t) {
        switch (s.look) {
            case VOID -> {
                for (int k = 0; k < 9; k++) { // dark bands drifting through the void
                    int bx = x0 + (int) ((k * 23 + t * 0.7F) % WIDTH);
                    g.fill(Math.max(x0, bx), y0, Math.min(x1, bx + 3), y1, 0x55000000);
                }
            }
            case FROST -> {
                for (int x = x0 + 3; x < x1 - 2; x += 11) { // crystal facets: slanted white strokes
                    line(g, x, y1 - 1, x + 3, y0, 0x55FFFFFF);
                }
                int sx = x0 + (int) ((t * 0.9F) % Math.max(1, x1 - x0));
                if (sx < x1) g.fill(sx, y0 + 1, sx + 1, y0 + 2, 0xFFFFFFFF); // glint
            }
            case WORM -> {
                for (int x = x0; x < x1; x++) { // a slithering highlight
                    int yy = y0 + 2 + Math.round(1.5F + 1.5F * Mth.sin(x * 0.35F - t * 0.25F));
                    g.fill(x, yy, x + 1, yy + 1, 0x55E8FFB0);
                }
                for (int x = x0 + 2; x < x1; x += 6) g.fill(x, y1 - 1, x + 1, y1, 0x44000000); // scale seams
            }
            case EMBER -> {
                for (int x = x0 + 5; x < x1 - 1; x += 13) { // charred crust over the glow, its cracks shifting
                    int w = 3 + Mth.abs(x * 17) % 4;
                    g.fill(x, y0, Math.min(x1, x + w), y0 + 1, 0x66200800);
                    g.fill(x + 1, y1 - 1, Math.min(x1, x + w + 2), y1, 0x55200800);
                }
                float pulse = 0.5F + 0.5F * Mth.sin(t * 0.08F);
                g.fill(x0, y0 + 1, x1, y1 - 1, withAlpha(0xFFFFE0A0, 0.12F * pulse)); // the core breathing
            }
            case GATE -> {
                for (int x = x0 + 4; x < x1; x += 24) { // glowing cracks in hot iron
                    g.fill(x, y0, x + 1, y1, 0x55FFC060);
                    g.fill(x + 1, y0 + 2, x + 2, y0 + 3, 0x55FFC060);
                }
            }
            case MAMMOTH -> {
                for (int x = x0; x < x1; x += 2) { // fur: shaggy tufts over the top edge
                    int h = 1 + (Mth.abs(x * 31 + 7) % 3);
                    g.fill(x, y0 - h + 1, x + 1, y0 + 1, 0xFFE9DFC8);
                }
            }
            case ANTLER, DEER -> {
                for (int x = x0 + 5; x < x1 - 2; x += 9) g.fill(x, y0 + 2, x + 1, y1 - 1, 0x22000000); // wood grain
            }
            default -> {}
        }
    }

    /** What sticks out of the bar: flames, ice, void suns, towers, antlers, tusks, fangs. */
    private static void decorate(GuiGraphicsExtractor g, Style s, int l, int t, int r, int b, int fillEnd, float t0) {
        int mid = (t + b) / 2;
        switch (s.look) {
            case FIRE -> {
                for (int x = l + 4; x < fillEnd - 2; x += 4) {
                    tongue(g, x, t, 2 + Math.round(2.4F + 2 * Mth.sin(t0 * 0.3F + x * 0.9F)), 1, t0, x);
                }
                for (int i = 0; i < 7; i++) { // embers lifting off
                    float age = t0 * 0.45F + i * 5.3F;
                    float life = age % 16;
                    int ex = l + 6 + (int) ((i * 53 + (int) (age / 16) * 37) % (WIDTH - 12));
                    g.fill(ex, t - 1 - (int) life, ex + 1, t - (int) life, withAlpha(0xFFFFB347, 1 - life / 16));
                }
                tongue(g, l - 3, b + 1, 15, 3, t0, 0);
                tongue(g, r + 2, b + 1, 15, 3, t0, 5);
            }
            case EMBER -> {
                for (int i = 0; i < 9; i++) { // sparks drifting up off the bar
                    float age = t0 * 0.35F + i * 4.1F;
                    float life = age % 14;
                    int ex = l + 4 + (int) ((i * 41 + (int) (age / 14) * 29) % Math.max(1, fillEnd - l - 6));
                    int sway = Math.round(Mth.sin(age * 0.6F) * 1.2F);
                    g.fill(ex + sway, t - 1 - (int) life, ex + sway + 1, t - (int) life, withAlpha(life < 5 ? 0xFFFFD27A : 0xFFFF6A1A, 1 - life / 14));
                }
                emberEye(g, l - 9, mid, t0);
                emberEye(g, r + 9, mid, t0);
            }
            case FROST -> {
                for (int x = l + 6; x < r - 6; x += 9) { // icicles under the bar
                    int h = 2 + (x * 7 % 3);
                    for (int i = 0; i < h; i++) g.fill(x + i / 2, b + i, x + 3 - i / 2, b + i + 1, i < h - 1 ? 0xCCBFEFFF : 0xFFFFFFFF);
                }
                crystal(g, l - 4, t - 4, 9, 18, s);
                crystal(g, r + 4, t - 4, 9, 18, s);
                crystal(g, l - 9, t + 2, 5, 11, s);
                crystal(g, r + 9, t + 2, 5, 11, s);
            }
            case VOID -> {
                sun(g, l - 7, mid, t0, s);
                sun(g, r + 7, mid, -t0, s);
            }
            case GATE -> {
                for (int x = l + 10; x < r - 8; x += 20) { // rivets
                    g.fill(x, t + 1, x + 2, t + 3, s.frameHi);
                    g.fill(x, b - 3, x + 2, b - 1, s.frameHi);
                }
                tower(g, l - 10, t - 5, s, t0);
                tower(g, r, t - 5, s, t0);
            }
            case ANTLER -> {
                antler(g, l, mid, -1, 3, s.frameHi, s.frame);
                antler(g, r, mid, 1, 3, s.frameHi, s.frame);
                int eye = withAlpha(0xFFB6FF80, 0.5F + 0.5F * Mth.sin(t0 * 0.12F)); // lights pulsing in the beam bases
                g.fill(l - 2, mid - 1, l, mid + 1, eye);
                g.fill(r, mid - 1, r + 2, mid + 1, eye);
            }
            case DEER -> {
                antler(g, l, mid, -1, 5, s.frameHi, s.frame);
                antler(g, r, mid, 1, 5, s.frameHi, s.frame);
                int cx = (l + r) / 2;
                g.fill(cx - 1, t - 3, cx + 2, t, s.frameHi); // a golden crest stud in the middle
                g.fill(cx, t - 4, cx + 1, t - 3, 0xFFFFFFFF);
            }
            case MAMMOTH -> {
                tusk(g, l, b - 1, -1, s);
                tusk(g, r, b - 1, 1, s);
            }
            case WORM -> {
                fangs(g, l - 1, t, -1, s);
                fangs(g, r + 1, t, 1, s);
                eye(g, l - 12, mid, t0);
                eye(g, r + 12, mid, t0);
            }
            default -> {}
        }
    }

    /** A flame tongue: width tapers, tip sways, yellow at the base to red at the tip, hot core. */
    private static void tongue(GuiGraphicsExtractor g, int bx, int by, int height, int half, float t, int seed) {
        for (int row = 0; row < height; row++) {
            float f = row / (float) height;
            int w = Math.max(0, Math.round(half * (1 - f * f)));
            int sway = Math.round(Mth.sin(t * 0.25F + row * 0.4F + seed) * f * 1.6F);
            int c = mix(0xFFFFD84A, 0xFFD02000, f);
            g.fill(bx + sway - w, by - row - 1, bx + sway + w + 1, by - row, withAlpha(c, 1 - f * 0.35F));
            if (w > 1 && f < 0.6F) g.fill(bx + sway, by - row - 1, bx + sway + 1, by - row, 0xFFFFF4B0);
        }
    }

    /** A vertical ice crystal (lens shape), left half lit, right half shaded. */
    private static void crystal(GuiGraphicsExtractor g, int cx, int top, int width, int height, Style s) {
        for (int row = 0; row < height; row++) {
            float f = Math.abs((row + 0.5F) / height * 2 - 1);
            int half = Math.max(0, Math.round(width / 2F * (1 - f * f)));
            g.fill(cx - half, top + row, cx, top + row + 1, mix(s.top, 0xFFFFFFFF, 0.3F));
            g.fill(cx, top + row, cx + half + 1, top + row + 1, mix(s.bottom, 0xFFFFFFFF, 0.1F));
        }
        g.fill(cx, top + 1, cx + 1, top + height - 1, 0xFFFFFFFF); // central ridge
    }

    /** A black sun with a violet rim and rotating corona. */
    private static void sun(GuiGraphicsExtractor g, int cx, int cy, float t, Style s) {
        for (int i = 0; i < 8; i++) {
            float a = i * Mth.PI / 4 + t * 0.04F;
            int len = (i & 1) == 0 ? 6 : 4;
            line(g, cx + Math.round(Mth.cos(a) * 5), cy + Math.round(Mth.sin(a) * 5), cx + Math.round(Mth.cos(a) * (5 + len)), cy + Math.round(Mth.sin(a) * (5 + len)), withAlpha(s.frameHi, 0.75F));
        }
        disc(g, cx, cy, 6, s.frameHi);
        disc(g, cx, cy, 5, s.frame);
        disc(g, cx, cy, 4, 0xFF000000);
    }

    /** A crenellated iron tower with a glowing slit. */
    private static void tower(GuiGraphicsExtractor g, int x, int y, Style s, float t) {
        g.fill(x, y + 3, x + 10, y + 21, s.frame);
        for (int m = 0; m < 3; m++) g.fill(x + m * 4, y, x + m * 4 + 2, y + 4, s.frame); // merlons
        g.fill(x + 1, y + 4, x + 9, y + 5, s.frameHi);
        g.outline(x, y + 3, 10, 18, 0xFF000000);
        g.fill(x + 4, y + 8, x + 6, y + 17, withAlpha(0xFFFF4020, 0.55F + 0.45F * Mth.sin(t * 0.15F)));
    }

    /** Antler: beam rising outward from the bar end with tines tines. */
    private static void antler(GuiGraphicsExtractor g, int bx, int by, int dir, int tines, int light, int dark) {
        int px = bx, py = by;
        for (int i = 0; i < tines + 1; i++) {
            int nx = px + dir * 3, ny = py - 5 - (i == tines ? 1 : 0);
            line(g, px, py, nx, ny, light);
            line(g, px + dir, py, nx + dir, ny, dark); // shaded edge
            line(g, nx, ny, nx + dir * (i % 2 == 0 ? 5 : 4), ny - 3 - i % 2 * 2, light);
            px = nx;
            py = ny;
        }
    }

    /** Curving ivory tusk sweeping out from the bar end and up, tapering to a point. */
    private static void tusk(GuiGraphicsExtractor g, int bx, int by, int dir, Style s) {
        g.fill(Math.min(bx, bx + dir * 3), by - 3, Math.max(bx, bx + dir * 3), by + 2, s.frame); // socket
        for (int i = 0; i < 18; i++) {
            float u = i / 17F;
            int x = bx + dir * Math.round(2 + 11 * Mth.sin(u * 1.35F));
            int y = by - Math.round(15 * u * u) + (int) (3 * (1 - u));
            int th = i < 6 ? 3 : i < 12 ? 2 : 1;
            g.fill(x, y, x + 1, y + th, 0xFFF7F0DC);
            g.fill(x + dir, y + 1, x + dir + 1, y + th + 1, 0xFFB8A888); // shaded side
        }
    }

    /** Two curved fangs hanging from the top corner. */
    private static void fangs(GuiGraphicsExtractor g, int bx, int top, int dir, Style s) {
        g.fill(Math.min(bx, bx + dir * 8), top, Math.max(bx, bx + dir * 8) + 1, top + 3, s.frame);
        for (int k = 0; k < 2; k++) {
            int x = bx + dir * (2 + k * 5);
            for (int i = 0; i < 9 - k * 2; i++) {
                int fx = x + dir * i / 4;
                g.fill(fx, top + 3 + i, fx + (i < 6 ? 2 : 1), top + 4 + i, i < 7 ? 0xFFF0F0D0 : 0xFFFFFFFF);
            }
        }
    }

    /** A slit-pupil serpent eye that now and then narrows. */
    private static void eye(GuiGraphicsExtractor g, int cx, int cy, float t) {
        int open = (t % 120) > 112 ? 0 : 2;
        for (int dy = -open; dy <= open; dy++) {
            int half = 4 - Math.abs(dy);
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, 0xFFE8D030);
        }
        if (open > 0) g.fill(cx, cy - 2, cx + 1, cy + 3, 0xFF101000);
    }

    /** The Ember Enderman's eye: a long slit, white-hot core, orange round it, blinking now and then. */
    private static void emberEye(GuiGraphicsExtractor g, int cx, int cy, float t) {
        boolean shut = (t % 160) > 154;
        g.fill(cx - 6, cy - 2, cx + 7, cy + 3, 0xFF140806); // the charred socket
        if (shut) {
            g.fill(cx - 5, cy, cx + 6, cy + 1, 0xFF7A2A08);
            return;
        }
        g.fill(cx - 5, cy - 1, cx + 6, cy + 2, 0xFFE0520E);
        g.fill(cx - 3, cy, cx + 4, cy + 1, 0xFFFFC060);
        g.fill(cx - 1, cy, cx + 2, cy + 1, 0xFFFFF6D8);
    }

    private static void disc(GuiGraphicsExtractor g, int cx, int cy, int radius, int col) {
        for (int dy = -radius; dy <= radius; dy++) {
            int half = (int) Math.round(Math.sqrt(radius * radius - dy * dy + 0.5));
            g.fill(cx - half, cy + dy, cx + half + 1, cy + dy + 1, col);
        }
    }

    static void line(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1, int col) {
        int dx = Math.abs(x1 - x0), dy = -Math.abs(y1 - y0), sx = x0 < x1 ? 1 : -1, sy = y0 < y1 ? 1 : -1, err = dx + dy;
        while (true) {
            g.fill(x0, y0, x0 + 1, y0 + 1, col);
            if (x0 == x1 && y0 == y1) return;
            int e2 = 2 * err;
            if (e2 >= dy) {
                err += dy;
                x0 += sx;
            }
            if (e2 <= dx) {
                err += dx;
                y0 += sy;
            }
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
