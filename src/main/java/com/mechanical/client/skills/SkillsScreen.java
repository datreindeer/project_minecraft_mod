package com.mechanical.client.skills;

import static com.mechanical.client.ui.HideUi.DARK;
import static com.mechanical.client.ui.HideUi.DIM;
import static com.mechanical.client.ui.HideUi.EDGE_DARK;
import static com.mechanical.client.ui.HideUi.GOLD;
import static com.mechanical.client.ui.HideUi.GOOD;
import static com.mechanical.client.ui.HideUi.LABEL;
import static com.mechanical.client.ui.HideUi.NAME;
import static com.mechanical.client.ui.HideUi.TEXT;

import java.util.List;
import java.util.Locale;

import com.mechanical.Mechanical;
import com.mechanical.client.ui.HideUi;
import com.mechanical.magic.Element;
import com.mechanical.magic.GemCutting;
import com.mechanical.magic.Runes;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;

/**
 * The K screen: the skills in two columns on the left (icon, name, level, the way to the next level, and the jewelry bonus in
 * gold), and on the right the picked skill: its level and XP, and its perks, lit when unlocked with the chance they give
 * now, dim with the level they unlock at while locked.
 */
public class SkillsScreen extends Screen {
    /** The skill picked when the screen was last open, for the next time. */
    static Skill last = Skill.MINING;
    private static final Skill[] SKILLS = Skill.values();
    private static final int PAD = 8, HEAD = 28, COL_W = 130, COL_GAP = 4, LIST_W = 2 * COL_W + COL_GAP,
            ROWS = (SKILLS.length + 1) / 2, GAP = 6, LOCKED = 0xFF7E6E58;
    /** What MAGIC opens beside its perks (gui.mechanical.skills.magic.LEVEL): these ask for the skill's own level, not the jewelry's. */
    private static final int[] MAGIC_UNLOCKS = {Runes.INSCRIBE_LEVEL, GemCutting.MAGIC_CUT_LEVEL, Element.HIGH_END_LEVEL, Runes.CORE_LEVEL};
    private static final Identifier CHECK = Identifier.fromNamespaceAndPath(Mechanical.MODID, "quest/check"),
            LOCK = Identifier.fromNamespaceAndPath(Mechanical.MODID, "quest/lock");

    private final ItemStack[] icons = new ItemStack[SKILLS.length];
    private Skill picked;
    private int left, top, w, h, step, paneW;

    public SkillsScreen(Skill picked) {
        super(Component.translatable("gui.mechanical.skills.title"));
        this.picked = picked;
        for (int i = 0; i < SKILLS.length; i++) icons[i] = SKILLS[i].icon();
    }

