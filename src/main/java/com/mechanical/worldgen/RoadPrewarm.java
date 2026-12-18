package com.mechanical.worldgen;

import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;

import com.mechanical.Mechanical;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.LevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Plans the roads before the chunks need them, on a thread of its own: round the world's middle as it loads, and round
 * every player in the overworld, {@link #AHEAD} blocks out. Planning is a pure function of the seed computed once
 * (RoadNetwork#once), so this changes nothing but when it happens: a worldgen thread that gets there first does the work
 * itself, one that comes while it is being done waits only for the rest of that one piece.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
final class RoadPrewarm {
    /** The ground is planned in squares of this side, each as soon as a player's surroundings reach it. */
    private static final int SQUARE = 256;
    /** How far from a player the roads are planned: past the widest view distance, with room to fly into. */
    static final int AHEAD = 640;

    private static final Set<Long> asked = ConcurrentHashMap.newKeySet();
    private static ExecutorService thread;

    private static synchronized ExecutorService thread() {
        if (thread == null) thread = Executors.newSingleThreadExecutor(r -> {
            Thread t = new Thread(r, "mechanical-road-prewarm");
            t.setDaemon(true);
            t.setPriority(Thread.NORM_PRIORITY - 2);
            return t;
        });
        return thread;
    }

    /** Queues every square within {@code reach} of x,z that hasn't been asked for yet, nearest first. */
    static void around(RoadNetwork net, int x, int z, int reach) {
        int cx = Math.floorDiv(x, SQUARE), cz = Math.floorDiv(z, SQUARE), r = (reach + SQUARE - 1) / SQUARE;
        for (int ring = 0; ring <= r; ring++)
            for (int dx = -ring; dx <= ring; dx++)
                for (int dz = -ring; dz <= ring; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != ring) continue;
                    int sx = cx + dx, sz = cz + dz;
                    if (!asked.add(ChunkPos.pack(sx, sz))) continue;
                    thread().execute(() -> {
                        try {
                            net.near(new BoundingBox(sx * SQUARE, -64, sz * SQUARE, sx * SQUARE + SQUARE - 1, 320, sz * SQUARE + SQUARE - 1));
                        } catch (RuntimeException e) { // the chunk that needs it will report it
                            Mechanical.LOGGER.debug("road prewarm failed at {} {}", sx * SQUARE, sz * SQUARE, e);
                        }
                    });
                }
    }

    @SubscribeEvent
    static void onLoad(LevelEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        stop();
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        if (net == null) return;
        net.startSpawn();
        around(net, 0, 0, 256);
    }

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post event) {
        if (event.getServer().getTickCount() % 20 != 0) return;
        for (ServerPlayer p : event.getServer().getPlayerList().getPlayers()) {
            ServerLevel level = p.level();
            if (level.dimension() != Level.OVERWORLD) continue;
            RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
            if (net != null) around(net, p.getBlockX(), p.getBlockZ(), AHEAD);
        }
    }

    @SubscribeEvent
    static void onStop(ServerStoppingEvent event) {
        stop();
    }

    private static synchronized void stop() {
        if (thread != null) thread.shutdownNow();
        thread = null;
        asked.clear();
    }

    private RoadPrewarm() {}
}
