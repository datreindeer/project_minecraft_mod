package com.mechanical;

import java.util.ArrayList;
import java.util.List;

import net.minecraft.world.Container;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.DataSlot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;

/**
 * The fletching table: one row per tip, and any shaft and fletching of {@link ArrowParts} in the other two pockets. The
 * screen's shaft and fletching buttons pick what a click on a row lays in.
 */
public class FletchingMenu extends RecipeStationMenu {
    /** Button ids from these up pick a shaft / a fletching (index into ArrowParts#shafts, #fletchings). */
    public static final int PICK_SHAFT = 2000, PICK_FLETCHING = 3000;

    private final DataSlot shaft = DataSlot.standalone(), fletching = DataSlot.standalone();
    /** The tip row last clicked: what the screen shows and the shaft and fletching buttons refill. */
    private final DataSlot row = DataSlot.standalone();

    public FletchingMenu(int containerId, Inventory inventory) {
        this(containerId, inventory, ContainerLevelAccess.NULL);
    }

    public FletchingMenu(int containerId, Inventory inventory, ContainerLevelAccess access) {
        super(Mechanical.FLETCHING_MENU.get(), containerId, inventory, access, () -> Blocks.FLETCHING_TABLE, FletchingRecipes.ALL);
        addDataSlot(shaft);
        addDataSlot(fletching);
        addDataSlot(row);
    }

    @Override
    protected int inputX() {
        return 9;
    }

    @Override
    protected int inputY(int slot, int count) {
        return slot == 0 ? 24 : slot == 1 ? 52 : 89; // level with FletchingScreen's lines
    }

    @Override
    protected int inventoryY() {
        return 158;
    }

    @Override
    protected boolean accepts(int slot, ItemStack stack) {
        return slot == 1 && ArrowParts.isShaft(stack.getItem()) || slot == 2 && ArrowParts.isFletching(stack.getItem()) || super.accepts(slot, stack);
    }

    @Override
    protected int resultX() {
        return 298;
    }

    @Override
    protected int resultY() {
        return 31;
    }

    public int chosenRow() {
        return row.get();
    }

    public Item chosenShaft() {
        return ArrowParts.shafts().get(shaft.get());
    }

    public Item chosenFletching() {
        return ArrowParts.fletchings().get(fletching.get());
    }

    @Override
    protected List<StationRecipe> candidates(Container inputs) {
        Item a = inputs.getItem(1).getItem(), b = inputs.getItem(2).getItem();
        if (!ArrowParts.isShaft(a) || !ArrowParts.isFletching(b)) return recipes();
        List<StationRecipe> out = new ArrayList<>(recipes().size());
        for (StationRecipe r : recipes()) out.add(FletchingRecipes.dynamic(r) ? FletchingRecipes.variant(r, a, b) : r);
        return out;
    }

    @Override
    protected StationRecipe toFill(int index) {
        StationRecipe r = recipes().get(index);
        return FletchingRecipes.dynamic(r) ? FletchingRecipes.variant(r, chosenShaft(), chosenFletching()) : r;
    }

    @Override
    protected ItemStack assemble(StationRecipe recipe, Container inputs) {
        ItemStack out = recipe.assemble();
        if (FletchingRecipes.dynamic(recipe)) return ArrowParts.apply(out, inputs.getItem(1).getItem(), inputs.getItem(2).getItem());
        ArrowParts.Build coated = ArrowParts.build(inputs.getItem(1)); // the Fire Arrow keeps the coated arrow's parts
        return ArrowParts.apply(out, coated.shaft(), coated.fletching());
    }

    @Override
    public boolean clickMenuButton(Player player, int index) {
        if (index >= PICK_SHAFT) {
            boolean vane = index >= PICK_FLETCHING;
            int pick = index - (vane ? PICK_FLETCHING : PICK_SHAFT);
            if (pick >= (vane ? ArrowParts.fletchings() : ArrowParts.shafts()).size()) return false;
            (vane ? fletching : shaft).set(pick);
            return super.clickMenuButton(player, row.get()); // lay the row in again with the new part
        }
        int clicked = index % FILL_ALL;
        if (clicked >= 0 && clicked < recipes().size()) row.set(clicked);
        return super.clickMenuButton(player, index);
    }
}
