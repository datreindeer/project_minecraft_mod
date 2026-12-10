package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Predicate;

import com.mechanical.Mechanical;
import com.mechanical.dashboard.Landmarks;
import com.mechanical.people.AgeRebuild;
import com.mechanical.people.ClimateZone;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.brigadier.builder.RequiredArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.SectionPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.StructureTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.entity.decoration.HangingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.vehicle.VehicleEntity;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.chunk.LevelChunkSection;
import net.minecraft.world.level.chunk.status.ChunkStatus;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructureStart;
import net.minecraft.world.level.levelgen.structure.pieces.PiecesContainer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * /structure tribe_village|ancient_oak &lt;x&gt; &lt;z&gt;: a village is built centred exactly on x, z and the land is
 * shaped to take it (hills cut, dips and water filled, a slope out to the land round it); an oak goes where worldgen would
 * put it in that chunk, and only on dry, fairly level ground. Unlike vanilla's
 * /place it saves the structure start and its references in the chunks, so the game knows it stands there (land title,
 * tribe visits, age rebuilds). Vanilla /locate still does not find it: that only searches worldgen's own placement spots.
 * The biome is not checked; buildings and other villages or oaks are refused.
 * /structure world_spawn [x z]: the World Spawn Monument, and the world spawn moved onto it (SpawnMonument).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class PlaceStructure {
    static final List<String> KINDS = List.of("tribe_village", "ancient_oak", "medieval_town", "medieval_village");

    private static Identifier id(String kind) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, kind);
    }

    /** What the structure would be in this chunk; no block is touched. */
    static StructureStart start(ServerLevel level, String kind, ChunkPos at) {
        Holder<Structure> holder = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).get(id(kind)).orElseThrow();
        var generator = level.getChunkSource().getGenerator();
        var randomState = level.getChunkSource().randomState();
        return holder.value().generate(holder, level.dimension(), level.registryAccess(), generator, generator.getBiomeSource(),
                randomState.createClimateSampler(SamplerContext.EMPTY_UNCACHED), randomState, level.getStructureTemplateManager(), level.getSeed(),
                at, 0, level, b -> true);
    }

    /** Builds the structure; null when it stands, otherwise why not (and then no block has changed). */
    public static String place(ServerLevel level, String kind, int x, int z) {
        return place(level, kind, x, z, true);
    }

    /**
     * As above; not by hand (/town generate): a town or farming village as worldgen itself would choose and judge it in
     * x,z's chunk, and only where that chunk is generated already (elsewhere worldgen still does it).
     */
    public static String place(ServerLevel level, String kind, int x, int z, boolean byHand) {
        if (level.dimension() != Level.OVERWORLD) return "Structures can only be placed in the Overworld";
        var registry = level.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        Holder<Structure> holder = registry.get(id(kind)).orElseThrow();
        Structure structure = holder.value();
        var generator = level.getChunkSource().getGenerator();
        ChunkPos at = new ChunkPos(x >> 4, z >> 4);
        boolean village = kind.equals("tribe_village");
        MedievalTownStructure.BY_HAND.set(byHand);
        StructureStart start;
        try {
            start = village ? villageStart(level, structure, x, z) : start(level, kind, at);
        } finally {
            MedievalTownStructure.BY_HAND.set(false);
        }
        if (!start.isValid()) return "Can't build there: water, or the ground is too uneven";
        if (!byHand && !level.getChunk(at.x(), at.z(), ChunkStatus.STRUCTURE_STARTS).getPersistedStatus().isOrAfter(ChunkStatus.FULL)) return "Not generated yet";

        BoundingBox box = start.getBoundingBox();
        List<LevelChunk> chunks = new ArrayList<>();
        for (int cx = box.minX() >> 4; cx <= box.maxX() >> 4; cx++)
            for (int cz = box.minZ() >> 4; cz <= box.maxZ() >> 4; cz++) chunks.add(level.getChunk(cx, cz)); // generates what is missing
        for (LevelChunk chunk : chunks) {
            for (var e : chunk.getAllReferences().entrySet()) {
                Holder<Structure> other = registry.wrapAsHolder(e.getKey());
                if (!other.is(StructureTags.VILLAGE) && KINDS.stream().noneMatch(k -> other.is(id(k)))) continue;
                for (long ref : e.getValue()) {
                    ChunkPos p = ChunkPos.unpack(ref);
                    StructureStart s = level.getChunk(p.x(), p.z(), ChunkStatus.STRUCTURE_STARTS).getStartForStructure(e.getKey());
                    if (s != null && s.isValid() && s.getBoundingBox().intersects(box)) return "Another village or Ancient Oak stands there";
                }
            }
            // not by hand: worldgen's own camps, bones and ruins look built too, and a town swallows those; where players have
            // spent time (20 minutes in the chunk, all told) it is taken to be theirs
            if ((byHand || chunk.getInhabitedTime() > 24000) && hasBuildings(chunk, centre(start).getY() - DEEPEST)) return "Buildings (a player's, or a camp or ruin) are in the way near " + chunk.getPos().getMiddleBlockX() + " "
                    + chunk.getPos().getMiddleBlockZ();
        }

        boolean town = kind.startsWith("medieval_"); // levels its own ground, like the village
        String ground = village || town ? null : groundRefusal(level, centre(start));
        if (ground != null) return ground;
        // shortcut: entities of chunks nobody is near may not be read from disk yet; those keep existing, only blocks go
        if (!level.getEntitiesOfClass(Entity.class, AABB.of(box).inflate(0, 16, 0), PlaceStructure::keep).isEmpty())
            return "A player, pet, named animal, vehicle, armor stand or hanging item is in the way";

        if (village) shape(level, centre(start), ((TribeVillageStructure.Piece) start.getPieces().getFirst()).climate());
        for (LevelChunk chunk : chunks) {
            ChunkPos p = chunk.getPos();
            start.placeInChunk(level, level.structureManager(), generator, level.getRandom(), new BoundingBox(p.getMinBlockX(), level.getMinY(),
                    p.getMinBlockZ(), p.getMaxBlockX(), level.getMaxY(), p.getMaxBlockZ()), p);
        }
        level.getChunk(at.x(), at.z()).setStartForStructure(structure, start);
        for (LevelChunk chunk : chunks) {
            chunk.addReferenceForStructure(structure, at.pack());
            chunk.markUnsaved();
        }
        if (start.getPieces().getFirst() instanceof TribeVillageStructure.Piece placed) AgeRebuild.found(placed);
        BlockPos c = centre(start);
        if (!town) Landmarks.add(level, kind, c.getX(), c.getZ());
        else if (start.getPieces().getFirst() instanceof MedievalTownStructure.Piece) { // a town's outline is a village's (Villages), its sign a landmark
            BlockPos m = start.getBoundingBox().getCenter();
            Landmarks.add(level, "town", m.getX(), m.getZ());
        }
        return null;
    }

    /** The village fills dips this far down; the oak's roots reach less deep. */
    private static final int DEEPEST = 14;

    /**
     * Anything built, anywhere from {@code floor} to the sky: what {@link Retrogen#playerMade} knows, plus masonry, glass,
     * fields, rails and waystones. Plain logs, rough stone and cobblestone (worldgen leaves it lying about) cannot be told from nature.
     */
    private static boolean hasBuildings(LevelChunk chunk, int floor) {
        LevelChunkSection[] sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            int y0 = SectionPos.sectionToBlockCoord(chunk.getSectionYFromSectionIndex(i));
            if (y0 + 15 < floor || sections[i].hasOnlyAir() || !sections[i].maybeHas(PlaceStructure::built)) continue;
            for (int y = Math.max(0, floor - y0); y < 16; y++)
                for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) if (built(sections[i].getBlockState(x, y, z))) {
                    Mechanical.LOGGER.info("in the way: {} at {} {} {}", sections[i].getBlockState(x, y, z), chunk.getPos().getMinBlockX() + x, y0 + y, chunk.getPos().getMinBlockZ() + z);
                    return true;
                }
        }
        return false;
    }

    static boolean built(BlockState s) {
        return Retrogen.playerMade(s) || s.is(BlockTags.STONE_BRICKS) || s.is(BlockTags.RAILS)
                || s.is(Tags.BlockItems.GLASS_BLOCKS.block()) || s.is(Tags.BlockItems.GLASS_PANES.block()) || s.is(Blocks.BRICKS)
                || s.is(Blocks.COBBLESTONE_STAIRS) || s.is(Blocks.COBBLESTONE_SLAB) || s.is(Blocks.COBBLESTONE_WALL)
                || s.is(Blocks.FARMLAND) || s.is(Waystones.WAYSTONE.get());
    }

    /**
     * /structure waystone: two stones linked to each other, one on each column, on whatever ground is there. Null when
     * both stand, otherwise why not (and then no block has changed).
     */
    public static String placeWaystones(ServerLevel level, int x1, int z1, int x2, int z2) {
        if (level.dimension() != Level.OVERWORLD) return "Structures can only be placed in the Overworld";
        if (Math.max(Math.abs(x1 - x2), Math.abs(z1 - z2)) < 6) return "The two waystones must be at least 6 blocks apart";
        BlockPos[] ends = {new BlockPos(x1, 0, z1), new BlockPos(x2, 0, z2)};
        for (BlockPos end : ends) {
            for (int dx = -2; dx <= 2; dx += 4)
                for (int dz = -2; dz <= 2; dz += 4) level.getChunk(end.getX() + dx >> 4, end.getZ() + dz >> 4);
            // the dais is 5x5; it clears 5 blocks above its floor and the stone stands 3 high (water can raise it)
            int y = Waystones.ground(level, end.getX(), end.getZ()).getY();
            BoundingBox box = new BoundingBox(end.getX() - 2, y - 3, end.getZ() - 2, end.getX() + 2, y + 21, end.getZ() + 2);
            String where = " at " + end.getX() + " " + end.getZ();
            if (BlockPos.betweenClosedStream(box).anyMatch(p -> built(level.getBlockState(p))))
                return "Buildings or another waystone are in the way" + where;
            if (!level.getEntitiesOfClass(Entity.class, AABB.of(box), PlaceStructure::keep).isEmpty())
                return "A player, pet, named animal, vehicle, armor stand or hanging item is in the way" + where;
        }
        Waystones.buildPair(level, ends[0], ends[1]);
        return null;
    }

    /** Spots tried for a random far end; each one that is on land gets its chunks generated. */
    private static final int FAR_TRIES = 8;

    /**
     * A linked pair with one end on x, z and the other somewhere on land as far off as the world's own pairs are
     * ({@link Waystones#MIN} to {@link Waystones#MAX}). Returns the refusal (and null in {@code far}), or null with the
     * far end's column in {@code far[0]}.
     */
    private static String placeWaystones(ServerLevel level, int x, int z, BlockPos[] far) {
        var source = level.getChunkSource();
        var biomes = source.getGenerator().getBiomeSource().createUncachedResolver(source.randomState());
        int seaY = QuartPos.fromBlock(source.getGenerator().getSeaLevel());
        var random = level.getRandom();
        String refusal = "Found no land for the other waystone, try again";
        for (int i = 0, tried = 0; i < 64 && tried < FAR_TRIES; i++) {
            double angle = random.nextDouble() * Math.PI * 2, d = Waystones.MIN + random.nextDouble() * (Waystones.MAX - Waystones.MIN);
            int x2 = x + (int) Math.round(Math.cos(angle) * d), z2 = z + (int) Math.round(Math.sin(angle) * d);
            if (!Waystones.land(biomes, x2 >> 4, z2 >> 4, seaY)) continue;
            tried++;
            String r = placeWaystones(level, x, z, x2, z2);
            if (r == null) {
                far[0] = new BlockPos(x2, 0, z2);
                return null;
            }
            refusal = r;
            if (r.endsWith(" at " + x + " " + z) || level.dimension() != Level.OVERWORLD) break; // another far end won't help
        }
        return refusal;
    }

    private static int runRandomWaystones(CommandSourceStack source, int x, int z) {
        BlockPos[] far = new BlockPos[1];
        String refusal = placeWaystones(source.getLevel(), x, z, far);
        if (refusal != null) {
            source.sendFailure(Component.literal(refusal));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Built linked waystones at " + x + " " + z + " and " + far[0].getX() + " " + far[0].getZ()), true);
        return 1;
    }

    private static int runWaystones(CommandSourceStack source, int x1, int z1, int x2, int z2) {
        String refusal = placeWaystones(source.getLevel(), x1, z1, x2, z2);
        if (refusal != null) {
            source.sendFailure(Component.literal(refusal));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Built linked waystones at " + x1 + " " + z1 + " and " + x2 + " " + z2), true);
        return 1;
    }

    /** How far out from the village's clearing the land slopes (one block per block) to meet what was there. */
    private static final int RIM = 12;

    /**
     * A village centred on x, z whatever the land is like: its floor at the middle height of the real ground under it, but
     * never below any water {@link #shape} will touch, so none can run in.
     */
    private static StructureStart villageStart(ServerLevel level, Structure structure, int x, int z) {
        int r = TribeVillageStructure.CLEAR_R + RIM;
        for (int cx = x - r >> 4; cx <= x + r >> 4; cx++)
            for (int cz = z - r >> 4; cz <= z + r >> 4; cz++) level.getChunk(cx, cz); // heights read as the world's floor otherwise
        List<Integer> heights = new ArrayList<>();
        int water = level.getMinY();
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                if (dx * dx + dz * dz > r * r) continue;
                BlockPos top = top(level, x + dx, z + dz);
                if (!level.getFluidState(top.below()).isEmpty()) water = Math.max(water, top.getY());
                if (dx * dx + dz * dz <= TribeVillageStructure.CLEAR_R * TribeVillageStructure.CLEAR_R) heights.add(top.getY());
            }
        heights.sort(null);
        BlockPos centre = new BlockPos(x, Math.max(water, heights.get(heights.size() / 2)), z);
        var piece = new TribeVillageStructure.Piece(level.getRandom().nextLong(), centre, ClimateZone.of(level.getBiome(centre)));
        return new StructureStart(structure, new ChunkPos(x >> 4, z >> 4), 0, new PiecesContainer(List.of(piece)));
    }

    /** The first free block above the ground or the water at x, z, looking past trees and plants. */
    private static BlockPos top(ServerLevel level, int x, int z) {
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos(x, level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1, z);
        while (at.getY() > level.getMinY()) {
            BlockState s = level.getBlockState(at);
            if (!s.getFluidState().isEmpty() || !(s.isAir() || s.is(BlockTags.LEAVES) || s.is(BlockTags.LOGS) || s.canBeReplaced())) break;
            at.move(Direction.DOWN);
        }
        return at.above().immutable();
    }

    /**
     * What worldgen's beard_box and the piece's own ground work leave undone on finished land: under the village, hills
     * higher than the piece clears and water or caves deeper than it fills; round it, a slope to the old ground.
     */
    private static void shape(ServerLevel level, BlockPos centre, ClimateZone climate) {
        BlockState soil = (climate == ClimateZone.WARM ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK).defaultBlockState();
        int core = TribeVillageStructure.CLEAR_R, r = core + RIM, floor = centre.getY();
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                double d = Math.sqrt(dx * dx + dz * dz);
                if (d > r) continue;
                int x = centre.getX() + dx, z = centre.getZ() + dz;
                int step = Math.max(0, (int) Math.ceil(d - core - 0.5)); // 0 inside the clearing
                BlockPos top = top(level, x, z);
                int g = top.getY();
                if (g > floor + step) { // cut: everything above goes, trees too, and the old surface is laid on the new height
                    BlockState surface = level.getBlockState(top.below());
                    for (int y = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1; y >= floor + step; y--)
                        set(level, new BlockPos(x, y, z), Blocks.AIR.defaultBlockState());
                    if (step > 0) set(level, new BlockPos(x, floor + step - 1, z), surface.getFluidState().isEmpty() ? surface : soil);
                }
                // fill: from the slope's low edge down to solid ground, through water and caves
                BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, floor - step - 1, z);
                for (int i = 0; i < 64 && p.getY() > level.getMinY(); i++, p.move(Direction.DOWN)) {
                    BlockState s = level.getBlockState(p);
                    if (s.isSolid() && s.getFluidState().isEmpty() && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS)) break;
                    set(level, p, i == 0 ? soil : Blocks.DIRT.defaultBlockState());
                }
            }
    }

    private static void set(ServerLevel level, BlockPos p, BlockState s) {
        level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /**
     * An oak's height comes from the world generator's noise. Land made by an older generator, or dug and filled by
     * players, can differ from it, so the real blocks are checked at the places the structure itself samples.
     */
    private static String groundRefusal(ServerLevel level, BlockPos centre) {
        List<Integer> heights = new ArrayList<>();
        for (int dx = -10; dx <= 10; dx += 5)
            for (int dz = -10; dz <= 10; dz += 5) {
                if (dx * dx + dz * dz > 100) continue;
                BlockPos top = top(level, centre.getX() + dx, centre.getZ() + dz);
                if (!level.getFluidState(top.below()).isEmpty()) return "Can't build there: there is water";
                heights.add(top.getY());
            }
        heights.sort(null);
        if (heights.getLast() - heights.getFirst() > 8) return "Can't build there: the ground is too uneven";
        if (Math.abs(heights.get(heights.size() / 2) - centre.getY()) > 3)
            return "Can't build there: the land has changed from what the world generator expects";
        return null;
    }

    /** Entities a structure must not be built over. */
    private static boolean keep(Entity e) {
        return e instanceof Player || e instanceof ArmorStand || e instanceof HangingEntity || e instanceof VehicleEntity || e.hasCustomName()
                || e instanceof OwnableEntity pet && pet.getOwnerReference() != null;
    }

    static BlockPos centre(StructureStart start) {
        if (start.getPieces().getFirst() instanceof MedievalTownStructure.Piece town) return town.gate();
        return start.getPieces().getFirst() instanceof TribeVillageStructure.Piece village ? village.centre()
                : ((AncientOakStructure.Piece) start.getPieces().getFirst()).foot();
    }

    @SubscribeEvent
    static void registerCommands(RegisterCommandsEvent event) {
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("structure").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS));
        for (String kind : KINDS)
            root.then(Commands.literal(kind).then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                    .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                            .executes(ctx -> run(ctx.getSource(), kind, IntegerArgumentType.getInteger(ctx, "x"), IntegerArgumentType.getInteger(ctx, "z"))))));
        root.then(Commands.literal("waystone").then(coordinate("x1").then(coordinate("z1")
                .executes(ctx -> runRandomWaystones(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "x1"), IntegerArgumentType.getInteger(ctx, "z1")))
                .then(coordinate("x2").then(coordinate("z2")
                        .executes(ctx -> runWaystones(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "x1"), IntegerArgumentType.getInteger(ctx, "z1"),
                                IntegerArgumentType.getInteger(ctx, "x2"), IntegerArgumentType.getInteger(ctx, "z2"))))))));
        root.then(SpawnMonument.command());
        root.then(Highwatch.command());
        root.then(EldrinHouse.command());
        root.then(FisherLanding.command());
        root.then(Lindholt.command());
        event.getDispatcher().register(root);
    }

    private static RequiredArgumentBuilder<CommandSourceStack, Integer> coordinate(String name) {
        return Commands.argument(name, IntegerArgumentType.integer(-29999000, 29999000));
    }

    private static int run(CommandSourceStack source, String kind, int x, int z) {
        ServerLevel level = source.getLevel();
        String refusal = place(level, kind, x, z);
        if (refusal != null) {
            source.sendFailure(Component.literal(refusal));
            return 0;
        }
        var structure = level.registryAccess().lookupOrThrow(Registries.STRUCTURE).getValue(id(kind));
        BlockPos c = centre(level.getChunk(x >> 4, z >> 4).getStartForStructure(structure));
        source.sendSuccess(() -> Component.literal("Built " + kind + " at " + c.getX() + " " + c.getY() + " " + c.getZ()), true);
        return 1;
    }

    private PlaceStructure() {}
}
