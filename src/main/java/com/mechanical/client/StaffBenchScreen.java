package com.mechanical.client;

import static com.mechanical.client.ui.HideUi.DIM;
import static com.mechanical.client.ui.HideUi.GOLD;
import static com.mechanical.client.ui.HideUi.LABEL;
import static com.mechanical.client.ui.HideUi.NAME;
import static com.mechanical.client.ui.HideUi.SLOT_DARK;
import static com.mechanical.client.ui.HideUi.SLOT_FILL;
import static com.mechanical.client.ui.HideUi.SLOT_LIGHT;
import static com.mechanical.client.ui.HideUi.TEXT;
import static com.mechanical.magic.StaffBenchMenu.*;

import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.client.ui.HideUi;
import com.mechanical.magic.Runes;
import com.mechanical.magic.StaffBenchMenu;
import com.mechanical.magic.Staffs;
import com.mechanical.people.MagicGoods;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

/**
 * The staff maker's bench: the four pockets laid out as a staff engraved in the hide (gem and dust in its head, the two logs down
 * its shaft), the arrow and the staff. Beside, a box with the staff's stats for you (your MAGIC level counted, what you can't use yet in grey), as Tool Station's stats box.
 * Below the staff the rune corner: a pocket for a finished staff, one for the rune, and the Scrape button. In a window narrower
 * than {@link #W} the panel and its box shrink, and the second box goes.
 * Slot positions are StaffBenchMenu's.
 */
public class StaffBenchScreen extends AbstractContainerScreen<StaffBenchMenu> {
    private static final int W = 400, H = INVENTORY_Y + 82, BOX_X = 140, BOX_Y = 26, BOX_H = 128,
            LINE = 9, MORE_X = INVENTORY_X + 9 * 18 + 5, MORE_MIN = 120;
    /** The stats box's leather (darker than the panel, lighter than the near-black inset) and the engraved staff's groove. */
    private static final int BOX_FILL = 0xFF3B2C1E, GROOVE = 0xFF2E2216, INLAY = 0xFF8A5CD0, INLAY_LIT = 0xFFD8C0FF, INLAY_DARK = 0xFF4A2A80;
    private static final int GHOST = (0xA8 << 24) | (SLOT_FILL & 0xFFFFFF);
    private static final String[] POCKETS = {"gem", "dust", "log", "log", "staff", "rune"};
    private static final int SCRAPE_X = 12, SCRAPE_Y = RUNE_Y + 21, SCRAPE_W = 60, SCRAPE_H = 16;

    /** The panel's width: {@link #W}, or the whole of a narrower window. */
    private int panelW = W;

