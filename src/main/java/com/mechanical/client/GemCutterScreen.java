package com.mechanical.client;

import static com.mechanical.client.ui.HideUi.DIM;
import static com.mechanical.client.ui.HideUi.GOLD;
import static com.mechanical.client.ui.HideUi.LABEL;
import static com.mechanical.client.ui.HideUi.NAME;
import static com.mechanical.client.ui.HideUi.SLOT_FILL;
import static com.mechanical.client.ui.HideUi.TEXT;
import static com.mechanical.magic.GemCutterMenu.*;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.client.ui.HideUi;
import com.mechanical.magic.GemCutterMenu;
import com.mechanical.magic.GemCutting;
import com.mechanical.magic.Runes;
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

/**
 * The Gem Cutter's benches in the hide theme (as the staff bench): gem, dust and rune pockets in a row, the result below with a
 * box beside it that shows the chance before you click, or the MAGIC level a cut still asks for. Slots: GemCutterMenu.
 */
public class GemCutterScreen extends AbstractContainerScreen<GemCutterMenu> {
    private static final int W = 176, H = INVENTORY_Y + 82, BOX_X = 56, BOX_Y = 76, BOX_W = W - BOX_X - 8, BOX_H = 52;
    private static final int BOX_FILL = 0xFF3B2C1E, GHOST = (0xA8 << 24) | (SLOT_FILL & 0xFFFFFF);
    private static final String[] POCKETS = {"gem", "dust", "rune"};

    public GemCutterScreen(GemCutterMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, W, H);
        inventoryLabelX = INVENTORY_X;
        inventoryLabelY = INVENTORY_Y - 11;
    }

    private static ItemStack item(String name) {
        return new ItemStack(BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, name)));
    }

    private GemCutting.@Nullable Job job() {
        return menu.getSlot(GEM).hasItem() ? menu.job(Skills.level(minecraft.player, Skill.MAGIC)) : null;
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        HideUi.panel(g, leftPos, topPos, W, H);
        HideUi.seam(g, leftPos + 7, topPos + 20, W - 14);
        int pockets = menu.arcane() ? 3 : 2;
        for (int i = 0; i < pockets; i++) HideUi.slot(g, leftPos + menu.getSlot(i).x - 1, topPos + menu.getSlot(i).y - 1);
        ItemStack[] ghosts = {item("ruby"), new ItemStack(MagicGoods.ARCANE_DUST.get()), new ItemStack(MagicGoods.RUNE_OF_FLAME.get())};
        for (int i = 0; i < pockets; i++) {
            Slot s = menu.getSlot(i);
            if (s.hasItem()) continue;
            g.item(ghosts[i], leftPos + s.x, topPos + s.y);
            g.fill(leftPos + s.x, topPos + s.y, leftPos + s.x + 16, topPos + s.y + 16, GHOST);
        }
        boolean made = menu.getSlot(RESULT).hasItem();
        int gx = leftPos + GEM_X + 8, top = topPos + SLOT_Y + 20, c = made ? GOLD : HideUi.SLOT_LIGHT; // the pockets run into one line, down to the result
        int used = menu.getSlot(RUNE).hasItem() ? RUNE : DUST;
        for (int i = pockets - 1; i >= DUST; i--) { // the rune's first, so the dust's share of the line is drawn over it
            int x = leftPos + menu.getSlot(i).x + 8, line = i <= used ? c : HideUi.SLOT_LIGHT;
            g.fill(gx, top, x + 1, top + 1, line);
            g.fill(x, top - 3, x + 1, top, i == used ? c : HideUi.SLOT_LIGHT);
        }
        g.fill(gx, top, gx + 1, top + 20, c);
        g.fill(gx - 3, top + 17, gx + 4, top + 18, c);
        g.fill(gx - 2, top + 18, gx + 3, top + 19, c);
        g.fill(gx - 1, top + 19, gx + 2, top + 20, c);
        HideUi.pocket(g, leftPos + RESULT_X - 5, topPos + RESULT_Y - 5, 26, 26);
        if (made) g.outline(leftPos + RESULT_X - 6, topPos + RESULT_Y - 6, 28, 28, GOLD);
        box(g);
    }

    private void box(GuiGraphicsExtractor g) {
        int bx = leftPos + BOX_X, by = topPos + BOX_Y;
        HideUi.pocket(g, bx, by, BOX_W, BOX_H);
        g.fill(bx + 2, by + 2, bx + BOX_W - 1, by + BOX_H - 1, BOX_FILL);
        GemCutting.Job job = job();
        int level = Skills.level(minecraft.player, Skill.MAGIC), y = by + 7;
        if (job == null) {
            Component hint = Component.translatable(menu.getSlot(GEM).hasItem() ? menu.getSlot(RUNE).hasItem() ? "gui.mechanical.gem_cutter.no_attune" : menu.getSlot(DUST).hasItem() ? "gui.mechanical.gem_cutter.nothing"
                    : "gui.mechanical.gem_cutter.need_dust" : menu.arcane() ? "gui.mechanical.gem_cutter.hint_arcane" : "gui.mechanical.gem_cutter.hint");
            for (FormattedCharSequence line : font.split(hint, BOX_W - 14)) {
                g.text(font, line, bx + 7, y, DIM, false);
                y += 10;
            }
            return;
        }
        boolean low = level < job.needs();
        boolean attune = job.kind() == GemCutting.Kind.ATTUNE;
        Component head = attune ? Component.translatable("gui.mechanical.gem_cutter.attune", Component.translatable("element.mechanical."
                + Runes.of(menu.getSlot(RUNE).getItem().getItem()).spell().element().key())) : job.kind() == GemCutting.Kind.MAGIC_CUT ? Component.translatable("gui.mechanical.gem_cutter.always")
                : Component.translatable("gui.mechanical.gem_cutter.chance", String.format(Locale.ROOT, "%.0f%%", job.chance()));
        g.text(font, head.copy().withStyle(ChatFormatting.BOLD), bx + 7, y, low ? DIM : NAME, true);
        y += 13;
        Component line = low ? Component.translatable("gui.mechanical.gem_cutter.needs_line", job.needs(), level)
                : Component.translatable(attune ? "gui.mechanical.gem_cutter.attune_click" : job.kind() == GemCutting.Kind.MAGIC_CUT ? "gui.mechanical.gem_cutter.magic_cut" : "gui.mechanical.gem_cutter.click");
        for (FormattedCharSequence part : font.split(line, BOX_W - 14)) {
            g.text(font, part, bx + 7, y, low ? 0xFFE07070 : TEXT, false);
            y += 10;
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
        for (int i = 0; i < (menu.arcane() ? 3 : 2); i++) {
            Slot s = menu.getSlot(i);
            if (!s.hasItem() && menu.getCarried().isEmpty() && isHovering(s.x, s.y, 16, 16, mouseX, mouseY))
                g.setTooltipForNextFrame(font, Component.translatable("gui.mechanical.gem_cutter." + POCKETS[i]), mouseX, mouseY);
        }
    }
}
