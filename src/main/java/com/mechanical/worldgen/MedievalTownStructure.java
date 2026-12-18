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
    public static final MapCodec<MedievalTownStructure> CODEC = com.mojang.serialization.codecs.RecordCodecBuilder.mapCodec(i -> i.group(settingsCodec(i),
            com.mojang.serialization.Codec.BOOL.optionalFieldOf("village", false).forGetter(s -> s.village)).apply(i, MedievalTownStructure::new));
    public static final StructureType<MedievalTownStructure> TYPE = () -> CODEC;
    public static final StructurePieceType.ContextlessType PIECE = Piece::new;
    public static final Identifier ID = Identifier.fromNamespaceAndPath(Mechanical.MODID, "medieval_town");
    public static final Identifier VILLAGE_ID = Identifier.fromNamespaceAndPath(Mechanical.MODID, "medieval_village");
    /**
     * The farming village (worldgen/structure/medieval_village.json, on a finer grid of its own): it only stands within
     * sight of a town, and belongs to it.
     */
    public final boolean village;
    /** The piece's box reaches this far below and above the gate's level (earthworks, the church spire). */
    static final int BELOW = 32, ABOVE = 64;
    /** Logs why sites are refused (set by /medievalsample town). */
    public static volatile boolean debug;

    public MedievalTownStructure(StructureSettings settings, boolean village) {
        super(settings);
        this.village = village;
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
                        var land = com.mechanical.village.TownLands.nearest(level, at.getX(), at.getZ(), 12000, false);
                        if (land != null) return located(ctx.getSource(), at, new BlockPos(land.x(), 0, land.z()));
                        var town = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(ID).orElseThrow();
                        var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, HolderSet.direct(town), at, 100, false);
                        if (found == null) {
                            ctx.getSource().sendFailure(Component.literal("No Villager Town nearby"));
                            return 0;
                        }
                        return located(ctx.getSource(), at, found.getFirst());
                    }))
                    .then(Commands.literal("poor_village").executes(ctx -> { // the poor villages between the town lands (docs/town-lands-plan.md phase 10)
                        BlockPos at = BlockPos.containing(ctx.getSource().getPosition());
                        var village = com.mechanical.village.TownLands.nearest(ctx.getSource().getLevel(), at.getX(), at.getZ(), 6000, true);
                        if (village == null) {
                            ctx.getSource().sendFailure(Component.literal("No Poor Village nearby"));
                            return 0;
                        }
                        return located(ctx.getSource(), at, new BlockPos(village.x(), 0, village.z()), "Poor Village ");
                    })));
        }

        private static int located(net.minecraft.commands.CommandSourceStack source, BlockPos at, BlockPos p) {
            return located(source, at, p, "Villager Town ");
        }

        private static int located(net.minecraft.commands.CommandSourceStack source, BlockPos at, BlockPos p, String what) {
            int dist = (int) Math.hypot(p.getX() - at.getX(), p.getZ() - at.getZ());
            source.sendSuccess(() -> Component.literal(what).append(ComponentUtils.wrapInSquareBrackets(
                                Component.literal(p.getX() + ", ~, " + p.getZ())).withStyle(s -> s.withColor(ChatFormatting.GREEN)
                                .withClickEvent(new ClickEvent.SuggestCommand("/tp @s " + p.getX() + " ~ " + p.getZ()))))
                                .append(" distance " + dist), false);
            return dist;
        }
    }

    /**
     * /town rebuild (gamemaster): the town or village the caller stands in, torn down and built again to the drawn plans
     * (docs/villages-plan.md): an old large town as the large planned town, a middling one as the smaller town, an old
     * village as a farming village of the group's town. Its main gate, its name and everyone's standing with it stay; its
     * folk are replaced. A town already of the new kind is built afresh the same way (after an update of the plans).
     */
    @EventBusSubscriber(modid = Mechanical.MODID)
    static final class Rebuild {
        @SubscribeEvent
        static void register(RegisterCommandsEvent event) {
            event.getDispatcher().register(Commands.literal("town").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                    .then(Commands.literal("rebuild").executes(ctx -> {
                        ServerLevel level = ctx.getSource().getLevel();
                        BlockPos pos = BlockPos.containing(ctx.getSource().getPosition());
                        var land = com.mechanical.village.TownLands.at(level, pos);
                        if (land != null) return say(ctx.getSource(), (land.village() ? "Rebuilding the village: " : "Rebuilding the town land: ") + com.mechanical.village.TownLands.rebuild(level, land, JOBS::add) + " chunks");
                        java.util.function.BooleanSupplier build = () -> {
                            String why = rebuild(level, pos);
                            if (why.startsWith("!")) ctx.getSource().sendFailure(Component.literal(why.substring(1)));
                            else say(ctx.getSource(), why);
                            return true;
                        };
                        var start = townAt(level, pos);
                        if (start.isValid() && start.getPieces().getFirst() instanceof Piece old) {
                            say(ctx.getSource(), "Planning the town, it is rebuilt in a moment");
                            whenPlanned(level, renewed(level, start.getChunkPos(), old), build);
                        } else build.getAsBoolean();
                        return 1;
                    }))
                    .then(Commands.literal("residents").executes(ctx -> residents(ctx.getSource(), false))
                            .then(Commands.literal("respawn").executes(ctx -> residents(ctx.getSource(), true))))
                    .then(Commands.literal("clear").executes(ctx -> say(ctx.getSource(), clear(ctx.getSource().getLevel(), ctx.getSource(), false)))
                            .then(Commands.literal("all").executes(ctx -> say(ctx.getSource(), clear(ctx.getSource().getLevel(), ctx.getSource(), true)))))
                    .then(Commands.literal("generate").executes(ctx -> say(ctx.getSource(), generate(ctx.getSource().getLevel(), ctx.getSource())))));
        }

        /** Work left over is dropped with the server: the command is given again. */
        @SubscribeEvent
        static void onStop(net.neoforged.neoforge.event.server.ServerStoppingEvent event) {
            JOBS.clear();
            wait = 0;
            force(event.getServer().overworld(), null, false);
        }

        /** /town residents [respawn]: who lives in the town land the caller stands in; respawn sets everyone down afresh where the clock says. */
        private static int residents(net.minecraft.commands.CommandSourceStack source, boolean again) {
            String what = com.mechanical.village.TownResidents.report(source.getLevel(), BlockPos.containing(source.getPosition()), again);
            if (what.startsWith("!")) {
                source.sendFailure(Component.literal(what.substring(1)));
                return 0;
            }
            return say(source, what);
        }

        private static int say(net.minecraft.commands.CommandSourceStack source, String what) {
            source.sendSuccess(() -> Component.literal(what), true);
            return 1;
        }

        /** One piece of the queued work a tick, until one of them was heavy (returned true) or 30 ms are gone. */
        @SubscribeEvent
        static void onTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
            if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != net.minecraft.world.level.Level.OVERWORLD) return;
            if (wait > 0 && wait-- > 0) return;
            long t = System.nanoTime();
            for (java.util.function.BooleanSupplier job; System.nanoTime() - t < 30_000_000L && wait == 0 && (job = JOBS.poll()) != null;) if (job.getAsBoolean()) break;
        }
    }

    /** The work of /town clear and /town generate, a town at a time so the server keeps ticking. */
    private static final java.util.ArrayDeque<java.util.function.BooleanSupplier> JOBS = new java.util.ArrayDeque<>();
    /** Ticks the queue rests (a town's chunks were just loaded: its folk are read from disk a moment later). */
    private static int wait;

    /** The chunks kept loaded for the town being cleared: given back when it is gone, or when the server stops first. */
    private static BoundingBox forced;

    private static void force(ServerLevel level, BoundingBox box, boolean on) {
        if (on) forced = box;
        if (forced == null) return;
        for (int cx = forced.minX() >> 4; cx <= forced.maxX() >> 4; cx++)
            for (int cz = forced.minZ() >> 4; cz <= forced.maxZ() >> 4; cz++) level.setChunkForced(cx, cz, on);
        if (!on) forced = null;
    }

    /** Plans the town on a worker thread (a plan can outlast the watchdog's 60 s tick), then does the job on the server thread. */
    private static void whenPlanned(ServerLevel level, Piece piece, java.util.function.BooleanSupplier then) {
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        var plan = java.util.concurrent.CompletableFuture.runAsync(
                () -> planned(piece.seed, piece.gate, piece.size, piece.style, piece.seat, generator, level), net.minecraft.util.Util.backgroundExecutor());
        JOBS.addFirst(new java.util.function.BooleanSupplier() {
            @Override
            public boolean getAsBoolean() {
                if (!plan.isDone()) {
                    JOBS.addFirst(this);
                    return true;
                }
                plan.join();
                return then.getAsBoolean();
            }
        });
    }

    /** Every town start whose ground reaches into this chunk. */
    private static List<net.minecraft.world.level.levelgen.structure.StructureStart> startsAt(ServerLevel level, ChunkPos chunk) {
        List<net.minecraft.world.level.levelgen.structure.StructureStart> found = new ArrayList<>();
        level.getChunk(chunk.x(), chunk.z()).getAllReferences().forEach((structure, refs) -> {
            if (!(structure instanceof MedievalTownStructure)) return;
            for (long ref : refs) {
                ChunkPos c = ChunkPos.unpack(ref);
                var start = level.getChunk(c.x(), c.z(), net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS).getStartForStructure(structure);
                if (start != null && start.isValid() && start.getPieces().getFirst() instanceof Piece) found.add(start);
            }
        });
        return found;
    }

    /**
     * /town clear [all]: every old town (of the sizes before the drawn plans; with "all", the new ones too) in explored
     * land is taken away, down to the land as it lay before the town. Explored: its middle has been loaded once
     * (Landmarks). What it started.
     */
    public static String clear(ServerLevel level, net.minecraft.commands.CommandSourceStack source, boolean all) {
        int[] n = new int[2];
        for (var mark : List.copyOf(com.mechanical.dashboard.Landmarks.get(level).all())) {
            if (!mark.kind().equals("town")) continue;
            n[0]++;
            JOBS.add(() -> { // its chunks stay loaded until it is gone, so that its folk are there to be taken along
                for (var start : startsAt(level, new ChunkPos(mark.x() >> 4, mark.z() >> 4))) {
                    Piece piece = (Piece) start.getPieces().getFirst();
                    BlockPos c = start.getBoundingBox().getCenter();
                    if (c.getX() != mark.x() || c.getZ() != mark.z() || !all && MedievalTown.planned(piece.size)) continue;
                    BoundingBox box = start.getBoundingBox();
                    force(level, box, true);
                    wait = 40;
                    whenPlanned(level, piece, () -> {
                        raze(level, start);
                        force(level, null, false);
                        n[1]++;
                        Mechanical.LOGGER.info("Town at {} {} taken away ({} of {} looked at)", mark.x(), mark.z(), n[1], n[0]);
                        return true;
                    });
                    return true;
                }
                return false;
            });
        }
        // names the map still holds for towns that are gone (clearing before v0.384.1 left them)
        for (var village : List.copyOf(com.mechanical.dashboard.Villages.get(level).all())) {
            JOBS.add(() -> {
                ChunkPos c = ChunkPos.unpack(village.start());
                var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
                if (level.getChunk(c.x(), c.z(), net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS).getAllStarts().entrySet().stream()
                        .noneMatch(e -> e.getValue().isValid() && registry.wrapAsHolder(e.getKey()).is(net.minecraft.tags.StructureTags.VILLAGE)))
                    com.mechanical.dashboard.Villages.get(level).remove(village.start());
                return false;
            });
        }
        JOBS.add(() -> {
            if (source != null) source.sendSuccess(() -> Component.literal("Town clearing done: " + n[1] + " taken away, " + (n[0] - n[1]) + " left standing"), true);
            return false;
        });
        return "Clearing " + (all ? "every town" : "the old towns") + " among " + n[0] + " known ones, one at a time";
    }

    /** The town goes: its folk, everything it built, and its place in the world's records. The land is left as it lay before, bare. */
    static void raze(ServerLevel level, net.minecraft.world.level.levelgen.structure.StructureStart start) {
        Piece old = (Piece) start.getPieces().getFirst();
        BoundingBox box = old.getBoundingBox();
        List<net.minecraft.world.level.chunk.LevelChunk> chunks = new ArrayList<>();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) chunks.add(level.getChunk(cx, cz));
        evict(level, box);
        MedievalTown town = planned(old.seed, old.gate, old.size, old.style, old.seat, level.getChunkSource().getGenerator(), level).town();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        boolean sand = old.style == Medieval.Style.DESERT;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++)
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                int lx = x - old.gate.getX(), lz = z - old.gate.getZ();
                if (town.surface(lx, lz) == MedievalTown.NONE) continue; // the town never touched this column
                int ground = old.gate.getY() + town.land(lx, lz);
                for (int y = ground; y <= old.gate.getY() + ABOVE; y++)
                    if (!level.getBlockState(p.set(x, y, z)).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), flags);
                // earth where the town had cut lower or dug cellars, and over its paving
                level.setBlock(p.set(x, ground - 1, z), (sand ? Blocks.SAND : Blocks.GRASS_BLOCK).defaultBlockState(), flags);
                for (int y = ground - 2, low = Math.min(ground, old.gate.getY() + town.surface(lx, lz)) - 12; y > low; y--) {
                    BlockState b = level.getBlockState(p.set(x, y, z));
                    if (!b.isSolidRender() || PlaceStructure.built(b)) level.setBlock(p, (sand ? Blocks.SANDSTONE : Blocks.DIRT).defaultBlockState(), flags);
                }
            }
        // its signpost outside the main gate stands on land the town left alone
        for (int y = box.minY(); y <= box.maxY(); y++)
            if (level.getBlockState(p.set(old.gate.getX() + 7, y, old.gate.getZ() - 9)).is(Signposts.SIGNPOST.get())) level.setBlock(p, Blocks.AIR.defaultBlockState(), flags);
        var structure = start.getStructure();
        ChunkPos at = start.getChunkPos();
        level.getChunk(at.x(), at.z()).setStartForStructure(structure, net.minecraft.world.level.levelgen.structure.StructureStart.INVALID_START);
        for (var chunk : chunks) {
            var refs = chunk.getReferencesForStructure(structure);
            if (refs.contains(at.pack())) refs.remove(at.pack());
            chunk.markUnsaved();
        }
        BlockPos c = box.getCenter();
        com.mechanical.dashboard.Landmarks.remove(level, "town", c.getX(), c.getZ());
        com.mechanical.dashboard.Villages.get(level).remove(at.pack()); // its name and outline on the map
    }

    /** Razes the town or village whose ground holds pos (tests); false when none stands there. */
    public static boolean razeAt(ServerLevel level, BlockPos pos) {
        for (var start : startsAt(level, ChunkPos.containing(pos))) {
            raze(level, start);
            return true;
        }
        return false;
    }

    /** A town's folk, beasts and loose items leave. shortcut: entities of chunks nobody is near may not be read from disk yet, those stay. */
    private static int evict(ServerLevel level, BoundingBox box) {
        int gone = 0;
        for (var e : level.getEntitiesOfClass(net.minecraft.world.entity.Entity.class, net.minecraft.world.phys.AABB.of(box).inflate(0, 32, 0),
                e -> e instanceof net.minecraft.world.entity.npc.villager.Villager || e instanceof com.mechanical.village.TownGuard
                        || e instanceof com.mechanical.village.TownMayor || e instanceof com.mechanical.village.TownWorker
                        || e instanceof com.mechanical.people.Wizard w && w.isTownWizard() || e instanceof net.minecraft.world.entity.item.ItemEntity
                        || e instanceof net.minecraft.world.entity.animal.Animal a && a.getData(com.mechanical.village.Towns.BEAST))) {
            e.discard();
            gone++;
        }
        return gone;
    }

    /**
     * /town generate: in land explored already, where worldgen no longer builds anything, the towns and villages it would
     * build today are built: at every site of the two grids whose chunk exists, as worldgen would choose and judge it
     * (size by the grid, level dry ground, a village only by its town). Players' buildings and standing towns are left alone.
     * What it started.
     */
    public static String generate(ServerLevel level, net.minecraft.commands.CommandSourceStack source) {
        java.util.Set<Long> regions = new java.util.HashSet<>();
        var folder = net.minecraft.world.level.dimension.DimensionType.getStorageFolder(level.dimension(),
                level.getServer().getWorldPath(net.minecraft.world.level.storage.LevelResource.ROOT)).resolve("region");
        try (var files = java.nio.file.Files.list(folder)) {
            files.forEach(f -> {
                String[] part = f.getFileName().toString().split("\\.");
                if (part.length == 4 && part[0].equals("r") && part[3].equals("mca"))
                    try {
                        regions.add(ChunkPos.pack(Integer.parseInt(part[1]), Integer.parseInt(part[2])));
                    } catch (NumberFormatException ignored) {
                    }
            });
        } catch (java.io.IOException e) {
            return "Could not read the world's region folder " + folder + ": " + e;
        }
        int[] n = new int[3];
        List<String> refused = new ArrayList<>();
        var sets = level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);
        String[][] grids = {{"minecraft:villages", "medieval_town"}, {"mechanical:medieval_villages", "medieval_village"}}; // the towns first: the villages gather round them
        for (String[] grid : grids) {
            var placement = sets.get(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE_SET, Identifier.parse(grid[0]))).map(h -> h.value().placement()).orElse(null);
            if (!(placement instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement spread)) continue;
            int sp = spread.spacing();
            java.util.Set<Long> cells = new java.util.LinkedHashSet<>();
            for (long r : regions) {
                ChunkPos region = ChunkPos.unpack(r);
                for (int gx = Math.floorDiv(region.x() * 32, sp); gx <= Math.floorDiv(region.x() * 32 + 31, sp); gx++)
                    for (int gz = Math.floorDiv(region.z() * 32, sp); gz <= Math.floorDiv(region.z() * 32 + 31, sp); gz++) cells.add(ChunkPos.pack(gx, gz));
            }
            for (long cell : cells) {
                ChunkPos g = ChunkPos.unpack(cell), c = spread.getPotentialStructureChunk(level.getSeed(), g.x() * sp, g.z() * sp);
                if (!regions.contains(ChunkPos.pack(c.x() >> 5, c.z() >> 5))) continue;
                if (grid[1].equals("medieval_town") && size(level.getSeed(), c) < 0) continue;
                n[0]++;
                java.util.function.BooleanSupplier build = () -> {
                    String why = PlaceStructure.place(level, grid[1], c.getMiddleBlockX(), c.getMiddleBlockZ(), false);
                    if (why == null) {
                        n[1]++;
                        Mechanical.LOGGER.info("{} built at {} {} ({} so far)", grid[1], c.getMiddleBlockX(), c.getMiddleBlockZ(), n[1]);
                    }
                    else {
                        Mechanical.LOGGER.info("{} not built at {} {}: {}", grid[1], c.getMiddleBlockX(), c.getMiddleBlockZ(), why);
                        if (why.startsWith("Buildings") || why.startsWith("A player")) refused.add(c.getMiddleBlockX() + " " + c.getMiddleBlockZ() + ": " + why);
                    }
                    return why == null;
                };
                JOBS.add(() -> {
                    // asked before planning, which takes seconds: most sites in an explored region are not generated themselves
                    if (!level.getChunk(c.x(), c.z(), net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS).getPersistedStatus()
                            .isOrAfter(net.minecraft.world.level.chunk.status.ChunkStatus.FULL)) return false;
                    var start = PlaceStructure.start(level, grid[1], c);
                    if (!start.isValid() || !(start.getPieces().getFirst() instanceof Piece piece)) return build.getAsBoolean();
                    whenPlanned(level, piece, build);
                    return true;
                });
            }
        }
        JOBS.add(() -> {
            if (source != null) source.sendSuccess(() -> Component.literal("Town generation done: " + n[1] + " towns and villages built at " + n[0]
                    + " sites looked at (the rest: unfit ground, no town near, a town already there, or land not generated yet)"
                    + (refused.isEmpty() ? "" : "; in the way: " + String.join("; ", refused))), true);
            return false;
        });
        return "Looking at " + n[0] + " sites in " + regions.size() + " explored regions, building one at a time";
    }

    private static net.minecraft.world.level.levelgen.structure.StructureStart townAt(ServerLevel level, BlockPos pos) {
        return level.structureManager().getStructureWithPieceAt(pos, net.minecraft.tags.StructureTags.VILLAGE);
    }

    /** The piece a rebuild of this town puts in its place: today's size for it, and the town it belongs to. */
    private static Piece renewed(ServerLevel level, ChunkPos at, Piece old) {
        long worldSeed = level.getSeed();
        ChunkPos seat = old.seat != null ? old.seat : at;
        int size = old.size;
        if (!MedievalTown.planned(size)) {
            size = size >= 2 ? MedievalTown.PLANNED : size == 1 ? MedievalTown.TOWN : MedievalTown.VILLAGE;
            if (size == MedievalTown.VILLAGE) { // it joins the large town of its group of four grid cells
                int gx = Math.floorDiv(at.x(), SPACING) & ~1, gz = Math.floorDiv(at.z(), SPACING) & ~1;
                var sets = level.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);
                var spread = sets.get(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE_SET, Identifier.withDefaultNamespace("villages")))
                        .map(h -> h.value().placement()).orElse(null);
                if (spread instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement rs)
                    for (int dx = 0; dx <= 1; dx++)
                        for (int dz = 0; dz <= 1; dz++) {
                            ChunkPos t = rs.getPotentialStructureChunk(worldSeed, (gx + dx) * SPACING, (gz + dz) * SPACING);
                            if (size(worldSeed, t) == MedievalTown.PLANNED) seat = t;
                        }
            }
        }
        return new Piece(old.seed, old.gate, size, old.style, seat);
    }

    /** Rebuilds the town whose ground holds pos; what was done, or "!" and why not. */
    public static String rebuild(ServerLevel level, BlockPos pos) {
        var start = townAt(level, pos);
        if (!start.isValid() || !(start.getPieces().getFirst() instanceof Piece old)) return "!Stand inside a town or village (one of the walled towns) to rebuild it";
        ChunkPos at = start.getChunkPos();
        Piece piece = renewed(level, at, old);
        int size = piece.size;
        BoundingBox box = piece.getBoundingBox().encapsulate(old.getBoundingBox());
        ChunkGenerator generator = level.getChunkSource().getGenerator();
        List<net.minecraft.world.level.chunk.LevelChunk> chunks = new ArrayList<>();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) chunks.add(level.getChunk(cx, cz));
        int gone = evict(level, box); // its folk go: the new town brings its own
        // the old town goes: everything over the new ground, and solid earth under it where the old one had dug lower
        MedievalTown town = planned(piece.seed, piece.gate, piece.size, piece.style, piece.seat, generator, level).town();
        int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = box.minX(); x <= box.maxX(); x++)
            for (int z = box.minZ(); z <= box.maxZ(); z++) {
                int lx = x - old.gate.getX(), lz = z - old.gate.getZ(), s = town.surface(lx, lz);
                if (s == MedievalTown.NONE) continue; // beyond the new town's bank, which reaches past all of the old one
                int ground = old.gate.getY() + s;
                for (int y = ground; y <= old.gate.getY() + ABOVE; y++)
                    if (!level.getBlockState(p.set(x, y, z)).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), flags);
                boolean sand = old.style == Medieval.Style.DESERT;
                for (int y = ground - 1; y > ground - 24 && !level.getBlockState(p.set(x, y, z)).isSolidRender(); y--)
                    level.setBlock(p, (sand ? y == ground - 1 ? Blocks.SAND : Blocks.SANDSTONE : y == ground - 1 ? Blocks.GRASS_BLOCK : Blocks.DIRT).defaultBlockState(), flags);
            }
        var structure = start.getStructure();
        var fresh = new net.minecraft.world.level.levelgen.structure.StructureStart(structure, at, start.getReferences(),
                new net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer(List.of(piece)));
        for (var chunk : chunks) {
            ChunkPos c = chunk.getPos();
            fresh.placeInChunk(level, level.structureManager(), generator, level.getRandom(), new BoundingBox(c.getMinBlockX(), level.getMinY(),
                    c.getMinBlockZ(), c.getMaxBlockX(), level.getMaxY(), c.getMaxBlockZ()), c);
        }
        level.getChunk(at.x(), at.z()).setStartForStructure(structure, fresh);
        for (var chunk : chunks) {
            chunk.addReferenceForStructure(structure, at.pack());
            chunk.markUnsaved();
        }
        return "Rebuilt as " + (size == MedievalTown.PLANNED ? "a large town" : size == MedievalTown.TOWN ? "a town" : "a farming village") + " (" + town.report().getFirst().split(", landmarks")[0]
                + "); " + gone + " of its old folk and loose items taken away";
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
     * What the site in this chunk's grid cell may be: the large planned town, the smaller town, or -1 nothing. The cells go
     * in groups of two by two (about 1500 blocks a side): one of the four, by the world's seed, is the group's large town,
     * each of the others a smaller town one time in three. The villages are not on this grid: they gather round the towns
     * ({@link #parentTown}).
     */
    static int size(long worldSeed, ChunkPos chunk) {
        int gx = Math.floorDiv(chunk.x(), SPACING), gz = Math.floorDiv(chunk.z(), SPACING);
        long group = mix(worldSeed ^ mix((long) (gx >> 1) * 0x9E3779B97F4A7C15L + (gz >> 1)));
        if ((group >>> 20 & 3) == ((gx & 1) | (gz & 1) << 1)) return MedievalTown.PLANNED;
        return Math.floorMod(mix(group + gx * 31L + gz * 17L) >>> 24, 3) == 0 ? MedievalTown.TOWN : -1;
    }

    /** Set while PlaceStructure builds a town where it was asked to. */
    static final ThreadLocal<Boolean> BY_HAND = ThreadLocal.withInitial(() -> false);

    private static long mix(long s) {
        s = (s ^ s >>> 31) * 0xBF58476D1CE4E5B9L;
        s = (s ^ s >>> 29) * 0x94D049BB133111EBL;
        return s ^ s >>> 32;
    }

    /**
     * Whether a town of these wall lines fits with its main gate at gx,gz: mostly dry (a brook it fills is fine, a lake is
     * not) and no more than {@code rise} blocks across it, since the planned town levels all of its ground and joins the
     * land with a gentle bank. The height it then stands at, or null.
     */
    private static Integer fits(GenerationContext context, int gx, int gz, int[] dims, int rise, String what) {
        ChunkGenerator gen = context.chunkGenerator();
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
        if (debug) Mechanical.LOGGER.info("medieval town site {} {}: wet {}/{}, rise {}", gx + "," + gz, what, wet, n, hi - lo);
        return wet * 100 > n * 8 || hi - lo > rise ? null : heights.get(heights.size() / 2);
    }

    /** The size the town of grid chunk {@code chunk} really gets (the large one makes do with the smaller plan where it must), and its height; null if none. */
    private static int[] townSite(GenerationContext context, ChunkPos chunk, int want) {
        for (int size = want; size >= MedievalTown.PLANNED && size <= MedievalTown.TOWN; size++) {
            int[] dims = MedievalTown.dims(0, size);
            int gx = chunk.getMiddleBlockX(), gz = chunk.getMiddleBlockZ() - dims[2] / 2;
            Integer y = fits(context, gx, gz, dims, BY_HAND.get() ? 24 : 16, "size " + size);
            if (y != null) return new int[] {size, y};
        }
        return null;
    }

    @Override
    public Optional<GenerationStub> findGenerationPoint(GenerationContext context) {
        if (!BY_HAND.get()) return Optional.empty(); // the town lands (village.TownLands) replace the old towns and villages: built only by hand now
        if (!context.couldValidBiomeExistOnTopOfChunkCenter()) return Optional.empty();
        ChunkPos chunk = context.chunkPos();
        long seed = context.random().nextLong();
        int size;
        BlockPos gate;
        ChunkPos parent = null;
        if (village) {
            parent = BY_HAND.get() ? chunk : parentTown(context, chunk);
            if (parent == null) return Optional.empty();
            size = MedievalTown.VILLAGE;
            int[] dims = MedievalTown.dims(seed, size);
            int gx = chunk.getMiddleBlockX(), gz = chunk.getMiddleBlockZ() - dims[2] / 2;
            Integer y = fits(context, gx, gz, dims, BY_HAND.get() ? 24 : 12, "village");
            if (y == null) return Optional.empty();
            gate = new BlockPos(gx, y, gz);
        } else {
            // by hand (/structure, tests) the site is the caller's choice: either town, by the seed
            int[] site = townSite(context, chunk, BY_HAND.get() ? (seed >>> 17 & 1) == 0 ? MedievalTown.PLANNED : MedievalTown.TOWN : size(context.seed(), chunk));
            if (site == null) return Optional.empty();
            size = site[0];
            gate = new BlockPos(chunk.getMiddleBlockX(), site[1], chunk.getMiddleBlockZ() - MedievalTown.dims(seed, size)[2] / 2);
        }
        int[] dims = MedievalTown.dims(seed, size);
        // the climate at the middle of the town decides how all of it is built
        Medieval.Style style = style(context.biomeResolver().getNoiseBiome(QuartPos.fromBlock(gate.getX() + (dims[0] + dims[1]) / 2),
                QuartPos.fromBlock(gate.getY()), QuartPos.fromBlock(gate.getZ() + dims[2] / 2)));
        int chosen = size;
        ChunkPos seat = parent;
        return Optional.of(new GenerationStub(gate, builder -> builder.addPiece(new Piece(seed, gate, chosen, style, seat))));
    }

    /** What each town grid chunk comes to (its size, or -1), kept a while: every village candidate near it asks. */
    private static final Map<Long, Integer> TOWN_SITES = new java.util.concurrent.ConcurrentHashMap<>();

    /**
     * The town a village in {@code chunk} would belong to: one whose middle lies 150 to 256 blocks off along the farther
     * axis (near, but its bank clear of the town's), and that really stands there: two or three villages a town.
     * Null: no village here.
     */
    private static ChunkPos parentTown(GenerationContext context, ChunkPos chunk) {
        long seed = context.seed();
        var sets = context.registryAccess().lookupOrThrow(Registries.STRUCTURE_SET);
        var towns = sets.get(net.minecraft.resources.ResourceKey.create(Registries.STRUCTURE_SET, Identifier.withDefaultNamespace("villages")));
        if (towns.isEmpty() || !(towns.get().value().placement() instanceof net.minecraft.world.level.levelgen.structure.placement.RandomSpreadStructurePlacement spread)) return null;
        int sp = spread.spacing();
        for (int gx = Math.floorDiv(chunk.x(), sp) - 1; gx <= Math.floorDiv(chunk.x(), sp) + 1; gx++)
            for (int gz = Math.floorDiv(chunk.z(), sp) - 1; gz <= Math.floorDiv(chunk.z(), sp) + 1; gz++) {
                ChunkPos t = spread.getPotentialStructureChunk(seed, gx * sp, gz * sp);
                int want = size(seed, t), far = 16 * Math.max(Math.abs(t.x() - chunk.x()), Math.abs(t.z() - chunk.z()));
                if (want < 0 || far < 150 || far > 256) continue;
                if (TOWN_SITES.size() > 4000) TOWN_SITES.clear();
                int got = TOWN_SITES.computeIfAbsent(mix(seed) ^ t.pack(), k -> {
                    int[] site = townSite(context, t, want);
                    if (site == null) return -1;
                    int[] dims = MedievalTown.dims(0, site[0]);
                    // as the town's own start is checked: the biome at its gate
                    var biome = context.biomeResolver().getNoiseBiome(QuartPos.fromBlock(t.getMiddleBlockX()), QuartPos.fromBlock(site[1]),
                            QuartPos.fromBlock(t.getMiddleBlockZ() - dims[2] / 2));
                    return context.validBiome().test(biome) ? site[0] : -1;
                });
                if (got >= 0) return t;
            }
        return null;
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

    private static Planned planned(long seed, BlockPos gate, int size, Medieval.Style style, ChunkPos seat, ChunkGenerator generator, WorldGenLevel level) {
        String key = seed + "@" + gate.asLong() + "/" + size + "/" + style;
        synchronized (PLANNED) {
            Planned p = PLANNED.get(key);
            if (p != null) return p;
            RandomState rs = level.getLevel().getChunkSource().randomState();
            MedievalTown town = MedievalTown.plan(gate, seed, size,
                    (x, z) -> generator.getBaseHeight(gate.getX() + x, gate.getZ() + z, Heightmap.Types.OCEAN_FLOOR_WG, level, rs) - gate.getY(), style,
                    com.mechanical.village.Heraldry.of(com.mechanical.village.Towns.id(seat != null ? seat : startChunk(seed, gate, size))));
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
        /** The start chunk of the town it belongs to (a village's town; a rebuilt town's own, which its new plan would put elsewhere), or null: its own. */
        private final ChunkPos seat;

        public ChunkPos seat() {
            return seat;
        }

        /** A farming village, not a town. */
        public boolean village() {
            return size == MedievalTown.VILLAGE;
        }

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

        Piece(long seed, BlockPos gate, int size, Medieval.Style style, ChunkPos seat) {
            super(PIECE, 0, box(seed, gate, size));
            this.seed = seed;
            this.gate = gate;
            this.size = size;
            this.style = style;
            this.seat = seat;
        }

        Piece(CompoundTag tag) {
            super(PIECE, tag);
            seed = tag.getLongOr("seed", 0);
            gate = BlockPos.of(tag.getLongOr("gate", 0));
            size = tag.getIntOr("size", 1);
            String s = tag.getStringOr("style", "");
            style = java.util.Arrays.stream(Medieval.Style.values()).filter(v -> v.name().equals(s)).findFirst().orElse(Medieval.Style.TEMPERATE);
            seat = tag.contains("seat") ? ChunkPos.unpack(tag.getLongOr("seat", 0)) : null;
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
            if (seat != null) tag.putLong("seat", seat.pack());
        }

        @Override
        public void postProcess(WorldGenLevel level, StructureManager structures, ChunkGenerator generator, RandomSource random,
                BoundingBox box, ChunkPos chunkPos, BlockPos referencePos) {
            // no neighbour reactions while it goes up (a live world would drop half-placed lanterns, beds and plants as items);
            // the joints are set in a pass of their own below
            int flags = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
            Planned planned = planned(seed, gate, size, style, seat, generator, level);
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
            // each house its household: one villager to a bed, born at home and bound to that bed, its grown-ups in turn to the
            // house's work blocks while there are any; now and then the youngest of a family of two or more is a child
            for (var home : town.blocks().homes.values()) {
                if (home.beds().isEmpty() || !box.isInside(home.beds().getFirst())) continue;
                int n = home.beds().size();
                boolean child = n >= 2 && random.nextInt(100) < 35;
                for (int i = 0; i < n; i++) {
                    boolean baby = child && i == n - 1;
                    BlockPos bed = home.beds().get(i), work = !baby && i < home.work().size() ? home.work().get(i) : null;
                    StoneAgeFeature.spawn(level, random, net.minecraft.world.entity.EntityTypes.VILLAGER, bed, v -> {
                        com.mechanical.village.Households.bind(v, bed, work);
                        if (baby) v.setAge(-24000);
                    });
                }
            }
            // a village's few beasts, in its paddock
            BlockPos pen = town.paddock();
            if (pen != null && box.isInside(gate.offset(pen)))
                for (int i = 0; i < 4; i++) {
                    BlockPos at = gate.offset(pen).offset(i % 2 * 2 - 1, 0, i / 2 * 2 - 1);
                    if (i < 2) StoneAgeFeature.spawn(level, random, net.minecraft.world.entity.EntityTypes.COW, at, a -> a.setData(com.mechanical.village.Towns.BEAST, true));
                    else StoneAgeFeature.spawn(level, random, net.minecraft.world.entity.EntityTypes.SHEEP, at, a -> a.setData(com.mechanical.village.Towns.BEAST, true));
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
            int rank = MedievalTown.rank(size);
            boolean hamlet = size == MedievalTown.VILLAGE; // the town's own village: one watchman, no wizard, no workers
            int guards = hamlet ? 1 : 3 + 2 * rank;
            for (int i = 0; i < guards; i++) {
                BlockPos spot = freeSpot(level, random, here, town), post = gate.offset(posts.get(i % posts.size()));
                if (spot == null) continue;
                boolean bow = i % 2 == 1;
                StoneAgeFeature.spawn(level, random, com.mechanical.village.TownFolk.GUARD.get(), spot, g -> g.setup(post, bow));
            }
            // the town's Wizard, on the square: he keeps to it and sells magic goods
            BlockPos wizardSpot = freeSpot(level, random, here, town);
            if (wizardSpot != null && !hamlet) StoneAgeFeature.spawn(level, random, com.mechanical.people.Wizards.TOWN_WIZARD.get(), wizardSpot, wz -> wz.settle(wizardSpot));
            // the workers, who sell nothing: they sleep in the storehouse, bring their goods there and keep the town going
            BlockPos store = town.storehouse();
            if (store == null) return;
            BlockPos storeAt = gate.offset(store), out = gate.offset(town.outsideGate());
            List<BlockPos> lamps = town.lamps().stream().map(gate::offset).toList(), beat = town.beat().stream().map(gate::offset).toList();
            List<com.mechanical.village.TownWorker.Role> roles = new ArrayList<>(List.of(com.mechanical.village.TownWorker.Role.WOODCUTTER,
                    com.mechanical.village.TownWorker.Role.MINER, com.mechanical.village.TownWorker.Role.LAMPLIGHTER, com.mechanical.village.TownWorker.Role.SWEEPER,
                    com.mechanical.village.TownWorker.Role.DROVER)); // one drover to a town: the only way to farm animals
            if (rank > 0) roles.add(com.mechanical.village.TownWorker.Role.MESSENGER);
            if (rank > 1) roles.add(com.mechanical.village.TownWorker.Role.WOODCUTTER);
            for (var role : roles) {
                BlockPos spot = freeSpot(level, random, here, town);
                if (spot == null) continue;
                StoneAgeFeature.spawn(level, random, com.mechanical.village.TownFolk.WORKER.get(), spot, wk -> wk.setup(role, storeAt, storeAt, out, lamps, beat));
            }
        }
    }
}
