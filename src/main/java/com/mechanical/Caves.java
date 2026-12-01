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
    public static final Map<String, DeferredBlock<? extends Block>> MUSHROOM_BLOCKS = new LinkedHashMap<>();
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
            MUSHROOM_BLOCKS.put(name, name.equals("cave_oyster")
                    ? BLOCKS.registerBlock(name, p -> new OysterBlock(item, p), p -> p.mapColor(MapColor.PLANT).noCollision().instabreak()
                            .sound(SoundType.FUNGUS).noOcclusion().pushReaction(PushReaction.POPPED))
                    : BLOCKS.registerBlock(name, p -> new CaveMushroomBlock(item, p), p -> p.mapColor(MapColor.PLANT)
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

    /** Cave Oyster: overlapping pale brackets growing out of a cave wall; FACING points away from the rock. Picked by hand
     * like the floor mushrooms (right-click), breaks off when its rock goes. shortcut: it doesn't spread like they do; add
     * a random tick if players should be able to farm it. */
    public static final class OysterBlock extends net.minecraft.world.level.block.HorizontalDirectionalBlock {
        private static final Map<Direction, net.minecraft.world.phys.shapes.VoxelShape> SHAPES =
                net.minecraft.world.phys.shapes.Shapes.rotateHorizontal(box(0, 3, 10, 16, 13, 16));
        private final java.util.function.Supplier<Item> item;

        OysterBlock(java.util.function.Supplier<Item> item, Properties p) {
            super(p);
            this.item = item;
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(net.minecraft.world.level.block.state.StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        protected net.minecraft.world.phys.shapes.VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos,
                net.minecraft.world.phys.shapes.CollisionContext context) {
            return SHAPES.get(state.getValue(FACING));
        }

        @Override
        protected boolean canSurvive(BlockState state, net.minecraft.world.level.LevelReader level, BlockPos pos) {
            Direction facing = state.getValue(FACING);
            BlockPos wall = pos.relative(facing.getOpposite());
            return level.getBlockState(wall).isFaceSturdy(level, wall, facing);
        }

        @Override
        public BlockState getStateForPlacement(net.minecraft.world.item.context.BlockPlaceContext context) {
            Direction face = context.getClickedFace();
            if (face.getAxis().isVertical()) return null;
            BlockState state = defaultBlockState().setValue(FACING, face);
            return state.canSurvive(context.getLevel(), context.getClickedPos()) ? state : null;
        }

        @Override
        protected BlockState updateShape(BlockState state, net.minecraft.world.level.LevelReader level, net.minecraft.world.level.ScheduledTickAccess ticks,
                BlockPos pos, Direction direction, BlockPos neighbourPos, BlockState neighbourState, net.minecraft.util.RandomSource random) {
            return direction == state.getValue(FACING).getOpposite() && !state.canSurvive(level, pos)
                    ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                    : super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbourState, random);
        }

        @Override
        protected net.minecraft.world.InteractionResult useWithoutItem(BlockState state, net.minecraft.world.level.Level level, BlockPos pos,
                net.minecraft.world.entity.player.Player player, net.minecraft.world.phys.BlockHitResult hit) {
            if (level instanceof net.minecraft.server.level.ServerLevel server) {
                server.removeBlock(pos, false);
                server.playSound(null, pos, net.minecraft.sounds.SoundEvents.FUNGUS_BREAK, net.minecraft.sounds.SoundSource.BLOCKS, 0.7F, 1.3F);
                Block.popResource(server, pos, new net.minecraft.world.item.ItemStack(item.get()));
            }
            return net.minecraft.world.InteractionResult.SUCCESS;
        }
    }

    public static void init() {}

    private Caves() {}
}
