package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.people.Wizard;
import com.mechanical.people.Wizards;
import com.mechanical.wildlife.mountain.MountainFauna;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * town_guard_tactics: a guard goes for a hyena that has touched nobody, shooting it from afar, turns on a monster that comes
 * closer and draws his sword; two guards share out two foes; arrows fly past townsfolk.
 * town_defence: a bowman backs away from a Mushroom Man at his feet; a villager hurt by a beast that is no monster brings the
 * guard down on it; an alarm turns out reserves once. wizard_close: a Wizard burns a monster standing right by him.
 * town_walking: people do not climb vines; the mod's partial blocks are not walked through.
 */
@EventBusSubscriber(modid = MODID)
public final class TownAlarmTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("town_defence", () -> TownAlarmTest::defence);
        TEST_FUNCTIONS.register("town_guard_tactics", () -> TownAlarmTest::tactics);
        TEST_FUNCTIONS.register("wizard_close", () -> TownAlarmTest::close);
        TEST_FUNCTIONS.register("town_walking", () -> TownAlarmTest::walking);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : List.of("town_defence", "town_guard_tactics", "wizard_close", "town_walking")) {
            Identifier id = Identifier.fromNamespaceAndPath(MODID, name);
            var env = event.registerEnvironment(id, new TestEnvironmentDefinition.AllOf(List.of()));
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id), TestArea.of(env, 1200, true)));
        }
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 30; x++)
            for (int z = 0; z <= 30; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    /** A villager does not climb a vine, and the path finder sees the mod's furniture as in the way. */
    private static void walking(GameTestHelper h) {
        floor(h);
        h.setBlock(5, 1, 4, Blocks.STONE);
        h.setBlock(5, 1, 5, Blocks.VINE.defaultBlockState().setValue(net.minecraft.world.level.block.VineBlock.NORTH, true));
        var villager = h.spawnWithNoFreeWill(EntityTypes.VILLAGER, 5, 1, 5);
        h.assertTrue(!villager.onClimbable(), "a villager does not climb");
        var brazier = com.mechanical.capital.CapitalBlocks.BRAZIER.get().defaultBlockState();
        h.assertTrue(!brazier.isPathfindable(net.minecraft.world.level.pathfinder.PathComputationType.LAND), "a brazier is in the way");
        h.succeed();
    }

    private static void defence(GameTestHelper h) {
        floor(h);
        TownGuard g = h.spawn(TownFolk.GUARD.get(), new BlockPos(15, 1, 15));
        g.setup(g.blockPosition(), true);
        var burster = dummy(h, com.mechanical.wildlife.night.NightFauna.MUSHROOM_MAN.get(), 17, 15);
        h.startSequence().thenWaitUntil(() -> h.assertTrue(g.distanceTo(burster) > 6, "the bowman backs off: " + g.distanceTo(burster) + " " + g.getTarget() + " " + g.getMainHandItem())).thenExecute(() -> {
            burster.discard();
            g.setTarget(null);
            var cow = h.spawn(EntityTypes.COW, new BlockPos(5, 1, 5));
            var villager = h.spawn(EntityTypes.VILLAGER, new BlockPos(6, 1, 5));
            villager.hurtServer(h.getLevel(), h.getLevel().damageSources().mobAttack(cow), 1);
            h.assertTrue(g.getTarget() == cow, "the guard answers a hurt villager: " + g.getTarget());
            UUID town = UUID.randomUUID();
            BlockPos at = h.absolutePos(new BlockPos(15, 1, 15));
            h.assertTrue(TownAlarm.raise(h.getLevel(), town, at, cow), "the alarm is raised");
            int guards = h.getLevel().getEntitiesOfClass(TownGuard.class, new net.minecraft.world.phys.AABB(at).inflate(16)).size();
            h.assertTrue(guards > 1, "reserves turn out: " + guards);
            h.assertFalse(TownAlarm.raise(h.getLevel(), town, at, cow), "no second alarm while the first holds");
        }).thenSucceed();
    }

    /** A foe that stands still and does not die. */
    private static <T extends Mob> T dummy(GameTestHelper h, EntityType<T> type, int x, int z) {
        T m = h.spawn(type, new BlockPos(x, 1, z));
        m.setNoAi(true);
        m.getAttribute(Attributes.MAX_HEALTH).setBaseValue(1000);
        m.setHealth(1000);
        return m;
    }

    private static void tactics(GameTestHelper h) {
        floor(h);
        TownGuard g = h.spawn(TownFolk.GUARD.get(), new BlockPos(8, 1, 15));
        g.setup(g.blockPosition(), false);
        var villager = h.spawnWithNoFreeWill(EntityTypes.VILLAGER, 12, 1, 15);
        var hyena = dummy(h, MountainFauna.CAVE_HYENA.get(), 21, 15);
        Mob[] husk = new Mob[1];
        TownGuard[] mate = new TownGuard[1];
        h.startSequence().thenWaitUntil(() -> {
            h.assertTrue(g.getTarget() == hyena && g.bowman(), "he shoots at the hyena: " + g.getTarget() + " " + g.getMainHandItem());
            h.assertTrue(hyena.getHealth() < hyena.getMaxHealth(), "and hits it, past the villager");
        }).thenExecute(() -> {
            h.assertTrue(villager.getHealth() == villager.getMaxHealth(), "the villager in the way is unhurt");
            BlockPos at = h.relativePos(g.blockPosition());
            husk[0] = dummy(h, EntityTypes.HUSK, at.getX(), at.getZ() + 2);
        }).thenWaitUntil(() -> h.assertTrue(g.getTarget() == husk[0] && !g.ranged() && husk[0].getHealth() < husk[0].getMaxHealth(),
                "he turns on the closer husk with his sword: " + g.getTarget() + " " + g.getMainHandItem())).thenExecute(() -> {
            mate[0] = h.spawn(TownFolk.GUARD.get(), new BlockPos(15, 1, 15));
            mate[0].setup(mate[0].blockPosition(), false);
        }).thenWaitUntil(() -> h.assertTrue(g.getTarget() == husk[0] && mate[0].getTarget() == hyena, "they share out the foes: " + mate[0].getTarget()))
                .thenSucceed();
    }

    private static void close(GameTestHelper h) {
        floor(h);
        Wizard w = h.spawn(Wizards.WIZARD.get(), new BlockPos(15, 1, 15));
        var husk = h.spawn(EntityTypes.HUSK, new BlockPos(16, 1, 15));
        husk.setNoAi(true);
        h.succeedWhen(() -> h.assertTrue(w.isAlive() && (husk.getHealth() < husk.getMaxHealth() || !husk.isAlive()), "the Wizard burns a close monster"));
    }
}
