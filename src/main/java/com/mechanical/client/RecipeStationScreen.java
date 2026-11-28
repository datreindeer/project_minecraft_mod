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

import org.jspecify.annotations.Nullable;

import com.mechanical.ArmorStationMenu;
import com.mechanical.LeatherworkingMenu;
import com.mechanical.MoldBench;
import com.mechanical.RecipeStationMenu;
import com.mechanical.StationRecipe;
import com.mechanical.client.ui.HideUi;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;

import net.minecraft.ChatFormatting;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.FormattedText;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * Screen for a {@link RecipeStationMenu}, laid out like the Tool Station: on the left the unlocked recipes (lit when you
 * carry every part); click one to load its parts. Right: the part pockets with ghosts, the result, and what the recipe
 * needs against what you carry. Slot positions are RecipeStationMenu's.
 */
public class RecipeStationScreen<M extends RecipeStationMenu> extends StationScreen<M> {
    private static final int W = 392, H = 226;
    private static final int LIST_X = 7, LIST_Y = 25, LIST_W = 162, LIST_H = 101, ROW_W = 150, ROW_H = 18, ROWS = 5;
    private static final int PART_X = 178, PART_Y = 26, PART_STEP = 22, OUT_X = 358, OUT_Y = 44;
    private static final int BOX_X = 178, BOX_Y = 94, BOX_W = 206, BOX_H = 125;
    /** The pocket's own colour laid over an item: what's left is a faint ghost. */
    private static final int GHOST = (0xA8 << 24) | (SLOT_FILL & 0xFFFFFF);

    private int startRow, picked = -1;
    private boolean scrolling;

    public RecipeStationScreen(M menu, Inventory inventory, Component title) {
        super(menu, inventory, title, W, H);
    }

    private int rows() {
        return ROWS + grow / ROW_PITCH;
    }

    /** Indices into the menu's recipes that this player has unlocked and the search finds. */
    private List<Integer> unlocked() {
        List<Integer> out = new ArrayList<>();
        for (int i = 0; i < menu.recipes().size(); i++) if (menu.recipes().get(i).isUnlocked(minecraft.player) && found(menu.recipes().get(i).assemble())) out.add(i);
        return out;
    }

    private int maxStartRow() {
        return Math.max(0, unlocked().size() - rows());
    }

    private List<Integer> visible() {
        List<Integer> all = unlocked();
        startRow = Math.min(startRow, maxStartRow());
        return all.subList(startRow, Math.min(all.size(), startRow + rows()));
    }

    private void scrollTo(double mouseY) {
        double t = (mouseY - (topPos + LIST_Y + 8)) / (LIST_H + grow - 16);
        startRow = (int) Math.round(Math.clamp(t, 0.0, 1.0) * maxStartRow());
    }

    private int rowAt(double mx, double my, int count) {
        for (int i = 0; i < count; i++) {
            int x = leftPos + LIST_X + 2, y = topPos + LIST_Y + 3 + i * (ROW_H + 1);
            if (mx >= x && mx < x + ROW_W && my >= y && my < y + ROW_H) return i;
        }
        return -1;
    }

    /** The recipe the pockets are about: the clicked one if it fits what's made, else one that makes the result. */
    private @Nullable StationRecipe active() {
        ItemStack out = menu.getSlot(inputs()).getItem();
        StationRecipe chosen = picked < 0 ? null : menu.recipes().get(picked);
        if (out.isEmpty() || chosen != null && out.is(chosen.result().get())) return chosen;
        return menu.recipes().stream().filter(r -> out.is(r.result().get())).findFirst().orElse(chosen);
    }

