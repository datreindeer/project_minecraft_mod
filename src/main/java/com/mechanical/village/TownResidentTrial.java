package com.mechanical.village;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.List;
import java.util.Locale;
import java.util.Map;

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
    private record Phase(String name, long clock, boolean watched, boolean town) {
        Phase(String name, long clock, boolean watched) {
            this(name, clock, watched, true);
        }
    }

    /** With MECHANICAL_RESIDENTTRIAL=profile: the land without its people first, a night, then away three days and back; each phase's second half profiled. */
    private static final boolean PROFILE = "profile".equals(System.getenv("MECHANICAL_RESIDENTTRIAL"));
    private static final List<Phase> PHASES = PROFILE
            ? List.of(new Phase("land only, nobody 09:30", 3500, false, false), new Phase("to work 06:40", 670, true), new Phase("at work 09:30, goods carried", 3500, true),
                    new Phase("home 17:55", 11920, true), new Phase("at work, nobody near", 3500, false), new Phase("night 00:00", 18000, true),
                    new Phase("back after 3 days away", 3500, true))
            : List.of(new Phase("to work 06:40", 670, true), new Phase("to the square 11:55", 5920, true),
            new Phase("home 17:55", 11920, true), new Phase("to work, nobody near", 670, false), new Phase("at work 09:30, goods carried", 3500, true));
    /** MECHANICAL_TRIALSIZE: "small" or "large", the nearest land of that size; else the nearest. */
    private static final String SIZE = System.getenv("MECHANICAL_TRIALSIZE");
    private static jdk.jfr.Recording jfr;
    /** Away before the last phase: ticks since the land was let go, -1 when not away. */
    private static int away = -1;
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
                    .filter(s -> !"small".equals(SIZE) || s.size() == TownSites.SMALL).filter(s -> !"large".equals(SIZE) || s.size() == TownSites.LARGE)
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
        } else if (away >= 0) {
            away(level);
        } else if (clock == WARM) {
            stuck0 = TownResident.stuck;
            arrivals0 = arrivals;
            trips0 = TownResident.trips;
            nanos0 = nanos;
        } else if (clock > WARM) {
            ticks[clock - WARM - 1] = took;
            if (PROFILE && clock == WARM + (PHASES.get(phase).name.startsWith("back") ? 1 : MEASURE / 2)) profile(level, true);
            if (clock == WARM + MEASURE) {
                if (PROFILE) profile(level, false);
                tally(level);
                if (PROFILE && phase + 2 == PHASES.size()) away = 0;
                else if (phase + 1 < PHASES.size()) next(level);
                else finish(event);
            }
        }
    }

    private static void next(ServerLevel level) {
        phase++;
        clock = 0;
        Phase p = PHASES.get(phase);
        TownResident.watched = p.watched;
        if (p.town) TownResidents.ALWAYS.put(site.seed(), site);
        Calendar.overworldClock(level.getServer()).ifPresent(c -> level.getServer().clockManager().setTotalTicks(c,
                Math.floorDiv(level.getOverworldClockTime(), Calendar.CLOCK_DAY) * Calendar.CLOCK_DAY + Calendar.CLOCK_DAY + p.clock));
        if (p.name.startsWith("back")) {
            clock = WARM; // the return itself is measured, from the first tick
            stuck0 = TownResident.stuck;
            arrivals0 = arrivals;
            trips0 = TownResident.trips;
            nanos0 = nanos;
            force(level, true);
            return;
        }
    }

    private static void force(ServerLevel level, boolean on) {
        for (int x = (site.x() - site.reach()) >> 4; x <= (site.x() + site.reach()) >> 4; x++)
            for (int z = (site.z() - site.reach()) >> 4; z <= (site.z() + site.reach()) >> 4; z++) level.setChunkForced(x, z, on);
    }

    /** Away: the land let go until none of it is loaded, three days pass, then back (the last phase). */
    private static void away(ServerLevel level) {
        if (away++ == 0) {
            TownResidents.ALWAYS.remove(site.seed());
            TownResident.watched = false;
            force(level, false);
            return;
        }
        if (away % 100 != 0) return;
        int n = 0;
        for (int x = (site.x() - site.reach()) >> 4; x <= (site.x() + site.reach()) >> 4; x++)
            for (int z = (site.z() - site.reach()) >> 4; z <= (site.z() + site.reach()) >> 4; z++) if (level.hasChunk(x, z)) n++;
        long left = level.getEntities(TownResident.TYPE.get(), e -> true).size() + level.getEntities(TownWatch.TYPE.get(), e -> true).size();
        Mechanical.LOGGER.info("Resident trial: away, {} chunks still loaded, {} residents", n, left);
        if (n > 0 && away < 6000) return;
        report.add(String.format(Locale.ROOT, "away: land let go in %d ticks, %d chunks still loaded, %d residents left", away, n, left));
        away = -1;
        // three days on; next() sets the clock to the day after, so two more
        Calendar.overworldClock(level.getServer()).ifPresent(c -> level.getServer().clockManager().setTotalTicks(c, level.getOverworldClockTime() + 2L * Calendar.CLOCK_DAY));
        next(level);
    }

    /** The second half of a phase: /perf (10 s of vanilla sections, by entity type) and a Java Flight Recording (where the server thread is). */
    private static void profile(ServerLevel level, boolean start) {
        var server = level.getServer();
        if (start) server.getCommands().performPrefixedCommand(server.createCommandSourceStack(), "perf start"); // 10 s, then a zip in debug/profiling
        try {
            if (start) {
                jfr = new jdk.jfr.Recording(jdk.jfr.Configuration.getConfiguration("profile"));
                jfr.start();
            } else {
                jfr.stop();
                jfr.dump(java.nio.file.Path.of("trial-phase" + phase + ".jfr"));
                jfr.close();
            }
        } catch (Exception e) {
            Mechanical.LOGGER.error("Resident trial: no flight recording", e);
        }
        Mechanical.LOGGER.info("Resident trial: profile {} for phase {} {}", start ? "started" : "stopped", phase, PHASES.get(phase).name);
    }

    private static void tally(ServerLevel level) {
        long[] t = ticks.clone();
        Arrays.sort(t);
        long alive = level.getEntities(TownResident.TYPE.get(), e -> e.isAlive()).size();
        long walking = level.getEntities(TownResident.TYPE.get(), e -> e.going != null).size();
        report.add(String.format(Locale.ROOT, "%-24s tick mean %5.1f ms  p95 %5.1f  worst %5.1f | residents %.2f ms a tick | %d residents, %d walking at the end, %d arrivals, %d set off with goods, stuck %d",
                PHASES.get(phase).name, Arrays.stream(t).average().orElse(0) / 1e6, t[t.length * 95 / 100] / 1e6, t[t.length - 1] / 1e6, (nanos - nanos0) / 1e6 / MEASURE,
                alive, walking, arrivals - arrivals0, TownResident.trips - trips0, TownResident.stuck - stuck0));
        if (PROFILE) {
            Map<String, Integer> kinds = new java.util.TreeMap<>();
            var box = new net.minecraft.world.phys.AABB(site.x() - site.reach(), -64, site.z() - site.reach(), site.x() + site.reach(), 320, site.z() + site.reach());
            for (var e : level.getEntities((net.minecraft.world.entity.Entity) null, box, e -> true)) kinds.merge(e.typeHolder().getRegisteredName(), 1, Integer::sum);
            long[] clean = Arrays.copyOf(ticks, MEASURE / 2);
            Arrays.sort(clean);
            report.add(String.format(Locale.ROOT, "   unprofiled half: mean %.2f p95 %.2f | entities on the land %s", Arrays.stream(clean).average().orElse(0) / 1e6, clean[clean.length * 95 / 100] / 1e6, kinds));
        }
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
