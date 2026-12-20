package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.people.PlaceTitles;
import com.mechanical.people.WardCalm;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Old Ward's line (closed, in the forest, within its radii), the place titles' hysteresis and the calm's shares. */
@EventBusSubscriber(modid = MODID)
public final class WardTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"ward_line", "ward_titles", "ward_calm", "wizard_ward", "ward_home", "ward_roads", "ward_villages"};

    static {
        TEST_FUNCTIONS.register("ward_line", () -> WardTest::line);
        TEST_FUNCTIONS.register("ward_titles", () -> WardTest::titles);
        TEST_FUNCTIONS.register("ward_calm", () -> WardTest::calm);
        TEST_FUNCTIONS.register("wizard_ward", () -> WardTest::wizards);
        TEST_FUNCTIONS.register("ward_home", () -> WardTest::home);
        TEST_FUNCTIONS.register("ward_roads", () -> WardTest::roads);
        TEST_FUNCTIONS.register("ward_villages", () -> WardTest::villages);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ward"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 40, true)));
    }

    private static void line(GameTestHelper h) {
        for (long seed : new long[] {12345, 777}) {
            RoadNetwork net = RoadNetwork.forTest(h.getLevel().getServer(), seed);
            WardLine line = WardLine.compute(net);
            h.assertTrue(line != null, "seed " + seed + " has a wall");
            var source = (MultiNoiseBiomeSource) net.world.gen().getBiomeSource();
            var sampler = net.world.rs().createClimateSampler(SamplerContext.EMPTY_UNCACHED);
            int forest = 0;
            for (int i = 0; i < WardLine.RAYS; i++) {
                double r = line.radius[i];
                h.assertTrue(r >= WardLine.MIN && r <= WardLine.MAX, "radius " + r + " within 500-3000 (seed " + seed + ")");
                int j = (i + 1) % WardLine.RAYS;
                h.assertTrue(Math.abs(line.radius[j] - r) <= r * WardLine.SLOPE + 1e-6, "neighbours within 3 % at ray " + i);
                if (WardLine.forest(source, sampler, (int) line.vx[i], (int) line.vz[i])) forest++;
            }
            h.assertTrue(forest >= WardLine.RAYS * 0.9, "the wall stands in Deciduous Forest: " + forest + " of " + WardLine.RAYS + " (seed " + seed + ")");
            // closed: the ring's last segment is as short as the others, and walking round comes back to the start
            double[] start = line.point(0), end = line.point(line.length() - 0.01);
            h.assertTrue(Math.hypot(start[0] - end[0], start[1] - end[1]) < 1, "the ring closes");
            h.assertTrue(line.inside(0, 0) && !line.inside(WardLine.MAX + 100, 0), "0,0 inside, far out outside");
            // the signed distance agrees with inside() and is about the radial gap off the wall
            for (int i = 0; i < WardLine.RAYS; i += 16) {
                double a = WardLine.angle(i) + 0.01, r = line.radiusAt(Math.cos(a), Math.sin(a));
                double in = line.distance((r - 30) * Math.cos(a), (r - 30) * Math.sin(a)), out = line.distance((r + 30) * Math.cos(a), (r + 30) * Math.sin(a));
                h.assertTrue(in < -10 && in > -31 && out > 10 && out < 31, "distance at ray " + i + ": " + in + " / " + out);
            }
            h.assertTrue(line.towers().length >= line.length() / 500 - 1, "watch towers every 300-500 blocks");
            double[] t = line.towers();
            for (int i = 1; i < t.length; i++) h.assertTrue(t[i] - t[i - 1] >= 300 && t[i] - t[i - 1] <= 500, "tower spacing " + (t[i] - t[i - 1]));
            h.assertTrue(WardLine.compute(net).radius[37] == line.radius[37], "the same line again from the same seed");
        }
        h.succeed();
    }

    private static void titles(GameTestHelper h) {
        int m = PlaceTitles.MARGIN;
        h.assertTrue(!PlaceTitles.inside(false, -m, m) && PlaceTitles.inside(false, -m - 0.5, m), "enter only past -margin");
        h.assertTrue(PlaceTitles.inside(true, m, m) && !PlaceTitles.inside(true, m + 0.5, m), "leave only past +margin");
        // walking along the wall, wandering 10 blocks either side, never changes the state
        for (boolean was : new boolean[] {true, false}) {
            boolean s = was;
            for (int i = 0; i < 200; i++) s = PlaceTitles.inside(s, 10 * Math.sin(i * 0.37), m);
            h.assertTrue(s == was, "no flicker along the border");
        }
        h.succeed();
    }

    private static void calm(GameTestHelper h) {
        WardLine line = WardLine.compute(RoadNetwork.forTest(h.getLevel().getServer(), 12345));
        RandomSource random = RandomSource.create(42);
        int sea = 63, n = 1000;
        double[] wall = line.point(line.length() / 3);
        double l = Math.hypot(wall[0], wall[1]);
        double[][] spots = {{0, 0}, {wall[0] * (l - 3) / l, wall[1] * (l - 3) / l}, {wall[0] * (l + 60) / l, wall[1] * (l + 60) / l}};
        double[] want = {0.70, 0.30, 0};
        for (int k = 0; k < spots.length; k++) {
            int stopped = 0;
            for (int i = 0; i < n; i++) if (WardCalm.stops(line, spots[k][0], 80, spots[k][1], sea, random)) stopped++;
            h.assertTrue(Math.abs(stopped / (double) n - want[k]) <= 0.05, "spot " + k + ": " + stopped + " of " + n + " stopped, want " + want[k]);
        }
        int under = 0;
        for (int i = 0; i < n; i++) if (WardCalm.stops(line, 0, sea - 20, 0, sea, random)) under++;
        h.assertTrue(under == 0, "under ground nothing is stopped");
        h.assertTrue(WardCalm.share(-200) > 0.49 && WardCalm.share(-200) < 0.51, "half way in: half way between");
        h.succeed();
    }

    /** Wandering Wizards never spawn inside the wall: refused inside, allowed just outside, refused near 0,0 while the line is pending. */
    private static void wizards(GameTestHelper h) {
        WardLine line = WardLine.compute(RoadNetwork.forTest(h.getLevel().getServer(), 12345));
        var known = java.util.concurrent.CompletableFuture.completedFuture(new WardLine.Optional(line));
        double r = line.radiusAt(1, 0);
        h.assertTrue(WardLine.mayBeInside(known, 0, 0) && WardLine.mayBeInside(known, r - 20, 0), "refused inside the wall");
        h.assertTrue(!WardLine.mayBeInside(known, r + 20, 0) && !WardLine.mayBeInside(known, WardLine.MAX + 100, 0), "allowed outside the wall");
        var pending = new java.util.concurrent.CompletableFuture<WardLine.Optional>();
        h.assertTrue(WardLine.mayBeInside(pending, r + 20, 0) && !WardLine.mayBeInside(pending, WardLine.MAX + 100, 0), "pending: refused within MAX only");
        h.assertTrue(!WardLine.mayBeInside(java.util.concurrent.CompletableFuture.completedFuture(new WardLine.Optional(null)), 0, 0), "no wall: allowed");
        h.succeed();
    }

    /** Where the Ward's Curse wakes a player: inside the wall, near where they were taken, facing in (people.WardCurse). */
    private static void home(GameTestHelper h) {
        RoadNetwork net = RoadNetwork.forTest(h.getLevel().getServer(), 12345);
        WardLine line = WardLine.compute(net);
        int gates = WardGates.all(net, line).size();
        h.assertTrue(gates > 0, "the ring has gates");
        int atGate = 0;
        for (int i = 0; i < 12; i++) {
            double[] p = line.point(line.length() * i / 12);
            double l = Math.hypot(p[0], p[1]);
            double x = p[0] * (l + 30) / l, z = p[1] * (l + 30) / l; // 30 blocks out
            double[] home = line.home(net, x, z, true);
            double d = line.distance(home[0], home[1]);
            h.assertTrue(d < -WardLine.HOME_IN / 2 && d > -WardLine.HOME_IN * 2, "wakes inside, near the wall: " + d + " at " + i);
            // facing in: a step along the look goes further in
            double yaw = Math.toRadians(home[2]);
            h.assertTrue(line.distance(home[0] - Math.sin(yaw) * 4, home[1] + Math.cos(yaw) * 4) < d, "faces inward at " + i);
            for (WardGates.Gate g : WardGates.all(net, line)) if (Math.hypot(g.x() - home[0], g.z() - home[1]) < WardLine.HOME_IN * 3 + 1) atGate++;
        }
        h.assertTrue(atGate == 12, "every waking is on a gate's road: " + atGate + " of 12");
        // the outer wall round The Wardens' Clearing: the ring's width out, with gates of its own; from outside, wake beyond it facing out
        WardLine outer = line.outer();
        h.assertTrue(!WardGates.all(net, outer).isEmpty(), "the outer wall has gates");
        for (int i = 0; i < 12; i++) {
            double[] p = line.point(line.length() * i / 12);
            double w = -outer.distance(p[0], p[1]);
            h.assertTrue(w >= WardensClearing.MEAN - WardensClearing.SWING - 2 && w <= WardensClearing.WIDEST * 1.5,
                    "the outer wall stands the clearing's width out: " + w + " at " + i);
            double l = Math.hypot(p[0], p[1]);
            double x = p[0] * (l + w - 30) / l, z = p[1] * (l + w - 30) / l; // in the band, from the outside
            double[] home = line.homeOutside(net, x, z, true, 16);
            double d = outer.distance(home[0], home[1]);
            h.assertTrue(d > 16 && d < 16 + 6, "wakes just beyond the outer wall: " + d + " at " + i);
            double yaw = Math.toRadians(home[2]);
            h.assertTrue(outer.distance(home[0] - Math.sin(yaw) * 4, home[1] + Math.cos(yaw) * 4) > d, "faces outward at " + i);
        }
        h.succeed();
    }

    /**
     * No poor village (and no town) has its land in The Warded Wood: every site whose land, {@link
     * com.mechanical.worldgen.region.TownSites#WARD_MARGIN} wider, reaches inside the line is gone, and every one clear of it stays.
     */
    private static void villages(GameTestHelper h) {
        int gone = 0, kept = 0;
        for (long seed : new long[] {12345, 777, 4242}) {
            RoadNetwork net = RoadNetwork.forTest(h.getLevel().getServer(), seed); // binds the line to the seed's sites
            WardLine line = WardLine.of(net);
            h.assertTrue(line != null, "seed " + seed + " has a wall");
            var sites = net.rivers.towns();
            var stand = sites.villages(-4000, -4000, 4000, 4000);
            for (var v : sites.villages(-4000, -4000, 4000, 4000, true)) {
                boolean in = warded(line, v);
                h.assertTrue(stand.contains(v) != in, (in ? "a village in The Warded Wood: " : "a village clear of the ward gone: ") + v + " (seed " + seed + ")");
                h.assertTrue(in || sites.near(v.x(), v.z(), 0) == v, "village not found at its middle: " + v);
                if (in) {
                    gone++;
                    h.assertTrue(sites.near(v.x(), v.z(), 0) == null, "a village in the ward still found at its middle: " + v);
                } else kept++;
            }
            for (var t : sites.within(-6000, -6000, 6000, 6000)) h.assertTrue(!warded(line, t), "a town in The Warded Wood: " + t + " (seed " + seed + ")");
        }
        h.assertTrue(gone > 0 && kept > 0, "villages near the ward kept " + kept + ", gone " + gone + ": the test sees both");
        h.succeed();
    }

    /** Whether any of the site's land, with the margin, lies inside the line (sampled finer than TownSites does). */
    private static boolean warded(WardLine line, com.mechanical.worldgen.region.TownSites.Site s) {
        double edge = s.reach() + com.mechanical.worldgen.region.TownSites.WARD_MARGIN;
        for (double r = 0; r <= edge; r += edge / 4)
            for (int i = 0; i < 128; i++)
                if (line.inside(s.x() + r * Math.cos(Math.PI * i / 64), s.z() + r * Math.sin(Math.PI * i / 64))) return true;
        return false;
    }

    /**
     * The fixed roads inside the wall (docs/warded-wood-ruins-plan.md §2): from the spawn to Eldrin, Lindholt and Ashford, out
     * through three gates far apart, and no hub or hub road inside the wall. At the spawn all three set out from Highwatch's
     * arch and keep off the tower and its rubble.
     */
    private static void roads(GameTestHelper h) {
        RoadNetwork net = RoadNetwork.forTest(h.getLevel().getServer(), 12345);
        WardLine line = net.ward();
        RoadNetwork.Inner in = net.inner().orElseThrow();
        var an = in.anchors();
        h.assertTrue(an.eldrin() != null && an.lindholt() != null && an.ashford() != null, "every anchor found: " + an);
        net.minecraft.core.BlockPos s = an.spawn(), a = an.ashford();
        double ash = Math.hypot(a.getX() - s.getX(), a.getZ() - s.getZ());
        h.assertTrue(ash >= WardAnchors.ASHFORD_NEAR && ash <= WardAnchors.ASHFORD_FAR && line.distance(a.getX(), a.getZ()) < -WardAnchors.ASHFORD_R,
                "Ashford 600-1000 from spawn, inside the wall: " + a);
        for (net.minecraft.core.BlockPos o : new net.minecraft.core.BlockPos[] {an.eldrin(), an.lindholt()})
            h.assertTrue(o.distSqr(a) >= WardAnchors.ASHFORD_APART * WardAnchors.ASHFORD_APART, "Ashford 300 from " + o);
        var arch = in.entrance();
        double px = s.getX() + arch.getStepX() * RoadNetwork.SPAWN_PORT, pz = s.getZ() + arch.getStepZ() * RoadNetwork.SPAWN_PORT;
        for (net.minecraft.core.BlockPos t : new net.minecraft.core.BlockPos[] {an.eldrin(), an.lindholt(), an.ashford()}) {
            var road = in.roads().stream().filter(r -> Math.hypot(r.x()[0] - s.getX(), r.z()[0] - s.getZ()) < 16
                    && Math.hypot(r.x()[r.size() - 1] - t.getX(), r.z()[r.size() - 1] - t.getZ()) < (t == a ? AshfordTown.PORT_R + 12 : 60)).findFirst();
            h.assertTrue(road.isPresent(), "a road from the spawn reaches " + t);
            var r = road.get();
            h.assertTrue(r.main(), "a main road to " + t);
            h.assertTrue(Math.hypot(r.x()[0] - px, r.z()[0] - pz) < 3, "the road to " + t + " sets out from the arch (" + arch + "): " + r.x()[0] + "," + r.z()[0]);
            for (int j = 0; j < r.size(); j++) {
                double dx = r.x()[j] - s.getX(), dz = r.z()[j] - s.getZ();
                h.assertTrue(Math.hypot(dx, dz) > Highwatch.PLINTH + 1 && !Highwatch.onRubble(in.tower()[0], (int) in.tower()[2], dx, dz),
                        "the road to " + t + " keeps off the tower and its rubble at " + (int) dx + "," + (int) dz);
            }
        }
        List<WardGates.Gate> gates = WardGates.all(net, line);
        h.assertTrue(gates.size() == 3 && gates.stream().allMatch(WardGates.Gate::main), "three gatehouses and no other crossing: " + gates);
        for (int i = 0; i < 3; i++)
            h.assertTrue(Math.hypot(gates.get(i).x() - gates.get((i + 1) % 3).x(), gates.get(i).z() - gates.get((i + 1) % 3).z()) > 300, "gates far apart");
        for (int i = -2; i <= 1; i++)
            for (int j = -2; j <= 1; j++) {
                final int fi = i, fj = j;
                net.hub(i, j).ifPresent(p -> h.assertTrue(line.distance(p.x(), p.z()) > 0, "no hub inside the wall: " + fi + " " + fj));
                for (int w = 0; w < RoadNetwork.WAYS.length; w++)
                    for (var r : net.edge(i, j, w).roads())
                        for (int q = 0; q < r.size(); q += 4) h.assertTrue(!line.inside(r.x()[q], r.z()[q]), "a hub road inside the wall at " + r.x()[q] + " " + r.z()[q]);
            }
        h.succeed();
    }

    private WardTest() {}
}
