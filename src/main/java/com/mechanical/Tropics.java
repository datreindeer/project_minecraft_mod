package com.mechanical;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.util.random.WeightedList;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.grower.TreeGrower;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.gameevent.GameEvent;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The fruit plants that need shapes of their own (docs/fruit-visuals-plan.md). Banana, Coconut Palm and Papaya are no wood
 * trees: a thin {@link Trunk}, a {@link Crown} block whose model carries the big leaves and, hanging under them, the fruit,
 * and for banana and coconut four {@link Frond} blocks round the crown. Kiwi and Passion Fruit are grape vines
 * ({@link GrapeVineBlock}); Pineapple, Dragon Fruit and Physalis are {@link GroundFruit} plants. Data: scripts/gen_tropics.py,
 * textures: scripts/gen_tropics_textures.py.
 */
public final class Tropics {
    /** Fruit crowns grow and saplings take only where the biome's base temperature is at least this (beach and warmer). */
    public static final float WARM = 0.75F;

    public static final DeferredItem<Item> BANANAS = food("bananas", 4, 0.3F);
    public static final DeferredItem<Item> COCONUT = food("coconut", 4, 0.4F);
    public static final DeferredItem<Item> PAPAYA = food("papaya", 4, 0.3F);
    public static final DeferredItem<Item> KIWI = food("kiwi", 2, 0.3F);
    public static final DeferredItem<Item> PASSION_FRUIT = food("passion_fruit", 2, 0.4F);
    public static final DeferredItem<Item> PINEAPPLE = food("pineapple", 5, 0.3F);
    public static final DeferredItem<Item> DRAGON_FRUIT = food("dragon_fruit", 3, 0.3F);
    public static final DeferredItem<Item> PHYSALIS = food("physalis", 1, 0.2F);

    /** target: the fruit stage wanted in spring, summer, autumn, winter (0 none, 1 flowers, 2 green, 3 ripe). */
    public record Herb(String name, String trunkName, String crownName, @Nullable String frondName, String saplingName,
                       Supplier<Item> fruit, int[] target, int minHeight, int extraHeight) {}

    public static final Herb BANANA = new Herb("banana", "banana_stem", "banana_crown", "banana_leaf", "banana_sucker",
            BANANAS, new int[] {1, 2, 3, 3}, 2, 2);
    public static final Herb COCONUT_PALM = new Herb("coconut_palm", "coconut_trunk", "coconut_crown", "coconut_frond", "coconut_sapling",
            COCONUT, new int[] {1, 2, 3, 3}, 5, 3);
    public static final Herb PAPAYA_PLANT = new Herb("papaya", "papaya_trunk", "papaya_crown", null, "papaya_sapling",
            PAPAYA, new int[] {1, 2, 3, 0}, 3, 2);

    /** A plant's registered blocks. */
    public record Plant(Herb herb, DeferredBlock<Trunk> trunk, DeferredBlock<Crown> crown, @Nullable DeferredBlock<Frond> frond,
                        DeferredBlock<SaplingBlock> sapling) {}

    public static final List<Plant> PLANTS = new ArrayList<>();
    static {
        for (Herb h : List.of(BANANA, COCONUT_PALM, PAPAYA_PLANT)) PLANTS.add(register(h));
    }

    public static Plant plant(String name) {
        for (Plant p : PLANTS) if (p.herb().name().equals(name)) return p;
        throw new IllegalArgumentException("no tropical plant " + name);
    }