    @Override
    protected void init() {
        step = Math.clamp((height - 8 - HEAD - PAD) / ROWS, 14, 22);
        paneW = Math.clamp(width - 8 - 2 * PAD - LIST_W - GAP, 120, 176);
        w = 2 * PAD + LIST_W + GAP + paneW;
        h = HEAD + ROWS * step - 2 + PAD;
        left = (width - w) / 2;
        top = (height - h) / 2;
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private void pick(Skill s) {
        if (s == picked) return;
        picked = last = s;
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (SkillsClient.KEY.matches(event)) {
            onClose();
            return true;
        }
        int key = event.key();
        if (key == InputConstants.KEY_UP || key == InputConstants.KEY_DOWN) {
            pick(SKILLS[Math.floorMod(picked.ordinal() + (key == InputConstants.KEY_UP ? -1 : 1), SKILLS.length)]);
            return true;
        }
        if (key == InputConstants.KEY_LEFT || key == InputConstants.KEY_RIGHT) {
            int other = picked.ordinal() + (key == InputConstants.KEY_LEFT ? -ROWS : ROWS);
            if (other >= 0 && other < SKILLS.length) pick(SKILLS[other]);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int row = rowAt(event.x(), event.y());
        if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && row >= 0) {
            pick(SKILLS[row]);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (scrollY != 0) pick(SKILLS[Math.clamp(picked.ordinal() + (scrollY > 0 ? -1 : 1), 0, SKILLS.length - 1)]);
        return true;
    }

    private int rowAt(double mx, double my) {
        int x = left + PAD, y0 = top + HEAD;
        if (mx < x || mx >= x + LIST_W || my < y0 || (mx - x) % (COL_W + COL_GAP) >= COL_W) return -1;
        int r = (int) ((my - y0) / step), i = (int) ((mx - x) / (COL_W + COL_GAP)) * ROWS + r;
        return r < ROWS && i < SKILLS.length && my - y0 - r * step < step - 2 ? i : -1;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractBackground(g, mouseX, mouseY, a);
        HideUi.panel(g, left, top, w, h);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        Player p = minecraft.player;
        if (p == null) return;
        header(g, p);
        Component tip = null;
        for (int i = 0; i < SKILLS.length; i++) {
            Component t = row(g, p, i, mouseX, mouseY);
            if (t != null) tip = t;
        }
        pane(g, p);
        super.extractRenderState(g, mouseX, mouseY, a);
        if (tip != null) g.setTooltipForNextFrame(font, tip, mouseX, mouseY);
    }

    private void header(GuiGraphicsExtractor g, Player p) {
        g.text(font, title.copy().withStyle(ChatFormatting.BOLD), left + PAD, top + 8, NAME, true);
        String n = String.valueOf(Skills.totalLevel(p));
        int nx = left + w - PAD - font.width(n);
        g.text(font, n, nx, top + 8, NAME, true);
        Component label = Component.translatable("gui.mechanical.skills.total");
        g.text(font, label, nx - 4 - font.width(label), top + 8, DIM, false);
        HideUi.seam(g, left + 7, top + 21, w - 14);
    }

    /** One skill's row; returns the jewelry tooltip when the mouse is on its "+N". */
    private Component row(GuiGraphicsExtractor g, Player p, int i, int mouseX, int mouseY) {
        Skill s = SKILLS[i];
        int x = left + PAD + i / ROWS * (COL_W + COL_GAP), y = top + HEAD + i % ROWS * step, rh = step - 2;
        boolean selected = s == picked;
        HideUi.row(g, x, y, COL_W, rh, selected || rowAt(mouseX, mouseY) == i, true);
        if (selected) {
            g.outline(x, y, COL_W, rh, GOLD);
        }
        g.item(icons[i], x + 3, y + (rh - 16) / 2);

        int xp = Skills.xp(p, s), level = Skills.level(xp), bonus = Skills.bonus(p, s);
        boolean two = rh >= 20;
        int ty = two ? y + 3 : y + (rh - 9) / 2, right = x + COL_W - 5;
        String plus = bonus > 0 ? "+" + bonus : "", lv = String.valueOf(level);
        int plusW = bonus > 0 ? font.width(plus) + 2 : 0, lvX = right - plusW - font.width(lv);
        if (bonus > 0) g.text(font, plus, right - plusW + 2, ty, GOLD, true);
        g.text(font, lv, lvX, ty, NAME, true);
        g.text(font, cut(Component.translatable(s.langKey()), lvX - 5 - (x + 22)), x + 22, ty, selected ? NAME : TEXT, true);
        int colour = level >= Skills.MAX_LEVEL ? GOOD : GOLD;
        if (two) {
            bar(g, x + 23, y + rh - 6, COL_W - 29, 2, progress(xp), colour);
        } else { // no frame: on a short row a framed bar would underline the name
            int bw = COL_W - 27, by = y + rh - 2;
            g.fill(x + 22, by, x + 22 + bw, by + 1, DARK);
            g.fill(x + 22, by, x + 22 + (int) Math.ceil(bw * progress(xp)), by + 1, colour);
        }
        boolean onPlus = bonus > 0 && mouseX >= right - plusW && mouseX < right + 2 && mouseY >= ty - 1 && mouseY < ty + 9;
        return onPlus ? Component.translatable("gui.mechanical.skills.bonus_tip", bonus) : null;
    }

    private void pane(GuiGraphicsExtractor g, Player p) {
        int px = left + PAD + LIST_W + GAP, py = top + HEAD, ph = ROWS * step - 2;
        HideUi.inset(g, px, py, paneW, ph);
        int x = px + 6, iw = paneW - 12, y = py + 6;
        Skill s = picked;
        int xp = Skills.xp(p, s), level = Skills.level(xp), bonus = Skills.bonus(p, s), eff = Skills.effectiveLevel(p, s);

        HideUi.slot(g, x, y);
        g.item(icons[s.ordinal()], x + 1, y + 1);
        g.text(font, cut(Component.translatable(s.langKey()).withStyle(ChatFormatting.BOLD), iw - 23), x + 23, y + 1, NAME, true);
        Component lv = Component.translatable("gui.mechanical.skills.level", level);
        if (bonus > 0) lv = lv.copy().append(Component.literal(" +" + bonus).withColor(GOLD));
        g.text(font, lv, x + 23, y + 11, TEXT, false);
        y += 24;

        boolean max = level >= Skills.MAX_LEVEL;
        bar(g, x + 1, y, iw - 2, 4, progress(xp), max ? GOOD : GOLD);
        y += 8;
        if (max) {
            g.text(font, Component.translatable("gui.mechanical.skills.max"), x, y, GOOD, false);
        } else {
            int from = Skills.xpForLevel(level), to = Skills.xpForLevel(level + 1);
            g.text(font, Component.translatable("gui.mechanical.skills.xp", num(xp - from), num(to - from)), x, y, DIM, false);
            Component go = Component.translatable("gui.mechanical.skills.to_go", num(to - xp));
            g.text(font, go, x + iw - font.width(go), y, DIM, false);
        }
        y += 11;
        if (bonus > 0) {
            for (FormattedCharSequence line : font.split(Component.translatable("gui.mechanical.skills.jewelry", bonus, eff), iw)) {
                g.text(font, line, x, y, GOLD, false);
                y += 10;
            }
        }
        HideUi.seam(g, px + 3, y + 1, paneW - 6);
        y += 7;
        if (!Skills.perks(s).isEmpty()) g.text(font, Component.translatable("gui.mechanical.skills.perks"), x, y, LABEL, false);
        y += 13;

        for (Skills.Perk perk : Skills.perks(s)) {
            boolean on = eff >= perk.unlockLevel();
            double value = perk.valueAt(on ? eff : perk.unlockLevel());
            Component text = Component.translatable(perk.langKey(), Component.literal(percent(value)).withColor(on ? GOLD : LOCKED));
            if (on) g.blitSprite(RenderPipelines.GUI_TEXTURED, CHECK, x, y, 9, 9);
            else g.blitSprite(RenderPipelines.GUI_TEXTURED, LOCK, x, y - 1, 9, 11);
            List<FormattedCharSequence> lines = font.split(text, iw - 13);
            for (FormattedCharSequence line : lines) {
                g.text(font, line, x + 13, y, on ? TEXT : LOCKED, on);
                y += 10;
            }
            int next = on ? perk.nextLevel(eff) : 0;
            if (!on || next > 0) {
                Component note = on ? Component.translatable("gui.mechanical.skills.next", percent(perk.valueAt(next)), next)
                        : Component.translatable("gui.mechanical.skills.unlocks", perk.unlockLevel());
                g.text(font, note, x + 13, y, DIM, false);
                y += 10;
            }
            y += paneW < 140 ? 2 : 5; // a narrow pane wraps more: closer together
        }

        if (s == Skill.MAGIC) for (int unlock : MAGIC_UNLOCKS) {
            boolean on = level >= unlock;
            String n = String.valueOf(unlock);
            g.text(font, n, x + 11 - font.width(n), y, on ? GOLD : LOCKED, on);
            for (FormattedCharSequence line : font.split(Component.translatable("gui.mechanical.skills.magic." + unlock), iw - 16)) {
                g.text(font, line, x + 16, y, on ? TEXT : LOCKED, on);
                y += 10;
            }
        }

        // how the skill is trained, at the foot of the pane when there is room
        List<FormattedCharSequence> how = font.split(Component.translatable("gui.mechanical.skills.how." + s.key()), iw);
        int hy = py + ph - 6 - how.size() * 10 + 1;
        if (hy - 7 > y) {
            HideUi.seam(g, px + 3, hy - 6, paneW - 6);
            for (FormattedCharSequence line : how) {
                g.text(font, line, x, hy, DIM, false);
                hy += 10;
            }
        }
    }

    /** How far through its current level {@code xp} is, 0-1 (1 at the top level). */
    static double progress(int xp) {
        int level = Skills.level(xp);
        if (level >= Skills.MAX_LEVEL) return 1;
        int from = Skills.xpForLevel(level);
        return (xp - from) / (double) (Skills.xpForLevel(level + 1) - from);
    }

    private static void bar(GuiGraphicsExtractor g, int x, int y, int w, int h, double part, int colour) {
        g.fill(x - 1, y - 1, x + w + 1, y + h + 1, EDGE_DARK);
        g.fill(x, y, x + w, y + h, DARK);
        int fill = (int) Math.ceil(w * part);
        g.fill(x, y, x + fill, y + h, colour);
        if (fill > 0 && h > 2) g.fill(x, y, x + fill, y + 1, 0x50FFFFFF);
    }

    /** A chance or bonus fraction as a percent, with one decimal when it has one: 0.052 is "5.2%", 0.25 is "25%". */
    static String percent(double v) {
        long tenths = Math.round(v * 1000);
        return (tenths % 10 == 0 ? String.valueOf(tenths / 10) : tenths / 10 + "." + tenths % 10) + "%";
    }

    private static String num(int n) {
        return String.format(Locale.ROOT, "%,d", n);
    }

    /** One line of {@code text} no wider than {@code w}, cut with an ellipsis. */
    private FormattedCharSequence cut(Component text, int w) {
        if (font.width(text) <= w) return text.getVisualOrderText();
        return net.minecraft.locale.Language.getInstance().getVisualOrder(
                FormattedText.composite(font.substrByWidth(text, w - font.width("...")), FormattedText.of("...")));
    }
}
