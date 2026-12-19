package com.mechanical.ritual;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.GameType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Ritual Circles phases 1-3: /ritual place builds the altar, obelisks and braziers; Start is refused outside the ring,
 * to a player who used the circle up and while one runs; the barrier puts a participant back inside; a won ritual marks
 * the survivors as having used it; a failed one leaves it unused and takes its monsters away. The circle is built with
 * its altar at relative 8,5,8, so all of it (radius 8, footing 4 down, air 9 up) stays in the test area.
 */
@EventBusSubscriber(modid = MODID)
public final class RitualTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"ritual_place", "ritual_start", "ritual_barrier", "ritual_win", "ritual_fail"};

    static {
        TEST_FUNCTIONS.register("ritual_place", () -> RitualTest::place);
        TEST_FUNCTIONS.register("ritual_start", () -> RitualTest::start);
        TEST_FUNCTIONS.register("ritual_barrier", () -> RitualTest::barrier);
        TEST_FUNCTIONS.register("ritual_win", () -> RitualTest::win);
        TEST_FUNCTIONS.register("ritual_fail", () -> RitualTest::fail);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ritual"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 40, true)));
    }

    /** A survival player outside the player list whose packets go nowhere (as GraveTest's), standing at x, y, z. */
    static ServerPlayer player(GameTestHelper h, double x, double y, double z) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "ritual-test"), ClientInformation.createDefault());
        p.connection = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "ritual-test-net")).connection;
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(h.absoluteVec(new Vec3(x, y, z)));
        return p;
    }

    private static RitualAltarBlockEntity circle(GameTestHelper h, int level, Ritual.Group group) {
        BlockPos altar = RitualCircle.build(h.getLevel(), h.absolutePos(new BlockPos(8, 5, 8)), level, group);
        h.assertTrue(altar.equals(h.absolutePos(new BlockPos(8, 5, 8))), "the altar stands where the floor's top is");
        return (RitualAltarBlockEntity) h.getLevel().getBlockEntity(altar);
    }

    /** Sealed and on wave 1, with {@code who} in it. */
    private static void sealed(GameTestHelper h, RitualAltarBlockEntity altar, ServerPlayer... who) {
        altar.begin(List.of(who));
        altar.countdown = 1;
        altar.serverTick();
        h.assertTrue(altar.sealed() && altar.wave == 1 && altar.mobs.size() == Ritual.DUMMY_WAVE_SIZE, "sealed, wave 1 out: " + altar.mobs.size());
    }

    private static void done(RitualAltarBlockEntity altar) {
        if (altar.running()) altar.fail();
    }

    private static void place(GameTestHelper h) {
        RitualAltarBlockEntity altar = circle(h, 3, Ritual.Group.COLD);
        h.assertTrue(altar.ritualLevel() == 3 && altar.group() == Ritual.Group.COLD && altar.usedBy().isEmpty() && !altar.running(),
                "a level 3 cold circle, unused, asleep");
        h.assertBlockPresent(RitualBlocks.ALTAR.get(), new BlockPos(8, 5, 8));
        for (int[] d : new int[][] {{4, 4}, {-4, 4}, {4, -4}, {-4, -4}})
            for (RitualObeliskBlock.Part part : RitualObeliskBlock.Part.values())
                h.assertBlockState(new BlockPos(8 + d[0], 5 + part.ordinal(), 8 + d[1]),
                        s -> s.is(RitualBlocks.OBELISK.get()) && s.getValue(RitualObeliskBlock.PART) == part, s -> net.minecraft.network.chat.Component.literal("obelisk part " + part + ": " + s));
        for (int[] d : new int[][] {{7, 0}, {-7, 0}, {0, 7}, {0, -7}})
            h.assertBlockPresent(RitualBlocks.BRAZIER.get(), new BlockPos(8 + d[0], 5, 8 + d[1]));
        h.assertBlockState(new BlockPos(8, 4, 13), s -> s.is(RitualBlocks.STONE.get()) || s.is(RitualBlocks.FISSURE.get())
                || s.is(RitualBlocks.RUNE_STONE.get()) || s.is(RitualBlocks.BLOODSTONE.get())
                || java.util.Arrays.stream(com.mechanical.ritual.worldgen.RitualTints.variants(Ritual.Group.COLD)).anyMatch(v -> s.is(v.get())),
                s -> net.minecraft.network.chat.Component.literal("the floor: " + s));
        h.assertBlockState(new BlockPos(16, 4, 8), s -> s.equals(com.mechanical.ritual.worldgen.RitualTints.edge(Ritual.Group.COLD, h.absolutePos(new BlockPos(16, 4, 8)))),
                s -> net.minecraft.network.chat.Component.literal("the edge: " + s)); // ash, or now and then the cold land's snow
        var saved = altar.saveWithoutMetadata(h.getLevel().registryAccess());
        h.assertTrue(saved.getIntOr("level", 0) == 3 && saved.getStringOr("group", "").equals("cold"), "the altar saves its circle");
        h.succeed();
    }

    private static void start(GameTestHelper h) {
        RitualAltarBlockEntity altar = circle(h, 1, Ritual.Group.PLAINS);
        try {
            ServerPlayer far = player(h, 8.5, 5, 15.5); // 7 from the middle: past the inner ring
            h.assertTrue(Ritual.refuse(far, altar) != null && !Ritual.start(far, altar) && !altar.running(), "not from outside the ring");
            ServerPlayer used = player(h, 8.5, 5, 10.5);
            altar.usedBy().add(used.getUUID());
            h.assertTrue(Ritual.refuse(used, altar) != null && !altar.running(), "not by one who used it up");
            ServerPlayer p = player(h, 8.5, 5, 10.5);
            h.assertTrue(Ritual.refuse(p, altar) == null && Ritual.start(p, altar), "a fresh player in the ring starts it");
            h.assertTrue(altar.running() && !altar.sealed() && altar.participants().containsKey(p.getUUID()) && Ritual.RUNNING.contains(altar),
                    "running, counting down, with him in it");
            ServerPlayer late = player(h, 9.5, 5, 9.5);
            h.assertTrue(Ritual.refuse(late, altar) != null && !Ritual.start(late, altar) && !altar.participants().containsKey(late.getUUID()),
                    "nobody starts it again or joins late");
            p.setPos(h.absoluteVec(new Vec3(8.5, 5, 15.5)));
            altar.serverTick();
            h.assertTrue(!altar.participants().containsKey(p.getUUID()) && !altar.running(), "leaving the ring in the countdown drops him out (and it fails)");
        } finally {
            done(altar);
        }
        h.succeed();
    }

    private static void barrier(GameTestHelper h) {
        RitualAltarBlockEntity altar = circle(h, 1, Ritual.Group.PLAINS);
        try {
            ServerPlayer p = player(h, 8.5, 5, 10.5);
            sealed(h, altar, p);
            Vec3 c = altar.centre();
            p.setPos(c.x, c.y + 9, c.z + 2); // over the lid
            altar.serverTick();
            h.assertTrue(p.getY() + p.getBbHeight() <= c.y + Ritual.HEIGHT && altar.participants().containsKey(p.getUUID()), "pulled back under the lid: " + p.getY());
            p.setPos(c.x, c.y, c.z + 10); // past the wall
            altar.serverTick();
            double d = Math.hypot(p.getX() - c.x, p.getZ() - c.z);
            h.assertTrue(d < Ritual.BARRIER - 0.5, "put back inside the wall: " + d);
            Mob m = altar.mobs.get(0);
            m.teleportTo(c.x - 10, c.y, c.z);
            altar.serverTick();
            h.assertTrue(Math.hypot(m.getX() - c.x, m.getZ() - c.z) < Ritual.BARRIER, "its monsters are kept in too");
            h.assertTrue(Ritual.arenaAt(h.getLevel(), h.absolutePos(new BlockPos(8, 4, 12))) == altar, "the floor is under the arena's protection");
        } finally {
            done(altar);
        }
        h.assertTrue(Ritual.arenaAt(h.getLevel(), h.absolutePos(new BlockPos(8, 4, 12))) == null, "and free again once it is over");
        h.succeed();
    }

    private static void win(GameTestHelper h) {
        RitualAltarBlockEntity altar = circle(h, 2, Ritual.Group.MOUNTAIN);
        ServerLevel level = h.getLevel();
        try {
            ServerPlayer p = player(h, 8.5, 5, 10.5), q = player(h, 6.5, 5, 8.5);
            sealed(h, altar, p, q);
            for (Mob m : List.copyOf(altar.mobs)) m.kill(level);
            altar.serverTick();
            h.assertTrue(altar.mobs.isEmpty() && altar.nextIn == Ritual.NEXT_WAVE && altar.boss() == null, "wave 1 cleared, a pause before the next");
            altar.nextIn = 1;
            altar.serverTick();
            Mob boss = altar.boss();
            h.assertTrue(boss != null && altar.wave == 2 && boss.getMaxHealth() == Ritual.bossHealth(2, 2) && altar.bar != null
                    && altar.bar.getPlayers().size() == 2, "the boss, with health for two and a boss bar");
            boss.kill(level);
            altar.serverTick();
            h.assertTrue(!altar.running() && altar.usedBy().contains(p.getUUID()) && altar.usedBy().contains(q.getUUID()), "won: both have used it up");
            h.assertTrue(Ritual.refuse(p, altar) != null, "and can't start it again");
            h.assertTrue(altar.getUpdateTag(level.registryAccess()).contains("used_by"), "who used it is sent to the clients (their Eye cracks)");
        } finally {
            done(altar);
        }
        h.succeed();
    }

    private static void fail(GameTestHelper h) {
        RitualAltarBlockEntity altar = circle(h, 1, Ritual.Group.SWAMP);
        ServerLevel level = h.getLevel();
        try {
            ServerPlayer p = player(h, 8.5, 5, 10.5);
            sealed(h, altar, p);
            h.assertTrue(Ritual.ritualOf(p) == altar, "he is in it");
            p.discard(); // gone (as dead or logged out)
            altar.serverTick();
            h.assertTrue(!altar.running() && altar.usedBy().isEmpty() && !Ritual.RUNNING.contains(altar), "failed, the circle unused");
            AABB box = new AABB(h.absolutePos(BlockPos.ZERO)).expandTowards(16, 16, 16);
            h.assertTrue(level.getEntitiesOfClass(Zombie.class, box, Mob::isAlive).isEmpty(), "its monsters are gone");
            ServerPlayer again = player(h, 8.5, 5, 10.5);
            h.assertTrue(Ritual.refuse(again, altar) == null, "it can be tried again");
        } finally {
            done(altar);
        }
        h.succeed();
    }

    private RitualTest() {}
}