    private static Plant register(Herb h) {
        DeferredBlock<Trunk> trunk = BLOCKS.registerBlock(h.trunkName(), p -> new Trunk(h, p), p -> p
                .mapColor(h == COCONUT_PALM ? MapColor.COLOR_BROWN : MapColor.PLANT).strength(1.2F).sound(h == COCONUT_PALM ? SoundType.WOOD : SoundType.STEM)
                .ignitedByLava().noOcclusion().pushReaction(PushReaction.POPPED));
        DeferredBlock<Crown> crown = BLOCKS.registerBlock(h.crownName(), p -> new Crown(h, p), Tropics::leafy);
        DeferredBlock<Frond> frond = h.frondName() == null ? null : BLOCKS.registerBlock(h.frondName(), p -> new Frond(h, p), Tropics::leafy);
        ResourceKey<Feature> feature = ResourceKey.create(Registries.FEATURE, Identifier.fromNamespaceAndPath(Mechanical.MODID, h.name()));
        TreeGrower grower = new TreeGrower(Mechanical.MODID + "_" + h.name(), WeightedList.of(feature), WeightedList.of(), WeightedList.of(), feature);
        DeferredBlock<SaplingBlock> sapling = BLOCKS.registerBlock(h.saplingName(), p -> new SaplingBlock(grower, p) {
            @Override
            protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) { // the coconut sprouts in beach sand
                return super.mayPlaceOn(state, level, pos) || h == COCONUT_PALM && state.is(BlockTags.SAND);
            }

            @Override
            public void advanceTree(ServerLevel level, BlockPos pos, BlockState state, RandomSource random) {
                if (warm(level, pos)) super.advanceTree(level, pos, state, random);
            }
        }, p -> p.mapColor(MapColor.PLANT).noCollision().randomTicks().instabreak().sound(SoundType.GRASS).pushReaction(PushReaction.POPPED));
        ITEMS.registerSimpleBlockItem(h.saplingName(), sapling);
        return new Plant(h, trunk, crown, frond, sapling);
    }

    private static BlockBehaviour.Properties leafy(BlockBehaviour.Properties p) {
        return p.mapColor(MapColor.PLANT).noCollision().randomTicks().strength(0.3F).sound(SoundType.GRASS).noOcclusion().ignitedByLava()
                .pushReaction(PushReaction.POPPED);
    }

    public static boolean warm(Level level, BlockPos pos) {
        return level.getBiome(pos).value().getBaseTemperature() >= WARM;
    }

    // ---------------------------------------------------------------- the shape

    /** A coconut palm's trunk leans: how far off the column its axis is (px) at the foot of each of its 8 segments, and at the top. */
    static final int[] LEAN = {0, 0, 1, 3, 6, 9, 12, 14, 16};
    /** The first segment that stands one block to the side. */
    static final int SHIFT_AT = 5;

    /**
     * Grows the plant with its foot at pos (air or its sapling), leaning (coconut) or bearing (banana) towards a random side,
     * with fruit at age. False and nothing placed when there is no room.
     */
    public static boolean grow(WorldGenLevel level, BlockPos pos, RandomSource random, Plant plant, int age) {
        Herb h = plant.herb();
        Direction facing = Direction.Plane.HORIZONTAL.getRandomDirection(random);
        int height = h.minHeight() + random.nextInt(h.extraHeight());
        boolean leans = h == COCONUT_PALM;
        List<BlockPos> at = new ArrayList<>();
        List<BlockState> states = new ArrayList<>();
        BlockPos p = pos;
        for (int i = 0; i < height; i++) {
            int segment = leans ? 8 - height + i : 0;
            if (leans && segment == SHIFT_AT) p = p.relative(facing);
            at.add(p);
            states.add(plant.trunk().get().defaultBlockState().setValue(Trunk.SEGMENT, segment).setValue(Trunk.FACING, facing));
            p = p.above();
        }
        for (BlockPos q : at) if (!free(level, q)) return false;
        if (!free(level, p)) return false;
        for (int i = 0; i < at.size(); i++) level.setBlock(at.get(i), states.get(i), Block.UPDATE_CLIENTS);
        level.setBlock(p, plant.crown().get().defaultBlockState().setValue(Crown.AGE, age).setValue(Crown.FACING, facing), Block.UPDATE_CLIENTS);
        if (plant.frond() != null)
            for (Direction d : Direction.Plane.HORIZONTAL)
                if (free(level, p.relative(d)))
                    level.setBlock(p.relative(d), plant.frond().get().defaultBlockState().setValue(Frond.FACING, d), Block.UPDATE_CLIENTS);
        return true;
    }

    private static boolean free(WorldGenLevel level, BlockPos p) {
        BlockState s = level.getBlockState(p);
        return (s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.getBlock() instanceof SaplingBlock) && s.getFluidState().isEmpty();
    }

    /** The stem: a thin column; a coconut palm's segments bend it sideways (the model follows {@link #LEAN}). */
    public static class Trunk extends Block {
        public static final IntegerProperty SEGMENT = IntegerProperty.create("segment", 0, 7);
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        private final Herb herb;

        Trunk(Herb herb, Properties p) {
            super(p);
            this.herb = herb;
            registerDefaultState(defaultBlockState().setValue(SEGMENT, 0).setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(SEGMENT, FACING);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            double r = herb == BANANA ? 4 : 3, x = 8, z = 8;
            if (herb == COCONUT_PALM) {
                int s = state.getValue(SEGMENT);
                double off = (LEAN[s] + LEAN[s + 1]) / 2.0 - (s >= SHIFT_AT ? 16 : 0);
                Direction d = state.getValue(FACING);
                x += off * d.getStepX();
                z += off * d.getStepZ();
            }
            return Block.box(x - r, 0, z - r, x + r, 16, z + r);
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            BlockPos below = pos.below();
            BlockState under = level.getBlockState(below);
            return under.is(this) || under.is(BlockTags.SUBSTRATE_OVERWORLD) || under.is(BlockTags.SAND)
                    || level.getBlockState(below.relative(state.getValue(FACING).getOpposite())).is(this); // the bend
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir,
                BlockPos neighborPos, BlockState neighbor, RandomSource random) {
            if (dir == Direction.DOWN && !canSurvive(state, level, pos)) ticks.scheduleTick(pos, this, 1);
            return state;
        }

        /** The block above the bend stands diagonally, out of reach of updateShape. */
        @Override
        protected void affectNeighborsAfterRemoval(BlockState state, ServerLevel level, BlockPos pos, boolean movedByPiston) {
            super.affectNeighborsAfterRemoval(state, level, pos, movedByPiston);
            BlockPos over = pos.above().relative(state.getValue(FACING));
            if (level.getBlockState(over).is(this)) level.scheduleTick(over, this, 1);
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!canSurvive(state, level, pos)) level.destroyBlock(pos, true);
        }

        /** The fruit hangs round the top of the trunk: clicking it there picks the crown's. */
        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            BlockPos up = pos.above();
            BlockState crown = level.getBlockState(up);
            return crown.getBlock() instanceof Crown c ? c.useWithoutItem(crown, level, up, player, hit) : InteractionResult.PASS;
        }
    }

    /** The leaves at the top and the fruit under them, following the seasons. */
    public static class Crown extends Block {
        public static final IntegerProperty AGE = BlockStateProperties.AGE_3;
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        public static final int RIPE = 3;
        /** Per random tick: a stage moves on. */
        private static final int STAGE_ONE_IN = 5;
        private final Herb herb;

        Crown(Herb herb, Properties p) {
            super(p);
            this.herb = herb;
            registerDefaultState(defaultBlockState().setValue(AGE, 0).setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AGE, FACING);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return Block.column(12, 0, 12);
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return level.getBlockState(pos.below()).getBlock() instanceof Trunk t && t.herb == herb;
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir,
                BlockPos neighborPos, BlockState neighbor, RandomSource random) {
            if (dir == Direction.DOWN && !canSurvive(state, level, pos)) ticks.scheduleTick(pos, this, 1);
            return state;
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!canSurvive(state, level, pos)) level.destroyBlock(pos, true);
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            int age = state.getValue(AGE), want = herb.target()[Calendar.season(level.getOverworldClockTime())];
            if (age == want || random.nextInt(STAGE_ONE_IN) != 0) return;
            if (age > want) level.setBlock(pos, state.setValue(AGE, want == 0 ? 0 : age - 1), Block.UPDATE_CLIENTS); // the fruit falls
            else if (warm(level, pos)) level.setBlock(pos, state.setValue(AGE, age + 1), Block.UPDATE_CLIENTS);
        }

        /** Picks the ripe fruit: one coconut or papaya or two, a hand of 3-5 bananas. Nothing when unripe. */
        public ItemStack pick(ServerLevel level, BlockPos pos, BlockState state) {
            if (state.getValue(AGE) != RIPE) return ItemStack.EMPTY;
            level.setBlock(pos, state.setValue(AGE, 0), Block.UPDATE_CLIENTS);
            level.playSound(null, pos, SoundEvents.SWEET_BERRY_BUSH_PICK_BERRIES, SoundSource.BLOCKS, 1.0F, 0.6F + level.getRandom().nextFloat() * 0.3F);
            level.gameEvent(GameEvent.BLOCK_CHANGE, pos, GameEvent.Context.of(state));
            return new ItemStack(herb.fruit().get(), (herb == BANANA ? 3 + level.getRandom().nextInt(3) : 1 + level.getRandom().nextInt(2)));
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (state.getValue(AGE) != RIPE) return InteractionResult.PASS;
            if (level instanceof ServerLevel server) Block.popResource(server, pos.below(), pick(server, pos, state));
            return InteractionResult.SUCCESS;
        }
    }

    /** One of the great leaves or fronds reaching out from the side of a crown; FACING points outward. */
    public static class Frond extends Block {
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;
        private final Herb herb;

        Frond(Herb herb, Properties p) {
            super(p);
            this.herb = herb;
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockState s = defaultBlockState().setValue(FACING, context.getHorizontalDirection());
            return s.canSurvive(context.getLevel(), context.getClickedPos()) ? s : null;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return Block.column(12, 6, 12);
        }

        @Override
        protected boolean canSurvive(BlockState state, LevelReader level, BlockPos pos) {
            return level.getBlockState(pos.relative(state.getValue(FACING).getOpposite())).getBlock() instanceof Crown c && c.herb == herb;
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction dir,
                BlockPos neighborPos, BlockState neighbor, RandomSource random) {
            if (!canSurvive(state, level, pos)) ticks.scheduleTick(pos, this, 1);
            return state;
        }

        @Override
        protected void tick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            if (!canSurvive(state, level, pos)) level.destroyBlock(pos, true);
        }
    }

    // ---------------------------------------------------------------- vines

    public static final DeferredBlock<GrapeVineBlock> KIWI_VINE = vine("kiwi_vine", KIWI, new int[] {1, 2, 3, 0}, 0.45F, 1.0F);
    public static final DeferredBlock<GrapeVineBlock> PASSION_FRUIT_VINE = vine("passion_fruit_vine", PASSION_FRUIT, new int[] {1, 2, 3, 3}, 0.85F, 2.0F);

    private static DeferredBlock<GrapeVineBlock> vine(String name, Supplier<Item> fruit, int[] target, float min, float max) {
        DeferredBlock<GrapeVineBlock> block = BLOCKS.registerBlock(name, p -> new GrapeVineBlock(fruit, target, min, max, null, p), p -> p
                .mapColor(MapColor.PLANT).replaceable().noCollision().randomTicks().strength(0.3F).sound(SoundType.VINE).ignitedByLava()
                .pushReaction(PushReaction.POPPED));
        ITEMS.registerSimpleBlockItem(name, block);
        return block;
    }

    // ---------------------------------------------------------------- ground plants

    public static final DeferredBlock<GroundFruit> PINEAPPLE_PLANT = ground("pineapple_plant", PINEAPPLE, true, new int[] {1, 2, 3, 3}, 1, 0, 14, 14);
    public static final DeferredBlock<GroundFruit> DRAGON_FRUIT_CACTUS = ground("dragon_fruit_cactus", DRAGON_FRUIT, true, new int[] {0, 1, 3, 3}, 2, 1, 12, 16);
    public static final DeferredBlock<GroundFruit> PHYSALIS_BUSH = ground("physalis_bush", PHYSALIS, false, new int[] {1, 2, 3, 0}, 3, 1, 14, 14);

    private static DeferredBlock<GroundFruit> ground(String name, Supplier<Item> fruit, boolean hardy, int[] target, int max, int afterPicking,
            int width, int height) {
        DeferredBlock<GroundFruit> block = BLOCKS.registerBlock(name, p -> new GroundFruit(fruit, hardy, target, max, afterPicking, width, height, p),
                p -> p.mapColor(MapColor.PLANT).noCollision().randomTicks().strength(0.4F).sound(SoundType.SWEET_BERRY_BUSH)
                        .pushReaction(PushReaction.POPPED).noOcclusion());
        ITEMS.registerSimpleBlockItem(name, block);
        return block;
    }

    /**
     * A planted fruit plant: a berry bush that can be set out (from its item, young) on grass, dirt or sand, grows toward the
     * stage the season wants and gives its fruit when ripe.
     */
    public static class GroundFruit extends WildBerryBushBlock {
        private final int[] target;
        private final int max, afterPicking;
        private final VoxelShape shape;

        GroundFruit(Supplier<Item> fruit, boolean hardy, int[] target, int max, int afterPicking, int width, int height, Properties p) {
            super(fruit, hardy, mask(target), p);
            this.target = target;
            this.max = max;
            this.afterPicking = afterPicking;
            this.shape = Block.column(width, 0, height);
        }

        private static int mask(int[] target) {
            int m = 0;
            for (int s = 0; s < 4; s++) if (target[s] == RIPE) m |= 1 << s;
            return m;
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(AGE, 0);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return shape;
        }

        @Override
        protected boolean mayPlaceOn(BlockState state, BlockGetter level, BlockPos pos) {
            return super.mayPlaceOn(state, level, pos) || Flora.dryGround(state);
        }

        @Override
        protected void randomTick(BlockState state, ServerLevel level, BlockPos pos, RandomSource random) {
            state = updateFrost(level, pos, state);
            if (state.getValue(FROZEN) || random.nextInt(6) != 0) return;
            int age = state.getValue(AGE), want = target[Calendar.season(level.getOverworldClockTime())];
            if (age > want && age == RIPE) level.setBlock(pos, state.setValue(AGE, 1), Block.UPDATE_CLIENTS); // the fruit is past
            else if (age < want && level.getRawBrightness(pos.above(), 0) >= 9) level.setBlock(pos, state.setValue(AGE, age + 1), Block.UPDATE_CLIENTS);
        }

        @Override
        public ItemStack pick(ServerLevel level, BlockPos pos, BlockState state) {
            ItemStack picked = super.pick(level, pos, state);
            if (!picked.isEmpty()) picked.setCount(max == 1 ? 1 : 1 + level.getRandom().nextInt(max));
            return picked;
        }

        @Override
        protected int ageAfterPicking(ServerLevel level) {
            return afterPicking;
        }
    }

    private static DeferredItem<Item> food(String name, int nutrition, float saturation) {
        return ITEMS.registerSimpleItem(name, p -> p.food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).build()));
    }

    public static void init() {}

    private Tropics() {}
}
