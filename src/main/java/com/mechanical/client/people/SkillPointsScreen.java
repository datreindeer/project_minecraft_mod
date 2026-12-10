package com.mechanical.client.people;

import com.mechanical.skills.Skill;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;

/**
 * The points page shared by the first arrival (SpawnIntroScreen) and the Scrolls of Experience (ExperienceScrollScreen):
 * {@code budget} points over the skills with + and - (or the mouse wheel), a row of pips for the points left, Reset, and
 * Confirm once every point is given. Drawn in code in a {@link Palette}; the header above the seam is the subclass's.
 * Lang keys are {@code <keys>.choose|left|confirm|reset|ready|spend}.
 */
public abstract class SkillPointsScreen extends Screen {
    /** Every colour the page is drawn in. */
    public record Palette(int bg, int bgIn, int dark, int glow, int mid, int deep, int pale, int text, int dim, int full,
            int rowSet, int rowHot, int pipOff, int face, int faceHover, int faceOff, int rimOff, int textOff) {}

    protected static final Skill[] SKILLS = Skill.values();
    private static final int BTN = 12, ROW_GAP = 2;

    protected final Palette c;
    private final String keys;
    protected final int budget;
    protected final int[] points = new int[SKILLS.length];
    private final ItemStack[] icons = new ItemStack[SKILLS.length];
    protected int left, top, w, h;
    private int cols, rows, colW, rowH, gridX, gridY;
    protected int[] button = new int[4]; // the Continue / Confirm button: x, y, w, h
    private int[] reset = new int[4];

    protected SkillPointsScreen(Component title, Palette palette, String keys, int budget) {
        super(title);
        this.c = palette;
        this.keys = keys;
        this.budget = budget;
        for (int i = 0; i < SKILLS.length; i++) icons[i] = SKILLS[i].icon();
    }

    protected int spent() {
        int n = 0;
        for (int p : points) n += p;
        return n;
    }

    /** The most points skill {@code i} may take (beyond the budget itself). */
    protected int cap(int i) {
        return Integer.MAX_VALUE;
    }

    /** The answer is ready: send it. */
    protected abstract void confirm();

    /** Portrait, name and line above the seam. */
    protected abstract void header(GuiGraphicsExtractor g, int mouseX, int mouseY);

    /** Whether the points page shows (SpawnIntro has a welcome page first). */
    protected boolean pointsPage() {
        return true;
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        layoutPoints();
        place();
    }

    /** The panel's size for the points grid. */
    protected void layoutPoints() {
        cols = width >= 480 ? 3 : 2;
        rows = (SKILLS.length + cols - 1) / cols;
        colW = Math.min(148, (width - 16 - 24 - (cols - 1) * 6) / cols);
        rowH = Math.clamp((height - 16 - 104) / rows, 15, 21);
        w = 24 + cols * colW + (cols - 1) * 6;
        h = 66 + rows * rowH + 34;
        button = new int[] {0, 0, 90, 20};
    }

    /** Centres the panel ({@link #w} x {@link #h}) and puts the buttons and grid in it. */
    protected void place() {
        left = (width - w) / 2;
        top = Math.max(4, (height - h) / 2);
        button[0] = left + w - 12 - button[2];
        button[1] = top + h - 12 - button[3];
        reset = new int[] {left + 12, button[1] + 3, 56, 14};
        gridX = left + 12;
        gridY = top + 62;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    // ------------------------------------------------------------------ input

    protected static boolean in(int[] r, double x, double y) {
        return x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
    }

    protected void click(float pitch) {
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

    private boolean canAdd(int i) {
        return spent() < budget && points[i] < cap(i);
    }

    private void adjust(int i, int by) {
        if (by > 0 ? !canAdd(i) : points[i] <= 0) return;
        points[i] += by;
        click(by > 0 ? 1.25F : 0.85F);
    }

    /** Continue or Confirm: true when it did something. */
    protected boolean advance() {
        if (spent() != budget) return false;
        confirm();
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2F));
        return true;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
        if (in(button, event.x(), event.y())) return advance();
        if (pointsPage()) {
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
        int i = pointsPage() ? rowAt(x, y) : -1;
        if (i >= 0 && scrollY != 0) adjust(i, scrollY > 0 ? 1 : -1);
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) return advance() || true;
        return super.keyPressed(event);
    }

    /** Screenshot harness (DeepShots): {@code pts MINING=3,COOKING=7}, {@code confirm}. */
    public void harness(String cmd) {
        if (cmd.startsWith("pts ")) {
            java.util.Arrays.fill(points, 0);
            for (String kv : cmd.substring(4).split(",")) points[Skill.valueOf(kv.split("=")[0]).ordinal()] = Integer.parseInt(kv.split("=")[1]);
        } else if (cmd.equals("confirm")) advance();
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractBackground(g, mouseX, mouseY, a);
        // a soft halo of light round the panel, then the panel
        for (int k = 5; k >= 1; k--) frame(g, left - k * 2, top - k * 2, w + k * 4, h + k * 4, (0x0C - k) << 24 | c.glow & 0xFFFFFF);
        frame(g, left - 1, top - 1, w + 2, h + 2, c.dark);
        frame(g, left, top, w, h, 0xFF000000 | c.glow);
        frame(g, left + 1, top + 1, w - 2, h - 2, c.bg | 0xFF000000);
        frame(g, left + 3, top + 3, w - 6, h - 6, 0xFF000000 | c.deep);
        frame(g, left + 4, top + 4, w - 8, h - 8, c.bg | 0xFF000000);
    }