    public StaffBenchScreen(StaffBenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, W, H);
        inventoryLabelX = INVENTORY_X;
        inventoryLabelY = INVENTORY_Y - 11;
    }

    @Override
    protected void init() {
        super.init();
        panelW = Math.min(W, width);
        leftPos = (width - panelW) / 2;
    }

    private static ItemStack item(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, name)));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        HideUi.panel(g, leftPos, topPos, panelW, H);
        HideUi.seam(g, leftPos + 7, topPos + 20, panelW - 14);
        staff(g);
        runes(g, mouseX, mouseY);
        for (Slot s : menu.slots) if (s.index != RESULT) HideUi.slot(g, leftPos + s.x - 1, topPos + s.y - 1);
        ItemStack[] ghosts = {item("ruby"), new ItemStack(MagicGoods.ARCANE_DUST.get()), new ItemStack(Mechanical.ROUGH_LOGS.get("oak").get()),
                new ItemStack(Mechanical.ROUGH_LOGS.get("oak").get()), ghostStaff(), item("rune_of_flame")};
        for (int i = 0; i < ghosts.length; i++) {
            Slot s = menu.getSlot(i);
            if (!s.hasItem()) {
                g.item(ghosts[i], leftPos + s.x, topPos + s.y);
                g.fill(leftPos + s.x, topPos + s.y, leftPos + s.x + 16, topPos + s.y + 16, GHOST);
            }
        }
        boolean made = menu.getSlot(RESULT).hasItem();
        int ax = leftPos + RESULT_X - 36, mid = topPos + RESULT_Y + 8;
        HideUi.arrow(g, ax, mid - 7);
        if (made) g.fill(ax, mid, ax + 12, mid + 1, GOLD);
        HideUi.pocket(g, leftPos + RESULT_X - 5, topPos + RESULT_Y - 5, 26, 26);
        if (made) g.outline(leftPos + RESULT_X - 6, topPos + RESULT_Y - 6, 28, 28, GOLD);
        box(g);
    }

    private static ItemStack ghostStaff() {
        var oak = Mechanical.ROUGH_LOGS.get("oak").get();
        return Staffs.make(new com.mechanical.magic.StaffStats.Parts(oak, oak, item("ruby").getItem(), MagicGoods.ARCANE_DUST.get(),
                com.mechanical.magic.StaffStats.NOVICE_BENCH, 1, 0));
    }

    private boolean canScrape() {
        return Runes.on(menu.getSlot(STAFF).getItem()) != null;
    }

    private boolean overScrape(double mouseX, double mouseY) {
        return isHovering(SCRAPE_X, SCRAPE_Y, SCRAPE_W, SCRAPE_H, mouseX, mouseY);
    }

    /** The rune corner's frame: a seam over it, "staff + rune", the button and what to do (or why not). */
    private void runes(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        HideUi.seam(g, leftPos + 8, topPos + RUNE_Y - 17, 69);
        Component title = Component.translatable("gui.mechanical.staff_bench.runes");
        g.text(font, title, leftPos + 42 - font.width(title) / 2, topPos + RUNE_Y - 12, LABEL, false);
        g.text(font, "+", leftPos + 40, topPos + RUNE_Y + 4, LABEL, false);
        boolean scrape = canScrape();
        HideUi.row(g, leftPos + SCRAPE_X, topPos + SCRAPE_Y, SCRAPE_W, SCRAPE_H, scrape && overScrape(mouseX, mouseY), scrape);
        Component label = Component.translatable("gui.mechanical.staff_bench.scrape");
        g.text(font, label, leftPos + SCRAPE_X + (SCRAPE_W - font.width(label)) / 2, topPos + SCRAPE_Y + 4, scrape ? TEXT : DIM, false);
        boolean locked = !Runes.canInscribe(minecraft.player);
        ItemStack staff = menu.getSlot(STAFF).getItem();
        Component hint = locked ? Component.translatable("gui.mechanical.staff_bench.rune_locked", Runes.INSCRIBE_LEVEL)
                : !scrape ? Component.translatable("gui.mechanical.staff_bench.rune_hint")
                : Runes.canSwitch(staff) ? Component.translatable("gui.mechanical.staff_bench.rune_scrape_active")
                : Runes.twoSlots(staff) ? Component.translatable("gui.mechanical.staff_bench.rune_second")
                : menu.arcane() ? Component.translatable("gui.mechanical.staff_bench.rune_core", Runes.CORE_LEVEL)
                : Component.translatable("gui.mechanical.staff_bench.rune_scrape");
        int y = topPos + SCRAPE_Y + SCRAPE_H + 4;
        for (FormattedCharSequence line : font.split(hint, 72)) {
            g.text(font, line, leftPos + 9, y, locked ? HideUi.BAD : DIM, false);
            y += 9;
        }
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT && canScrape() && overScrape(event.x(), event.y())) {
            minecraft.gameMode.handleInventoryButtonClick(menu.containerId, SCRAPE);
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    /** A groove cut into the hide (relative to the panel): dark lip at the top and left, lit lip at the bottom and right. */
    private void groove(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
        int x = leftPos + x0, y = topPos + y0, w = x1 - x0, h = y1 - y0;
        g.fill(x, y, x + w, y + h, GROOVE);
        g.fill(x, y, x + w, y + 1, SLOT_DARK);
        g.fill(x, y, x + 1, y + h, SLOT_DARK);
        g.fill(x, y + h - 1, x + w, y + h, SLOT_LIGHT);
        g.fill(x + w - 1, y + 1, x + w, y + h, SLOT_LIGHT);
    }

    /** The staff the pockets sit in: a clawed head round gem and dust with a violet inlay between them, the shaft down the logs. */
    private void staff(GuiGraphicsExtractor g) {
        int cx = LOG_X + 8; // the staff's middle
        groove(g, cx - 4, TOP_Y + 17, cx + 4, LOG2_Y + 26); // shaft
        groove(g, cx - 2, LOG2_Y + 25, cx + 2, LOG2_Y + 30); // its foot
        groove(g, GEM_X - 7, TOP_Y + 17, DUST_X + 23, TOP_Y + 23); // the head's cup
        groove(g, GEM_X - 7, TOP_Y - 6, GEM_X - 3, TOP_Y + 20); // its claws, curling in at the top
        groove(g, DUST_X + 19, TOP_Y - 6, DUST_X + 23, TOP_Y + 20);
        groove(g, GEM_X - 4, TOP_Y - 6, GEM_X, TOP_Y - 2);
        groove(g, DUST_X + 16, TOP_Y - 6, DUST_X + 20, TOP_Y - 2);
        int ix = leftPos + cx - 3, iy = topPos + TOP_Y + 4; // the inlaid stone, a small lozenge
        g.fill(ix + 2, iy, ix + 4, iy + 8, INLAY);
        g.fill(ix, iy + 2, ix + 6, iy + 6, INLAY);
        g.fill(ix + 2, iy + 1, ix + 3, iy + 3, INLAY_LIT);
        g.fill(ix + 3, iy + 5, ix + 5, iy + 6, INLAY_DARK);
        g.fill(ix + 3, iy + 6, ix + 4, iy + 7, INLAY_DARK);
    }

    private void box(GuiGraphicsExtractor g) {
        int bx = leftPos + BOX_X, by = topPos + BOX_Y, boxW = panelW - BOX_X - 7;
        HideUi.pocket(g, bx, by, boxW, BOX_H);
        g.fill(bx + 2, by + 2, bx + boxW - 1, by + BOX_H - 1, BOX_FILL);
        ItemStack staff = menu.getSlot(menu.getSlot(RESULT).hasItem() ? RESULT : STAFF).getItem();
        if (staff.isEmpty()) {
            int y = by + 10;
            for (FormattedCharSequence line : font.split(Component.translatable(menu.arcane() ? "gui.mechanical.staff_bench.hint_arcane"
                    : "gui.mechanical.staff_bench.hint"), boxW - 20)) {
                g.text(font, line, bx + 10, y, DIM, false);
                y += 10;
            }
            return;
        }
        // the staff itself shows in its pocket, so the box is all words: short lines two in a row, and what does not fit
        // goes on in a second box in the corner right of the inventory
        g.text(font, staff.getHoverName().copy().withStyle(ChatFormatting.BOLD), bx + 8, by + 7, NAME, true);
        int x = bx + 8, y = by + 18, w = boxW - 16, bottom = by + BOX_H - 2, free = 0, moreW = panelW - 7 - MORE_X;
        boolean more = false;
        for (Component line : Staffs.lines(staff, Skills.level(minecraft.player, Skill.MAGIC))) {
            int width = font.width(line), column = more ? free : Math.max(free, w / 2);
            if (free > 0 && column + width <= w) {
                g.text(font, line, x + column, y - LINE, TEXT, false);
                free = 0;
                continue;
            }
            List<FormattedCharSequence> parts = font.split(line, w);
            if (!more && y + parts.size() * LINE > bottom) {
                int top = by + BOX_H + 4;
                if (moreW < MORE_MIN) { // no room for it: the staff's own tooltip has every line
                    for (int i = 0; y + LINE <= bottom; i++, y += LINE) g.text(font, parts.get(i), x, y, TEXT, false);
                    g.text(font, "...", bx + boxW - 12, bottom - LINE, DIM, false);
                    return;
                }
                more = true;
                HideUi.pocket(g, leftPos + MORE_X, top, moreW, topPos + H - 7 - top);
                g.fill(leftPos + MORE_X + 2, top + 2, leftPos + panelW - 8, topPos + H - 8, BOX_FILL);
                x = leftPos + MORE_X + 6;
                y = top + 5;
                w = moreW - 10;
                parts = font.split(line, w);
            }
            for (FormattedCharSequence part : parts) {
                g.text(font, part, x, y, TEXT, false);
                y += LINE;
            }
            free = parts.size() == 1 ? width + 10 : 0;
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(font, title.copy().withStyle(ChatFormatting.BOLD), 8, 8, NAME, true);
        g.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL, false);
    }

    /** An empty pocket names what goes in it. */
    @Override
    protected void extractTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        super.extractTooltip(g, mouseX, mouseY);
        if (overScrape(mouseX, mouseY)) g.setTooltipForNextFrame(font, Component.translatable("gui.mechanical.staff_bench.scrape_tip"), mouseX, mouseY);
        for (int i = 0; i < POCKETS.length; i++) {
            Slot s = menu.getSlot(i);
            if (!s.hasItem() && menu.getCarried().isEmpty() && isHovering(s.x, s.y, 16, 16, mouseX, mouseY))
                g.setTooltipForNextFrame(font, Component.translatable("gui.mechanical.staff_bench." + POCKETS[i] + (i == RUNE && menu.arcane() ? "_arcane" : "")), mouseX, mouseY);
        }
    }

    /** A staff's tooltip: its stats for the player holding it, under its name. */
    @EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
    static final class Tooltip {
        @SubscribeEvent
        static void onTooltip(ItemTooltipEvent event) {
            ItemStack stack = event.getItemStack();
            if (event.getToolTip().isEmpty()) return;
            if (!stack.has(Staffs.STAFF_PARTS.get())) { // a staff ingredient: what it gives to magic
                if (com.mechanical.magic.StaffTooltips.visible(event.getEntity()))
                    event.getToolTip().addAll(1, com.mechanical.magic.StaffTooltips.lines(stack));
                return;
            }
            int level = event.getEntity() == null ? 1 : Skills.level(event.getEntity(), Skill.MAGIC);
            event.getToolTip().addAll(1, Staffs.lines(stack, level));
        }

        private Tooltip() {}
    }
}
