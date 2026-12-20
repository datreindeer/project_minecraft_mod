package com.mechanical.ritual;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.people.ExperienceScrolls;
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
import net.minecraft.world.Container;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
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
 * Ritual Circles phases 1-5: /ritual place builds the altar, obelisks and braziers; Start is refused outside the ring,
 * to a player who used the circle up and while one runs; the barrier puts a participant back inside; waves come in the
 * right numbers for one and two players, after their tell; every group's (placeholder) boss comes as the last wave; a
 * won ritual marks the survivors as having used it and leaves each his own share in the Ritual Cache; a failed one
 * leaves it unused and takes its monsters away. The circle is built with
 * its altar at relative 8,5,8, so all of it (radius 8, footing 4 down, air 9 up) stays in the test area.
 */
@EventBusSubscriber(modid = MODID)
public final class RitualTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"ritual_place", "ritual_start", "ritual_barrier", "ritual_win", "ritual_fail", "ritual_waves",
            "ritual_bosses", "ritual_rewards"};
    private static final String SUN_TEST = "ritual_sun";

    static {
        TEST_FUNCTIONS.register("ritual_place", () -> RitualTest::place);
        TEST_FUNCTIONS.register("ritual_start", () -> RitualTest::start);
        TEST_FUNCTIONS.register("ritual_barrier", () -> RitualTest::barrier);
        TEST_FUNCTIONS.register("ritual_win", () -> RitualTest::win);
        TEST_FUNCTIONS.register("ritual_fail", () -> RitualTest::fail);
        TEST_FUNCTIONS.register("ritual_waves", () -> RitualTest::waves);
        TEST_FUNCTIONS.register("ritual_bosses", () -> RitualTest::bosses);
        TEST_FUNCTIONS.register("ritual_rewards", () -> RitualTest::rewards);
        TEST_FUNCTIONS.register(SUN_TEST, () -> RitualTest::sun);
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
        // own batch: it sets the clock to noon, and rain would keep the control zombie from burning
        var clear = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "ritual_sun"),
                new TestEnvironmentDefinition.Weather(TestEnvironmentDefinition.Weather.Type.CLEAR));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, SUN_TEST), new FunctionGameTestInstance(
                ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, SUN_TEST)), TestArea.of(clear, 400, true)));
    }

    /** At noon on open sky an untagged zombie catches fire; one of a ritual (Ritual.MOB_TAG) never does. */
    private static void sun(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        var server = level.getServer();
        long saved = level.getOverworldClockTime();
        Mob[] z = new Mob[2];
        for (int i = 0; i < 2; i++) {
            BlockPos at = new BlockPos(4 + 6 * i, 2, 8);
            h.setBlock(at.below(), net.minecraft.world.level.block.Blocks.STONE);
            z[i] = h.spawn(net.minecraft.world.entity.EntityTypes.ZOMBIE, at);
            z[i].setNoAi(true);
            z[i].setPersistenceRequired();
        }
        z[1].addTag(Ritual.MOB_TAG);
        h.startSequence()
                .thenExecute(() -> com.mechanical.Calendar.overworldClock(server).ifPresent(c ->
                        server.clockManager().setTotalTicks(c, Math.floorDiv(saved, 24000L) * 24000L + 6000L)))
                .thenWaitUntil(() -> {
                    h.assertTrue(level.canSeeSky(z[0].blockPosition().above()), "open sky over them");
                    h.assertFalse(z[1].isOnFire(), "the ritual's zombie does not burn");
                    h.assertTrue(z[0].isOnFire(), "the plain zombie burns at noon");
                })
                .thenIdle(40)
                .thenExecute(() -> {
                    h.assertFalse(z[1].isOnFire(), "the ritual's zombie still does not burn");
                    com.mechanical.Calendar.overworldClock(server).ifPresent(c -> server.clockManager().setTotalTicks(c, saved));
                })
                .thenSucceed();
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

    /** Sealed and on wave 1, with {@code who} in it: the wave first shows its tell, then it is out. */
    private static void sealed(GameTestHelper h, RitualAltarBlockEntity altar, ServerPlayer... who) {
        altar.begin(List.of(who));
        altar.countdown = 1;
        altar.serverTick();
        int count = RitualWaves.count(altar.ritualLevel(), 1, who.length);
        h.assertTrue(altar.sealed() && altar.wave == 1 && altar.mobs.isEmpty() && altar.pending.size() == count && altar.tell > 0,
                "sealed, wave 1 in its tell: " + altar.pending.size());
        h.assertTrue(altar.enemiesLeft() == count, "the HUD counts the coming wave");
        tellDone(altar);
        h.assertTrue(altar.mobs.size() == count && altar.pending.isEmpty(), "wave 1 out: " + altar.mobs.size() + " of " + count);
        for (Mob m : altar.mobs) h.assertTrue(h.getLevel().noBlockCollision(m, m.getBoundingBox().deflate(0.02)), "none of it stands in a block: " + m);
    }

    /** Skips to the end of a tell. */
    private static void tellDone(RitualAltarBlockEntity altar) {
        altar.tell = 1;
        altar.serverTick();
    }

    /** Straight to the boss wave, past its tell. */
    private static LivingEntity boss(GameTestHelper h, RitualAltarBlockEntity altar) {
        altar.startWave(altar.waves);
        h.assertTrue(altar.boss() == null && altar.bossNext, "the boss shows its tell first");
        tellDone(altar);
        h.assertTrue(altar.boss() != null && altar.boss().isAlive(), "the boss is out (" + altar.group().key() + ")");
        h.assertTrue(h.getLevel().noBlockCollision(altar.boss(), altar.boss().getBoundingBox().deflate(0.02)), "and stands clear of the dais: " + altar.boss().getBoundingBox());
        return altar.boss();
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
        h.assertBlockState(new BlockPos(8, 4, 13), s -> s.is(RitualBlocks.FLOOR.get()) && s.getValue(RitualProps.Floor.PX) == 7
                && s.getValue(RitualProps.Floor.PZ) == 12 && s.getValue(RitualProps.GLOW) == 1,
                s -> net.minecraft.network.chat.Component.literal("the floor, its part of the picture, in the cold's glow: " + s));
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
            p.setPos(c.x, c.y, c.z + 13); // past the wall
            altar.serverTick();
            double d = Math.hypot(p.getX() - c.x, p.getZ() - c.z);
            h.assertTrue(d < Ritual.BARRIER - 0.5, "put back inside the wall: " + d);
            Mob m = altar.mobs.get(0);
            m.teleportTo(c.x - 13, c.y, c.z);
            altar.serverTick();
            h.assertTrue(Math.hypot(m.getX() - c.x, m.getZ() - c.z) < Ritual.BARRIER, "its monsters are kept in too");
            ServerLevel level = h.getLevel();
            Mob add = mob(level, net.minecraft.world.entity.EntityTypes.SKELETON, c.add(5, 0, 0), true);
            h.assertTrue(!altar.mobs.contains(add), "a boss's own add comes in tagged and is not counted in the wave");
            add.teleportTo(c.x + 12, c.y, c.z);
            Mob cow = mob(level, net.minecraft.world.entity.EntityTypes.COW, c.add(0, 0, 12), false), stray = mob(level, net.minecraft.world.entity.EntityTypes.COW, c.add(0, 0, 5), false);
            cow.teleportTo(c.x, c.y, c.z + 10.8); // walking in
            altar.serverTick();
            h.assertTrue(Math.hypot(add.getX() - c.x, add.getZ() - c.z) < Ritual.BARRIER, "but the wall keeps it in");
            for (Mob out : List.of(cow, stray))
                h.assertTrue(Math.hypot(out.getX() - c.x, out.getZ() - c.z) > Ritual.BARRIER, "an animal is kept out: " + out.position());
            cow.discard();
            stray.discard();
            for (Vec3 in : List.of(new Vec3(4, 0, 4), new Vec3(0, 0, -2.5), new Vec3(7, 0, 0))) { // an obelisk, the dais, a brazier
                Mob stuck = mob(level, net.minecraft.world.entity.EntityTypes.ZOMBIE, c.add(in), true);
                h.assertTrue(level.noBlockCollision(stuck, stuck.getBoundingBox().deflate(0.02)), "comes out beside the block, not in it: " + stuck.position().subtract(c));
                stuck.discard();
            }
            add.discard();
            h.assertTrue(Ritual.arenaAt(h.getLevel(), h.absolutePos(new BlockPos(8, 4, 12))) == altar, "the floor is under the arena's protection");
        } finally {
            done(altar);
        }
        h.assertTrue(Ritual.arenaAt(h.getLevel(), h.absolutePos(new BlockPos(8, 4, 12))) == null, "and free again once it is over");
        h.succeed();
    }

    private static Mob mob(ServerLevel level, net.minecraft.world.entity.EntityType<? extends Mob> type, Vec3 at, boolean tagged) {
        Mob m = type.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
        m.snapTo(at.x, at.y, at.z, 0, 0);
        if (tagged) m.addTag(Ritual.MOB_TAG);
        level.addFreshEntity(m);
        return m;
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
            h.assertTrue(altar.wave == 2 && altar.boss() == null && altar.pending.size() == RitualWaves.count(2, 2, 2), "wave 2 comes, not yet the boss");
            LivingEntity boss = boss(h, altar);
            h.assertTrue(altar.wave == Ritual.waves(2) && boss.getMaxHealth() == Ritual.bossHealth(2, 2) && altar.bar != null
                    && altar.bar.getPlayers().size() == 2 && boss.entityTags().contains(Ritual.BOSS_TAG), "the boss, with health for two and a boss bar");
            boss.kill(level);
            altar.serverTick();
            h.assertTrue(!altar.running() && altar.usedBy().contains(p.getUUID()) && altar.usedBy().contains(q.getUUID()), "won: both have used it up");
            h.assertTrue(Ritual.refuse(p, altar) != null, "and can't start it again");
            h.assertTrue(altar.getUpdateTag(level.registryAccess()).contains("used_by"), "who used it is sent to the clients (their Eye cracks)");

            // the cache: a share each, only for its owner
            h.assertTrue(level.getBlockEntity(altar.cachePos()) instanceof RitualCacheBlockEntity, "a Ritual Cache by the altar");
            RitualCacheBlockEntity cache = (RitualCacheBlockEntity) level.getBlockEntity(altar.cachePos());
            ServerPlayer other = player(h, 8.5, 5, 4.5);
            h.assertTrue(cache.canOpen(p) && cache.canOpen(q) && !cache.canOpen(other) && cache.share(other.getUUID()) == null, "only the winners open it");
            Container mine = cache.share(p.getUUID());
            h.assertTrue(mine != null && has(mine, ExperienceScrolls.SCROLL.get()) && has(mine, item("bronze_ingot")), "his share: a scroll and bronze");
            var saved = cache.saveWithoutMetadata(level.registryAccess());
            RitualCacheBlockEntity copy = new RitualCacheBlockEntity(cache.getBlockPos(), cache.getBlockState());
            copy.loadWithComponents(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING,
                    level.registryAccess(), saved));
            h.assertTrue(copy.canOpen(p) && copy.canOpen(q) && !copy.canOpen(other) && has(copy.share(p.getUUID()), ExperienceScrolls.SCROLL.get()),
                    "the shares are saved");
            mine.clearContent();
            cache.closed();
            h.assertTrue(cache.share(p.getUUID()) == null && cache.canOpen(q) && level.getBlockState(altar.cachePos()).is(RitualBlocks.CACHE.get()),
                    "his emptied share is gone, the other stays");
            cache.share(q.getUUID()).clearContent();
            cache.closed();
            h.assertTrue(level.getBlockState(altar.cachePos()).isAir(), "the cache goes with the last share");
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
            h.assertTrue(level.getEntitiesOfClass(Mob.class, box, m -> m.isAlive() && m.entityTags().contains(Ritual.MOB_TAG)).isEmpty(), "its monsters are gone");
            ServerPlayer again = player(h, 8.5, 5, 10.5);
            h.assertTrue(Ritual.refuse(again, altar) == null, "it can be tried again");
        } finally {
            done(altar);
        }
        h.succeed();
    }

    /** Waves: 3 + 2 x level + wave, half again per extra player; themed from the group's table; elites from Level IV. */
    private static void waves(GameTestHelper h) {
        h.assertTrue(RitualWaves.count(1, 1, 1) == 6 && RitualWaves.count(1, 1, 2) == 9 && RitualWaves.count(5, 7, 4) == 50, "the counts");
        h.assertTrue(RitualWaves.elites(3, 20) == 0 && RitualWaves.elites(4, 10) == 2 && RitualWaves.elites(5, 9) == 3, "elites on IV-V only");
        RitualAltarBlockEntity altar = circle(h, 1, Ritual.Group.COLD);
        ServerLevel level = h.getLevel();
        try {
            ServerPlayer p = player(h, 8.5, 5, 10.5);
            sealed(h, altar, p);
            var cold = RitualWaves.TABLES.get(Ritual.Group.COLD).stream().map(k -> k.type().get()).toList();
            for (Mob m : altar.mobs)
                h.assertTrue(m.entityTags().contains(Ritual.MOB_TAG) && cold.contains(m.getType()) && m.getCustomName() == null, "a cold wave's monster: " + m.getType());
            for (Mob m : List.copyOf(altar.mobs)) m.kill(level);
            altar.serverTick();
            altar.nextIn = 1;
            altar.serverTick();
            h.assertTrue(altar.wave == 2 && altar.pending.size() == RitualWaves.count(1, 2, 1), "wave 2 is one bigger");
            altar.fail();

            ServerPlayer q = player(h, 6.5, 5, 8.5);
            altar.setup(4, Ritual.Group.MOUNTAIN);
            sealed(h, altar, p, q); // level IV, two players: count and elites
            long elites = altar.mobs.stream().filter(m -> m.getCustomName() != null).count();
            h.assertTrue(elites == RitualWaves.elites(4, RitualWaves.count(4, 1, 2)), "level IV has its elites: " + elites);
            Mob elite = altar.mobs.stream().filter(m -> m.getCustomName() != null).findFirst().orElseThrow();
            h.assertTrue(elite.hasEffect(net.minecraft.world.effect.MobEffects.GLOWING), "an elite glows");
            Mob raised = net.minecraft.world.entity.EntityTypes.ZOMBIE.create(level, net.minecraft.world.entity.EntitySpawnReason.MOB_SUMMONED);
            raised.snapTo(altar.centre().x + 1, altar.centre().y, altar.centre().z + 1, 0, 0);
            level.addFreshEntity(raised);
            h.assertTrue(altar.mobs.contains(raised) && raised.entityTags().contains(Ritual.MOB_TAG), "a monster raised inside is the ritual's too");
        } finally {
            done(altar);
        }
        h.succeed();
    }

    /** Every group has a boss as its last wave (a placeholder until its real one registers). */
    private static void bosses(GameTestHelper h) {
        RitualAltarBlockEntity altar = circle(h, 1, Ritual.Group.PLAINS);
        try {
            ServerPlayer p = player(h, 8.5, 5, 10.5);
            for (Ritual.Group g : Ritual.Group.values()) {
                altar.setup(1, g);
                altar.begin(List.of(p));
                altar.countdown = 1;
                altar.serverTick();
                LivingEntity boss = boss(h, altar);
                h.assertTrue(boss.getMaxHealth() == Ritual.bossHealth(1, 1) && boss.entityTags().contains(Ritual.BOSS_TAG)
                        && boss.entityTags().contains(Ritual.MOB_TAG) && !altar.mobs.contains(boss) && altar.bar != null, "the boss of " + g.key());
                if (!RitualBosses.registered(g))
                    h.assertTrue(boss.getCustomName() != null, "the stand-in is named");
                altar.fail();
                h.assertTrue(!boss.isAlive() || boss.isRemoved(), "and goes when the ritual does");
            }
        } finally {
            done(altar);
        }
        h.succeed();
    }

    /** The reward tables name only items that exist, and every level gives its scroll, gems, metals and theme. */
    private static void rewards(GameTestHelper h) {
        for (String id : RitualRewards.allIds()) h.assertTrue(RitualRewards.exists(id), "a reward item exists: " + id);
        var random = net.minecraft.util.RandomSource.create(7);
        Item[] scrolls = {ExperienceScrolls.SCROLL.get(), ExperienceScrolls.SCROLL.get(), ExperienceScrolls.GREATER.get(), ExperienceScrolls.GREATER.get(),
                ExperienceScrolls.SUPERIOR.get()};
        for (int level = 1; level <= Ritual.LEVELS; level++)
            for (Ritual.Group g : Ritual.Group.values()) {
                List<ItemStack> loot = RitualRewards.roll(level, g, random);
                int lv = level;
                h.assertTrue(loot.getFirst().is(scrolls[level - 1]), "level " + level + " gives its scroll");
                String gem = level <= 3 ? "mechanical:rough_" : "mechanical:flawless_";
                h.assertTrue(loot.stream().anyMatch(s -> net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(s.getItem()).toString().startsWith(gem)), "level " + lv + " gems: " + gem);
                h.assertTrue(loot.stream().anyMatch(s -> RitualRewards.METALS.get(lv - 1).stream().anyMatch(r -> s.is(RitualRewards.item(r.id())))), "metals");
                h.assertTrue(loot.stream().anyMatch(s -> RitualRewards.THEME.get(g).stream().anyMatch(r -> s.is(RitualRewards.item(r.id())))), "theme of " + g.key());
                h.assertTrue(loot.size() <= RitualCacheBlockEntity.SIZE, "fits the cache");
            }
        h.succeed();
    }

    private static Item item(String path) {
        return RitualRewards.item(path);
    }

    private static boolean has(@org.jspecify.annotations.Nullable Container c, Item item) {
        if (c == null) return false;
        for (int i = 0; i < c.getContainerSize(); i++) if (c.getItem(i).is(item)) return true;
        return false;
    }

    private RitualTest() {}
}
