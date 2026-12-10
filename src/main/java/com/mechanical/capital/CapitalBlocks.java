package com.mechanical.capital;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Function;
import java.util.function.Supplier;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.util.StringRepresentable;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.LevelReader;
import net.minecraft.world.level.ScheduledTickAccess;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SimpleWaterloggedBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.BooleanProperty;
import net.minecraft.world.level.block.state.properties.EnumProperty;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.level.material.Fluids;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.shapes.CollisionContext;
import net.minecraft.world.phys.shapes.Shapes;
import net.minecraft.world.phys.shapes.VoxelShape;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The Capital's wall (docs/capital-plan.md): blocks with connected textures, so the wall reads as big coursed stones and
 * not as a grid of cubes. Models, textures and data: scripts/gen_capital_blocks.py and draw_capital_blocks.py. The
 * sample stretch is built by {@link CapitalWall}.
 */
public final class CapitalBlocks {
    public static final List<DeferredBlock<? extends Block>> ALL = new ArrayList<>();

    static <B extends Block> DeferredBlock<B> block(String name, Function<Properties, B> factory, Supplier<Properties> props) {
        DeferredBlock<B> block = Mechanical.BLOCKS.registerBlock(name, factory, p -> props.get());
        ALL.add(block);
        return block;
    }

    private static Supplier<Properties> noble() {
        return () -> Properties.of().mapColor(MapColor.QUARTZ).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE);
    }

    private static Supplier<Properties> stone() {
        return () -> Properties.of().mapColor(MapColor.STONE).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE);
    }

    private static Supplier<Properties> slate() {
        return () -> Properties.of().mapColor(MapColor.COLOR_BLUE).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE_TILES);
    }

    public static final DeferredBlock<AshlarBlock> ASHLAR = block("rampart_ashlar", AshlarBlock::new, stone());
    public static final DeferredBlock<AshlarBlock> ASHLAR_WEATHERED = block("rampart_ashlar_weathered", AshlarBlock::new, stone());
    public static final DeferredBlock<AshlarBlock> ASHLAR_MOSSY = block("rampart_ashlar_mossy", AshlarBlock::new, stone());
    /** The nobles' town houses: finely coursed pale limestone (connected like the ashlar), and dressed blocks of it for the trim. */
    public static final DeferredBlock<AshlarBlock> NOBLE_ASHLAR = block("noble_ashlar", AshlarBlock::new, noble());
    public static final DeferredBlock<Block> NOBLE_DRESSED = block("noble_dressed", Block::new, noble());
    public static final DeferredBlock<SlabBlock> NOBLE_DRESSED_SLAB = block("noble_dressed_slab", SlabBlock::new, noble());
    public static final DeferredBlock<StairBlock> NOBLE_DRESSED_STAIRS = block("noble_dressed_stairs",
            p -> new StairBlock(NOBLE_DRESSED.get().defaultBlockState(), p), noble());
    private static Supplier<Properties> royal() {
        return () -> Properties.of().mapColor(MapColor.COLOR_BLACK).strength(2.5F, 8.0F).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE);
    }

    /** The castle: blackened blue-black stone like the guards' steel (connected like the ashlar), dressed blocks of it, one with a gilded fillet. */
    public static final DeferredBlock<AshlarBlock> ROYAL_ASHLAR = block("royal_ashlar", AshlarBlock::new, royal());
    public static final DeferredBlock<Block> ROYAL_DRESSED = block("royal_dressed", Block::new, royal());
    public static final DeferredBlock<SlabBlock> ROYAL_DRESSED_SLAB = block("royal_dressed_slab", SlabBlock::new, royal());
    public static final DeferredBlock<StairBlock> ROYAL_DRESSED_STAIRS = block("royal_dressed_stairs",
            p -> new StairBlock(ROYAL_DRESSED.get().defaultBlockState(), p), royal());
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> ROYAL_DRESSED_WALL = block("royal_dressed_wall", net.minecraft.world.level.block.WallBlock::new, royal());
    public static final DeferredBlock<Block> ROYAL_GILDED = block("royal_gilded", Block::new, royal());
    /** The castle's windows: a pane of clear glass in small leaded lozenges. */
    public static final DeferredBlock<net.minecraft.world.level.block.IronBarsBlock> ROYAL_LEADED_PANE = block("royal_leaded_pane", net.minecraft.world.level.block.IronBarsBlock::new,
            () -> Properties.of().strength(0.4F).sound(SoundType.GLASS).noOcclusion().lightLevel(s -> 12)); // the windows read as lit from within at night
    public static final DeferredBlock<BrazierBlock> BRAZIER = block("capital_brazier", BrazierBlock::new,
            () -> Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.METAL)
                    .lightLevel(s -> 15).noOcclusion());
    public static final DeferredBlock<PennantBlock> PENNANT = block("capital_pennant", PennantBlock::new,
            () -> Properties.of().mapColor(MapColor.COLOR_BLUE).strength(0.5F).sound(SoundType.WOOL).noCollision().noOcclusion());
    /** A great hanging banner of the Capital Emblem on the towers and gatehouses (the gates' larger). */
    public static final DeferredBlock<BannerBlock> BANNER = block("capital_banner", BannerBlock::new,
            () -> Properties.of().mapColor(MapColor.COLOR_BLUE).strength(0.5F).sound(SoundType.WOOL).noCollision().noOcclusion());
    public static final DeferredBlock<Block> COPING = block("rampart_coping", Block::new, stone());
    public static final DeferredBlock<SlabBlock> COPING_SLAB = block("rampart_coping_slab", SlabBlock::new, stone());
    public static final DeferredBlock<StairBlock> COPING_STAIRS = block("rampart_coping_stairs",
            p -> new StairBlock(COPING.get().defaultBlockState(), p), stone());
    public static final DeferredBlock<MerlonBlock> MERLON = block("rampart_merlon", MerlonBlock::new, stone());
    public static final DeferredBlock<ArrowLoopBlock> ARROW_LOOP = block("rampart_arrow_loop", ArrowLoopBlock::new,
            () -> stone().get().noOcclusion());
    /** A narrow round-headed window; stacks like the arrow loop (same joining), a sill at its foot. */
    public static final DeferredBlock<ArrowLoopBlock> WINDOW = block("rampart_window", ArrowLoopBlock::new,
            () -> stone().get().noOcclusion());
    /** The window with leaded glass lit from within: a lived-in room seen from outside at night. */
    public static final DeferredBlock<ArrowLoopBlock> WINDOW_LIT = block("rampart_window_lit", ArrowLoopBlock::new,
            () -> stone().get().noOcclusion().lightLevel(s -> 11));
    public static final DeferredBlock<SconceBlock> SCONCE = block("capital_sconce", SconceBlock::new,
            () -> Properties.of().mapColor(MapColor.METAL).strength(3.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.METAL)
                    .lightLevel(s -> 15).noOcclusion().noCollision());
    /** A gate's portcullis: oak bars bound with iron, iron spikes on the bottom course; worked by the windlass. */
    public static final DeferredBlock<PortcullisBlock> PORTCULLIS = block("capital_portcullis", PortcullisBlock::new,
            () -> Properties.of().mapColor(MapColor.WOOD).strength(5.0F, 12.0F).requiresCorrectToolForDrops().sound(SoundType.CHAIN).noOcclusion());
    public static final DeferredBlock<GateWinchBlock> GATE_WINCH = block("capital_gate_winch", GateWinchBlock::new,
            () -> Properties.of().mapColor(MapColor.WOOD).strength(3.0F, 6.0F).sound(SoundType.WOOD).noOcclusion());
    public static final Supplier<net.minecraft.world.level.block.entity.BlockEntityType<GateWinchBlockEntity>> GATE_WINCH_ENTITY =
            Mechanical.BLOCK_ENTITIES.register("capital_gate_winch",
                    () -> new net.minecraft.world.level.block.entity.BlockEntityType<>(GateWinchBlockEntity::new, GATE_WINCH.get()));
    public static final Supplier<net.minecraft.world.level.block.entity.BlockEntityType<PennantBlockEntity>> PENNANT_ENTITY =
            Mechanical.BLOCK_ENTITIES.register("capital_pennant",
                    () -> new net.minecraft.world.level.block.entity.BlockEntityType<>(PennantBlockEntity::new, PENNANT.get()));
    public static final Supplier<net.minecraft.world.level.block.entity.BlockEntityType<BannerBlockEntity>> BANNER_ENTITY =
            Mechanical.BLOCK_ENTITIES.register("capital_banner",
                    () -> new net.minecraft.world.level.block.entity.BlockEntityType<>(BannerBlockEntity::new, BANNER.get()));
    public static final DeferredBlock<CorbelBlock> CORBEL = block("rampart_corbel", CorbelBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<Block> SLATE = block("royal_slate", Block::new, slate());
    public static final DeferredBlock<SlabBlock> SLATE_SLAB = block("royal_slate_slab", SlabBlock::new, slate());
    public static final DeferredBlock<StairBlock> SLATE_STAIRS = block("royal_slate_stairs",
            p -> new StairBlock(SLATE.get().defaultBlockState(), p), slate());

    private static Supplier<Properties> arcane() {
        return () -> Properties.of().mapColor(MapColor.CLAY).strength(2.5F, 8.0F).requiresCorrectToolForDrops().sound(SoundType.CALCITE);
    }

    private static Supplier<Properties> arcaneTile() {
        return () -> Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE_TILES);
    }

    /** The Magic Guild: pale moon-white stone with a lilac cast (connected like the ashlar), dressed blocks of it, one with a runed silver fillet. */
    public static final DeferredBlock<AshlarBlock> ARCANE_ASHLAR = block("arcane_ashlar", AshlarBlock::new, arcane());
    public static final DeferredBlock<Block> ARCANE_DRESSED = block("arcane_dressed", Block::new, arcane());
    public static final DeferredBlock<SlabBlock> ARCANE_DRESSED_SLAB = block("arcane_dressed_slab", SlabBlock::new, arcane());
    public static final DeferredBlock<StairBlock> ARCANE_DRESSED_STAIRS = block("arcane_dressed_stairs",
            p -> new StairBlock(ARCANE_DRESSED.get().defaultBlockState(), p), arcane());
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> ARCANE_DRESSED_WALL = block("arcane_dressed_wall", net.minecraft.world.level.block.WallBlock::new, arcane());
    public static final DeferredBlock<Block> ARCANE_SILVERED = block("arcane_silvered", Block::new, arcane());
    /** The guild's windows: violet glass in silver cames, lit from within like the castle's. */
    public static final DeferredBlock<net.minecraft.world.level.block.IronBarsBlock> ARCANE_LEADED_PANE = block("arcane_leaded_pane", net.minecraft.world.level.block.IronBarsBlock::new,
            () -> Properties.of().strength(0.4F).sound(SoundType.GLASS).noOcclusion().lightLevel(s -> 12));
    /** The guild's violet roof tiles. */
    public static final DeferredBlock<Block> ARCANE_TILE = block("arcane_tile", Block::new, arcaneTile());
    public static final DeferredBlock<SlabBlock> ARCANE_TILE_SLAB = block("arcane_tile_slab", SlabBlock::new, arcaneTile());
    public static final DeferredBlock<StairBlock> ARCANE_TILE_STAIRS = block("arcane_tile_stairs",
            p -> new StairBlock(ARCANE_TILE.get().defaultBlockState(), p), arcaneTile());
    /** A full, opaque block of glowing violet crystal. */
    /** The guild's crystal: motes circle it, and now and then a spark climbs from it that is seen from afar (the great tower's point). */
    public static class CrystalBlock extends Block {
        public CrystalBlock(Properties p) {
            super(p);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (random.nextInt(2) == 0)
                level.addParticle(com.mechanical.people.StoneWatchers.orbit(0xC078FF), pos.getX() + 0.5, pos.getY() + 0.2 + random.nextDouble() * 0.8, pos.getZ() + 0.5,
                        0.75 + random.nextDouble() * 0.5, 0.01 + random.nextDouble() * 0.02, random.nextDouble() * Math.PI * 2);
            if (random.nextInt(6) == 0 && level.getBlockState(pos.above()).isAir())
                level.addAlwaysVisibleParticle(net.minecraft.core.particles.ParticleTypes.END_ROD, true, pos.getX() + 0.5 + (random.nextDouble() - 0.5) * 0.8, pos.getY() + 1.1,
                        pos.getZ() + 0.5 + (random.nextDouble() - 0.5) * 0.8, (random.nextDouble() - 0.5) * 0.02, 0.05 + random.nextDouble() * 0.05, (random.nextDouble() - 0.5) * 0.02);
        }
    }

    public static final DeferredBlock<CrystalBlock> ARCANE_CRYSTAL = block("arcane_crystal", CrystalBlock::new,
            () -> Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(1.5F).sound(SoundType.GLASS).lightLevel(s -> 15));

    private static Supplier<Properties> martial() {
        return () -> Properties.of().mapColor(MapColor.STONE).strength(2.5F, 8.0F).requiresCorrectToolForDrops().sound(SoundType.STONE);
    }

    private static Supplier<Properties> martialTile() {
        return () -> Properties.of().mapColor(MapColor.TERRACOTTA_RED).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE_TILES);
    }

    /** The Melee Guild: rough coursed rubble, cool grey with rust-warm stones (connected like the ashlar), cut blocks of paler stone, one bound with a riveted iron band. */
    public static final DeferredBlock<AshlarBlock> MARTIAL_RUBBLE = block("martial_rubble", AshlarBlock::new, martial());
    public static final DeferredBlock<AshlarBlock> MARTIAL_DRESSED = block("martial_dressed", AshlarBlock::new, martial());
    public static final DeferredBlock<SlabBlock> MARTIAL_DRESSED_SLAB = block("martial_dressed_slab", SlabBlock::new, martial());
    public static final DeferredBlock<StairBlock> MARTIAL_DRESSED_STAIRS = block("martial_dressed_stairs",
            p -> new StairBlock(MARTIAL_DRESSED.get().defaultBlockState(), p), martial());
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> MARTIAL_DRESSED_WALL = block("martial_dressed_wall", net.minecraft.world.level.block.WallBlock::new, martial());
    public static final DeferredBlock<Block> MARTIAL_BANDED = block("martial_banded", Block::new, martial());
    /** A plate of dark wrought iron: the guild's finials and straps. */
    public static final DeferredBlock<Block> MARTIAL_IRON = block("martial_iron", Block::new,
            () -> Properties.of().mapColor(MapColor.METAL).strength(5.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.METAL));
    /** Dark oak panelling with iron studs: the wainscot and the screens of the guild's lived-in rooms. */
    public static final DeferredBlock<Block> MARTIAL_PANEL = block("martial_panel", Block::new, wood(MapColor.COLOR_BROWN));
    /** The guild's windows: clear glass in lead lozenges behind an iron grille, lit from within like the castle's. */
    public static final DeferredBlock<net.minecraft.world.level.block.IronBarsBlock> MARTIAL_LEADED_PANE = block("martial_leaded_pane", net.minecraft.world.level.block.IronBarsBlock::new,
            () -> Properties.of().strength(0.4F).sound(SoundType.GLASS).noOcclusion().lightLevel(s -> 12));
    /** The guild's deep red-brown roof tiles. */
    public static final DeferredBlock<Block> MARTIAL_TILE = block("martial_tile", Block::new, martialTile());
    public static final DeferredBlock<SlabBlock> MARTIAL_TILE_SLAB = block("martial_tile_slab", SlabBlock::new, martialTile());
    public static final DeferredBlock<StairBlock> MARTIAL_TILE_STAIRS = block("martial_tile_stairs",
            p -> new StairBlock(MARTIAL_TILE.get().defaultBlockState(), p), martialTile());

    private static Supplier<Properties> sacred() {
        return () -> Properties.of().mapColor(MapColor.SAND).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE);
    }

    private static Supplier<Properties> sacredSlate() {
        return () -> Properties.of().mapColor(MapColor.COLOR_BLACK).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE_TILES);
    }

    private static Supplier<Properties> sacredGlass() {
        return () -> Properties.of().mapColor(MapColor.COLOR_RED).strength(0.4F).sound(SoundType.GLASS).noOcclusion().lightLevel(s -> 12);
    }

    /** The Cathedral: warm ivory limestone in tall courses with weathered darker ones between (connected like the ashlar), its cut stone, a moulded string course, the black plinth stone and the black slates. */
    public static final DeferredBlock<AshlarBlock> CATHEDRAL_ASHLAR = block("cathedral_ashlar", AshlarBlock::new, sacred());
    public static final DeferredBlock<Block> CATHEDRAL_DRESSED = block("cathedral_dressed", Block::new, sacred());
    public static final DeferredBlock<SlabBlock> CATHEDRAL_DRESSED_SLAB = block("cathedral_dressed_slab", SlabBlock::new, sacred());
    public static final DeferredBlock<StairBlock> CATHEDRAL_DRESSED_STAIRS = block("cathedral_dressed_stairs",
            p -> new StairBlock(CATHEDRAL_DRESSED.get().defaultBlockState(), p), sacred());
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> CATHEDRAL_DRESSED_WALL = block("cathedral_dressed_wall", net.minecraft.world.level.block.WallBlock::new, sacred());
    public static final DeferredBlock<Block> CATHEDRAL_BANDED = block("cathedral_banded", Block::new, sacred());
    public static final DeferredBlock<Block> CATHEDRAL_DARK = block("cathedral_dark", Block::new, sacredSlate());
    public static final DeferredBlock<SlabBlock> CATHEDRAL_DARK_SLAB = block("cathedral_dark_slab", SlabBlock::new, sacredSlate());
    public static final DeferredBlock<StairBlock> CATHEDRAL_DARK_STAIRS = block("cathedral_dark_stairs",
            p -> new StairBlock(CATHEDRAL_DARK.get().defaultBlockState(), p), sacredSlate());
    public static final DeferredBlock<Block> CATHEDRAL_SLATE = block("cathedral_slate", Block::new, sacredSlate());
    public static final DeferredBlock<SlabBlock> CATHEDRAL_SLATE_SLAB = block("cathedral_slate_slab", SlabBlock::new, sacredSlate());
    public static final DeferredBlock<StairBlock> CATHEDRAL_SLATE_STAIRS = block("cathedral_slate_stairs",
            p -> new StairBlock(CATHEDRAL_SLATE.get().defaultBlockState(), p), sacredSlate());
    /** Stone tracery with its glass, a thin plane in a window: {@link PlaneBlock#PART} picks the bar (mullion, arch sides, quatrefoil, transom, diagonals, a light's pointed head). */
    public static final DeferredBlock<PlaneBlock> CATHEDRAL_TRACERY = block("cathedral_tracery", PlaneBlock::new, () -> sacred().get().noOcclusion().lightLevel(s -> 8));
    /** The Cathedral's leaded glass, lit from within: deep crimson fields, ivory bands, amber eyes. */
    public static final DeferredBlock<PlaneBlock> CATHEDRAL_GLASS_CRIMSON = block("cathedral_glass_crimson", PlaneBlock::new, sacredGlass());
    public static final DeferredBlock<PlaneBlock> CATHEDRAL_GLASS_IVORY = block("cathedral_glass_ivory", PlaneBlock::new, sacredGlass());
    public static final DeferredBlock<PlaneBlock> CATHEDRAL_GLASS_AMBER = block("cathedral_glass_amber", PlaneBlock::new, sacredGlass());
    /** The belfries' slate louvres and the ridges' iron cresting. */
    public static final DeferredBlock<PlaneBlock> CATHEDRAL_LOUVRE = block("cathedral_louvre", PlaneBlock::new, () -> sacredSlate().get().noOcclusion());
    public static final DeferredBlock<PlaneBlock> CATHEDRAL_RAILING = block("cathedral_railing", PlaneBlock::new, () -> sacredSlate().get().noOcclusion().sound(SoundType.METAL));
    /** A leaf of the Cathedral's great doors, a plane of studded oak boards: {@link PlaneBlock#PART} 1 wears a strap hinge. They stand open. */
    public static final DeferredBlock<PlaneBlock> CATHEDRAL_DOOR = block("cathedral_door", PlaneBlock::new,
            () -> Properties.of().mapColor(MapColor.COLOR_BROWN).strength(3.0F).sound(SoundType.WOOD).noOcclusion());
    /** A voussoir of a pointed arch's head: the cube with the arch's curve cut out under it. {@link Facing#FACING} is the jamb's side; {@link ArchBlock#KIND} 0 a haunch (a block up in a block), 1 and 2 the lower and upper of a steep pair, 3 the point. */
    public static final DeferredBlock<ArchBlock> CATHEDRAL_ARCH = block("cathedral_arch", ArchBlock::new, () -> sacred().get().noOcclusion());
    /** A buttress's weathering: a sloped cap with a drip, {@link Facing#FACING} its high side (the wall's). */
    public static final DeferredBlock<WeatheringBlock> CATHEDRAL_WEATHERING = block("cathedral_weathering", WeatheringBlock::new, () -> sacred().get().noOcclusion());
    /** A clustered pier: {@link KindBlock#KIND} 0 its base, 1 its shafts, 2 its leafed capital. */
    public static final DeferredBlock<KindBlock> CATHEDRAL_PIER = block("cathedral_pier", KindBlock::new, sacred());
    /** The church floor: {@link KindBlock#KIND} 0 ivory, 1 black, 2 crimson tiles. */
    public static final DeferredBlock<KindBlock> CATHEDRAL_FLOOR = block("cathedral_floor", KindBlock::new, sacred());
    /** The crimson runner woven into the floor: {@link ArchBlock#KIND} 0 its field, 1 a border on the facing side, 2 on it and the side to its left, 3 on it and the far side. */
    public static final DeferredBlock<ArchBlock> CATHEDRAL_CARPET = block("cathedral_carpet", ArchBlock::new, sacred());
    /** The crossing's cut marbles round the sigil: kind 0 the ring's band, 1 a diagonal ray, 2 a ray pointing to facing, 3 a lozenge. */
    public static final DeferredBlock<ArchBlock> CATHEDRAL_INLAY = block("cathedral_inlay", ArchBlock::new, sacred());
    /** The close's paving, weathered out of doors: kind 0 ivory flags, 1 black flags (borders, bands), 2 ivory worn grey by feet. */
    public static final DeferredBlock<KindBlock> CATHEDRAL_PAVING = block("cathedral_paving", KindBlock::new, sacred());
    /** The close's walks, raked chippings of the ivory stone, and its bare trodden earth: both fray out over the soil beside them ({@link PathBlock}). */
    public static final DeferredBlock<PathBlock> CATHEDRAL_GRAVEL = block("cathedral_gravel", p -> new PathBlock(p, false),
            () -> Properties.of().mapColor(MapColor.SAND).strength(0.6F).sound(SoundType.GRAVEL));
    public static final DeferredBlock<PathBlock> CATHEDRAL_EARTH = block("cathedral_earth", p -> new PathBlock(p, true),
            () -> Properties.of().mapColor(MapColor.DIRT).strength(0.6F).sound(SoundType.GRAVEL));
    public static final DeferredBlock<Block> CATHEDRAL_RIB = block("cathedral_rib", Block::new, sacred());
    public static final DeferredBlock<Block> CATHEDRAL_BOSS = block("cathedral_boss", Block::new, sacred());
    /** A crocketed pinnacle two blocks tall: {@link KindBlock#KIND} 0 its foot, 1 its spirelet. */
    public static final DeferredBlock<KindBlock> CATHEDRAL_PINNACLE = block("cathedral_pinnacle", KindBlock::new, () -> sacred().get().noOcclusion());
    // shortcut: the gargoyle wears the corbel's outline, its own when players get to build with it
    public static final DeferredBlock<CorbelBlock> CATHEDRAL_GARGOYLE = block("cathedral_gargoyle", CorbelBlock::new, () -> sacredSlate().get().noOcclusion());
    public static final DeferredBlock<Block> CATHEDRAL_FINIAL = block("cathedral_finial", Block::new,
            () -> Properties.of().mapColor(MapColor.GOLD).strength(3.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.METAL).noOcclusion());
    /** The faith's sign, a flame standing in an arch open below: set in few places. */
    public static final DeferredBlock<Block> CATHEDRAL_SIGIL = block("cathedral_sigil", Block::new, sacred());

    private static Supplier<Properties> grove() {
        return () -> Properties.of().mapColor(MapColor.TERRACOTTA_CYAN).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE);
    }

    private static Supplier<Properties> groveRoof() {
        return () -> Properties.of().mapColor(MapColor.WARPED_NYLIUM).strength(3.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.COPPER);
    }

    /** The Temple, an old faith of grove and water: weathered grey-green stone in uneven courses (connected like the ashlar), the same stone mossy, and a cut block of it. */
    public static final DeferredBlock<AshlarBlock> TEMPLE_STONE = block("temple_stone", AshlarBlock::new, grove());
    public static final DeferredBlock<AshlarBlock> TEMPLE_STONE_MOSSY = block("temple_stone_mossy", AshlarBlock::new, grove());
    public static final DeferredBlock<Block> TEMPLE_DRESSED = block("temple_dressed", Block::new, grove());
    public static final DeferredBlock<SlabBlock> TEMPLE_DRESSED_SLAB = block("temple_dressed_slab", SlabBlock::new, grove());
    public static final DeferredBlock<StairBlock> TEMPLE_DRESSED_STAIRS = block("temple_dressed_stairs",
            p -> new StairBlock(TEMPLE_DRESSED.get().defaultBlockState(), p), grove());
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> TEMPLE_DRESSED_WALL = block("temple_dressed_wall", net.minecraft.world.level.block.WallBlock::new, grove());
    /** The grove's flags: {@link KindBlock#KIND} 0 weathered, 1 moss in the joints, 2 worn smooth by feet. */
    public static final DeferredBlock<KindBlock> TEMPLE_PAVING = block("temple_paving", KindBlock::new, grove());
    /** The grove's walks of river pebbles and its dark trodden earth: both fray out over the soil beside them ({@link PathBlock}). */
    public static final DeferredBlock<PathBlock> TEMPLE_GRAVEL = block("temple_gravel", p -> new PathBlock(p, false),
            () -> Properties.of().mapColor(MapColor.STONE).strength(0.6F).sound(SoundType.GRAVEL));
    public static final DeferredBlock<PathBlock> TEMPLE_EARTH = block("temple_earth", p -> new PathBlock(p, true),
            () -> Properties.of().mapColor(MapColor.PODZOL).strength(0.6F).sound(SoundType.GRAVEL));
    /** Leaf litter under the grove's trees, and the moss garden's ground: {@link KindBlock#KIND} 0 cushion moss, 1 tufted, 2 raked gravel. Plants stand on both. */
    public static final DeferredBlock<Block> TEMPLE_LITTER = block("temple_litter", Block::new, () -> Properties.of().mapColor(MapColor.PODZOL).strength(0.6F).sound(SoundType.ROOTED_DIRT));
    public static final DeferredBlock<KindBlock> TEMPLE_MOSS = block("temple_moss", KindBlock::new, () -> Properties.of().mapColor(MapColor.COLOR_GREEN).strength(0.6F).sound(SoundType.MOSS));
    /** The moss garden's raked gravel, its edge frayed over the moss ({@link PathBlock}); the great tree's bark, furrows along its axis, and the same mossed over. */
    public static final DeferredBlock<PathBlock> TEMPLE_RAKED = block("temple_raked", p -> new PathBlock(p, false),
            () -> Properties.of().mapColor(MapColor.STONE).strength(0.6F).sound(SoundType.GRAVEL));
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> TEMPLE_BARK = block("temple_bark",
            net.minecraft.world.level.block.RotatedPillarBlock::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<Block> TEMPLE_BARK_MOSSY = block("temple_bark_mossy", Block::new, wood(MapColor.COLOR_BROWN));
    /** Bronze roofing gone green: long sheets with standing seams down the slope. */
    public static final DeferredBlock<Block> TEMPLE_ROOF = block("temple_roof", Block::new, groveRoof());
    public static final DeferredBlock<SlabBlock> TEMPLE_ROOF_SLAB = block("temple_roof_slab", SlabBlock::new, groveRoof());
    public static final DeferredBlock<StairBlock> TEMPLE_ROOF_STAIRS = block("temple_roof_stairs",
            p -> new StairBlock(TEMPLE_ROOF.get().defaultBlockState(), p), groveRoof());
    /** Cast bronze, patina in its hollows: fittings and bowls. */
    public static final DeferredBlock<Block> TEMPLE_BRONZE = block("temple_bronze", Block::new,
            () -> Properties.of().mapColor(MapColor.TERRACOTTA_BROWN).strength(3.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.COPPER));
    /** The faith's sign, a leaf standing in a ring of bronze, on the four sides of a cut stone. */
    public static final DeferredBlock<Block> TEMPLE_SIGIL = block("temple_sigil", Block::new, grove());
    /** Heavy dark timber: a beam along its axis, boards, and a screen of crossed bars (a {@link PlaneBlock}). */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> TEMPLE_TIMBER = block("temple_timber",
            net.minecraft.world.level.block.RotatedPillarBlock::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<Block> TEMPLE_PLANKS = block("temple_planks", Block::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<SlabBlock> TEMPLE_PLANKS_SLAB = block("temple_planks_slab", SlabBlock::new, wood(MapColor.COLOR_BROWN));
    /** A carved timber post ten texels square: {@link KindBlock#KIND} 0 its foot in a bronze shoe, 1 its shaft, 2 its head, a bolster for the beam. */
    public static final DeferredBlock<KindBlock> TEMPLE_POST = block("temple_post", KindBlock::new, () -> wood(MapColor.COLOR_BROWN).get().noOcclusion());
    /** A stone column: {@link KindBlock#KIND} 0 its base, 1 a drum, 2 its capital. */
    public static final DeferredBlock<KindBlock> TEMPLE_COLUMN = block("temple_column", KindBlock::new, () -> grove().get().noOcclusion());
    /** A timber knee brace from a post up to a beam: {@link Facing#FACING} points away from the post. */
    public static final DeferredBlock<WeatheringBlock> TEMPLE_BRACKET = block("temple_bracket", WeatheringBlock::new, () -> wood(MapColor.COLOR_BROWN).get().noOcclusion());
    public static final DeferredBlock<PlaneBlock> TEMPLE_LATTICE = block("temple_lattice", PlaneBlock::new, () -> wood(MapColor.COLOR_BROWN).get().noOcclusion());
    /** A rill: cut stone with running water in a gutter in its top ({@link ChannelBlock}). noOcclusion: its gutter is open, so it must not darken or cull like a full cube. */
    public static final DeferredBlock<ChannelBlock> TEMPLE_CHANNEL = block("temple_channel", ChannelBlock::new, () -> grove().get().noOcclusion());
    /** A rounded stone a block high to step on across a pond; stands in water ({@link SteppingStoneBlock}). */
    public static final DeferredBlock<SteppingStoneBlock> TEMPLE_STEPPING_STONE = block("temple_stepping_stone", SteppingStoneBlock::new, () -> grove().get().noOcclusion());
    /** A standing stone: {@link KindBlock#KIND} 0 its foot, 1 its middle with the sign pecked into its north and south faces, 2 its uneven point. */
    public static final DeferredBlock<KindBlock> TEMPLE_MONOLITH = block("temple_monolith", KindBlock::new, () -> grove().get().noOcclusion());

    private static Supplier<Properties> learned() {
        return () -> Properties.of().mapColor(MapColor.SAND).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE);
    }

    private static Supplier<Properties> learnedSlate() {
        return () -> Properties.of().mapColor(MapColor.TERRACOTTA_CYAN).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.DEEPSLATE_TILES);
    }

    /** The Library, a house of learning: honey-coloured stone in even courses and panels of red-brown brick (both connected like the ashlar), and a cut block of the stone. */
    public static final DeferredBlock<AshlarBlock> LIBRARY_ASHLAR = block("library_ashlar", AshlarBlock::new, learned());
    public static final DeferredBlock<AshlarBlock> LIBRARY_BRICK = block("library_brick", AshlarBlock::new, learned());
    public static final DeferredBlock<Block> LIBRARY_DRESSED = block("library_dressed", Block::new, learned());
    public static final DeferredBlock<SlabBlock> LIBRARY_DRESSED_SLAB = block("library_dressed_slab", SlabBlock::new, learned());
    public static final DeferredBlock<StairBlock> LIBRARY_DRESSED_STAIRS = block("library_dressed_stairs",
            p -> new StairBlock(LIBRARY_DRESSED.get().defaultBlockState(), p), learned());
    public static final DeferredBlock<net.minecraft.world.level.block.WallBlock> LIBRARY_DRESSED_WALL = block("library_dressed_wall", net.minecraft.world.level.block.WallBlock::new, learned());
    /** A moulded string course, a dentilled cornice, and the lintel's carved open book: {@link KindBlock#KIND} 0 its left page, 1 its spine, 2 its right page. */
    public static final DeferredBlock<Block> LIBRARY_STRING = block("library_string", Block::new, learned());
    public static final DeferredBlock<Block> LIBRARY_CORNICE = block("library_cornice", Block::new, learned());
    public static final DeferredBlock<KindBlock> LIBRARY_SIGIL = block("library_sigil", KindBlock::new, learned());
    /** Grey-green roofing slates, and the copper of the ridge rolls and the lantern's cap, brown with green in its seams. */
    public static final DeferredBlock<Block> LIBRARY_SLATE = block("library_slate", Block::new, learnedSlate());
    public static final DeferredBlock<SlabBlock> LIBRARY_SLATE_SLAB = block("library_slate_slab", SlabBlock::new, learnedSlate());
    public static final DeferredBlock<StairBlock> LIBRARY_SLATE_STAIRS = block("library_slate_stairs",
            p -> new StairBlock(LIBRARY_SLATE.get().defaultBlockState(), p), learnedSlate());
    public static final DeferredBlock<Block> LIBRARY_COPPER = block("library_copper", Block::new,
            () -> Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(3.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.COPPER));
    public static final DeferredBlock<SlabBlock> LIBRARY_COPPER_SLAB = block("library_copper_slab", SlabBlock::new,
            () -> Properties.of().mapColor(MapColor.TERRACOTTA_ORANGE).strength(3.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.COPPER));
    /** Clear glass in small leaded squares, a thin plane: {@link PlaneBlock#PART} 0 plain, 1 with a few pale amber quarries, 2 with a roundel. */
    public static final DeferredBlock<PlaneBlock> LIBRARY_LEADED = block("library_leaded", PlaneBlock::new,
            () -> Properties.of().mapColor(MapColor.NONE).strength(0.3F).sound(SoundType.GLASS).noOcclusion());
    /** A stone of a round arch's head, the cube with the curve cut out under it ({@link RoundArchBlock}); the window head holds its glass under the curve. */
    public static final DeferredBlock<RoundArchBlock> LIBRARY_ARCH = block("library_arch", RoundArchBlock::new, () -> learned().get().noOcclusion());
    public static final DeferredBlock<RoundArchBlock> LIBRARY_WINDOW_HEAD = block("library_window_head", RoundArchBlock::new, () -> learned().get().noOcclusion());
    /** A gable's raking coping, {@link Facing#FACING} its low side; a sloped cap with a drip, facing its high side. */
    public static final DeferredBlock<WeatheringBlock> LIBRARY_RAKE = block("library_rake", WeatheringBlock::new, () -> learned().get().noOcclusion());
    public static final DeferredBlock<WeatheringBlock> LIBRARY_WEATHERING = block("library_weathering", WeatheringBlock::new, () -> learned().get().noOcclusion());
    /** A square pier with sunk panels and a round column: {@link KindBlock#KIND} 0 base, 1 shaft, 2 capital. */
    public static final DeferredBlock<KindBlock> LIBRARY_PIER = block("library_pier", KindBlock::new, learned());
    public static final DeferredBlock<PlinthBlock> LIBRARY_PLINTH = block("library_plinth", PlinthBlock::new, learned());
    public static final DeferredBlock<KindBlock> LIBRARY_COLUMN = block("library_column", KindBlock::new, () -> learned().get().noOcclusion());
    public static final DeferredBlock<Block> LIBRARY_FINIAL = block("library_finial", Block::new, () -> learned().get().noOcclusion());
    /** The floors: {@link KindBlock#KIND} 0 honey flags, 1 the same worn by feet, 2 a dark inset; oak parquet in herringbone; and the garden's fine gravel ({@link PathBlock}). */
    /** The Great Square's inlay (docs/capital-plan.md, "Great Square: bygget"): kind 0 pale limestone bands, 1 dark setts, 2 red sandstone. */
    public static final DeferredBlock<KindBlock> SQUARE_PAVING = block("square_paving", KindBlock::new, stone());
    // the Great Square's arcade stone, cut as the Library's in a pale grey limestone
    public static final DeferredBlock<AshlarBlock> SQUARE_ASHLAR = block("square_ashlar", AshlarBlock::new, stone());
    public static final DeferredBlock<Block> SQUARE_DRESSED = block("square_dressed", Block::new, stone());
    public static final DeferredBlock<SlabBlock> SQUARE_DRESSED_SLAB = block("square_dressed_slab", SlabBlock::new, stone());
    public static final DeferredBlock<KindBlock> SQUARE_COLUMN = block("square_column", KindBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<RoundArchBlock> SQUARE_ARCH = block("square_arch", RoundArchBlock::new, () -> stone().get().noOcclusion());
    /** The Market Hall (docs/capital-plan.md, "Market Hall: bygget"): rose sandstone cut as the Library's, oak shingles, grey oak, lime plaster and louvres. */
    public static final DeferredBlock<AshlarBlock> MARKET_STONE = block("market_stone", AshlarBlock::new, stone());
    public static final DeferredBlock<Block> MARKET_DRESSED = block("market_dressed", Block::new, stone());
    public static final DeferredBlock<SlabBlock> MARKET_DRESSED_SLAB = block("market_dressed_slab", SlabBlock::new, stone());
    public static final DeferredBlock<StairBlock> MARKET_DRESSED_STAIRS = block("market_dressed_stairs",
            p -> new StairBlock(MARKET_DRESSED.get().defaultBlockState(), p), stone());
    public static final DeferredBlock<Block> MARKET_STRING = block("market_string", Block::new, stone());
    public static final DeferredBlock<KindBlock> MARKET_COLUMN = block("market_column", KindBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<RoundArchBlock> MARKET_ARCH = block("market_arch", RoundArchBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<WeatheringBlock> MARKET_RAKE = block("market_rake", WeatheringBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<Block> MARKET_FINIAL = block("market_finial", Block::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<Block> MARKET_SHINGLE = block("market_shingle", Block::new, wood(MapColor.COLOR_GRAY));
    public static final DeferredBlock<SlabBlock> MARKET_SHINGLE_SLAB = block("market_shingle_slab", SlabBlock::new, wood(MapColor.COLOR_GRAY));
    public static final DeferredBlock<StairBlock> MARKET_SHINGLE_STAIRS = block("market_shingle_stairs",
            p -> new StairBlock(MARKET_SHINGLE.get().defaultBlockState(), p), wood(MapColor.COLOR_GRAY));
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> MARKET_BEAM = block("market_beam",
            net.minecraft.world.level.block.RotatedPillarBlock::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<Block> MARKET_PLANKS = block("market_planks", Block::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<SlabBlock> MARKET_PLANKS_SLAB = block("market_planks_slab", SlabBlock::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<StairBlock> MARKET_PLANKS_STAIRS = block("market_planks_stairs",
            p -> new StairBlock(MARKET_PLANKS.get().defaultBlockState(), p), wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<Block> MARKET_PLASTER = block("market_plaster", Block::new,
            () -> Properties.of().mapColor(MapColor.TERRACOTTA_WHITE).strength(1.5F, 4.0F).requiresCorrectToolForDrops().sound(SoundType.STONE));
    public static final DeferredBlock<Block> MARKET_LOUVRE = block("market_louvre", Block::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<WeatheringBlock> MARKET_BRACKET = block("market_bracket", WeatheringBlock::new, () -> wood(MapColor.COLOR_BROWN).get().noOcclusion());
    /** The East Craft Market's roof (docs/capital-plan.md, "East Craft Market: bygget"): russet oak shingles, three pictures at random. */
    public static final DeferredBlock<WeatheringBlock> EASTMARKET_VERGE = block("eastmarket_verge", WeatheringBlock::new, () -> wood(MapColor.TERRACOTTA_BROWN).get().noOcclusion());
    public static final DeferredBlock<Block> EASTMARKET_SHINGLE = block("eastmarket_shingle", Block::new, wood(MapColor.TERRACOTTA_BROWN));
    public static final DeferredBlock<SlabBlock> EASTMARKET_SHINGLE_SLAB = block("eastmarket_shingle_slab", SlabBlock::new, wood(MapColor.TERRACOTTA_BROWN));
    public static final DeferredBlock<StairBlock> EASTMARKET_SHINGLE_STAIRS = block("eastmarket_shingle_stairs",
            p -> new StairBlock(EASTMARKET_SHINGLE.get().defaultBlockState(), p), wood(MapColor.TERRACOTTA_BROWN));
    /**
     * The Bank (docs/capital-plan.md, "Bank: bygget"): dark rusticated granite and a smooth silver-grey granite cut as
     * the Library's, its dressed stone and cornice, a fluted column, arch stones, half slopes for the pediment's coping and
     * the lead roof ({@link RoundArchBlock#KIND} 0 the lower half, 1 the upper), lead, marble floors, a ceiling with parquet
     * on top and coffers under, walnut panelling, bronze window grilles and the forecourt's paving.
     */
    public static final DeferredBlock<AshlarBlock> BANK_RUSTIC = block("bank_rustic", AshlarBlock::new, stone());
    public static final DeferredBlock<AshlarBlock> BANK_STONE = block("bank_stone", AshlarBlock::new, stone());
    public static final DeferredBlock<Block> BANK_DRESSED = block("bank_dressed", Block::new, stone());
    public static final DeferredBlock<SlabBlock> BANK_DRESSED_SLAB = block("bank_dressed_slab", SlabBlock::new, stone());
    public static final DeferredBlock<StairBlock> BANK_DRESSED_STAIRS = block("bank_dressed_stairs",
            p -> new StairBlock(BANK_DRESSED.get().defaultBlockState(), p), stone());
    public static final DeferredBlock<Block> BANK_CORNICE = block("bank_cornice", Block::new, stone());
    public static final DeferredBlock<KindBlock> BANK_COLUMN = block("bank_column", KindBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<RoundArchBlock> BANK_ARCH = block("bank_arch", RoundArchBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<RoundArchBlock> BANK_RAKE = block("bank_rake", RoundArchBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<Block> BANK_LEAD = block("bank_lead", Block::new,
            () -> Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1.5F, 4.0F).requiresCorrectToolForDrops().sound(SoundType.METAL));
    public static final DeferredBlock<SlabBlock> BANK_LEAD_SLAB = block("bank_lead_slab", SlabBlock::new,
            () -> Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1.5F, 4.0F).requiresCorrectToolForDrops().sound(SoundType.METAL));
    public static final DeferredBlock<RoundArchBlock> BANK_LEAD_SLOPE = block("bank_lead_slope", RoundArchBlock::new,
            () -> Properties.of().mapColor(MapColor.COLOR_GRAY).strength(1.5F, 4.0F).requiresCorrectToolForDrops().sound(SoundType.METAL).noOcclusion());
    public static final DeferredBlock<KindBlock> BANK_MARBLE = block("bank_marble", KindBlock::new, stone());
    public static final DeferredBlock<Block> BANK_CEILING = block("bank_ceiling", Block::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<Block> BANK_PANEL = block("bank_panel", Block::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<PlaneBlock> BANK_GRILLE = block("bank_grille", PlaneBlock::new,
            () -> Properties.of().mapColor(MapColor.METAL).strength(3.0F).sound(SoundType.METAL).noOcclusion());
    public static final DeferredBlock<KindBlock> BANK_PAVING = block("bank_paving", KindBlock::new, stone());
    /**
     * The Order Hall (docs/capital-plan.md, "Order Hall: bygget"): rust-brown ironstone cut as the Library's ashlar, buff
     * sandstone dressings, round-arch stones, a black-and-white timber frame in 4 x 4 bays (as {@link TimberFrameBlock}),
     * black oak beams, lime plaster, the hall's floor (0 pale flag, 1 dark border flag, 2 oak boards) and oak boards.
     */
    public static final DeferredBlock<AshlarBlock> ORDER_STONE = block("order_stone", AshlarBlock::new, stone());
    public static final DeferredBlock<Block> ORDER_DRESSED = block("order_dressed", Block::new, stone());
    public static final DeferredBlock<SlabBlock> ORDER_DRESSED_SLAB = block("order_dressed_slab", SlabBlock::new, stone());
    public static final DeferredBlock<StairBlock> ORDER_DRESSED_STAIRS = block("order_dressed_stairs",
            p -> new StairBlock(ORDER_DRESSED.get().defaultBlockState(), p), stone());
    public static final DeferredBlock<RoundArchBlock> ORDER_ARCH = block("order_arch", RoundArchBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<TimberFrameBlock> ORDER_FRAME = block("order_frame", TimberFrameBlock::new, wood(MapColor.SNOW));
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> ORDER_BEAM = block("order_beam",
            net.minecraft.world.level.block.RotatedPillarBlock::new, wood(MapColor.COLOR_BLACK));
    public static final DeferredBlock<Block> ORDER_PLASTER = block("order_plaster", Block::new,
            () -> Properties.of().mapColor(MapColor.SNOW).strength(1.5F, 4.0F).requiresCorrectToolForDrops().sound(SoundType.STONE));
    public static final DeferredBlock<RoundArchBlock> ORDER_BARGE = block("order_barge", RoundArchBlock::new, () -> wood(MapColor.COLOR_BLACK).get().noOcclusion());
    public static final DeferredBlock<KindBlock> ORDER_FLOOR = block("order_floor", KindBlock::new, stone());
    public static final DeferredBlock<Block> ORDER_PLANKS = block("order_planks", Block::new, wood(MapColor.WOOD));
    public static final DeferredBlock<SlabBlock> ORDER_PLANKS_SLAB = block("order_planks_slab", SlabBlock::new, wood(MapColor.WOOD));
    /**
     * The Arena (docs/capital-plan.md, "Arena: bygget"): weathered travertine, pale dressed limestone (+ slab, stairs),
     * sand (0 raked, 1 trampled, 2 fresh), paving (0 travertine flag, 1 dark setts, 2 limestone band), round arch stones
     * four and two wide, and the curve stones ({@link CurveBlock}) of the round walls, tiers and benches.
     */
    public static final DeferredBlock<Block> ARENA_TRAVERTINE = block("arena_travertine", Block::new, stone());
    public static final DeferredBlock<Block> ARENA_DRESSED = block("arena_dressed", Block::new, stone());
    public static final DeferredBlock<SlabBlock> ARENA_DRESSED_SLAB = block("arena_dressed_slab", SlabBlock::new, stone());
    public static final DeferredBlock<StairBlock> ARENA_DRESSED_STAIRS = block("arena_dressed_stairs",
            p -> new StairBlock(ARENA_DRESSED.get().defaultBlockState(), p), stone());
    public static final DeferredBlock<KindBlock> ARENA_SAND = block("arena_sand", KindBlock::new,
            () -> Properties.of().mapColor(MapColor.SAND).strength(0.6F).sound(SoundType.SAND));
    public static final DeferredBlock<KindBlock> ARENA_PAVING = block("arena_paving", KindBlock::new, stone());
    public static final DeferredBlock<RoundArchBlock> ARENA_ARCH = block("arena_arch", RoundArchBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<CurveBlock> ARENA_CURVE = block("arena_curve", CurveBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<ProfiledCurveBlock> ARENA_CURVE_DRESSED = block("arena_curve_dressed", ProfiledCurveBlock::new, () -> stone().get().noOcclusion());
    public static final DeferredBlock<BenchCurveBlock> ARENA_BENCH = block("arena_bench", BenchCurveBlock::new, () -> wood(MapColor.COLOR_BROWN).get().noOcclusion());
    /** The slum (docs/capital-plan.md, "Slum: bygget"): weathered boards (kind 0 grey boards on end, 1 a window boarded up, 2 tarred boards). */
    public static final DeferredBlock<KindBlock> SLUM_BOARDS = block("slum_boards", KindBlock::new, wood(MapColor.COLOR_GRAY));
    public static final DeferredBlock<KindBlock> LIBRARY_PAVING = block("library_paving", KindBlock::new, learned());
    public static final DeferredBlock<Block> LIBRARY_PARQUET = block("library_parquet", Block::new, wood(MapColor.WOOD));
    public static final DeferredBlock<PathBlock> LIBRARY_GRAVEL = block("library_gravel", p -> new PathBlock(p, false),
            () -> Properties.of().mapColor(MapColor.SAND).strength(0.6F).sound(SoundType.GRAVEL));
    /** Dark oak: a beam along its axis, boards, wall panelling, a knee brace ({@link Facing#FACING} away from its post) and a turned balustrade (a {@link PlaneBlock}). */
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> LIBRARY_BEAM = block("library_beam",
            net.minecraft.world.level.block.RotatedPillarBlock::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<Block> LIBRARY_PLANKS = block("library_planks", Block::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<SlabBlock> LIBRARY_PLANKS_SLAB = block("library_planks_slab", SlabBlock::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<StairBlock> LIBRARY_PLANKS_STAIRS = block("library_planks_stairs",
            p -> new StairBlock(LIBRARY_PLANKS.get().defaultBlockState(), p), wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<Block> LIBRARY_PANEL = block("library_panel", Block::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<WeatheringBlock> LIBRARY_BRACKET = block("library_bracket", WeatheringBlock::new, () -> wood(MapColor.COLOR_BROWN).get().noOcclusion());
    public static final DeferredBlock<PlaneBlock> LIBRARY_BALUSTRADE = block("library_balustrade", PlaneBlock::new, () -> wood(MapColor.COLOR_BROWN).get().noOcclusion());
    /** A built-in bookcase a block deep, books on the side it faces and on its back: {@link ArchBlock#KIND} 0 two shelves, 1 a shelf over the plinth, 2 a shelf under the cornice, 3 both. */
    public static final DeferredBlock<ArchBlock> LIBRARY_SHELF = block("library_shelf", ArchBlock::new, wood(MapColor.COLOR_BROWN));
    /** A brass armillary sphere on the lantern's cap: {@link KindBlock#KIND} 0 its stem, 1 its rings. */
    public static final DeferredBlock<KindBlock> LIBRARY_ARMILLARY = block("library_armillary", KindBlock::new,
            () -> Properties.of().mapColor(MapColor.GOLD).strength(3.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.METAL).noOcclusion());

    /** The bark of the trees on the Magic Guild's hill: pale silver with veins of violet light, the same on every face (trunk and limb alike). */
    public static final DeferredBlock<Block> MOONWOOD = block("moonwood", Block::new,
            () -> Properties.of().mapColor(MapColor.QUARTZ).strength(2.0F).sound(SoundType.CHERRY_WOOD).ignitedByLava().lightLevel(s -> 3));

    /** Those trees' leaves: violet, faintly alight, and letting fall motes of light now and then (the blossoming ones more, and brighter). */
    public static class MoonLeaves extends Block {
        private final int rarity, rgb;

        public MoonLeaves(Properties p, int rarity, int rgb) {
            super(p);
            this.rarity = rarity;
            this.rgb = rgb;
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (random.nextInt(rarity) != 0 || !level.getBlockState(pos.below()).isAir()) return;
            level.addParticle(com.mechanical.people.StoneWatchers.mote(rgb), pos.getX() + random.nextDouble(), pos.getY() - 0.05, pos.getZ() + random.nextDouble(),
                    (random.nextDouble() - 0.5) * 0.02, -0.02 - random.nextDouble() * 0.03, (random.nextDouble() - 0.5) * 0.02);
        }
    }

    private static Supplier<Properties> moonLeaves(int light) {
        return () -> Properties.of().mapColor(MapColor.COLOR_PURPLE).strength(0.2F).sound(SoundType.CHERRY_LEAVES).noOcclusion().ignitedByLava()
                .isSuffocating((s, l, p) -> false).isRedstoneConductor((s, l, p) -> false).lightLevel(s -> light);
    }

    public static final DeferredBlock<MoonLeaves> MOONLEAF = block("moonleaf", p -> new MoonLeaves(p, 40, 0xC89BFF), moonLeaves(5));
    public static final DeferredBlock<MoonLeaves> MOONLEAF_BLOOM = block("moonleaf_bloom", p -> new MoonLeaves(p, 10, 0xFFE9B4), moonLeaves(11));

    // ---------------------------------------------------------------- the houses (draw_capital_houses.py, gen_capital_houses.py)

    private static Supplier<Properties> wood(MapColor c) {
        return () -> Properties.of().mapColor(c).strength(2.0F, 3.0F).sound(SoundType.WOOD);
    }

    private static Supplier<Properties> clay(MapColor c) {
        return () -> Properties.of().mapColor(c).strength(1.5F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.MUD_BRICKS);
    }

    /** Lime plaster in a dark oak frame: one block of a 4 x 4 bay ({@link TimberFrameBlock}). */
    public static final DeferredBlock<TimberFrameBlock> TIMBER_FRAME = block("capital_timber_frame", TimberFrameBlock::new, wood(MapColor.TERRACOTTA_WHITE));
    /** The frame in each limewash: white, ochre, rose, sage; the slum's grimy grey and patched yellow (4, 5). */
    public static final List<DeferredBlock<TimberFrameBlock>> TIMBER_FRAMES = List.of(TIMBER_FRAME,
            block("capital_timber_frame_ochre", TimberFrameBlock::new, wood(MapColor.SAND)),
            block("capital_timber_frame_rose", TimberFrameBlock::new, wood(MapColor.TERRACOTTA_PINK)),
            block("capital_timber_frame_sage", TimberFrameBlock::new, wood(MapColor.TERRACOTTA_LIGHT_GREEN)),
            block("capital_timber_frame_grimy", TimberFrameBlock::new, wood(MapColor.TERRACOTTA_LIGHT_GRAY)),
            block("capital_timber_frame_patched", TimberFrameBlock::new, wood(MapColor.TERRACOTTA_YELLOW)));
    /** A chimney's top: bricks under an oversailing band, two terracotta pots, smoke rising from them. */
    public static final DeferredBlock<ChimneyPotBlock> CHIMNEY_POT = block("capital_chimney_pot", ChimneyPotBlock::new,
            () -> Properties.of().mapColor(MapColor.COLOR_RED).strength(2.0F, 6.0F).requiresCorrectToolForDrops().sound(SoundType.STONE).noOcclusion());
    public static final DeferredBlock<net.minecraft.world.level.block.RotatedPillarBlock> BEAM = block("capital_beam",
            net.minecraft.world.level.block.RotatedPillarBlock::new, wood(MapColor.COLOR_BROWN));
    public static final DeferredBlock<CasementBlock> CASEMENT = block("capital_casement", CasementBlock::new, () -> wood(MapColor.COLOR_BROWN).get().noOcclusion());
    public static final DeferredBlock<CasementBlock> CASEMENT_LIT = block("capital_casement_lit", CasementBlock::new,
            () -> wood(MapColor.COLOR_BROWN).get().noOcclusion().lightLevel(s -> 10));

    /** Plain panes in a cross frame, to be looked out of (Eldrin's house). */
    public static final DeferredBlock<CasementBlock> CASEMENT_CLEAR = block("capital_casement_clear", CasementBlock::new,
            () -> wood(MapColor.COLOR_BROWN).get().noOcclusion());

    /** Clay roof tiles: block, slab, stairs, per colour. */
    public record Tiles(DeferredBlock<Block> full, DeferredBlock<SlabBlock> slab, DeferredBlock<StairBlock> stairs) {
        static Tiles of(String colour, MapColor map) {
            String n = "capital_roof_tiles_" + colour;
            DeferredBlock<Block> full = block(n, Block::new, clay(map));
            return new Tiles(full, block(n + "_slab", SlabBlock::new, clay(map)),
                    block(n + "_stairs", p -> new StairBlock(full.get().defaultBlockState(), p), clay(map)));
        }
    }

    public static final Tiles RED_TILES = Tiles.of("red", MapColor.TERRACOTTA_RED), UMBER_TILES = Tiles.of("umber", MapColor.TERRACOTTA_BROWN),
            GREEN_TILES = Tiles.of("green", MapColor.TERRACOTTA_GREEN);

    /**
     * One block of a timber-framed bay 4 blocks wide and 4 high: {@link #PATTERN} picks the bay's bracing (0 a V under a
     * rail, 1 the window bay, 2 curved braces), {@link #U} the block along the wall (+x for axis x, +z for axis z) and
     * {@link #V} the row down from the top plate. Its faces along the wall show that block of the bay's picture.
     */
    public static class TimberFrameBlock extends Block {
        public static final IntegerProperty PATTERN = IntegerProperty.create("pattern", 0, 2);
        public static final IntegerProperty U = IntegerProperty.create("u", 0, 3), V = IntegerProperty.create("v", 0, 3);
        public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;

        public TimberFrameBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(PATTERN, 0).setValue(U, 0).setValue(V, 0).setValue(AXIS, Direction.Axis.X));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(PATTERN, U, V, AXIS);
        }

        /** Block (u, v) of a bay of pattern p in a wall along axis a, white. */
        public static BlockState of(int p, int u, int v, Direction.Axis a) {
            return of(0, p, u, v, a);
        }

        /** Block (u, v) of a bay of pattern p in a wall along axis a, in limewash tint (0 white, 1 ochre, 2 rose, 3 sage). */
        public static BlockState of(int tint, int p, int u, int v, Direction.Axis a) {
            return TIMBER_FRAMES.get(tint).get().defaultBlockState().setValue(PATTERN, p).setValue(U, Math.floorMod(u, 4)).setValue(V, Math.floorMod(v, 4)).setValue(AXIS, a);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockPos at = context.getClickedPos();
            Direction.Axis a = context.getHorizontalDirection().getClockWise().getAxis();
            return of(0, a == Direction.Axis.X ? at.getX() : at.getZ(), 3 - Math.floorMod(at.getY(), 4), a);
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90
                    ? state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X) : state;
        }
    }

    /** A chimney's top whose pots smoke like a campfire, seen from afar. */
    public static class ChimneyPotBlock extends Block {
        public ChimneyPotBlock(Properties p) {
            super(p);
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            if (random.nextInt(3) != 0) return;
            boolean second = random.nextBoolean();
            double x = pos.getX() + (second ? 11 : 5) / 16.0, z = pos.getZ() + (second ? 10 : 5) / 16.0, y = pos.getY() + (second ? 21 : 22) / 16.0;
            level.addAlwaysVisibleParticle(net.minecraft.core.particles.ParticleTypes.CAMPFIRE_COSY_SMOKE, true, x + random.nextDouble() * 0.1 - 0.05, y,
                    z + random.nextDouble() * 0.1 - 0.05, 0, 0.07, 0);
        }
    }

    /** A cross window two blocks high, leaded casements set back in the wall, facing out; its sill stands out under it. */
    public static class CasementBlock extends Facing {
        public static final EnumProperty<net.minecraft.world.level.block.state.properties.DoubleBlockHalf> HALF = BlockStateProperties.DOUBLE_BLOCK_HALF;

        public CasementBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, HALF);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }
    }

    /** Street paving (draw_capital_paving.py): fan setts for the main streets, cobbles for the rest, flagstones for squares. */
    public enum Paving { FAN, COBBLE, FLAG }

    /** Plain, worn (a street's middle) and mossy (its edges) of each paving, by {@link Paving} then wear. */
    public static final List<List<DeferredBlock<PavingBlock>>> PAVING = java.util.Arrays.stream(Paving.values())
            .map(k -> java.util.stream.Stream.of("", "_worn", "_mossy")
                    .map(v -> block("capital_paving_" + k.name().toLowerCase(java.util.Locale.ROOT) + v, PavingBlock::new, stone())).toList())
            .toList();

    /** The paving of kind k and wear w (0 plain, 1 worn, 2 mossy), set for where it lies. */
    public static BlockState paving(Paving k, int w, BlockPos pos) {
        return PavingBlock.at(PAVING.get(k.ordinal()).get(w).get().defaultBlockState(), pos);
    }

    /** Fan sett slabs (plain, worn, mossy) for the main streets' ramps between terraces, set like the paving so the stones run on. */
    public static final List<DeferredBlock<PavingSlabBlock>> FAN_SLABS = java.util.stream.Stream.of("", "_worn", "_mossy")
            .map(v -> block("capital_paving_fan" + v + "_slab", PavingSlabBlock::new, stone())).toList();

    /** Cobble slabs (plain, worn, mossy): the bridges' humps and slopes on ordinary streets. */
    public static final List<DeferredBlock<PavingSlabBlock>> COBBLE_SLABS = java.util.stream.Stream.of("", "_worn", "_mossy")
            .map(v -> block("capital_paving_cobble" + v + "_slab", PavingSlabBlock::new, stone())).toList();

    /** A bottom fan sett slab of wear w (0 plain, 1 worn, 2 mossy), set for where it lies. */
    public static BlockState fanSlab(int w, BlockPos pos) {
        return PavingBlock.at(FAN_SLABS.get(w).get().defaultBlockState(), pos);
    }

    /** A bottom slab of paving k (fan setts or cobbles) of wear w, set for where it lies. */
    public static BlockState pavingSlab(Paving k, int w, BlockPos pos) {
        return k == Paving.COBBLE ? PavingBlock.at(COBBLE_SLABS.get(w).get().defaultBlockState(), pos) : fanSlab(w, pos);
    }

    public static void init() { // loads the class, so the blocks are registered in time
        CapitalFurniture.init();
        FurnitureUse.init();
    }

    /**
     * Big ashlar: its place in an 8 x 8 x 8 pattern ({@link #PX}, {@link #PY}, {@link #PZ}) picks which part of one
     * 128 x 128 picture each side shows, so the stones run on across neighbours. The place follows the block's position
     * whenever it is placed (by a player, a command or {@link #at}).
     */
    /** A big open fire in a wrought-iron bowl: flames and sparks rising, smoke drifting off, a crackle now and then. */
    public static class BrazierBlock extends Block {
        private static final VoxelShape SHAPE = Block.box(1, 0, 1, 15, 12, 15);

        public BrazierBlock(Properties p) {
            super(p);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            double x = pos.getX() + 0.5, y = pos.getY() + 0.7, z = pos.getZ() + 0.5;
            for (int i = 0; i < 2; i++)
                level.addParticle(net.minecraft.core.particles.ParticleTypes.FLAME, x + (random.nextDouble() - 0.5) * 0.6, y + random.nextDouble() * 0.5,
                        z + (random.nextDouble() - 0.5) * 0.6, 0, 0.03 + random.nextDouble() * 0.04, 0);
            if (random.nextInt(3) == 0)
                level.addParticle(net.minecraft.core.particles.ParticleTypes.LARGE_SMOKE, x + (random.nextDouble() - 0.5) * 0.4, pos.getY() + 1.8,
                        z + (random.nextDouble() - 0.5) * 0.4, 0, 0.05, 0);
            if (random.nextInt(6) == 0)
                level.addParticle(net.minecraft.core.particles.ParticleTypes.LAVA, x, y, z, 0, 0, 0);
            if (random.nextInt(12) == 0)
                level.playLocalSound(x, y, z, net.minecraft.sounds.SoundEvents.CAMPFIRE_CRACKLE, net.minecraft.sounds.SoundSource.BLOCKS,
                        0.8F + random.nextFloat(), 0.6F + random.nextFloat() * 0.6F, false);
        }
    }

    public static class AshlarBlock extends Block {
        public static final IntegerProperty PX = IntegerProperty.create("px", 0, 7);
        public static final IntegerProperty PY = IntegerProperty.create("py", 0, 7);
        public static final IntegerProperty PZ = IntegerProperty.create("pz", 0, 7);

        public AshlarBlock(Properties p) {
            super(p);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(PX, PY, PZ);
        }

        public static BlockState at(BlockState state, BlockPos pos) {
            return state.setValue(PX, Math.floorMod(pos.getX(), 8)).setValue(PY, Math.floorMod(pos.getY(), 8)).setValue(PZ, Math.floorMod(pos.getZ(), 8));
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return at(defaultBlockState(), context.getClickedPos());
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
            super.onPlace(state, level, pos, oldState, movedByPiston);
            BlockState right = at(state, pos);
            if (right != state) level.setBlock(pos, right, Block.UPDATE_CLIENTS); // set by /setblock, /fill or a piston
        }
    }

    /**
     * Ground that joins what lies round it: toward a side where soil lies level with it under open air its top frays out
     * over that soil (north, east, south, west), and where two of its own meet at a corner the soil pokes into, it fills
     * that corner (the diagonals). Toward its own kind, a kerb, a wall or a drop its edge is plain. The earth joins the
     * gravel as its own kind, so only the gravel frays where they meet.
     */
    public static class PathBlock extends Block {
        public static final BooleanProperty NORTH = BlockStateProperties.NORTH, EAST = BlockStateProperties.EAST, SOUTH = BlockStateProperties.SOUTH, WEST = BlockStateProperties.WEST;
        public static final BooleanProperty NE = BooleanProperty.create("north_east"), SE = BooleanProperty.create("south_east"), SW = BooleanProperty.create("south_west"),
                NW = BooleanProperty.create("north_west");
        /** What lies at a block beside a path block: its own kind, soil with its top in the open, or anything else. */
        public static final int OWN = 0, SOIL = 1, OTHER = 2;
        private final boolean joinsAll;

        /** What lies dx east and dz south of a path block (see {@link #OWN}). */
        public interface Around {
            int at(int dx, int dz);
        }

        public PathBlock(Properties p, boolean joinsAll) {
            super(p);
            this.joinsAll = joinsAll;
            registerDefaultState(joined(stateDefinition.any(), (dx, dz) -> OWN));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(NORTH, EAST, SOUTH, WEST, NE, SE, SW, NW);
        }

        public static BlockState joined(BlockState state, Around a) {
            int n = a.at(0, -1), e = a.at(1, 0), s = a.at(0, 1), w = a.at(-1, 0);
            return state.setValue(NORTH, n == SOIL).setValue(EAST, e == SOIL).setValue(SOUTH, s == SOIL).setValue(WEST, w == SOIL)
                    .setValue(NE, n == OWN && e == OWN && a.at(1, -1) == SOIL).setValue(SE, s == OWN && e == OWN && a.at(1, 1) == SOIL)
                    .setValue(SW, s == OWN && w == OWN && a.at(-1, 1) == SOIL).setValue(NW, n == OWN && w == OWN && a.at(-1, -1) == SOIL);
        }

        /** Whether this block treats {@code other} as its own kind. */
        public boolean joins(Block other) {
            return other == this || joinsAll && other instanceof PathBlock;
        }

        // shortcut: a change at a diagonal neighbour or over a neighbour tells no one, so that corner stays as it was until a side neighbour changes
        public BlockState joined(BlockState state, BlockGetter level, BlockPos pos) {
            return joined(state, (dx, dz) -> {
                BlockPos q = pos.offset(dx, 0, dz);
                BlockState there = level.getBlockState(q);
                if (joins(there.getBlock())) return OWN;
                return there.is(net.minecraft.tags.BlockTags.DIRT) && there.isCollisionShapeFullBlock(level, q) && !level.getBlockState(q.above()).isSolidRender() ? SOIL : OTHER;
            });
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return joined(defaultBlockState(), context.getLevel(), context.getClickedPos());
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction toNeighbour,
                BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
            return toNeighbour.getAxis() == Direction.Axis.Y ? state : joined(state, level, pos);
        }
    }

    /** Paving whose top shows its part of an 8 x 8 block picture, chosen by where it lies (like {@link AshlarBlock}). */
    public static class PavingBlock extends Block {
        public static final IntegerProperty PX = AshlarBlock.PX, PZ = AshlarBlock.PZ;

        public PavingBlock(Properties p) {
            super(p);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(PX, PZ);
        }

        public static BlockState at(BlockState state, BlockPos pos) {
            return state.setValue(PX, Math.floorMod(pos.getX(), 8)).setValue(PZ, Math.floorMod(pos.getZ(), 8));
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return at(defaultBlockState(), context.getClickedPos());
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
            super.onPlace(state, level, pos, oldState, movedByPiston);
            BlockState right = at(state, pos);
            if (right != state) level.setBlock(pos, right, Block.UPDATE_CLIENTS);
        }
    }

    /** A paving slab: its top shows its part of the paving's 8 x 8 block picture, like {@link PavingBlock}. */
    public static class PavingSlabBlock extends SlabBlock {
        public PavingSlabBlock(Properties p) {
            super(p);
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            super.createBlockStateDefinition(builder);
            builder.add(PavingBlock.PX, PavingBlock.PZ);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            BlockState s = super.getStateForPlacement(context);
            return s == null ? null : PavingBlock.at(s, context.getClickedPos());
        }

        @Override
        protected void onPlace(BlockState state, Level level, BlockPos pos, BlockState oldState, boolean movedByPiston) {
            super.onPlace(state, level, pos, oldState, movedByPiston);
            BlockState right = PavingBlock.at(state, pos);
            if (right != state) level.setBlock(pos, right, Block.UPDATE_CLIENTS);
        }
    }

    /** A block that faces out from the wall: its model is made facing north and turned. */
    public abstract static class Facing extends Block {
        public static final EnumProperty<Direction> FACING = BlockStateProperties.HORIZONTAL_FACING;

        Facing(Properties p) {
            super(p);
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return state.setValue(FACING, rotation.rotate(state.getValue(FACING)));
        }

        @Override
        protected BlockState mirror(BlockState state, Mirror mirror) {
            return state.rotate(mirror.getRotation(state.getValue(FACING)));
        }
    }

    /**
     * A merlon of the battlements. Joined to merlons beside it along the wall ({@link #POS} on its clockwise side,
     * {@link #NEG} on the other) it shares one long cap stone, which overhangs only at the free ends, and the dressed
     * corner margins show only there; {@link #TOP} when no merlon stands on it (it then wears the cap). Faces out the
     * way the player looks when placing it.
     */
    public static class MerlonBlock extends Facing {
        public static final BooleanProperty POS = BooleanProperty.create("pos");
        public static final BooleanProperty NEG = BooleanProperty.create("neg");
        public static final BooleanProperty TOP = BooleanProperty.create("top");

        public MerlonBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(POS, false).setValue(NEG, false).setValue(TOP, true));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, POS, NEG, TOP);
        }

        public static BlockState joined(BlockState state, BlockGetter level, BlockPos pos) {
            Direction f = state.getValue(FACING);
            return state.setValue(POS, alongside(level.getBlockState(pos.relative(f.getClockWise())), f))
                    .setValue(NEG, alongside(level.getBlockState(pos.relative(f.getCounterClockWise())), f))
                    .setValue(TOP, !level.getBlockState(pos.above()).is(state.getBlock()));
        }

        private static boolean alongside(BlockState other, Direction f) {
            return other.getBlock() instanceof MerlonBlock && other.getValue(FACING).getAxis() == f.getAxis();
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return joined(defaultBlockState().setValue(FACING, context.getHorizontalDirection()), context.getLevel(), context.getClickedPos());
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction toNeighbour,
                BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
            return joined(state, level, pos);
        }
    }

    public enum LoopPart implements StringRepresentable {
        SINGLE, BOTTOM, MIDDLE, TOP;

        @Override
        public String getSerializedName() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    /**
     * An arrow loop, open right through the wall and splayed wide inside. Loops stacked on each other with the same
     * facing join into one tall slit ({@link #PART}): a round end at the foot and the head, a cross slit between.
     */
    public static class ArrowLoopBlock extends Facing {
        public static final EnumProperty<LoopPart> PART = EnumProperty.create("part", LoopPart.class);

        public ArrowLoopBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(PART, LoopPart.SINGLE));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, PART);
        }

        public static BlockState joined(BlockState state, BlockGetter level, BlockPos pos) {
            boolean below = same(state, level.getBlockState(pos.below())), above = same(state, level.getBlockState(pos.above()));
            return state.setValue(PART, below && above ? LoopPart.MIDDLE : below ? LoopPart.TOP : above ? LoopPart.BOTTOM : LoopPart.SINGLE);
        }

        private static boolean same(BlockState state, BlockState other) {
            return other.is(state.getBlock()) && other.getValue(FACING) == state.getValue(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return joined(defaultBlockState().setValue(FACING, context.getHorizontalDirection()), context.getLevel(), context.getClickedPos());
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction toNeighbour,
                BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
            return toNeighbour.getAxis() == Direction.Axis.Y ? joined(state, level, pos) : state;
        }
    }

    /** A stepped corbel under a lintel, standing out from the wall face to carry a parapet one block out. */
    public static class CorbelBlock extends Facing {
        private static final java.util.Map<Direction, VoxelShape> SHAPES = new java.util.EnumMap<>(Direction.class);

        static {
            // made facing north, its back against the wall at z 16
            double[][] boxes = {{0, 13, 0, 16, 16, 16}, {3, 8, 1, 13, 13, 16}, {4, 3, 6, 12, 8, 16}, {5, 0, 11, 11, 3, 16}};
            for (Direction d : Direction.Plane.HORIZONTAL) {
                VoxelShape shape = Shapes.empty();
                for (double[] b : boxes) shape = Shapes.or(shape, turned(b, d));
                SHAPES.put(d, shape);
            }
        }

        static VoxelShape turned(double[] b, Direction d) {
            double x0 = b[0], z0 = b[2], x1 = b[3], z1 = b[5];
            double[] r = switch (d) {
                case EAST -> new double[] {16 - z1, x0, 16 - z0, x1};
                case SOUTH -> new double[] {16 - x1, 16 - z1, 16 - x0, 16 - z0};
                case WEST -> new double[] {z0, 16 - x1, z1, 16 - x0};
                default -> new double[] {x0, z0, x1, z1};
            };
            return Block.box(r[0], b[1], r[1], r[2], b[4], r[3]);
        }

        public CorbelBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES.get(state.getValue(FACING));
        }
    }

    /** A fire basket on an iron arm off the wall face (its back towards the wall): flames, sparks and a little smoke. */
    public static class SconceBlock extends Facing {
        private static final java.util.Map<Direction, VoxelShape> SHAPES = new java.util.EnumMap<>(Direction.class);

        static {
            for (Direction d : Direction.Plane.HORIZONTAL) SHAPES.put(d, CorbelBlock.turned(new double[] {4, 3, 4, 12, 14, 16}, d));
        }

        public SconceBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES.get(state.getValue(FACING));
        }

        @Override
        public void animateTick(BlockState state, Level level, BlockPos pos, RandomSource random) {
            double x = pos.getX() + 0.5, y = pos.getY() + 0.75, z = pos.getZ() + 0.5; // the basket is centred in the block
            level.addParticle(net.minecraft.core.particles.ParticleTypes.FLAME, x + (random.nextDouble() - 0.5) * 0.3, y + random.nextDouble() * 0.3,
                    z + (random.nextDouble() - 0.5) * 0.3, 0, 0.03, 0);
            if (random.nextInt(3) == 0)
                level.addParticle(net.minecraft.core.particles.ParticleTypes.SMOKE, x, pos.getY() + 1.6, z, 0, 0.04, 0);
            if (random.nextInt(10) == 0) level.addParticle(net.minecraft.core.particles.ParticleTypes.LAVA, x, y, z, 0, 0, 0);
        }
    }

    /** A thin upright plane along {@link #AXIS} in the middle of its block (window glass, tracery, louvres, cresting); {@link #PART} picks its picture where it has several. */
    public static class PlaneBlock extends Block {
        public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
        public static final IntegerProperty PART = IntegerProperty.create("part", 0, 7);
        private static final VoxelShape X = Block.box(0, 0, 7, 16, 16, 9), Z = Block.box(7, 0, 0, 9, 16, 16);

        public PlaneBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(PART, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AXIS, PART);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getClockWise().getAxis());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(AXIS) == Direction.Axis.X ? X : Z;
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90
                    ? state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X) : state;
        }
    }

    /** A piece of an arch's head. shortcut: collides as a full cube, give it its curve's shape if anyone ever has to walk under one closely. */
    public static class ArchBlock extends Facing {
        public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, 3);

        public ArchBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, KIND);
        }
    }

    /**
     * An Arena curve stone (docs/capital-plan.md, "Arena: bygget", {@link CapitalCurve}): a block cut by an upright plane,
     * {@link Facing#FACING} the quarter, {@link #ANGLE} the plane's turn within it, {@link #FILL} how far in it stands. Its
     * collision is four slices of the cut, turned with the facing.
     */
    public static class CurveBlock extends Facing {
        public static final IntegerProperty ANGLE = IntegerProperty.create("angle", 0, 15), FILL = IntegerProperty.create("fill", 1, 15),
                PROFILE = IntegerProperty.create("profile", 0, 3);
        private final java.util.Map<BlockState, VoxelShape> shapes = new java.util.HashMap<>();

        public CurveBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(ANGLE, 4).setValue(FILL, 15));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, ANGLE, FILL);
        }

        int profile(BlockState state) {
            return 0;
        }

        boolean bench() {
            return false;
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext ctx) {
            synchronized (shapes) {
                return shapes.computeIfAbsent(state, this::cut);
            }
        }

        private VoxelShape cut(BlockState state) {
            int a = state.getValue(ANGLE), f = state.getValue(FILL), prof = profile(state), q = state.getValue(FACING).get2DDataValue();
            q = (q + 2) % 4; // 2D data: south 0, west 1, north 2, east 3; quarters from north
            double t = CapitalCurve.theta(a), nx = Math.cos(t), nz = Math.sin(t), s = CapitalCurve.offset(a, f, prof, bench());
            double push = 0;
            for (double[] r : CapitalCurve.PROFILES[prof]) if (0.5 >= r[0] && 0.5 < r[1]) push = r[2];
            double h = bench() ? CapitalCurve.BENCH_H : 1;
            VoxelShape out = Shapes.empty();
            for (int i = 0; i < 4; i++) {
                double c = (i + 0.5) / 4, far, near = 0;
                if (nx >= nz) {
                    far = 0.5 + (s + push - nz * (c - 0.5)) / nx;
                    if (bench()) near = 0.5 + (s - CapitalCurve.BENCH_W - nz * (c - 0.5)) / nx;
                } else {
                    far = 0.5 + (s + push - nx * (c - 0.5)) / nz;
                    if (bench()) near = 0.5 + (s - CapitalCurve.BENCH_W - nx * (c - 0.5)) / nz;
                }
                far = Math.max(0, Math.min(1, far));
                near = Math.max(0, Math.min(1, near));
                if (far - near < 1 / 16.0) continue;
                double[] b = nx >= nz ? new double[] {near, i / 4.0, far, (i + 1) / 4.0} : new double[] {i / 4.0, near, (i + 1) / 4.0, far}; // x0 z0 x1 z1
                for (int k = 0; k < q; k++) b = new double[] {1 - b[3], b[0], 1 - b[1], b[2]}; // a quarter turn clockwise: (x, z) -> (1 - z, x)
                out = Shapes.or(out, Shapes.box(Math.min(b[0], b[2]), 0, Math.min(b[1], b[3]), Math.max(b[0], b[2]), h, Math.max(b[1], b[3])));
            }
            return out.optimize();
        }
    }

    /** The dressed curve stone, with a moulding: {@link #PROFILE} 0 plain, 1 band, 2 cornice, 3 plinth. */
    public static class ProfiledCurveBlock extends CurveBlock {
        public ProfiledCurveBlock(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(PROFILE, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, ANGLE, FILL, PROFILE);
        }

        @Override
        int profile(BlockState state) {
            return state.getValue(PROFILE);
        }
    }

    /** The bench along an Arena tier's edge: a band of oak along the plane, low enough to step over. */
    public static class BenchCurveBlock extends CurveBlock {
        public BenchCurveBlock(Properties p) {
            super(p);
        }

        @Override
        boolean bench() {
            return true;
        }
    }

    /** A stone of a round arch's head: {@link #KIND} 0 crown, 1 shoulder, 2 haunch of the five-wide arch; 3 haunch, 4 shoulder, 5 crown of the three-wide one. {@link Facing#FACING} is the jamb's side. shortcut: collides as a full cube, like {@link ArchBlock}. */
    public static class RoundArchBlock extends Facing {
        public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, 5);

        public RoundArchBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(KIND, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, KIND);
        }
    }

    /** A sloped cap. shortcut: collides as a full cube, like the arch. */
    public static class WeatheringBlock extends Facing {
        public WeatheringBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }
    }

    /** A block in three kinds (a pier's base, shaft and capital; the floor's three tiles). */
    public static class KindBlock extends Block {
        public static final IntegerProperty KIND = IntegerProperty.create("kind", 0, 2);

        public KindBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(KIND, 0));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(KIND);
        }
    }

    /**
     * A course of the Library's battered plinth: {@link #ROW} 0 the foot, 1 the course over it, 2 the moulded top course; a
     * skirt of stone stands out of each side that is set, toward the open air (the build sets them: it knows what stands beside).
     */
    public static class PlinthBlock extends Block {
        public static final IntegerProperty ROW = IntegerProperty.create("row", 0, 2);

        public PlinthBlock(Properties p) {
            super(p);
            registerDefaultState(ChannelBlock.joined(stateDefinition.any().setValue(ROW, 0), false, false, false, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(ROW, ChannelBlock.NORTH, ChannelBlock.EAST, ChannelBlock.SOUTH, ChannelBlock.WEST);
        }
    }

    /**
     * A rill in the Temple's grove: its gutter runs out through each side that is set ({@link #NORTH} ...), toward another
     * rill or water; the other sides are closed by a rim.
     */
    // shortcut: collides as a full cube; give it the gutter's shape if things should ever float along it
    public static class ChannelBlock extends Block {
        public static final BooleanProperty NORTH = BlockStateProperties.NORTH, EAST = BlockStateProperties.EAST, SOUTH = BlockStateProperties.SOUTH, WEST = BlockStateProperties.WEST;

        public ChannelBlock(Properties p) {
            super(p);
            registerDefaultState(joined(stateDefinition.any(), false, false, false, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(NORTH, EAST, SOUTH, WEST);
        }

        public static BlockState joined(BlockState s, boolean n, boolean e, boolean so, boolean w) {
            return s.setValue(NORTH, n).setValue(EAST, e).setValue(SOUTH, so).setValue(WEST, w);
        }

        private static boolean runs(BlockGetter level, BlockPos q) {
            BlockState there = level.getBlockState(q);
            return there.getBlock() instanceof ChannelBlock || there.getFluidState().getType().isSame(Fluids.WATER);
        }

        public static BlockState joined(BlockState s, BlockGetter level, BlockPos pos) {
            return joined(s, runs(level, pos.north()), runs(level, pos.east()), runs(level, pos.south()), runs(level, pos.west()));
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return joined(defaultBlockState(), context.getLevel(), context.getClickedPos());
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction toNeighbour,
                BlockPos neighbourPos, BlockState neighbour, RandomSource random) {
            return toNeighbour.getAxis() == Direction.Axis.Y ? state : joined(state, level, pos);
        }
    }

    /** A stepping stone: a rounded boulder a block high, narrower than its block, that can stand in water. */
    public static class SteppingStoneBlock extends Block implements SimpleWaterloggedBlock {
        public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
        private static final VoxelShape SHAPE = Block.box(2, 0, 2, 14, 16, 14);

        public SteppingStoneBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(WATERLOGGED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(WATERLOGGED);
        }

        @Override
        protected FluidState getFluidState(BlockState state) {
            return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
                BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
            if (state.getValue(WATERLOGGED)) ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            return super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbourState, random);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(WATERLOGGED, context.getLevel().getFluidState(context.getClickedPos()).getType() == Fluids.WATER);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }
    }

    /** A course of portcullis in the plane along {@link #AXIS}; {@link #BOTTOM} wears the spikes. */
    public static class PortcullisBlock extends Block implements SimpleWaterloggedBlock {
        public static final EnumProperty<Direction.Axis> AXIS = BlockStateProperties.HORIZONTAL_AXIS;
        public static final BooleanProperty BOTTOM = BooleanProperty.create("bottom");
        /** The water gates' grilles stand down in the river. */
        public static final BooleanProperty WATERLOGGED = BlockStateProperties.WATERLOGGED;
        private static final VoxelShape X = Block.box(0, 0, 6, 16, 16, 10), Z = Block.box(6, 0, 0, 10, 16, 16);

        public PortcullisBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(AXIS, Direction.Axis.X).setValue(BOTTOM, false).setValue(WATERLOGGED, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(AXIS, BOTTOM, WATERLOGGED);
        }

        @Override
        protected FluidState getFluidState(BlockState state) {
            return state.getValue(WATERLOGGED) ? Fluids.WATER.getSource(false) : super.getFluidState(state);
        }

        @Override
        protected BlockState updateShape(BlockState state, LevelReader level, ScheduledTickAccess ticks, BlockPos pos, Direction direction,
                BlockPos neighbourPos, BlockState neighbourState, RandomSource random) {
            if (state.getValue(WATERLOGGED)) ticks.scheduleTick(pos, Fluids.WATER, Fluids.WATER.getTickDelay(level));
            return super.updateShape(state, level, ticks, pos, direction, neighbourPos, neighbourState, random);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(AXIS, context.getHorizontalDirection().getClockWise().getAxis());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return state.getValue(AXIS) == Direction.Axis.X ? X : Z;
        }

        @Override
        protected BlockState rotate(BlockState state, Rotation rotation) {
            return rotation == Rotation.CLOCKWISE_90 || rotation == Rotation.COUNTERCLOCKWISE_90
                    ? state.setValue(AXIS, state.getValue(AXIS) == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X) : state;
        }
    }

    /** The windlass above a gate: winds the portcullis down at dusk and up at dawn ({@link GateWinchBlockEntity}). */
    public static class GateWinchBlock extends Block implements net.minecraft.world.level.block.EntityBlock {
        private static final VoxelShape SHAPE = Block.box(0, 0, 2, 16, 14, 14);

        public GateWinchBlock(Properties p) {
            super(p);
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPE;
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new GateWinchBlockEntity(pos, state);
        }

        @Override
        @SuppressWarnings("unchecked")
        public <T extends net.minecraft.world.level.block.entity.BlockEntity> net.minecraft.world.level.block.entity.BlockEntityTicker<T> getTicker(
                Level level, BlockState state, net.minecraft.world.level.block.entity.BlockEntityType<T> type) {
            return level.isClientSide() || type != GATE_WINCH_ENTITY.get() ? null
                    : (net.minecraft.world.level.block.entity.BlockEntityTicker<T>) (net.minecraft.world.level.block.entity.BlockEntityTicker<GateWinchBlockEntity>) GateWinchBlockEntity::serverTick;
        }
    }

    /**
     * The Capital's pennant on its pole's top (the pole's last block one west of it): the pole is its model, the cloth
     * is drawn waving in the wind (client/PennantRenderer), so any flag set this way flies.
     */
    public static class PennantBlock extends Block implements net.minecraft.world.level.block.EntityBlock {
        public PennantBlock(Properties p) {
            super(p);
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new PennantBlockEntity(pos, state);
        }
    }

    /** Nothing kept: it is there so the cloth can be drawn. */
    public static class PennantBlockEntity extends net.minecraft.world.level.block.entity.BlockEntity {
        public PennantBlockEntity(BlockPos pos, BlockState state) {
            super(PENNANT_ENTITY.get(), pos, state);
        }
    }

    /**
     * A great banner of the Capital Emblem (its back to the wall, facing out): this block is only the rod it hangs from,
     * on iron brackets off the wall; the cloth, {@link #width} wide and {@link #length} long, hangs below it stirring in
     * the wind (client/CapitalBannerRenderer). {@link #LARGE}: the gatehouses' longer, wider one.
     */
    public static class BannerBlock extends Facing implements net.minecraft.world.level.block.EntityBlock {
        public static final BooleanProperty LARGE = BooleanProperty.create("large");
        private static final java.util.Map<Direction, VoxelShape> SHAPES = new java.util.EnumMap<>(Direction.class);

        static {
            for (Direction d : Direction.Plane.HORIZONTAL) SHAPES.put(d, CorbelBlock.turned(new double[] {0, 12, 12, 16, 16, 16}, d));
        }

        /** The cloth's size in blocks: on a tower, and the large one at a gate. */
        public static final int WIDTH = 3, LENGTH = 10, WIDTH_LARGE = 5, LENGTH_LARGE = 14;

        public static int width(BlockState state) {
            return state.getValue(LARGE) ? WIDTH_LARGE : WIDTH;
        }

        public static int length(BlockState state) {
            return state.getValue(LARGE) ? LENGTH_LARGE : LENGTH;
        }

        public BannerBlock(Properties p) {
            super(p);
            registerDefaultState(stateDefinition.any().setValue(FACING, Direction.NORTH).setValue(LARGE, false));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING, LARGE);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }

        @Override
        protected VoxelShape getShape(BlockState state, BlockGetter level, BlockPos pos, CollisionContext context) {
            return SHAPES.get(state.getValue(FACING));
        }

        @Override
        protected net.minecraft.world.level.block.RenderShape getRenderShape(BlockState state) {
            return net.minecraft.world.level.block.RenderShape.INVISIBLE;
        }

        @Override
        public net.minecraft.world.level.block.entity.BlockEntity newBlockEntity(BlockPos pos, BlockState state) {
            return new BannerBlockEntity(pos, state);
        }
    }

    /** Nothing kept: it is there so the cloth can be drawn. */
    public static class BannerBlockEntity extends net.minecraft.world.level.block.entity.BlockEntity {
        public BannerBlockEntity(BlockPos pos, BlockState state) {
            super(BANNER_ENTITY.get(), pos, state);
        }
    }

    private CapitalBlocks() {}
}
