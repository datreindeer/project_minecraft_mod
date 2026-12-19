package com.mechanical.ritual.boss;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.ritual.Ritual;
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
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.pig.Pig;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The Rootmother: her health is the ritual's for each level and group; rooted (Level I) she never moves; a snare snaps
 * shut on whoever stands in it and holds them, then lets go; her Bloom heals her, unless the Root-Heart is struck while
 * open, which ends it and stuns her. All on a stone floor at relative y 1, she stands at 8, 2, 8.
 */
@EventBusSubscriber(modid = MODID)
public final class RootmotherTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"rootmother_health", "rootmother_rooted", "rootmother_snare", "rootmother_bloom", "rootmother_bloom_cut"};

    static {
        TEST_FUNCTIONS.register("rootmother_health", () -> RootmotherTest::health);
        TEST_FUNCTIONS.register("rootmother_rooted", () -> RootmotherTest::rooted);
        TEST_FUNCTIONS.register("rootmother_snare", () -> RootmotherTest::snare);
        TEST_FUNCTIONS.register("rootmother_bloom", () -> RootmotherTest::bloom);
        TEST_FUNCTIONS.register("rootmother_bloom_cut", () -> RootmotherTest::bloomCut);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "rootmother"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 200, true)));
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(new BlockPos(x, 1, z), Blocks.STONE);
    }

    private static Rootmother spawn(GameTestHelper h, int level, int participants) {
        return (Rootmother) Rootmother.spawnForRitual(h.getLevel(), h.absoluteVec(new Vec3(8.5, 2, 8.5)), level, participants);
    }

    /** A survival player outside the player list whose packets go nowhere (as RitualTest's). */
    private static ServerPlayer player(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "rootmother-test"), ClientInformation.createDefault());
        p.connection = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "rootmother-test-net")).connection;
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(h.absoluteVec(new Vec3(2.5, 2, 2.5)));
        return p;
    }

    private static void health(GameTestHelper h) {
        floor(h);
        double last = 0;
        for (int level = 1; level <= Ritual.LEVELS; level++) {
            for (int n = 1; n <= 3; n++) {
                Rootmother m = spawn(h, level, n);
                h.assertTrue(m.getMaxHealth() == Ritual.bossHealth(level, n) && m.getHealth() == m.getMaxHealth(),
                        "level " + level + ", " + n + " fighters: " + m.getMaxHealth() + " health, want " + Ritual.bossHealth(level, n));
                h.assertTrue(m.ritualLevel() == level && m.walks() == (level >= 4), "level " + level + " walks only from IV");
                double scale = m.getAttributeValue(Attributes.SCALE);
                h.assertTrue(n > 1 || scale > last, "she grows with the level: " + scale);
                last = scale;
                m.discard();
            }
        }
        h.assertTrue(Math.abs(last - 2.6) < 1.0E-6, "2.6 times at Level V: " + last);
        h.succeed();
    }

    private static void rooted(GameTestHelper h) {
        floor(h);
        Rootmother m = spawn(h, 1, 1);
        ArmorStand stand = EntityTypes.ARMOR_STAND.create(h.getLevel(), EntitySpawnReason.MOB_SUMMONED);
        stand.snapTo(h.absoluteVec(new Vec3(14.5, 2, 14.5)));
        h.getLevel().addFreshEntity(stand);
        m.setTarget(stand);
        Vec3 at = m.position();
        h.runAfterDelay(100, () -> {
            h.assertTrue(Math.hypot(m.getX() - at.x, m.getZ() - at.z) < 1.0E-3, "rooted at Level I: moved " + m.position().subtract(at));
            h.assertTrue(m.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0, "no speed at Level I");
            m.discard();
            stand.discard();
            h.succeed();
        });
    }

    private static void snare(GameTestHelper h) {
        floor(h);
        Pig pig = EntityTypes.PIG.create(h.getLevel(), EntitySpawnReason.MOB_SUMMONED);
        pig.snapTo(h.absoluteVec(new Vec3(4.5, 2, 4.5)));
        pig.setNoAi(true);
        h.getLevel().addFreshEntity(pig);
        double speed = pig.getAttributeValue(Attributes.MOVEMENT_SPEED);
        RootmotherRoot.spawn(h.getLevel(), null, h.absolutePos(new BlockPos(4, 2, 4)), RootmotherRoot.SNARE, 0);
        h.runAfterDelay(RootmotherRoot.SNARE_TELL - 5, () -> h.assertTrue(pig.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed, "free while the snare only glows"));
        h.runAfterDelay(RootmotherRoot.SNARE_TELL + 3, () -> h.assertTrue(pig.getAttributeValue(Attributes.MOVEMENT_SPEED) == 0
                && pig.getAttributeValue(Attributes.JUMP_STRENGTH) == 0, "held fast once it snaps"));
        h.runAfterDelay(RootmotherRoot.SNARE_TELL + RootmotherRoot.SNARE_HOLD + 3, () -> {
            h.assertTrue(pig.getAttributeValue(Attributes.MOVEMENT_SPEED) == speed, "and let go after");
            pig.discard();
            h.succeed();
        });
    }

    private static Rootmother blooming(GameTestHelper h) {
        floor(h);
        Rootmother m = spawn(h, 5, 1);
        m.setHealth(m.getMaxHealth() / 4);
        m.startBloom(h.getLevel());
        h.assertTrue(m.blooming() && m.hearts.size() == 1, "solo: one Root-Heart");
        return m;
    }

    private static void bloom(GameTestHelper h) {
        Rootmother m = blooming(h);
        float before = m.getHealth();
        h.runAfterDelay(45, () -> {
            h.assertTrue(m.getHealth() > before + 1, "her spores heal her: " + before + " -> " + m.getHealth());
            m.discard();
            h.succeed();
        });
    }

    private static void bloomCut(GameTestHelper h) {
        Rootmother m = blooming(h);
        RootmotherHeart heart = m.hearts.get(0);
        ServerPlayer p = player(h);
        h.runAfterDelay(2, () -> {
            h.assertTrue(heart.open(), "open at first");
            h.assertTrue(heart.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 4), "struck while open");
            h.assertTrue(m.action() == Rootmother.STUNNED && m.hearts.isEmpty() && heart.isRemoved(), "the heart bursts, she is stunned");
        });
        h.runAfterDelay(4, () -> {
            float cut = m.getHealth();
            h.runAfterDelay(45, () -> {
                h.assertTrue(m.getHealth() <= cut, "no more healing: " + cut + " -> " + m.getHealth());
                m.discard();
                h.succeed();
            });
        });
    }

    private RootmotherTest() {}
}
