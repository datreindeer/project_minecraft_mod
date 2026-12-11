package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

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
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * ashford_chest: two players get their own rolls, a second look rolls nothing new, it all survives a save and it cannot be
 * broken. ashford_town_plan: the town's plan (no chunks) for seed 12345 and many made-up sites: road 3 ends at the two gaps
 * its main streets start from, 25-40 buildings inside the wall, none on a street, the square or another's yard, one chapel,
 * a smithy and a storehouse, chests in about a third of them.
 */
@EventBusSubscriber(modid = MODID)
public final class AshfordTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("ashford_chest", () -> AshfordTest::chest);
        TEST_FUNCTIONS.register("ashford_town_plan", () -> AshfordTest::townPlan);
        TEST_FUNCTIONS.register("ashford_town_build", () -> AshfordTest::townBuild);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ashford"), new TestEnvironmentDefinition.AllOf(List.of()));
        ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "ashford_chest"));
        event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 40, true)));
        ResourceKey<Consumer<GameTestHelper>> plan = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "ashford_town_plan"));
        event.registerTest(plan.identifier(), new FunctionGameTestInstance(plan, TestArea.of(env, 2400, true)));
        ResourceKey<Consumer<GameTestHelper>> build = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "ashford_town_build"));
        event.registerTest(build.identifier(), new FunctionGameTestInstance(build, TestArea.of(env, 2400, true)));
    }

    /** The whole town built far from the other tests: its streets are laid, every planned chest stands, the bell-wall rises. */
    private static void townBuild(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        int cx = 40000, cz = 40000;
        AshfordTown.Layout plan = AshfordTown.plan(99, cx, cz, List.of());
        AshfordTown.Built b = AshfordTown.build(level, plan);
        h.assertTrue(b.chests() == plan.chests(), "every planned chest stands: " + b.chests() + " of " + plan.chests());
        int trodden = 0, square = 0;
        for (int x = cx - 70; x <= cx + 70; x++)
            for (int z = cz - 70; z <= cz + 70; z++) {
                BlockPos g = Waystones.ground(level, x, z).below();
                var st = level.getBlockState(g);
                if (st.is(com.mechanical.EarthBlocks.TRODDEN_EARTH.get())) trodden++;
                if (Math.hypot(x - cx, z - cz) < 10 && (st.is(net.minecraft.world.level.block.Blocks.COBBLESTONE) || st.is(net.minecraft.world.level.block.Blocks.MOSSY_COBBLESTONE))) square++;
            }
        h.assertTrue(trodden > 150, "road 3 is a trodden track: " + trodden);
        h.assertTrue(square > 40, "the square is old cobble: " + square);
        AshfordTown.Plot chapel = plan.plots().stream().filter(p -> p.kind() == AshfordTown.Kind.CHAPEL).findFirst().orElseThrow();
        int top = level.getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, chapel.x() + chapel.front().getStepX() * 11,
                chapel.z() + chapel.front().getStepZ() * 11);
        h.assertTrue(top - b.centre().getY() >= 15, "the chapel's bell-wall stands high: " + (top - b.centre().getY()));
        int[] bare = bareEarth(level, cx - 80, cz - 80, cx + 80, cz + 80);
        com.mechanical.Mechanical.LOGGER.info("ashford_town_build: {} bare dirt faces, {} pits", bare[0], bare[1]);
        // nothing of the chapel hangs in the air: every solid block stands on something or leans on a neighbour
        int[] cb = chapel.box();
        for (int x = cb[0]; x <= cb[2]; x++)
            for (int z = cb[1]; z <= cb[3]; z++)
                for (int y = b.centre().getY() + 1; y <= b.centre().getY() + 30; y++) {
                    BlockPos q = new BlockPos(x, y, z);
                    if (!level.getBlockState(q).isSolid() || level.getBlockState(q).is(net.minecraft.tags.BlockTags.LEAVES) || level.getBlockState(q.below()).isSolid()) continue;
                    boolean leans = false;
                    for (Direction dn : Direction.Plane.HORIZONTAL) leans |= level.getBlockState(q.relative(dn)).isSolid();
                    h.assertTrue(leans, "a block of the chapel hangs in the air at " + q.toShortString());
                }
        h.succeed();
    }

    /** Bare earth: Dirt side faces open to the air in each column's top six blocks, and pits (a column two or more below all four neighbours). */
    static int[] bareEarth(ServerLevel level, int x0, int z0, int x1, int z1) {
        int faces = 0, pits = 0;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                int y = Waystones.ground(level, x, z).getY();
                for (int yy = y - 6; yy < y; yy++) {
                    BlockPos q = new BlockPos(x, yy, z);
                    if (!level.getBlockState(q).is(net.minecraft.world.level.block.Blocks.DIRT)) continue;
                    for (Direction dn : Direction.Plane.HORIZONTAL) if (level.getBlockState(q.relative(dn)).isAir()) faces++;
                }
                int higher = 0;
                for (Direction dn : Direction.Plane.HORIZONTAL) if (Waystones.ground(level, x + dn.getStepX(), z + dn.getStepZ()).getY() >= y + 2) higher++;
                if (higher == 4) pits++;
            }
        return new int[] {faces, pits};
    }

    private static void townPlan(GameTestHelper h) {
        RoadNetwork net = RoadNetwork.forSeed(h.getLevel().getServer(), 12345);
        var in = net.inner().orElseThrow();
        AshfordTown.Layout town = AshfordTown.plan(net).orElseThrow();
        h.assertTrue(town.gates().size() == 2, "road 3 comes in and goes out by two gaps: " + town.gates().size());
        for (int[] g : town.gates()) {
            h.assertTrue(in.roads().stream().anyMatch(r -> Math.hypot(r.x()[0] - g[0], r.z()[0] - g[1]) < 12
                    || Math.hypot(r.x()[r.size() - 1] - g[0], r.z()[r.size() - 1] - g[1]) < 12), "road 3 ends at the gap " + g[0] + "," + g[1]);
            h.assertTrue(town.streets().stream().anyMatch(s -> s.main() && Math.hypot(s.x()[0] - g[0], s.z()[0] - g[1]) < 1), "a main street goes on from " + g[0] + "," + g[1]);
        }
        String all = check(h, town);
        int foundations = 0;
        for (int i = 0; i < 24; i++) {
            long seed = 7919L * i + 3;
            int cx = (i % 5) * 1000 - 2000, cz = (i % 7) * 700 - 2000;
            var ports = AshfordTown.ports(seed, cx, cz);
            List<int[]> gates = i % 6 == 5 ? List.of() : List.of(ports.get(i % 8), ports.get((i + 3 + i % 3) % 8));
            AshfordTown.Layout t = AshfordTown.plan(seed, cx, cz, gates);
            all += " | " + check(h, t);
            foundations += (int) t.plots().stream().filter(p -> p.kind() == AshfordTown.Kind.FOUNDATION).count();
        }
        h.assertTrue(foundations >= 24, "some houses burnt to their footings: " + foundations);
        com.mechanical.Mechanical.LOGGER.info("ashford_town_plan: {}", all);
        h.succeed();
    }

    /** The checks every plan passes; returns a short summary. */
    private static String check(GameTestHelper h, AshfordTown.Layout t) {
        var plots = t.plots();
        int n = plots.size();
        h.assertTrue(n >= 25 && n <= 40, "25-40 buildings: " + n + " at " + t.cx() + "," + t.cz());
        h.assertTrue(plots.stream().filter(p -> p.kind() == AshfordTown.Kind.CHAPEL).count() == 1, "one chapel");
        h.assertTrue(plots.stream().anyMatch(p -> p.kind() == AshfordTown.Kind.SMITHY), "a smithy at " + t.cx() + "," + t.cz());
        h.assertTrue(plots.stream().anyMatch(p -> p.kind() == AshfordTown.Kind.STOREHOUSE), "a storehouse at " + t.cx() + "," + t.cz());
        for (int i = 0; i < n; i++) {
            int[] b = plots.get(i).box();
            for (int x : new int[] {b[0], b[2] + 1})
                for (int z : new int[] {b[1], b[3] + 1})
                    h.assertTrue(Math.hypot(x - t.cx(), z - t.cz()) < AshfordTown.R - 2, "inside the town wall: " + plots.get(i));
            h.assertTrue(AshfordTown.rectDist(b, t.cx() + 0.5, t.cz() + 0.5) > AshfordTown.SQUARE_R, "off the square: " + plots.get(i));
            for (int j = i + 1; j < n; j++) {
                int[] o = plots.get(j).box();
                h.assertFalse(b[0] <= o[2] + 1 && b[2] >= o[0] - 1 && b[1] <= o[3] + 1 && b[3] >= o[1] - 1, "a yard between " + plots.get(i) + " and " + plots.get(j));
            }
            for (var s : t.streets())
                for (int k = 0; k < s.x().length; k++)
                    h.assertTrue(AshfordTown.rectDist(b, s.x()[k], s.z()[k]) >= s.half(), "off the street: " + plots.get(i));
        }
        int chests = t.chests(), with = (int) plots.stream().filter(p -> p.chests() > 0).count();
        h.assertTrue(with >= n / 5 && with <= n * 0.6 && chests <= n, "chests in about a third of the buildings: " + with + " of " + n + ", " + chests + " chests");
        return n + " buildings, " + with + " with " + chests + " chests";
    }

    private static void chest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos rel = new BlockPos(8, 1, 8), at = h.absolutePos(rel);
        h.setBlock(rel, Ashford.ASHFORD_CHEST.get());
        AshfordChest.Entity chest = (AshfordChest.Entity) level.getBlockEntity(at);
        ServerPlayer a = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ashford-a"));
        ServerPlayer b = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ashford-b"));

        h.assertFalse(chest.opened(a.getUUID()), "nobody has looked in yet");
        SimpleContainer forA = chest.contents(a);
        h.assertFalse(forA.isEmpty(), "the first look rolls loot from chests/ashford");
        SimpleContainer forB = chest.contents(b);
        h.assertTrue(forB != forA && !forB.isEmpty(), "the second player finds their own full chest");

        forA.clearContent(); // A takes everything
        h.assertTrue(chest.contents(a) == forA && forA.isEmpty(), "a second look by the same player rolls nothing new");
        h.assertFalse(forB.isEmpty(), "what A took is gone only from A's share");

        int bCount = forB.getItems().stream().mapToInt(s -> s.getCount()).sum();
        BlockEntity copy = BlockEntity.loadStatic(at, level.getBlockState(at), chest.saveWithFullMetadata(level.registryAccess()), level.registryAccess());
        h.assertTrue(copy instanceof AshfordChest.Entity saved && saved.opened(a.getUUID()) && saved.opened(b.getUUID()), "who has looked in is saved");
        AshfordChest.Entity c = (AshfordChest.Entity) copy;
        c.setLevel(level);
        h.assertTrue(c.contents(a).isEmpty(), "A's emptied share stays empty after a save");
        h.assertTrue(c.contents(b).getItems().stream().mapToInt(s -> s.getCount()).sum() == bCount, "B's share is saved as it was");

        h.assertTrue(level.getBlockState(at).getDestroySpeed(level, at) < 0, "it cannot be broken in survival, so nothing dupes");
        h.succeed();
    }

    private AshfordTest() {}
}
