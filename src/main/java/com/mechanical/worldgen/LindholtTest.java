package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.Calendar;
import com.mechanical.people.People;
import com.mechanical.worldgen.region.RegionCheck;
import com.mechanical.worldgen.region.RegionEngine;
import com.mechanical.TestArea;
import com.mechanical.people.LindholtFolk;
import com.mechanical.people.TribeDialog;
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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Lindholt (docs/wardens-clearing-plan.md §9). lindholt_sites: where a seed puts it obeys the rules, the same every time.
 * lindholt_return: the dead come home three days on, at dawn. lindholt_village: the whole village built far off the test
 * grid (its land is 80 blocks across): five houses, fifteen folk, no monster spawning on the land, and a family that mourns
 * one of its own killed by a player, with no trade until the dead come back; then built again in place, and somewhere else:
 * the old village comes down each time, never two, never more than fifteen folk (one test: they share the world's village).
 */
@EventBusSubscriber(modid = MODID)
public final class LindholtTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"lindholt_sites", "lindholt_return", "lindholt_village", "lindholt_furniture"};

    static {
        TEST_FUNCTIONS.register("lindholt_sites", () -> LindholtTest::sites);
        TEST_FUNCTIONS.register("lindholt_return", () -> LindholtTest::comeBack);
        TEST_FUNCTIONS.register("lindholt_village", () -> LindholtTest::village);
        TEST_FUNCTIONS.register("lindholt_furniture", () -> LindholtTest::furniture);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "lindholt"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 600, true)));
    }

    /** Furniture in use (capital.FurnitureUse): trunk and basket hold things, a sleeping bench brings you back.
     *  Sitting is not tested: a mock player has no connection and cannot get off a seat again. */
    private static void furniture(GameTestHelper h) {
        net.minecraft.core.BlockPos trunk = new net.minecraft.core.BlockPos(2, 1, 2), basket = trunk.east(2), bench = trunk.east(6);
        h.setBlock(trunk, com.mechanical.capital.CapitalFurniture.of("lindholt_hide_trunk", net.minecraft.core.Direction.NORTH, 0));
        h.setBlock(basket, com.mechanical.capital.CapitalFurniture.of("lindholt_berry_basket", net.minecraft.core.Direction.NORTH, 0));
        h.setBlock(bench, com.mechanical.capital.CapitalFurniture.of("lindholt_sleeping_bench", net.minecraft.core.Direction.NORTH, 0));
        if (!(h.getBlockEntity(trunk, com.mechanical.capital.FurnitureStorage.class).getContainerSize() == 27
                && h.getBlockEntity(basket, com.mechanical.capital.FurnitureStorage.class).getContainerSize() == 9)) throw h.assertionException("storage sizes wrong");
        net.minecraft.world.level.block.state.BlockState b = h.getBlockState(bench);
        if (!com.mechanical.capital.FurnitureUse.isBed(b)
                || b.getRespawnPosition(net.minecraft.world.entity.EntityTypes.PLAYER, h.getLevel(), h.absolutePos(bench), 0).isEmpty())
            throw h.assertionException("sleeping bench gives no respawn");
        h.succeed();
    }

    private static void sites(GameTestHelper h) {
        int found = 0;
        for (long seed : new long[] {12345, 777, 4242}) {
            WardLine line = WardLine.compute(RoadNetwork.forTest(h.getLevel().getServer(), seed));
            h.assertTrue(line != null, "seed " + seed + " has a wall");
            RegionEngine engine = RegionEngine.of(RegionCheck.engineSeed(seed));
            BlockPos eldrin = new BlockPos(150, 0, 90);
            List<int[]> s = Lindholt.sites(engine, line, 0, 0, eldrin, false);
            if (s.isEmpty()) s = Lindholt.sites(engine, line, 0, 0, eldrin, true);
            if (!s.isEmpty()) found++;
            for (int[] p : s) {
                double d = Math.hypot(p[0], p[1]);
                h.assertTrue(d >= Lindholt.NEAR * 0.8 && d <= Lindholt.FAR / 0.8, "500-1000 from spawn: " + d + " (seed " + seed + ")");
                h.assertTrue(line.distance(p[0], p[1]) <= -Lindholt.INSIDE * 0.8, "well inside the Ward: " + line.distance(p[0], p[1]));
                h.assertTrue(Math.hypot(p[0] - eldrin.getX(), p[1] - eldrin.getZ()) >= Lindholt.FROM_ELDRIN * 0.8, "far from Eldrin");
                h.assertTrue(p[3] <= 9, "flat ground: spread " + p[3]);
            }
            if (!s.isEmpty()) {
                List<int[]> again = Lindholt.sites(RegionEngine.of(RegionCheck.engineSeed(seed)), line, 0, 0, eldrin, false);
                if (again.isEmpty()) again = Lindholt.sites(engine, line, 0, 0, eldrin, true);
                h.assertTrue(again.get(0)[0] == s.get(0)[0] && again.get(0)[1] == s.get(0)[1], "one seed, one place (seed " + seed + ")");
            }
        }
        h.assertTrue(found >= 2, "most seeds have a place for the village: " + found + " of 3");
        h.succeed();
    }

    private static void comeBack(GameTestHelper h) {
        long day = Calendar.CLOCK_DAY;
        h.assertFalse(Lindholt.due(10, 12, 12 * day + 23500), "two days on: not yet, even at dawn");
        h.assertFalse(Lindholt.due(10, 13, 13 * day + 6000), "three days on at noon: not yet");
        h.assertTrue(Lindholt.due(10, 13, 13 * day + 23500), "three days on at dawn (before sunrise)");
        h.assertTrue(Lindholt.due(10, 13, 13 * day + 1000), "three days on at dawn (just after sunrise)");
        h.assertTrue(Lindholt.due(10, 14, 14 * day + 12000), "a day later at any hour");
        h.succeed();
    }

    private static void village(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos near = h.absolutePos(new BlockPos(8, 1, 8)).offset(4096, 0, 0);
        List<ChunkPos> forced = new ArrayList<>();
        for (int cx = (near.getX() >> 4) - 4; cx <= (near.getX() >> 4) + 12; cx++) // and east, where it is moved at the end
            for (int cz = (near.getZ() >> 4) - 4; cz <= (near.getZ() >> 4) + 4; cz++)
                if (level.setChunkForced(cx, cz, true)) forced.add(new ChunkPos(cx, cz));
        Lindholt.forget(level);
        BlockPos c = Lindholt.establish(level, near.getX(), near.getZ(), Direction.SOUTH);
        ServerPlayer killer = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "lindholt-test"));
        Runnable cleanUp = () -> {
            level.getEntities(LindholtFolk.TYPE.get(), e -> true).forEach(e -> e.discard());
            Lindholt.forget(level); // the land must not spill into other tests
            forced.forEach(p -> level.setChunkForced(p.x(), p.z(), false));
        };
        h.runAfterDelay(40, () -> {
            try {
                h.assertTrue((c.getX() & 15) == 8 && (c.getZ() & 15) == 8, "the fire is in the middle of its chunk");
                h.assertTrue(level.getBlockState(c).is(Blocks.CAMPFIRE), "the village fire burns");
                for (int f = 0; f < Lindholt.FAMILIES; f++) {
                    Lindholt.House house = Lindholt.house(level, f);
                    h.assertTrue(house != null, "house " + f + " is recorded");
                    h.assertTrue(level.getBlockState(house.hearth()).is(Blocks.CAMPFIRE), "house " + f + " has its hearth");
                    boolean flap = BlockPos.betweenClosedStream(house.door().offset(-2, -1, -2), house.door().offset(2, 2, 2))
                            .anyMatch(p -> level.getBlockState(p).is(People.HIDE_FLAP.get()));
                    h.assertTrue(flap, "house " + f + " has a hide flap for a door");
                    if (f < 4) {
                        net.minecraft.world.level.block.Block station = new net.minecraft.world.level.block.Block[] {Blocks.CRAFTING_TABLE,
                                com.mechanical.Mechanical.TOOL_STATION.get(), Blocks.FLETCHING_TABLE, com.mechanical.Mechanical.LEATHERWORKING_BENCH.get()}[f];
                        // the whole house: Aldric's longhouse has its table 6 along from the hearth
                        h.assertTrue(BlockPos.betweenClosedStream(house.hearth().offset(-7, -1, -7), house.hearth().offset(7, 2, 7))
                                .anyMatch(p -> level.getBlockState(p).is(station)), "house " + f + " has its " + station.getName().getString());
                    }
                }
                Lindholt.ensureFolk(level); // as a player nearby would (the forced chunks' entities load a moment after the build)
                List<LindholtFolk> folk = level.getEntitiesOfClass(LindholtFolk.class, new AABB(c).inflate(96, 64, 96), Mob::isAlive);
                h.assertTrue(folk.size() == Lindholt.ROSTER.size(), "all fifteen at home: " + folk.size());
                // the land: monsters do not spawn on it by themselves, /summon still works, and outside nothing changes
                h.assertTrue(Lindholt.keepsOut(level, mob(level, c.offset(20, 0, 20), EntitySpawnReason.NATURAL)), "a natural zombie on the land is stopped");
                h.assertFalse(Lindholt.keepsOut(level, mob(level, c.offset(20, 0, 20), EntitySpawnReason.COMMAND)), "/summon still works");
                h.assertFalse(Lindholt.keepsOut(level, mob(level, c.offset(60, 0, 0), EntitySpawnReason.NATURAL)), "off the land monsters spawn");
                h.assertTrue(Lindholt.inLand(level, c.getX() + 39, c.getZ()) && !Lindholt.inLand(level, c.getX() + 41, c.getZ()), "the land is five chunks across");
                // a player kills Sige: Eadwin's family mourns, he will not trade, the others still do
                LindholtFolk sige = one(folk, "sige"), eadwin = one(folk, "eadwin"), hild = one(folk, "hild");
                eadwin.answer(killer, TribeDialog.CHOOSE_TRADE);
                h.assertTrue(eadwin.getTradingPlayer() == killer, "Eadwin trades before");
                eadwin.setTradingPlayer(null);
                killer.closeContainer();
                sige.hurtServer(level, level.damageSources().playerAttack(killer), 1000);
                h.assertTrue(!sige.isAlive(), "Sige is dead");
                h.assertTrue(Lindholt.mourning(level, 2) && !Lindholt.mourning(level, 0), "her family mourns, the others do not");
                eadwin.answer(killer, TribeDialog.CHOOSE_TRADE);
                h.assertTrue(eadwin.getTradingPlayer() == null, "no trade while they mourn");
                hild.answer(killer, TribeDialog.CHOOSE_TRADE);
                h.assertTrue(hild.getTradingPlayer() == killer, "Hild of another house still trades");
                hild.setTradingPlayer(null);
                killer.closeContainer();
                // she does not come back early, and does at dawn three days on
                long today = Calendar.day(level.getOverworldClockTime());
                Lindholt.ensureFolk(level);
                h.assertTrue(level.getEntitiesOfClass(LindholtFolk.class, new AABB(c).inflate(96, 64, 96), f -> f.isAlive() && f.slot() == sige.slot()).isEmpty(),
                        "the dead are not made again before their time");
                Lindholt.comeHome(level, today + 2, (today + 2) * Calendar.CLOCK_DAY + 23500);
                h.assertTrue(Lindholt.mourning(level, 2), "still mourning two days on");
                Lindholt.comeHome(level, today + 3, (today + 3) * Calendar.CLOCK_DAY + 23500);
                h.assertFalse(Lindholt.mourning(level, 2), "the mourning ends when she is home");
                var back = level.getEntitiesOfClass(LindholtFolk.class, new AABB(c).inflate(96, 64, 96), f -> f.isAlive() && f.slot() == sige.slot());
                h.assertTrue(back.size() == 1, "Sige is back");
                h.assertTrue(back.get(0).blockPosition().distManhattan(Lindholt.house(level, 2).bed(sige.slot())) <= 1, "in her own house");
                moveChecks(h, level, c);
            } finally {
                cleanUp.run();
            }
            h.succeed();
        });
    }

    /** Built again where it stands, then 112 blocks east: the old one comes down each time. */
    private static void moveChecks(GameTestHelper h, ServerLevel level, BlockPos first) {
        h.assertTrue(flaps(level, first) == 2 * Lindholt.FAMILIES, "five doors at the first place: " + flaps(level, first));
        BlockPos again = Lindholt.establish(level, first.getX(), first.getZ(), Direction.SOUTH);
        Lindholt.ensureFolk(level);
        h.assertTrue(again.equals(first), "rebuilt where it stood");
        h.assertTrue(flaps(level, first) == 2 * Lindholt.FAMILIES, "rebuilt, still five doors: " + flaps(level, first));
        h.assertTrue(folk(level) == Lindholt.ROSTER.size(), "rebuilt, still fifteen folk: " + folk(level));
        BlockPos moved = Lindholt.establish(level, first.getX() + 112, first.getZ(), Direction.SOUTH);
        Lindholt.ensureFolk(level);
        h.assertTrue(flaps(level, first) == 0, "moved: nothing of the old village stands: " + flaps(level, first));
        h.assertFalse(level.getBlockState(first).is(Blocks.CAMPFIRE), "moved: the old fire is out");
        h.assertTrue(flaps(level, moved) == 2 * Lindholt.FAMILIES, "five doors at the new place: " + flaps(level, moved));
        h.assertTrue(folk(level) == Lindholt.ROSTER.size(), "moved: fifteen folk, none left behind: " + folk(level));
        h.assertTrue(level.getEntitiesOfClass(LindholtFolk.class, new AABB(first).inflate(40, 32, 40), Mob::isAlive).isEmpty(), "no one at the old place");
    }

    /** Hide flap halves (two to a door) round a village's fire. */
    private static long flaps(ServerLevel level, BlockPos c) {
        return BlockPos.betweenClosedStream(c.offset(-32, -10, -32), c.offset(32, 12, 32)).filter(p -> level.getBlockState(p).is(People.HIDE_FLAP.get())).count();
    }

    private static int folk(ServerLevel level) {
        int n = 0;
        for (LindholtFolk f : level.getEntities(LindholtFolk.TYPE.get(), Mob::isAlive)) n++;
        return n;
    }

    private static LindholtFolk one(List<LindholtFolk> folk, String name) {
        return folk.stream().filter(f -> Lindholt.ROSTER.get(f.slot()).name().equals(name)).findFirst().orElseThrow();
    }

    private static Mob mob(ServerLevel level, BlockPos at, EntitySpawnReason reason) {
        Mob m = EntityTypes.ZOMBIE.create(level, reason);
        m.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(m.blockPosition()), reason, null);
        return m;
    }

    private LindholtTest() {}
}
