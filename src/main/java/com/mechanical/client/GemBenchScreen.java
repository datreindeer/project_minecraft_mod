package com.mechanical.client;

import static com.mechanical.GemBench.Menu.CHISEL;
import static com.mechanical.GemBench.Menu.GEM;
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

import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.mechanical.BronzeTools;
import com.mechanical.GemBench;
import com.mechanical.Jewelry;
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
 * the tool's stats, and in gold what the gem adds to them; a gem bonus that is none of those stats gets a line of its own. Slot
 * positions are GemBench.Menu's.
 */
public class GemBenchScreen extends AbstractContainerScreen<GemBench.Menu> {
    private static final int W = 176, H = 222, BOX_X = 7, BOX_Y = 50, BOX_W = W - 14, BOX_H = 72, VALUE_X = 120, PLUS_X = 126;
    private static final int GHOST = (0xA8 << 24) | (SLOT_FILL & 0xFFFFFF);

    public GemBenchScreen(GemBench.Menu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, W, H);
        inventoryLabelY = GemBench.Menu.INVENTORY_Y - 11;
    }

    private ItemStack in(int slot) {
        return menu.getSlot(slot).getItem();
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        HideUi.panel(g, leftPos, topPos, W, H);
        HideUi.seam(g, leftPos + 7, topPos + 19, W - 14);
        for (Slot s : menu.slots) if (s.index != GemBench.Menu.RESULT) HideUi.slot(g, leftPos + s.x - 1, topPos + s.y - 1);
        ItemStack[] ghosts = {new ItemStack(Items.IRON_PICKAXE), new ItemStack(gem("flawless_ruby")), new ItemStack(BronzeTools.BRONZE_CHISEL.get())};
        for (int i = 0; i < 3; i++) {
            Slot s = menu.getSlot(i);
            if (!s.hasItem()) ghost(g, ghosts[i], leftPos + s.x, topPos + s.y);
        }
        boolean made = menu.getSlot(GemBench.Menu.RESULT).hasItem();
        int ax = leftPos + RESULT_X - 34, mid = topPos + RESULT_Y + 8;
        HideUi.arrow(g, ax, mid - 7);
        if (made) g.fill(ax, mid, ax + 12, mid + 1, GOLD);
        HideUi.pocket(g, leftPos + RESULT_X - 5, topPos + RESULT_Y - 5, 26, 26);
        if (made) g.outline(leftPos + RESULT_X - 6, topPos + RESULT_Y - 6, 28, 28, GOLD);
        stats(g);
    }

    private static Item gem(String name) {
        return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, name));
    }

    private void ghost(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        g.item(stack, x, y);
        g.fill(x, y, x + 16, y + 16, GHOST);
    }

    /** The box: the tool's name and stats, the gem's gain in gold beside the stat it raises, then what stops the setting. */
    private void stats(GuiGraphicsExtractor g) {
        int bx = leftPos + BOX_X, by = topPos + BOX_Y;
        HideUi.inset(g, bx, by, BOX_W, BOX_H);
        int x = bx + 6, y = by + 6;
        ItemStack tool = in(TOOL), gem = in(GEM);
        if (tool.isEmpty()) {
            wrapped(g, Component.translatable("gui.mechanical.gem_bench.hint"), x, y + 2, BOX_W - 12, DIM);
            return;
        }
        g.text(font, tool.getHoverName().copy().withStyle(ChatFormatting.BOLD), x, y, NAME, true);
        y += 12;
        Jewelry.Bonus bonus = GemBench.bonusFor(tool, gem);
        Holder<Attribute> raised = bonus == null ? null : bonus.attribute();
        boolean shown = false;
        if (GemBench.hasAttack(tool)) {
            line(g, y, Component.translatable(Attributes.ATTACK_DAMAGE.value().getDescriptionId()), num(base(tool, Attributes.ATTACK_DAMAGE) + 1),
                    raised == Attributes.ATTACK_DAMAGE ? bonus : null);
            y += 10;
            line(g, y, Component.translatable(Attributes.ATTACK_SPEED.value().getDescriptionId()), num(base(tool, Attributes.ATTACK_SPEED) + 4),
                    raised == Attributes.ATTACK_SPEED ? bonus : null);
            y += 10;
            shown |= raised == Attributes.ATTACK_DAMAGE || raised == Attributes.ATTACK_SPEED;
        }
        Tool miner = tool.get(DataComponents.TOOL);
        if (miner != null) {
            float speed = miner.rules().stream().map(r -> r.speed().orElse(miner.defaultMiningSpeed())).max(Float::compare).orElse(miner.defaultMiningSpeed());
            boolean mines = raised == Attributes.MINING_EFFICIENCY || raised == Attributes.BLOCK_BREAK_SPEED;
            line(g, y, Component.translatable("gui.mechanical.gem_bench.mining_speed"), num(speed), mines ? bonus : null);
            y += 10;
            shown |= mines;
        }
        if (tool.isDamageableItem()) {
            line(g, y, Component.translatable("gui.mechanical.gem_bench.durability"), (tool.getMaxDamage() - tool.getDamageValue()) + " / " + tool.getMaxDamage(), null);
            y += 10;
        }
        if (bonus != null && !shown) { // a gain that is none of the stats above: its own line
            line(g, y, Component.translatable(raised.value().getDescriptionId()), "", bonus);
            y += 10;
        }
        Component why = GemBench.problem(tool, gem, in(CHISEL));
        if (why != null) wrapped(g, why, x, y + 2, BOX_W - 12, BAD);
    }

    private void line(GuiGraphicsExtractor g, int y, Component label, String value, Jewelry.@Nullable Bonus bonus) {
        int x = leftPos + BOX_X + 6;
        g.text(font, label, x, y, TEXT, false);
        g.text(font, value, leftPos + BOX_X + VALUE_X - font.width(value), y, TEXT, false);
        if (bonus != null) g.text(font, GemBench.plus(bonus), leftPos + BOX_X + PLUS_X, y, GOLD, true);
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

    private void wrapped(GuiGraphicsExtractor g, Component text, int x, int y, int w, int colour) {
        for (FormattedCharSequence line : font.split(text, w)) {
            g.text(font, line, x, y, colour, false);
            y += 10;
        }
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(font, title.copy().withStyle(ChatFormatting.BOLD), 8, 7, NAME, true);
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
