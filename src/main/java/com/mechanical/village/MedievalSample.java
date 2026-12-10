package com.mechanical.village;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * /medievalsample (gamemaster): a sample town in the style of the new towns, for approval. FLATTENS 105 x 103 blocks round the
 * caller, so only for a test world. Goes away when the town structure is built.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class MedievalSample {
    static String build(ServerLevel level, BlockPos o, int size, long seed, Medieval.Style style) {
        // made-up land for the town to settle on: a hill in the south-west, a knoll in the north-east, a hollow in the south-east
        java.util.function.IntBinaryOperator hills = (x, z) -> (int) Math.round(10 * Math.exp(-((x + 16) * (x + 16) + (z - 50) * (z - 50)) / 420.0)
                + 5 * Math.exp(-((x - 22) * (x - 22) + (z - 18) * (z - 18)) / 220.0)
                - 4 * Math.exp(-((x - 22) * (x - 22) + (z - 56) * (z - 56)) / 180.0));
        MedievalTown town = MedievalTown.plan(o, seed, size, hills, style, Heraldry.of(Towns.id(new net.minecraft.world.level.ChunkPos((int) seed, 0)))); // arms by seed
        boolean desert = style == Medieval.Style.DESERT;
        java.util.function.IntBinaryOperator land = (x, z) -> x <= town.xw || x >= town.xe || z <= 0 || z >= town.depth ? 0 : hills.applyAsInt(x, z);
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-75, -8, -20), o.offset(75, 44, 120))) {
            int dy = p.getY() - o.getY(), top = land.applyAsInt(p.getX() - o.getX(), p.getZ() - o.getZ());
            set(level, p, (dy >= top ? Blocks.AIR : dy == top - 1 ? desert ? Blocks.SAND : Blocks.GRASS_BLOCK : desert ? Blocks.SANDSTONE : Blocks.DIRT).defaultBlockState());
        }
        Medieval m = town.blocks();
        m.blocks.forEach((p, s) -> set(level, p, s));
        // second pass: stair corners and the joints of panes, bars, fences and walls
        m.blocks.keySet().forEach(p -> {
            BlockState old = level.getBlockState(p), shaped = Block.updateFromNeighbourShapes(old, level, p);
            if (shaped != old && !shaped.isAir()) set(level, p, shaped);
        });
        m.writeSigns(level, p -> true);
        m.dressBanners(level, p -> true);
        // the watch at the gates and on the walls, as the real town gets them
        for (var sentry : town.sentries()) {
            BlockPos at = o.offset(sentry.pos());
            TownGuard g = TownFolk.GUARD.get().create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (g == null) continue;
            g.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, sentry.yaw(), 0);
            g.setupSentry(at, sentry.yaw(), town.blocks().arms);
            level.addFreshEntity(g);
        }
        for (BlockPos[] route : town.wallRoutes()) {
            BlockPos a = o.offset(route[0]), b = o.offset(route[1]);
            TownGuard g = TownFolk.GUARD.get().create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (g == null) continue;
            g.snapTo(a.getX() + 0.5, a.getY(), a.getZ() + 0.5, 0, 0);
            g.setupWall(a, b);
            level.addFreshEntity(g);
        }
        if (MedievalTown.planned(size)) { // the planned town comes with its people: the mayor in his hall, a villager to every bed
            BlockPos hall = town.mayorHall();
            TownMayor mayor = hall == null ? null : TownFolk.MAYOR.get().create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            if (mayor != null) {
                BlockPos at = o.offset(hall);
                mayor.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
                mayor.setup(at);
                level.addFreshEntity(mayor);
            }
            for (var home : m.homes.values())
                for (int i = 0; i < home.beds().size(); i++) {
                    BlockPos bed = home.beds().get(i);
                    var v = net.minecraft.world.entity.EntityTypes.VILLAGER.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                    if (v == null) continue;
                    v.snapTo(bed.getX() + 0.5, bed.getY() + 0.6, bed.getZ() + 0.5, 0, 0);
                    Households.bind(v, bed, i < home.work().size() ? home.work().get(i) : null);
                    level.addFreshEntity(v);
                }
        }
        if (town.paddock() != null)
            for (int i = 0; i < 4; i++) {
                var beast = (i < 2 ? net.minecraft.world.entity.EntityTypes.COW : net.minecraft.world.entity.EntityTypes.SHEEP).create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
                if (beast == null) continue;
                BlockPos at = o.offset(town.paddock()).offset(i % 2 * 2 - 1, 0, i / 2 * 2 - 1);
                beast.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
                beast.setData(Towns.BEAST, true);
                level.addFreshEntity(beast);
            }
        // self-check: no bare earth showing anywhere inside the wall (a dirt face beside air)
        List<String> bare = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(o.offset(town.xw + 1, -8, 1), o.offset(town.xe - 1, 20, town.depth - 1))) {
            var s = level.getBlockState(p);
            if (!s.is(Blocks.DIRT) && !s.is(Blocks.GRASS_BLOCK)) continue;
            for (var d : net.minecraft.core.Direction.values())
                if (d != net.minecraft.core.Direction.DOWN && level.getBlockState(p.relative(d)).isAir()) {
                    if (bare.size() < 6) bare.add(p.subtract(o).toShortString());
                    else bare.add("");
                    break;
                }
        }
        return town.report().getFirst() + ", bare earth " + bare.size() + " " + bare.stream().filter(s -> !s.isEmpty()).toList()
                + ", storehouse " + town.storehouse() + ", outside " + town.outsideGate() + ", beat " + town.beat() + ", lamps at " + town.lamps();
    }

    /** "/medievalsample houses": every kind of house in one row along an open street, for close looks. Flattens round the caller. */
    static String row(ServerLevel level, BlockPos o, boolean cut, Medieval.Style style) {
        for (BlockPos p : BlockPos.betweenClosed(o.offset(-8, -3, -16), o.offset(90, 30, 14)))
            set(level, p, (p.getY() >= o.getY() ? Blocks.AIR : p.getY() == o.getY() - 1 ? Blocks.COBBLESTONE : Blocks.DIRT).defaultBlockState());
        Medieval m = new Medieval(style);
        int x = 0;
        Object[][] kinds = { // w, d, storeys, ground, shop, steep, sideRidge, roof, plaster, jetty
                {5, 9, 2, 2, false, true, false, "dark_oak", "calcite", true},
                {7, 9, 1, 0, true, false, true, "deepslate_tile", "calcite", false},
                {5, 7, 2, 1, false, true, false, "brick", "mushroom_stem", false},
                {7, 9, 2, 2, true, false, true, "spruce", "white_terracotta", true},
                {4, 7, 1, 2, false, true, false, "spruce", "calcite", true},
                {7, 7, 2, 1, false, true, false, "deepslate_tile", "smooth_sandstone", true},
                {5, 9, 1, 0, false, false, false, "dark_oak", "calcite", false}};
        for (int i = 0; i < kinds.length; i++) {
            Object[] k = kinds[i];
            int w = (int) k[0];
            boolean[] flush = new boolean[w];
            java.util.Arrays.fill(flush, true);
            m.at(o.offset(x, 0, 0), Rotation.NONE).house(new Medieval.House(w, (int) k[1], (int) k[2], (int) k[3], (boolean) k[4], (boolean) k[5],
                    (boolean) k[6], style == Medieval.Style.TEMPERATE ? (String) k[7] : MedievalTown.roof(style, i), // every wall of the style once
                    style == Medieval.Style.TEMPERATE ? (String) k[8] : MedievalTown.plaster(style, i)), (boolean) k[9], 100 + i * 37, w / 2, flush);
            x += w;
        }
        m.at(o.offset(x + 2, 0, 0), Rotation.NONE).inn();
        m.at(o.offset(x + 13, 0, 0), Rotation.NONE).mayorHouse(9, 9);
        m.at(o.offset(x + 24, 0, 0), Rotation.NONE).smithy();
        m.at(o.offset(x + 35, 0, 0), Rotation.NONE).storehouse();
        // cut away: the front two rows left off, to look into the rooms
        m.blocks.forEach((p, s) -> set(level, p, cut && p.getZ() - o.getZ() <= 1 ? Blocks.AIR.defaultBlockState() : s));
        m.blocks.keySet().forEach(p -> {
            BlockState old = level.getBlockState(p), shaped = Block.updateFromNeighbourShapes(old, level, p);
            if (shaped != old && !shaped.isAir()) set(level, p, shaped);
        });
        m.writeSigns(level, p -> true);
        m.dressBanners(level, p -> true);
        return "beds " + m.beds + ", work blocks " + m.jobs + ", row of " + (kinds.length + 4) + " buildings, " + (x + 44) + " long";
    }

    private static int sample(net.minecraft.commands.CommandSourceStack source, int size, long seed, Medieval.Style style) {
        BlockPos at = BlockPos.containing(source.getPosition());
        String report = style + " " + build(source.getLevel(), at, size, seed, style);
        Mechanical.LOGGER.info("medievalsample: {}", report);
        source.sendSuccess(() -> Component.literal("Built a medieval sample town at " + at.toShortString() + ": " + report), true);
        return 1;
    }

    private static void set(ServerLevel level, BlockPos p, BlockState s) {
        level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
    }

    /** The style named by the command's "style" argument (temperate, desert or savanna). */
    private static Medieval.Style style(com.mojang.brigadier.context.CommandContext<net.minecraft.commands.CommandSourceStack> ctx) throws CommandSyntaxException {
        String name = com.mojang.brigadier.arguments.StringArgumentType.getString(ctx, "style");
        for (Medieval.Style s : Medieval.Style.values()) if (s.name().equalsIgnoreCase(name)) return s;
        throw new com.mojang.brigadier.exceptions.SimpleCommandExceptionType(Component.literal("Unknown style " + name + ": temperate, desert or savanna")).create();
    }

    private static com.mojang.brigadier.builder.RequiredArgumentBuilder<net.minecraft.commands.CommandSourceStack, String> styleArg() {
        return Commands.argument("style", com.mojang.brigadier.arguments.StringArgumentType.word()).suggests((c, b) -> {
            for (Medieval.Style s : Medieval.Style.values()) b.suggest(s.name().toLowerCase(java.util.Locale.ROOT));
            return b.buildFuture();
        });
    }

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("medievalsample").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .executes(ctx -> sample(ctx.getSource(), 1, 7, Medieval.Style.TEMPERATE))
                .then(Commands.argument("size", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, MedievalTown.VILLAGE))
                        .executes(ctx -> sample(ctx.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "size"), 7, Medieval.Style.TEMPERATE))
                        .then(Commands.argument("seed", com.mojang.brigadier.arguments.IntegerArgumentType.integer())
                                .executes(ctx -> sample(ctx.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "size"),
                                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "seed"), Medieval.Style.TEMPERATE))
                                .then(styleArg().executes(ctx -> sample(ctx.getSource(), com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "size"),
                                        com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "seed"), style(ctx))))))
                .then(Commands.literal("find").executes(ctx -> find(ctx.getSource(), com.mechanical.worldgen.MedievalTownStructure.ID))
                        .then(Commands.literal("village").executes(ctx -> find(ctx.getSource(), com.mechanical.worldgen.MedievalTownStructure.VILLAGE_ID))))
                .then(Commands.literal("town").executes(ctx -> town(ctx.getSource(), 0, 40, Medieval.Style.TEMPERATE))
                        .then(Commands.argument("ring", com.mojang.brigadier.arguments.IntegerArgumentType.integer(0, 40)).executes(ctx -> {
                            int ring = com.mojang.brigadier.arguments.IntegerArgumentType.getInteger(ctx, "ring");
                            return town(ctx.getSource(), ring, ring + 1, Medieval.Style.TEMPERATE); // one ring a call, so a test client is not kept waiting
                        })))
                .then(Commands.literal("townin").then(styleArg().executes(ctx -> town(ctx.getSource(), 0, 40, style(ctx)))))
                .then(Commands.literal("mayor").executes(ctx -> { // the nearest mayor's quest screen, for screenshots
                    var player = ctx.getSource().getPlayerOrException();
                    var mayors = player.level().getEntitiesOfClass(TownMayor.class, player.getBoundingBox().inflate(64));
                    if (mayors.isEmpty()) return 0;
                    MayorQuests.open(player, mayors.getFirst());
                    return 1;
                }))
                .then(Commands.literal("families").executes(ctx -> { // the townsfolk round the caller: how many are bound home and to work
                    var src = ctx.getSource();
                    var all = src.getLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class,
                            net.minecraft.world.phys.AABB.ofSize(src.getPosition(), 160, 80, 160));
                    long home = all.stream().filter(v -> v.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.HOME).isPresent()).count();
                    long work = all.stream().filter(v -> v.getBrain().getMemory(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE).isPresent()).count();
                    long babies = all.stream().filter(net.minecraft.world.entity.npc.villager.Villager::isBaby).count();
                    long pending = all.stream().filter(v -> v.getData(Households.BED) != Long.MIN_VALUE).count();
                    var folk = src.getLevel().getEntitiesOfClass(net.minecraft.world.entity.PathfinderMob.class,
                            net.minecraft.world.phys.AABB.ofSize(src.getPosition(), 160, 80, 160), m -> m instanceof TownGuard || m instanceof TownMayor || m instanceof TownWorker);
                    StringBuilder duties = new StringBuilder();
                    for (var g : src.getLevel().getEntitiesOfClass(TownGuard.class, net.minecraft.world.phys.AABB.ofSize(src.getPosition(), 200, 100, 200)))
                        duties.append(g.duty()).append('@').append(g.blockPosition().toShortString()).append(g.getTarget() != null ? "!" : "").append(' ');
                    Mechanical.LOGGER.info("medievalsample guards: {}", duties);
                    String report = all.size() + " villagers (" + babies + " children): " + home + " with a home, " + work + " with a work block, "
                            + pending + " not settled yet; " + folk.size() + " guards, mayor and workers";
                    Mechanical.LOGGER.info("medievalsample families: {}", report);
                    src.sendSuccess(() -> Component.literal(report), false);
                    return 1;
                }))
                .then(Commands.literal("store").executes(ctx -> { // what the workers have brought to the storehouses so far
                    var level = ctx.getSource().getLevel();
                    StringBuilder out = new StringBuilder();
                    Storehouse.get(level).stores().forEach((town, store) -> {
                        int n = 0;
                        java.util.Map<String, Integer> kinds = new java.util.TreeMap<>();
                        for (var c : Storehouse.chests(level, store))
                            for (int i = 0; i < c.getContainerSize(); i++) {
                                var st = c.getItem(i);
                                if (st.isEmpty()) continue;
                                n += st.getCount();
                                kinds.merge(net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(st.getItem()).getPath(), st.getCount(), Integer::sum);
                            }
                        out.append(store.toShortString()).append(": ").append(n).append(' ').append(kinds).append("; ");
                    });
                    Mechanical.LOGGER.info("medievalsample store: {}", out);
                    return 1;
                }))
                .then(Commands.literal("houses").executes(ctx -> houses(ctx.getSource(), false, Medieval.Style.TEMPERATE))
                        .then(styleArg().executes(ctx -> houses(ctx.getSource(), false, style(ctx)))))
                .then(Commands.literal("cut").executes(ctx -> houses(ctx.getSource(), true, Medieval.Style.TEMPERATE))
                        .then(styleArg().executes(ctx -> houses(ctx.getSource(), true, style(ctx))))));
    }

    /** "/medievalsample find [village]": the nearest town (or village) worldgen puts down; its middle becomes the spot DecorShots' "last" looks at. */
    private static int find(net.minecraft.commands.CommandSourceStack source, net.minecraft.resources.Identifier id) {
        ServerLevel level = source.getLevel();
        var structure = level.registryAccess().lookupOrThrow(net.minecraft.core.registries.Registries.STRUCTURE).get(id).orElseThrow();
        var found = level.getChunkSource().getGenerator().findNearestMapStructure(level, net.minecraft.core.HolderSet.direct(structure), BlockPos.containing(source.getPosition()), 100, false);
        if (found == null) {
            Mechanical.LOGGER.info("medievalsample find {}: none", id);
            return 0;
        }
        BlockPos p = found.getFirst();
        var start = level.getChunk(p.getX() >> 4, p.getZ() >> 4, net.minecraft.world.level.chunk.status.ChunkStatus.STRUCTURE_STARTS).getStartForStructure(structure.value());
        BlockPos mid = start.getBoundingBox().getCenter();
        level.getChunk(mid.getX() >> 4, mid.getZ() >> 4);
        BlockPos at = new BlockPos(mid.getX(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, mid.getX(), mid.getZ()), mid.getZ());
        com.mechanical.worldgen.Decor.lastPlaced = at;
        com.mechanical.worldgen.Decor.placedCount++;
        var piece = (com.mechanical.worldgen.MedievalTownStructure.Piece) start.getPieces().getFirst();
        Mechanical.LOGGER.info("medievalsample find {}: middle {}, gate {}, seat {}", id, at.toShortString(), piece.gate().toShortString(), piece.seat());
        source.sendSuccess(() -> Component.literal("Found at " + at.toShortString()), true);
        return 1;
    }

    /**
     * "/medievalsample town" ("townin desert|savanna" for those biomes): the real structure, as worldgen builds it, on the nearest plains that will take it (searched
     * outward); its gate becomes the spot DecorShots' "last" looks at.
     */
    private static int town(net.minecraft.commands.CommandSourceStack source, int firstRing, int endRing, Medieval.Style style) {
        var biome = switch (style) {
            case DESERT -> net.minecraft.world.level.biome.Biomes.DESERT;
            case SAVANNA -> net.minecraft.world.level.biome.Biomes.SAVANNA;
            default -> net.minecraft.world.level.biome.Biomes.PLAINS;
        };
        ServerLevel level = source.getLevel();
        BlockPos from = BlockPos.containing(source.getPosition());
        String why = "no plains found";
        com.mechanical.worldgen.MedievalTownStructure.debug = true;
        for (int ring = firstRing; ring < endRing; ring++) {
            BlockPos probe = from.offset((int) (Math.cos(ring * 2.4) * ring * 300), 0, (int) (Math.sin(ring * 2.4) * ring * 300));
            var found = level.findClosestBiome3d(b -> b.is(biome), probe, 3200, 32, 64);
            if (found == null) continue;
            BlockPos at = found.getFirst();
            why = com.mechanical.worldgen.PlaceStructure.place(level, "medieval_town", at.getX(), at.getZ());
            if (why == null) {
                BlockPos gate = new BlockPos(at.getX(), level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, at.getX(), at.getZ()), at.getZ());
                com.mechanical.worldgen.Decor.lastPlaced = gate;
                com.mechanical.worldgen.Decor.placedCount++;
                Mechanical.LOGGER.info("medievalsample town: placed near {}", gate.toShortString());
                source.sendSuccess(() -> Component.literal("Medieval town placed near " + gate.toShortString()), true);
                return 1;
            }
            Mechanical.LOGGER.info("medievalsample town: not at {}: {}", at.toShortString(), why);
        }
        String reason = why;
        source.sendFailure(Component.literal("No town placed: " + reason));
        return 0;
    }

    private static int houses(net.minecraft.commands.CommandSourceStack source, boolean cut, Medieval.Style style) {
        String report = style + " " + row(source.getLevel(), BlockPos.containing(source.getPosition()), cut, style);
        Mechanical.LOGGER.info("medievalsample houses: {}", report);
        source.sendSuccess(() -> Component.literal(report), true);
        return 1;
    }

    private MedievalSample() {}
}
