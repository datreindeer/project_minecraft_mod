package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.mechanical.Mechanical;
import com.mechanical.village.Medieval;
import com.mechanical.village.MedievalTown;
import com.mojang.serialization.MapCodec;

import net.minecraft.ChatFormatting;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.HolderSet;
import net.minecraft.network.chat.ClickEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.ComponentUtils;
import net.minecraft.server.level.ServerLevel;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.BiomeTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.StructureManager;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.RandomState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureType;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceSerializationContext;
import net.minecraft.world.level.levelgen.structure.pieces.StructurePieceType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * The walled town that takes the place of every vanilla village (docs/villages-plan.md; the vanilla villages structure set is
 * overridden in data), built for the climate at its middle: sandstone in the desert, acacia and thatch on the savanna, the
 * timber town elsewhere. One piece holding a seed, the main gate's spot, the size and that style: the whole town
 * follows from those ({@link MedievalTown}), planned once and kept while its chunks generate, each chunk placing its own
 * slice. Before building, everything above the town's ground that it does not build goes (trees, plants). The chunk holding
 * the square brings the townsfolk: one villager per few beds; they take the beds and work blocks themselves.
 */
public final class MedievalTownStructure extends Structure {
    public static final MapCodec<MedievalTownStructure> CODEC = simpleCodec(MedievalTownStructure::new);
    public static final StructureType<MedievalTownStructure> TYPE = () -> CODEC;
    public static final StructurePieceType.ContextlessType PIECE = Piece::new;
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Mechanical.MODID, "medieval_town");
    /** The piece's box reaches this far below and above the gate's level (earthworks, the church spire). */
    static final int BELOW = 32, ABOVE = 64;
    /** Logs why sites are refused (set by /medievalsample town). */
    public static volatile boolean debug;

    public MedievalTownStructure(StructureSettings settings) {
        super(settings);
    }

    @Override
    public StructureType<?> type() {
        return TYPE;
    }

    /** /locate villager_town: the nearest town worldgen puts down (like /locate structure, it misses hand-built ones). */
    @EventBusSubscriber(modid = Mechanical.MODID)
    static final class Locate {
        @SubscribeEvent
        static void register(RegisterCommandsEvent event) {
            // Brigadier merges this into vanilla's /locate
            event.getDispatcher().register(Commands.literal("locate").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(Commands.literal("villager_town").executes(ctx -> {
                        ServerLevel level = ctx.getSource().getLevel();
                        BlockPos at = BlockPos.containing(ctx.getSource().getPosition());
                        var town = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(ID).orElseThrow();
                        var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(town), at, 100, false);
                        if (found == null) {
                            ctx.getSource().sendFailure(Component.literal("No Villager Town nearby"));
                            return 0;
                        }
                        BlockPos p = found.getFirst();
                        int dist = (int) Math.hypot(p.getX() - at.getX(), p.getZ() - at.getZ());
                        ctx.getSource().sendSuccess(() -> Component.literal("Villager Town ").append(ComponentUtils.wrapInSquareBrackets(
                                Component.literal(p.getX() + ", ~, " + p.getZ())).withStyle(s -> s.withColor(ChatFormatting.GREEN)
                                .withClickEvent(new ClickEvent.SuggestCommand("/tp @s " + p.getX() + " ~ " + p.getZ()))))
                                .append(" distance " + dist), false);
                        return dist;
                    })));
        }
    }

    @EventBusSubscriber(modid = Mechanical.MODID)
    static final class Registration {
        @SubscribeEvent
        static void register(RegisterEvent event) {
            event.register(Registries.STRUCTURE_TYPE, ID, () -> TYPE);
            event.register(Registries.STRUCTURE_PIECE, ID, () -> PIECE);
        }
    }

    /** The placement grid's spacing in chunks. shortcut: a copy of data/minecraft/worldgen/structure_set/villages.json, change both together. */
    static final int SPACING = 48;

    /**
     * What the site in this chunk's grid cell may be: 2 a large town, 0 a village, -1 nothing. The cells go in groups of
     * two by two (about 1500 blocks a side): one of the four, by the world's seed, is the group's town, each of the others
     * a village two times in three. So the land has one town with a few villages round it, not a town on every hill.
     */
    static int size(long worldSeed, ChunkPos chunk) {
        int gx = Math.floorDiv(chunk.x(), SPACING), gz = Math.floorDiv(chunk.z(), SPACING);
        long group = mix(worldSeed ^ mix((long) (gx >> 1) * 0x9E3779B97F4A7C15L + (gz >> 1)));
        if ((group >>> 20 & 3) == ((gx & 1) | (gz & 1) << 1)) return 2;
        return Math.floorMod(mix(group + gx * 31L + gz * 17L) >>> 24, 3) == 0 ? -1 : 0;
    }

    /** Set while PlaceStructure builds a town where it was asked to. */
    static final ThreadLocal<Boolean> BY_HAND = ThreadLocal.withInitial(() -> false);

    private static long mix(long s) {
        s = (s ^ s >>> 31) * 0xBF58476D1CE4E5B9L;
        s = (s ^ s >>> 29) * 0x94D049BB133111EBL;
        return s ^ s >>> 32;
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!context.couldValidBiomeExistOnTopOfChunkCenter()) return Optional.empty();
        ChunkPos chunk = context.chunkPos();
        ChunkGenerator gen = context.chunkGenerator();
        long seed = context.random().nextLong();
        // the size it wants, or smaller where that does not fit: dry land with no more than a moderate rise across it
        // by hand (/structure, tests) the site is the caller's choice: any size, by the seed as before the grid's rule
        int want = BY_HAND.get() ? new int[] {0, 1, 1, 2}[(int) Math.floorMod(seed >>> 17, 4)] : size(context.seed(), chunk);
        for (int size = want; size >= 0; size--) {
            int[] dims = MedievalTown.dims(seed, size);
            int gx = chunk.getMiddleBlockX(), gz = chunk.getMiddleBlockZ() - dims[2] / 2;
            // mostly dry (a brook it fills is fine, a lake is not), and no more than a hill's rise across it: the town
            // levels the rest itself (MedievalTown.heights)
            List<Integer> heights = new ArrayList<>();
            int wet = 0, n = 0;
            for (int x = dims[0] - 4; x <= dims[1] + 4; x += 8)
                for (int z = -4; z <= dims[2] + 4; z += 8) {
                    int floor = gen.getBaseHeight(gx + x, gz + z, Heightmap.Types.OCEAN_FLOOR_WG, context.heightAccessor(), context.randomState());
                    int surface = gen.getBaseHeight(gx + x, gz + z, Heightmap.Types.WORLD_SURFACE_WG, context.heightAccessor(), context.randomState());
                    n++;
                    if (surface - floor > 3) wet += 100;
                    else if (surface != floor) wet++;
                    heights.add(floor);
                }
            heights.sort(null);
            // the middle nine tenths: one odd spike or pit does not spoil a site
            int lo = heights.get(heights.size() / 20), hi = heights.get(heights.size() - 1 - heights.size() / 20);
            if (debug) Mechanical.LOGGER.info("medieval town site {} size {}: wet {}/{}, rise {}", chunk, size, wet, n, hi - lo);
            if (wet * 100 > n * 8) continue;
            if (hi - lo > 20 + 3 * size) continue;
            BlockPos gate = new BlockPos(gx, heights.get(heights.size() / 2), gz);
            int chosen = size;
            // the climate at the middle of the town decides how all of it is built
            Medieval.Style style = style(context.biomeResolver().getNoiseBiome(QuartPos.fromBlock(gx + (dims[0] + dims[1]) / 2),
                    QuartPos.fromBlock(gate.getY()), QuartPos.fromBlock(gz + dims[2] / 2)));
            return Optional.of(new GenerationStub(gate, builder -> builder.addPiece(new Piece(seed, gate, chosen, style))));
        }
        return Optional.empty();
    }

    /** Sandstone towns where the desert villages stood, acacia and thatch on the savanna, the timber town elsewhere. */
    static Medieval.Style style(Holder<Biome> biome) {
        return biome.is(BiomeTags.HAS_VILLAGE_DESERT) ? Medieval.Style.DESERT : biome.is(BiomeTags.HAS_VILLAGE_SAVANNA) ? Medieval.Style.SAVANNA : Medieval.Style.TEMPERATE;
    }

    /** A planned town with its blocks sorted by chunk. */
    private record Planned(MedievalTown town, Map<Long, List<Map.Entry<BlockPos, BlockState>>> byChunk) {}

    /** The last few towns planned: their chunks generate close together in time, often on several threads. */
    private static final Map<String, Planned> PLANNED = new LinkedHashMap<>(8, 0.75f, true) {
        @Override
        protected boolean removeEldestEntry(Map.Entry<String, Planned> eldest) {
            return size() > 6;
        }
    };

    private static Planned planned(long seed, BlockPos gate, int size, Medieval.Style style, ChunkGenerator generator, WorldGenLevel level) {
        String key = seed + "@" + gate.asLong() + "/" + size + "/" + style;
        synchronized (PLANNED) {
            Planned p = PLANNED.get(key);
            if (p != null) return p;
            RandomState rs = level.getLevel().getChunkSource().randomState();
            MedievalTown town = MedievalTown.plan(gate, seed, size,
                    (x, z) -> generator.getBaseHeight(gate.getX() + x, gate.getZ() + z, Heightmap.Types.OCEAN_FLOOR_WG, level, rs) - gate.getY(), style,
                    com.mechanical.village.Heraldry.of(com.mechanical.village.Towns.id(startChunk(seed, gate, size))));
            Map<Long, List<Map.Entry<BlockPos, BlockState>>> byChunk = new HashMap<>();
            for (var e : town.blocks().blocks.entrySet()) byChunk.computeIfAbsent(ChunkPos.pack(e.getKey()), k -> new ArrayList<>()).add(e);
            p = new Planned(town, byChunk);
            Mechanical.LOGGER.info("Medieval town ({}) at {}: {}", style, gate.toShortString(), town.report().getFirst());
            PLANNED.put(key, p);
            return p;
        }
    }

    /** The chunk the town's structure starts in (the middle of the town, where findGenerationPoint was asked): its id. */
    static ChunkPos startChunk(long seed, BlockPos gate, int size) {
        return ChunkPos.containing(gate.offset(0, 0, MedievalTown.dims(seed, size)[2] / 2));
    }

    public static final class Piece extends StructurePiece {
        private final long seed;
        private final BlockPos gate;
        private final int size;
        private final Medieval.Style style;

        public BlockPos gate() {
            return gate;
        }

        /** The town's seed, size and style: all the roads need to find its gates and walls (MedievalTown.gateWays). */
        long townSeed() {
            return seed;
        }

        int size() {
            return size;
        }

        Medieval.Style style() {
            return style;
        }

        /** Inside the town wall (any height). */
        public boolean insideWalls(BlockPos pos) {
            int[] d = MedievalTown.dims(seed, size);
            int x = pos.getX() - gate.getX(), z = pos.getZ() - gate.getZ();
            return x > d[0] && x < d[1] && z > 0 && z < d[2];
        }

        Piece(long seed, BlockPos gate, int size, Medieval.Style style) {
            super(PIECE, 0, box(seed, gate, size));
            this.seed = seed;
            this.gate = gate;
            this.size = size;
            this.style = style;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            seed = tag.getLongOr("seed", 0);
            gate = BlockPos.of(tag.getLongOr("gate", 0));
            size = tag.getIntOr("size", 1);
            String s = tag.getStringOr("style", "");
            style = java.util.Arrays.stream(Medieval.Style.values()).filter(v -> v.name().equals(s)).findFirst().orElse(Medieval.Style.TEMPERATE);
        }

        /** A cell of the square in this chunk with room to stand (stalls, the well and lamps fill many): tried a dozen times. */
        private BlockPos freeSpot(WorldGenLevel level, RandomSource random, List<int[]> here, MedievalTown town) {
            for (int tries = 0; tries < 12; tries++) {
                int[] c = here.get(random.nextInt(here.size()));
                BlockPos spot = gate.offset(c[0], town.squareY(), c[1]);
                if (level.getBlockState(spot).isAir() && level.getBlockState(spot.above()).isAir()) return spot;
            }
            return null;
        }

        private static BoundingBox box(long seed, BlockPos gate, int size) {
            int[] d = MedievalTown.dims(seed, size);
            int m = MedievalTown.MARGIN;
            return new BoundingBox(gate.getX() + d[0] - m, gate.getY() - BELOW, gate.getZ() - m, gate.getX() + d[1] + m, gate.getY() + ABOVE, gate.getZ() + d[2] + m);
        }

        @Override
        protected void addAdditionalSaveData(StructurePieceSerializationContext context, CompoundTag tag) {
            tag.putLong("seed", seed);
            tag.putLong("gate", gate.asLong());
            tag.putInt("size", size);
            tag.putString("style", style.name());
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                BoundingBox box, ChunkPos chunkPos, BlockPos referencePos) {
            // no neighbour reactions while it goes up (a live world would drop half-placed lanterns, beds and plants as items);
            // the joints are set in a pass of their own below
            int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
            Planned planned = planned(seed, gate, size, style, generator, level);
            MedievalTown town = planned.town();
            // outside the wall the reshaped ground keeps what topped it before: its soil (podzol, snowy grass, sand) and
            // its small plants or snow, read before anything changes
            int w = box.getXSpan(), d = box.getZSpan();
            BlockState[] soil = new BlockState[w * d], cover = new BlockState[w * d];
            for (int x = box.minX(); x <= box.maxX(); x++)
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    int lx = x - gate.getX(), lz = z - gate.getZ();
                    if (!town.beyondWall(lx, lz) || town.surface(lx, lz) == MedievalTown.NONE) continue;
                    int old = gate.getY() + town.land(lx, lz), i = (x - box.minX()) * d + (z - box.minZ());
                    soil[i] = level.getBlockState(new BlockPos(x, old - 1, z));
                    cover[i] = level.getBlockState(new BlockPos(x, old, z));
                }
            // clear what grew on the town's ground: from its surface up, every column of this chunk it covers
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int x = box.minX(); x <= box.maxX(); x++)
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    int s = town.surface(x - gate.getX(), z - gate.getZ());
                    if (s == MedievalTown.NONE) continue;
                    int top = level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, x, z);
                    for (int y = gate.getY() + s; y <= Math.max(top, gate.getY() + s + 24); y++)
                        if (!level.getBlockState(p.set(x, y, z)).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), flags);
                }
            List<Map.Entry<BlockPos, BlockState>> mine = planned.byChunk().getOrDefault(chunkPos.pack(), List.of());
            for (var e : mine) if (box.isInside(e.getKey())) level.setBlock(e.getKey(), e.getValue(), flags);
            // stair corners and the joints of panes, fences and walls; shortcut: blocks on a chunk edge join only what is
            // already placed, so a fence or pane there can miss its neighbour in the next chunk
            for (var e : mine) {
                BlockPos at = e.getKey();
                if (!box.isInside(at)) continue;
                BlockState old = level.getBlockState(at), shaped = Block.updateFromNeighbourShapes(old, level, at);
                if (shaped != old && !shaped.isAir()) level.setBlock(at, shaped, flags);
            }
            town.blocks().writeSigns(level, box::isInside);
            town.blocks().dressBanners(level, box::isInside);
            for (int x = box.minX(); x <= box.maxX(); x++)
                for (int z = box.minZ(); z <= box.maxZ(); z++) {
                    int i = (x - box.minX()) * d + (z - box.minZ());
                    if (soil[i] == null) continue;
                    BlockPos top = new BlockPos(x, gate.getY() + town.surface(x - gate.getX(), z - gate.getZ()) - 1, z);
                    if (!level.getBlockState(top).is(Blocks.GRASS_BLOCK)) continue; // paved, the wall's footing, or the desert town's sand
                    if (soil[i].is(net.minecraft.tags.BlockTags.DIRT) || soil[i].is(net.minecraft.tags.BlockTags.SAND) || soil[i].is(Blocks.SNOW_BLOCK))
                        level.setBlock(top, soil[i], flags);
                    BlockPos above = top.above();
                    BlockState c = cover[i];
                    boolean small = c.is(Blocks.SNOW) || c.is(Blocks.SHORT_GRASS) || c.is(Blocks.FERN) || c.is(net.minecraft.tags.BlockTags.SMALL_FLOWERS);
                    if (small && level.getBlockState(above).isAir() && c.canSurvive(level, above)) level.setBlock(above, c, flags);
                }
            // a signpost beside the road outside the main gate (the road leaves it dead straight: the post stands well clear of it)
            Signposts.place(level, box, gate.getX() + 7, gate.getZ() - 9);
            // the mayor, in his hall, whichever chunk holds it
            BlockPos hall = town.mayorHall();
            if (hall != null && box.isInside(gate.offset(hall))) {
                BlockPos at = gate.offset(hall);
                StoneAgeFeature.spawn(level, random, com.mechanical.village.TownFolk.MAYOR.get(), at, m -> m.setup(at));
            }
            // each house its household: one villager to a bed, born at home and bound to that bed, the first to the house's work
            // block; now and then the youngest of a family of two or more is a child
            for (var home : town.blocks().homes.values()) {
                if (home.beds().isEmpty() || !box.isInside(home.beds().getFirst())) continue;
                int n = home.beds().size();
                boolean child = n >= 2 && random.nextInt(100) < 35;
                for (int i = 0; i < n; i++) {
                    BlockPos bed = home.beds().get(i), work = i == 0 ? home.work()[0] : null;
                    boolean baby = child && i == n - 1;
                    StoneAgeFeature.spawn(level, random, net.minecraft.world.entity.EntityTypes.VILLAGER, bed, v -> {
                        com.mechanical.village.Households.bind(v, bed, work);
                        if (baby) v.setAge(-24000);
                    });
                }
            }
            // the gates' sentries, spear and shield, and a crossbowman on each stretch of the wall walk
            var arms = town.blocks().arms;
            for (var sentry : town.sentries()) {
                BlockPos at = gate.offset(sentry.pos());
                if (!box.isInside(at)) continue;
                StoneAgeFeature.spawn(level, random, com.mechanical.village.TownFolk.GUARD.get(), at, g -> g.setupSentry(at, sentry.yaw(), arms));
            }
            for (BlockPos[] route : town.wallRoutes()) {
                BlockPos a = gate.offset(route[0]), b = gate.offset(route[1]);
                if (!box.isInside(a)) continue;
                StoneAgeFeature.spawn(level, random, com.mechanical.village.TownFolk.GUARD.get(), a, g -> g.setupWall(a, b));
            }
            List<int[]> square = town.squareCells();
            if (square.isEmpty()) return;
            int[] mid = square.get(square.size() / 2);
            if (!box.isInside(gate.offset(mid[0], town.squareY(), mid[1]))) return;
            // the townsfolk, on the square: one for every three beds, at least six
            List<int[]> here = new ArrayList<>();
            for (int[] c : square) if (box.isInside(gate.offset(c[0], town.squareY(), c[1]))) here.add(c);
            int folk = town.blocks().homes.isEmpty() ? Math.max(6, Math.min(30, town.beds() / 3)) : 0; // everyone lives in a house now
            for (int i = 0; i < folk; i++) {
                int[] c = here.get(random.nextInt(here.size()));
                BlockPos spot = gate.offset(c[0], town.squareY(), c[1]);
                if (!level.getBlockState(spot).isAir() || !level.getBlockState(spot.above()).isAir()) continue;
                StoneAgeFeature.spawn(level, random, net.minecraft.world.entity.EntityTypes.VILLAGER, spot, v -> {});
            }
            // the watch: a few guards for each gate and the square, swords and bows by turns, sent off to their posts
            List<BlockPos> posts = town.posts();
            int guards = 3 + 2 * size;
            for (int i = 0; i < guards; i++) {
                BlockPos spot = freeSpot(level, random, here, town), post = gate.offset(posts.get(i % posts.size()));
                if (spot == null) continue;
                boolean bow = i % 2 == 1;
                StoneAgeFeature.spawn(level, random, com.mechanical.village.TownFolk.GUARD.get(), spot, g -> g.setup(post, bow));
            }
            // the town's Wizard, on the square: he keeps to it and sells magic goods
            BlockPos wizardSpot = freeSpot(level, random, here, town);
            if (wizardSpot != null) StoneAgeFeature.spawn(level, random, com.mechanical.people.Wizards.TOWN_WIZARD.get(), wizardSpot, wz -> wz.settle(wizardSpot));
            // the workers, who sell nothing: they sleep in the storehouse, bring their goods there and keep the town going
            BlockPos store = town.storehouse();
            if (store == null) return;
            BlockPos storeAt = gate.offset(store), out = gate.offset(town.outsideGate());
            List<BlockPos> lamps = town.lamps().stream().map(gate::offset).toList(), beat = town.beat().stream().map(gate::offset).toList();
            List<com.mechanical.village.TownWorker.Role> roles = new ArrayList<>(List.of(com.mechanical.village.TownWorker.Role.WOODCUTTER,
                    com.mechanical.village.TownWorker.Role.MINER, com.mechanical.village.TownWorker.Role.LAMPLIGHTER, com.mechanical.village.TownWorker.Role.SWEEPER,
                    com.mechanical.village.TownWorker.Role.DROVER)); // one drover to a town: the only way to farm animals
            if (size > 0) roles.add(com.mechanical.village.TownWorker.Role.MESSENGER);
            if (size > 1) roles.add(com.mechanical.village.TownWorker.Role.WOODCUTTER);
            for (var role : roles) {
                BlockPos spot = freeSpot(level, random, here, town);
                if (spot == null) continue;
                StoneAgeFeature.spawn(level, random, com.mechanical.village.TownFolk.WORKER.get(), spot, wk -> wk.setup(role, storeAt, storeAt, out, lamps, beat));
            }
        }
    }
}