    /** Input pockets: the result slot comes right after them, before the 36 inventory slots. */
    private int inputs() {
        return menu.slots.size() - 37;
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float partialTick) {
        super.extractBackground(g, mouseX, mouseY, partialTick);
        HideUi.panel(g, leftPos, topPos, W, H + grow);
        HideUi.seam(g, leftPos + 7, topPos + 20, W - 14);
        HideUi.seam(g, leftPos + 7, topPos + 129 + grow, LIST_W);
        for (int k = 0; k < H + grow - 30; k += 6) { // a stitched line down between the list and the bench
            g.fill(leftPos + 172, topPos + 25 + k, leftPos + 173, topPos + 25 + Math.min(H + grow - 30, k + 3), HideUi.STITCH);
            g.fill(leftPos + 173, topPos + 25 + k, leftPos + 174, topPos + 25 + Math.min(H + grow - 30, k + 3), HideUi.DARK);
        }
        for (Slot s : menu.slots) if (s.index > inputs()) HideUi.slot(g, leftPos + s.x - 1, topPos + s.y - 1);
        recipeWell(g, mouseX, mouseY);
        StationRecipe r = active();
        bench(g, r);
        needs(g, r);
    }

    private void recipeWell(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        HideUi.inset(g, leftPos + LIST_X, topPos + LIST_Y, LIST_W, LIST_H + grow);
        List<Integer> list = visible();
        if (list.isEmpty()) {
            wrapped(g, searching() ? Component.translatableWithFallback("gui.mechanical.station.no_match", "Nothing matches the search.")
                    : Component.translatableWithFallback("gui.mechanical.station.none_known", "No recipes known yet: carry the materials."),
                    leftPos + LIST_X + 6, topPos + LIST_Y + 18, LIST_W - 12, DIM);
            return;
        }
        int hover = rowAt(mouseX, mouseY, list.size());
        for (int i = 0; i < list.size(); i++) {
            StationRecipe r = menu.recipes().get(list.get(i));
            int x = leftPos + LIST_X + 2, y = topPos + LIST_Y + 3 + i * (ROW_H + 1);
            boolean selected = list.get(i) == picked, has = r.hasParts(minecraft.player);
            HideUi.row(g, x, y, ROW_W, ROW_H, selected || i == hover, has || selected);
            g.item(r.assemble(), x + 1, y + 1);
            if (!has) g.fill(x + 1, y + 1, x + 17, y + 17, 0x60160F09);
            Component name = Component.literal(r.count() > 1 ? r.count() + "× " : "").append(label(r));
            g.text(font, cut(name, ROW_W - 22), x + 19, y + 5, selected ? NAME : has ? TEXT : DIM, selected || has);
            if (selected) g.outline(x, y, ROW_W, ROW_H, GOLD);
        }
        int max = maxStartRow();
        if (max > 0) { // the scroll thumb down the right edge
            int x = leftPos + LIST_X + LIST_W - 7, y = topPos + LIST_Y + 3 + (LIST_H + grow - 6 - 15) * startRow / max;
            g.fill(x, topPos + LIST_Y + 3, x + 4, topPos + LIST_Y + LIST_H + grow - 3, HideUi.DARK);
            g.fill(x, y, x + 4, y + 15, HideUi.EDGE);
        }
    }

    private int partY(int i) {
        return topPos + PART_Y + (3 - inputs()) * PART_STEP / 2 + i * PART_STEP;
    }

    private void bench(GuiGraphicsExtractor g, @Nullable StationRecipe r) {
        ItemStack out = menu.getSlot(inputs()).getItem();
        for (int i = 0; i < inputs(); i++) {
            int x = leftPos + PART_X, y = partY(i);
            HideUi.slot(g, x, y);
            if (r == null || i >= r.parts().size()) continue;
            StationRecipe.Part part = r.parts().get(i);
            ItemStack placed = menu.getSlot(i).getItem();
            if (placed.isEmpty()) ghost(g, new ItemStack(part.item().get()), x + 1, y + 1);
            int width = leftPos + OUT_X - 34 - (x + 22);
            g.text(font, cut(name(part), width), x + 22, y + 1, LABEL, false);
            Component amount = part.tool() ? Component.translatableWithFallback("gui.mechanical.station.tool", "tool, loses durability")
                    : Component.literal(part.count() + "×");
            int colour = placed.isEmpty() ? DIM : part.matches(placed) ? GOOD : BAD;
            g.text(font, cut(amount, width), x + 22, y + 10, colour, false);
        }
        int bx = leftPos + OUT_X - 30, mid = topPos + OUT_Y + 13;
        HideUi.arrow(g, bx + 2, mid - 7);
        if (!out.isEmpty()) g.fill(bx + 2, mid, bx + 14, mid + 1, GOLD);
        HideUi.pocket(g, leftPos + OUT_X, topPos + OUT_Y, 26, 26);
        if (!out.isEmpty()) g.outline(leftPos + OUT_X - 1, topPos + OUT_Y - 1, 28, 28, GOLD);
        else if (r != null) ghost(g, r.assemble(), leftPos + OUT_X + 5, topPos + OUT_Y + 5);
    }

