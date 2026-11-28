package com.mechanical.client;

import static com.mechanical.client.ui.HideUi.BAD;
import static com.mechanical.client.ui.HideUi.DIM;
import static com.mechanical.client.ui.HideUi.GOLD;
import static com.mechanical.client.ui.HideUi.GOOD;
import static com.mechanical.client.ui.HideUi.LABEL;
import static com.mechanical.client.ui.HideUi.NAME;
import static com.mechanical.client.ui.HideUi.SLOT_FILL;
import static com.mechanical.client.ui.HideUi.TEXT;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

import com.mechanical.ArrowParts;
import com.mechanical.Bronze;
import com.mechanical.FletchingMenu;
import com.mechanical.FletchingRecipes;
import com.mechanical.Ironworking;
import com.mechanical.Mechanical;
import com.mechanical.RecipeStationMenu;
import com.mechanical.Smithing;
import com.mechanical.StationRecipe;
import com.mechanical.client.ui.HideUi;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;
import com.mechanical.wildlife.forestbirds.ForestBirdsFauna;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * The fletching table, an arrow builder: three lines (tip, shaft, vanes), each its pocket and the buttons that fill it, over
 * the flight curve of what they make; to the right the result, its numbers and what the pockets need. Every number and the
 * curve compare against the same tip on a Stick and a Feather (the white mark). Slot positions are FletchingMenu's.
 */
public class FletchingScreen extends StationScreen<FletchingMenu> {
    private static final int W = 392, H = 240;
    private static final int LABEL_X = 31, OPTION_X = 66, ICON = 18, STEP = 19, PER_ROW = 8, ROW_STEP = 18;
    /** Tip, shaft, vanes: where each line's buttons start (shafts and vanes wrap onto a second row) and where its pocket lies. */
    private static final int[] LINE_Y = {23, 42, 79}, SLOT_Y = {23, 51, 88};
    private static final int CHART_X = 7, CHART_Y = 119, CHART_W = 211, CHART_H = 24, RANGE = 50;
    /** Blocks of drop the chart's height shows. */
    private static final double CHART_DROP = 14; // the heaviest bolt stays inside
    private static final int CARD_X = 227, CARD_Y = 25, CARD_W = 158, CARD_H = 208, OUT_X = 293, OUT_Y = 26;
    private static final int GHOST = (0xA8 << 24) | (SLOT_FILL & 0xFFFFFF);
    /** The faint curve of the plain arrow. */
    private static final int PLAIN = 0x80FFF4DC;

    public FletchingScreen(FletchingMenu menu, Inventory inventory, Component title) {
        super(menu, inventory, title, W, H);
    }

    @Override
    protected void init() {
        super.init(); // grows with the window like the other stations, and moves the inventory down
        removeWidget(search); // everything is on show: nothing to search
        search = null;
        inventoryLabelY += H - 226; // taller than the other stations
    }

    // ------------------------------------------------------------------ what is being built

    /** The tip row shown: the clicked one, or the one whose tip was laid in the first pocket by hand. */
    private int row() {
        int row = menu.chosenRow();
        ItemStack tip = menu.getSlot(0).getItem();
        if (!tip.isEmpty() && !holds(row, tip)) {
            for (int i = 0; i < menu.recipes().size(); i++) if (holds(i, tip)) return i;
        }
        return row;
    }

    /** Whether this row takes the tip in the first pocket, however few of it lie there. */
    private boolean holds(int row, ItemStack tip) {
        return menu.recipes().get(row).parts().get(0).matches(tip.copyWithCount(64));
    }

    private Item shaft() {
        Item placed = menu.getSlot(1).getItem().getItem();
        return ArrowParts.isShaft(placed) ? placed : menu.chosenShaft();
    }

    private Item fletching() {
        Item placed = menu.getSlot(2).getItem().getItem();
        return ArrowParts.isFletching(placed) ? placed : menu.chosenFletching();
    }

    private StationRecipe recipe(int row, Item shaft, Item fletching) {
        StationRecipe r = menu.recipes().get(row);
        return FletchingRecipes.dynamic(r) ? FletchingRecipes.variant(r, shaft, fletching) : r;
    }

