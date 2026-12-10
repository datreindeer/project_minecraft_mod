package com.mechanical.capital;

import java.util.Map;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.NonNullList;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.ContainerHelper;
import net.minecraft.world.RandomizableContainer;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ChestMenu;
import net.minecraft.world.inventory.DispenserMenu;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.RandomizableContainerBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;

/**
 * What a trunk, crate, sack or basket holds (FurnitureUse.STORAGE: 27 slots in a chest's menu, or 9 in the jar's 3x3).
 * The ones Lindholt and Eldrin's house are built with come stocked ({@link #stock}: a loot table, rolled when first opened).
 */
public class FurnitureStorage extends RandomizableContainerBlockEntity {
    /** The stock a piece is built with, by piece (data/mechanical/loot_table/chests/). */
    private static final Map<String, String> STOCK = Map.of("castle_lindholt_hide_trunk", "chests/lindholt_trunk",
            "castle_lindholt_berry_basket", "chests/lindholt_basket", "castle_crate", "chests/eldrin_crate", "castle_sacks", "chests/eldrin_sacks");

    private NonNullList<ItemStack> items;

    public FurnitureStorage(BlockPos pos, BlockState state) {
        super(FurnitureUse.STORAGE_ENTITY.get(), pos, state);
        items = NonNullList.withSize(size(state), ItemStack.EMPTY);
    }

    private static int size(BlockState state) {
        return state.getBlock() instanceof CapitalFurniture.Piece p ? FurnitureUse.STORAGE.getOrDefault(p.name(), 9) : 9;
    }

    /** Worldgen: give the storage piece just set at {@code pos} its stock, if it is one. */
    public static void stock(Level level, BlockPos pos) {
        if (!(level.getBlockState(pos).getBlock() instanceof CapitalFurniture.Piece p)) return;
        String table = STOCK.get(p.name());
        if (table != null) RandomizableContainer.setBlockEntityLootTable(level, level.getRandom(), pos,
                ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(Mechanical.MODID, table)));
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        if (!trySaveLootTable(output)) ContainerHelper.saveAllItems(output, items);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        items = NonNullList.withSize(getContainerSize(), ItemStack.EMPTY);
        if (!tryLoadLootTable(input)) ContainerHelper.loadAllItems(input, items);
    }

    @Override
    public int getContainerSize() {
        return items.size();
    }

    @Override
    protected NonNullList<ItemStack> getItems() {
        return items;
    }

    @Override
    protected void setItems(NonNullList<ItemStack> items) {
        this.items = items;
    }

    @Override
    protected Component getDefaultName() {
        return getBlockState().getBlock().getName();
    }

    @Override
    protected AbstractContainerMenu createMenu(int containerId, Inventory inventory) {
        return getContainerSize() > 9 ? ChestMenu.threeRows(containerId, inventory, this) : new DispenserMenu(containerId, inventory, this);
    }
}
