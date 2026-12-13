package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.serialization.Codec;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.RegisterCommandsEvent;

/**
 * /regen &lt;radius&gt;: puts the newer bushes, vines, maize and orchard trees ({@link #features}) and any waystone end into chunks
 * around you that were generated before they existed, including land players have walked on (which {@link Retrogen} leaves
 * alone, and Retrogen never plants trees). A chunk whose 3x3 holds player-made blocks is left out, so nothing grows into a
 * build. Each chunk remembers which of these it has ({@link #DONE}; newly generated chunks have all), so running it twice
 * adds nothing.
 * <p>
 * /regen waystones &lt;blocks&gt;: builds every waystone end within that many blocks (loading or generating its chunk).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Regen {
    public static final int MAX_RADIUS = 16, MAX_WAYSTONE_BLOCKS = 20000;
    /** Flora 4 features (also in {@link Retrogen#FEATURES}, so a retrogenned chunk already has them). */
    static final List<String> FLORA = List.of("white_currant_thicket", "gooseberry_thicket", "cranberry_thicket", "grape_vine", "wild_maize_patch");
    /** The orchard's trees: every placed feature mechanical:&lt;tree&gt;_* except the sapling's *_checked. */
    static final List<String> TREES = List.of("pear", "sweet_cherry", "lemon", "clementine", "walnut", "chestnut", "quince", "mulberry",
            "medlar", "peach", "apricot", "almond", "pomegranate",
            "fig", "sour_cherry", "persimmon", "damson", "mango", "pistachio", "avocado", "lime", "carob", "cornelian_cherry", "pawpaw");

    /** The features of {@link #features} this chunk has. */
    public static final Supplier<AttachmentType<List<String>>> DONE = Mechanical.ATTACHMENTS.register("regen_done", () -> AttachmentType
            .<List<String>>builder(() -> List.of())
            .serialize(Codec.STRING.listOf().fieldOf("value"))
            .build());

    public static void init() {}

    private static List<String> cached;
    private static Object cachedFor;

    static List<String> features(ServerLevel level) {
        var registry = level.registryAccess().lookupOrThrow(Registries.PLACED_FEATURE);
        if (cachedFor == registry) return cached;
        List<String> out = new ArrayList<>(FLORA);
        registry.listElements()
                .map(h -> h.key().identifier())
                .filter(id -> id.getNamespace().equals(Mechanical.MODID) && !id.getPath().endsWith("_checked"))
                .map(id -> id.getPath())
                .filter(p -> TREES.stream().anyMatch(t -> p.startsWith(t + "_")))
                .sorted().forEach(out::add);
        cached = List.copyOf(out);
        cachedFor = registry;
        return cached;
    }

    /** A chunk generated now has every feature already. */
    static void markNew(ServerLevel level, LevelChunk chunk) {
        chunk.setData(DONE, features(level));
        chunk.markUnsaved();
    }

    /** Retrogen just placed the flora (not the trees) in this chunk. */
    static void markRetrogenned(LevelChunk chunk) {
        List<String> have = new ArrayList<>(chunk.getData(DONE));
        for (String f : FLORA) if (!have.contains(f)) have.add(f);
        chunk.setData(DONE, have);
    }

    /** Regens the square of chunks round center; returns {chunks given something, chunks that had it all, chunks skipped as builds, waystones built}. */
    public static int[] regen(ServerLevel level, ChunkPos center, int radius) {
        List<String> all = features(level);
        int done = 0, had = 0, built = 0, stones = 0;
        for (int cx = center.x() - radius; cx <= center.x() + radius; cx++)
            for (int cz = center.z() - radius; cz <= center.z() + radius; cz++) {
                if (waystone(level, cx, cz)) stones++;
                LevelChunk chunk = level.getChunk(cx, cz);
                List<String> have = chunk.getData(DONE);
                List<String> missing = all.stream().filter(f -> !have.contains(f)).toList();
                if (missing.isEmpty()) {
                    had++;
                    continue;
                }
                LevelChunk[] around = new LevelChunk[9];
                for (int i = 0; i < 9; i++) around[i] = level.getChunk(cx + i % 3 - 1, cz + i / 3 - 1); // features reach next door
                boolean builds = false;
                for (LevelChunk c : around) builds |= !Retrogen.noPlayerBlocks(c);
                if (builds) { // not marked: a later run may find the build gone
                    built++;
                    continue;
                }
                Retrogen.place(level, chunk, around, missing);
                for (LevelChunk c : around) c.markUnsaved();
                chunk.setData(DONE, all);
                done++;
            }
        return new int[] {done, had, built, stones};
    }

    /** Builds the waystone end standing in chunk (cx, cz), if one belongs there and is missing. */
    static boolean waystone(ServerLevel level, int cx, int cz) {
        int[] other = Waystones.partner(level, cx, cz);
        if (other == null) return false;
        level.getChunk(cx, cz); // a chunk generated now builds its own stone
        int x = cx * 16 + 8, z = cz * 16 + 8;
        boolean missing = Waystones.findStone(level, x, z) == null;
        if (missing) Waystones.build(level, x, z, Waystones.toward(cx, cz, other[0], other[1]), level.getRandom());
        com.mechanical.dashboard.Landmarks.add(level, "waystone", x, z); // standing ones too: this marks stones older than the map's markers
        return missing;
    }

    /** Builds every waystone end within blocks of center; returns {ends built, ends already standing}. */
    static int[] waystones(ServerLevel level, BlockPos center, int blocks) {
        int built = 0, stood = 0;
        int r = Math.floorDiv(blocks, Waystones.REGION) + 1;
        int rx0 = Math.floorDiv(center.getX(), Waystones.REGION), rz0 = Math.floorDiv(center.getZ(), Waystones.REGION);
        for (int rx = rx0 - r; rx <= rx0 + r; rx++)
            for (int rz = rz0 - r; rz <= rz0 + r; rz++) {
                int[] p = Waystones.pair(level, rx, rz);
                for (int e = 0; e + 1 < p.length; e += 2) {
                    if (Math.hypot(p[e] * 16 + 8 - center.getX(), p[e + 1] * 16 + 8 - center.getZ()) > blocks) continue;
                    if (waystone(level, p[e], p[e + 1])) built++;
                    else stood++;
                }
            }
        return new int[] {built, stood};
    }

    @SubscribeEvent
    static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("regen").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("radius", IntegerArgumentType.integer(0, MAX_RADIUS))
                        .executes(ctx -> run(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "radius"))))
                .then(Commands.literal("waystones").then(Commands.argument("blocks", IntegerArgumentType.integer(0, MAX_WAYSTONE_BLOCKS))
                        .executes(ctx -> runWaystones(ctx.getSource(), IntegerArgumentType.getInteger(ctx, "blocks")))))
                .then(Commands.literal("ward_waystones").executes(ctx -> runWardWaystones(ctx.getSource()))));
    }

    /**
     * /regen ward_waystones: in a world made before v0.415.0, takes down the stones of every pair that crossed the Old Ward
     * (one end in The Warded Wood, one outside) and builds the pairs that replace them. Running it twice does nothing more.
     * The pairs are worked out by {@link #wardPlan} off the server thread (it samples the region engine for minutes: a 60 s
     * watchdog crash when run in the tick), then {@link #wardApply} changes the blocks.
     */
    static List<int[]>[] wardPlan(ServerLevel level) {
        var source = level.getChunkSource();
        long seed = level.getSeed();
        if (WardLine.of(seed, source.getGenerator(), source.randomState()) == null) return null;
        List<int[]> gone = new ArrayList<>(), added = new ArrayList<>();
        // every region with an end that may lie inside the Ward (the wall is at most WardLine.MAX out, pairs Waystones.MAX long)
        int r = Math.floorDiv(WardLine.MAX + Waystones.MAX, Waystones.REGION) + 1;
        for (int rx = -r; rx <= r; rx++)
            for (int rz = -r; rz <= r; rz++) {
                int[] old = Waystones.pair(seed, source.getGenerator(), source.randomState(), rx, rz, null), now = Waystones.pair(level, rx, rz);
                if (java.util.Arrays.equals(old, now)) continue;
                for (int e = 0; e + 1 < old.length; e += 2)
                    if (Waystones.partner(level, old[e], old[e + 1]) == null) gone.add(new int[] {old[e], old[e + 1]}); // no longer an end
                for (int e = 0; e + 1 < now.length; e += 2) {
                    Waystones.partner(level, now[e], now[e + 1]); // fills the pair cache so wardApply's waystone() stays quick
                    added.add(new int[] {now[e], now[e + 1]});
                }
            }
        @SuppressWarnings("unchecked") List<int[]>[] plan = new List[] {gone, added};
        return plan;
    }

    /** On the server thread: takes down the old ends and builds the new ones; returns {taken down, built}. */
    static int[] wardApply(ServerLevel level, List<int[]>[] plan) {
        int removed = 0, built = 0;
        for (int[] c : plan[0]) {
            int x = c[0] * 16 + 8, z = c[1] * 16 + 8;
            if (Waystones.handSet(level, x, z)) continue;
            level.getChunk(c[0], c[1]);
            BlockPos base = Waystones.findStone(level, x, z);
            if (base == null) continue;
            Waystones.unbuild(level, base);
            removed++;
        }
        for (int[] c : plan[1]) if (waystone(level, c[0], c[1])) built++;
        return new int[] {removed, built};
    }

    private static int runWardWaystones(CommandSourceStack source) {
        ServerLevel level = overworld(source);
        if (level == null) return 0;
        source.sendSuccess(() -> Component.literal("Working out the waystones across the Old Ward, this takes a few minutes..."), true);
        java.util.concurrent.CompletableFuture.supplyAsync(() -> wardPlan(level), net.minecraft.util.Util.backgroundExecutor()).whenComplete((plan, error) ->
                level.getServer().execute(() -> {
                    if (error != null) {
                        Mechanical.LOGGER.error("regen ward_waystones failed", error);
                        source.sendFailure(Component.literal("Regen ward_waystones failed: " + error));
                    } else if (plan == null) {
                        source.sendFailure(Component.literal("This world has no Old Ward"));
                    } else {
                        int[] r = wardApply(level, plan);
                        source.sendSuccess(() -> Component.literal("Waystones across the Old Ward: " + r[0] + " taken down, " + r[1] + " new ones built"), true);
                    }
                }));
        return 1;
    }

    private static ServerLevel overworld(CommandSourceStack source) {
        if (source.getLevel().dimension() == Level.OVERWORLD) return source.getLevel();
        source.sendFailure(Component.literal("Regen only works in the Overworld"));
        return null;
    }

    private static int run(CommandSourceStack source, int radius) {
        ServerLevel level = overworld(source);
        if (level == null) return 0;
        int[] r = regen(level, ChunkPos.containing(BlockPos.containing(source.getPosition())), radius);
        source.sendSuccess(() -> Component.literal("New bushes, vines, maize and orchard trees added to " + r[0] + " chunks; " + r[1]
                + " already had them; " + r[2] + " left alone (player builds nearby); " + r[3] + " waystones built"), true);
        return r[0];
    }

    private static int runWaystones(CommandSourceStack source, int blocks) {
        ServerLevel level = overworld(source);
        if (level == null) return 0;
        int[] r = waystones(level, BlockPos.containing(source.getPosition()), blocks);
        source.sendSuccess(() -> Component.literal("Waystones within " + blocks + " blocks: " + r[0] + " built, " + r[1] + " already standing"), true);
        return r[0];
    }

    private Regen() {}
}
