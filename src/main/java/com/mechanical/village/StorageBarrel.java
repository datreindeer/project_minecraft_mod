package com.mechanical.village;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityTypes;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.BlockEntityTypeAddBlocksEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * A barrel that is only a barrel: the vanilla one is the fisherman's job site, so a town full of barrels made every
 * villager a fisherman. The towns (Medieval) stock their houses, stalls and storehouse with this one instead; only a
 * fishmonger's house has the vanilla barrel. Same block entity, looks and inventory as the vanilla barrel.
 */
@EventBusSubscriber(modid = MODID)
public final class StorageBarrel {
    public static final DeferredBlock<BarrelBlock> BLOCK = BLOCKS.registerBlock("storage_barrel", BarrelBlock::new,
            p -> p.mapColor(MapColor.WOOD).instrument(NoteBlockInstrument.BASS).strength(2.5F).sound(SoundType.WOOD).ignitedByLava()); // as vanilla's

    static {
        ITEMS.registerSimpleBlockItem("storage_barrel", BLOCK);
    }

    static void init() {}

    @SubscribeEvent
    static void onValidBlocks(BlockEntityTypeAddBlocksEvent event) {
        event.modify(BlockEntityTypes.BARREL, BLOCK.get());
    }

    private StorageBarrel() {}
}
