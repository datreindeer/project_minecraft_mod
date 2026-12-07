package com.mechanical.people;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.worldgen.Waystones;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * watcher_post: a built stone has its rune circle and pylons and gets exactly one Watcher; an old stone's dais is turned
 * into the rune circle without touching what a player put there. watcher_trials: every trial is a real item, a
 * hand-in moves the Watchers' line and not the Oak Folk's, and a blow costs standing but no health.
 */
@EventBusSubscriber(modid = MODID)
public final class StoneWatcherTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] NAMES = {"watcher_post", "watcher_trials"};

    static {
        TEST_FUNCTIONS.register(NAMES[0], () -> StoneWatcherTest::post);
        TEST_FUNCTIONS.register(NAMES[1], () -> StoneWatcherTest::trials);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "stone_watcher"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String name : NAMES) {
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, name));
            event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 60, true)));
        }
    }

    private static BlockPos stone(GameTestHelper h) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.STONE);
        BlockPos column = h.absolutePos(new BlockPos(8, 1, 8));
        return Waystones.build(h.getLevel(), column.getX(), column.getZ(), Direction.SOUTH, h.getLevel().getRandom());
    }

    private static void post(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos base = stone(h);
        h.runAfterDelay(5, () -> {
            for (int dx = -2; dx <= 2; dx++)
                for (int dz = -2; dz <= 2; dz++) {
                    var s = level.getBlockState(base.offset(dx, -1, dz));
                    if (Math.abs(dx) == 2 && Math.abs(dz) == 2) h.assertTrue(s.is(Waystones.PLINTH.get()), "a plinth at the corner");
                    else h.assertTrue(s.is(Waystones.SIGIL.get()) && s.getValue(Waystones.TILE) == (dz + 2) * 5 + dx + 2, "rune circle tile " + dx + "," + dz);
                }
            h.assertTrue(level.getBlockState(base.offset(3, -1, 0)).is(Waystones.STEP.get()), "a step round the circle");
            h.assertTrue(Waystones.beamTarget(level, base.offset(2, 0, -2)) != null, "a pylon's beam finds the stone");
            h.assertTrue(level.getBlockState(base.offset(2, 0, 2)).is(Waystones.PYLON.get()), "a pylon at the corner");
            StoneWatcher w = StoneWatchers.ensure(level, base);
            h.assertTrue(w != null && base.equals(w.post()), "the stone got its Watcher");
            h.assertTrue(StoneWatchers.ensure(level, base) == null && StoneWatchers.at(level, base).size() == 1, "only one");
            var start = w.position();
            var husk = net.minecraft.world.entity.EntityTypes.HUSK.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
            husk.setNoAi(true);
            husk.snapTo(w.getX() + 1.5, w.getY(), w.getZ(), 0, 0);
            level.addFreshEntity(husk);
            h.runAfterDelay(30, () -> {
                h.assertTrue(w.position().distanceTo(start) > 0.5, "it walks its round");
                h.assertTrue(!husk.isAlive(), "no monster lives by the stone");
                h.assertTrue(w.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(base)) < 3.2, "and stays by the stone");
                oldPlatform(h, level, base, w);
            });
        });
    }

    private static void oldPlatform(GameTestHelper h, ServerLevel level, BlockPos base, StoneWatcher w) {
            // as it was before the rune circle: old dais blocks, and a player's block on a pylon's spot
            w.discard();
            var dais = level.getBlockState(base).getValue(Waystones.LOOK);
            h.assertTrue(dais != null, "the stone has a look");
            for (int dx = -1; dx <= 1; dx++) level.setBlockAndUpdate(base.offset(dx, -1, 0), Blocks.CRACKED_STONE_BRICKS.defaultBlockState());
            level.setBlockAndUpdate(base.offset(0, -1, 1), Blocks.OAK_PLANKS.defaultBlockState());
            level.setBlockAndUpdate(base.offset(2, 0, 2), Blocks.CHEST.defaultBlockState());
            Waystones.dress(level, base);
            h.assertTrue(level.getBlockState(base.offset(1, -1, 0)).is(Waystones.SIGIL.get()), "old dais becomes rune circle");
            h.assertTrue(level.getBlockState(base.offset(0, -1, 1)).is(Blocks.OAK_PLANKS), "a player's floor stays");
            h.assertTrue(level.getBlockState(base.offset(2, 0, 2)).is(Blocks.CHEST), "a player's chest stays");
            StoneWatchers.at(level, base).forEach(net.minecraft.world.entity.Entity::discard);
            h.succeed();
    }

    private static void trials(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos base = stone(h);
        for (var q : OakQuests.WATCHER_QUESTS) {
            h.assertTrue(!new ItemStack(q.item().get()).isEmpty(), "trial " + q.id() + " asks for a real item");
            for (var r : q.rewards()) h.assertTrue(!r.get().isEmpty(), "trial " + q.id() + " rewards a real item");
        }
        try (var in = StoneWatcherTest.class.getResourceAsStream("/assets/mechanical/lang/en_us.json")) {
            var lang = com.google.gson.JsonParser.parseString(new String(in.readAllBytes(), java.nio.charset.StandardCharsets.UTF_8)).getAsJsonObject();
            for (var q : OakQuests.WATCHER_QUESTS) {
                String key = "quest.mechanical.watcher." + q.id();
                for (String k : q.task() == OakQuests.Task.BRING ? List.of(key, key + ".story") : List.of(key, key + ".story", key + ".task"))
                    h.assertTrue(lang.has(k), "missing text " + k);
            }
            for (String k : List.of("gui.mechanical.watcher_quests.task", "message.mechanical.watcher_quest.hunt"))
                h.assertTrue(lang.has(k), "missing text " + k);
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
        StoneWatcher w = StoneWatchers.spawn(level, level, base, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        Player tester = h.makeMockPlayer(GameType.SURVIVAL);
        Tribe.of(Tribe.WATCHERS).meet(tester);
        h.assertTrue(Tribe.standings(tester).containsKey(Tribe.WATCHERS.toString()), "talking alone lists the Watchers in Relations");
        h.assertTrue(OakQuests.skipToRift(tester) && OakQuests.WATCHER_QUESTS.get(OakQuests.of(OakQuests.Line.WATCHERS, tester).stage()).id().equals("rift_embers")
                && !OakQuests.skipToRift(tester), "/rift ready goes to the first trial inside the Rift, once");
        BlockPos a = new BlockPos(8, 0, 8), b = new BlockPos(3000, 0, 8), c = new BlockPos(8, 0, 5000), d = new BlockPos(4000, 0, 5000);
        Waystones.travelled(p, a, b);
        Waystones.travelled(p, b, a);
        h.assertTrue(Waystones.pairsUsed(p) == 1 && OakQuests.handIn(OakQuests.Line.WATCHERS, p) == 0, "one pair, both ways, is not enough");
        Waystones.travelled(p, c, d);
        h.assertTrue(OakQuests.handIn(OakQuests.Line.WATCHERS, p) == 2, "two pairs pass the first trial");
        h.assertTrue(OakQuests.of(OakQuests.Line.WATCHERS, p).stage() == 1 && OakQuests.of(p).stage() == 0, "the Watchers' line moved, the Oak's did not");
        h.assertTrue(p.getInventory().contains(s -> s.is(StoneWatchers.HOMEWARD_RUNE.get())), "the reward arrived");
        h.assertTrue(OakQuests.largeGame(com.mechanical.wildlife.Wildlife.GIANT_DEER.get()) && !OakQuests.largeGame(net.minecraft.world.entity.EntityTypes.COW)
                && !OakQuests.largeGame(net.minecraft.world.entity.EntityTypes.CHICKEN), "large game is large and wild");
        int hunt = 2;
        h.assertTrue(OakQuests.WATCHER_QUESTS.get(hunt).task() == OakQuests.Task.BUTCHER, "the third trial is the hunt");
        OakQuests.set(OakQuests.Line.WATCHERS, p, new OakQuests.Progress(hunt, 0, false));
        OakQuests.butchered(p, net.minecraft.world.entity.EntityTypes.COW);
        for (int i = 1; i < OakQuests.WATCHER_QUESTS.get(hunt).count(); i++) OakQuests.butchered(p, com.mechanical.wildlife.Wildlife.GIANT_DEER.get());
        h.assertTrue(OakQuests.handIn(OakQuests.Line.WATCHERS, p) == 0, "one short of the hunt");
        OakQuests.butchered(p, com.mechanical.wildlife.Wildlife.GIANT_DEER.get());
        h.assertTrue(OakQuests.handIn(OakQuests.Line.WATCHERS, p) > 0 && OakQuests.of(OakQuests.Line.WATCHERS, p).stage() == hunt + 1, "the hunt is passed");
        OakQuests.set(OakQuests.Line.WATCHERS, p, null);
        Tribe watch = Tribe.of(Tribe.WATCHERS);
        int before = watch.reputation(p);
        float health = w.getHealth();
        w.hurtServer(level, level.damageSources().playerAttack(p), 10.0F);
        h.assertTrue(w.getHealth() == health && watch.reputation(p) == before + StoneWatcher.HARM, "a blow costs standing, not health");
        w.discard();
        h.succeed();
    }

    private StoneWatcherTest() {}
}
