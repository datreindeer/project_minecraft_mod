package com.mechanical.capital;

import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.TravoisEntity;
import com.mojang.brigadier.arguments.StringArgumentType;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.SharedSuggestionProvider;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * /capital rebuild [district]: builds the Capital again into a world that already has it, so a city made with an older
 * version gets what has been added since. Chunk by chunk, a few each tick, exactly as the world's generation makes them
 * ({@link CapitalRing#generate}): the land is shaped anew, which clears everything standing over it (also what players
 * built or stored there), then the houses, streets, wall and gates are written, and the guards and fixed carts set again
 * (the old ones taken away first). With a district only the chunks that district (and its great buildings) has a part in.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
final class CapitalRebuild {
    /** Chunks kept loaded ahead of the one being built (their entities load a few ticks after them), and the work of one tick. */
    private static final int AHEAD = 12, PATIENCE = 200;
    private static final long BUDGET = 25_000_000L;

    private static final class Job {
        final ServerLevel level;
        final CapitalRing ring;
        final long[] chunks;
        final CommandSourceStack source;
        final LongOpenHashSet forced = new LongOpenHashSet();
        int next, ahead, waited;

        Job(ServerLevel level, CapitalRing ring, long[] chunks, CommandSourceStack source) {
            this.level = level;
            this.ring = ring;
            this.chunks = chunks;
            this.source = source;
        }
    }

    private static @Nullable Job job;

    private CapitalRebuild() {}

    @SubscribeEvent
    static void register(RegisterCommandsEvent event) {
        var districts = new java.util.ArrayList<>(CapitalPlan.PLAN.districts.subList(1, CapitalPlan.PLAN.districts.size()));
        districts.add("melee");
        districts.add("cathedral");
        districts.add("temple");
        districts.add("library");
        districts.add("square");
        districts.add("market");
        districts.add("crafts");
        districts.add("eastmarket");
        districts.add("inns");
        districts.add("barracks");
        districts.add("prison");
        districts.add("stables");
        districts.add("nobles");
        districts.add("slum");
        districts.add("forecourt");
        districts.add("catacombs");
        districts.add("thieves");
        districts.add("sewers");
        districts.add("bank");
        districts.add("orders");
        districts.add("arena");
        event.getDispatcher().register(Commands.literal("capital").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("rebuild").executes(ctx -> start(ctx.getSource(), null))
                        .then(Commands.argument("district", StringArgumentType.word()).suggests((ctx, b) -> SharedSuggestionProvider.suggest(districts, b))
                                .executes(ctx -> start(ctx.getSource(), StringArgumentType.getString(ctx, "district"))))));
    }

    private static int start(CommandSourceStack source, @Nullable String district) {
        Job running = job;
        if (running != null) {
            source.sendFailure(Component.literal("The Capital is already being rebuilt: chunk " + running.next + " of " + running.chunks.length));
            return 0;
        }
        boolean melee = "melee".equals(district) || "cathedral".equals(district) || "temple".equals(district) || "library".equals(district) || "square".equals(district) || "market".equals(district) || "crafts".equals(district) || "eastmarket".equals(district) || "bank".equals(district) || "orders".equals(district) || "arena".equals(district) || "inns".equals(district) || "barracks".equals(district) || "prison".equals(district) || "stables".equals(district) || "nobles".equals(district) || "slum".equals(district) || "forecourt".equals(district) || "catacombs".equals(district) || "thieves".equals(district) || "sewers".equals(district); // not districts of the plan: the Melee Guild's or the Cathedral's own chunks alone
        int d = district == null ? -1 : CapitalPlan.PLAN.districts.indexOf(district);
        if (district != null && d < 1 && !melee) {
            source.sendFailure(Component.literal("No such district: " + district));
            return 0;
        }
        ServerLevel level = source.getServer().overworld();
        CapitalRing ring = CapitalRing.fresh(level);
        if (ring == null) {
            source.sendFailure(Component.literal("This world has no Capital"));
            return 0;
        }
        // the castle and the Magic Guild stick out past their district on the plan: their own chunks too, or they stand cut off
        List<CapitalCastle.Part> parts = "castle".equals(district) ? CapitalCastle.parts() : "magic".equals(district) ? CapitalMageGuild.parts() : "cathedral".equals(district) ? CapitalCathedral.parts() : "temple".equals(district) ? CapitalTemple.parts() : "library".equals(district) ? CapitalLibrary.parts() : "square".equals(district) ? CapitalSquare.parts() : "market".equals(district) ? CapitalMarket.parts() : "crafts".equals(district) ? CapitalCrafts.parts() : "eastmarket".equals(district) ? CapitalEastMarket.parts() : "bank".equals(district) ? CapitalBank.parts() : "orders".equals(district) ? CapitalOrders.parts() : "arena".equals(district) ? CapitalArena.parts() : "inns".equals(district) ? CapitalInns.parts() : "barracks".equals(district) ? CapitalBarracks.parts() : "prison".equals(district) ? CapitalPrison.parts() : "stables".equals(district) ? CapitalStables.parts() : "nobles".equals(district) ? CapitalNobles.parts() : "slum".equals(district) ? CapitalSlum.parts() : "forecourt".equals(district) ? CapitalForecourt.parts() : "catacombs".equals(district) ? CapitalCatacombs.parts() : "thieves".equals(district) || "sewers".equals(district) ? CapitalSewers.parts().stream().filter(p -> p.name().startsWith(district)).toList() : melee ? CapitalMeleeGuild.parts() : List.of();
        LongOpenHashSet own = new LongOpenHashSet();
        parts.forEach(p -> own.addAll(ring.chunks(p.x0(), p.z0(), p.x1(), p.z1())));
        long[] chunks = ring.chunks().longStream().filter(c -> district == null || own.contains(c) || d > 0 && has(ring.centre(), ChunkPos.unpack(c), d)).sorted().toArray();
        job = new Job(level, ring, chunks, source);
        source.sendSuccess(() -> Component.literal("Rebuilding the Capital" + (district == null ? "" : "cathedral".equals(district) ? "'s Cathedral" : "temple".equals(district) ? "'s Temple" : "library".equals(district) ? "'s Library" : "square".equals(district) ? "'s Great Square" : "market".equals(district) ? "'s Market Hall" : "crafts".equals(district) ? "'s Craft Streets" : "eastmarket".equals(district) ? "'s East Craft Market" : "bank".equals(district) ? "'s Bank" : "orders".equals(district) ? "'s Order Hall" : "arena".equals(district) ? "'s Arena" : "inns".equals(district) ? "'s inns" : "barracks".equals(district) ? "'s barracks" : "prison".equals(district) ? "'s gaol" : "stables".equals(district) ? "'s stables" : "nobles".equals(district) ? "'s noble quarter" : "slum".equals(district) ? "'s slum" : "forecourt".equals(district) ? "'s forecourt" : "catacombs".equals(district) ? "'s catacombs" : "thieves".equals(district) ? "'s Thieves' Market" : "sewers".equals(district) ? "'s sewers" : melee ? "'s Melee Guild" : "'s " + district + " district") + ": " + chunks.length + " chunks"), true);
        return chunks.length;
    }

    /**
     * Whether district d has a part in chunk c (sampled every third block). The Magic Guild's hill falls beyond its
     * district's line, so the hill and a chunk round it (the banks that meet it) count as the magic district's.
     */
    static boolean has(BlockPos centre, ChunkPos c, int d) {
        boolean magic = "magic".equals(CapitalPlan.PLAN.districts.get(d));
        for (int x = magic ? -16 : 0; x < (magic ? 32 : 16); x += 3)
            for (int z = magic ? -16 : 0; z < (magic ? 32 : 16); z += 3) {
                int px = c.getMinBlockX() + x - centre.getX(), pz = c.getMinBlockZ() + z - centre.getZ();
                if (x >= 0 && x < 16 && z >= 0 && z < 16 && CapitalPlan.PLAN.district(px, pz) == d || magic && CapitalRelief.RELIEF_MAP.hill(px, pz)) return true;
            }
        return false;
    }

    /** Whether a rebuild is under way. */
    static boolean running() {
        return job != null;
    }

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        Job j = job;
        if (j == null) return;
        long t0 = System.nanoTime();
        while (j.next < j.chunks.length && System.nanoTime() - t0 < BUDGET) {
            for (; j.ahead < Math.min(j.chunks.length, j.next + AHEAD); j.ahead++) {
                ChunkPos a = ChunkPos.unpack(j.chunks[j.ahead]);
                if (j.level.setChunkForced(a.x(), a.z(), true)) j.forced.add(j.chunks[j.ahead]);
            }
            long key = j.chunks[j.next];
            ChunkPos c = ChunkPos.unpack(key);
            // the old guards and carts can only be taken away once the chunk's entities are in
            if ((!j.level.areEntitiesLoaded(key) || j.level.getChunkSource().getChunkNow(c.x(), c.z()) == null) && j.waited++ < PATIENCE) return;
            j.waited = 0;
            try {
                build(j.level, j.ring, c);
            } catch (RuntimeException e) {
                Mechanical.LOGGER.error("Rebuilding the Capital failed in chunk {}", c, e);
            }
            if (j.forced.remove(key)) j.level.setChunkForced(c.x(), c.z(), false);
            j.next++;
        }
        if (j.next < j.chunks.length) return;
        job = null;
        Mechanical.LOGGER.info("The Capital is rebuilt: {} chunks", j.chunks.length);
        j.source.sendSuccess(() -> Component.literal("The Capital is rebuilt: " + j.chunks.length + " chunks"), true);
    }

    private static void build(ServerLevel level, CapitalRing ring, ChunkPos c) {
        AABB box = new AABB(c.getMinBlockX(), level.getMinY(), c.getMinBlockZ(), c.getMaxBlockX() + 1, level.getMaxY() + 1, c.getMaxBlockZ() + 1);
        // by where it stands, not what it touches: a wagon across the border belongs to one chunk only
        for (Entity e : level.getEntities((Entity) null, box, e -> (e instanceof CapitalGuard g && g.mode() == 0 || e instanceof TravoisEntity t && t.fixed()) && e.chunkPosition().equals(c)))
            e.discard();
        CapitalPatrols.clear(level, ring.centre(), c); // the walkers, by where they began
        CapitalWorkerSpawns.clear(level, ring.centre(), c); // the workers, ditto
        CapitalMageSpawns.clear(level, ring.centre(), c); // the Mage Guild, ditto
        CapitalMeleeSpawns.clear(level, ring.centre(), c); // the Melee Guild, ditto
        CapitalClericSpawns.clear(level, ring.centre(), c); // the Cathedral and Temple, ditto
        CapitalArcherSpawns.clear(level, ring.centre(), c); // the Archery Guild, ditto
        CapitalPlacesSpawns.clear(level, ring.centre(), c); // the special places' people, ditto
        CapitalCourtSpawns.clear(level, ring.centre(), c); // the court and servants, ditto
        CapitalCommonerSpawns.clear(level, ring.centre(), c); // the common folk, ditto
        CapitalCastleFolk.clear(level, ring.centre(), c); // the castle's household, ditto
        ring.generate(level, c);
        if (level.getChunk(c.x(), c.z()) instanceof LevelChunk chunk) chunk.postProcessGeneration(level); // joins the fences and walls it marked
    }

    @SubscribeEvent
    static void stopping(ServerStoppingEvent event) {
        Job j = job;
        if (j == null) return;
        job = null;
        j.forced.forEach(k -> j.level.setChunkForced(ChunkPos.getX(k), ChunkPos.getZ(k), false));
        Mechanical.LOGGER.warn("The Capital's rebuild stopped at chunk {} of {}: run /capital rebuild again", j.next, j.chunks.length);
    }
}
