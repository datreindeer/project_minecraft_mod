package com.mechanical.client;

import static com.mechanical.client.ui.HideUi.DIM;
import static com.mechanical.client.ui.HideUi.GOLD;
import static com.mechanical.client.ui.HideUi.LABEL;
import static com.mechanical.client.ui.HideUi.NAME;
import static com.mechanical.client.ui.HideUi.SLOT_FILL;
import static com.mechanical.client.ui.HideUi.TEXT;
import static com.mechanical.magic.StaffBenchMenu.*;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.client.ui.HideUi;
import com.mechanical.magic.StaffBenchMenu;
import com.mechanical.magic.Staffs;
import com.mechanical.people.MagicGoods;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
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
 * The staff maker's bench: gem and dust pockets over two log pockets, joined in a Y, the arrow and the staff. Beside, a box with the
 * staff drawn large and its stats for you (your MAGIC level counted, what you can't use yet in grey), as Tool Station's stats box.
 * Slot positions are StaffBenchMenu's.
 */
public class StaffBenchScreen extends AbstractContainerScreen<StaffBenchMenu> {
    private static final int W = 362, H = INVENTORY_Y + 82, BOX_X = 144, BOX_Y = 26, BOX_W = W - BOX_X - 7, BOX_H = 126, PIC = 52, COL = PIC + 16;
    private static final int GHOST = (0xA8 << 24) | (SLOT_FILL & 0xFFFFFF);
    private static final String[] POCKETS = {"gem", "dust", "log", "log"};

    public StaffBenchScreen(StaffBenchMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, W, H);
        inventoryLabelX = INVENTORY_X;
        inventoryLabelY = INVENTORY_Y - 11;
    }

    private static ItemStack item(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, name)));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        HideUi.panel(g, leftPos, topPos, W, H);
        HideUi.seam(g, leftPos + 7, topPos + 20, W - 14);
        // the Y: gem and dust run down into the logs
        line(g, GEM_X + 12, TOP_Y + 18, LOG_X + 4, LOG1_Y - 2);
        line(g, DUST_X + 4, TOP_Y + 18, LOG_X + 12, LOG1_Y - 2);
        for (Slot s : menu.slots) if (s.index != RESULT) HideUi.slot(g, leftPos + s.x - 1, topPos + s.y - 1);
        ItemStack[] ghosts = {item("ruby"), new ItemStack(MagicGoods.ARCANE_DUST.get()), new ItemStack(Mechanical.ROUGH_LOGS.get("oak").get()),
                new ItemStack(Mechanical.ROUGH_LOGS.get("oak").get())};
        for (int i = 0; i < 4; i++) {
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

    /** A 1 px dotted line between two points (relative to the panel). */
    private void line(GuiGraphicsExtractor g, int x0, int y0, int x1, int y1) {
        int steps = Math.max(Math.abs(x1 - x0), Math.abs(y1 - y0));
        for (int i = 0; i <= steps; i += 2) {
            int x = leftPos + x0 + (x1 - x0) * i / steps, y = topPos + y0 + (y1 - y0) * i / steps;
            g.fill(x, y, x + 1, y + 1, DIM);
        }
    }

    private void box(GuiGraphicsExtractor g) {
        int bx = leftPos + BOX_X, by = topPos + BOX_Y;
        HideUi.inset(g, bx, by, BOX_W, BOX_H);
        ItemStack staff = menu.getSlot(RESULT).getItem();
        if (staff.isEmpty()) {
            int y = by + 10;
            for (FormattedCharSequence line : font.split(Component.translatable(menu.arcane() ? "gui.mechanical.staff_bench.hint_arcane"
                    : "gui.mechanical.staff_bench.hint"), BOX_W - 20)) {
                g.text(font, line, bx + 10, y, DIM, false);
                y += 10;
            }
            return;
        }
        HideUi.pocket(g, bx + 6, by + 6, PIC, PIC);
        g.pose().pushMatrix();
        g.pose().translate(bx + 8, by + 8);
        g.pose().scale(3.0F, 3.0F);
        g.item(staff, 0, 0);
        g.pose().popMatrix();
        List<Component> lines = new ArrayList<>();
        lines.add(staff.getHoverName().copy().withStyle(ChatFormatting.BOLD));
        lines.addAll(Staffs.lines(staff, Skills.level(minecraft.player, Skill.MAGIC)));
        int y = by + 6, bottom = by + BOX_H - 4;
        boolean first = true;
        for (Component line : lines) {
            boolean beside = y < by + PIC + 8;
            int x = beside ? bx + COL : bx + 8, w = beside ? BOX_W - COL - 6 : BOX_W - 16;
            for (FormattedCharSequence part : font.split(line, w)) {
                if (y + 9 > bottom) return;
                g.text(font, part, x, y, first ? NAME : TEXT, first);
                y += 10;
            }
            if (first) y += 4;
            first = false;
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
        for (int i = 0; i < 4; i++) {
            Slot s = menu.getSlot(i);
            if (!s.hasItem() && menu.getCarried().isEmpty() && isHovering(s.x, s.y, 16, 16, mouseX, mouseY))
                g.setTooltipForNextFrame(font, Component.translatable("gui.mechanical.staff_bench." + POCKETS[i]), mouseX, mouseY);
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
                    event.getToolTip().addAll(1, com.mechanical.magic.StaffTooltips.lines(stack.getItem()));
                return;
            }
            int level = event.getEntity() == null ? 1 : Skills.level(event.getEntity(), Skill.MAGIC);
            event.getToolTip().addAll(1, Staffs.lines(stack, level));
        }

        private Tooltip() {}
    }
}