    /** The arrow a recipe makes, with its parts on it. */
    private ItemStack made(StationRecipe r, Item shaft, Item fletching) {
        ItemStack arrow = r.assemble();
        if (FletchingRecipes.dynamic(r)) return ArrowParts.apply(arrow, shaft, fletching);
        ItemStack coated = menu.getSlot(1).getItem(); // the Fire Arrow keeps the coated arrow's parts
        if (!ArrowParts.isArrow(coated)) return arrow;
        ArrowParts.Build build = ArrowParts.build(coated);
        return ArrowParts.apply(arrow, build.shaft(), build.fletching());
    }

    /** The same tip on a Stick and a Feather: what the colours, marks and the faint curve compare against. */
    private static ArrowParts.Stats plain(ItemStack arrow) {
        boolean flint = arrow.is(ForestBirdsFauna.EAGLE_FLETCHED_ARROW.get()) || arrow.is(ForestBirdsFauna.SILENT_ARROW.get());
        return ArrowParts.stats(new ItemStack(flint ? Items.ARROW : arrow.getItem()));
    }

    /** How many of part {@code i} are at hand: in the inventory plus what already lies in its pocket. */
    private int atHand(StationRecipe.Part part, int i) {
        Inventory inventory = minecraft.player.getInventory();
        ItemStack placed = menu.getSlot(i).getItem();
        return inventory.countItem(part.pick(inventory)) + (part.matches(placed.copyWithCount(64)) ? placed.getCount() : 0);
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        HideUi.panel(g, leftPos, topPos, W, H + grow);
        HideUi.seam(g, leftPos + 7, topPos + 20, W - 14);
        HideUi.seam(g, leftPos + 7, topPos + 144 + grow, CHART_W);
        for (int k = 0; k < H + grow - 30; k += 6) { // a stitched line down between the bench and the card
            g.fill(leftPos + 222, topPos + 25 + k, leftPos + 223, topPos + 25 + Math.min(H + grow - 30, k + 3), HideUi.STITCH);
            g.fill(leftPos + 223, topPos + 25 + k, leftPos + 224, topPos + 25 + Math.min(H + grow - 30, k + 3), HideUi.DARK);
        }
        for (Slot s : menu.slots) if (s.index > 3) HideUi.slot(g, leftPos + s.x - 1, topPos + s.y - 1);
        int row = row();
        StationRecipe r = recipe(row, shaft(), fletching());
        ItemStack arrow = made(r, shaft(), fletching());
        for (int line = 0; line < 3; line++) line(g, r, row, line, mouseX, mouseY);
        ArrowParts.Stats stats = ArrowParts.stats(arrow), plain = plain(arrow);
        chart(g, stats, plain);
        card(g, r, arrow, stats, plain);
    }

    private int optionX(int i) {
        return leftPos + OPTION_X + i % PER_ROW * STEP;
    }

    private int optionY(int line, int i) {
        return topPos + LINE_Y[line] + i / PER_ROW * ROW_STEP;
    }

    /** A tip button shows what the head is made of, not the whole arrow: flint, claw, the metal's ingot. */
    private ItemStack material(int row) {
        StationRecipe r = menu.recipes().get(row);
        Item result = r.result().get();
        if (result == Items.ARROW) return new ItemStack(Items.FLINT);
        if (result == Bronze.BRONZE_ARROW.get() || result == Smithing.BRONZE_BOLT.get()) return new ItemStack(Bronze.BRONZE_INGOT.get());
        if (result == Smithing.IRON_BOLT.get()) return new ItemStack(Ironworking.WROUGHT_IRON_INGOT.get());
        if (result == Smithing.STEEL_BOLT.get()) return new ItemStack(Smithing.STEEL_INGOT.get());
        return new ItemStack(r.parts().get(0).item().get());
    }

    /** The shafts or fletchings line 1 and 2 offer; null when the recipe's own part is the only one. */
    private static List<Item> items(StationRecipe r, int line) {
        return !FletchingRecipes.dynamic(r) ? null : line == 1 ? ArrowParts.shafts() : ArrowParts.fletchings();
    }

