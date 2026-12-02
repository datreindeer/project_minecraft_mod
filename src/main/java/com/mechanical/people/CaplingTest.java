package com.mechanical.people;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.Foraging;
import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.animal.cow.Cow;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * capling_basics: a Capling takes a flower (hearts, happy, one flower used), is immune to Poison, and a Spore Cap bursts
 * under a cow into a poison cloud that spares it. capling_life: it eats a wild mushroom and sows a Spore Cap.
 * capling_flee: it runs from a zombie. capling_flock: hit one (by a mob), the whole flock runs away, nobody turns on the attacker.
 */
@EventBusSubscriber(modid = MODID)
public final class CaplingTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"capling_basics", "capling_life", "capling_flee", "capling_flock"};

    static {
        TEST_FUNCTIONS.register(TESTS[0], () -> CaplingTest::basics);
        TEST_FUNCTIONS.register(TESTS[1], () -> CaplingTest::life);
        TEST_FUNCTIONS.register(TESTS[2], () -> CaplingTest::flee);
        TEST_FUNCTIONS.register(TESTS[3], () -> CaplingTest::flock);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : TESTS) {
            var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, name), new TestEnvironmentDefinition.AllOf(List.of()));
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, name));
            event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, name.equals(TESTS[1]) ? 3000 : 1200, true)));
        }
    }

    private static void floor(GameTestHelper h) {
        for (int x = -12; x <= 28; x++)
            for (int z = -12; z <= 28; z++) {
                h.setBlock(x, 0, z, Blocks.STONE);
                h.setBlock(x, 1, z, Blocks.GRASS_BLOCK);
            }
    }

    private static Capling capling(GameTestHelper h, int x, int z, boolean ai) {
        Capling c = Caplings.CAPLING.get().create(h.getLevel(), EntitySpawnReason.TRIGGERED);
        BlockPos at = h.absolutePos(new BlockPos(x, 2, z));
        c.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        c.setNoAi(!ai);
        c.setPersistenceRequired();
        h.getLevel().addFreshEntity(c);
        return c;
    }

    private static void basics(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        Capling c = capling(h, 3, 3, false);
        h.assertTrue(c.variant() >= 0 && c.variant() < Capling.VARIANTS, "a cap colour");
        h.assertFalse(c.addEffect(new MobEffectInstance(MobEffects.POISON, 100)), "immune to Poison");
        h.assertTrue(c.addEffect(new MobEffectInstance(MobEffects.SPEED, 100)), "but not to everything");

        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.POPPY, 2));
        h.assertFalse(c.happy(), "not happy yet");
        h.assertTrue(c.interact(p, InteractionHand.MAIN_HAND, c.position()).consumesAction(), "the flower is taken");
        h.assertTrue(c.happy(), "happy with a flower");
        h.assertTrue(p.getItemInHand(InteractionHand.MAIN_HAND).getCount() == 1, "one flower used");
        Tribe caplings = Tribe.of(Tribe.CAPLINGS);
        h.assertTrue(caplings.temperament == Tribe.Temperament.PEACEFUL && caplings.specialty == Tribe.Specialty.GATHERERS, "the Capling tribe id hashes to peaceful gatherers");
        h.assertTrue(caplings.reputation(p) == caplings.temperament.start + Tribe.GIFT, "a flower raises standing: " + caplings.reputation(p));
        h.assertTrue(caplings.trades(p), "friends trade");
        h.assertTrue(c.getOffers().size() > 10 && c.getOffers().stream().noneMatch(o -> o.getResult().isEmpty()), "berries, mushrooms and fruit on offer: " + c.getOffers().size());
        int rep = caplings.reputation(p);
        c.hurtServer(level, level.damageSources().playerAttack(p), 1.0F);
        h.assertTrue(caplings.reputation(p) == rep + Tribe.HIT, "a blow lowers standing: " + caplings.reputation(p));
        p.setItemInHand(InteractionHand.MAIN_HAND, new ItemStack(Items.STONE));
        c.interact(p, InteractionHand.MAIN_HAND, c.position());
        h.assertTrue(p.getItemInHand(InteractionHand.MAIN_HAND).is(Items.STONE), "a stone is no gift");

        // a Spore Cap under a cow: it bursts and poisons the cow, not the Capling next to it
        BlockPos cap = h.absolutePos(new BlockPos(8, 2, 8));
        level.setBlock(cap, Caplings.SPORE_CAP.get().defaultBlockState(), 3);
        Capling safe = capling(h, 8, 9, false);
        Cow cow = EntityTypes.COW.create(level, EntitySpawnReason.TRIGGERED);
        cow.snapTo(cap.getX() + 0.5, cap.getY(), cap.getZ() + 0.5, 0, 0);
        level.addFreshEntity(cow);
        h.succeedWhen(() -> {
            h.assertTrue(!level.getBlockState(cap).is(Caplings.SPORE_CAP.get()), "the cap burst when stepped on");
            h.assertTrue(cow.hasEffect(MobEffects.POISON), "the cow is poisoned");
            h.assertFalse(safe.hasEffect(MobEffects.POISON), "the Capling is not");
        });
    }

    private static void life(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        BlockPos mushroom = h.absolutePos(new BlockPos(5, 2, 5));
        level.setBlock(mushroom, Foraging.MUSHROOM_BLOCKS.get("chanterelle").get().defaultBlockState(), 3);
        Capling c = capling(h, 8, 8, true);
        h.succeedWhen(() -> {
            h.assertTrue(level.getBlockState(mushroom).isAir(), "the mushroom was eaten; capling " + c.isAlive() + " " + c.position() + " vs " + mushroom + " block " + level.getBlockState(mushroom) + " goals " + c.goalSelector.getAvailableGoals().stream().filter(g -> g.isRunning()).map(g -> g.getGoal().getClass().getSimpleName()).toList());
            boolean planted = false;
            for (BlockPos p : BlockPos.betweenClosed(mushroom.offset(-9, -1, -9), mushroom.offset(9, 1, 9)))
                planted |= level.getBlockState(p).is(Caplings.SPORE_CAP.get());
            h.assertTrue(planted, "a Spore Cap was planted");
        });
    }

    private static void flee(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        Capling c = capling(h, 8, 8, true);
        Zombie z = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        z.snapTo(c.getX() + 4, c.getY(), c.getZ(), 0, 0);
        z.setNoAi(true);
        z.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100000)); // no sun to burn it away mid-test
        z.setPersistenceRequired();
        level.addFreshEntity(z);
        Vec3 start = c.position();
        h.succeedWhen(() -> h.assertTrue(c.distanceTo(z) > 7.0F || c.position().distanceTo(start) > 4.0, "it ran from the zombie: " + c.distanceTo(z)));
    }

    private static void flock(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        Capling hit = capling(h, 8, 8, true), a = capling(h, 10, 8, true), b = capling(h, 8, 11, true);
        Capling far = capling(h, 8, 27, false); // out of the flock's reach
        Zombie z = EntityTypes.ZOMBIE.create(level, EntitySpawnReason.TRIGGERED);
        z.snapTo(hit.getX() - 3, hit.getY(), hit.getZ(), 0, 0);
        z.setNoAi(true);
        z.addEffect(new MobEffectInstance(MobEffects.FIRE_RESISTANCE, 100000));
        z.setPersistenceRequired();
        level.addFreshEntity(z);
        Vec3 sa = a.position(), sb = b.position(), sf = far.position();
        h.runAfterDelay(2, () -> hit.hurtServer(level, level.damageSources().mobAttack(z), 1.0F));
        h.succeedWhen(() -> {
            h.assertTrue(a.position().distanceTo(sa) > 4.0 && b.position().distanceTo(sb) > 4.0, "the flock ran");
            h.assertTrue(a.distanceTo(z) > 7.0F && b.distanceTo(z) > 7.0F, "away from the attacker");
            h.assertTrue(hit.getTarget() == null && a.getTarget() == null, "nobody turned hostile");
            h.assertTrue(far.position().distanceTo(sf) < 0.5, "a Capling far off was not scared");
        });
    }

    private CaplingTest() {}
}
