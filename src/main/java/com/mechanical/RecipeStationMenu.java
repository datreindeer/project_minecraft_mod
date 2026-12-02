package com.mechanical;

import com.mechanical.skills.Skill;
import com.mechanical.skills.SkillPerks;
import com.mechanical.skills.Skills;
import java.util.List;
import java.util.Optional;
import java.util.function.Supplier;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Prediction;
import net.minecraft.world.Container;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;

/**
 * A station like the Tool Station: a list of recipes on the left (click one to pull its parts from the inventory), three
 * input slots and a result. Parts can need several items; a tool part (the bone needle) only loses durability.
 */
public class RecipeStationMenu extends AbstractContainerMenu {
    /** Button ids from this up mean "shift-clicked": fill as many sets of the recipe's parts as the inventory has. */
    public static final int FILL_ALL = 1000;
    /** Slot indices: the inputs come first, then the result, then the player's inventory. */
    private final int inputCount, resultSlot, invStart, invEnd;

    private final ContainerLevelAccess access;
    private final Supplier<? extends Block> block;
    private final List<StationRecipe> recipes;
    private final Player player;
    /** The recipe last picked in the list: it wins when the inputs fit several recipes (boots and satchel share parts). */
    private int selected = -1;
    private final ResultContainer result = new ResultContainer();
    private final SimpleContainer inputs;

    public RecipeStationMenu(MenuType<?> type, int containerId, Inventory inventory, ContainerLevelAccess access,
            Supplier<? extends Block> block, List<StationRecipe> recipes) {
        this(type, containerId, inventory, access, block, recipes, 3);
    }

