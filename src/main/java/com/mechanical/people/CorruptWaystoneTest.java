package com.mechanical.people;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.worldgen.CorruptWaystones;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import io.netty.channel.embedded.EmbeddedChannel;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * corrupt_waystone: the stone is whole (and falls whole), gets its ring and one Warden, no Watcher can be hurt, the
 * wretches are drained to nothing, and the Warden drains an untried player to the last half heart the first time and to
 * death the next, but lets one who passed five trials be.
 */
@EventBusSubscriber(modid = MODID)
public final class CorruptWaystoneTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String NAME = "corrupt_waystone";

    static {
        TEST_FUNCTIONS.register(NAME, () -> CorruptWaystoneTest::run);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, NAME), new TestEnvironmentDefinition.AllOf(List.of()));
        ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, NAME));
        event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 600, true)));
    }

    private static void run(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = -14; x <= 30; x++) for (int z = -14; z <= 30; z++) h.setBlock(x, 0, z, Blocks.STONE);
        BlockPos column = h.absolutePos(new BlockPos(8, 1, 8));
        BlockPos anchor = CorruptWaystones.build(level, column.getX(), column.getZ(), Direction.SOUTH, level.getRandom());
        h.assertTrue(stones(level, anchor) == 448, "the stone is 4 x 28 x 4");
        for (int k = 0; k < CorruptWaystones.PYLONS; k++)
            h.assertTrue(level.getBlockState(CorruptWaystones.crystal(anchor, k)).is(CorruptWaystones.CRYSTAL.get()), "a crystal on obelisk " + k);
        for (int seat = CorruptWatcher.LEADER; seat < CorruptWatcher.ringSize(anchor); seat++)
            h.assertTrue(level.getBlockState(BlockPos.containing(CorruptWatcher.home(anchor, seat)).below()).is(CorruptWaystones.RUNE.get()),
                    "a pedestal under seat " + seat);
        // the obelisks wear the biome's colours, and one painted wrong (an old stone) is repainted down to its foot
        var biomeLook = com.mechanical.worldgen.Waystones.look(level.getBiome(anchor));
        var colour = com.mechanical.worldgen.Waystones.LOOK;
        var wrong = biomeLook == com.mechanical.worldgen.Waystones.Look.GREY ? com.mechanical.worldgen.Waystones.Look.SAND
                : com.mechanical.worldgen.Waystones.Look.GREY;
        BlockPos top = CorruptWaystones.crystal(anchor, 0);
        h.assertTrue(level.getBlockState(top).getValue(colour) == biomeLook && level.getBlockState(top.below()).getValue(colour) == biomeLook,
                "built in the biome's colours");
        for (BlockPos p : new BlockPos[] {top, top.below(), top.below(2)})
            level.setBlock(p, level.getBlockState(p).setValue(colour, wrong), 2);
        CorruptWaystones.dressPylons(level, anchor);
        for (BlockPos p : new BlockPos[] {top, top.below(), top.below(2)})
            h.assertTrue(level.getBlockState(p).getValue(colour) == biomeLook, "repainted: " + p);
        int ring = CorruptWatcher.ringSize(anchor);
        for (int i = 0; i < 500; i++) {
            int n = CorruptWatcher.ringSize(anchor.offset(i * 16, 0, i * 48));
            h.assertTrue(n >= 4 && n <= 8, "four to eight hold the ring");
        }
        h.runAfterDelay(5, () -> {
            CorruptWatcher.musterNow(level, anchor);
            CorruptWatcher.musterNow(level, anchor);
            List<CorruptWatcher> all = CorruptWatcher.around(level, anchor);
            h.assertTrue(all.size() == ring + 1 && all.stream().filter(CorruptWatcher::leader).count() == 1,
                    "a full ring and one Warden, once: " + all.size() + " of " + (ring + 1));
            CorruptWatcher warden = all.stream().filter(CorruptWatcher::leader).findFirst().orElseThrow();
            var look = com.mechanical.worldgen.Waystones.look(level.getBiome(anchor));
            h.assertTrue(all.stream().allMatch(w -> w.look() == look), "ring and Warden wear the biome's colours: " + look);
            for (int time = 0; time < 2000; time++) {
                float meet = CorruptWatcher.tug(time % 8, time);
                h.assertTrue(meet > 0.6F && meet < 0.9F, "the tug of war stays round three quarters: " + meet);
            }
            float health = warden.getHealth();
            for (CorruptWatcher w : all) w.hurtServer(level, level.damageSources().magic(), 1000);
            h.assertTrue(warden.getHealth() == health && all.stream().allMatch(CorruptWatcher::isAlive), "no Watcher can be killed");
            var husk = monsterAt(level, CorruptWatcher.home(anchor, CorruptWatcher.LEADER).add(2, 0, 0));
            warden.release(level, anchor, 3);
            h.runAfterDelay(20, () -> {
                var wretches = level.getEntitiesOfClass(RiftWretch.class, warden.getBoundingBox().inflate(30));
                h.assertTrue(wretches.size() == 3, "three wretches out: " + wretches.size());
                h.assertTrue(!husk.isAlive(), "the Watchers kill a monster on the platform");
                h.runAfterDelay(RiftWretch.DRAIN_TICKS + 20, () -> {
                    h.assertTrue(wretches.stream().allMatch(RiftWretch::isRemoved), "all drained until they burst");
                    drains(h, level, anchor, warden);
                });
            });
        });
    }

    private static void drains(GameTestHelper h, ServerLevel level, BlockPos anchor, CorruptWatcher warden) {
        ServerPlayer player = survivor(h);
        var near = CorruptWatcher.centre(anchor).add(6, 0.6, 0);
        player.snapTo(near.x, near.y, near.z, 0, 0);
        OakQuests.set(OakQuests.Line.WATCHERS, player, new OakQuests.Progress(CorruptWatcher.CALM_STAGE, 0, false));
        h.assertTrue(CorruptWatcher.calm(player), "five trials calm the Warden");
        CorruptWatcher.touched(player, anchor);
        h.assertTrue(!player.getData(CorruptWatcher.DRAINED) && warden.draining() == -1, "he lets the tried one be");
        OakQuests.set(OakQuests.Line.WATCHERS, player, new OakQuests.Progress(CorruptWatcher.CALM_STAGE - 1, 0, false));
        player.setHealth(player.getMaxHealth());
        CorruptWatcher.touched(player, anchor);
        h.assertTrue(player.getData(CorruptWatcher.DRAINED) && warden.draining() == player.getId(), "he takes hold of the untried");
        h.runAfterDelay(CorruptWatcher.DRAIN_TICKS + 3, () -> {
            h.assertTrue(player.isAlive() && player.getHealth() <= 1.0F, "the first drain leaves half a heart: " + player.getHealth());
            h.runAfterDelay(CorruptWatcher.GRACE_TICKS + 2, () -> {
                player.snapTo(near.x, near.y, near.z, 0, 0);
                player.setHealth(player.getMaxHealth());
                CorruptWatcher.touched(player, anchor);
                h.runAfterDelay(CorruptWatcher.DRAIN_TICKS + 3, () -> {
                    h.assertTrue(!player.isAlive(), "the second drain kills: " + player.getHealth());
                    OakQuests.set(OakQuests.Line.WATCHERS, player, null);
                    player.discard();
                    CorruptWatcher.around(level, anchor).forEach(net.minecraft.world.entity.Entity::discard);
                    level.destroyBlock(anchor.offset(1, 3, 1), false);
                    h.runAfterDelay(10, () -> {
                        h.assertTrue(stones(level, anchor) == 0, "one cell gone, the whole stone goes: " + stones(level, anchor));
                        h.succeed();
                    });
                });
            });
        });
    }

    /** A survival player with a connection to nowhere, not logged in: login sends the mod's payloads, which it cannot take. */
    private static ServerPlayer survivor(GameTestHelper h) {
        var player = (ServerPlayer) h.makeMockServerPlayer(GameType.SURVIVAL);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, player,
                CommonListenerCookie.createInitial(player.getGameProfile(), false)); // sets player.connection
        player.connection.markClientLoaded(); // until then nothing can hurt a player
        return player;
    }

    private static net.minecraft.world.entity.Mob monsterAt(ServerLevel level, net.minecraft.world.phys.Vec3 at) {
        var husk = net.minecraft.world.entity.EntityTypes.HUSK.create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        husk.setNoAi(true);
        husk.snapTo(at.x, at.y, at.z, 0, 0);
        level.addFreshEntity(husk);
        return husk;
    }

    private static int stones(ServerLevel level, BlockPos anchor) {
        int n = 0;
        for (BlockPos p : BlockPos.betweenClosed(anchor, anchor.offset(CorruptWaystones.WIDTH - 1, CorruptWaystones.HEIGHT - 1, CorruptWaystones.WIDTH - 1)))
            if (level.getBlockState(p).is(CorruptWaystones.STONE.get())) n++;
        return n;
    }

    private CorruptWaystoneTest() {}
}
