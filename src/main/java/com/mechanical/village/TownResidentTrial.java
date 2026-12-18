package com.mechanical.village;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;

import com.mechanical.Calendar;
import com.mechanical.Mechanical;
import com.mechanical.worldgen.region.TownSites;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Dev only: with MECHANICAL_RESIDENTTRIAL set, the server loads the whole town land nearest 0, 0, lets its residents live there
 * as if a player stood by each (every step walked) at the busiest hours (to work, to the square, home), then with nobody near,
 * times every tick, writes the result to the log and residents-trial.txt and stops.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
final class TownResidentTrial {
    private static final int WARM = 400, MEASURE = 2400;
    /** Phase: name, clock time to start at (06:00 is 0), everyone watched. */
    private record Phase(String name, long clock, boolean watched) {}

    private static final List<Phase> PHASES = List.of(new Phase("to work 06:40", 670, true), new Phase("to the square 11:55", 5920, true),
            new Phase("home 17:55", 11920, true), new Phase("to work, nobody near", 670, false), new Phase("at work 09:30, goods carried", 3500, true));
    private static TownSites.Site site;
    private static int phase = -1, clock;
    private static long began, loadBegan;
    private static int stuck0, arrivals0, trips0;
    private static long nanos0;
    private static final long[] ticks = new long[MEASURE];
    private static final List<String> report = new ArrayList<>();
    static long nanos;
    static int arrivals;

    private TownResidentTrial() {}

    @SubscribeEvent
    static void onStarted(ServerStartedEvent event) {
        if (System.getenv("MECHANICAL_RESIDENTTRIAL") == null) return;
        ServerLevel level = event.getServer().overworld();
        event.getServer().tickRateManager().setTickRate(19.99F); // not 20: an empty server halves that
        for (int far = 2000; site == null; far += 2000) {
            int f = far;
            site = com.mechanical.worldgen.region.RegionEngine.of(com.mechanical.worldgen.region.RegionCheck.engineSeed(level.getSeed())).towns().within(-f, -f, f, f).stream()
                    .min(java.util.Comparator.comparingDouble(s -> s.distance(0, 0))).orElse(null);
        }
        loadBegan = System.nanoTime();
        for (int x = (site.x() - site.reach()) >> 4; x <= (site.x() + site.reach()) >> 4; x++)
            for (int z = (site.z() - site.reach()) >> 4; z <= (site.z() + site.reach()) >> 4; z++) level.setChunkForced(x, z, true);
        Mechanical.LOGGER.info("Resident trial at {} {}", site.x(), site.z());
    }

    @SubscribeEvent
    static void before(ServerTickEvent.Pre event) {
        began = System.nanoTime();
    }

    @SubscribeEvent
    static void after(ServerTickEvent.Post event) {
        if (site == null) return;
        long took = System.nanoTime() - began;
        ServerLevel level = event.getServer().overworld();
        clock++;
        if (phase == -1) {
            if (clock % 100 != 0) return;
            int n = 0, all = 0;
            for (int x = (site.x() - site.reach()) >> 4; x <= (site.x() + site.reach()) >> 4; x++)
                for (int z = (site.z() - site.reach()) >> 4; z <= (site.z() + site.reach()) >> 4; z++, all++) if (level.areEntitiesActuallyLoadedAndTicking(new ChunkPos(x, z))) n++;
            Mechanical.LOGGER.info("Resident trial: {} of {} chunks", n, all);
            if (n < all || TownResidents.town(level, site) == null) return;
            report.add(String.format(Locale.ROOT, "land loaded in %.0f s, %d residents", (System.nanoTime() - loadBegan) / 1e9, TownResidents.town(level, site).people().size()));
            next(level);
        } else if (clock == WARM) {
            stuck0 = TownResident.stuck;
            arrivals0 = arrivals;
            trips0 = TownResident.trips;
            nanos0 = nanos;
        } else if (clock > WARM) {
            ticks[clock - WARM - 1] = took;
            if (clock == WARM + MEASURE) {
                tally(level);
                if (phase + 1 < PHASES.size()) next(level);
                else finish(event);
            }
        }
    }

    private static void next(ServerLevel level) {
        phase++;
        clock = 0;
        Phase p = PHASES.get(phase);
        TownResident.watched = p.watched;
        TownResidents.ALWAYS.put(site.seed(), site);
        Calendar.overworldClock(level.getServer()).ifPresent(c -> level.getServer().clockManager().setTotalTicks(c,
                Math.floorDiv(level.getOverworldClockTime(), Calendar.CLOCK_DAY) * Calendar.CLOCK_DAY + Calendar.CLOCK_DAY + p.clock));
    }

    private static void tally(ServerLevel level) {
        long[] t = ticks.clone();
        Arrays.sort(t);
        long alive = level.getEntities(TownResident.TYPE.get(), e -> e.isAlive()).size();
        long walking = level.getEntities(TownResident.TYPE.get(), e -> e.going != null).size();
        report.add(String.format(Locale.ROOT, "%-24s tick mean %5.1f ms  p95 %5.1f  worst %5.1f | residents %.2f ms a tick | %d residents, %d walking at the end, %d arrivals, %d set off with goods, stuck %d",
                PHASES.get(phase).name, Arrays.stream(t).average().orElse(0) / 1e6, t[t.length * 95 / 100] / 1e6, t[t.length - 1] / 1e6, (nanos - nanos0) / 1e6 / MEASURE,
                alive, walking, arrivals - arrivals0, TownResident.trips - trips0, TownResident.stuck - stuck0));
        Mechanical.LOGGER.info("Resident trial: {}", report.getLast());
    }

    private static void finish(ServerTickEvent.Post event) {
        site = null;
        Mechanical.LOGGER.info("Resident trial result:\n{}", String.join("\n", report));
        try {
            java.nio.file.Files.write(java.nio.file.Path.of("residents-trial.txt"), report);
        } catch (java.io.IOException e) {
            Mechanical.LOGGER.error("Resident trial: no result file", e);
        }
        event.getServer().halt(false);
    }
}
