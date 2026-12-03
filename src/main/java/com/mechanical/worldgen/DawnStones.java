package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.mechanical.Mechanical;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.context.BlockPlaceContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.StateDefinition;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.IntegerProperty;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * The Dawn Stones: a ring of weathered standing stones on a high mountain summit, open to the east where the sun comes up,
 * two tall gate stones either side of the gap and a lone heel stone further out, with the {@link DawnheartStone} on a low stone
 * in the middle. Some stones lean, one has broken, one lies fallen; the inner faces of some carry a faint carved sun. Nothing
 * is levelled: every stone is planted in the summit as it is. Find one with /locate structure mechanical:dawn_stones.
 * Placement (rarity, biomes) is data from scripts/gen_dawn_stones.py; the summit is searched for here.
 */
public final class DawnStones extends Structure {
    public static final MapCodec<DawnStones> CODEC = simpleCodec(DawnStones::new);
    public static final StructureType<DawnStones> TYPE = () -> CODEC;
    public static final StructurePieceType.ContextlessType PIECE = Piece::new;
    public static final ResourceKey<Structure> KEY = ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "dawn_stones"));
    /** The summit must reach this high. */
    static final int MIN_HEIGHT = 160;

    private static BlockBehaviour.Properties megalith(BlockBehaviour.Properties p) {
        return p.mapColor(MapColor.STONE).strength(3.0F, 9.0F).requiresCorrectToolForDrops().sound(SoundType.STONE);
    }

    /** Old grey stone, rain-runnelled and crusted with lichen (a tinted overlay that greys in winter: client.SeasonalFoliage). */
    public static final DeferredBlock<Block> MEGALITH = Mechanical.BLOCKS.registerSimpleBlock("weathered_megalith", DawnStones::megalith);
    public static final DeferredBlock<SlabBlock> MEGALITH_SLAB = Mechanical.BLOCKS.registerBlock("weathered_megalith_slab", SlabBlock::new, DawnStones::megalith);
    public static final DeferredBlock<StairBlock> MEGALITH_STAIRS = Mechanical.BLOCKS.registerBlock("weathered_megalith_stairs",
            p -> new StairBlock(MEGALITH.get().defaultBlockState(), p), DawnStones::megalith);
    /** The same stone with a faint sun cut into its front face. */
    public static final DeferredBlock<Carved> SUN_CARVED = Mechanical.BLOCKS.registerBlock("sun_carved_megalith", Carved::new, DawnStones::megalith);

    public DawnStones(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }

    public static void init() {
        DawnheartStone.init();
    }

    @EventBusSubscriber(modid = Mechanical.MODID)
    static final class Registration {
        @SubscribeEvent
        static void register(RegisterEvent event) {
            Identifier id = Identifier.fromNamespaceAndPath(Mechanical.MODID, "dawn_stones");
            event.register(Registries.STRUCTURE_TYPE, id, () -> TYPE);
            event.register(Registries.STRUCTURE_PIECE, id, () -> PIECE);
        }
    }

    /** A carved stone: the sun faces the way it was placed from (in the ring, inward). */
    public static final class Carved extends HorizontalDirectionalBlock {
        public Carved(Properties p) {
            super(p);
            registerDefaultState(defaultBlockState().setValue(FACING, Direction.NORTH));
        }

        @Override
        protected void createBlockStateDefinition(StateDefinition.Builder<Block, BlockState> builder) {
            builder.add(FACING);
        }

        @Override
        public BlockState getStateForPlacement(BlockPlaceContext context) {
            return defaultBlockState().setValue(FACING, context.getHorizontalDirection().getOpposite());
        }
    }

    // ------------------------------------------------------------------ placement

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        ChunkPos chunk = context.chunkPos();
        int x = chunk.getMiddleBlockX(), z = chunk.getMiddleBlockZ();
        if (Math.abs(x) < 400 && Math.abs(z) < 400) return Optional.empty(); // clear of the world spawn monument
        if (height(context, x, z) < MIN_HEIGHT - 40) return Optional.empty(); // lowland: not worth searching
        // climb to the highest point near the chunk: coarse, then finer
        int bx = x, bz = z, top = Integer.MIN_VALUE;
        for (int step : new int[] {6, 2, 1}) {
            int reach = step == 6 ? 24 : step * 2, cx = bx, cz = bz;
            for (int dx = -reach; dx <= reach; dx += step)
                for (int dz = -reach; dz <= reach; dz += step) {
                    int y = height(context, cx + dx, cz + dz);
                    if (y > top) {
                        top = y;
                        bx = cx + dx;
                        bz = cz + dz;
                    }
                }
        }
        if (top < MIN_HEIGHT || !dry(context, bx, bz)) return Optional.empty();
        RandomSource random = context.random();
        int radius = 5 + random.nextInt(2);
        // the ring stands on a dome: every stone's foot dry and at most 6 under the top
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            int px = bx + (int) Math.round(Math.cos(a) * (radius + 1)), pz = bz + (int) Math.round(Math.sin(a) * (radius + 1));
            if (top - height(context, px, pz) > 6 || !dry(context, px, pz)) return Optional.empty();
        }
        // and the dome is a summit: the land falls away on every side
        int drop = 0;
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            int d = top - height(context, bx + (int) Math.round(Math.cos(a) * 18), bz + (int) Math.round(Math.sin(a) * 18));
            if (d < 2) return Optional.empty();
            drop += d;
        }
        if (drop < 12 * 9) return Optional.empty();
        var biome = context.biomeResolver().getNoiseBiome(QuartPos.fromBlock(bx), QuartPos.fromBlock(top), QuartPos.fromBlock(bz));
        if (!biomes().contains(biome)) return Optional.empty();
        long seed = random.nextLong();
        BlockPos centre = new BlockPos(bx, top - 1, bz);
        return Optional.of(new GenerationStub(centre, builder -> builder.addPiece(new Piece(seed, centre, radius))));
    }

    /** Top solid block + 1 (OCEAN_FLOOR_WG), as worldgen sees it before anything is built. */
    private static int height(GenerationContext c, int x, int z) {
        return c.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, c.heightAccessor(), c.randomState());
    }

    private static boolean dry(GenerationContext c, int x, int z) {
        return height(c, x, z) == c.chunkGenerator().getBaseHeight(x, z, Heightmap.Types.WORLD_SURFACE_WG, c.heightAccessor(), c.randomState());
    }

    // ------------------------------------------------------------------ the piece

    public static final class Piece extends StructurePiece {
        private final long seed;
        /** The summit's top block, where the Dawnheart Stone's foot is. */
        private final BlockPos centre;
        private final int radius;

        public Piece(long seed, BlockPos centre, int radius) {
            super(PIECE, 0, new BoundingBox(centre.getX() - radius - 7, centre.getY() - 14, centre.getZ() - radius - 7,
                    centre.getX() + radius + 7, centre.getY() + 10, centre.getZ() + radius + 7));
            this.seed = seed;
            this.centre = centre;
            this.radius = radius;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            seed = tag.getLongOr("seed", 0);
            centre = BlockPos.of(tag.getLongOr("centre", 0));
            radius = tag.getIntOr("radius", 5);
        }

        public BlockPos centre() {
            return centre;
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong("seed", seed);
            tag.putLong("centre", centre.asLong());
            tag.putInt("radius", radius);
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                BoundingBox box, ChunkPos chunkPos, BlockPos referencePos) {
            new Ring(seed, centre, radius).draw(level, box);
        }
    }

    // ------------------------------------------------------------------ the ring

    enum Kind { UPRIGHT, GATE, LEAN, BROKEN, FALLEN, HEEL }

    /** One stone: its foot column, kind, height above the ground, and a direction (lean, fall, the carving's facing...). */
    record Stone(int x, int z, Kind kind, int height, Direction dir, int top) {}

    /**
     * The ring as a list of stones, a pure function of seed, centre and radius. Each stone is drawn whole by the chunk its foot
     * column lies in (a leaning top may reach a block into the next chunk, as tree crowns do), so slices never disagree.
     */
    public static final class Ring {
        private final BlockPos c;
        private final int radius;
        private final RandomSource r;
        final List<Stone> stones = new ArrayList<>();
        /** Loose stones lying in the grass: x, z pairs. */
        private final List<int[]> loose = new ArrayList<>();

        public Ring(long seed, BlockPos centre, int radius) {
            this.c = centre;
            this.radius = radius;
            this.r = RandomSource.create(seed);
            int n = 8 + r.nextInt(2);
            // slot 0 faces east (the sunrise) and stays empty; its neighbours are the gate stones
            List<Integer> plain = new ArrayList<>();
            for (int i = 2; i < n - 1; i++) plain.add(i);
            int lean = pick(plain), broken = pick(plain), fallen = pick(plain);
            for (int i = 1; i < n; i++) {
                boolean gate = i == 1 || i == n - 1;
                double a = i * Math.PI * 2 / n + (gate ? 0 : (r.nextDouble() - 0.5) * 0.24);
                double d = radius + (gate ? 0 : (r.nextDouble() - 0.5) * 0.9);
                int x = c.getX() + (int) Math.round(Math.cos(a) * d), z = c.getZ() + (int) Math.round(Math.sin(a) * d);
                Direction in = Direction.getApproximateNearest(c.getX() - x, 0, c.getZ() - z);
                Kind kind = gate ? Kind.GATE : i == lean ? Kind.LEAN : i == broken ? Kind.BROKEN : i == fallen ? Kind.FALLEN : Kind.UPRIGHT;
                int height = switch (kind) {
                    case GATE -> 4;
                    case UPRIGHT -> 2 + r.nextInt(3);
                    case LEAN -> 3;
                    default -> 1;
                };
                // leaning and falling outward (or along the ring when fallen), the carving facing in
                Direction dir = kind == Kind.LEAN || kind == Kind.BROKEN ? in.getOpposite() : kind == Kind.FALLEN
                        ? (r.nextBoolean() ? in.getClockWise() : in.getCounterClockWise()) : in;
                stones.add(new Stone(x, z, kind, height, dir, r.nextInt(3)));
            }
            // the heel stone out beyond the gap, where the sun rises over it
            stones.add(new Stone(c.getX() + radius + 4 + r.nextInt(2), c.getZ() + r.nextInt(3) - 1, Kind.HEEL, 2, Direction.WEST, 2));
            for (int i = 0; i < 5; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 2 + r.nextDouble() * (radius + 2);
                loose.add(new int[] {c.getX() + (int) Math.round(Math.cos(a) * d), c.getZ() + (int) Math.round(Math.sin(a) * d), r.nextInt(3)});
            }
        }

        private int pick(List<Integer> from) {
            return from.isEmpty() ? -1 : from.remove(r.nextInt(from.size()));
        }

        void draw(WorldGenLevel level, BoundingBox box) {
            for (Stone s : stones) if (owns(box, s.x(), s.z())) stone(level, s);
            if (owns(box, c.getX(), c.getZ())) heart(level);
            for (int[] l : loose) if (owns(box, l[0], l[1])) looseStone(level, l[0], l[1], l[2]);
        }

        private static boolean owns(BoundingBox box, int x, int z) {
            return x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ();
        }

        /** The centre: a low stone, the Dawnheart Stone on top, and a flat slab before it on the west, facing the sunrise. */
        private void heart(WorldGenLevel level) {
            int g = ground(level, c.getX(), c.getZ());
            if (g == Integer.MIN_VALUE) return;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(c.getX(), g, c.getZ());
            set(level, p, MEGALITH.get().defaultBlockState());
            set(level, p.setY(g + 1), MEGALITH.get().defaultBlockState());
            set(level, p.setY(g + 2), DawnheartStone.BLOCK.get().defaultBlockState());
            for (int y = g + 3; y <= g + 4; y++) set(level, p.setY(y), Blocks.AIR.defaultBlockState()); // no snow cap hides the light
            int wx = c.getX() - 2, wg = ground(level, wx, c.getZ());
            if (Math.abs(wg - g) <= 1) set(level, p.set(wx, wg + 1, c.getZ()), MEGALITH_SLAB.get().defaultBlockState());
        }

        private void stone(WorldGenLevel level, Stone s) {
            int g = ground(level, s.x(), s.z());
            if (g == Integer.MIN_VALUE || Math.abs(g - c.getY()) > 8) return; // over a drop: that stone is gone
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(s.x(), g, s.z());
            BlockState stone = MEGALITH.get().defaultBlockState();
            switch (s.kind()) {
                case UPRIGHT, GATE, HEEL -> {
                    // planted a block deep, the carving at eye height on the inner face of most
                    for (int y = g; y <= g + s.height(); y++) set(level, p.setY(y), stone);
                    if (s.kind() != Kind.HEEL && s.height() >= 2 && (s.kind() == Kind.GATE || (s.x() * 31 + s.z()) % 3 != 0))
                        set(level, p.setY(g + 2), SUN_CARVED.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, s.dir()));
                    cap(level, p.setY(g + s.height() + 1), s);
                }
                case LEAN -> {
                    // two blocks upright, then over a block outward with stairs filling the elbows: a stone tipping out
                    Direction out = s.dir();
                    for (int y = g; y <= g + 1; y++) set(level, p.setY(y), stone);
                    set(level, p.setY(g + 2), stair(out, Half.BOTTOM));
                    BlockPos.MutableBlockPos o = new BlockPos.MutableBlockPos(s.x() + out.getStepX(), 0, s.z() + out.getStepZ());
                    int og = ground(level, o.getX(), o.getZ());
                    if (og != Integer.MIN_VALUE) for (int y = og + 1; y <= g; y++) set(level, o.setY(y), stone); // ground falling away under it: propped
                    set(level, o.setY(g + 1), stair(out.getOpposite(), Half.TOP));
                    set(level, o.setY(g + 2), stone);
                    set(level, o.setY(g + 3), MEGALITH_SLAB.get().defaultBlockState());
                }
                case BROKEN -> {
                    // a stump with a jagged top, its upper part lying beside it
                    set(level, p.setY(g), stone);
                    set(level, p.setY(g + 1), stone);
                    set(level, p.setY(g + 2), stair(s.dir(), Half.BOTTOM));
                    lying(level, s.x() + s.dir().getStepX() * 2, s.z() + s.dir().getStepZ() * 2, stone);
                    lying(level, s.x() + s.dir().getStepX() * 3, s.z() + s.dir().getStepZ() * 3, stair(s.dir().getOpposite(), Half.BOTTOM));
                }
                case FALLEN -> {
                    // long fallen, half sunk into the ground along the ring
                    for (int i = 0; i < 3; i++) {
                        int x = s.x() + s.dir().getStepX() * i, z = s.z() + s.dir().getStepZ() * i;
                        BlockState b = i < 2 ? stone : stair(s.dir().getOpposite(), Half.BOTTOM);
                        int lg = ground(level, x, z);
                        if (lg == Integer.MIN_VALUE || Math.abs(lg - g) > 1) break;
                        set(level, new BlockPos(x, lg, z), stone);
                        set(level, new BlockPos(x, lg + 1, z), b);
                    }
                }
            }
        }

        /** The top of an upright stone: left square, worn to a slab, or broken off slanting. */
        private static void cap(WorldGenLevel level, BlockPos at, Stone s) {
            switch (s.top()) {
                case 1 -> set(level, at, MEGALITH_SLAB.get().defaultBlockState());
                case 2 -> set(level, at, stair(s.kind() == Kind.HEEL ? Direction.EAST : s.dir().getOpposite(), Half.BOTTOM));
                default -> {}
            }
        }

        /** A block lying on the ground at x, z, bedded in (its column's top block replaced with stone). */
        private void lying(WorldGenLevel level, int x, int z, BlockState b) {
            int lg = ground(level, x, z);
            if (lg == Integer.MIN_VALUE || Math.abs(lg - c.getY()) > 8) return;
            set(level, new BlockPos(x, lg, z), MEGALITH.get().defaultBlockState());
            set(level, new BlockPos(x, lg + 1, z), b);
        }

        private void looseStone(WorldGenLevel level, int x, int z, int size) {
            int g = ground(level, x, z);
            if (g == Integer.MIN_VALUE) return;
            BlockPos at = new BlockPos(x, g + 1, z);
            if (!level.getBlockState(at).canBeReplaced() || !level.getFluidState(at).isEmpty() || !level.getBlockState(at.below()).isSolid()) return;
            Block loose = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, size == 0 ? "loose_andesite" : "loose_stone"));
            if (loose == Blocks.AIR) return;
            BlockState s = loose.defaultBlockState();
            for (var prop : s.getProperties())
                if (prop.getName().equals("size") && prop instanceof IntegerProperty sz) s = s.setValue(sz, Math.min(java.util.Collections.max(sz.getPossibleValues()), 1 + size));
            set(level, at, s);
        }

        private static BlockState stair(Direction facing, Half half) {
            return MEGALITH_STAIRS.get().defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, half);
        }

        /** The top solid block of the column near the summit (snow layers, plants and powder snow are not ground), or MIN_VALUE. */
        int ground(WorldGenLevel level, int x, int z) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int y = c.getY() + 10; y >= c.getY() - 14; y--) {
                BlockState s = level.getBlockState(p.set(x, y, z));
                if (s.isAir() || s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(Blocks.POWDER_SNOW)) continue;
                if (mine(s)) return Integer.MIN_VALUE; // another stone stands here already
                if (s.isSolid()) return y;
                if (!s.getFluidState().isEmpty()) return Integer.MIN_VALUE;
            }
            return Integer.MIN_VALUE;
        }

        static boolean mine(BlockState s) {
            return s.is(MEGALITH.get()) || s.is(MEGALITH_SLAB.get()) || s.is(MEGALITH_STAIRS.get()) || s.is(SUN_CARVED.get()) || s.is(DawnheartStone.BLOCK.get());
        }

        private static void set(WorldGenLevel level, BlockPos p, BlockState s) {
            level.setBlock(p, s, 2);
        }
    }
}
