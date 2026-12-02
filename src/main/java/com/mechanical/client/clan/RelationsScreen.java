package com.mechanical.client.clan;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mechanical.clan.ClanNetwork.Relation;
import com.mechanical.client.ui.HideUi;
import com.mechanical.people.Tribe;
import com.mechanical.village.Towns;

import net.minecraft.client.KeyMapping;
import net.minecraft.client.gui.Font;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.network.chat.Component;

/**
 * Relations (J): your standing (your player tribe's, A4) with every NPC people you have dealt with, i.e. every standing
 * that moved off its default: the factions (Children of the Oak, Stone Watchers, Wizard Order, Caplings), the towns and
 * the tribes, each group best first. A row: pennant, name, what they are, a -100..100 bar with the tier marks, the word.
 * The server sends the list with the tribe page's view (ClanClient asks for it and opens this instead).
 */
public class RelationsScreen extends Screen {
    private static final int W = 340, PAD = 10, ROW = 22, HEAD = 14, ROWS = 9, BAR_W = 96, BAR_X = 150, WORD_X = 254;
    private static final int TITLE = HideUi.NAME, TEXT = HideUi.TEXT, DIM = HideUi.DIM, LABEL = HideUi.GOLD;
    private static final String[] GROUPS = {"factions", "towns", "tribes"};

    /** A group header (a String key) or a relation, top to bottom. */
    private final List<Object> lines = new ArrayList<>();
    private int count, scroll, top, panelH, listH;

    public RelationsScreen(List<Relation> relations) {
        super(Component.translatable("gui.mechanical.relations.title"));
        update(relations);
    }

    void update(List<Relation> relations) {
        lines.clear();
        count = relations.size();
        for (int g = 0; g < GROUPS.length; g++) {
            int group = g;
            List<Relation> in = relations.stream().filter(r -> group(r) == group).sorted(Comparator.comparingInt(Relation::rep).reversed()).toList();
            if (in.isEmpty()) continue;
            lines.add(GROUPS[g]);
            lines.addAll(in);
        }
        scroll = Math.clamp(scroll, 0, maxScroll());
    }

    private static boolean faction(Relation r) {
        return r.tribe().equals(Tribe.OAK) || r.tribe().equals(Tribe.WATCHERS) || r.tribe().equals(Tribe.WIZARDS) || r.tribe().equals(Tribe.CAPLINGS);
    }

    private static int group(Relation r) {
        return faction(r) ? 0 : Towns.isTown(r.tribe()) ? 1 : 2;
    }

    private static int height(Object line) {
        return line instanceof String ? HEAD : ROW;
    }

    /** Scroll counts lines; the last screenful ends the list. */
    private int maxScroll() {
        int h = 0;
        for (int i = lines.size() - 1; i >= 0; i--) {
            h += height(lines.get(i));
            if (h > ROWS * ROW) return i + 1;
        }
        return 0;
    }

    @Override
    protected void init() {
        listH = ROWS * ROW;
        panelH = PAD + 14 + 4 + listH + PAD;
        top = (height - panelH) / 2;
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        scroll = Math.clamp(scroll - (int) Math.signum(scrollY), 0, maxScroll());
        return true;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        super.extractBackground(graphics, mouseX, mouseY, a);
        HideUi.panel(graphics, (width - W) / 2, top, W, panelH);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor graphics, int mouseX, int mouseY, float a) {
        int left = (width - W) / 2, x = left + PAD, inner = W - 2 * PAD;
        graphics.text(font, title, x, top + PAD, TITLE);
        if (count > 0) {
            Component known = Component.translatable("gui.mechanical.relations.count", count);
            graphics.text(font, known, x + inner - font.width(known), top + PAD, DIM);
        }
        HideUi.seam(graphics, x, top + PAD + 12, inner);
        int listTop = top + PAD + 18, y = listTop;
        if (lines.isEmpty()) graphics.text(font, Component.translatable("gui.mechanical.relations.none"), x, y + 6, DIM);
        for (int i = scroll; i < lines.size() && y + height(lines.get(i)) <= listTop + listH; i++) {
            Object line = lines.get(i);
            if (line instanceof String group) {
                graphics.text(font, Component.translatable("gui.mechanical.relations.group." + group), x, y + 3, LABEL);
            } else {
                Relation r = (Relation) line;
                row(graphics, r, x, y, inner, mouseX >= x && mouseX < x + inner && mouseY >= y && mouseY < y + ROW - 1);
            }
            y += height(line);
        }
        // a thin scrollbar on the right edge when the list is longer than the panel
        int max = maxScroll();
        if (max > 0) {
            int bx = left + W - 6, thumb = Math.max(12, listH * ROWS / Math.max(ROWS, lines.size())), ty = listTop + (listH - thumb) * scroll / max;
            graphics.fill(bx, listTop, bx + 2, listTop + listH, HideUi.DARK);
            graphics.fill(bx, ty, bx + 2, ty + thumb, HideUi.EDGE);
        }
        super.extractRenderState(graphics, mouseX, mouseY, a);
        keyHint(graphics, font, ClanClient.OPEN, "gui.mechanical.clan.title", left + W, top + panelH + 3);
    }