    private void ghost(GuiGraphicsExtractor g, ItemStack stack, int x, int y) {
        g.item(stack, x, y);
        g.fill(x, y, x + 16, y + 16, GHOST);
    }

    /** The box: the picked recipe's name and, per part, what it needs and how many you carry. */
    private void needs(GuiGraphicsExtractor g, @Nullable StationRecipe r) {
        int bx = leftPos + BOX_X, by = topPos + BOX_Y;
        HideUi.inset(g, bx, by, BOX_W, BOX_H + grow);
        int x = bx + 6, w = BOX_W - 12, y = by + 6;
        if (r == null) {
            wrapped(g, Component.translatableWithFallback("gui.mechanical.station.pick",
                    "Pick a recipe on the left to see what it needs. Shift-click lays in as many as you can make."), x, by + 45, w, TEXT);
            return;
        }
        Component title = Component.literal(r.count() > 1 ? r.count() + "× " : "").append(label(r)).withStyle(ChatFormatting.BOLD);
        g.text(font, cut(title, w), x, y, NAME, true);
        y += 12;
        HideUi.seam(g, bx + 3, y, BOX_W - 6);
        y += 6;
        Inventory inventory = minecraft.player.getInventory();
        for (int i = 0; i < r.parts().size(); i++) {
            StationRecipe.Part part = r.parts().get(i);
            int carried = inventory.countItem(part.pick(inventory));
            if (i < inputs()) carried += menu.getSlot(i).getItem().getCount(); // what already lies in the pocket counts
            int need = part.tool() ? 1 : part.count();
            Component amount = Component.literal(carried + " / " + need);
            g.item(new ItemStack(part.item().get()), x, y);
            g.text(font, cut(name(part), w - 22 - font.width(amount) - 6), x + 20, y + 4, TEXT, false);
            g.text(font, amount, x + w - font.width(amount), y + 4, carried >= need ? GOOD : BAD, false);
            y += 19;
        }
    }

    /** The result's name; on the Mold Bench without the "Unfired (Clay)" and "Mold" that every row would repeat. */
    private Component label(StationRecipe r) {
        Component name = r.assemble().getHoverName();
        return (Object) menu instanceof MoldBench.Menu ? Component.literal(shortName(name.getString())) : name;
    }

    /** Molds drop "Unfired Clay" and "Mold"; the rest only "Unfired", so the Clay Bucket and the Bucket mold stay apart. */
    private static String shortName(String name) {
        return name.endsWith(" Mold") ? name.replaceFirst("^Unfired (Clay )?", "").replaceFirst(" Mold$", "") : name.replaceFirst("^Unfired ", "");
    }

    private static Component name(StationRecipe.Part part) {
        Component name = new ItemStack(part.item().get()).getHoverName();
        if (part.alt() != null) name = name.copy().append(" / ").append(new ItemStack(part.alt().get()).getHoverName());
        if (part.tag() != null) {
            String path = part.tag().location().getPath();
            name = Component.translatableWithFallback("tag.item." + part.tag().location().getNamespace() + "." + path.replace('/', '.'), tagFallback(path));
        }
        return name;
    }

    @Override
    protected void extractLabels(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        g.text(font, title.copy().withStyle(ChatFormatting.BOLD), 8, 8, NAME, true);
        Skill skill = (Object) menu instanceof LeatherworkingMenu || (Object) menu instanceof ArmorStationMenu ? Skill.LEATHERWORKING : null;
        if (skill != null) {
            String lv = String.valueOf(Skills.level(minecraft.player, skill));
            int nx = W - 8 - font.width(lv);
            g.text(font, lv, nx, 8, NAME, true);
            Component label = Component.translatable(skill.langKey());
            g.text(font, label, nx - 4 - font.width(label), 8, DIM, false);
        }
        g.text(font, playerInventoryTitle, inventoryLabelX, inventoryLabelY, LABEL, false);
    }