    private void line(GuiGraphicsExtractor g, StationRecipe r, int row, int line, int mouseX, int mouseY) {
        int y = topPos + SLOT_Y[line];
        HideUi.slot(g, leftPos + 8, y);
        StationRecipe.Part part = r.parts().get(line);
        if (menu.getSlot(line).getItem().isEmpty()) {
            g.item(new ItemStack(part.item().get()), leftPos + 9, y + 1);
            g.fill(leftPos + 9, y + 1, leftPos + 25, y + 17, GHOST);
        }
        List<Item> options = line == 0 ? null : items(r, line);
        if (line > 0 && options == null) { // the Fire Arrow: tallow on a finished arrow, bound with twine
            g.text(font, cut(new ItemStack(part.item().get()).getHoverName(), CHART_W - LABEL_X), leftPos + LABEL_X, y + 5, TEXT, false);
            return;
        }
        String key = line == 0 ? "tip" : line == 1 ? "shaft" : "fletching";
        g.text(font, Component.translatableWithFallback("gui.mechanical.fletching." + key, line == 0 ? "Tip" : line == 1 ? "Shaft" : "Vanes"),
                leftPos + LABEL_X, y + 5, LABEL, false);
        int count = line == 0 ? menu.recipes().size() : options.size();
        for (int i = 0; i < count; i++) {
            int x = optionX(i), oy = optionY(line, i);
            boolean chosen = line == 0 ? i == row : options.get(i) == (line == 1 ? shaft() : fletching());
            boolean hover = mouseX >= x && mouseX < x + ICON && mouseY >= oy && mouseY < oy + ICON;
            HideUi.row(g, x, oy, ICON, ICON, chosen || hover, true);
            g.item(line == 0 ? material(i) : new ItemStack(options.get(i)), x + 1, oy + 1);
            boolean have;
            if (line == 0) {
                StationRecipe.Part tip = menu.recipes().get(i).parts().get(0);
                have = atHand(tip, 0) >= tip.count();
            } else {
                have = minecraft.player.getInventory().countItem(options.get(i)) > 0 || menu.getSlot(line).getItem().is(options.get(i));
            }
            if (!have) g.fill(x + 1, oy + 1, x + 17, oy + 17, 0xA0160F09);
            if (chosen) g.outline(x, oy, ICON, ICON, GOLD);
        }
    }

    /** A level shot over {@link #RANGE} blocks: how far this arrow has sunk (gold) against the plain one (faint). */
    private void chart(GuiGraphicsExtractor g, ArrowParts.Stats stats, ArrowParts.Stats plain) {
        int x = leftPos + CHART_X, y = topPos + CHART_Y;
        HideUi.inset(g, x, y, CHART_W, CHART_H + grow);
        int left = x + 4, width = CHART_W - 50, top = y + 5, height = CHART_H + grow - 10;
        for (int m = 10; m <= RANGE; m += 10) { // a tick every ten blocks
            int tx = left + width * m / RANGE;
            g.fill(tx, top, tx + 1, top + 3, HideUi.EDGE);
        }
        for (int k = 0; k < width; k += 5) g.fill(left + k, top, left + k + 2, top + 1, HideUi.STITCH); // the line of sight
        curve(g, plain, left, top, width, height, PLAIN);
        curve(g, stats, left, top, width, height, GOLD);
        Component end = Component.literal("-" + one(stats.drop(RANGE)) + " m");
        g.text(font, end, x + CHART_W - 4 - font.width(end), y + CHART_H + grow - 12, TEXT, false);
        Component span = Component.literal(RANGE + " m");
        g.text(font, span, x + CHART_W - 4 - font.width(span), y + 4, DIM, false);
        g.text(font, Component.translatableWithFallback("gui.mechanical.fletching.flight", "Flight"), left, y + CHART_H + grow - 11, DIM, false);
    }

    private static void curve(GuiGraphicsExtractor g, ArrowParts.Stats stats, int left, int top, int width, int height, int colour) {
        int last = top;
        for (int k = 0; k <= width; k++) {
            int py = top + (int) Math.round(Math.min(1, stats.drop((double) RANGE * k / width) / CHART_DROP) * height);
            g.fill(left + k, Math.min(last, py), left + k + 1, Math.max(last, py) + 1, colour);
            last = py;
        }
    }

