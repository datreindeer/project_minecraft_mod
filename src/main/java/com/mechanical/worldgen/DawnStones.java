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
 * The Dawn Stones: a ring of weathered two-wide megaliths, 3-6 tall, on a broad high mountain summit, open to the east where the sun comes up,
 * two tall gate stones either side of the gap and a lone heel stone further out, with the {@link DawnheartStone} on a low stone
 * in the middle. Some stones lean, one has broken, one lies fallen; the inner faces of some carry a faint carved sun. The
 * summit inside is eased, not levelled: kept within a block of the ring's level, its steps given half steps of its own ground. Find one with /locate structure mechanical:dawn_stones.
 * Placement (rarity, biomes) is data from scripts/gen_dawn_stones.py; the summit is searched for here.
 */
public final class DawnStones extends Structure {
    public static final MapCodec<DawnStones> CODEC = simpleCodec(DawnStones::new);
    public static final StructureType<DawnStones> TYPE = () -> CODEC;
    public static final StructurePieceType.ContextlessType PIECE = Piece::new;
    public static final ResourceKey<Structure> KEY = ResourceKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "dawn_stones"));
    /** The summit must reach this high. */
    static final int MIN_HEIGHT = 140;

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
        RandomSource random = context.random();
        int radius = 6 + random.nextInt(2);
        long seed = random.nextLong();
        // several tries across the region; the highest summit that passes wins
        int[] best = null;
        for (int i = 0; i < TRIES; i++) {
            int x = chunk.getMiddleBlockX() + (i == 0 ? 0 : random.nextInt(97) - 48);
            int z = chunk.getMiddleBlockZ() + (i == 0 ? 0 : random.nextInt(97) - 48);
            int[] c = summit(context, x, z, radius);
            if (c != null && (best == null || c[2] > best[2])) best = c;
        }
        if (best == null) return Optional.empty();
        BlockPos centre = new BlockPos(best[0], best[2] - 1, best[1]);
        return Optional.of(new GenerationStub(centre, builder -> builder.addPiece(new Piece(seed, centre, radius))));
    }

    static final int TRIES = 10;

    /** {x, z, top} of a ring-worthy summit climbed to from (x, z), or null. */
    private int[] summit(GenerationContext context, int x, int z, int radius) {
        if (height(context, x, z) < MIN_HEIGHT - 40) return null; // lowland: not worth searching
        // climb to the highest point nearby: coarse, then finer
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
        if (Math.abs(bx) < 400 && Math.abs(bz) < 400) return null; // clear of the world spawn monument
        if (top < MIN_HEIGHT || !dry(context, bx, bz)) return null;
        // a broad, gentle top: every stone's foot dry, none more than 6 under the top and on average within 5; just outside, 12
        int sum = 0;
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8;
            int px = bx + (int) Math.round(Math.cos(a) * (radius + 1)), pz = bz + (int) Math.round(Math.sin(a) * (radius + 1));
            int d = top - height(context, px, pz);
            if (d > 6 || !dry(context, px, pz)) return null;
            sum += d;
            int qx = bx + (int) Math.round(Math.cos(a) * (radius + 4)), qz = bz + (int) Math.round(Math.sin(a) * (radius + 4));
            if (top - height(context, qx, qz) > 12) return null;
        }
        if (sum > 16 * 5) return null;
        // and the top is a summit: the land falls away on nearly every side (a shoulder may run level)
        int drop = 0, level = 0;
        for (int i = 0; i < 12; i++) {
            double a = i * Math.PI / 6;
            int d = top - height(context, bx + (int) Math.round(Math.cos(a) * 20), bz + (int) Math.round(Math.sin(a) * 20));
            if (d < 1 && ++level > 3) return null;
            drop += Math.max(d, 0);
        }
        if (drop < 12 * 4) return null;
        var biome = context.biomeResolver().getNoiseBiome(QuartPos.fromBlock(bx), QuartPos.fromBlock(top), QuartPos.fromBlock(bz));
        return biomes().contains(biome) ? new int[] {bx, bz, top} : null;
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
            super(PIECE, 0, new BoundingBox(centre.getX() - radius - Ring.REACH, centre.getY() - 14, centre.getZ() - radius - Ring.REACH,
                    centre.getX() + radius + Ring.REACH, centre.getY() + 12, centre.getZ() + radius + Ring.REACH));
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

    /**
     * One megalith: its foot column, kind, height above its base, the way in (to the centre), whether its foot is a 2x2 block
     * that tapers, how much lower its second column stands, and its cap (0 square, 1 worn slab, 2 broken slant).
     */
    record Stone(int x, int z, Kind kind, int height, Direction in, boolean thick, int step, int top) {
        Direction along() {
            return in.getClockWise();
        }

        Direction out() {
            return in.getOpposite();
        }
    }

    /**
     * The ring, a pure function of seed, centre and radius, drawn all at once by the chunk the centre lies in (it reaches at
     * most {@link #REACH} + radius blocks out, inside the next chunk, as tree crowns do): first the summit inside it is eased
     * (cut and filled to within a block of the ring's level, the 1-block steps given half steps of the summit's own ground),
     * then the stones are planted on it.
     */
    public static final class Ring {
        /** Blocks beyond the radius the ring works in (heel stone, eased ground). */
        static final int REACH = 8;
        private final BlockPos c;
        private final int radius, span;
        private final RandomSource r;
        final List<Stone> stones = new ArrayList<>();
        /** Loose stones lying about: x, z, size. */
        private final List<int[]> loose = new ArrayList<>();
        /** Ground heights round the centre (natural, then eased) and the columns stones took. */
        private int[] ground, eased;
        private final java.util.Set<Long> taken = new java.util.HashSet<>();
        private int level;

        public Ring(long seed, BlockPos centre, int radius) {
            this.c = centre;
            this.radius = radius;
            this.span = radius + REACH;
            this.r = RandomSource.create(seed);
            int n = 8 + r.nextInt(2);
            // slot 0 faces east (the sunrise) and stays empty; its neighbours are the gate stones, the tallest
            List<Integer> plain = new ArrayList<>();
            for (int i = 2; i < n - 1; i++) plain.add(i);
            int lean = pick(plain), broken = pick(plain), fallen = pick(plain);
            for (int i = 1; i < n; i++) {
                boolean gate = i == 1 || i == n - 1;
                double a = i * Math.PI * 2 / n + (gate ? 0 : (r.nextDouble() - 0.5) * 0.16);
                double d = radius + (gate ? 0 : (r.nextDouble() - 0.5) * 0.6);
                int x = c.getX() + (int) Math.round(Math.cos(a) * d), z = c.getZ() + (int) Math.round(Math.sin(a) * d);
                Direction in = Direction.getApproximateNearest(c.getX() - x, 0, c.getZ() - z);
                Kind kind = gate ? Kind.GATE : i == lean ? Kind.LEAN : i == broken ? Kind.BROKEN : i == fallen ? Kind.FALLEN : Kind.UPRIGHT;
                int height = switch (kind) {
                    case GATE -> 6;
                    case UPRIGHT -> 3 + r.nextInt(3);
                    case LEAN -> 4;
                    default -> 2;
                };
                stones.add(new Stone(x, z, kind, height, in, gate || height >= 5 || r.nextInt(3) == 0, 1 + r.nextInt(2), r.nextInt(3)));
            }
            // the heel stone out beyond the gap, where the sun rises over it
            stones.add(new Stone(c.getX() + radius + 4 + r.nextInt(2), c.getZ() + r.nextInt(3) - 1, Kind.HEEL, 4, Direction.WEST, true, 1, 2));
            for (int i = 0; i < 6; i++) {
                double a = r.nextDouble() * Math.PI * 2, d = 2 + r.nextDouble() * (radius + 2);
                loose.add(new int[] {c.getX() + (int) Math.round(Math.cos(a) * d), c.getZ() + (int) Math.round(Math.sin(a) * d), r.nextInt(3)});
            }
        }

        private int pick(List<Integer> from) {
            return from.isEmpty() ? -1 : from.remove(r.nextInt(from.size()));
        }

        void draw(WorldGenLevel level, BoundingBox box) {
            if (!owns(box, c.getX(), c.getZ())) return;
            ease(level);
            for (Stone s : stones) stone(level, s);
            heart(level);
            for (int[] l : loose) looseStone(level, l[0], l[1], l[2]);
        }

        private static boolean owns(BoundingBox box, int x, int z) {
            return x >= box.minX() && x <= box.maxX() && z >= box.minZ() && z <= box.maxZ();
        }

        private int index(int x, int z) {
            int dx = x - c.getX() + span, dz = z - c.getZ() + span, w = 2 * span + 1;
            return dx < 0 || dz < 0 || dx >= w || dz >= w ? -1 : dx + dz * w;
        }

        /** The eased ground height at x, z (MIN_VALUE where there is none). */
        int at(int x, int z) {
            int i = index(x, z);
            return i < 0 ? Integer.MIN_VALUE : eased[i];
        }

        // ------------------------------------------------------------------ easing the summit

        private void ease(WorldGenLevel level) {
            int w = 2 * span + 1;
            ground = new int[w * w];
            eased = new int[w * w];
            for (int i = 0; i < ground.length; i++) ground[i] = ground(level, c.getX() - span + i % w, c.getZ() - span + i / w);
            // the ring's level: the middle of the stones' feet
            List<Integer> feet = new ArrayList<>();
            for (Stone s : stones) if (s.kind() != Kind.HEEL && ground[index(s.x(), s.z())] != Integer.MIN_VALUE) feet.add(ground[index(s.x(), s.z())]);
            feet.sort(null);
            this.level = feet.isEmpty() ? c.getY() : feet.get(feet.size() / 2);
            for (int i = 0; i < ground.length; i++) {
                int x = c.getX() - span + i % w, z = c.getZ() - span + i / w, g = ground[i];
                double d = Math.hypot(x - c.getX(), z - c.getZ());
                if (g == Integer.MIN_VALUE || d > radius + 4.5) {
                    eased[i] = g;
                    continue;
                }
                if (d <= radius + 1.5) {
                    // inside: the summit as it is, only kept within a block of the ring's level (two above it in the
                    // middle), so the stones stand together and the knolls and dips stay
                    eased[i] = Math.clamp(g, this.level - 1, this.level + (d < radius - 1.5 ? 2 : 1));
                } else {
                    // a margin where the summit's slope comes back, a block more allowed each block out
                    int k = (int) Math.ceil(d - (radius + 1.5));
                    eased[i] = Math.clamp(g, this.level - 1 - k, this.level + 1 + k);
                }
            }
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int i = 0; i < ground.length; i++) {
                int g = ground[i], t = eased[i];
                if (g == Integer.MIN_VALUE || g == t) continue;
                int x = c.getX() - span + i % w, z = c.getZ() - span + i / w;
                BlockState top = level.getBlockState(p.set(x, g, z));
                if (top.is(Blocks.POWDER_SNOW)) top = Blocks.SNOW_BLOCK.defaultBlockState();
                BlockState fill = top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.PODZOL) || top.is(Blocks.MYCELIUM) ? Blocks.DIRT.defaultBlockState()
                        : top.is(Blocks.SNOW_BLOCK) ? level.getBlockState(p.set(x, g - 1, z)) : top;
                if (!fill.isSolid()) fill = Blocks.STONE.defaultBlockState();
                for (int y = Math.min(g, t); y < Math.max(g, t); y++) set(level, p.set(x, y, z), t > g ? fill : Blocks.AIR.defaultBlockState());
                set(level, p.set(x, t, z), top);
                for (int y = t + 1; y <= Math.max(g, t) + 2; y++) {
                    BlockState above = level.getBlockState(p.set(x, y, z));
                    if (!above.isAir() && (above.canBeReplaced() || above.is(Blocks.POWDER_SNOW) || SmoothGround.ground(above))) set(level, p, Blocks.AIR.defaultBlockState());
                }
            }
            // half steps on the 1-block steps left, of the higher ground's own stuff (snow layers on snow)
            for (int i = 0; i < ground.length; i++) {
                int t = eased[i];
                int x = c.getX() - span + i % w, z = c.getZ() - span + i / w;
                if (t == Integer.MIN_VALUE || Math.hypot(x - c.getX(), z - c.getZ()) > radius + 4.5) continue;
                BlockState high = null;
                for (int ox = -1; ox <= 1 && high == null; ox++)
                    for (int oz = -1; oz <= 1 && high == null; oz++)
                        if ((ox != 0 || oz != 0) && at(x + ox, z + oz) == t + 1) high = level.getBlockState(p.set(x + ox, t + 1, z + oz));
                if (high == null || !level.getBlockState(p.set(x, t + 1, z)).canBeReplaced() || !level.getFluidState(p).isEmpty()) continue;
                if (high.is(Blocks.SNOW_BLOCK) || high.is(Blocks.SNOW)) set(level, p, Blocks.SNOW.defaultBlockState().setValue(net.minecraft.world.level.block.SnowLayerBlock.LAYERS, 4));
                else {
                    Block slab = SmoothGround.slab(high.getBlock());
                    if (slab != Blocks.AIR) set(level, p, slab.defaultBlockState());
                }
            }
        }

        // ------------------------------------------------------------------ the stones

        /** Fills a column of stone from its ground (planted in it) up to y {@code to}; false if the column is taken or has no ground. */
        private boolean column(WorldGenLevel level, int x, int z, int base, int to, BlockState s) {
            int g = at(x, z);
            if (g == Integer.MIN_VALUE || !taken.add(BlockPos.asLong(x, 0, z))) return false;
            for (int y = Math.min(g, base); y <= to; y++) set(level, new BlockPos(x, y, z), s);
            return true;
        }

        private boolean free(int x, int z) {
            return at(x, z) != Integer.MIN_VALUE && !taken.contains(BlockPos.asLong(x, 0, z));
        }

        private void stone(WorldGenLevel level, Stone s) {
            int g = at(s.x(), s.z());
            if (g == Integer.MIN_VALUE || Math.abs(g - this.level) > 4) return; // over a drop: that stone is gone
            Direction along = s.along(), out = s.out(), in = s.in();
            int ax = s.x(), az = s.z(), bx = ax + along.getStepX(), bz = az + along.getStepZ();
            if (!free(ax, az) || !free(bx, bz)) return;
            int base = Math.clamp(g, this.level - 1, this.level + 1); // every ring stone stands within a block of the others
            BlockState stone = MEGALITH.get().defaultBlockState();
            switch (s.kind()) {
                case UPRIGHT, GATE, HEEL -> {
                    // a slab two wide, its second half a step or two lower with a slanting shoulder, its foot thickened
                    int top = base + s.height(), low = top - s.step();
                    column(level, ax, az, base, top, stone);
                    column(level, bx, bz, base, low, stone);
                    set(level, new BlockPos(bx, low + 1, bz), stair(along.getOpposite(), Half.BOTTOM));
                    cap(level, new BlockPos(ax, top + 1, az), s);
                    if (s.thick()) {
                        int foot = base + (s.height() >= 5 ? 2 : 1);
                        for (int[] o : new int[][] {{ax, az}, {bx, bz}}) {
                            int ox = o[0] + out.getStepX(), oz = o[1] + out.getStepZ();
                            if (column(level, ox, oz, base, foot - 1, stone)) set(level, new BlockPos(ox, foot, oz), stair(in, Half.BOTTOM));
                        }
                    }
                    if (s.kind() != Kind.HEEL && (s.kind() == Kind.GATE || (ax * 31 + az) % 3 != 0))
                        set(level, new BlockPos(ax, base + 2, az), SUN_CARVED.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, in));
                }
                case LEAN -> {
                    // both halves two blocks upright, then over a block outward, stairs filling the elbows: tipping out
                    for (int[] o : new int[][] {{ax, az}, {bx, bz}}) {
                        column(level, o[0], o[1], base, base + 1, stone);
                        set(level, new BlockPos(o[0], base + 2, o[1]), stair(out, Half.BOTTOM));
                        int ox = o[0] + out.getStepX(), oz = o[1] + out.getStepZ();
                        if (!column(level, ox, oz, base, base, stone)) continue; // propped on the ground under it
                        set(level, new BlockPos(ox, base + 1, oz), stair(in, Half.TOP));
                        set(level, new BlockPos(ox, base + 2, oz), stone);
                        set(level, new BlockPos(ox, base + 3, oz), o[0] == ax && o[1] == az ? stone : stair(along.getOpposite(), Half.BOTTOM));
                    }
                    int tx = ax + out.getStepX(), tz = az + out.getStepZ();
                    set(level, new BlockPos(tx, base + 4, tz), MEGALITH_SLAB.get().defaultBlockState());
                }
                case BROKEN -> {
                    // a two-wide stump snapped off jaggedly, its upper part lying outside it
                    column(level, ax, az, base, base + s.height(), stone);
                    column(level, bx, bz, base, base + s.height() - 1, stone);
                    set(level, new BlockPos(ax, base + s.height() + 1, az), stair(out, Half.BOTTOM));
                    set(level, new BlockPos(bx, base + s.height(), bz), stair(along.getOpposite(), Half.BOTTOM));
                    for (int k = 2; k <= 3; k++)
                        for (int[] o : new int[][] {{ax, az}, {bx, bz}}) lying(level, o[0] + out.getStepX() * k, o[1] + out.getStepZ() * k, k == 3 ? stair(in, Half.BOTTOM) : stone, g);
                }
                case FALLEN -> {
                    // long fallen outward, two wide, bedded half into the ground
                    for (int k = 0; k <= 2; k++)
                        for (int[] o : new int[][] {{ax, az}, {bx, bz}}) lying(level, o[0] + out.getStepX() * k, o[1] + out.getStepZ() * k, k == 2 ? stair(in, Half.BOTTOM) : stone, g);
                }
            }
        }

        /** The top of an upright stone: left square, worn to a slab, or broken off slanting. */
        private static void cap(WorldGenLevel level, BlockPos at, Stone s) {
            switch (s.top()) {
                case 1 -> set(level, at, MEGALITH_SLAB.get().defaultBlockState());
                case 2 -> set(level, at, stair(s.kind() == Kind.HEEL ? Direction.EAST : s.out(), Half.BOTTOM));
                default -> {}
            }
        }

        /** A block lying on the ground at x, z, bedded in (its column's top block turned to stone), near the level {@code g}. */
        private void lying(WorldGenLevel level, int x, int z, BlockState b, int g) {
            int lg = at(x, z);
            if (lg == Integer.MIN_VALUE || Math.abs(lg - g) > 1 || !taken.add(BlockPos.asLong(x, 0, z))) return;
            set(level, new BlockPos(x, lg, z), MEGALITH.get().defaultBlockState());
            set(level, new BlockPos(x, lg + 1, z), b);
        }

        /** The centre: a low stone, the Dawnheart Stone on top, and a flat slab before it on the west, facing the sunrise. */
        private void heart(WorldGenLevel level) {
            int g = at(c.getX(), c.getZ());
            if (g == Integer.MIN_VALUE) return;
            column(level, c.getX(), c.getZ(), g, g + 1, MEGALITH.get().defaultBlockState());
            set(level, new BlockPos(c.getX(), g + 2, c.getZ()), DawnheartStone.BLOCK.get().defaultBlockState());
            for (int y = g + 3; y <= g + 4; y++) set(level, new BlockPos(c.getX(), y, c.getZ()), Blocks.AIR.defaultBlockState());
            int wx = c.getX() - 2, wg = at(wx, c.getZ());
            if (free(wx, c.getZ()) && Math.abs(wg - g) <= 1) {
                taken.add(BlockPos.asLong(wx, 0, c.getZ()));
                set(level, new BlockPos(wx, wg + 1, c.getZ()), MEGALITH_SLAB.get().defaultBlockState());
            }
        }

        private void looseStone(WorldGenLevel level, int x, int z, int size) {
            int g = at(x, z);
            if (g == Integer.MIN_VALUE || !free(x, z)) return;
            BlockPos at = new BlockPos(x, g + 1, z);
            if (!level.getBlockState(at).isAir() || !level.getBlockState(at.below()).isSolid()) return;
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

        /** The top solid block of the column near the summit (snow layers, plants, powder snow and half steps are not ground), or MIN_VALUE. */
        int ground(WorldGenLevel level, int x, int z) {
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int y = c.getY() + 12; y >= c.getY() - 14; y--) {
                BlockState s = level.getBlockState(p.set(x, y, z));
                if (s.isAir() || s.canBeReplaced() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.is(BlockTags.SLABS) || s.is(BlockTags.STAIRS)) continue;
                if (mine(s)) return Integer.MIN_VALUE;
                if (s.isSolid() || s.is(Blocks.POWDER_SNOW)) return y;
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