    /** A filled rectangle with its four corner pixels cut: the stepped corner of a pixel-art frame. */
    static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int colour) {
        g.fill(x + 1, y, x + w - 1, y + 1, colour);
        g.fill(x, y + 1, x + w, y + h - 1, colour);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, colour);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        header(g, mouseX, mouseY);
        seam(g, left + 12, top + 44, w - 24);
        if (pointsPage()) strengths(g, mouseX, mouseY);
        else page(g, mouseX, mouseY);
        super.extractRenderState(g, mouseX, mouseY, a);
    }

    /** What shows when {@link #pointsPage()} is false. */
    protected void page(GuiGraphicsExtractor g, int mouseX, int mouseY) {}

    private void strengths(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        // heading, and the points left as a row of glowing pips
        g.text(font, Component.translatable(keys + ".choose"), left + 12, top + 49, c.pale, true);
        int left_ = budget - spent();
        Component count = Component.translatable(keys + ".left", left_);
        int cx = left + w - 12 - font.width(count);
        g.text(font, count, cx, top + 15, left_ == 0 ? c.full : c.glow, true);
        for (int i = 0; i < budget; i++) {
            int px = left + w - 12 - (budget - i) * 8 + 2, py = top + 28;
            boolean on = i < left_;
            g.fill(px, py, px + 6, py + 6, c.dark);
            g.fill(px + 1, py + 1, px + 5, py + 5, on ? c.glow : c.pipOff);
            if (on) g.fill(px + 1, py + 1, px + 3, py + 3, c.pale);
        }
        for (int i = 0; i < SKILLS.length; i++) {
            int x = gridX + i / rows * (colW + 6), y = gridY + i % rows * rowH, rh = rowH - ROW_GAP;
            boolean hot = rowAt(mouseX, mouseY) == i, set = points[i] > 0;
            g.fill(x, y, x + colW, y + rh, set ? c.rowSet : hot ? c.rowHot : c.bgIn);
            g.fill(x, y, x + 1, y + rh, set ? c.mid : c.deep);
            if (set) g.fill(x + colW - 1, y, x + colW, y + rh, c.deep);
            g.item(icons[i], x + 3, y + (rh - 16) / 2);
            int[] m = minus(i), p = plus(i);
            g.text(font, cut(Component.translatable(SKILLS[i].langKey()), m[0] - (x + 22) - 3), x + 22, y + (rh - 8) / 2, set ? c.pale : c.text, set);
            button(g, m, Component.literal("-"), points[i] > 0, in(m, mouseX, mouseY));
            button(g, p, Component.literal("+"), canAdd(i), in(p, mouseX, mouseY));
            String v = points[i] == 0 ? "0" : "+" + points[i];
            g.text(font, v, m[0] + BTN + 8 - font.width(v) / 2, y + (rh - 8) / 2, set ? c.glow : c.dim, set);
        }
        boolean ready = spent() == budget;
        button(g, button, Component.translatable(keys + ".confirm"), ready, in(button, mouseX, mouseY));
        button(g, reset, Component.translatable(keys + ".reset"), spent() > 0, in(reset, mouseX, mouseY));
        Component hint = Component.translatable(ready ? keys + ".ready" : keys + ".spend", left_);
        g.text(font, hint, button[0] - 8 - font.width(hint), button[1] + 6, ready ? c.full : c.dim, false);
        int over = rowAt(mouseX, mouseY);
        if (over >= 0) g.setTooltipForNextFrame(font, Component.translatable("gui.mechanical.skills.how." + SKILLS[over].key()), mouseX, mouseY);
    }

    /** A pixel-art button: lit rim and a pale top edge when it can be pressed, plain and dim when it cannot. */
    protected void button(GuiGraphicsExtractor g, int[] r, Component label, boolean enabled, boolean hover) {
        int x = r[0], y = r[1], bw = r[2], bh = r[3];
        g.fill(x, y, x + bw, y + bh, c.dark);
        int face = !enabled ? c.faceOff : hover ? c.faceHover : c.face;
        g.fill(x + 1, y + 1, x + bw - 1, y + bh - 1, face);
        if (enabled) {
            g.fill(x + 1, y + 1, x + bw - 1, y + 2, hover ? c.pale : c.glow);
            g.fill(x + 1, y + bh - 2, x + bw - 1, y + bh - 1, hover ? c.mid : c.deep);
        } else g.fill(x + 1, y + 1, x + bw - 1, y + 2, c.rimOff);
        int tx = x + (bw - font.width(label)) / 2, ty = y + (bh - 8) / 2;
        g.text(font, label, tx, ty, enabled ? c.pale : c.textOff, enabled);
    }

    /** A running stitch across the panel. */
    private void seam(GuiGraphicsExtractor g, int x, int y, int w) {
        for (int k = 0; k < w; k += 6) {
            g.fill(x + k, y, x + Math.min(w, k + 3), y + 1, c.deep);
            g.fill(x + k, y + 1, x + Math.min(w, k + 3), y + 2, c.dark);
        }
    }

    private FormattedCharSequence cut(Component text, int width) {
        if (font.width(text) <= width) return text.getVisualOrderText();
        return net.minecraft.locale.Language.getInstance().getVisualOrder(
                FormattedText.composite(font.substrByWidth(text, width - font.width("...")), FormattedText.of("...")));
    }
}
