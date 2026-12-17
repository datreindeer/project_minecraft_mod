package com.mechanical.hostile;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import java.util.function.Consumer;

import com.mechanical.Butchery;
import com.mechanical.CarcassEntity;
import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.entity.monster.Phantom;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game tests for the Mother Phantom: she never despawns; her brood hatches, is made whole again up to its cap,
 * does not burn at noon and burns once she is dead, and she leaves a body
 * with the fang; a fang strikes what she spits at, never her own; a stoop strikes what stands on the spot, and lands her on the
 * ground when it has moved, from where she takes off again. An Iron Golem stands in for the player.
 */
@EventBusSubscriber(modid = MODID)
public final class MotherPhantomTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new TreeMap<>(Map.of("mother_phantom_brood", MotherPhantomTest::brood,
            "mother_phantom_fang", MotherPhantomTest::fang, "mother_phantom_stoop_hits", MotherPhantomTest::stoopHits,
            "mother_phantom_stoop_misses", MotherPhantomTest::stoopMisses));

    static void init(IEventBus modEventBus) {
        TESTS.forEach((name, fn) -> TEST_FUNCTIONS.register(name, () -> fn));
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : TESTS.keySet()) { // one environment each: they run one after another, so no Mother finds another's brood
            Identifier id = Identifier.fromNamespaceAndPath(MODID, name);
            var env = event.registerEnvironment(id, new TestEnvironmentDefinition.AllOf(List.of()));
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), TestArea.of(env, 400, true)));
        }
    }

    private static MotherPhantom mother(GameTestHelper h, Vec3 rel) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.STONE);
        MotherPhantom m = HostileMobs.MOTHER_PHANTOM.get().create(h.getLevel(), EntitySpawnReason.COMMAND);
        Vec3 at = h.absoluteVec(rel);
        m.snapTo(at.x, at.y, at.z, 0, 0);
        h.getLevel().addFreshEntity(m);
        return m;
    }

    private static IronGolem golem(GameTestHelper h, Vec3 rel) {
        IronGolem g = EntityTypes.IRON_GOLEM.create(h.getLevel(), EntitySpawnReason.COMMAND);
        Vec3 at = h.absoluteVec(rel);
        g.snapTo(at.x, at.y, at.z, 0, 0);
        g.setNoAi(true);
        h.getLevel().addFreshEntity(g);
        return g;
    }

    private static void brood(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        MotherPhantom m = mother(h, new Vec3(8.5, 10, 8.5));
        h.assertTrue(HostileMobs.far(1000, 0) && !HostileMobs.far(700, 700), "only 1000 blocks from the middle and further");
        h.runAfterDelay(100, () -> { // noon, open sky: a phantom of the night would burn by now
            List<Phantom> brood = m.brood();
            h.assertTrue(brood.size() >= MotherPhantom.BROOD_MIN && brood.size() <= MotherPhantom.BROOD_MAX, "a brood of 6-8: " + brood.size());
            h.assertTrue(brood.stream().noneMatch(Phantom::isOnFire), "they do not burn while she lives");
            h.assertTrue(m.requiresCustomPersistence(), "she never despawns");
            brood.forEach(Phantom::discard);
            m.hatchOne(level);
            h.assertTrue(m.brood().size() == 1, "a new one hatches: " + m.brood().size());
            for (int i = 0; i < 20; i++) m.hatchOne(level);
            brood = m.brood();
            h.assertTrue(brood.size() == MotherPhantom.BROOD_MAX, "never more than the cap: " + brood.size());
            m.kill(level);
            h.assertTrue(brood.stream().allMatch(p -> p.isOnFire() && !MotherPhantom.isBrood(p)), "they catch fire when she dies");
            h.assertTrue(Butchery.yieldFor(m.getType()).inner().stream().anyMatch(e -> e.item().get() == HostileMobs.MOTHERS_FANG.get() && e.chance() == 1),
                    "her body always gives the fang");
            for (var always : List.of(com.mechanical.people.MagicGoods.PHANTOM_EYE, com.mechanical.people.MagicGoods.RUNE_OF_BROOD))
                h.assertTrue(Butchery.yieldFor(m.getType()).inner().stream().anyMatch(e -> e.item().get() == always.get() && e.chance() == 1), "and always " + always.getId());
            h.succeedWhen(() -> h.assertTrue(!level.getEntitiesOfClass(CarcassEntity.class, new AABB(m.blockPosition()).inflate(24)).isEmpty(), "she leaves a body"));
        });
    }

    private static void fang(GameTestHelper h) {
        MotherPhantom m = mother(h, new Vec3(8.5, 8, 3.5));
        m.setNoAi(true);
        IronGolem g = golem(h, new Vec3(8.5, 1, 12.5));
        Phantom own = EntityTypes.PHANTOM.create(h.getLevel(), EntitySpawnReason.COMMAND);
        h.assertTrue(!m.spitFang(h.getLevel(), g).canHitEntity(own), "her own kind is never hit");
        for (int i = 0; i < 4; i++) m.spitFang(h.getLevel(), g);
        h.succeedWhen(() -> h.assertTrue(g.getHealth() < g.getMaxHealth(), "a fang strikes"));
    }

    /** Her stoop at a golem, which steps aside (or not) once the aim is locked. */
    private static MotherPhantom stoop(GameTestHelper h, IronGolem g) {
        MotherPhantom m = mother(h, new Vec3(8.5, 9, 2.5));
        m.setTarget(g);
        m.setAction(MotherPhantom.WARN);
        return m;
    }

    private static void stoopHits(GameTestHelper h) {
        IronGolem g = golem(h, new Vec3(8.5, 1, 11.5));
        stoop(h, g);
        h.succeedWhen(() -> h.assertTrue(g.getMaxHealth() - g.getHealth() >= 8, "the stoop strikes hard: " + g.getHealth()));
    }

    private static void stoopMisses(GameTestHelper h) {
        IronGolem g = golem(h, new Vec3(8.5, 1, 11.5));
        MotherPhantom m = stoop(h, g);
        h.runAfterDelay(MotherPhantom.WARN_TICKS - 3, () -> g.snapTo(g.getX() + 7, g.getY(), g.getZ(), 0, 0));
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(m.action() == MotherPhantom.GROUNDED, "she lands after a miss"))
                .thenExecute(() -> h.assertTrue(m.getY() < h.absolutePos(new BlockPos(0, 3, 0)).getY(), "on the ground, in a sword's reach"))
                .thenWaitUntil(() -> h.assertTrue(m.action() == MotherPhantom.FLY && m.getY() > h.absolutePos(new BlockPos(0, 4, 0)).getY(), "and takes off again"))
                .thenSucceed();
    }

    private MotherPhantomTest() {}
}
