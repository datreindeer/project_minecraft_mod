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
import net.minecraft.resources.Identifier;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.Tool;

/**
 * The Gem Bench: three typed pockets (tool, Flawless gem, chisel; a ghost shows what goes in each), the arrow and the result. Below,
 * a box with the tool drawn large (the result once there is one) and its stats, the gem's gain in gold beside the stat it raises;
 * a gain that is none of those stats gets a line of its own, then the gem's effect in gold; under them what stops the setting. Slot positions are GemBench.Menu's.
 */
public class GemBenchScreen extends AbstractContainerScreen<GemBench.Menu> {
    private static final int W = 240, H = 258, BOX_X = 7, BOX_Y = 54, BOX_W = W - 14, BOX_H = 106;
    /** In the box: the big picture's pocket, the stats column (label, value right-aligned at VALUE, gain from PLUS). */
    private static final int PIC = 52, COL = PIC + 16, VALUE = COL + 120, PLUS = VALUE + 6;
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

        int x = bx + COL, y = by + 6;
        g.text(font, cut(tool.getHoverName().copy().withStyle(ChatFormatting.BOLD), BOX_W - COL - 6), x, y, NAME, true);
        y += 14;
        GemBench.Effect effect = GemBench.effectOf(gem);
        List<GemBench.Stat> left = effect == null ? new ArrayList<>() : new ArrayList<>(effect.stats()); // stats not yet on a row
        if (GemBench.hasAttack(tool)) {
            y = line(g, y, Component.translatable(Attributes.ATTACK_DAMAGE.value().getDescriptionId()), num(base(tool, Attributes.ATTACK_DAMAGE) + 1), take(left, Attributes.ATTACK_DAMAGE));
            y = line(g, y, Component.translatable(Attributes.ATTACK_SPEED.value().getDescriptionId()), num(base(tool, Attributes.ATTACK_SPEED) + 4), take(left, Attributes.ATTACK_SPEED));
        }
        Tool miner = tool.get(DataComponents.TOOL);
        if (miner != null) {
            float speed = miner.defaultMiningSpeed();
            for (Tool.Rule r : miner.rules()) speed = Math.max(speed, r.speed().orElse(speed));
            y = line(g, y, Component.translatable("gui.mechanical.gem_bench.mining_speed"), num(speed), take(left, Attributes.BLOCK_BREAK_SPEED));
        }
        if (tool.isDamageableItem())
            y = line(g, y, Component.translatable("gui.mechanical.gem_bench.durability"), (tool.getMaxDamage() - tool.getDamageValue()) + "/" + tool.getMaxDamage(),
                    effect != null && effect.durability() > 0 ? GemBench.plus(effect.durability(), true) : null);
        for (GemBench.Stat st : left) y = line(g, y, Component.translatable(st.attribute().value().getDescriptionId()), "", st.plus()); // gains none of the rows above show
        Component unique = GemBench.uniqueLine(gem);
        if (unique != null) y = wrapped(g, unique, x, y + 1, BOX_W - COL - 6, GOLD);
        Component why = GemBench.problem(tool, gem, in(CHISEL));
        if (why != null) wrapped(g, why, bx + 8, Math.max(y, by + PIC + 10) + 2, BOX_W - 16, BAD);
    }

    /** The gain the gem's stats give this attribute ("+1", "+25%"), taken off the list; null when none. */
    private static @Nullable String take(List<GemBench.Stat> stats, Holder<Attribute> attribute) {
        for (GemBench.Stat st : stats) if (st.attribute() == attribute) {
            stats.remove(st);
            return st.plus();
        }
        return null;
    }

    /** One stat row in the column; returns the next row's y. */
    private int line(GuiGraphicsExtractor g, int y, Component label, String value, @Nullable String gain) {
        int x = leftPos + BOX_X + COL;
        g.text(font, cut(label, VALUE - COL - font.width(value) - 6), x, y, TEXT, false);
        g.text(font, value, leftPos + BOX_X + VALUE - font.width(value), y, TEXT, false);
        if (gain != null) g.text(font, gain, leftPos + BOX_X + PLUS, y, GOLD, true);
        return y + 10;
    }

    /** The item's own base modifier of this attribute (vanilla's tooltip adds the player's base to it). */
    private static double base(ItemStack tool, Holder<Attribute> attribute) {
        var id = attribute == Attributes.ATTACK_DAMAGE ? Item.BASE_ATTACK_DAMAGE_ID : Item.BASE_ATTACK_SPEED_ID;
        return tool.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers().stream()
                .filter(e -> e.matches(attribute, id)).mapToDouble(e -> e.modifier().amount()).sum();
    }

    private static String num(double v) {
        return v == Math.rint(v) ? String.valueOf((long) v) : String.format(Locale.ROOT, "%.1f", v);
    }

    /** Returns the y under the last line. */
    private int wrapped(GuiGraphicsExtractor g, Component text, int x, int y, int w, int colour) {
        for (FormattedCharSequence line : font.split(text, w)) {
            g.text(font, line, x, y, colour, false);
            y += 10;
        }
        return y;
    }

    /** One line no wider than {@code w}, cut with an ellipsis. */
    private FormattedCharSequence cut(Component text, int w) {
        if (font.width(text) <= w) return text.getVisualOrderText();
        return net.minecraft.locale.Language.getInstance().getVisualOrder(net.minecraft.network.chat.FormattedText.composite(
                font.substrByWidth(text, w - font.width("...")), net.minecraft.network.chat.FormattedText.of("...")));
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