    /** The card: result pocket, name, the four numbers, what the arrow does, and what the pockets need. */
    private void card(GuiGraphicsExtractor g, StationRecipe r, ItemStack arrow, ArrowParts.Stats s, ArrowParts.Stats base) {
        int x = leftPos + CARD_X, y = topPos + CARD_Y, w = CARD_W;
        HideUi.inset(g, x, y, w, CARD_H + grow);
        HideUi.pocket(g, leftPos + OUT_X, topPos + OUT_Y, 26, 26);
        ItemStack out = menu.getSlot(3).getItem();
        if (out.isEmpty()) {
            g.item(arrow, leftPos + OUT_X + 5, topPos + OUT_Y + 5);
            g.fill(leftPos + OUT_X + 5, topPos + OUT_Y + 5, leftPos + OUT_X + 21, topPos + OUT_Y + 21, GHOST);
        } else {
            g.outline(leftPos + OUT_X - 1, topPos + OUT_Y - 1, 28, 28, GOLD);
        }
        FormattedCharSequence name = cut(Component.literal(r.count() > 1 ? r.count() + "× " : "").append(arrow.getHoverName()).withStyle(ChatFormatting.BOLD), w - 8);
        g.text(font, name, x + (w - font.width(name)) / 2, y + 31, NAME, true);
        HideUi.seam(g, x + 3, y + 43, w - 6);
        int line = y + 49, step = 12 + Math.min(8, grow / 12);
        bar(g, line, "Damage", s.hit(), base.hit(), 18, one(s.hit()), true);
        bar(g, line + step, "Speed", s.speed(), base.speed(), 1.2, Math.round(s.speed() * 100) + "%", true);
        bar(g, line + step * 2, "Drop 30m", s.drop(30), base.drop(30), 5, one(s.drop(30)) + " m", false);
        bar(g, line + step * 3, "Breaks", s.breaks(), base.breaks(), 1, Math.round(s.breaks() * 100) + "%", false);
        int ey = line + step * 4 + 1;
        for (String effect : effects(arrow, s)) {
            g.text(font, effect, x + 6, ey, GOLD, false);
            ey += 10;
        }
        HideUi.seam(g, x + 3, y + CARD_H + grow - 56, w - 6);
        int ny = y + CARD_H + grow - 51;
        for (int i = 0; i < r.parts().size(); i++) {
            StationRecipe.Part part = r.parts().get(i);
            int have = atHand(part, i);
            Component amount = Component.literal(have + "/" + part.count());
            g.item(new ItemStack(part.item().get()), x + 5, ny);
            g.text(font, cut(new ItemStack(part.item().get()).getHoverName(), w - 34 - font.width(amount)), x + 24, ny + 4, TEXT, false);
            g.text(font, amount, x + w - 6 - font.width(amount), ny + 4, have >= part.count() ? GOOD : BAD, false);
            ny += 16;
        }
    }

    private static List<String> effects(ItemStack arrow, ArrowParts.Stats s) {
        List<String> out = new ArrayList<>();
        if (arrow.is(Mechanical.FIRE_ARROW.get())) out.add("Sets the target on fire");
        if (arrow.is(Mechanical.BARBED_ARROW.get())) out.add("Bleeds twice as hard");
        if (s.silent()) out.add("Lands without a sound");
        if (arrow.is(Smithing.BOLTS)) {
            out.add("Ignores " + Math.round(Smithing.boltPierce(arrow) * 100) + "% armor");
            out.add(arrow.is(Smithing.STEEL_BOLT.get()) ? "Steel Crossbow only" : "Crossbow only");
        }
        return out;
    }

    private void bar(GuiGraphicsExtractor g, int y, String label, double value, double base, double max, String text, boolean moreIsBetter) {
        int x = leftPos + CARD_X + 6, bx = x + 51, bw = 62;
        int colour = Math.abs(value - base) < 0.005 ? TEXT : value > base == moreIsBetter ? GOOD : BAD;
        g.text(font, label, x, y, LABEL, false);
        g.fill(bx, y + 1, bx + bw, y + 7, HideUi.DARK);
        g.fill(bx, y + 1, bx + (int) Math.round(bw * Math.clamp(value / max, 0, 1)), y + 7, colour == TEXT ? HideUi.EDGE : colour);
        int mark = bx + (int) Math.round(bw * Math.clamp(base / max, 0, 1));
        g.fill(mark, y, mark + 1, y + 8, NAME);
        g.text(font, text, leftPos + CARD_X + CARD_W - 6 - font.width(text), y, colour, false);
    }

    private static String one(double v) {
        return String.format(Locale.ROOT, "%.1f", v);
    }

