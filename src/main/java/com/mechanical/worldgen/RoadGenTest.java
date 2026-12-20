package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.Collections;
import java.util.List;
import java.util.Map;
import java.util.Random;
import java.util.Set;
import java.util.TreeMap;
import java.util.function.Consumer;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The road planner on made-up ground, and the real network of a fixed seed: the grade limit, the same roads whatever order
 * (and thread) asks for them, and main roads that start and end in a gate.
 */
@EventBusSubscriber(modid = MODID)
public final class RoadGenTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = Map.of("road_planner_ground", RoadGenTest::planner, "road_profile_grade",
            RoadGenTest::profileGrade, "road_network_seed", RoadGenTest::network, "road_bed_obstacles", RoadGenTest::bedObstacles,
            "road_lanes_into", RoadGenTest::lanesInto, "tribe_village_crowns", RoadGenTest::villageCrowns, "road_spawn_wardless", RoadGenTest::spawnWardless, "road_keep_clear",
            RoadGenTest::roadKeep, "road_source_joins", RoadGenTest::source);

    /**
     * Without The Old Ward (classic.mainquest=false) the World Spawn is planned from the seed into the network: a road leaves
     * its arch, joins a main road, and the main roads lead on, hub to hub, to a town.
     */
    private static void spawnWardless(GameTestHelper h) {
        RoadNetwork roads = RoadNetwork.forSeed(h.getLevel().getServer(), 4242, true);
        RoadNetwork.Spawn s = roads.spawn().orElseThrow();
        h.assertTrue(s.road().connected() && !s.road().roads().isEmpty(), "a road leaves the spawn at " + s.at());
        RoadNetwork.Road r = s.road().roads().getFirst();
        double start = Math.hypot(r.x()[0] - s.at().getX(), r.z()[0] - s.at().getZ());
        h.assertTrue(start <= RoadNetwork.SPAWN_PORT + 2, "the road starts at the arch, " + start + " from the middle");
        h.assertTrue(Math.floor(r.x()[0]) - s.at().getX() == s.entrance().getStepX() * RoadNetwork.SPAWN_PORT
                && Math.floor(r.z()[0]) - s.at().getZ() == s.entrance().getStepZ() * RoadNetwork.SPAWN_PORT, "the road leaves by the arch's side " + s.entrance());
        // the main road it joins, then hub to hub along connected main roads to a town
        double ex = r.x()[r.size() - 1], ez = r.z()[r.size() - 1];
        int ei = Math.floorDiv((int) ex, RoadNetwork.HUB), ej = Math.floorDiv((int) ez, RoadNetwork.HUB);
        java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>();
        for (int i = ei - 1; i <= ei + 1; i++)
            for (int j = ej - 1; j <= ej + 1; j++)
                for (int w = 0; w < RoadNetwork.WAYS.length; w++) {
                    RoadNetwork.Link l = roads.edge(i, j, w);
                    if (l.connected() && l.roads().stream().anyMatch(m -> java.util.stream.IntStream.range(0, m.size())
                            .anyMatch(k -> Math.hypot(m.x()[k] - ex, m.z()[k] - ez) < 2))) {
                        todo.add(new int[] {i, j});
                        todo.add(new int[] {i + RoadNetwork.WAYS[w][0], j + RoadNetwork.WAYS[w][1]});
                    }
                }
        h.assertTrue(!todo.isEmpty(), "the spawn road ends on a connected main road, at " + (int) ex + " " + (int) ez);
        Set<Long> seen = new java.util.HashSet<>();
        RoadNetwork.Place town = null;
        while (!todo.isEmpty() && town == null && seen.size() < 30) {
            int[] q = todo.poll();
            if (!seen.add(net.minecraft.world.level.ChunkPos.pack(q[0], q[1]))) continue;
            var hub = roads.hub(q[0], q[1]).orElse(null);
            if (hub != null && hub.kind() == RoadNetwork.Kind.TOWN) town = hub;
            for (int w = 0; w < RoadNetwork.WAYS.length; w++) {
                int[] o = RoadNetwork.WAYS[w];
                if (roads.edge(q[0], q[1], w).connected()) todo.add(new int[] {q[0] + o[0], q[1] + o[1]});
                if (roads.edge(q[0] - o[0], q[1] - o[1], w).connected()) todo.add(new int[] {q[0] - o[0], q[1] - o[1]});
            }
        }
        h.assertTrue(town != null, "the main roads from the spawn lead to a town (" + seen.size() + " hubs walked)");
        com.mechanical.Mechanical.LOGGER.info("road_spawn_wardless: seed 4242, spawn {} arch {}, road {} blocks to {} {}, town {} at {} {}", s.at(), s.entrance(),
                r.size(), (int) ex, (int) ez, town.name(), town.x(), town.z());
        h.succeed();
    }

    /**
     * A Tribe Village slice clears a tree crown (and its loose trunk top) hanging in from beside its chunk, within
     * Piece.REACH of it, so no crown is left floating when the trunk's own chunk is cleared; past the reach it is left.
     */
    private static void villageCrowns(GameTestHelper h) {
        var level = h.getLevel();
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) h.setBlock(new net.minecraft.core.BlockPos(x, 0, z), net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState());
        var centre = h.absolutePos(new net.minecraft.core.BlockPos(-10, 1, 8)); // the village lies mostly west of the area; only a small slice is drawn
        long seed = 12345;
        var plan = TribeVillageStructure.plan(seed, centre, com.mechanical.people.ClimateZone.TEMPERATE);
        List<net.minecraft.core.BlockPos> crown = new ArrayList<>();
        for (int x = 6; x <= 10; x++)
            for (int z = 6; z <= 10; z++)
                for (int y = 6; y <= 7; y++) crown.add(new net.minecraft.core.BlockPos(x, y, z));
        for (var p : crown) h.setBlock(p, net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState());
        h.setBlock(new net.minecraft.core.BlockPos(8, 5, 8), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState()); // its trunk's top, cut off below
        var far = new net.minecraft.core.BlockPos(14, 6, 8);
        h.setBlock(far, net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState());
        var piece = new TribeVillageStructure.Piece(seed, centre, com.mechanical.people.ClimateZone.TEMPERATE);
        BoundingBox box = BoundingBox.fromCorners(h.absolutePos(new net.minecraft.core.BlockPos(0, 1, 6)), h.absolutePos(new net.minecraft.core.BlockPos(3, 25, 9)));
        piece.postProcess(level, level.structureManager(), level.getChunkSource().getGenerator(), level.getRandom(), box,
                net.minecraft.world.level.ChunkPos.containing(box.getCenter()), centre);
        crown.add(new net.minecraft.core.BlockPos(8, 5, 8));
        for (var p : crown)
            if (!plan.containsKey(h.absolutePos(p))) h.assertTrue(level.getBlockState(h.absolutePos(p)).isAir(), "the crown still hangs at " + p + ": " + level.getBlockState(h.absolutePos(p)));
        h.assertTrue(level.getBlockState(h.absolutePos(far)).is(net.minecraft.world.level.block.Blocks.OAK_LEAVES), "a leaf past the reach was taken too");
        h.succeed();
    }

    /**
     * Nothing placed after the roads lies on them (RoadKeep): the one road question agrees, column by column, with the roads'
     * own widths for a plant's berth and a built feature's, surface features are asked and the ones that lay the road or work on
     * a whole chunk are not, and a structure whose piece stands on a road is turned down.
     */
    private static void roadKeep(GameTestHelper h) {
        RoadNetwork rn = RoadNetwork.forTest(h.getLevel().getServer(), 2);
        var hub = java.util.stream.Stream.of(new int[] {0, 0}, new int[] {2, 0}, new int[] {0, 2}, new int[] {-2, 0}, new int[] {0, -2}, new int[] {3, 3})
                .map(s -> rn.hub(s[0], s[1])).flatMap(java.util.Optional::stream).findFirst().orElseThrow();
        int cx = hub.x() + 320 >> 4 << 4, cz = hub.z() >> 4 << 4;
        List<RoadNetwork.Road> found = rn.near(new BoundingBox(cx - 96, -64, cz - 96, cx + 96, 320, cz + 96)).roads();
        h.assertTrue(!found.isEmpty(), "there are roads near " + cx + " " + cz);
        RoadNetwork.Road r = found.getFirst();
        int k = r.size() / 2;
        while (k < r.size() - 2 && r.onBridge()[k]) k++;
        int x0 = (int) Math.floor(r.x()[k]), z0 = (int) Math.floor(r.z()[k]);
        // every road round that spot (the road's middle may lie far from where it was found: other roads join it there)
        List<RoadNetwork.Road> roads = rn.near(new BoundingBox(x0 - 48, -64, z0 - 48, x0 + 48, 320, z0 + 48)).roads();
        h.assertTrue(Trails.onRoad(rn, x0, z0, RoadKeep.PLANT), "a road's own column is on the road: " + x0 + " " + z0);
        int on = 0, off = 0;
        for (double margin : new double[] {RoadKeep.PLANT, RoadKeep.BUILT})
            for (int x = x0 - 24; x <= x0 + 24; x++)
                for (int z = z0 - 24; z <= z0 + 24; z++) {
                    boolean bridge = false, want = false;
                    for (RoadNetwork.Road o : roads) {
                        for (var p : o.bridges()) bridge |= x >= p.bounds().minX() && x <= p.bounds().maxX() && z >= p.bounds().minZ() && z <= p.bounds().maxZ();
                        for (int i = 0; i < o.size(); i++)
                            want |= Math.hypot(x + 0.5 - o.x()[i], z + 0.5 - o.z()[i]) <= Trails.halfWidth(o, i) + margin;
                    }
                    if (bridge) continue;
                    h.assertTrue(Trails.onRoad(rn, x, z, margin) == want, "road question at " + x + " " + z + " margin " + margin + ": want " + want);
                    if (want) on++;
                    else off++;
                }
        h.assertTrue(on > 0 && off > 0, "the square holds road (" + on + ") and open ground (" + off + ")");
        // no cave or ravine is carved in the road's columns: only far under it (CarversRoadMixin)
        int[] below = Trails.carveBelow(rn, new net.minecraft.world.level.ChunkPos(x0 >> 4, z0 >> 4));
        h.assertTrue(below != null && below[(x0 & 15) * 16 + (z0 & 15)] <= Math.floorDiv(r.h()[k], 2) - 1 - Trails.CARVE_KEEP,
                "carving is kept from under the road at " + x0 + " " + z0);
        // which features are asked, and how far
        h.assertTrue(RoadKeep.margin(h.getLevel().registryAccess().lookupOrThrow(Registries.FEATURE).getValueOrThrow(net.minecraft.data.worldgen.features.TreeFeatures.OAK)) == RoadKeep.PLANT, "a vanilla tree keeps the plant berth");
        h.assertTrue(RoadKeep.margin(new BearDen()) == RoadKeep.BUILT, "a den keeps the wide berth");
        h.assertTrue(Double.isNaN(RoadKeep.margin(new Trails())), "the road feature is not asked");
        h.assertTrue(Double.isNaN(RoadKeep.margin(new SmoothGround())), "the ground smoothing is not asked");
        // a structure: a piece on the road is turned down, one clear of every road is not
        h.assertTrue(RoadKeep.anyOnRoad(rn, List.of(new BoundingBox(x0 - 3, 60, z0 - 3, x0 + 3, 70, z0 + 3))), "a piece on the road");
        int fx = x0, fz = z0;
        while (Trails.onRoad(rn, fx, fz, RoadKeep.STRUCTURE + 6)) fx += 24;
        h.assertTrue(!RoadKeep.anyOnRoad(rn, List.of(new BoundingBox(fx, 60, fz, fx + 2, 70, fz + 2))), "a piece in the open at " + fx + " " + fz);
        h.succeed();
    }

    /** A place that is no structure joins the network through RoadNetwork.SOURCES: a trail from a way in of it onto a road. */
    private static void source(GameTestHelper h) {
        var server = h.getLevel().getServer();
        RoadNetwork probe = RoadNetwork.forTest(server, 2);
        var hub = java.util.stream.Stream.of(new int[] {0, 0}, new int[] {2, 0}, new int[] {0, 2}, new int[] {-2, 0}, new int[] {0, -2}, new int[] {3, 3})
                .map(s -> probe.hub(s[0], s[1])).flatMap(java.util.Optional::stream).findFirst().orElseThrow();
        int cx = hub.x() + 320, cz = hub.z();
        RoadNetwork.Road main = probe.near(new BoundingBox(cx - 96, -64, cz - 96, cx + 96, 320, cz + 96)).roads().getFirst();
        int mx = (int) main.x()[main.size() / 2], mz = (int) main.z()[main.size() / 2];
        RoadNetwork.Source spots = (net, x0, z0, x1, z1) -> {
            List<RoadNetwork.Place> out = new ArrayList<>();
            for (int[] o : new int[][] {{150, 0}, {-150, 0}, {0, 150}, {0, -150}}) {
                int x = mx + o[0], z = mz + o[1];
                if (x >= x0 && x <= x1 && z >= z0 && z <= z1) out.add(net.spot(Trails.mix(x * 31L + z), "test_spot", x, z, 6));
            }
            return out;
        };
        RoadNetwork.SOURCES.add(spots);
        try {
            RoadNetwork rn = RoadNetwork.forSeed(server, 2);
            int joined = 0;
            for (RoadNetwork.Place p : rn.places(mx - 200, mz - 200, mx + 200, mz + 200, false)) {
                RoadNetwork.Link link = rn.spur(p);
                if (!p.name().equals("test_spot") || !link.connected()) continue;
                RoadNetwork.Road r = link.roads().getFirst();
                double ex = r.x()[r.size() - 1], ez = r.z()[r.size() - 1];
                h.assertTrue(rn.near(new BoundingBox((int) ex - 8, -64, (int) ez - 8, (int) ex + 8, 320, (int) ez + 8)).roads().stream().anyMatch(o -> o.id() != r.id()
                        && java.util.stream.IntStream.range(0, o.size()).anyMatch(k -> Math.hypot(o.x()[k] - ex, o.z()[k] - ez) < 3)),
                        "the trail from the spot at " + p.x() + " " + p.z() + " ends on another road, at " + (int) ex + " " + (int) ez);
                joined++;
            }
            h.assertTrue(joined > 0, "a place from a source gets a trail to the network");
        } finally {
            RoadNetwork.SOURCES.remove(spots);
        }
        h.succeed();
    }

    static {
        TESTS.forEach((name, test) -> TEST_FUNCTIONS.register(name, () -> test));
    }

    static void init(IEventBus bus) {
        TEST_FUNCTIONS.register(bus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "road_gen"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String name : TESTS.keySet()) {
            Identifier id = Identifier.fromNamespaceAndPath(MODID, name);
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), com.mechanical.TestArea.of(env, 40, true)));
        }
    }

    /** The steepest walked leg of a way over the given ground. */
    private static double steepest(RoadPlanner.Ground g, RoadPlanner.Way w) {
        double worst = 0;
        for (int i = 0; i + 1 < w.size(); i++)
            if (!w.bridge()[i])
                worst = Math.max(worst, Math.abs(g.at(w.x()[i + 1], w.z()[i + 1]) - g.at(w.x()[i], w.z()[i]))
                        / Math.hypot(w.x()[i + 1] - w.x()[i], w.z()[i + 1] - w.z()[i]));
        return worst;
    }

    private static long leg(RoadPlanner.Way w, int i) {
        return RoadPlanner.leg(Math.floorDiv(w.x()[i], 8), Math.floorDiv(w.z()[i], 8), Math.floorDiv(w.x()[i + 1], 8), Math.floorDiv(w.z()[i + 1], 8));
    }

    private static RoadPlanner.Way search(RoadPlanner.Ground g, boolean main) {
        return RoadPlanner.search(g, k -> false, new RoadPlanner.Area(-400, -400, 400, 400), -240, 0, 240, 0, null, main, Set.of());
    }

    private static void planner(GameTestHelper h) {
        // a ridge across the way, too steep to climb (1 up in 1), with a flat pass far to the south
        RoadPlanner.Ground ridge = (x, z) -> z >= 192 && z <= 240 ? 70 : 70 + Math.max(0, 64 - Math.abs(x));
        for (boolean main : new boolean[] {true, false}) {
            RoadPlanner.Way w = search(ridge, main);
            h.assertTrue(w.reached(), "the pass is found (main " + main + ")");
            h.assertTrue(steepest(ridge, w) <= RoadPlanner.GRADE + 1e-6, "no step steeper than 1 in 4, got " + steepest(ridge, w));
            h.assertTrue(Arrays.stream(w.z()).max().orElse(0) >= 180, "the way goes through the pass");
        }
        // the same ridge as a hill too wide to go round, 1 up in 5.5 along the way: climbed straight, within the grade
        RoadPlanner.Ground hill = (x, z) -> 70 + Math.max(0, 200 - Math.abs(x)) * 0.18F;
        h.assertTrue(steepest(hill, search(hill, false)) <= RoadPlanner.GRADE + 1e-6, "hill grade");
        // a river across: one straight bridge move, along an axis, with dry road before and after the water
        RoadPlanner.Ground river = (x, z) -> x > -20 && x < 20 ? 55 : 66;
        RoadPlanner.Way over = search(river, true);
        int bridges = 0;
        for (int i = 0; i + 1 < over.size(); i++) {
            if (!over.bridge()[i]) continue;
            bridges++;
            h.assertTrue(over.x()[i] == over.x()[i + 1] || over.z()[i] == over.z()[i + 1], "a bridge runs along x or z");
            h.assertTrue(Math.abs(over.x()[i]) >= 28 && Math.abs(over.x()[i + 1]) >= 28, "8 blocks of straight road at both ends");
        }
        h.assertTrue(over.reached() && bridges == 1, "the river is bridged once, got " + bridges);
        // a road going where another went walks in its lane, not beside it
        RoadPlanner.Ground flat = (x, z) -> 70;
        RoadPlanner.Way first = search(flat, true);
        Set<Long> lane = new java.util.HashSet<>();
        for (int i = 0; i + 1 < first.size(); i++) lane.add(leg(first, i));
        RoadPlanner.Way second = RoadPlanner.search(flat, k -> false, new RoadPlanner.Area(-400, -400, 400, 400), -240, 24, 240, 24, null, true, lane);
        int inLane = 0;
        for (int i = 0; i + 1 < second.size(); i++) if (lane.contains(leg(second, i))) inLane++;
        h.assertTrue(second.reached() && inLane * 10 >= second.size() * 7, "the second road shares the first one's lane: " + inLane + " of " + second.size() + " legs");
        // the sea: no way over, the search stops at the coast
        RoadPlanner.Way sea = search((x, z) -> x > 0 ? 40 : 66, true);
        h.assertTrue(!sea.reached() && sea.x()[sea.size() - 1] <= 0 && sea.x()[sea.size() - 1] >= -32, "stops at the coast");
        h.succeed();
    }

    private static void profileGrade(GameTestHelper h) {
        Random random = new Random(7);
        for (int run = 0; run < 200; run++) {
            float[] target = new float[300];
            float y = 70;
            for (int i = 0; i < target.length; i++) target[i] = y += random.nextInt(40) == 0 ? random.nextInt(21) - 10 : random.nextFloat() - 0.5F;
            int[] at = {0, 299};
            float[] pins = {target[0], target[0] + random.nextInt(60) - 30}; // 30 up or down over 300 is within reach
            int[] p = RoadPlanner.profile(target, at, pins);
            for (int i = 0; i + 4 < p.length; i++) // never steeper than 1 in 2
                h.assertTrue(Math.abs(p[i + 4] - p[i]) <= 4, "run " + run + ": " + (p[i + 4] - p[i]) + " half blocks over 4 at " + i);
            h.assertTrue(Math.abs(p[0] - pins[0] * 2) <= 1 && Math.abs(p[299] - pins[1] * 2) <= 1, "run " + run + ": ends meet their pins");
        }
        h.succeed();
    }

    /**
     * The placed blocks of a road laid over what used to stop it (the dev server check found each of these leaving whole
     * columns untouched): flowers and the mod's loose stones and fallen logs standing on the ground, and a hole 15 deep
     * (a cave mouth). Every column across the road ends up paved at the planned height with nothing in the way above it.
     */
    private static void bedObstacles(GameTestHelper h) {
        var level = h.getLevel();
        int x0 = 6400, z0 = 6400, ground = 65;
        for (int cx = 400; cx <= 401; cx++) level.getChunk(cx, 400);
        var rock = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        for (int x = x0 - 2; x < x0 + 28; x++)
            for (int z = z0 - 4; z < z0 + 20; z++) {
                for (int y = ground - 20; y < ground; y++) level.setBlock(new net.minecraft.core.BlockPos(x, y, z), rock, 2);
                level.setBlock(new net.minecraft.core.BlockPos(x, ground, z), grass, 2);
                for (int y = ground + 1; y < ground + 8; y++) level.setBlock(new net.minecraft.core.BlockPos(x, y, z), air, 2);
                boolean pit = x >= x0 + 10 && x <= x0 + 13;
                if (pit) for (int y = ground - 15; y <= ground; y++) level.setBlock(new net.minecraft.core.BlockPos(x, y, z), air, 2);
                // its floor a dripstone cave's, no ground the road may shape: the edges must be filled all the same
                if (pit) level.setBlock(new net.minecraft.core.BlockPos(x, ground - 16, z), net.minecraft.world.level.block.Blocks.DRIPSTONE_BLOCK.defaultBlockState(), 2);
                // a cave under a one-block crust of turf, as near-surface noise caves leave
                if (x >= x0 + 16 && x <= x0 + 20) for (int y = ground - 8; y < ground; y++) level.setBlock(new net.minecraft.core.BlockPos(x, y, z), air, 2);
                else if ((x + 2 * z) % 3 == 0) level.setBlock(new net.minecraft.core.BlockPos(x, ground + 1, z), net.minecraft.world.level.block.Blocks.POPPY.defaultBlockState(), 2);
                var loose = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getOptional(Identifier.fromNamespaceAndPath(MODID, "loose_stone"));
                if (loose.isPresent() && !pit && (x + z) % 5 == 0) level.setBlock(new net.minecraft.core.BlockPos(x, ground + 1, z), loose.get().defaultBlockState(), 2);
            }
        int n = 24;
        double[] x = new double[n], z = new double[n];
        int[] height = new int[n];
        float[] want = new float[n];
        boolean[] bridge = new boolean[n];
        for (int k = 0; k < n; k++) {
            x[k] = x0 + k + 0.5;
            z[k] = z0 + 8.5;
            height[k] = 2 * (ground + 1);
            want[k] = ground + 1;
        }
        var road = new RoadNetwork.Road(7, true, x, z, height, want, bridge, List.of(), null, null, null, Set.of(),
                new BoundingBox(x0 - 9, -64, z0 - 1, x0 + n + 9, 320, z0 + 18));
        for (int cx = 400; cx <= 401; cx++)
            Trails.draw(level, new BoundingBox(cx * 16, level.getMinY(), 6400, cx * 16 + 15, level.getMaxY(), 6415), List.of(road), List.of(), List.of());
        for (int k = 1; k < n - 1; k++)
            for (int dz = -1; dz <= 1; dz++) {
                var floor = new net.minecraft.core.BlockPos(x0 + k, ground, z0 + 8 + dz);
                String where = (x0 + k) + " " + (z0 + 8 + dz);
                h.assertTrue(level.getBlockState(floor).getCollisionShape(level, floor).max(net.minecraft.core.Direction.Axis.Y) >= 1.0, "paved at " + where + ": "
                        + level.getBlockState(floor));
                h.assertTrue(level.getBlockState(floor).getBlock() != net.minecraft.world.level.block.Blocks.GRASS_BLOCK, "not left as grass at " + where);
                for (int y = ground + 1; y <= ground + 2; y++) {
                    var above = new net.minecraft.core.BlockPos(floor.getX(), y, floor.getZ());
                    h.assertTrue(level.getBlockState(above).getCollisionShape(level, above).isEmpty() && level.getBlockState(above).getFluidState().isEmpty()
                            && !level.getBlockState(above).is(net.minecraft.world.level.block.Blocks.POPPY), "clear above " + where + " at y " + y + ": " + level.getBlockState(above));
                }
            }
        // the road and three columns either side of it stand on solid ground: no crust over the cave, no slot into it
        for (int cx = x0 + 16; cx <= x0 + 20; cx++)
            for (int dz = -5; dz <= 5; dz++)
                for (int y = ground - 8; y < ground; y++) {
                    var p = new net.minecraft.core.BlockPos(cx, y, z0 + 8 + dz);
                    h.assertTrue(!level.getBlockState(p).isAir(), "hollow under the road or its edge at " + p.toShortString());
                }
        // a tree grown over the road afterwards (as from a chunk generated later): felled whole, its crown too, and a bush comes off
        var on = new net.minecraft.core.BlockPos(x0 + 5, ground + 1, z0 + 8);
        for (int y = 0; y < 6; y++) level.setBlock(on.above(y), net.minecraft.world.level.block.Blocks.OAK_LOG.defaultBlockState(), 2);
        for (int y = 3; y <= 6; y++)
            for (var d : net.minecraft.core.Direction.Plane.HORIZONTAL)
                level.setBlock(on.above(y).relative(d), net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState()
                        .setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 1), 2);
        level.setBlock(on.above(6), net.minecraft.world.level.block.Blocks.OAK_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.DISTANCE, 1), 2);
        level.setBlock(on.south(), net.minecraft.world.level.block.Blocks.SWEET_BERRY_BUSH.defaultBlockState(), 2);
        Trails.clearOver(level, new net.minecraft.world.level.ChunkPos(on.getX() >> 4, on.getZ() >> 4));
        for (int y = 0; y <= 6; y++) h.assertTrue(level.getBlockState(on.above(y)).isAir(), "cleared over the road at y+" + y + ": " + level.getBlockState(on.above(y)));
        for (int y = 3; y <= 6; y++) h.assertTrue(level.getBlockState(on.above(y).east()).isAir(), "no leaf of the felled tree left at y+" + y);
        h.assertTrue(level.getBlockState(on.south()).isAir(), "bush cleared off the road");
        // the bed is marked so snow keeps off it (Mechanical.ROAD_BED); the land beside it is not
        h.assertTrue(com.mechanical.Mechanical.roadBed(level, new net.minecraft.core.BlockPos(x0 + 5, ground + 1, z0 + 8)), "road bed marked for no snow");
        h.assertTrue(!com.mechanical.Mechanical.roadBed(level, new net.minecraft.core.BlockPos(x0 + 5, ground + 1, z0 + 15)), "land beside not marked");
        // beside the road over the open pit: a stone wall at the edge holds it up (no slot), and no pillar of earth beyond it
        for (int cx = x0 + 10; cx <= x0 + 13; cx++) {
            for (int dz : new int[] {-3, 3})
                for (int y = ground - 12; y <= ground; y++) {
                    var p = new net.minecraft.core.BlockPos(cx, y, z0 + 8 + dz);
                    h.assertTrue(!level.getBlockState(p).isAir(), "slot beside the road over the pit at " + p.toShortString());
                }
            for (int dz : new int[] {-5, 5}) {
                var p = new net.minecraft.core.BlockPos(cx, ground - 8, z0 + 8 + dz);
                h.assertTrue(level.getBlockState(p).isAir(), "earth pillar beside the wall at " + p.toShortString());
            }
        }
        h.succeed();
    }

    private static String describe(RoadNetwork.Road r) {
        return r.id() + " " + r.size() + " " + Arrays.hashCode(r.x()) + " " + Arrays.hashCode(r.z()) + " " + Arrays.hashCode(r.h()) + " "
                + r.bridges().stream().map(b -> b.x0() + "," + b.z0() + "," + b.length() + "," + b.type()).toList();
    }

    private static void network(GameTestHelper h) {
        var server = h.getLevel().getServer();
        RoadNetwork a = RoadNetwork.forSeed(server, 2), b = RoadNetwork.forSeed(server, 2);
        // a hub outside The Old Ward (none stands inside it)
        var hub = java.util.stream.Stream.of(new int[] {0, 0}, new int[] {2, 0}, new int[] {0, 2}, new int[] {-2, 0}, new int[] {0, -2}, new int[] {3, 3})
                .map(s -> a.hub(s[0], s[1])).flatMap(java.util.Optional::stream).findFirst().orElseThrow();
        List<BoundingBox> chunks = new ArrayList<>();
        for (int[] o : new int[][] {{0, 0}, {320, 0}, {0, 320}, {-640, -160}}) {
            int cx = (hub.x() + o[0]) >> 4 << 4, cz = (hub.z() + o[1]) >> 4 << 4;
            chunks.add(new BoundingBox(cx, -64, cz, cx + 15, 320, cz + 15));
        }
        Map<Integer, List<String>> first = new TreeMap<>();
        Map<Long, RoadNetwork.Road> seen = new TreeMap<>();
        for (int i = 0; i < chunks.size(); i++) {
            var roads = a.near(chunks.get(i)).roads();
            roads.forEach(r -> seen.put(r.id(), r));
            first.put(i, roads.stream().map(RoadGenTest::describe).toList());
        }
        // a second network, asked backwards and from several threads at once
        List<Integer> order = new ArrayList<>(first.keySet());
        Collections.reverse(order);
        Map<Integer, List<String>> second = new java.util.concurrent.ConcurrentSkipListMap<>();
        order.parallelStream().forEach(i -> second.put(i, b.near(chunks.get(i)).roads().stream().map(RoadGenTest::describe).toList()));
        for (int i : first.keySet()) h.assertTrue(first.get(i).equals(second.get(i)), "chunk " + i + " differs: " + first.get(i) + " / " + second.get(i));
        h.assertTrue(!seen.isEmpty(), "there are roads round the hub");
        for (RoadNetwork.Road r : seen.values())
            for (int k = 0; k + 4 < r.size(); k++) {
                boolean bridge = false;
                for (int j = k; j <= k + 4; j++) bridge |= r.onBridge()[j];
                if (!bridge) // 1 in 4, steepening to 1 in 2 on the short ramps by gates, decks and junctions (profileGrade checks where)
                    h.assertTrue(Math.abs(r.h()[k + 4] - r.h()[k]) <= 4, "road " + r.id() + " too steep at " + (int) r.x()[k] + " " + (int) r.z()[k] + ": "
                            + (r.h()[k + 4] - r.h()[k]) + " half blocks over 4");
            }
        for (RoadNetwork.Road r : seen.values()) {
            for (int k = 0; k < r.size(); k++)
                h.assertTrue(r.h()[k] >= 2 * h.getLevel().getSeaLevel() || !r.wet()[k], "road " + r.id() + " under water at " + (int) r.x()[k] + " " + (int) r.z()[k]
                        + ": y " + r.h()[k] / 2.0);
            // one height a column: two samples in one column at two heights laid whole-block steps on the walked line
            for (int k = 1; k < r.size(); k++)
                if (!r.onBridge()[k] && !r.onBridge()[k - 1] && Math.floor(r.x()[k]) == Math.floor(r.x()[k - 1]) && Math.floor(r.z()[k]) == Math.floor(r.z()[k - 1]))
                    h.assertTrue(r.h()[k] == r.h()[k - 1], "road " + r.id() + " has two heights in the column at " + (int) r.x()[k] + " " + (int) r.z()[k]);
        }
        // off its bridges no road lies below a river's water: it would cut a dry trench through it
        var rivers = com.mechanical.worldgen.region.RegionEngine.of(com.mechanical.worldgen.region.RegionCheck.engineSeed(2));
        int[] w = new int[2];
        int bridged = 0, causeway = 0;
        for (RoadNetwork.Road r : seen.values())
            for (int k = 0; k < r.size(); k++) {
                int x = (int) Math.floor(r.x()[k]), z = (int) Math.floor(r.z()[k]);
                if (!rivers.water(x, z, w)) continue;
                if (r.onBridge()[k]) bridged++;
                else {
                    causeway++;
                    h.assertTrue(Math.floorDiv(r.h()[k], 2) - 1 >= w[0], "road " + r.id() + " cuts the river at " + x + " " + z + ": deck "
                            + (Math.floorDiv(r.h()[k], 2) - 1) + ", water " + w[0]);
                }
            }
        com.mechanical.Mechanical.LOGGER.info("road test: river samples {} on bridges, {} unbridged", bridged, causeway);
        // a main link starts in a gate of one hub and ends in a gate of the other, at the gate's height
        int linked = 0;
        for (int way = 0; way < 2; way++) {
            RoadNetwork.Link link = a.edge(0, 0, way);
            if (!link.connected()) continue;
            linked++;
            RoadNetwork.Road r = link.roads().getFirst();
            var from = link.from();
            var to = link.to();
            h.assertTrue(hub.ports().contains(from), "starts at the hub");
            h.assertTrue(Math.floor(r.x()[0]) == from.x() && Math.floor(r.z()[0]) == from.z() && r.h()[0] == from.y() * 2, "starts in its gate " + from + " but road " + r.x()[0] + " " + r.z()[0] + " h " + r.h()[0] + " pins h1 " + r.h()[4]);
            h.assertTrue(Math.floor(r.x()[r.size() - 1]) == to.x() && Math.floor(r.z()[r.size() - 1]) == to.z() && r.h()[r.size() - 1] == to.y() * 2,
                    "ends in the other gate");
        }
        h.assertTrue(linked > 0, "hub 0,0 of seed 2 has a main road east or south");
        // trails reach other structures too, each starting at one of its ways in; the tag decides which
        var tag = net.minecraft.tags.TagKey.create(Registries.STRUCTURE, Identifier.fromNamespaceAndPath(MODID, "trail_connected"));
        var structures = server.registryAccess().lookupOrThrow(Registries.STRUCTURE);
        for (String id : new String[] {"mechanical:ancient_oak", "mechanical:tribe_village", "mechanical:medieval_town", "minecraft:pillager_outpost",
                "minecraft:desert_pyramid", "minecraft:jungle_pyramid", "minecraft:swamp_hut", "minecraft:igloo", "minecraft:mansion",
                "minecraft:abandoned_camp_forest"})
            h.assertTrue(structures.getOrThrow(ResourceKey.create(Registries.STRUCTURE, Identifier.parse(id))).is(tag), id + " is road connected");
        h.assertTrue(!structures.getOrThrow(ResourceKey.create(Registries.STRUCTURE, Identifier.parse("mechanical:elkwight_ruin"))).is(tag),
                "no road gives away the Elkwight ruin");
        Set<String> reached = new java.util.TreeSet<>();
        for (RoadNetwork.Place p : a.places(hub.x() - 1200, hub.z() - 1200, hub.x() + 1200, hub.z() + 1200, false)) {
            RoadNetwork.Link link = a.spur(p);
            if (!link.connected()) continue;
            RoadNetwork.Road r = link.roads().getFirst();
            h.assertTrue(p.ports().stream().anyMatch(q -> Math.floor(r.x()[0]) == q.x() && Math.floor(r.z()[0]) == q.z()),
                    "the trail to " + p.name() + " starts at its way in");
            reached.add(p.name());
        }
        h.assertTrue(reached.size() >= 2, "trails reach several kinds of structure round the hub: " + reached);
        h.succeed();
    }

    /**
     * Roads go on into the places they lead to (Port.lane): Lindholt's road to the fire place's edge, a trail on into some
     * other structure; and the lane is trodden over open ground only: a well, a field and a fence standing in its line keep
     * their columns.
     */
    private static void lanesInto(GameTestHelper h) {
        var server = h.getLevel().getServer();
        RoadNetwork ward = RoadNetwork.forTest(server, 12345);
        var in = ward.inner().orElseThrow();
        var lh = in.anchors().lindholt();
        h.assertTrue(lh != null, "seed 12345 has Lindholt");
        h.assertTrue(in.lanes().stream().anyMatch(p -> Math.hypot(p.x() - lh.getX(), p.z() - lh.getZ()) > 30
                && Math.hypot(p.ix() - lh.getX(), p.iz() - lh.getZ()) <= RoadNetwork.LINDHOLT_HEART + 1.5), "a road goes on into Lindholt to its fire: " + in.lanes());
        RoadNetwork a = RoadNetwork.forSeed(server, 2);
        var hub = java.util.stream.Stream.of(new int[] {0, 0}, new int[] {2, 0}, new int[] {0, 2}, new int[] {-2, 0}, new int[] {0, -2}, new int[] {3, 3})
                .map(s -> a.hub(s[0], s[1])).flatMap(java.util.Optional::stream).findFirst().orElseThrow();
        Set<String> into = new java.util.TreeSet<>();
        for (RoadNetwork.Place p : a.places(hub.x() - 1200, hub.z() - 1200, hub.x() + 1200, hub.z() + 1200, false)) {
            var from = a.spur(p).from();
            if (from == null || !from.lane()) continue;
            int[] path = a.lanePath(from);
            int ex = path[path.length - 2], ez = path[path.length - 1];
            boolean inside = p.wall() != null ? ex >= p.wall()[0] - 2 && ex <= p.wall()[2] + 2 && ez >= p.wall()[1] - 2 && ez <= p.wall()[3] + 2
                    : Math.hypot(ex - p.x(), ez - p.z()) <= p.radius() + 2;
            for (int k = 2; k < path.length; k += 2)
                h.assertTrue(Math.abs(path[k] - path[k - 2]) <= 1 && Math.abs(path[k + 1] - path[k - 1]) <= 1, "the lane into " + p.name() + " is unbroken");
            h.assertTrue(inside, "the lane into " + p.name() + " ends inside it: " + ex + "," + ez + " " + from);
            into.add(p.name());
        }
        h.assertTrue(!into.isEmpty(), "trails go on into other places round the hub too");
        com.mechanical.Mechanical.LOGGER.info("road lanes test: trails go on into {}", into);

        // three fields: grass with a wall, a well, a field and a fence in the lane's straight line; snow; stone and gravel
        var level = h.getLevel();
        int x0 = 7200, ground = 65;
        var grass = net.minecraft.world.level.block.Blocks.GRASS_BLOCK.defaultBlockState();
        var snowy = grass.setValue(net.minecraft.world.level.block.SnowyBlock.SNOWY, true);
        var stone = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        var gravel = net.minecraft.world.level.block.Blocks.GRAVEL.defaultBlockState();
        var air = net.minecraft.world.level.block.Blocks.AIR.defaultBlockState();
        var cobble = net.minecraft.world.level.block.Blocks.COBBLESTONE.defaultBlockState();
        for (int f = 0; f < 3; f++) {
            int z0 = 6400 + f * 32;
            for (int cx = 450; cx <= 451; cx++) level.getChunk(cx, z0 >> 4);
            for (int x = x0 - 2; x < x0 + 30; x++)
                for (int z = z0; z < z0 + 16; z++) {
                    var top = f == 0 ? grass : f == 1 ? snowy : x % 4 == 0 && z % 4 == 0 ? gravel : stone; // lone stones of gravel, never joined
                    for (int y = ground - 3; y < ground; y++) level.setBlock(new net.minecraft.core.BlockPos(x, y, z), f == 2 ? stone : net.minecraft.world.level.block.Blocks.DIRT.defaultBlockState(), 2);
                    level.setBlock(new net.minecraft.core.BlockPos(x, ground, z), top, 2);
                    for (int y = ground + 1; y < ground + 8; y++) level.setBlock(new net.minecraft.core.BlockPos(x, y, z), air, 2);
                    if (f == 1) level.setBlock(new net.minecraft.core.BlockPos(x, ground + 1, z), net.minecraft.world.level.block.Blocks.SNOW.defaultBlockState(), 2);
                }
        }
        int z0 = 6400;
        // a house wall across the way, open only at its north end
        for (int z = z0 + 3; z < z0 + 16; z++) for (int y = 1; y <= 3; y++) level.setBlock(new net.minecraft.core.BlockPos(x0 + 12, ground + y, z), cobble, 2);
        var well = new net.minecraft.core.BlockPos(x0 + 6, ground, z0 + 8);
        var field = new net.minecraft.core.BlockPos(x0 + 18, ground, z0 + 8);
        var fence = new net.minecraft.core.BlockPos(x0 + 22, ground, z0 + 8);
        level.setBlock(well, cobble, 2);
        level.setBlock(field, net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState(), 2);
        level.setBlock(fence.above(), net.minecraft.world.level.block.Blocks.OAK_FENCE.defaultBlockState(), 2);
        for (int f = 0; f < 3; f++) {
            int zf = 6400 + f * 32, zl = zf + 8;
            var port = new RoadNetwork.Port(x0, zl, -1, 0, ground + 1, x0 + 26, zl);
            for (int cx = 450; cx <= 451; cx++) Trails.lane(level, new BoundingBox(cx * 16, level.getMinY(), zf, cx * 16 + 15, level.getMaxY(), zf + 15), port);
            // the trodden columns, joined 8 ways from the way in, reach the inner end
            Set<Long> seen = new java.util.HashSet<>();
            java.util.ArrayDeque<int[]> todo = new java.util.ArrayDeque<>();
            todo.add(new int[] {x0, zl});
            boolean reached = false, look = false;
            while (!todo.isEmpty()) {
                int[] c = todo.poll();
                if (c[0] < x0 - 2 || c[0] >= x0 + 30 || c[1] < zf || c[1] >= zf + 16 || !seen.add(net.minecraft.core.BlockPos.asLong(c[0], 0, c[1]))) continue;
                var st = level.getBlockState(new net.minecraft.core.BlockPos(c[0], ground, c[1]));
                if (!Trails.trodden(st)) continue;
                reached |= Math.abs(c[0] - (x0 + 26)) <= 1 && Math.abs(c[1] - zl) <= 1;
                look |= f != 1 || st.is(com.mechanical.EarthBlocks.PACKED_SNOW) || st.is(com.mechanical.EarthBlocks.TRODDEN_MUD);
                h.assertTrue(f != 1 || !level.getBlockState(new net.minecraft.core.BlockPos(c[0], ground + 1, c[1])).is(net.minecraft.world.level.block.Blocks.SNOW),
                        "no snow left lying on the lane");
                for (int ox = -1; ox <= 1; ox++) for (int oz = -1; oz <= 1; oz++) todo.add(new int[] {c[0] + ox, c[1] + oz});
            }
            h.assertTrue(reached, "field " + f + ": the lane runs unbroken from its way in to its inner end");
            h.assertTrue(look, "the lane in snow is trodden snow and mud like a road in snow");
        }
        h.assertTrue(level.getBlockState(well).is(net.minecraft.world.level.block.Blocks.COBBLESTONE), "the well stays");
        h.assertTrue(level.getBlockState(field).is(net.minecraft.world.level.block.Blocks.FARMLAND), "the field stays");
        h.assertTrue(level.getBlockState(fence).is(net.minecraft.world.level.block.Blocks.GRASS_BLOCK)
                && level.getBlockState(fence.above()).is(net.minecraft.world.level.block.Blocks.OAK_FENCE), "the fence and its ground stay");
        for (int z = z0 + 3; z < z0 + 16; z++)
            h.assertTrue(level.getBlockState(new net.minecraft.core.BlockPos(x0 + 12, ground + 1, z)).is(net.minecraft.world.level.block.Blocks.COBBLESTONE), "the wall stays");
        h.succeed();
    }
}
