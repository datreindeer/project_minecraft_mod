package com.mechanical.capital;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.CompletableFuture;

import com.mechanical.Mechanical;
import com.mechanical.worldgen.CapitalSite;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.TicketType;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * Raises the Capital's wall in a world, in the background: from the world's first tick it runs the ring's build a step at a
 * time ({@link CapitalRing#steps}) in the server's spare time each tick, having the chunks each step works in generated
 * ahead by the world's own threads, so the game never stalls on it. Whether it is done is kept with the world; a build cut
 * off by a restart starts over (every step can be run again).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class CapitalBuild extends SavedData {
    /** Spare time a tick may spend on the build, and how many steps ahead chunks are asked for. */
    private static final long BUDGET_NANOS = 12_000_000L;
    private static final int AHEAD = 3;

    private static final Codec<CapitalBuild> CODEC = Codec.BOOL.xmap(CapitalBuild::new, d -> d.done);
    private static final SavedDataType<CapitalBuild> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "capital_build"),
            () -> new CapitalBuild(false), CODEC);

    private boolean done;

    private CapitalBuild(boolean done) {
        this.done = done;
    }

    public static CapitalBuild get(ServerLevel level) {
        return level.getDataStorage().computeIfAbsent(TYPE);
    }

    public boolean done() {
        return done;
    }

    /** Marks the Capital built (a build run all at once, by the sample command or the shots). */
    public void markDone() {
        done = true;
        setDirty();
    }

    /** The build under way in this server session. */
    private static final class Job {
        final CapitalRing ring;
        final List<CapitalRing.Step> steps;
        final Set<ChunkPos> held = new HashSet<>();
        /**
         * Chunks no step ahead needs, held until the light engine has worked in what was built there: let go at once, a
         * chunk is saved and unloaded with its light from before the build (dark patches round every lamp in it).
         */
        final Map<ChunkPos, CompletableFuture<?>> settling = new HashMap<>();
        int next;

        Job(CapitalRing ring, List<CapitalRing.Step> steps) {
            this.ring = ring;
            this.steps = steps;
        }
    }

    private static Job job;
    private static ServerLevel jobLevel;

    @SubscribeEvent
    static void tick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        CapitalBuild data = get(level);
        if (data.done) {
            if (job != null && settle(level, true)) {
                job = null;
                jobLevel = null;
            }
            return;
        }
        if (job == null || jobLevel != level) {
            BlockPos site = CapitalSite.centre(level);
            if (site == null) {
                data.markDone(); // no road network here, no Capital
                return;
            }
            CapitalRing ring = CapitalRing.at(level, site);
            job = new Job(ring, ring.steps(CapitalRing.FULL_RADIUS));
            jobLevel = level;
            Mechanical.LOGGER.info("Raising the Capital at {} {}: {} steps", site.getX(), site.getZ(), job.steps.size());
        }
        settle(level, false);
        long start = System.nanoTime();
        while (job.next < job.steps.size() && System.nanoTime() - start < BUDGET_NANOS) {
            // ask for the chunks of this step and the next few; run the step only once its own are all there
            for (int k = job.next; k < Math.min(job.steps.size(), job.next + AHEAD); k++)
                for (ChunkPos c : job.steps.get(k).chunks()) {
                    job.settling.remove(c);
                    if (job.held.add(c)) level.getChunkSource().addTicketWithRadius(TicketType.FORCED, c, 0);
                }
            CapitalRing.Step step = job.steps.get(job.next);
            boolean ready = true;
            for (ChunkPos c : step.chunks()) ready &= level.hasChunk(c.x(), c.z());
            if (!ready) break;
            step.run().run();
            job.next++;
            // let go of what no step ahead still needs
            Set<ChunkPos> keep = new HashSet<>();
            for (int k = job.next; k < Math.min(job.steps.size(), job.next + AHEAD); k++) keep.addAll(job.steps.get(k).chunks());
            for (ChunkPos c : step.chunks()) if (!keep.contains(c) && job.held.contains(c)) letGo(level, c);
        }
        if (job.next >= job.steps.size()) {
            CapitalGate.man(level, job.ring.ring());
            com.mechanical.dashboard.Landmarks.add(level, "capital", job.ring.ring().centre().getX(), job.ring.ring().centre().getZ());
            data.markDone(); // its chunks are let go as their light settles
            Mechanical.LOGGER.info("The Capital stands");
        }
    }

    private static void letGo(ServerLevel level, ChunkPos c) {
        job.settling.put(c, level.getChunkSource().getLightEngine().waitForPendingTasks(c.x(), c.z()));
    }

    /** Releases the chunks whose light is worked in ({@code all}: every held chunk is let go first); true once none is held. */
    private static boolean settle(ServerLevel level, boolean all) {
        if (all) for (ChunkPos c : job.held) if (!job.settling.containsKey(c)) letGo(level, c);
        job.settling.entrySet().removeIf(e -> {
            if (!e.getValue().isDone()) return false;
            job.held.remove(e.getKey());
            level.getChunkSource().removeTicketWithRadius(TicketType.FORCED, e.getKey(), 0);
            return true;
        });
        return job.held.isEmpty();
    }
}
