package com.mechanical.hostile;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import com.mechanical.Sanity;
import com.mechanical.TestArea;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game tests for the night's magic (NightMagic): what each of the four does that no other monster does. */
@EventBusSubscriber(modid = MODID)
public final class NightMagicTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new TreeMap<>(Map.of("night_magic_necromancer", NightMagicTest::necromancer,
            "night_magic_runic", NightMagicTest::runic, "night_magic_mara", NightMagicTest::mara, "night_magic_gast", NightMagicTest::gast));

    static void init(IEventBus modEventBus) {
        TESTS.forEach((name, fn) -> TEST_FUNCTIONS.register(name, () -> fn));
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : TESTS.keySet()) {
            Identifier id = Identifier.fromNamespaceAndPath(MODID, name);
            var env = event.registerEnvironment(id, new TestEnvironmentDefinition.AllOf(List.of()));
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), TestArea.of(env, 400, true)));
        }
    }

    private static void room(GameTestHelper h) {
        for (int i = 0; i <= 12; i++) for (int k = 0; k <= 12; k++) {
            h.setBlock(i, 0, k, Blocks.STONE);
            h.setBlock(i, 7, k, Blocks.STONE); // shade
        }
    }

    private static <T extends Mob> T put(GameTestHelper h, EntityType<T> type, double x, double z) {
        T mob = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
        Vec3 at = h.absoluteVec(new Vec3(x, 1, z));
        mob.snapTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(mob);
        return mob;
    }

    private static IronGolem prey(GameTestHelper h, double x, double z) {
        IronGolem golem = put(h, EntityTypes.IRON_GOLEM, x, z);
        golem.setNoAi(true);
        return golem;
    }

    private static List<Zombie> raised(Necromancer by) {
        return by.level().getEntitiesOfClass(Zombie.class, by.getBoundingBox().inflate(24), z -> z.entityTags().contains(Necromancer.BOUND + by.getUUID()));
    }

    private static void necromancer(GameTestHelper h) {
        room(h);
        IronGolem golem = prey(h, 6.5, 10.5);
        Necromancer necromancer = put(h, NightMagic.NECROMANCER.get(), 6.5, 1.5);
        necromancer.setTarget(golem);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(raised(necromancer).size() == Necromancer.MOST, "it calls the dead"))
                .thenWaitUntil(() -> h.assertTrue(golem.getHealth() < golem.getMaxHealth(), "the prey is hurt"))
                .thenExecute(() -> necromancer.kill(h.getLevel()))
                .thenWaitUntil(() -> h.assertTrue(raised(necromancer).isEmpty(), "and they fall with it")).thenSucceed();
    }

    private static void runic(GameTestHelper h) {
        room(h);
        IronGolem golem = prey(h, 6.5, 10.5);
        RunicDraugr draugr = put(h, NightMagic.RUNIC_DRAUGR.get(), 6.5, 2.5);
        draugr.setTarget(golem);
        h.succeedWhen(() -> {
            h.assertTrue(golem.hasEffect(MobEffects.SLOWNESS), "his rune bursts on the prey");
            h.assertTrue(golem.getHealth() < golem.getMaxHealth(), "and hurts");
        });
    }

    private static void mara(GameTestHelper h) {
        room(h);
        Mara mara = put(h, NightMagic.MARA.get(), 6.5, 6.5);
        Player player = h.makeMockPlayer(GameType.SURVIVAL);
        player.snapTo(h.absoluteVec(new Vec3(6.5, 1, 4.5)));
        player.setYRot(0); // facing her
        Vec3 before = mara.position();
        h.runAfterDelay(5, () -> {
            mara.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(player), 3);
            h.assertTrue(mara.position().distanceTo(before) > 1.5, "struck, she is somewhere else");
            h.assertTrue(mara.position().z < player.position().z, "behind you");
            float calm = Sanity.of(player);
            Mara.nightmare(player);
            h.assertTrue(Sanity.of(player) == calm - Mara.NIGHTMARE && player.hasEffect(MobEffects.DARKNESS), "a sleeper wakes to her");
            h.succeed();
        });
    }

    private static void gast(GameTestHelper h) {
        room(h);
        for (int i = 0; i <= 12; i++) for (int y = 1; y < 7; y++) h.setBlock(i, y, 5, Blocks.STONE);
        IronGolem golem = prey(h, 6.5, 8.5);
        Gast gast = put(h, NightMagic.GAST.get(), 6.5, 1.5);
        boolean[] screamed = {false};
        h.onEachTick(() -> {
            if (gast.getTarget() == null) gast.setTarget(golem);
            screamed[0] |= gast.getPose() == Pose.ROARING;
        });
        h.succeedWhen(() -> {
            h.assertTrue(golem.getHealth() < golem.getMaxHealth(), "no wall stops it");
            h.assertTrue(screamed[0] && golem.hasEffect(MobEffects.SLOWNESS), "its scream slows");
        });
    }

    private NightMagicTest() {}
}
