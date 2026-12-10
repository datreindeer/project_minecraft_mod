package com.mechanical.capital;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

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
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.Mob;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * capital_no_monsters_guard: CapitalNoMonsters stops a naturally spawned zombie in the middle, just inside the wall line and deep
 * under the city, lets it be just outside the walls, and leaves /summon, plain creation, a cow and a commoner alone.
 */
@EventBusSubscriber(modid = MODID)
public final class CapitalNoMonstersTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> GUARD = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "capital_no_monsters_guard"));

    static {
        TEST_FUNCTIONS.register("capital_no_monsters_guard", () -> CapitalNoMonstersTest::guard);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "capital_no_monsters"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(GUARD.identifier(), new FunctionGameTestInstance(GUARD, TestArea.of(env, 20, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    /** A fresh mob of this type at centre + (dx, y, dz), finalized with reason (null: never finalized). */
    private static Mob mob(ServerLevel level, EntityType<? extends Mob> type, BlockPos centre, int dx, int y, int dz, EntitySpawnReason reason) {
        Mob m = type.create(level, reason == null ? EntitySpawnReason.TRIGGERED : reason);
        m.setPos(centre.getX() + dx + 0.5, y, centre.getZ() + dz + 0.5);
        if (reason != null) m.finalizeSpawn(level, level.getCurrentDifficultyAt(m.blockPosition()), reason, null);
        return m;
    }

    private static void guard(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos c = h.absolutePos(BlockPos.ZERO);
        int y = c.getY(), deep = level.getMinY() + 4, east = (int) CapitalPlan.PLAN.radiusAt(0);
        check(h, CapitalNoMonsters.keepsOut(mob(level, EntityTypes.ZOMBIE, c, 0, y, 0, EntitySpawnReason.NATURAL), c), "a natural zombie in the middle should be stopped");
        check(h, CapitalNoMonsters.keepsOut(mob(level, EntityTypes.ZOMBIE, c, east - 2, y, 0, EntitySpawnReason.NATURAL), c), "a natural zombie just inside the wall should be stopped");
        check(h, CapitalNoMonsters.keepsOut(mob(level, EntityTypes.SKELETON, c, 120, deep, -80, EntitySpawnReason.NATURAL), c), "a natural skeleton deep under the city should be stopped");
        check(h, CapitalNoMonsters.keepsOut(mob(level, EntityTypes.PILLAGER, c, -60, y, 40, EntitySpawnReason.PATROL), c), "a patrol pillager inside should be stopped");
        check(h, !CapitalNoMonsters.keepsOut(mob(level, EntityTypes.ZOMBIE, c, east + CapitalNoMonsters.WALL_FOOT + 2, y, 0, EntitySpawnReason.NATURAL), c), "a natural zombie just outside should spawn");
        check(h, !CapitalNoMonsters.keepsOut(mob(level, EntityTypes.ZOMBIE, c, 0, y, 0, EntitySpawnReason.COMMAND), c), "/summon should still work inside");
        check(h, !CapitalNoMonsters.keepsOut(mob(level, EntityTypes.ZOMBIE, c, 0, y, 0, null), c), "a zombie nobody finalized (walked in, scripted) should stay");
        check(h, !CapitalNoMonsters.keepsOut(mob(level, EntityTypes.COW, c, 0, y, 0, EntitySpawnReason.NATURAL), c), "a natural cow inside should spawn");
        check(h, !CapitalNoMonsters.keepsOut(mob(level, CapitalCommoner.TYPE.get(), c, 0, y, 0, EntitySpawnReason.NATURAL), c), "a commoner inside should spawn");
        h.succeed();
    }

    private CapitalNoMonstersTest() {}
}
