package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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

/** fisher_landing: built facing a pool to the east, the door and jetty turn to it and the ground is guarded. */
@EventBusSubscriber(modid = MODID)
public final class FisherLandingTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        TEST_FUNCTIONS.register("fisher_landing", () -> FisherLandingTest::landing);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "fisher"), new TestEnvironmentDefinition.AllOf(List.of()));
        ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "fisher_landing"));
        event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 100, true)));
    }

    private static void landing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(8, 6, 8));
        int surface = at.getY() - 1;
        // a bank west, a pool from SHORE blocks east of the cottage
        for (int dx = -14; dx <= 26; dx++)
            for (int dz = -18; dz <= 18; dz++)
                for (int y = surface - 3; y <= surface; y++)
                    level.setBlock(new BlockPos(at.getX() + dx, y, at.getZ() + dz),
                            (dx >= FisherLanding.SHORE && y > surface - 3 ? Blocks.WATER : Blocks.STONE).defaultBlockState(), 2);
        BlockPos c = FisherLanding.establish(level, new FisherLanding.Shore(at.getX(), at.getZ(), surface, Direction.EAST));
        FisherLanding.nightOverride = true;
        h.runAfterDelay(40, () -> {
            // drawn (x, z) turned east lands at (z, -x)
            h.assertTrue(level.getBlockState(c.offset(0, 0, 4)).is(Blocks.SPRUCE_DOOR), "the door faces the water");
            h.assertTrue(level.getBlockState(c.offset(15, 0, 4)).is(Blocks.SPRUCE_SLAB), "the jetty runs out over the water");
            h.assertTrue(SpawnGround.guarded(level, c.offset(15, 0, 4)), "the jetty is guarded");
            h.assertFalse(SpawnGround.guarded(level, c.offset(-30, 0, 0)), "the land behind is free");
            dump(level, c);
            life(h, level, c);
            FisherLanding.forget(level); // the ward must not spill into other tests
            h.succeed();
        });
    }

    /** Part of fisher_landing (the two share the world's one landing): the family lives there, errands pay once and then wait, the door is bolted at night and a trespasser is thrown out. */
    private static void life(GameTestHelper h, ServerLevel level, BlockPos c) {
        net.minecraft.server.level.ServerPlayer p = net.neoforged.neoforge.common.util.FakePlayerFactory.get(level,
                new com.mojang.authlib.GameProfile(java.util.UUID.randomUUID(), "fisher-life-test"));
        FisherLanding.nightOverride = true;
        {
            var folk = level.getEntitiesOfClass(com.mechanical.people.FisherFolk.class, new net.minecraft.world.phys.AABB(c).inflate(25), e -> true);
            h.assertTrue(folk.size() == 3, "father, mother and child live here, found " + folk.size());
            // an errand: four cod for six copper, then a wait
            var q = com.mechanical.people.FisherQuests.QUESTS.get(0);
            p.getInventory().add(new net.minecraft.world.item.ItemStack(q.fish().get(), q.count()));
            com.mechanical.people.FisherQuests.pay(p, com.mechanical.people.FisherQuests.progress(p), q);
            h.assertTrue(com.mechanical.people.FisherQuests.stage(p) == 1, "the first errand is done");
            h.assertTrue(com.mechanical.people.FisherQuests.progress(p).ready() > level.getGameTime() / 24000, "the next errand waits");
            // night: bolted while someone is home; the trespasser is thrown out and angers them
            h.assertTrue(FisherLanding.locked(level) || folk.stream().noneMatch(f -> FisherLanding.interior(level).contains(f.position())),
                    "the door is bolted when someone is home");
            FisherLanding.eject(level, p);
            h.assertTrue(com.mechanical.people.FisherQuests.angry(level, p), "they are angry");
            h.assertFalse(FisherLanding.interior(level).contains(p.position()), "outside");
            FisherLanding.nightOverride = null;
        }
    }


    /** The block list lands in the game directory, turned back to face south, for a look at the shape without a client. */
    private static void dump(ServerLevel level, BlockPos c) {
        StringBuilder out = new StringBuilder();
        for (int x = -16; x <= 14; x++)
            for (int y = -1; y <= 11; y++)
                for (int z = -12; z <= 22; z++) {
                    var s = level.getBlockState(c.offset(z, y, -x));
                    if (!s.isAir()) out.append(x).append(' ').append(y).append(' ').append(z).append(' ').append(s).append('\n');
                }
        try {
            java.nio.file.Files.writeString(java.nio.file.Path.of("fisher_dump.txt"), out);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
