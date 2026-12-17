package com.mechanical.hostile;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.Undead;

import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game tests for the Draugr (DraugrGoals): it climbs out of earth but not out of stone, its leap strikes, it is never a child,
 * the Brute's slam throws back, the Warrior's guard holds in front only, and a crawler is low and slow. */
@EventBusSubscriber(modid = MODID)
public final class DraugrTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new TreeMap<>(Map.of("draugr_emerges", DraugrTest::emerges,
            "draugr_leaps", DraugrTest::leaps, "draugr_grown", DraugrTest::grown, "draugr_brute", DraugrTest::brute, "draugr_warrior", DraugrTest::warrior, "draugr_crawler", DraugrTest::crawler));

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

    private static Zombie draugr(GameTestHelper h, Block floor, int x, int z) {
        return draugr(h, floor, x, z, Undead.ZombieLook.THRALL);
    }

    private static Zombie draugr(GameTestHelper h, Block floor, int x, int z, Undead.ZombieLook look) {
        for (int i = 0; i <= 12; i++) for (int k = 0; k <= 12; k++) {
            h.setBlock(i, 0, k, floor);
            h.setBlock(i, 6, k, Blocks.STONE); // shade
        }
        Zombie zombie = EntityTypes.ZOMBIE.create(h.getLevel(), EntitySpawnReason.COMMAND);
        do zombie.setUUID(UUID.randomUUID()); while (Undead.zombieLook(zombie) != look);
        Vec3 at = h.absoluteVec(new Vec3(x + 0.5, 1, z + 0.5));
        zombie.snapTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(zombie);
        return zombie;
    }

    private static void emerges(GameTestHelper h) {
        Zombie zombie = draugr(h, Blocks.DIRT, 6, 6);
        Vec3 at = zombie.position();
        h.assertTrue(zombie.getPose() == Pose.EMERGING, "comes up out of the dirt, pose " + zombie.getPose());
        h.runAfterDelay(30, () -> h.assertTrue(zombie.getPose() == Pose.EMERGING && zombie.position().distanceTo(at) < 0.1, "still climbing, in place"));
        h.runAfterDelay(60, () -> {
            h.assertTrue(zombie.getPose() != Pose.EMERGING, "out of the ground");
            zombie.discard();
            Zombie other = draugr(h, Blocks.STONE, 6, 6);
            h.assertTrue(other.getPose() == Pose.STANDING, "stone lets nothing through");
            h.succeed();
        });
    }

    private static void leaps(GameTestHelper h) {
        Zombie zombie = draugr(h, Blocks.STONE, 6, 3);
        IronGolem golem = golem(h, 7.5);
        boolean[] flew = {false};
        h.onEachTick(() -> {
            if (zombie.getPose() == Pose.LONG_JUMPING) flew[0] = true;
        });
        h.succeedWhen(() -> {
            h.assertTrue(flew[0], "it throws itself forward");
            h.assertTrue(golem.getHealth() < golem.getMaxHealth(), "and strikes");
            h.assertTrue(zombie.getPose() == Pose.STANDING, "then stands again, pose " + zombie.getPose());
        });
    }

    private static IronGolem golem(GameTestHelper h, double z) {
        IronGolem golem = EntityTypes.IRON_GOLEM.create(h.getLevel(), EntitySpawnReason.COMMAND);
        Vec3 at = h.absoluteVec(new Vec3(6.5, 1, z));
        golem.snapTo(at.x, at.y, at.z, 0, 0);
        golem.setNoAi(true);
        h.getLevel().addFreshEntity(golem);
        return golem;
    }

    private static void brute(GameTestHelper h) {
        Zombie zombie = draugr(h, Blocks.STONE, 6, 3, Undead.ZombieLook.BRUTE);
        IronGolem golem = golem(h, 6.0);
        zombie.setTarget(golem);
        golem.setOnGround(true); // without AI it never lands by itself, and who is in the air goes free
        boolean[] slammed = {false};
        h.onEachTick(() -> {
            if (zombie.getPose() != Pose.DIGGING || slammed[0]) return;
            slammed[0] = true;
            Vec3 thrown = golem.getDeltaMovement(); // syncVelocity is already sent and cleared here
            h.assertTrue(thrown.y > 0.2 && thrown.horizontalDistance() > 0.4, "everyone near is thrown back, " + thrown);
        });
        h.succeedWhen(() -> {
            h.assertTrue(slammed[0], "the fist comes down, pose " + zombie.getPose());
            h.assertTrue(golem.getHealth() < golem.getMaxHealth(), "and hurts");
            h.assertTrue(zombie.getMainHandItem().isEmpty(), "its hands are empty");
        });
    }

    private static void warrior(GameTestHelper h) {
        Zombie zombie = draugr(h, Blocks.STONE, 6, 6, Undead.ZombieLook.WARRIOR);
        zombie.setNoAi(true); // stands where it is put, facing +z
        IronGolem front = golem(h, 9.5), back = golem(h, 3.5);
        zombie.setTarget(front);
        float full = zombie.getHealth();
        ServerLevel level = h.getLevel();
        zombie.hurtServer(level, level.damageSources().mobAttack(front), 4);
        h.assertTrue(zombie.getHealth() == full, "the shield takes it");
        zombie.hurtServer(level, level.damageSources().mobAttack(back), 4);
        float after = zombie.getHealth();
        h.assertTrue(after < full, "not from behind");
        h.runAfterDelay(25, () -> {
            float now = zombie.getHealth(); // other tests change the hour and the weather meanwhile
            front.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.IRON_AXE));
            zombie.hurtServer(level, level.damageSources().mobAttack(front), 4);
            h.assertTrue(zombie.getHealth() == now, "the axe's blow goes into the shield, health " + full + " > " + after + " > " + now + " > " + zombie.getHealth() + ", pose " + zombie.getPose() + ", target " + zombie.getTarget());
            zombie.hurtServer(level, level.damageSources().mobAttack(front), 4);
            h.assertTrue(zombie.getHealth() < now, "and breaks the guard");
            h.succeed();
        });
    }

    private static void crawler(GameTestHelper h) {
        Zombie zombie = draugr(h, Blocks.STONE, 6, 6);
        double speed = zombie.getAttributeValue(Attributes.MOVEMENT_SPEED);
        DraugrGoals.crawl(zombie);
        h.assertTrue(zombie.getBbHeight() < 0.8F, "low, " + zombie.getBbHeight());
        h.assertTrue(zombie.getAttributeValue(Attributes.MOVEMENT_SPEED) < speed * 0.7, "slow");
        zombie.setTarget(golem(h, 8.5));
        h.runAfterDelay(80, () -> {
            h.assertTrue(zombie.getPose() == Pose.SITTING, "it never stands up again, pose " + zombie.getPose());
            h.succeed();
        });
    }

    private static void grown(GameTestHelper h) {
        for (var type : List.of(EntityTypes.ZOMBIE, EntityTypes.HUSK, EntityTypes.DROWNED, EntityTypes.ZOMBIE_VILLAGER)) {
            Zombie zombie = type.create(h.getLevel(), EntitySpawnReason.COMMAND);
            zombie.setBaby(true);
            h.assertFalse(zombie.isBaby(), type + " has no young");
        }
        var piglin = EntityTypes.ZOMBIFIED_PIGLIN.create(h.getLevel(), EntitySpawnReason.COMMAND);
        piglin.setBaby(true);
        h.assertTrue(piglin.isBaby(), "piglins do");
        h.succeed();
    }

    private DraugrTest() {}
}