    private void wrapped(GuiGraphicsExtractor g, Component text, int x, int y, int w, int colour) {
        for (FormattedCharSequence line : font.split(text, w)) {
            g.text(font, line, x, y, colour, false);
            y += 10;
        }
    }

    /** One line of {@code text} no wider than {@code w}, cut with an ellipsis. */
    private FormattedCharSequence cut(Component text, int w) {
        if (font.width(text) <= w) return text.getVisualOrderText();
        return net.minecraft.locale.Language.getInstance().getVisualOrder(
                FormattedText.composite(font.substrByWidth(text, w - font.width("...")), FormattedText.of("...")));
    }

    @Override
    protected void extractTooltip(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        super.extractTooltip(g, mouseX, mouseY);
        List<Integer> visible = visible();
        int row = rowAt(mouseX, mouseY, visible.size());
        if (row < 0) return;
        StationRecipe recipe = menu.recipes().get(visible.get(row));
        List<Component> lines = new ArrayList<>();
        lines.add(Component.literal(recipe.count() > 1 ? recipe.count() + "× " : "").append(recipe.assemble().getHoverName()));
        for (StationRecipe.Part part : recipe.parts()) {
            boolean has = part.has(minecraft.player.getInventory());
            lines.add(Component.literal(part.tool() ? "" : part.count() + "× ").append(name(part))
                    .append(part.tool() ? Component.literal(" (tool, loses durability)") : Component.empty())
                    .withStyle(has ? ChatFormatting.GREEN : ChatFormatting.RED));
        }
        g.setComponentTooltipForNextFrame(font, lines, mouseX, mouseY);
    }

    /** "rock_chunks" → "Rock Chunks (any kind)", for tags without a lang entry. */
    static String tagFallback(String path) {
        StringBuilder out = new StringBuilder();
        for (String word : path.substring(path.lastIndexOf('/') + 1).split("_")) {
            if (!word.isEmpty()) out.append(out.isEmpty() ? "" : " ").append(Character.toUpperCase(word.charAt(0))).append(word.substring(1));
        }
        return out + " (any kind)";
    }

    // ------------------------------------------------------------------ input

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() == com.mojang.blaze3d.platform.InputConstants.MOUSE_BUTTON_LEFT) {
            List<Integer> visible = visible();
            int row = rowAt(event.x(), event.y(), visible.size());
            if (row >= 0) {
                picked = visible.get(row);
                // shift-click: fill as many sets as the inventory has
                minecraft.gameMode.handleInventoryButtonClick(menu.containerId, picked + (event.hasShiftDown() ? RecipeStationMenu.FILL_ALL : 0));
                minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.0F));
                return true;
            }
            double x = event.x() - leftPos - LIST_X, y = event.y() - topPos - LIST_Y;
            if (maxStartRow() > 0 && x >= LIST_W - 9 && x < LIST_W && y >= 0 && y < LIST_H + grow) {
                scrolling = true;
                scrollTo(event.y());
                return true;
            }
        }
        return super.mouseClicked(event, doubleClick);
    }

    @Override
    public boolean mouseDragged(MouseButtonEvent event, double dx, double dy) {
        if (scrolling) {
            scrollTo(event.y());
            return true;
        }
        return super.mouseDragged(event, dx, dy);
    }

    @Override
    public boolean mouseReleased(MouseButtonEvent event) {
        scrolling = false;
        return super.mouseReleased(event);
    }

    @Override
    public boolean mouseScrolled(double x, double y, double scrollX, double scrollY) {
        if (super.mouseScrolled(x, y, scrollX, scrollY)) return true;
        startRow = Math.clamp(startRow - (int) Math.signum(scrollY), 0, maxStartRow());
        return true;
    }
}
