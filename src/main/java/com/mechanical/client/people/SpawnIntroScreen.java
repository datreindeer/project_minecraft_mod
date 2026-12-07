package com.mechanical.client.people;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.people.SpawnIntro;
import com.mechanical.people.SpawnSpirit;
import com.mechanical.skills.Skill;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.client.resources.sounds.SoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * The first arrival: the Spawn Spirit welcomes the player to the world by its name (page one), then asks where their
 * strength begins (page two): {@link SpawnIntro#POINTS} points over the skills with + and -, then Confirm. Drawn in
 * code in the spirit's light blue. The player cannot leave it: Escape does nothing and the server sends it again if it
 * is gone; the server closes it when the answer is taken (SpawnIntro.Open with 0 points).
 */
public class SpawnIntroScreen extends Screen {
    private static final int BG = 0xF00E1624, BG_IN = 0xFF132033, DARK = 0xFF070B12, GLOW = 0xFF9FE8FF, MID = 0xFF4E9CC4, DEEP = 0xFF2A5C80,
            PALE = 0xFFE8FBFF, TEXT = 0xFFD2EAF6, DIM = 0xFF7FA6BC, FULL = 0xFFFFD27A;
    private static final Skill[] SKILLS = Skill.values();
    private static final String[] BODY = {"gui.mechanical.spawn_intro.body_1", "gui.mechanical.spawn_intro.body_2", "gui.mechanical.spawn_intro.body_3"};
    private static final int BTN = 12, ROW_GAP = 2;

    private final String world;
    private final int budget;
    private final int[] points = new int[SKILLS.length];
    private final ItemStack[] icons = new ItemStack[SKILLS.length];
    private int page;
    private SoundInstance voice;
    private boolean spoke;
    private int left, top, w, h, cols, rows, colW, rowH, gridX, gridY;
    private int[] button = new int[4]; // the Continue / Confirm button: x, y, w, h
    private int[] reset = new int[4];

    public SpawnIntroScreen(String world, int budget) {
        super(Component.translatable("gui.mechanical.spawn_intro.title"));
        this.world = world;
        this.budget = budget;
        for (int i = 0; i < SKILLS.length; i++) icons[i] = SKILLS[i].icon();
    }

    private int spent() {
        int n = 0;
        for (int p : points) n += p;
        return n;
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        if (!spoke) voice = Voices.play(Component.translatable(BODY[0]));
        spoke = true;
        if (page == 0) {
            w = Math.min(320, width - 16);
            int body = 0;
            for (String key : BODY) body += font.split(Component.translatable(key, Component.literal(world)), w - 32).size() * 10 + 4;
            h = 78 + body + 8 + 20 + 12;
            button = new int[] {0, 0, 90, 20};
        } else {
            cols = width >= 480 ? 3 : 2;
            rows = (SKILLS.length + cols - 1) / cols;
            colW = Math.min(148, (width - 16 - 24 - (cols - 1) * 6) / cols);
            rowH = Math.clamp((height - 16 - 104) / rows, 15, 21);
            w = 24 + cols * colW + (cols - 1) * 6;
            h = 66 + rows * rowH + 34;
            button = new int[] {0, 0, 90, 20};
        }
        left = (width - w) / 2;
        top = Math.max(4, (height - h) / 2);
        button[0] = left + w - 12 - button[2];
        button[1] = top + h - 12 - button[3];
        reset = new int[] {left + 12, button[1] + 3, 56, 14};
        gridX = left + 12;
        gridY = top + 62;
    }

    @Override
    public void removed() {
        Voices.stop(voice);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    // ------------------------------------------------------------------ input

    private static boolean in(int[] r, double x, double y) {
        return x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
    }

    private void click(float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    private int[] minus(int i) {
        return new int[] {gridX + i / rows * (colW + 6) + colW - 42, gridY + i % rows * rowH + (rowH - ROW_GAP - BTN) / 2, BTN, BTN};
    }

    private int[] plus(int i) {
        int[] m = minus(i);
        return new int[] {m[0] + 28, m[1], BTN, BTN};
    }

    private int rowAt(double mx, double my) {
        int c = (int) Math.floor((mx - gridX) / (colW + 6));
        int r = (int) Math.floor((my - gridY) / rowH);
        if (c < 0 || c >= cols || r < 0 || r >= rows || mx - gridX - c * (colW + 6) >= colW) return -1;
        int i = c * rows + r;
        return i < SKILLS.length ? i : -1;
    }

    private void adjust(int i, int by) {
        if (by > 0 ? spent() >= budget : points[i] <= 0) return;
        points[i] += by;
        click(by > 0 ? 1.25F : 0.85F);
    }

    private boolean advance() {
        if (page == 0) {
            page = 1;
            Voices.stop(voice);
            click(1.0F);
            rebuildWidgets();
            return true;
        }
        if (spent() != budget) return false;
        ClientPacketDistributor.sendToServer(new SpawnIntro.Confirm(java.util.Arrays.stream(points).boxed().toList()));
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2F));
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
        if (in(button, event.x(), event.y())) return advance();
        if (page == 1) {
            if (in(reset, event.x(), event.y())) {
                java.util.Arrays.fill(points, 0);
                click(0.8F);
                return true;
            }
            for (int i = 0; i < SKILLS.length; i++) {
                if (in(minus(i), event.x(), event.y())) adjust(i, -1);
                else if (in(plus(i), event.x(), event.y())) adjust(i, 1);
            }
        }
        return true;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        int i = page == 1 ? rowAt(x, y) : -1;
        if (i >= 0 && scrollY != 0) adjust(i, scrollY > 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) return advance() || true;
        return true; // nothing else: not Escape, not the inventory
    }

    /** Screenshot harness (DeepShots): {@code next}, {@code pts MINING=3,COOKING=7}, {@code confirm}. */
    public void harness(String cmd) {
        if (cmd.equals("next") && page == 0) advance();
        else if (cmd.startsWith("pts ")) {
            java.util.Arrays.fill(points, 0);
            for (String kv : cmd.substring(4).split(",")) points[Skill.valueOf(kv.split("=")[0]).ordinal()] = Integer.parseInt(kv.split("=")[1]);
        } else if (cmd.equals("confirm")) advance();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractBackground(g, mouseX, mouseY, a);
        // a soft halo of the spirit's light round the panel, then the panel
        for (int k = 5; k >= 1; k--) frame(g, left - k * 2, top - k * 2, w + k * 4, h + k * 4, (0x0C - k) << 24 | 0x9FE8FF);
        frame(g, left - 1, top - 1, w + 2, h + 2, DARK);
        frame(g, left, top, w, h, 0xFF000000 | GLOW);
        frame(g, left + 1, top + 1, w - 2, h - 2, BG | 0xFF000000);
        frame(g, left + 3, top + 3, w - 6, h - 6, 0xFF000000 | DEEP);
        frame(g, left + 4, top + 4, w - 8, h - 8, BG | 0xFF000000);
    }

    /** A filled rectangle with its four corner pixels cut: the stepped corner of a pixel-art frame. */
    static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int colour) {
        g.fill(x + 1, y, x + w - 1, y + 1, colour);
        g.fill(x, y + 1, x + w, y + h - 1, colour);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, colour);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        orb(g, left + 22, top + 24);
        Component name = Component.translatable("entity.mechanical.spawn_spirit");
        g.text(font, name, left + 40, top + 15, 0xFF000000 | SpawnSpirit.GLOW, true);
        g.text(font, Component.translatable(page == 0 ? "gui.mechanical.spawn_intro.speaks" : "gui.mechanical.spawn_intro.road"), left + 40, top + 26, DIM, false);
        seam(g, left + 12, top + 44, w - 24);
        if (page == 0) welcome(g, mouseX, mouseY);
        else strengths(g, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, a);
    }

    private void welcome(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        Component head = Component.translatable("gui.mechanical.spawn_intro.welcome", Component.literal(world));
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(left + w / 2.0F, top + 54);
        pose.scale(2, 2);
        g.text(font, head, -font.width(head) / 2, 0, PALE, true);
        pose.popMatrix();
        int y = top + 78;
        for (String key : BODY) {
            for (FormattedCharSequence line : font.split(Component.translatable(key, Component.literal(world).withColor(GLOW & 0xFFFFFF)), w - 32)) {
                g.text(font, line, left + 16, y, TEXT, false);
                y += 10;
            }
            y += 4;
        }
        button(g, button, Component.translatable("gui.mechanical.spawn_intro.continue"), true, in(button, mouseX, mouseY));
    }

    private void strengths(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // heading, flavour, and the points left as a row of glowing pips
        Component head = Component.translatable("gui.mechanical.spawn_intro.choose");
        g.text(font, head, left + 12, top + 49, PALE, true);
        int left_ = budget - spent();
        Component count = Component.translatable("gui.mechanical.spawn_intro.left", left_);
        int cx = left + w - 12 - font.width(count);
        g.text(font, count, cx, top + 15, left_ == 0 ? FULL : GLOW, true);
        for (int i = 0; i < budget; i++) {
            int px = left + w - 12 - (budget - i) * 8 + 2, py = top + 28;
            boolean on = i < left_;
            g.fill(px, py, px + 6, py + 6, DARK);
            g.fill(px + 1, py + 1, px + 5, py + 5, on ? GLOW : 0xFF1C2C40);
            if (on) g.fill(px + 1, py + 1, px + 3, py + 3, PALE);
        }
        for (int i = 0; i < SKILLS.length; i++) {
            int x = gridX + i / rows * (colW + 6), y = gridY + i % rows * rowH, rh = rowH - ROW_GAP;
            boolean hot = rowAt(mouseX, mouseY) == i, set = points[i] > 0;
            g.fill(x, y, x + colW, y + rh, set ? 0xFF1A3550 : hot ? 0xFF182A40 : BG_IN);
            g.fill(x, y, x + 1, y + rh, set ? MID : DEEP);
            if (set) g.fill(x + colW - 1, y, x + colW, y + rh, DEEP);
            g.item(icons[i], x + 3, y + (rh - 16) / 2);
            int[] m = minus(i), p = plus(i);
            g.text(font, cut(Component.translatable(SKILLS[i].langKey()), m[0] - (x + 22) - 3), x + 22, y + (rh - 8) / 2, set ? PALE : TEXT, set);
            button(g, m, Component.literal("-"), points[i] > 0, in(m, mouseX, mouseY));
            button(g, p, Component.literal("+"), spent() < budget, in(p, mouseX, mouseY));
            String v = points[i] == 0 ? "0" : "+" + points[i];
            g.text(font, v, m[0] + BTN + 8 - font.width(v) / 2 + 0, y + (rh - 8) / 2, set ? GLOW : DIM, set);
        }
        boolean ready = spent() == budget;
        boolean hover = in(button, mouseX, mouseY);
        button(g, button, Component.translatable("gui.mechanical.spawn_intro.confirm"), ready, hover);
        button(g, reset, Component.translatable("gui.mechanical.spawn_intro.reset"), spent() > 0, in(reset, mouseX, mouseY));
        Component hint = Component.translatable(ready ? "gui.mechanical.spawn_intro.ready" : "gui.mechanical.spawn_intro.spend", left_);
        g.text(font, hint, button[0] - 8 - font.width(hint), button[1] + 6, ready ? FULL : DIM, false);
        int over = rowAt(mouseX, mouseY);
        if (over >= 0) g.setTooltipForNextFrame(font, Component.translatable("gui.mechanical.skills.how." + SKILLS[over].key()), mouseX, mouseY);
    }

    /** A pixel-art button: lit rim and a pale top edge when it can be pressed, plain and dim when it cannot. */
    private void button(GuiGraphicsExtractor g, int[] r, Component label, boolean enabled, boolean hover) {
        int x = r[0], y = r[1], bw = r[2], bh = r[3];
        g.fill(x, y, x + bw, y + bh, DARK);
        int face = !enabled ? 0xFF16202E : hover ? 0xFF2E6C94 : 0xFF204A6C;
        g.fill(x + 1, y + 1, x + bw - 1, y + bh - 1, face);
        if (enabled) {
            g.fill(x + 1, y + 1, x + bw - 1, y + 2, hover ? PALE : GLOW);
            g.fill(x + 1, y + bh - 2, x + bw - 1, y + bh - 1, hover ? MID : DEEP);
        } else g.fill(x + 1, y + 1, x + bw - 1, y + 2, 0xFF22324A);
        int tx = x + (bw - font.width(label)) / 2, ty = y + (bh - 8) / 2;
        g.text(font, label, tx, ty, enabled ? PALE : 0xFF506A80, enabled);
    }

    /** A running stitch of light across the panel. */
    private static void seam(GuiGraphicsExtractor g, int x, int y, int w) {
        for (int k = 0; k < w; k += 6) {
            g.fill(x + k, y, x + Math.min(w, k + 3), y + 1, DEEP);
            g.fill(x + k, y + 1, x + Math.min(w, k + 3), y + 2, DARK);
        }
    }

    /** The spirit's portrait: a pale orb in rings of blue, with a few motes of light turning round it. */
    private void orb(GuiGraphicsExtractor g, int cx, int cy) {
        for (int dy = -5; dy <= 5; dy++)
            for (int dx = -5; dx <= 5; dx++) {
                double d = Math.hypot(dx, dy);
                int c = d <= 1.6 ? PALE : d <= 3.1 ? GLOW : d <= 4.4 ? MID : d <= 5.3 ? DEEP : 0;
                if (c == 0) continue;
                g.fill(cx + dx * 2 - 1, cy + dy * 2 - 1, cx + dx * 2 + 1, cy + dy * 2 + 1, 0xFF000000 | c);
            }
        g.fill(cx - 5, cy - 6, cx - 3, cy - 4, 0xFFFFFFFF);
        double t = Util.getMillis() / 900.0;
        for (int k = 0; k < 3; k++) {
            double a = t + k * Math.PI * 2 / 3;
            int mx = cx + (int) Math.round(Math.cos(a) * 12), my = cy + (int) Math.round(Math.sin(a) * 12 * 0.7);
            g.fill(mx - 1, my - 1, mx + 1, my + 1, 0xFF000000 | (k == 1 ? PALE : GLOW));
        }
    }

    private FormattedCharSequence cut(Component text, int width) {
        if (font.width(text) <= width) return text.getVisualOrderText();
        return net.minecraft.locale.Language.getInstance().getVisualOrder(
                FormattedText.composite(font.substrByWidth(text, width - font.width("...")), FormattedText.of("...")));
    }
}
