package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.Mechanical;
import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.maps.MapItemSavedData;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * ward_barracks, ward_keepers_lodge, wardens_graveyard: each ruin built on real ground far from the other tests, its key
 * parts there and nothing of it hanging in the air. ward_ruins_plan: seed 12345's sites (2-4 barracks, 1-2 lodges, one
 * graveyard) lie inside the wall, off the roads and clear of Highwatch, Eldrin, Lindholt and Ashford; the keepers' map is
 * painted with the wall.
 */
@EventBusSubscriber(modid = MODID)
public final class WardRuinsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("ward_barracks", () -> h -> built(h, WardRuins.Kind.BARRACKS, 41000));
        TEST_FUNCTIONS.register("ward_keepers_lodge", () -> h -> built(h, WardRuins.Kind.LODGE, 41300));
        TEST_FUNCTIONS.register("wardens_graveyard", () -> h -> built(h, WardRuins.Kind.GRAVEYARD, 41600));
        TEST_FUNCTIONS.register("ward_ruins_plan", () -> WardRuinsTest::plan);
        TEST_FUNCTIONS.register("ward_sites_apart", () -> WardRuinsTest::apart);
        TEST_FUNCTIONS.register("ward_graveyard_slope", () -> WardRuinsTest::graveyardSlope);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ward_ruins"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String id : List.of("ward_barracks", "ward_keepers_lodge", "wardens_graveyard", "ward_ruins_plan", "ward_sites_apart", "ward_graveyard_slope")) {
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, id));
            event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 2400, true)));
        }
    }

    private static void built(GameTestHelper h, WardRuins.Kind kind, int x) {
        ServerLevel level = h.getLevel();
        int z = 41000;
        WardRuinsBuild.Built b = WardRuinsBuild.build(level, new WardRuins.Site(kind, x, z, Direction.NORTH, 12345L + x));
        int y0 = b.centre().getY(), R = kind.r + 2;
        int beds = 0, racks = 0, tables = 0, cairns = 0, helms = 0, ash = 0, chests = 0, floating = 0, top = 0;
        String where = "";
        for (int dx = -R; dx <= R; dx++)
            for (int dz = -R; dz <= R; dz++)
                for (int y = y0 - 1; y <= y0 + 14; y++) {
                    BlockPos p = new BlockPos(x + dx, y, z + dz);
                    BlockState s = level.getBlockState(p);
                    if (s.isAir()) continue;
                    if (s.is(WardRuins.BED_FRAME.get())) beds++;
                    if (s.is(WardRuins.WEAPON_RACK.get())) racks++;
                    if (s.is(WardRuins.MAP_TABLE.get())) tables++;
                    if (s.is(WardRuins.CAIRN.get())) cairns++;
                    if (s.is(WardRuins.HELM.get())) helms++;
                    if (s.is(Ashford.ASH_LAYER.get()) || s.is(ScorchedBarrens.WOOD_ASH.get())) ash++;
                    if (s.is(Ashford.ASHFORD_CHEST.get())) chests++;
                    if (y >= y0 && !s.is(BlockTags.LEAVES) && !s.is(BlockTags.LOGS) && s.isSolid()) {
                        top = Math.max(top, y - y0);
                        if (!hangs(level, p)) continue;
                        floating++;
                        where = p.toShortString();
                    }
                }
        Mechanical.LOGGER.info("{} at {}: beds {}, racks {}, tables {}, cairns {}, helms {}, ash {}, chests {}, highest {}", kind.id, b.centre(),
                beds, racks, tables, cairns, helms, ash, chests, top);
        h.assertTrue(floating == 0, kind.id + ": " + floating + " blocks hang in the air, e.g. at " + where);
        h.assertTrue(chests == b.chests().size() && chests >= (kind == WardRuins.Kind.GRAVEYARD ? 0 : 1), kind.id + ": its personal chest stands: " + chests);
        switch (kind) {
            case BARRACKS -> {
                h.assertTrue(beds >= 4, "cots in the bunkhouse: " + beds);
                h.assertTrue(racks == 1, "the weapon rack: " + racks);
                h.assertTrue(ash >= 3, "the hearth is full of ash: " + ash);
            }
            case LODGE -> {
                h.assertTrue(tables == 1, "the map table: " + tables);
                h.assertTrue(top >= 8, "the gable stands high: " + top);
                h.assertTrue(beds >= 2 && racks == 1 && ash >= 2, "the keeper's cot, rack and hearth: " + beds + " " + racks + " " + ash);
            }
            case GRAVEYARD -> {
                h.assertTrue(cairns >= 30, "rows of cairns: " + cairns);
                h.assertTrue(helms >= 10, "rusted helms on them: " + helms);
            }
        }
        int[] bare = AshfordTest.bareEarth(level, x - R, z - R, x + R, z + R);
        Mechanical.LOGGER.info("{}: {} bare dirt faces, {} pits", kind.id, bare[0], bare[1]);
        h.assertTrue(bare[0] <= 12, kind.id + ": no bare dirt banks round it: " + bare[0]);
        h.succeed();
    }

    /**
     * The graveyard levelled on a slope (1 in 2 one way, 1 in 10 the other): its floor is eased back into the land with no
     * bare dirt bank at the rim of its margin and no pit, the margin's steps eased with Grass Stairs and Slabs.
     */
    private static void graveyardSlope(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int x = 41900, z = 41000, r = WardRuins.Kind.GRAVEYARD.r + 12;
        int y0 = slope(level, x, z, r + 12, 0.5, 0.1);
        WardRuinsBuild.Built b = WardRuinsBuild.build(level, new WardRuins.Site(WardRuins.Kind.GRAVEYARD, x, z, Direction.NORTH, 12345L));
        int[] bare = AshfordTest.bareEarth(level, x - r, z - r, x + r, z + r);
        int eased = 0;
        for (BlockPos p : BlockPos.betweenClosed(x - r, y0 - 14, z - r, x + r, y0 + 14, z + r))
            if (level.getBlockState(p).is(com.mechanical.EarthBlocks.GRASS_STAIRS.get()) || level.getBlockState(p).is(com.mechanical.EarthBlocks.GRASS_SLAB.get())) eased++;
        Mechanical.LOGGER.info("ward_graveyard_slope at {}: {} bare dirt faces, {} pits, {} grass stairs and slabs", b.centre(), bare[0], bare[1], eased);
        StringBuilder at = new StringBuilder();
        for (int dx = -r; dx <= r && bare[0] > 0; dx++)
            for (int dz = -r; dz <= r; dz++) {
                int y = Waystones.ground(level, x + dx, z + dz).getY();
                for (int yy = y - 6; yy < y; yy++)
                    if (level.getBlockState(new BlockPos(x + dx, yy, z + dz)).is(net.minecraft.world.level.block.Blocks.DIRT))
                        for (Direction dn : Direction.Plane.HORIZONTAL)
                            if (level.getBlockState(new BlockPos(x + dx, yy, z + dz).relative(dn)).isAir()) at.append(' ').append(dx).append(',').append(yy - y0).append(',').append(dz).append(dn.getName().charAt(0));
            }
        h.assertTrue(bare[0] == 0, "bare dirt faces round the graveyard on a slope: " + bare[0] + " at" + at);
        h.assertTrue(bare[1] == 0, "pits round the graveyard on a slope: " + bare[1]);
        h.assertTrue(eased > 10, "the margin's steps eased: " + eased);
        h.succeed();
    }

    /**
     * A smooth ramp of grass over three of dirt over stone within r of x, z, rising {@code rx} a block east and {@code rz}
     * south, open sky over it; returns its height at x, z (the first free block).
     */
    static int slope(ServerLevel level, int x, int z, int r, double rx, double rz) {
        WardLandRuins.load(level, x, z, r);
        int y0 = 100; // over any test world's own ground (the game test world is flat)
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                int top = y0 - 1 + (int) Math.floor(dx * rx + dz * rz);
                for (int y = y0 - 40; y <= y0 + 60; y++) {
                    var s = y > top ? net.minecraft.world.level.block.Blocks.AIR : y == top ? net.minecraft.world.level.block.Blocks.GRASS_BLOCK
                            : y >= top - 3 ? net.minecraft.world.level.block.Blocks.DIRT : net.minecraft.world.level.block.Blocks.STONE;
                    level.setBlock(new BlockPos(x + dx, y, z + dz), s.defaultBlockState(), 2 | 16);
                }
            }
        return y0;
    }

    /** Nothing under it and nothing beside it to lean on. */
    private static boolean hangs(ServerLevel level, BlockPos p) {
        if (!level.getBlockState(p.below()).isAir()) return false;
        for (Direction d : Direction.Plane.HORIZONTAL) if (!level.getBlockState(p.relative(d)).isAir()) return false;
        return true;
    }

    private static void plan(GameTestHelper h) {
        RoadNetwork net = RoadNetwork.forSeed(h.getLevel().getServer(), 12345);
        WardLine line = WardLine.of(net);
        WardAnchors.Anchors an = net.anchors().orElseThrow();
        List<WardRuins.Site> sites = WardRuins.plan(net);
        Mechanical.LOGGER.info("ward_ruins_plan (seed 12345): {}", sites);
        long barracks = sites.stream().filter(s -> s.kind() == WardRuins.Kind.BARRACKS).count(),
                lodges = sites.stream().filter(s -> s.kind() == WardRuins.Kind.LODGE).count(),
                graves = sites.stream().filter(s -> s.kind() == WardRuins.Kind.GRAVEYARD).count();
        h.assertTrue(barracks >= 2 && barracks <= 4, "2-4 barracks: " + barracks);
        h.assertTrue(lodges >= 1 && lodges <= 2, "1-2 lodges: " + lodges);
        h.assertTrue(graves == 1, "one graveyard: " + graves);
        for (WardRuins.Site s : sites) {
            int r = s.kind().r;
            h.assertTrue(line.distance(s.x(), s.z()) < -r, s + " inside the wall");
            h.assertTrue(Math.hypot(s.x() - an.spawn().getX(), s.z() - an.spawn().getZ()) > WardRuins.OFF_SPAWN, s + " off Highwatch");
            if (an.ashford() != null) h.assertTrue(Math.hypot(s.x() - an.ashford().getX(), s.z() - an.ashford().getZ()) > AshfordTown.PORT_R + r, s + " off Ashford");
            if (an.lindholt() != null) h.assertTrue(Math.hypot(s.x() - an.lindholt().getX(), s.z() - an.lindholt().getZ()) > WardRuins.OFF_LINDHOLT, s + " off Lindholt");
            if (an.eldrin() != null) h.assertTrue(Math.hypot(s.x() - an.eldrin().getX(), s.z() - an.eldrin().getZ()) > WardRuins.OFF_ELDRIN, s + " off Eldrin");
            Trails.Cover road = Trails.cover(net, new BoundingBox(s.x() - r, -64, s.z() - r, s.x() + r, 320, s.z() + r), 0.0);
            for (int u = -r; u <= r; u++) for (int v = -r; v <= r; v++) h.assertFalse(road.at(s.x() + u, s.z() + v), s + " lies on a road at " + u + "," + v);
            h.assertTrue(WardAnchors.clear(net, s.x(), s.z(), r), s + " clear of other structures");
            if (s.kind() == WardRuins.Kind.BARRACKS) {
                double near = Double.MAX_VALUE;
                for (double t : line.towers()) {
                    double[] p = line.point(t);
                    near = Math.min(near, Math.hypot(p[0] - s.x(), p[1] - s.z()));
                }
                h.assertTrue(near < 60, s + " near a watch tower: " + near);
            }
            if (s.kind() == WardRuins.Kind.GRAVEYARD) {
                double toAsh = an.ashford() == null ? 1e9 : Math.hypot(s.x() - an.ashford().getX(), s.z() - an.ashford().getZ());
                double toSpawn = Math.hypot(s.x() - an.spawn().getX(), s.z() - an.spawn().getZ());
                h.assertTrue(toAsh < 200 || toSpawn < 200, s + " by Ashford or Highwatch: " + toAsh + " / " + toSpawn);
            }
        }
        h.assertTrue(WardRuins.plan(net) == sites, "the plan is worked out once per seed");
        MapItemSavedData map = WardRuins.paint(h.getLevel(), line);
        byte ink = MapColor.COLOR_BROWN.getPackedId(MapColor.Brightness.LOW);
        int inked = 0;
        for (byte c : map.colors) if (c == ink) inked++;
        h.assertTrue(inked > 150, "the keepers' map shows the wall: " + inked + " pixels of ink");
        h.assertTrue(map.locked, "the map is locked: it never redraws over the keepers' ink");
        h.succeed();
    }

    /** The three planners (land, Wardens', roadside) never put two sites of any kind within both reaches + 40. */
    private static void apart(GameTestHelper h) {
        for (long seed : new long[] {12345L, 777L, -4242L}) {
            RoadNetwork net = RoadNetwork.forSeed(h.getLevel().getServer(), seed);
            List<int[]> all = new java.util.ArrayList<>(WardRuins.footprints(net));
            for (WardRoadside.Site s : WardRoadside.sites(net))
                all.add(new int[] {s.x(), s.z(), s.kind() == WardRoadside.Kind.SHRINE ? WardRoadside.SHRINE_R : WardRoadside.WAYSTATION_R});
            Mechanical.LOGGER.info("ward_sites_apart (seed {}): {} sites", seed, all.size());
            h.assertTrue(all.size() >= 8, "seed " + seed + " has its ruins: " + all.size());
            for (int i = 0; i < all.size(); i++)
                for (int j = i + 1; j < all.size(); j++) {
                    int[] a = all.get(i), b = all.get(j);
                    double d = Math.hypot(a[0] - b[0], a[1] - b[1]);
                    h.assertTrue(d >= a[2] + b[2] + 40, "seed " + seed + ": sites at " + a[0] + "," + a[1] + " and " + b[0] + "," + b[1]
                            + " only " + Math.round(d) + " apart");
                }
        }
        h.succeed();
    }

    private WardRuinsTest() {}
}
