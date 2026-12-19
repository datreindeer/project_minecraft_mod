package com.mechanical.ritual.boss;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.ritual.Ritual;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.LivingEntity;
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
 * The Sun-Scoured King: health per level and party size, and he grows with the level; sealed (Level I) he neither walks nor
 * turns; Sand Burst throws a player in reach back once its tell is over; Burial roots the player still standing in the
 * circle, and lets them go after the solo hold. The player is a survival player outside the player list (RitualTest's),
 * made his target.
 */
@EventBusSubscriber(modid = MODID)
public final class SunKingTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new TreeMap<>(Map.of("sun_king_health", SunKingTest::health,
            "sun_king_sealed", SunKingTest::sealed, "sun_king_burst", SunKingTest::burst, "sun_king_burial", SunKingTest::burial));

    static void init(IEventBus modEventBus) {
        TESTS.forEach((name, fn) -> TEST_FUNCTIONS.register(name, () -> fn));
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : TESTS.keySet()) {
            Identifier id = Identifier.fromNamespaceAndPath(MODID, name);
            var env = event.registerEnvironment(id, new TestEnvironmentDefinition.AllOf(List.of()));
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), TestArea.of(env, 300, true)));
        }
    }

    private static SunScouredKing king(GameTestHelper h, int level) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.STONE);
        return (SunScouredKing) SunScouredKing.spawnForRitual(h.getLevel(), h.absoluteVec(new Vec3(8.5, 1, 8.5)), level, 1);
    }

    private static ServerPlayer player(GameTestHelper h, double x, double z) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(UUID.randomUUID(), "sun-king-test"), ClientInformation.createDefault());
        p.connection = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "sun-king-test-net")).connection;
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(h.absoluteVec(new Vec3(x, 1, z)));
        return p;
    }

    private static void health(GameTestHelper h) {
        float lastHeight = 0;
        for (int lvl = 1; lvl <= 5; lvl++) {
            for (int party : new int[] {1, 2}) { // 3+ at Level V passes vanilla's 1024 health cap (Ritual.bossHealth clamps it on merge)
                LivingEntity k = SunScouredKing.spawnForRitual(h.getLevel(), h.absoluteVec(new Vec3(8.5, 1, 8.5)), lvl, party);
                h.assertTrue(k.getMaxHealth() == Ritual.bossHealth(lvl, party) && k.getHealth() == k.getMaxHealth(),
                        "Level " + lvl + " for " + party + ": " + k.getMaxHealth());
                h.assertTrue(k.getBbHeight() > lastHeight, "he grows with the level: " + k.getBbHeight());
                if (party == 2) lastHeight = k.getBbHeight();
                k.discard();
            }
        }
        h.assertTrue(lastHeight >= 4.9F && lastHeight <= 5.1F, "Level V stands about five blocks: " + lastHeight);
        h.succeed();
    }

    private static void sealed(GameTestHelper h) {
        SunScouredKing k = king(h, 1);
        Vec3 at = k.position();
        float yaw = k.getYRot();
        ServerPlayer p = player(h, 13.5, 13.5);
        k.setTarget(p);
        h.runAfterDelay(80, () -> {
            h.assertTrue(k.position().distanceTo(at) < 0.05, "sealed, he does not walk: " + k.position().distanceTo(at));
            h.assertTrue(Math.abs(k.getYRot() - k.homeYaw()) < 0.5 && Math.abs(k.yBodyRot - k.homeYaw()) < 0.5, "nor turn: " + k.yBodyRot + " / spawned " + yaw);
            k.discard();
            h.succeed();
        });
    }

    private static void burst(GameTestHelper h) {
        SunScouredKing k = king(h, 1);
        ServerPlayer p = player(h, 8.5, 11.5); // 3 blocks south: in reach
        k.setTarget(p);
        k.begin(SunScouredKing.BURST_TELL, p);
        h.runAfterDelay(SunScouredKing.BURST_TELL_TICKS - 6, () ->
                h.assertTrue(p.getDeltaMovement().horizontalDistance() < 0.1, "nothing yet during the tell"));
        h.succeedWhen(() -> {
            Vec3 v = p.getDeltaMovement();
            h.assertTrue(v.z > 1.0 && v.y > 0.3, "thrown back, away from him: " + v);
            k.discard();
        });
    }

    private static void burial(GameTestHelper h) {
        SunScouredKing k = king(h, 4);
        ServerPlayer p = player(h, 8.5, 12.5);
        k.setTarget(p);
        k.begin(SunScouredKing.BURIAL_TELL, p);
        h.runAfterDelay(SunScouredKing.BURIAL_TELL_TICKS - 5, () -> h.assertTrue(!SunKingHazard.isRooted(p), "not before the circle closes"));
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(SunKingHazard.isRooted(p), "buried: rooted"))
                .thenExecute(() -> {
                    k.setNoAi(true);
                    h.assertTrue(p.getAttributeValue(net.minecraft.world.entity.ai.attributes.Attributes.MOVEMENT_SPEED) == 0, "cannot walk");
                    h.assertTrue(!h.getLevel().getEntitiesOfClass(SunKingHazard.class, p.getBoundingBox().inflate(1),
                            m -> m.kind() == SunKingHazard.MOUND && m.victim() == p).isEmpty(), "in a mound of sand");
                })
                .thenWaitUntil(() -> h.assertTrue(!SunKingHazard.isRooted(p), "alone, free again after the hold"))
                .thenExecute(k::discard)
                .thenSucceed();
    }

    private SunKingTest() {}
}
