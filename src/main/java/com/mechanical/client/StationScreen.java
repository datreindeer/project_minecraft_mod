package com.mechanical.client;

import java.util.Locale;

import org.jspecify.annotations.Nullable;

import com.mechanical.client.ui.HideUi;
import com.mechanical.mixin.SlotAccessor;

import net.minecraft.client.gui.components.EditBox;
import net.minecraft.client.gui.screens.inventory.AbstractContainerScreen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.ItemStack;

/**
 * What the station screens share: they grow by whole list rows as far as the window allows (the lists and the box get
 * taller, the inventory moves down), and have a search box in the title bar.
 */
abstract class StationScreen<M extends AbstractContainerMenu> extends AbstractContainerScreen<M> {
    static final int ROW_PITCH = 19;
    private static final int MAX_EXTRA_ROWS = 10, MARGIN = 8, SEARCH_X = 178;

    /** How much taller than the base height the screen is drawn: a whole number of rows. */
    protected int grow;
    /** How far the inventory slots have been moved (they live as long as the menu, longer than one init). */
    private int moved;
    protected @Nullable EditBox search;

    StationScreen(M menu, Inventory inventory, Component title, int width, int height) {
        super(menu, inventory, title, width, height);
    }

    @Override
    protected void init() {
        super.init();
        grow = Math.clamp((height - imageHeight - 2 * MARGIN) / ROW_PITCH, 0, MAX_EXTRA_ROWS) * ROW_PITCH;
        topPos = (height - imageHeight - grow) / 2;
        for (Slot s : menu.slots) if (s.container instanceof Inventory) ((SlotAccessor) s).mechanical$setY(s.y + grow - moved);
        moved = grow;
        inventoryLabelY = 133 + grow;
        Component hint = Component.translatable("viewer.mechanical.search");
        EditBox box = new EditBox(font, leftPos + SEARCH_X, topPos + 4, 96, 14, hint);
        box.setHint(hint.copy().withColor(HideUi.DIM));
        box.setMaxLength(50);
        box.setTextColor(HideUi.TEXT);
        if (search != null) box.setValue(search.getValue()); // kept over a window resize
        search = addRenderableWidget(box);
    }

    /** True if the name of {@code item} holds what is typed in the search box. */
    protected boolean found(ItemStack item) {
        return search == null || item.getHoverName().getString().toLowerCase(Locale.ROOT).contains(search.getValue().strip().toLowerCase(Locale.ROOT));
    }

    protected boolean searching() {
        return search != null && !search.getValue().isBlank();
    }

    /** Typing in the search must not close the screen ("e") or move items (number keys). */
    @Override
    public boolean keyPressed(KeyEvent event) {
        if (search != null && search.isFocused() && !event.isEscape()) {
            search.keyPressed(event);
            return true;
        }
        return super.keyPressed(event);
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (search != null && search.isFocused() && !search.isMouseOver(event.x(), event.y())) setFocused(null);
        return super.mouseClicked(event, doubleClick);
    }

    /** The grown part is inside too: a click there must not drop the carried stack. */
    @Override
    protected boolean hasClickedOutside(double mx, double my, int left, int top) {
        return mx < left || my < top || mx >= left + imageWidth || my >= top + imageHeight + grow;
    }
}