    /** One line of {@code text} no wider than {@code w}, cut with an ellipsis. */
    private FormattedCharSequence cut(Component text, int w) {
        if (font.width(text) <= w) return text.getVisualOrderText();
        return Language.getInstance().getVisualOrder(FormattedText.composite(font.substrByWidth(text, w - font.width("...")), FormattedText.of("...")));
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(font, title.copy().withStyle(ChatFormatting.BOLD), 8, 8, NAME, true);
        String level = String.valueOf(Skills.level(minecraft.player, Skill.FLETCHING));
        int x = W - 8 - font.width(level);
        g.text(font, level, x, 8, NAME, true);
        Component label = Component.translatable(Skill.FLETCHING.langKey());
        g.text(font, label, x - 4 - font.width(label), 8, DIM, false);
        g.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL, false);
    }

    // ------------------------------------------------------------------ input

    /** The button under the mouse as {line, index}, or null. */
    private int[] optionAt(double mx, double my) {
        StationRecipe r = recipe(row(), shaft(), fletching());
        for (int line = 0; line < 3; line++) {
            if (line > 0 && items(r, line) == null) continue;
            int count = line == 0 ? menu.recipes().size() : items(r, line).size();
            for (int i = 0; i < count; i++) {
                int x = optionX(i), y = optionY(line, i);
                if (mx >= x && mx < x + ICON && my >= y && my < y + ICON) return new int[] {line, i};
            }
        }
        return null;
    }

    private void press(int id) {
        minecraft.gameMode.handleInventoryButtonClick(menu.containerId, id);
    }

    /** A click lays one set of parts in; shift-click as many as there are. */
    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        int[] at = event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT ? optionAt(event.x(), event.y()) : null;
        if (at == null) return super.mouseClicked(event, doubleClick);
        int row = at[0] == 0 ? at[1] : row();
        // the menu refills its own row: tell it first when the tip was laid in by hand
        if (at[0] > 0 && row != menu.chosenRow()) press(row);
        if (at[0] == 0) press(row + (event.hasShiftDown() ? RecipeStationMenu.FILL_ALL : 0));
        else {
            press((at[0] == 1 ? FletchingMenu.PICK_SHAFT : FletchingMenu.PICK_FLETCHING) + at[1]);
            if (event.hasShiftDown()) press(row + RecipeStationMenu.FILL_ALL);
        }
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
        return true;
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        super.extractTooltip(g, mouseX, mouseY);
        int[] at = optionAt(mouseX, mouseY);
        if (at == null) return;
        StationRecipe now = recipe(row(), shaft(), fletching());
        Item shaft = at[0] == 1 ? ArrowParts.shafts().get(at[1]) : shaft();
        Item fletching = at[0] == 2 ? ArrowParts.fletchings().get(at[1]) : fletching();
        StationRecipe with = recipe(at[0] == 0 ? at[1] : row(), shaft, fletching);
        ItemStack arrow = made(with, shaft, fletching);
        ArrowParts.Stats a = ArrowParts.stats(made(now, shaft(), fletching())), b = ArrowParts.stats(arrow);
        List<Component> lines = new ArrayList<>();
        lines.add(at[0] == 0 ? arrow.getHoverName() : new ItemStack(at[0] == 1 ? shaft : fletching).getHoverName());
        StationRecipe.Part part = with.parts().get(at[0]);
        int have = at[0] == 0 ? atHand(part, 0) : minecraft.player.getInventory().countItem(at[0] == 1 ? shaft : fletching);
        Component needed = at[0] == 0 ? Component.literal(part.count() + "× ").append(new ItemStack(part.item().get()).getHoverName()).append(", carried " + have)
                : Component.literal("Carried: " + have);
        lines.add(needed.copy().withStyle(ChatFormatting.GRAY));
        change(lines, "Damage", b.hit() - a.hit(), true, "");
        change(lines, "Speed", (b.speed() - a.speed()) * 100, true, "%");
        change(lines, "Drop at 30 m", b.drop(30) - a.drop(30), false, " m");
        change(lines, "Break chance", (b.breaks() - a.breaks()) * 100, false, "%");
        if (at[0] > 0 && with.count() != now.count()) change(lines, "Arrows per craft", with.count() - now.count(), true, "");
        for (String effect : effects(arrow, b)) lines.add(Component.literal(effect).withStyle(ChatFormatting.GOLD));
        g.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
    }

    private static void change(List<Component> lines, String label, double delta, boolean moreIsBetter, String unit) {
        if (Math.abs(delta) < 0.05) return;
        lines.add(Component.literal(label + " " + (delta > 0 ? "+" : "") + one(delta) + unit)
                .withStyle(delta > 0 == moreIsBetter ? ChatFormatting.GREEN : ChatFormatting.RED));
    }
}
