package com.mechanical;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.NoteBlockInstrument;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Cave finds (docs/caves-upgrade-plan.md phase 3, player text docs/caves.md): stalactites and stalagmites of the mod's
 * cave stones, Fossil blocks in limestone and shale (bones, rarely an Ammonite Fossil), three cave mushrooms and the Rope
 * Bridge. Worldgen: worldgen.CaveClutter, CaveLandmarks and CaveTraces; data: scripts/gen_cave_content.py.
 */
public final class Caves {
    /** stone -> (map colour, drips); the speleothem block is {@code <stone>_speleothem}. */
    public static final Map<String, MapColor> SPELEOTHEM_STONES = new LinkedHashMap<>();
    public static final List<String> WET_STONES = List.of("limestone", "rock_salt", "chalk", "soapstone", "shale");
    public static final Map<String, DeferredBlock<SpeleothemBlock>> SPELEOTHEMS = new LinkedHashMap<>();

    static {
        SPELEOTHEM_STONES.put("limestone", MapColor.TERRACOTTA_WHITE);
        SPELEOTHEM_STONES.put("rock_salt", MapColor.SNOW);
        SPELEOTHEM_STONES.put("chalk", MapColor.QUARTZ);
        SPELEOTHEM_STONES.put("soapstone", MapColor.WARPED_STEM);
        SPELEOTHEM_STONES.put("shale", MapColor.COLOR_GRAY);
        SPELEOTHEM_STONES.put("basalt", MapColor.COLOR_BLACK);
        SPELEOTHEM_STONES.forEach((stone, colour) -> SPELEOTHEMS.put(stone, BLOCKS.registerBlock(stone + "_speleothem",
                p -> new SpeleothemBlock(WET_STONES.contains(stone), p), p -> p.mapColor(colour).forceSolidOn()
                        .instrument(NoteBlockInstrument.BASEDRUM).noOcclusion().sound(SoundType.POINTED_DRIPSTONE).strength(1.5F, 3.0F)
                        .dynamicShape().offsetType(BlockBehaviour.OffsetType.XZ).pushReaction(PushReaction.POPPED))));
    }

    /** Fossil in the rock: an ammonite or a fish pressed into limestone or shale. Loot: bones, rarely an Ammonite Fossil. */
    public static final DeferredBlock<Block> LIMESTONE_FOSSIL = fossil("limestone_fossil", MapColor.TERRACOTTA_WHITE);
    public static final DeferredBlock<Block> SHALE_FOSSIL = fossil("shale_fossil", MapColor.COLOR_GRAY);
    public static final DeferredItem<Item> AMMONITE_FOSSIL = ITEMS.registerSimpleItem("ammonite_fossil", p -> p.rarity(Rarity.UNCOMMON).stacksTo(16));

    public static final DeferredBlock<RopeBridgeBlock> ROPE_BRIDGE = BLOCKS.registerBlock("rope_bridge", RopeBridgeBlock::new,
            p -> p.mapColor(MapColor.WOOD).strength(0.8F).sound(SoundType.SCAFFOLDING).noOcclusion().ignitedByLava());

    // cave mushrooms: Cave Oyster (fine raw), Pale Inkcap (sickening raw, fine roasted), Ghost Cap (poison, a faint glow)
    private static final FoodProperties RAW = new FoodProperties.Builder().nutrition(1).saturationModifier(0.2F).build();
    public static final List<String> MUSHROOMS = List.of("cave_oyster", "pale_inkcap", "ghost_cap");
    public static final Map<String, DeferredItem<Item>> MUSHROOM_ITEMS = new LinkedHashMap<>();
    public static final Map<String, DeferredBlock<WildMushroomBlock>> MUSHROOM_BLOCKS = new LinkedHashMap<>();
    public static final int GHOST_CAP_LIGHT = 3;

    static {
        for (String name : MUSHROOMS) {
            DeferredItem<Item> item = switch (name) {
                case "pale_inkcap" -> ITEMS.registerSimpleItem(name, p -> p.food(RAW, sick(MobEffects.NAUSEA, 240, MobEffects.HUNGER, 300)));
                case "ghost_cap" -> ITEMS.registerSimpleItem(name, p -> p.food(RAW, sick(MobEffects.POISON, 200, MobEffects.BLINDNESS, 100)));
                default -> ITEMS.registerSimpleItem(name, p -> p.food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.3F).build()));
            };
            MUSHROOM_ITEMS.put(name, item);
            int light = name.equals("ghost_cap") ? GHOST_CAP_LIGHT : 0;
            MUSHROOM_BLOCKS.put(name, BLOCKS.registerBlock(name, p -> new CaveMushroomBlock(item, p), p -> p.mapColor(MapColor.PLANT)
                    .noCollision().randomTicks().instabreak().sound(SoundType.GRASS).lightLevel(s -> light).pushReaction(PushReaction.POPPED)));
        }
    }

    private static Consumable sick(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> a, int ta,
            net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> b, int tb) {
        return Consumables.defaultFood().onConsume(new ApplyStatusEffectsConsumeEffect(List.of(new MobEffectInstance(a, ta, 0),
                new MobEffectInstance(b, tb, 0)))).build();
    }

    private static DeferredBlock<Block> fossil(String name, MapColor colour) {
        return BLOCKS.registerBlock(name, Block::new, p -> p.mapColor(colour).instrument(NoteBlockInstrument.BASEDRUM)
                .requiresCorrectToolForDrops().strength(1.5F, 6.0F).sound(SoundType.STONE));
    }

    /** A cave mushroom grows on bare rock as well as soil: any sturdy top face. */
    static final class CaveMushroomBlock extends WildMushroomBlock {
        CaveMushroomBlock(java.util.function.Supplier<Item> item, Properties properties) {
            super(item, properties);
        }

        @Override
        protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
            return state.isFaceSturdy(level, pos, Direction.UP);
        }
    }

    public static void init() {}

    private Caves() {}
}
