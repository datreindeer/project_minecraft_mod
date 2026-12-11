package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.Coins;
import com.mechanical.TestArea;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * ward_shrine / ward_waystation: each builds on flat ground with its key parts and nothing hanging in the air; the
 * shrine's bowl takes one coin a day. ward_old_bridge: a river bridge weathered keeps its lanes walkable end to end, with a
 * breach in its parapet and moss on its stones. ward_roadside_sites: for seed 12345 the sites lie well inside the wall, off
 * every road and its shoulders, away from the places, and both kinds are there.
 */
@EventBusSubscriber(modid = MODID)
public final class WardRoadsideTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"ward_shrine", "ward_waystation", "ward_old_bridge", "ward_roadside_sites", "ward_shrine_slope"};

    static {
        TEST_FUNCTIONS.register("ward_shrine", () -> WardRoadsideTest::shrine);
        TEST_FUNCTIONS.register("ward_waystation", () -> WardRoadsideTest::waystation);
        TEST_FUNCTIONS.register("ward_old_bridge", () -> WardRoadsideTest::bridge);
        TEST_FUNCTIONS.register("ward_roadside_sites", () -> WardRoadsideTest::sites);
        TEST_FUNCTIONS.register("ward_shrine_slope", () -> WardRoadsideTest::shrineSlope);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ward_roadside"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String name : TESTS) {
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, name));
            event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 200, true)));
        }
    }

    /** Flat ground: stone under grass, relative -14..30 round the test area; returns the site's middle (relative 8,2,8). */
    private static BlockPos ground(GameTestHelper h) {
        for (int x = -14; x <= 30; x++)
            for (int z = -14; z <= 30; z++) {
                for (int y = -6; y <= 0; y++) h.setBlock(x, y, z, Blocks.STONE);
                h.setBlock(x, 1, z, Blocks.GRASS_BLOCK);
                for (int y = 2; y <= 12; y++) h.setBlock(x, y, z, Blocks.AIR);
            }
        return h.absolutePos(new BlockPos(8, 2, 8));
    }

    /** Counts the blocks in the box (around c, from the turf up) and fails on any solid one standing on nothing. */
    private static int[] scan(GameTestHelper h, BlockPos c, int r, Block... count) {
        ServerLevel level = h.getLevel();
        int[] n = new int[count.length];
        for (int x = -r; x <= r; x++)
            for (int z = -r; z <= r; z++)
                for (int y = -10; y <= 8; y++) {
                    BlockPos p = c.offset(x, y, z);
                    BlockState s = level.getBlockState(p);
                    for (int i = 0; i < count.length; i++) if (s.is(count[i])) n[i]++;
                    if (y < 0 || s.getCollisionShape(level, p).isEmpty()) continue;
                    BlockState below = level.getBlockState(p.below());
                    h.assertFalse(below.getCollisionShape(level, p.below()).isEmpty() && below.getFluidState().isEmpty(),
                            "floating " + s + " at " + p.subtract(c).toShortString() + " over " + below);
                }
        return n;
    }

    private static void shrine(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = ground(h);
        RoadsideRuins.build(level, new WardRoadside.Site(WardRoadside.Kind.SHRINE, c.getX(), c.getZ(), Direction.SOUTH, 6, 12345L), false);
        int[] n = scan(h, c, 10, WardRoadside.HEADLESS_STATUE.get(), WardRoadside.OFFERING_BOWL.get(), WardRoadside.STATUE_HEAD.get(),
                Blocks.MOSSY_STONE_BRICKS, Blocks.CHISELED_STONE_BRICKS);
        h.assertTrue(n[0] == 1 && n[1] == 1, "a statue and a bowl: " + n[0] + ", " + n[1]);
        h.assertTrue(n[3] > 3 && n[4] == 1, "worn flags and the plinth: " + n[3] + " mossy, " + n[4] + " plinth");
        // the statue has its plinth under it and room over it
        BlockPos statue = null, bowl = null;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-10, -2, -10), c.offset(10, 6, 10))) {
            if (level.getBlockState(p).is(WardRoadside.HEADLESS_STATUE.get())) statue = p.immutable();
            if (level.getBlockState(p).is(WardRoadside.OFFERING_BOWL.get())) bowl = p.immutable();
        }
        h.assertTrue(level.getBlockState(statue.below()).is(Blocks.CHISELED_STONE_BRICKS) && level.getBlockState(statue.above()).isAir(), "the statue on its plinth");
        // one coin a day: the first is taken, the second given back
        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "pilgrim"));
        ItemStack coins = new ItemStack(Coins.COPPER_COIN.get(), 2);
        player.setItemInHand(InteractionHand.MAIN_HAND, coins);
        WardRoadside.offer(level, bowl, level.getBlockState(bowl), player, coins);
        h.assertTrue(coins.getCount() == 1, "the first coin is taken: " + coins.getCount());
        h.assertTrue(level.getBlockState(bowl).getValue(WardRoadside.OfferingBowl.COINS), "it lies in the bowl");
        WardRoadside.offer(level, bowl, level.getBlockState(bowl), player, coins);
        h.assertTrue(coins.getCount() == 1, "the second the same day is not: " + coins.getCount());
        h.succeed();
    }

    /**
     * A shrine on a slope (1 in 2, facing down it) is built in worldgen and leaves no bare dirt face or pit; one with a pit
     * five deep a few blocks in front of it (where a cave mouth once left bare earth walls by the road) is not built.
     */
    private static void shrineSlope(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int x = 43000, z = 41000;
        WardRuinsTest.slope(level, x, z, 18, 0.5, 0);
        BlockPos c = RoadsideRuins.build(level, new WardRoadside.Site(WardRoadside.Kind.SHRINE, x, z, Direction.WEST, 6, 12345L), true);
        h.assertTrue(c != null, "a shrine is built on a slope of 1 in 2");
        int[] bare = AshfordTest.bareEarth(level, x - 12, z - 12, x + 12, z + 12);
        int[] n = scan(h, c, 8, WardRoadside.HEADLESS_STATUE.get());
        com.mechanical.Mechanical.LOGGER.info("ward_shrine_slope at {}: {} bare dirt faces, {} pits, {} statue", c.toShortString(), bare[0], bare[1], n[0]);
        h.assertTrue(n[0] == 1, "the statue stands: " + n[0]);
        h.assertTrue(bare[0] == 0 && bare[1] == 0, "bare dirt faces and pits round the shrine on a slope: " + bare[0] + ", " + bare[1]);
        // the same with a pit in front of it, toward the road
        int x2 = x + 60;
        int y = WardRuinsTest.slope(level, x2, z, 18, 0.5, 0);
        for (int dx = -9; dx <= -5; dx++)
            for (int dz = 0; dz <= 3; dz++)
                for (int k = 0; k <= 5; k++) level.setBlock(Waystones.ground(level, x2 + dx, z + dz).below(), Blocks.AIR.defaultBlockState(), 2 | 16);
        h.assertTrue(RoadsideRuins.build(level, new WardRoadside.Site(WardRoadside.Kind.SHRINE, x2, z, Direction.WEST, 6, 12345L), true) == null,
                "no shrine in front of a pit (at " + x2 + "," + y + "," + z + ")");
        h.succeed();
    }

    private static void waystation(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = ground(h);
        RoadsideRuins.build(level, new WardRoadside.Site(WardRoadside.Kind.WAYSTATION, c.getX(), c.getZ(), Direction.SOUTH, 5, 777L), false);
        int[] n = scan(h, c, 13, WardRoadside.OLD_MILESTONE.get(), WardRoadside.OLD_MANGER.get(), Ashford.ASHFORD_CHEST.get(), Blocks.WATER);
        h.assertTrue(n[0] == 1, "one milestone: " + n[0]);
        h.assertTrue(n[1] == 2, "two mangers: " + n[1]);
        h.assertTrue(n[2] == 1, "a chest in the house: " + n[2]);
        h.assertTrue(n[3] >= 2, "water down the well: " + n[3]);
        // the house is sunk a step: its floor (inside the walls, facing south its middle is 5 north and 3 east of c) is below the turf
        BlockPos in = PeopleFeatures.ground(level, c.getX() + 3, c.getZ() - 5);
        h.assertTrue(in.getY() == c.getY() - 1, "the floor a step below the turf: " + (in.getY() - c.getY()));
        h.succeed();
    }

    private static void bridge(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int length = 43, bank = 8, bed = 1, water = 4, edge = 9;
        int[] floor = new int[length];
        for (int u = 0; u < length; u++) {
            int in = Math.min(u - edge, length - 1 - edge - u);
            floor[u] = in < 0 ? bank : Math.max(bed, bank - (in + 1) * 4);
        }
        BlockPos origin = h.absolutePos(new BlockPos(-14, 0, 8));
        int[] g = new int[length];
        for (int u = 0; u < length; u++) g[u] = origin.getY() + floor[u];
        StoneBridge.Plan plan = StoneBridge.plan(StoneBridge.Type.RIVER, Direction.Axis.X, origin.getX(), origin.getZ(), g, origin.getY() + water,
                StoneBridge.Palette.STONE);
        BoundingBox box = new BoundingBox(plan.bounds().minX(), origin.getY() + 1, plan.bounds().minZ() - 4, plan.bounds().maxX(), origin.getY() + bank + 20,
                plan.bounds().maxZ() + 4);
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            int u = Math.clamp(p.getX() - origin.getX(), 0, length - 1), y = p.getY() - origin.getY();
            level.setBlock(p, (y <= floor[u] ? Blocks.STONE : y <= water ? Blocks.WATER : Blocks.AIR).defaultBlockState(), 2 | 16);
        }
        StoneBridge.build(level, plan, box);
        OldBridge.ruin(level, plan, box);
        var breaches = OldBridge.breaches(plan);
        h.assertTrue(breaches.size() == 2, "two breaches on a long bridge: " + breaches.size());
        int mossy = 0, gaps = 0;
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
            if (level.getBlockState(p).is(Blocks.MOSSY_STONE_BRICKS) || level.getBlockState(p).is(Blocks.MOSSY_COBBLESTONE)) mossy++;
        for (int u = 0; u < length; u++) {
            for (int v = -(plan.half() - 1); v <= plan.half() - 1; v++) { // the lanes are whole
                BlockPos deck = plan.at(u, plan.h()[u] / 2 - 1, v);
                h.assertTrue(level.getBlockState(deck).isSolid(), "a hole in the deck at " + u + "," + v);
            }
            for (int v : new int[] {-plan.half(), plan.half()})
                if (level.getBlockState(plan.at(u, (plan.h()[u] + 1) / 2, v)).isAir()) gaps++;
        }
        h.assertTrue(mossy > 30, "moss on the stones: " + mossy);
        h.assertTrue(gaps >= 6, "gaps in the parapet: " + gaps);
        // a cow walks the middle lane end to end
        var cow = h.spawn(EntityTypes.COW, new BlockPos(1, 1, 1));
        cow.setNoAi(true);
        cow.snapTo(origin.getX() + 0.5, g[0] + 1.01, origin.getZ() + 0.5, -90, 0);
        for (int i = 0; i < length * 8 && cow.getX() < origin.getX() + length - 0.7; i++) {
            cow.move(MoverType.SELF, new Vec3(0.2, -0.6, 0));
            int u = Math.clamp((int) Math.floor(cow.getX()) - origin.getX(), 0, length - 1);
            h.assertTrue(cow.getY() > plan.surface(u) - 0.75, "fell through at " + u);
        }
        h.assertTrue(cow.getX() >= origin.getX() + length - 0.7, "stuck on the old bridge at " + (cow.getX() - origin.getX()));
        cow.discard();
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
        h.succeed();
    }

    private static void sites(GameTestHelper h) {
        RoadNetwork net = RoadNetwork.forSeed(h.getLevel().getServer(), 12345);
        WardLine line = net.ward();
        var in = net.inner().orElseThrow();
        var an = in.anchors();
        List<WardRoadside.Site> sites = WardRoadside.sites(net);
        StringBuilder log = new StringBuilder();
        for (WardRoadside.Site s : sites) {
            h.assertTrue(line.distance(s.x(), s.z()) < -WardRoadside.WALL_KEEP, "well inside the wall: " + s);
            h.assertTrue(Math.hypot(s.x() - an.spawn().getX(), s.z() - an.spawn().getZ()) > 100, "off Highwatch: " + s);
            if (an.ashford() != null) h.assertTrue(Math.hypot(s.x() - an.ashford().getX(), s.z() - an.ashford().getZ()) > AshfordTown.R + 40, "off Ashford: " + s);
            if (an.lindholt() != null) h.assertTrue(Math.hypot(s.x() - an.lindholt().getX(), s.z() - an.lindholt().getZ()) > 90, "off Lindholt: " + s);
            if (an.eldrin() != null) h.assertTrue(Math.hypot(s.x() - an.eldrin().getX(), s.z() - an.eldrin().getZ()) > 60, "off Eldrin: " + s);
            int r = s.kind() == WardRoadside.Kind.SHRINE ? WardRoadside.SHRINE_R : WardRoadside.WAYSTATION_R;
            Trails.Cover cover = Trails.cover(net, new BoundingBox(s.x() - r, 0, s.z() - r, s.x() + r, 0, s.z() + r), 0);
            for (int dx = -r; dx <= r; dx++)
                for (int dz = -r; dz <= r; dz++) h.assertFalse(cover.at(s.x() + dx, s.z() + dz), "on a road: " + s + " at " + dx + "," + dz);
            // near a road all the same: one of the fixed roads passes within reach of its front
            boolean beside = in.roads().stream().anyMatch(rd -> {
                for (int i = 0; i < rd.size(); i++) if (Math.hypot(rd.x()[i] - s.x(), rd.z()[i] - s.z()) < r + 14) return true;
                return false;
            });
            h.assertTrue(beside, "beside a fixed road: " + s);
            log.append(' ').append(s.kind()).append(' ').append(s.x()).append(',').append(s.z());
        }
        long shrines = sites.stream().filter(s -> s.kind() == WardRoadside.Kind.SHRINE).count(), stations = sites.size() - shrines;
        for (StoneBridge.Plan p : OldBridge.plans(net)) {
            BlockPos mid = p.at(p.length() / 2, 0, 0);
            log.append(" OLD_BRIDGE ").append(mid.getX()).append(',').append(mid.getZ()).append(' ').append(p.type()).append(' ').append(p.length());
        }
        com.mechanical.Mechanical.LOGGER.info("ward_roadside_sites seed 12345:{}", log);
        h.assertTrue(shrines >= 2 && stations >= 1, "shrines and waystations along the roads: " + shrines + ", " + stations);
        h.succeed();
    }

    private WardRoadsideTest() {}
}
