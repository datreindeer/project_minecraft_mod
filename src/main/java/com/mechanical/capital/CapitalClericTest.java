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
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * capital_clerics: every kind spawns as itself in every gender it has (and keeps its own where it has one) and takes no harm, the choir
 * children are small; one set at a post is at work there; the spawn table is sound (activities exist, one archbishop, one elder).
 */
@EventBusSubscriber(modid = MODID)
public final class CapitalClericTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> CLERICS = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "capital_clerics"));

    static {
        TEST_FUNCTIONS.register("capital_clerics", () -> CapitalClericTest::clerics);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "capital_clerics"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(CLERICS.identifier(), new FunctionGameTestInstance(CLERICS, TestArea.of(env, 100, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    private static void clerics(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = -2; x <= 36; x++)
            for (int z = -2; z <= 10; z++) level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
        CapitalCleric first = null;
        for (ClericKind kind : ClericKind.values()) {
            for (int g = 0; g < 2; g++) {
                BlockPos at = h.absolutePos(new BlockPos(1 + kind.ordinal() * 2, 1, 2 + g * 5));
                CapitalCleric m = CapitalCleric.spawn(level, kind, g == 1, 3, kind.activities - 1, List.of(at), List.of(180));
                check(h, m != null && m.kind() == kind && m.skin() == 3 && m.activity() == kind.activities - 1, kind + " (" + g + ") should spawn as itself");
                check(h, kind.has(m.female()) && (!kind.has(g == 1) || m.female() == (g == 1)), kind + " should have a gender it has skins for");
                float hp = m.getHealth();
                check(h, !m.hurtServer(level, level.damageSources().generic(), 10) && m.getHealth() == hp, kind + " should take no harm");
                if (kind == ClericKind.PRIEST && g == 0) first = m;
                if (kind == ClericKind.CHOIRCHILD) check(h, m.getBbHeight() < 1.4F, "a choir child should be small");
            }
        }
        for (CapitalClericSpawns.Spot s : CapitalClericSpawns.SPOTS)
            check(h, s.activity() >= 0 && s.activity() < s.kind().activities && s.stops().length == s.yaws().length, "bad spot for " + s.kind());
        check(h, CapitalTemple.POSTS.stream().filter(s -> s.kind() == ClericKind.ELDER).count() == 1, "there should be exactly one elder");
        for (CapitalTemple.Post s : CapitalTemple.POSTS) check(h, s.activity() >= 0 && s.activity() < s.kind().activities && s.kind().has(s.female()), "bad post for the Temple's " + s.kind());
        // the Cathedral's people: every post can be stood at (CapitalCathedral checks each against the furniture), one archbishop; and set
        // as the build sets them each is its own kind at its own work, its model's props left out where furniture stands in, feet on the floor
        check(h, CapitalCathedral.unposted().isEmpty(), "the Cathedral's posts: " + CapitalCathedral.unposted());
        check(h, CapitalCathedral.POSTS.stream().filter(s -> s.kind() == ClericKind.ARCHBISHOP).count() == 1, "there should be exactly one archbishop");
        for (int x = -2; x <= 36; x++)
            for (int z = 11; z <= 14; z++) level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
        List<CapitalCleric> set = new java.util.ArrayList<>();
        for (int n = 0; n < CapitalCathedral.POSTS.size(); n++) {
            CapitalCathedral.Post s = CapitalCathedral.POSTS.get(n);
            check(h, s.activity() >= 0 && s.activity() < s.kind().activities && s.near() < 0.6, "bad post for " + s.kind());
            CapitalCleric m = (CapitalCleric) CapitalCathedral.cleric(level, n, h.absolutePos(new BlockPos(1 + n, 1, 12)), 180);
            check(h, m != null && m.kind() == s.kind() && m.activity() == s.activity() && m.placed() == s.placed(), "the Cathedral's " + s + " should be set as itself: " + m);
            set.add(m);
        }
        CapitalCleric priest = first;
        h.runAfterDelay(40, () -> {
            check(h, priest.mode() == 2, "a priest at his post should be at work (mode 2)");
            for (CapitalCleric m : set) check(h, m.isAlive() && m.onGround() && Math.abs(m.getY() - h.absolutePos(new BlockPos(0, 1, 12)).getY()) < 0.01, "one of the Cathedral's people should stand on the floor: " + m.kind() + " at " + m.position());
            h.succeed();
        });
    }

    private CapitalClericTest() {}
}
