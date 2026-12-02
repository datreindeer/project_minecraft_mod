package com.mechanical.client;

import static com.mechanical.GemBench.Menu.CHISEL;
import static com.mechanical.GemBench.Menu.GEM;
import static com.mechanical.GemBench.Menu.RESULT;
import static com.mechanical.GemBench.Menu.RESULT_X;
import static com.mechanical.GemBench.Menu.RESULT_Y;
import static com.mechanical.GemBench.Menu.TOOL;
import static com.mechanical.client.ui.HideUi.BAD;
import static com.mechanical.client.ui.HideUi.DIM;
import static com.mechanical.client.ui.HideUi.GOLD;
import static com.mechanical.client.ui.HideUi.LABEL;
import static com.mechanical.client.ui.HideUi.NAME;
import static com.mechanical.client.ui.HideUi.SLOT_FILL;
import static com.mechanical.client.ui.HideUi.TEXT;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.mechanical.BronzeTools;
import com.mechanical.GemBench;
import com.mechanical.Mechanical;
import com.mechanical.client.ui.HideUi;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.TooltipFlag;
import net.minecraft.world.item.component.Tool;

/**
 * The Gem Bench: three typed pockets (tool, Flawless gem, chisel; a ghost shows what goes in each), the arrow and the result. Below,
 * a box with the tool drawn large (the result once there is one) and the tool's own tooltip lines, the gem's gain in gold at the
 * end of the line it raises; a gain no line shows gets a line of its own, then the gem's effect in gold and what stops the setting. Slot positions are GemBench.Menu's.
 */
public class GemBenchScreen extends AbstractContainerScreen<GemBench.Menu> {
    private static final int W = 240, H = 302, BOX_X = 7, BOX_Y = 54, BOX_W = W - 14, BOX_H = 150;
    /** In the box: the big picture's pocket and the text column beside it (text runs the full width below the picture). */
    private static final int PIC = 52, COL = PIC + 16;
    private static final int GHOST = (0xA8 << 24) | (SLOT_FILL & 0xFFFFFF);

    public GemBenchScreen(GemBench.Menu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, W, H);
        inventoryLabelX = GemBench.Menu.INVENTORY_X;
        inventoryLabelY = GemBench.Menu.INVENTORY_Y - 11;
    }

    private ItemStack in(int slot) {
        return menu.getSlot(slot).getItem();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        HideUi.panel(g, leftPos, topPos, W, H);
        HideUi.seam(g, leftPos + 7, topPos + 20, W - 14);
        for (Slot s : menu.slots) if (s.index != RESULT) HideUi.slot(g, leftPos + s.x - 1, topPos + s.y - 1);
        ItemStack[] ghosts = {new ItemStack(Items.IRON_PICKAXE), new ItemStack(gem("flawless_ruby")), new ItemStack(BronzeTools.BRONZE_CHISEL.get())};
        for (int i = 0; i < 3; i++) {
            Slot s = menu.getSlot(i);
            if (!s.hasItem()) ghost(g, ghosts[i], leftPos + s.x, topPos + s.y);
        }
        boolean made = menu.getSlot(RESULT).hasItem();
        int ax = leftPos + RESULT_X - 34, mid = topPos + RESULT_Y + 8;
        HideUi.arrow(g, ax, mid - 7);
        if (made) g.fill(ax, mid, ax + 12, mid + 1, GOLD);
        HideUi.pocket(g, leftPos + RESULT_X - 5, topPos + RESULT_Y - 5, 26, 26);
        if (made) g.outline(leftPos + RESULT_X - 6, topPos + RESULT_Y - 6, 28, 28, GOLD);
        box(g);
    }

    private static Item gem(String name) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, name));
    }

    private void ghost(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        g.item(stack, x, y);
        g.fill(x, y, x + 16, y + 16, GHOST);
    }

    private void box(GuiGraphicsExtractor g) {
        int bx = leftPos + BOX_X, by = topPos + BOX_Y;
        HideUi.inset(g, bx, by, BOX_W, BOX_H);
        ItemStack tool = in(TOOL), gem = in(GEM), made = in(RESULT);
        if (tool.isEmpty()) {
            wrapped(g, Component.translatable("gui.mechanical.gem_bench.hint"), bx + 10, by + 40, BOX_W - 20, DIM);
            return;
        }
        // the tool drawn three times its size: the finished one (gem showing) once it can be made
        HideUi.pocket(g, bx + 6, by + 6, PIC, PIC);
        g.pose().pushMatrix();
        g.pose().translate(bx + 8, by + 8);
        g.pose().scale(3.0F, 3.0F);
        g.item(made.isEmpty() ? tool : made, 0, 0);
        g.pose().popMatrix();

        // the tool's own tooltip lines (as when hovering it), each gem gain in gold at the end of the line it raises
        List<Component> lines = new ArrayList<>();
        lines.add(tool.getHoverName().copy().withStyle(ChatFormatting.BOLD));
        List<Component> tip = tool.getTooltipLines(Item.TooltipContext.of(minecraft.level, minecraft.player), minecraft.player, TooltipFlag.Default.NORMAL);
        GemBench.Effect effect = GemBench.effectOf(gem);
        List<String[]> gains = new ArrayList<>(); // {what the line says, lower case; the gain}
        if (effect != null) {
            for (GemBench.Stat st : effect.stats()) gains.add(new String[] {st.attribute() == Attributes.BLOCK_BREAK_SPEED
                    ? Component.translatable("gui.mechanical.gem_bench.mining_speed").getString() : Component.translatable(st.attribute().value().getDescriptionId()).getString(), st.plus()});
            if (effect.durability() > 0) gains.add(new String[] {Component.translatable("gui.mechanical.gem_bench.durability").getString(), GemBench.plus(effect.durability(), true)});
        }
        for (Component line : tip.subList(Math.min(1, tip.size()), tip.size())) {
            if (line.getString().isBlank()) continue;
            MutableComponent shown = line.copy();
            String text = line.getString().toLowerCase(Locale.ROOT);
            for (var it = gains.iterator(); it.hasNext(); ) {
                String[] gain = it.next();
                if (!text.contains(gain[0].toLowerCase(Locale.ROOT))) continue;
                shown.append(Component.literal("  " + gain[1]).withColor(GOLD));
                it.remove();
            }
            lines.add(shown);
        }
        for (String[] gain : gains) lines.add(Component.literal(gain[1] + " " + gain[0]).withColor(GOLD)); // gains no line shows
        Component unique = GemBench.uniqueLine(gem);
        if (unique != null) lines.add(unique.copy().withColor(GOLD));
        Component why = GemBench.problem(tool, gem, in(CHISEL));
        if (why != null) lines.add(why.copy().withColor(BAD));

        // beside the picture, then the full width under it; cut at the box's bottom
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

    /** Returns the y under the last line. */
    private int wrapped(GuiGraphicsExtractor g, Component text, int x, int y, int w, int colour) {
        for (FormattedCharSequence line : font.split(text, w)) {
            g.text(font, line, x, y, colour, false);
            y += 10;
        }
        return y;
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
        String[] keys = {"tag.item.mechanical.gem_tools", "tag.item.mechanical.flawless_gems", "tag.item.mechanical.chisels"};
        for (int i = 0; i < 3; i++) {
            Slot s = menu.getSlot(i);
            if (!s.hasItem() && menu.getCarried().isEmpty() && isHovering(s.x, s.y, 16, 16, mouseX, mouseY))
                g.setTooltipForNextFrame(font, Component.translatable(keys[i]), mouseX, mouseY);
        }
    }
}
