package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;
import java.util.function.Predicate;

import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * ward_land_plan: for seed 12345 (and two more) one quarry, 4-6 Beacon Hills and a few Hollow Steadings, all well inside
 * The Old Ward, apart, off every road and trail, the anchors and the connected structures. ward_land_quarry,
 * ward_land_beacon, ward_land_steading: each built on wild ground far off has its key parts, no block of it hangs in the air,
 * and (the quarry) no bare dirt shows in its faces.
 */
@EventBusSubscriber(modid = MODID)
public final class WardLandRuinsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] NAMES = {"ward_land_plan", "ward_land_quarry", "ward_land_beacon", "ward_land_steading"};

    static {
        TEST_FUNCTIONS.register("ward_land_plan", () -> WardLandRuinsTest::plan);
        TEST_FUNCTIONS.register("ward_land_quarry", () -> WardLandRuinsTest::quarry);
        TEST_FUNCTIONS.register("ward_land_beacon", () -> WardLandRuinsTest::beacon);
        TEST_FUNCTIONS.register("ward_land_steading", () -> WardLandRuinsTest::steading);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ward_land"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String name : NAMES) {
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, name));
            event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 2400, true)));
        }
    }

    // ---------------------------------------------------------------- placement

    private static void plan(GameTestHelper h) {
        StringBuilder log = new StringBuilder();
        for (long seed : new long[] {12345L, 777L, -4242L}) {
            RoadNetwork net = RoadNetwork.forSeed(h.getLevel().getServer(), seed);
            WardLine line = WardLine.of(net);
            var an = net.anchors().orElse(null);
            if (line == null || an == null) continue;
            List<WardLandRuins.Site> sites = WardLandRuins.plan(net);
            long quarries = sites.stream().filter(s -> s.kind() == WardLandRuins.Kind.QUARRY).count();
            long beacons = sites.stream().filter(s -> s.kind() == WardLandRuins.Kind.BEACON).count();
            long steadings = sites.stream().filter(s -> s.kind() == WardLandRuins.Kind.STEADING).count();
            log.append(" | seed ").append(seed).append(": ");
            for (WardLandRuins.Site s : sites) log.append(s.kind()).append(' ').append(s.x()).append(',').append(s.z()).append("; ");
            h.assertTrue(quarries == 1, "one quarry on seed " + seed + ": " + quarries);
            h.assertTrue(beacons >= 4 && beacons <= 6, "4-6 Beacon Hills on seed " + seed + ": " + beacons);
            h.assertTrue(steadings >= 2, "a few Hollow Steadings on seed " + seed + ": " + steadings);
            for (int i = 0; i < sites.size(); i++) {
                WardLandRuins.Site s = sites.get(i);
                int r = s.kind() == WardLandRuins.Kind.QUARRY ? WardLandRuins.QUARRY_R : s.kind() == WardLandRuins.Kind.BEACON ? WardLandRuins.BEACON_R
                        : WardLandRuins.STEADING_R;
                h.assertTrue(line.distance(s.x(), s.z()) < -(r + 60), s + " well inside the wall, off the clearing: " + line.distance(s.x(), s.z()));
                h.assertTrue(Math.hypot(s.x() - an.spawn().getX(), s.z() - an.spawn().getZ()) > r + 100, s + " away from Highwatch");
                for (var p : new BlockPos[] {an.eldrin(), an.lindholt(), an.ashford()})
                    h.assertTrue(p == null || Math.hypot(s.x() - p.getX(), s.z() - p.getZ()) > r + 55, s + " away from " + p);
                h.assertTrue(WardAnchors.clear(net, s.x(), s.z(), r), s + " clear of every connected structure");
                Trails.Cover c = Trails.cover(net, new BoundingBox(s.x() - r, -64, s.z() - r, s.x() + r, 320, s.z() + r), 0);
                for (int dx = -r; dx <= r; dx++)
                    for (int dz = -r; dz <= r; dz++) h.assertFalse(c.at(s.x() + dx, s.z() + dz), s + " off the roads at " + dx + "," + dz);
                for (int j = i + 1; j < sites.size(); j++)
                    h.assertTrue(Math.hypot(s.x() - sites.get(j).x(), s.z() - sites.get(j).z()) >= WardLandRuins.APART, s + " apart from " + sites.get(j));
            }
            h.assertTrue(WardLandRuins.plan(net) == sites, "the plan is kept per seed");
        }
        com.mechanical.Mechanical.LOGGER.info("ward_land_plan:{}", log);
        h.succeed();
    }

    // ---------------------------------------------------------------- the builds

    /** Dry, open land near x,z: the first column (64 apart) whose ground and the ground r round it is dry and within 4. */
    static BlockPos land(ServerLevel level, int x, int z, int r) {
        for (int k = 0; k < 64; k++) {
            int px = x + (k % 8) * 64, pz = z + (k / 8) * 64;
            WardLandRuins.load(level, px, pz, r);
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
            boolean dry = true;
            for (int dx = -r; dx <= r && dry; dx += r)
                for (int dz = -r; dz <= r && dry; dz += r) {
                    BlockPos g = Waystones.ground(level, px + dx, pz + dz);
                    dry = level.getFluidState(g).isEmpty() && level.getFluidState(g.below()).isEmpty();
                    lo = Math.min(lo, g.getY());
                    hi = Math.max(hi, g.getY());
                }
            if (dry && hi - lo <= 4) return new BlockPos(px, 0, pz);
        }
        return new BlockPos(x, 0, z);
    }

    /** No placed solid block hangs in the air: each has something solid under it or beside it. */
    static void grounded(GameTestHelper h, ServerLevel level, WardLandRuins.Built b, String what) {
        int n = 0;
        for (long l : b.solid()) {
            BlockPos p = BlockPos.of(l);
            if (!level.getBlockState(p).isSolid()) continue;
            n++;
            if (level.getBlockState(p.below()).isSolid()) continue;
            // a chain hangs from what is over it (the crane's jib)
            if (level.getBlockState(p).is(Blocks.IRON_CHAIN) && (level.getBlockState(p.above()).isSolid() || level.getBlockState(p.above()).is(Blocks.IRON_CHAIN))) continue;
            boolean leans = false;
            for (Direction d : Direction.Plane.HORIZONTAL) leans |= level.getBlockState(p.relative(d)).isSolid();
            h.assertTrue(leans, what + ": a block hangs in the air at " + p.toShortString() + ": " + level.getBlockState(p));
        }
        h.assertTrue(n > 20, what + " placed solid blocks: " + n);
    }

    static int count(ServerLevel level, BlockPos c, int r, int up, int down, Predicate<BlockState> test) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-r, -down, -r), c.offset(r, up, r))) if (test.test(level.getBlockState(p))) n++;
        return n;
    }

    static boolean named(BlockState s, String part) {
        return BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath().contains(part);
    }

    private static void quarry(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = land(level, -44000, 44000, 24);
        WardLandRuins.Built b = WardQuarry.build(level, at.getX(), at.getZ(), Direction.EAST, 99);
        BlockPos c = b.centre();
        int chests = count(level, c, 32, 18, 4, s -> s.is(Ashford.ASHFORD_CHEST.get()));
        int half = count(level, c, 32, 18, 4, s -> s.is(WardLandRuins.HALF_CUT_STONE.get()));
        int tools = count(level, c, 32, 18, 4, s -> s.is(WardLandRuins.RUSTED_QUARRY_TOOLS.get()));
        int windlass = count(level, c, 32, 18, 4, s -> s.is(WardLandRuins.BROKEN_WINDLASS.get()));
        int mast = count(level, c, 32, 18, 4, s -> s.is(Blocks.STRIPPED_SPRUCE_LOG));
        int dolomite = count(level, c, 16, 10, 2, s -> named(s, "dolomite"));
        int water = count(level, c, 16, 2, 2, s -> s.is(Blocks.WATER));
        com.mechanical.Mechanical.LOGGER.info("ward_land_quarry at {}: {} chests, {} half-cut, {} tools, {} windlass, {} timbers, {} dolomite, {} water",
                c.toShortString(), chests, half, tools, windlass, mast, dolomite, water);
        h.assertTrue(chests == 1, "one personal chest in the shed: " + chests);
        h.assertTrue(half >= 5, "half-cut blocks in the faces and lying about: " + half);
        h.assertTrue(tools >= 2, "rusted tools lying about: " + tools);
        h.assertTrue(windlass == 1, "the crane's windlass: " + windlass);
        h.assertTrue(mast >= 8, "the crane's mast and jib: " + mast);
        h.assertTrue(dolomite >= 150, "worked Dolomite faces and floor: " + dolomite);
        // the pit is open: its floor's middle has room over it
        h.assertTrue(level.getBlockState(c).getCollisionShape(level, c).isEmpty() || level.getBlockState(c).canBeReplaced()
                || !level.getBlockState(c).isSolid(), "the floor is open at " + c.toShortString() + ": " + level.getBlockState(c));
        // no dirt showing in the pit's faces
        int dirt = 0;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-WardQuarry.A, -1, -WardQuarry.A), c.offset(WardQuarry.A, WardQuarry.D3 + 2, WardQuarry.A))) {
            BlockState s = level.getBlockState(p);
            if (!s.is(Blocks.DIRT) && !s.is(Blocks.COARSE_DIRT)) continue;
            for (Direction d : Direction.Plane.HORIZONTAL) if (level.getBlockState(p.relative(d)).isAir() && level.getBlockState(p.above()).isSolid()) dirt++;
        }
        h.assertTrue(dirt <= 6, "dirt shows in the quarry's faces: " + dirt);
        grounded(h, level, b, "the quarry");
        h.succeed();
    }

    private static void beacon(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = land(level, -44000, 46000, 10);
        WardLandRuins.Built b = BeaconHill.build(level, at.getX(), at.getZ(), Direction.SOUTH, 7);
        BlockPos c = b.centre();
        int basket = count(level, c, 9, 4, 4, s -> s.is(Highwatch.BEACON_BASKET.get()));
        int grates = count(level, c, 10, 4, 5, s -> s.is(Highwatch.RUSTED_GRATE.get()));
        int ash = count(level, c, 3, 2, 2, s -> s.is(Ashford.ASH_LAYER.get()));
        int dolomite = count(level, c, 8, 4, 4, s -> named(s, "dolomite"));
        int logs = count(level, c, 10, 12, 3, s -> s.is(BlockTags.LOGS) && !s.is(Ashford.CHARRED_BEAM.get()));
        com.mechanical.Mechanical.LOGGER.info("ward_land_beacon at {}: {} basket, {} grates, {} ash, {} dolomite, {} logs left", c.toShortString(), basket, grates,
                ash, dolomite, logs);
        h.assertTrue(basket == 1, "the fallen beacon basket: " + basket);
        h.assertTrue(grates >= 1, "its grates: " + grates);
        h.assertTrue(ash >= 4, "ash on the plinth: " + ash);
        h.assertTrue(dolomite >= 25, "the plinth, pillar and ring: " + dolomite);
        h.assertTrue(level.getBlockState(c).is(Blocks.POLISHED_ANDESITE) || named(level.getBlockState(c), "dolomite"), "the pillar stump in the middle");
        h.assertTrue(logs <= 6, "the knoll is bald (a stump or two): " + logs);
        grounded(h, level, b, "the beacon");
        h.succeed();
    }

    private static void steading(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = land(level, -46000, 44000, 20);
        WardLandRuins.load(level, at.getX(), at.getZ(), WardLandRuins.STEADING_R);
        // two one-wide grooves a block deep across the field (facing north: u runs to -z, v to +x), as the land sometimes has
        for (int u = 4; u <= 16; u++) groove(level, at.getX() + 3, at.getZ() - u);
        for (int v = -6; v <= 6; v++) if (v != 3) groove(level, at.getX() + v, at.getZ() - 10);
        WardLandRuins.Built b = HollowSteading.build(level, at.getX(), at.getZ(), Direction.NORTH, 3);
        BlockPos c = new BlockPos(at.getX(), b.centre().getY(), at.getZ());
        int chests = count(level, c, 28, 8, 6, s -> s.is(Ashford.ASHFORD_CHEST.get()));
        int grain = count(level, c, 28, 4, 6, s -> s.getBlock() instanceof com.mechanical.WildGrainBlock);
        int wall = count(level, c, 28, 4, 6, s -> s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(BlockTags.WALLS));
        int fruit = count(level, c, 28, 14, 4, s -> s.is(BlockTags.LOGS) && (named(s, "apple") || named(s, "pear") || named(s, "plum")));
        int fruitLeaves = count(level, c, 28, 16, 2, s -> s.getBlock() instanceof com.mechanical.FruitLeavesBlock);
        com.mechanical.Mechanical.LOGGER.info("ward_land_steading at {}: {} chests, {} wild grain, {} wall stones, {} fruit logs, {} fruit leaves",
                c.toShortString(), chests, grain, wall, fruit, fruitLeaves);
        h.assertTrue(chests == 1, "one personal chest in the house: " + chests);
        h.assertTrue(grain >= 30, "old crops growing wild in the field: " + grain);
        h.assertTrue(wall >= 40, "the field wall and the house's footing: " + wall);
        h.assertTrue(fruit + fruitLeaves > 0, "a feral fruit tree");
        // the old tilled ground lies even: no one-wide groove (lower than both neighbours along a line) is left in the field
        // (two in from its wall, whose stones stand over the ground)
        int grooves = 0;
        String where = "";
        for (int u = HollowSteading.FU0 + 2; u <= HollowSteading.FU1 - 2; u++)
            for (int v = -HollowSteading.FV + 2; v <= HollowSteading.FV - 2; v++) {
                int x = at.getX() + v, z = at.getZ() - u, y = soil(level, x, z);
                if (soil(level, x, z - 1) > y && soil(level, x, z + 1) > y || soil(level, x - 1, z) > y && soil(level, x + 1, z) > y) {
                    grooves++;
                    where = u + "," + v;
                }
            }
        h.assertTrue(grooves == 0, "one-wide grooves left in the field: " + grooves + " (e.g. u,v " + where + ")");
        grounded(h, level, b, "the steading");
        h.succeed();
    }

    /** Lowers the ground at x, z a block: its top block goes, grass on the one under it. */
    private static void groove(ServerLevel level, int x, int z) {
        BlockPos g = Waystones.ground(level, x, z);
        level.setBlock(g, Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(g.below(), Blocks.AIR.defaultBlockState(), 2);
        level.setBlock(g.below(2), Blocks.GRASS_BLOCK.defaultBlockState(), 2);
    }

    /** The first block over a full block at x, z (plants, crops and loose stones do not count). */
    private static int soil(ServerLevel level, int x, int z) {
        BlockPos p = Waystones.ground(level, x, z);
        while (!level.getBlockState(p.below()).isCollisionShapeFullBlock(level, p.below()) && p.getY() > level.getMinY() + 1) p = p.below();
        return p.getY();
    }

    private WardLandRuinsTest() {}
}
