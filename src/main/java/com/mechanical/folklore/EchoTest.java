package com.mechanical.folklore;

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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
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
 * The Echo: comes only at dusk, only near Highwatch or the wall (a straight test wall here) and some way off, one per
 * area; fades when a player comes near, looks at him a while, or dusk ends, and is then gone; the one who made him fade
 * earns Echo of the Watch; nothing hurts him, nothing drops.
 */
@EventBusSubscriber(modid = MODID)
public final class EchoTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"echo_spawn_rules", "echo_fade", "echo_ghost"};

    static {
        TEST_FUNCTIONS.register("echo_spawn_rules", () -> EchoTest::spawnRules);
        TEST_FUNCTIONS.register("echo_fade", () -> EchoTest::fade);
        TEST_FUNCTIONS.register("echo_ghost", () -> EchoTest::ghost);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "echo"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 120, true)));
    }

    static final long DUSK = 12500;

    /** A survival ServerPlayer outside the player list (as WardCurseTest's), at relative x,z facing yaw. */
    static ServerPlayer player(GameTestHelper h, double x, double z, float yaw) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "echo-test"), ClientInformation.createDefault());
        p.connection = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "echo-test-net")).connection;
        p.setGameMode(GameType.SURVIVAL);
        p.snapTo(h.absoluteVec(new Vec3(x, 1, z)).x, h.absoluteVec(new Vec3(x, 1, z)).y, h.absoluteVec(new Vec3(x, 1, z)).z, yaw, 0);
        return p;
    }

    /** Turns p to face the Echo, or straight away from him (the test area may be rotated). */
    static ServerPlayer facing(ServerPlayer p, Echo e, boolean away) {
        double dx = e.getX() - p.getX(), dz = e.getZ() - p.getZ();
        float yaw = (float) Math.toDegrees(Math.atan2(-dx, dz)) + (away ? 180 : 0);
        p.snapTo(p.getX(), p.getY(), p.getZ(), yaw, 0);
        p.setYHeadRot(yaw);
        return p;
    }

    static Echo echo(GameTestHelper h, double x, double z) {
        Echo e = Echo.ECHO.get().create(h.getLevel(), EntitySpawnReason.EVENT);
        Vec3 at = h.absoluteVec(new Vec3(x, 1, z));
        e.snapTo(at.x, at.y, at.z, 180, 0);
        h.getLevel().addFreshEntity(e);
        return e;
    }

    /** A straight wall along z at relative x 8, its arc length counting double (so a walk stays in the loaded area). */
    static Echo.Wall wall(GameTestHelper h) {
        Vec3 o = h.absoluteVec(new Vec3(8.5, 0, 8.5));
        return new Echo.Wall() {
            @Override
            public double[] nearest(double x, double z) {
                return new double[] {(z - o.z) * 2, Math.abs(x - o.x)};
            }

            @Override
            public double[] at(double s) {
                return new double[] {o.x, o.z + s / 2};
            }
        };
    }

    private static void spawnRules(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        h.assertTrue(Echo.isDusk(12000) && Echo.isDusk(13000) && Echo.isDusk(24000 * 3 + 12500), "dusk is dusk on any day");
        h.assertFalse(Echo.isDusk(6000) || Echo.isDusk(11999) || Echo.isDusk(13300) || Echo.isDusk(18000) || Echo.isDusk(0), "never by day or night");
        BlockPos tower = h.absolutePos(new BlockPos(8, 0, 8));
        Vec3 near = h.absoluteVec(new Vec3(8.5, 1, -13.5)); // 22 from the tower's middle
        var random = level.getRandom();
        for (long t : new long[] {6000, 18000, 0}) {
            h.setTime(t);
            h.assertTrue(Echo.trySpawn(level, near, random, tower, wall(h)) == null, "no Echo at time " + t);
        }
        h.setTime(DUSK);
        Echo e = null;
        for (int i = 0; i < 5 && e == null; i++) e = Echo.trySpawn(level, near, random, tower, null);
        h.assertTrue(e != null, "at dusk near Highwatch an Echo comes");
        double d = e.position().distanceTo(near), r = Math.hypot(e.getX() - tower.getX() - 0.5, e.getZ() - tower.getZ() - 0.5);
        h.assertTrue(d >= Echo.SPAWN_MIN && d <= Echo.SPAWN_MAX + 8, "out of close range: " + d);
        h.assertTrue(Math.abs(r - Echo.RING) < 0.01, "on his round round the tower: " + r);
        h.assertTrue(Echo.trySpawn(level, near, random, tower, null) == null, "only one in the area");
        e.discard();
        // far from Highwatch and from the wall: none
        h.assertTrue(Echo.trySpawn(level, near, random, null, null) == null, "no Echo with neither Highwatch nor the wall near");
        Vec3 mid = h.absoluteVec(new Vec3(8.5, 1, 8.5)), off = mid.add(-68, 0, 0);
        h.assertTrue(Echo.trySpawn(level, off, random, null, wall(h)) == null, "none 68 from the wall");
        // near the wall: one on its line
        Vec3 byWall = mid.add(-20, 0, 0);
        e = null;
        for (int i = 0; i < 5 && e == null; i++) e = Echo.trySpawn(level, byWall, random, null, wall(h));
        h.assertTrue(e != null, "at dusk by the wall an Echo comes");
        h.assertTrue(Math.abs(e.getX() - mid.x) < 0.01, "on the wall's line");
        h.assertTrue(e.position().distanceTo(byWall) >= Echo.SPAWN_MIN, "out of close range");
        // he walks his round
        Vec3 was = e.position();
        Echo walker = e;
        h.runAfterDelay(20, () -> {
            h.assertTrue(walker.position().distanceTo(was) > 0.5, "he walks along the wall");
            h.assertTrue(Math.abs(walker.getX() - was.x) < 0.01, "and stays on its line");
            walker.discard();
            h.succeed();
        });
    }

    private static void fade(GameTestHelper h) {
        h.setTime(DUSK);
        ServerLevel level = h.getLevel();
        // 14 blocks off and looking away: he walks on
        Echo watched = echo(h, 8.5, 16.5);
        ServerPlayer away = facing(player(h, 8.5, 2.5, 0), watched, true);
        for (int i = 0; i < Echo.STARE + 10; i++) watched.watch(List.of(away));
        h.assertTrue(watched.fading() == 0, "not seen: no fading");
        // looking at him a while: he fades, and the watcher has seen an Echo
        ServerPlayer looks = facing(player(h, 8.5, 2.5, 0), watched, false);
        for (int i = 0; i < Echo.STARE - 2; i++) watched.watch(List.of(looks));
        h.assertTrue(watched.fading() == 0, "not at once");
        for (int i = 0; i < 4; i++) watched.watch(List.of(looks));
        h.assertTrue(watched.fading() > 0, "looked at long enough: he fades");
        var adv = level.getServer().getAdvancements().get(Identifier.fromNamespaceAndPath(MODID, Echo.ADVANCEMENT));
        h.assertTrue(adv != null && looks.getAdvancements().getOrStartProgress(adv).isDone(), "Echo of the Watch earned");
        // coming near: at once
        Echo near = echo(h, 8.5, 12.5);
        near.watch(List.of(facing(player(h, 8.5, 2.5, 0), near, true)));
        h.assertTrue(near.fading() > 0, "a player within 12: he fades");
        // a spectator is no one
        Echo ignored = echo(h, 4.5, 4.5);
        ServerPlayer ghost = player(h, 4.5, 3.5, 0);
        ghost.setGameMode(GameType.SPECTATOR);
        ignored.watch(List.of(ghost));
        h.assertTrue(ignored.fading() == 0, "spectators do not count");
        h.runAfterDelay(Echo.FADE_TICKS + 5, () -> {
            h.assertTrue(watched.isRemoved() && near.isRemoved(), "faded and gone");
            h.assertFalse(ignored.isRemoved(), "the other still walks at dusk");
            h.setTime(14000); // dusk over
            h.runAfterDelay(Echo.FADE_TICKS + 5, () -> {
                h.assertTrue(ignored.isRemoved(), "gone when dusk ends");
                h.succeed();
            });
        });
    }

    private static void ghost(GameTestHelper h) {
        h.setTime(DUSK);
        ServerLevel level = h.getLevel();
        Echo e = echo(h, 8.5, 8.5);
        ServerPlayer p = player(h, 30, 30, 0);
        float health = e.getHealth();
        h.assertFalse(e.hurtServer(level, level.damageSources().generic(), 10), "nothing hurts him");
        h.assertFalse(e.hurtServer(level, level.damageSources().playerAttack(p), 10), "not a blow either");
        h.assertTrue(e.getHealth() == health, "no harm done");
        h.assertTrue(e.fading() > 0, "a blow makes him fade");
        h.assertFalse(e.isPushable() || e.shouldBeSaved(), "no push, never saved");
        Echo killed = echo(h, 4.5, 4.5);
        killed.kill(level);
        h.runAfterDelay(25, () -> {
            AABB box = new AABB(h.absolutePos(new BlockPos(0, 0, 0))).inflate(20);
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, box).isEmpty(), "no drops");
            h.assertTrue(level.getEntitiesOfClass(ExperienceOrb.class, box).isEmpty(), "no experience");
            h.succeed();
        });
    }

    private EchoTest() {}
}