    private void row(GuiGraphicsExtractor graphics, Relation r, int x, int y, int w, boolean hover) {
        Tribe tribe = Tribe.of(r.tribe());
        int tier = LandTitle.tier(r.rep()), standing = LandTitle.STANDING[tier];
        HideUi.row(graphics, x - 2, y, w + 4, ROW - 1, hover, true);
        net.minecraft.world.item.ItemStack emblem = emblem(r);
        if (emblem.isEmpty()) TribeTabList.pennant(graphics, x + 5, y + 4, 0xFF000000 | TribeTabList.dye(tribe.baseColour().getId()));
        else graphics.item(emblem, x + 1, y + 2);
        graphics.text(font, font.substrByWidth(r.name(), BAR_X - 26).getString(), x + 20, y + 2, TITLE);
        Component kind = faction(r) ? Component.translatable("gui.mechanical.relations.faction")
                : Component.translatable("tribe.mechanical.temperament." + tribe.temperament.id());
        graphics.text(font, kind, x + 20, y + 12, DIM);
        // the bar: dark well, filled from the middle toward the standing, ticks where the tier changes
        int bx = x + BAR_X, mid = bx + BAR_W / 2, fillTo = mid + Math.round(Math.clamp(r.rep(), Tribe.MIN, Tribe.MAX) * BAR_W / 200.0F);
        graphics.fill(bx - 1, y + 6, bx + BAR_W + 1, y + 14, HideUi.EDGE);
        graphics.fill(bx, y + 7, bx + BAR_W, y + 13, HideUi.DARK);
        graphics.fill(Math.min(mid, fillTo), y + 7, Math.max(mid, fillTo), y + 13, standing);
        for (int t : new int[] {Tribe.HOSTILE, Tribe.FRIENDLY, 70}) {
            int tx = mid + t * BAR_W / 200;
            graphics.fill(tx, y + 12, tx + 1, y + 13, HideUi.EDGE);
        }
        graphics.fill(mid, y + 5, mid + 1, y + 15, TITLE);
        graphics.text(font, Tribe.standing(r.rep()), x + WORD_X, y + 2, standing);
        graphics.text(font, Component.literal((r.rep() > 0 ? "+" : "") + r.rep()), x + WORD_X, y + 12, hover ? TEXT : DIM);
    }

    /** A faction's own sign instead of a tribe pennant; empty for towns and tribes. */
    private static net.minecraft.world.item.ItemStack emblem(Relation r) {
        net.minecraft.world.level.ItemLike item = r.tribe().equals(Tribe.WIZARDS) ? com.mechanical.people.MagicGoods.ARCANE_DUST.get()
                : r.tribe().equals(Tribe.WATCHERS) ? com.mechanical.people.StoneWatchers.WAYSTONE_AMULET.get()
                : r.tribe().equals(Tribe.OAK) ? com.mechanical.people.OakFolk.VERDANT_STAFF.get()
                : r.tribe().equals(Tribe.CAPLINGS) ? com.mechanical.people.Caplings.SPORE_CAP_ITEM.get() : null;
        return item == null ? net.minecraft.world.item.ItemStack.EMPTY : new net.minecraft.world.item.ItemStack(item);
    }

    /** "[J] Relations" under a panel's right edge: the key that opens the other screen. */
    static void keyHint(GuiGraphicsExtractor graphics, Font font, KeyMapping key, String what, int right, int y) {
        Component hint = Component.translatable("gui.mechanical.relations.key_hint", key.getTranslatedKeyMessage(), Component.translatable(what));
        graphics.text(font, hint, right - font.width(hint) - 4, y, DIM);
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }
}