    /** {@code inputCount}: input slots (1-3) stacked round the middle of the column; every recipe has at most this many parts. */
    public RecipeStationMenu(MenuType<?> type, int containerId, Inventory inventory, ContainerLevelAccess access,
            Supplier<? extends Block> block, List<StationRecipe> recipes, int inputCount) {
        super(type, containerId);
        this.access = access;
        this.block = block;
        this.recipes = recipes;
        this.player = inventory.player;
        this.inputCount = inputCount;
        this.resultSlot = inputCount;
        this.invStart = inputCount + 1;
        this.invEnd = invStart + 36;
        this.inputs = new SimpleContainer(inputCount) {
            @Override
            public void setChanged() {
                super.setChanged();
                RecipeStationMenu.this.slotsChanged(this);
            }
        };
        // positions match the pockets RecipeStationScreen draws (the Tool Station's)
        for (int i = 0; i < inputCount; i++) {
            int slot = i;
            addSlot(new Slot(inputs, i, inputX(), inputY(i, inputCount)) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return accepts(slot, stack);
                }
            });
        }
        addSlot(new Slot(result, 0, resultX(), resultY()) {
            @Override
            public boolean mayPlace(ItemStack stack) {
                return false;
            }

            @Override
            public void onTake(Player player, ItemStack carried) {
                carried.onCraftedBy(player, carried.getCount());
                if (player instanceof net.minecraft.server.level.ServerPlayer sp) {
                    if (RecipeStationMenu.this instanceof FletchingMenu) {
                        Skills.addXp(sp, Skill.FLETCHING, Math.max(8, 4 * materials()));
                        if (carried.has(ArrowParts.BUILD.get())) Skills.award(sp, "wilderness/custom_arrow");
                        if (SkillPerks.FLETCH_EXTRA.roll(sp)) SkillPerks.give(sp, SkillPerks.extra(List.of(carried)));
                        if (SkillPerks.FLETCH_DOUBLE.roll(sp)) SkillPerks.give(sp, carried.copy());
                    }
                    else if (RecipeStationMenu.this instanceof LeatherworkingMenu || RecipeStationMenu.this instanceof ArmorStationMenu)
                    {
                        Skills.addXp(sp, Skill.LEATHERWORKING, Math.max(15, 8 * materials()));
                        SkillPerks.sturdy(carried, SkillPerks.LEATHER_STURDY.value(sp), SkillPerks.LEATHER_MASTER.roll(sp));
                    }
                }
                current().ifPresent(RecipeStationMenu.this::consume);
                super.onTake(player, carried);
            }
        });
        addStandardInventorySlots(inventory, 8, inventoryY());
    }

    /** Items the current recipe takes, tools not counted: the XP of a piece follows what went into it. */
    private int materials() {
        return current().map(r -> r.parts().stream().filter(part -> !part.tool()).mapToInt(StationRecipe.Part::count).sum()).orElse(0);
    }

    public List<StationRecipe> recipes() {
        return recipes;
    }

    /** Where the input column and the result lie; called from the constructor, so overrides return constants. */
    protected int inputX() {
        return 179;
    }

    protected int inputY(int slot, int count) {
        return 49 + (2 * slot - count + 1) * 11;
    }

    protected int inventoryY() {
        return 144;
    }

    protected int resultX() {
        return 363;
    }

    protected int resultY() {
        return 49;
    }

    /** True if some recipe has a use for this item in this input slot, however few of it there are. */
    protected boolean accepts(int slot, ItemStack stack) {
        return recipes.stream().anyMatch(r -> slot < r.parts().size() && r.parts().get(slot).matches(stack.copyWithCount(64)));
    }

    /** The recipes as the inputs would make them, in list order (the fletching table fits any shaft and feather). */
    protected List<StationRecipe> candidates(Container inputs) {
        return recipes;
    }

    /** The recipe as a click in the list fills it. */
    protected StationRecipe toFill(int index) {
        return recipes.get(index);
    }

    /** What a matching recipe makes from these inputs. */
    protected ItemStack assemble(StationRecipe recipe, Container inputs) {
        return recipe.assemble();
    }

    /** The picked recipe if the inputs fit it, else the fitting recipe that uses the most (5 leather makes a helmet, not boots). */
    protected Optional<StationRecipe> current() {
        java.util.function.Predicate<StationRecipe> fits = r -> r.isUnlocked(player) && r.matches(inputs.getItems().toArray(ItemStack[]::new));
        List<StationRecipe> made = candidates(inputs);
        if (selected >= 0 && selected < made.size() && fits.test(made.get(selected))) return Optional.of(made.get(selected));
        return made.stream().filter(fits).max(java.util.Comparator.comparingInt(r -> r.parts().stream().mapToInt(StationRecipe.Part::count).sum()));
    }

    private void consume(StationRecipe recipe) {
        // Leatherworking L10: one ingredient item is saved
        boolean save = (this instanceof LeatherworkingMenu || this instanceof ArmorStationMenu) && SkillPerks.LEATHER_SAVE.roll(player);
        for (int i = 0; i < recipe.parts().size(); i++) {
            StationRecipe.Part part = recipe.parts().get(i);
            if (part.tool()) {
                ItemStack tool = inputs.getItem(i);
                if (player.level() instanceof ServerLevel level) tool.hurtAndBreak(1, level, player instanceof ServerPlayer sp ? sp : null, item -> {});
                inputs.setItem(i, tool);
            } else {
                inputs.removeItem(i, part.count() - (save ? 1 : 0));
                save = false;
            }
        }
    }

    @Override
    public void slotsChanged(Container container) {
        result.setItem(0, current().map(r -> Bronze.inheritPoor(assemble(r, inputs), inputs)).orElse(ItemStack.EMPTY));
        broadcastChanges();
    }

    /**
     * Clicking a recipe in the list: put back whatever is in the inputs, then pull the recipe's parts from the inventory;
     * shift-click (index + FILL_ALL) pulls as many sets as there are, up to a stack per slot. A tool part is always one.
     */
    @Override
    public boolean clickMenuButton(Player player, int index) {
        boolean all = index >= FILL_ALL;
        if (all) index -= FILL_ALL;
        if (index < 0 || index >= recipes.size()) return false;
        StationRecipe recipe = recipes.get(index);
        if (!recipe.isUnlocked(player)) return false;
        selected = index;
        for (int i = 0; i < inputCount; i++) {
            ItemStack old = inputs.removeItemNoUpdate(i);
            if (!old.isEmpty()) player.getInventory().placeItemBackInInventory(old, Prediction.SERVER_ONLY);
        }
        recipe = toFill(index); // after the old inputs are back: what is carried decides the parts
        if (recipe.hasParts(player)) {
            int sets = all ? sets(player.getInventory(), recipe) : 1;
            for (int i = 0; i < recipe.parts().size(); i++) {
                StationRecipe.Part part = recipe.parts().get(i);
                inputs.setItem(i, take(player.getInventory(), part.pick(player.getInventory()), part.tool() ? 1 : part.count() * sets));
            }
        }
        slotsChanged(inputs);
        return true;
    }

    /** How many sets of the parts the inventory holds, limited so each input slot stays within one stack. */
    private static int sets(Inventory inventory, StationRecipe recipe) {
        int sets = Integer.MAX_VALUE;
        for (StationRecipe.Part part : recipe.parts()) {
            if (part.tool()) continue;
            Item item = part.pick(inventory);
            sets = Math.min(sets, Math.min(inventory.countItem(item), item.getDefaultMaxStackSize()) / part.count());
        }
        return Math.max(1, sets == Integer.MAX_VALUE ? 1 : sets);
    }

    private static ItemStack take(Inventory inventory, Item item, int count) {
        ItemStack out = ItemStack.EMPTY;
        for (int i = 0; i < inventory.getContainerSize() && out.getCount() < count; i++) {
            ItemStack stack = inventory.getItem(i);
            if (!stack.is(item) || !out.isEmpty() && !ItemStack.isSameItemSameComponents(out, stack)) continue; // don't merge Poor Bronze into good
            ItemStack taken = inventory.removeItem(i, count - out.getCount());
            if (out.isEmpty()) out = taken;
            else out.grow(taken.getCount());
        }
        return out;
    }

    @Override
    public ItemStack quickMoveStack(Player player, int index) {
        Slot slot = slots.get(index);
        if (!slot.hasItem()) return ItemStack.EMPTY;
        ItemStack stack = slot.getItem();
        ItemStack copy = stack.copy();
        if (index == resultSlot) {
            if (!moveItemStackTo(stack, invStart, invEnd, true)) return ItemStack.EMPTY;
            slot.onQuickCraft(stack, copy);
        } else if (index < invStart) {
            if (!moveItemStackTo(stack, invStart, invEnd, false)) return ItemStack.EMPTY;
        } else if (!moveItemStackTo(stack, 0, resultSlot, false)) {
            return ItemStack.EMPTY;
        }
        if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
        else slot.setChanged();
        if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
        slot.onTake(player, stack);
        return copy;
    }

    @Override
    public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
        return target.container != result && super.canTakeItemForPickAll(carried, target);
    }

    @Override
    public boolean stillValid(Player player) {
        return stillValid(access, player, block.get());
    }

    @Override
    public void removed(Player player) {
        super.removed(player);
        access.execute((level, pos) -> clearContainer(player, inputs));
    }
}
