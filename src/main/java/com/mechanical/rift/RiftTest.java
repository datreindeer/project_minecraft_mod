package com.mechanical.rift;

import static com.mechanical.Mechanical.MODID;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.ServerConfig;
import com.mechanical.TestArea;

import io.netty.channel.embedded.EmbeddedChannel;
import net.minecraft.util.Mth;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.Connection;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.PacketFlow;
import net.minecraft.server.network.CommonListenerCookie;
import net.minecraft.server.network.ServerGamePacketListenerImpl;
import net.minecraft.world.level.GameType;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** rift: in through a stone, nothing broken, no way out or off the island, and death leaves it all in a grave outside. */
@EventBusSubscriber(modid = MODID)
public final class RiftTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String NAME = "rift";

    static {
        TEST_FUNCTIONS.register(NAME, () -> RiftTest::run);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, NAME), new TestEnvironmentDefinition.AllOf(List.of()));
        ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, NAME));
        event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, 200, true)));
    }

    /** All in one tick, so the stand-in and the opened End touch no other test. (The End, not the Nether: the Underworld
     * replaced the Nether, so DimensionLock shuts the way there whatever the config says.) */
    private static void run(GameTestHelper h) {
        boolean closed = ServerConfig.NETHER_AND_END_CLOSED.get();
        Rift.dimension = Level.END;
        ServerConfig.NETHER_AND_END_CLOSED.set(false);
        List<ServerPlayer> players = new java.util.ArrayList<>();
        try {
            shaders(h);
            shapes(h);
            island(h);
        lift(h);
            rules(h, players);
        } finally {
            players.forEach(RiftTest::remove);
            Rift.dimension = Rift.LEVEL;
            ServerConfig.NETHER_AND_END_CLOSED.set(closed);
        }
        h.succeed();
    }

    /** The Rift's blocks that shape themselves after their neighbours (RiftShapes). */
    private static void shapes(GameTestHelper h) {
        var cloth = block("eye_banner");
        for (int y = 3; y >= 1; y--) h.setBlock(2, y, 2, cloth);
        h.assertTrue(part(h, 3) == RiftShapes.Part.TOP && part(h, 2) == RiftShapes.Part.MIDDLE && part(h, 1) == RiftShapes.Part.END,
                "a banner is rod, cloth and torn end");
        var glass = block("blood_glass");
        h.setBlock(4, 1, 2, glass);
        h.setBlock(4, 2, 2, glass);
        h.assertTrue(!h.getBlockState(new BlockPos(4, 1, 2)).getValue(RiftShapes.GlassBlock.ARCHED)
                && h.getBlockState(new BlockPos(4, 2, 2)).getValue(RiftShapes.GlassBlock.ARCHED), "only the top pane is pointed");
        h.setBlock(6, 1, 2, block("charred_deadwood"));
        h.setBlock(7, 1, 2, block("rift_branch"));
        h.setBlock(8, 1, 2, block("rift_branch"));
        var arm = h.getBlockState(new BlockPos(7, 1, 2));
        h.assertTrue(arm.getValue(net.minecraft.world.level.block.PipeBlock.EAST), "a branch reaches the next branch: " + arm);
        var reliquary = block("rift_reliquary");
        h.assertTrue(reliquary.defaultDestroyTime() < 0, "a reliquary cannot be broken");
        for (int x = 2; x <= 8; x++) for (int y = 1; y <= 3; y++) h.setBlock(x, y, 2, Blocks.AIR);
    }

    private static net.minecraft.world.level.block.Block block(String name) {
        return RiftBlocks.ALL.stream().filter(b -> b.getId().getPath().equals(name)).findFirst().orElseThrow().get();
    }

    private static RiftShapes.Part part(GameTestHelper h, int y) {
        return h.getBlockState(new BlockPos(2, y, 2)).getValue(RiftShapes.BannerBlock.PART);
    }

    /** The boss's numbers, the stone's fate by deaths and by victory, the rot and its healing, the reward and the stones. */
    private static void ending(GameTestHelper h, ServerPlayer player) {
        h.assertTrue(RiftBoss.health(1) == RiftBoss.BASE_HEALTH && RiftBoss.health(3) > RiftBoss.health(2), "stronger for more");
        h.assertTrue(RiftBoss.phaseAt(0.9F) == 1 && RiftBoss.phaseAt(0.5F) == 2 && RiftBoss.phaseAt(0.2F) == 3, "three phases");
        ServerLevel level = h.getLevel();
        var server = level.getServer();
        RiftData data = RiftData.get(server);
        var boss = RiftCreatures.SUNLESS.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        boss.rise(2);
        h.assertTrue(boss.getMaxHealth() == RiftBoss.health(2) && boss.getHealth() == boss.getMaxHealth(), "risen for two");
        boss.snapTo(h.absolutePos(new BlockPos(4, 1, 24)), 0, 0);
        boss.hurtServer(level, level.damageSources().onFire(), 50.0F);
        h.assertTrue(boss.getHealth() == boss.getMaxHealth(), "nothing of the room harms him");
        boss.discard();

        // a stone far from every test: its fate is only data until the server ticks, and it is wiped before that
        BlockPos far = new BlockPos(200_000, 70, 200_000);
        for (int i = 1; i < RiftStones.LEVELS; i++) h.assertTrue(RiftStones.feed(server, far) == i, "level " + i);
        h.assertTrue(RiftStones.open(server, far), "still held at nine");
        RiftStones.feed(server, far);
        h.assertTrue(!RiftStones.open(server, far) && data.fate(far).state() == RiftStones.FALLING, "at ten it falls");
        h.assertTrue(!RiftStones.stabilise(server, far), "and nothing makes it stable then");
        h.assertTrue(RiftStones.reach(0) == 0 && RiftStones.reach(1) > RiftStones.FIRST_REACH
                && RiftStones.reach(RiftStones.LEVELS) == RiftStones.FULL_REACH, "the rot reaches 120 blocks at the last");
        data.fates().remove(Long.toString(far.asLong()));
        level.getChunk(far);
        level.setBlockAndUpdate(far, com.mechanical.worldgen.CorruptWaystones.STONE.get().defaultBlockState());
        h.assertTrue(RiftStones.stabilise(server, far) && !RiftStones.open(server, far)
                && level.getBlockState(far).getValue(com.mechanical.worldgen.CorruptWaystones.StoneBlock.STABLE), "made stable, and shut");
        data.fates().remove(Long.toString(far.asLong()));
        level.setBlockAndUpdate(far, Blocks.AIR.defaultBlockState());

        // the burst: the stone's cells gone, Ichor in the bottom of the bowl
        BlockPos doomed = new BlockPos(200_400, 90, 200_400);
        RiftStones.burst(level, doomed, net.minecraft.util.RandomSource.create(1));
        BlockPos pool = BlockPos.containing(com.mechanical.people.CorruptWatcher.centre(doomed)).atY(doomed.getY() - 7);
        h.assertTrue(java.util.stream.IntStream.rangeClosed(-8, 8).anyMatch(d -> level.getBlockState(pool.offset(d, 0, 7)).is(Rift.ICHOR.get())),
                "Ichor stands in the crater");
        h.assertTrue(level.getBlockState(doomed.above(20)).isAir(), "nothing of the stone is left standing");

        // the rot and its healing, on one column of ground with a flower on it; what is built stays
        BlockPos ground = h.absolutePos(new BlockPos(6, 1, 26));
        level.setBlockAndUpdate(ground, Blocks.GRASS_BLOCK.defaultBlockState());
        level.setBlockAndUpdate(ground.above(), Blocks.DANDELION.defaultBlockState());
        RiftStones.turn(level, ground.getX(), ground.getZ(), true);
        h.assertTrue(level.getBlockState(ground).is(RiftStones.EARTH.get()) && level.getBlockState(ground.above()).isAir(), "rotted");
        RiftStones.turn(level, ground.getX(), ground.getZ(), false);
        h.assertTrue(level.getBlockState(ground).is(Blocks.GRASS_BLOCK), "healed");
        // a grass slab with something lying on it rots to a corrupted slab, and heals back
        level.setBlockAndUpdate(ground, com.mechanical.EarthBlocks.GRASS_SLAB.get().defaultBlockState());
        level.setBlock(ground.above(), com.mechanical.Mechanical.LOOSE_STONE.get().defaultBlockState(), net.minecraft.world.level.block.Block.UPDATE_CLIENTS);
        RiftStones.turn(level, ground.getX(), ground.getZ(), true);
        h.assertTrue(level.getBlockState(ground).is(RiftStones.EARTH_SLAB.get()) && level.getBlockState(ground.above()).isAir(), "slab rotted");
        RiftStones.turn(level, ground.getX(), ground.getZ(), false);
        h.assertTrue(level.getBlockState(ground).is(com.mechanical.EarthBlocks.GRASS_SLAB.get()), "slab healed");
        level.setBlockAndUpdate(ground, Blocks.OAK_PLANKS.defaultBlockState());
        RiftStones.turn(level, ground.getX(), ground.getZ(), true);
        h.assertTrue(level.getBlockState(ground).is(Blocks.OAK_PLANKS), "what somebody built is left alone");
        level.setBlockAndUpdate(ground, Blocks.AIR.defaultBlockState());

        // the reward, once for a tribe and once for a player; the stones lead to one another
        UUID sharer = com.mechanical.clan.Clans.sharerOf(player);
        player.getInventory().clearContent();
        UUID another = UUID.randomUUID();
        h.assertTrue(RiftVictory.reward(server, player, another), "the tribe's reward");
        h.assertTrue(player.getInventory().countItem(RiftVictory.STABLE_WAYSTONE.get().asItem()) == RiftVictory.STONES, "two stones");
        h.assertTrue(!RiftVictory.reward(server, player, UUID.randomUUID()) && !RiftVictory.reward(server, player, another),
                "no second time, for him or for them");
        player.getInventory().clearContent();
        data.reward(sharer);
        BlockPos one = h.absolutePos(new BlockPos(10, 1, 24)), two = h.absolutePos(new BlockPos(16, 1, 24));
        for (BlockPos p : new BlockPos[] {one, two}) {
            level.setBlockAndUpdate(p.below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(p.east().below(), Blocks.STONE.defaultBlockState());
            level.setBlockAndUpdate(p, RiftVictory.STABLE_WAYSTONE.get().defaultBlockState());
            data.addStone(sharer, net.minecraft.core.GlobalPos.of(level.dimension(), p));
        }
        h.assertTrue(data.stones(sharer).size() == 2, "both known");
        for (var stone : java.util.List.copyOf(data.stones(sharer))) data.removeStone(sharer, stone);
        for (BlockPos p : new BlockPos[] {one, two}) level.setBlockAndUpdate(p, Blocks.AIR.defaultBlockState());
    }

    /** Trials 6 to 9 on the island: the gates keep their order, a beacon counts once, a reliquary gives once. */
    private static void trials(GameTestHelper h, ServerLevel rift, ServerPlayer player, int island) {
        var features = RiftIsland.plan(rift.getServer()).features();
        BlockPos middle = Rift.centre(island).atY(0);
        for (var gate : features.gates().values()) gate.cells().forEach(cell -> rift.getChunk(middle.offset(cell)));
        java.util.function.Predicate<String> barred = g -> rift.getBlockState(middle.offset(features.gates().get(g).cells().getFirst()))
                .is(features.gates().get(g).bars().getBlock());
        RiftQuests.gates(rift, island, RiftQuests.EMBERS);
        h.assertTrue(barred.test("A") && barred.test("B") && barred.test("C") && barred.test("D"), "every gate shut after trial 5");
        RiftQuests.gates(rift, island, RiftQuests.BEACONS);
        h.assertTrue(!barred.test("A") && barred.test("B"), "trial 6 opens the first gate only");
        RiftQuests.gates(rift, island, RiftQuests.SIGIL + 1);
        h.assertTrue(!barred.test("B") && !barred.test("C") && !barred.test("D"), "after trial 9 the way to the throne is open");

        h.assertTrue(features.beacons().size() == 4, "four beacons: " + features.beacons().size());
        BlockPos beacon = middle.offset(features.beacons().getFirst());
        rift.getChunk(beacon);
        int lit = RiftQuests.beaconsLit(player);
        h.assertTrue(RiftQuests.use(rift, player, island, beacon) && RiftQuests.use(rift, player, island, beacon)
                && RiftQuests.beaconsLit(player) == lit + 1, "a beacon is lit once");

        var seal = features.reliquaries().stream().filter(r -> r.kind().equals("seal")).findFirst().orElseThrow();
        BlockPos at = middle.offset(seal.pos());
        rift.getChunk(at);
        rift.setBlockAndUpdate(at, block("rift_reliquary").defaultBlockState());
        player.getInventory().clearContent();
        h.assertTrue(RiftQuests.use(rift, player, island, at), "the reliquary answers");
        h.assertTrue(rift.getBlockState(at).getValue(RiftShapes.ReliquaryBlock.OPEN), "and opens");
        java.util.function.IntSupplier fragments = () -> player.getInventory().countItem(RiftQuests.SEAL_FRAGMENT.get());
        h.assertTrue(fragments.getAsInt() == 1, "its Seal Fragment: " + fragments.getAsInt());
        int items = player.getInventory().getNonEquipmentItems().stream().mapToInt(ItemStack::getCount).sum();
        RiftQuests.use(rift, player, island, at);
        h.assertTrue(player.getInventory().getNonEquipmentItems().stream().mapToInt(ItemStack::getCount).sum() == items,
                "nothing the second time");
        player.getInventory().clearContent();
        rift.setBlockAndUpdate(at, Blocks.AIR.defaultBlockState());
    }

    /** Every creature can be made as strong as it should be; the husk leaves its ember; the Lost Watcher cannot be hurt. */
    private static void creatures(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(4, 1, 20));
        for (var entry : RiftCreatures.MONSTERS.entrySet()) {
            var monster = entry.getValue().get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
            h.assertTrue(monster != null && monster.getMaxHealth() == entry.getKey().health && monster.kind() == entry.getKey(),
                    "a " + entry.getKey());
            monster.discard();
        }
        var husk = RiftCreatures.MONSTERS.get(RiftMonster.Kind.ASH_HUSK).get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        husk.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        level.addFreshEntity(husk);
        husk.hurtServer(level, level.damageSources().genericKill(), Float.MAX_VALUE);
        var around = new net.minecraft.world.phys.AABB(at).inflate(3);
        var drops = level.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, around);
        h.assertTrue(drops.stream().anyMatch(e -> e.getItem().is(RiftQuests.EMBER_SHARD.get())), "an Ember Shard: " + drops);
        drops.forEach(net.minecraft.world.entity.Entity::discard);
        husk.discard();
        var watcher = com.mechanical.people.StoneWatchers.LOST_WATCHER.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        watcher.settle(at);
        level.addFreshEntity(watcher);
        watcher.hurtServer(level, level.damageSources().mobAttack(watcher), 1000.0F);
        h.assertTrue(watcher.isAlive() && watcher.getHealth() == watcher.getMaxHealth(), "the Lost Watcher takes no harm");
        watcher.discard();
        // a loose wretch flies: left alone in the air it wheels where it is and does not drop
        var wretch = RiftCreatures.FREE_WRETCH.get().create(level, net.minecraft.world.entity.EntitySpawnReason.TRIGGERED);
        wretch.snapTo(at.getX() + 0.5, at.getY() + 12, at.getZ() + 0.5, 0, 0);
        level.addFreshEntity(wretch);
        for (int i = 0; i < 40; i++) wretch.tick();
        h.assertTrue(wretch.isAlive() && wretch.getY() > at.getY() + 8 && wretch.position().distanceTo(net.minecraft.world.phys.Vec3.atCenterOf(at).add(0, 12, 0)) < 14,
                "the wretch wheels in the air: " + wretch.position());
        wretch.discard();
    }

    /** The chain lift: both its ends stand on solid ground, and the cage with its rider meets nothing on the way. */
    private static void lift(GameTestHelper h) {
        RiftIsland.Plan plan = RiftIsland.plan(h.getLevel().getServer());
        var solid = new it.unimi.dsi.fastutil.longs.LongOpenHashSet();
        short[] b = plan.blocks();
        for (int i = 0; i < plan.size(); i++) {
            var state = plan.palette()[b[i * 4 + 3]];
            long at = BlockPos.asLong(b[i * 4], b[i * 4 + 1], b[i * 4 + 2]);
            if (state.getCollisionShape(h.getLevel(), BlockPos.ZERO).isEmpty()) solid.remove(at);
            else solid.add(at);
        }
        for (BlockPos winch : new BlockPos[] {RiftLift.LOWER_WINCH, RiftLift.UPPER_WINCH})
            h.assertTrue(solid.contains(winch.below().asLong()) && !solid.contains(winch.asLong()), "a winch on open ground at " + winch);
        var from = RiftLift.LOWER;
        var to = RiftLift.UPPER;
        for (var end : new net.minecraft.world.phys.Vec3[] {from, to})
            h.assertTrue(solid.contains(BlockPos.containing(end.x, end.y - 1, end.z).asLong()), "ground under the cage at " + end);
        double whole = RiftLift.length(from, to);
        for (double gone = 0; gone <= whole; gone += 0.25) {
            var at = RiftLift.along(from, to, gone);
            for (int x = Mth.floor(at.x - 0.75); x <= Mth.floor(at.x + 0.749); x++)
                for (int y = Mth.floor(at.y + 0.01); y <= Mth.floor(at.y + 3.0); y++)
                    for (int z = Mth.floor(at.z - 0.75); z <= Mth.floor(at.z + 0.749); z++)
                        h.assertTrue(!solid.contains(BlockPos.asLong(x, y, z)), "the cage at " + at + " runs into " + x + " " + y + " " + z);
        }
        h.assertTrue(RiftLift.along(from, to, 0).equals(from) && RiftLift.along(from, to, whole).distanceTo(to) < 0.001, "it ends where it should");
    }

    /** The island's own data: every state it names exists, and there is ground under the arrival. */
    private static void island(GameTestHelper h) {
        RiftIsland.Plan plan = RiftIsland.plan(h.getLevel().getServer());
        h.assertTrue(plan.size() > 300_000, "the whole island: " + plan.size());
        BlockPos under = BlockPos.containing(Rift.arrival(0)).below().subtract(Rift.centre(0).atY(0));
        short[] b = plan.blocks();
        boolean floor = false;
        for (int i = 0; i < plan.size(); i++) {
            h.assertTrue(RiftIsland.holds(b[i * 4], b[i * 4 + 2]), "no block beyond the island's own bounds");
            floor |= b[i * 4] == under.getX() && b[i * 4 + 1] == under.getY() && b[i * 4 + 2] == under.getZ()
                    && !plan.palette()[b[i * 4 + 3]].isAir();
        }
        h.assertTrue(floor, "ground under the arrival");
    }

    /** ShaderHold: off on the way in, back outside (also after a restart), and never on for who had them off. */
    private static void shaders(GameTestHelper h) {
        try {
            Path debt = Files.createTempDirectory("rift").resolve("config/debt.txt");
            boolean[] on = {true};
            ShaderHold.Switch iris = new ShaderHold.Switch() {
                @Override
                public boolean enabled() {
                    return on[0];
                }

                @Override
                public void set(boolean value) {
                    on[0] = value;
                }
            };
            ShaderHold hold = new ShaderHold(debt);
            hold.tick(false, iris);
            h.assertTrue(on[0], "untouched outside");
            h.assertTrue(hold.tick(true, iris) && !on[0] && Files.exists(debt), "taken on the way in");
            on[0] = true;
            hold.tick(true, iris);
            h.assertTrue(on[0], "switched on again by hand inside: left alone");
            on[0] = false;
            new ShaderHold(debt).tick(false, iris); // the game closed in there and was started again
            h.assertTrue(on[0] && !Files.exists(debt), "given back after a restart");
            on[0] = false;
            ShaderHold without = new ShaderHold(debt);
            without.tick(true, iris);
            without.tick(false, iris);
            h.assertTrue(!on[0], "never switched on for one who played without them");
        } catch (IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }

    private static void rules(GameTestHelper h, List<ServerPlayer> players) {
        ServerLevel overworld = h.getLevel();
        var server = overworld.getServer();
        ServerLevel rift = server.getLevel(Rift.dimension);
        h.assertTrue(rift != null, "the stand-in dimension");
        // a stand-in for a stone's anchor: only where it is matters here
        for (int x = -2; x <= 30; x++) for (int z = -30; z <= 30; z++) h.setBlock(x, 0, z, Blocks.STONE);
        BlockPos stone = h.absolutePos(new BlockPos(8, 1, 8));
        ServerPlayer player = survivor(h);
        players.add(player);
        RiftData data = RiftData.get(server);

        h.assertTrue(Rift.enter(player, stone) && player.level() == rift, "in through the stone");
        player.hasChangedDimension(); // the client's answers to a new dimension: until they come nothing hurts him
        player.connection.markClientLoaded();
        int island = data.island(com.mechanical.clan.Clans.sharerOf(player));
        h.assertTrue(data.island(com.mechanical.clan.Clans.sharerOf(player)) == island && data.island(UUID.randomUUID()) != island,
                "an island of its own, the same every time");
        h.assertTrue(Rift.centre(0).distSqr(Rift.centre(1)) >= (double) Rift.SPACING * Rift.SPACING
                && Rift.centre(0).distSqr(Rift.centre(Rift.PER_ROW)) >= (double) Rift.SPACING * Rift.SPACING, "islands far apart");
        BlockPos c = BlockPos.containing(Rift.arrival(island)).below();
        h.assertTrue(!rift.getBlockState(c).isAir(), "a floor to stand on at the arrival: " + c);
        h.assertTrue(data.built(island) >= RiftIsland.FIRST && data.unfinished() == island, "the island rises: " + data.built(island));
        h.assertTrue(Rift.locked(server, player.getUUID()), "the tribe is locked while he is inside");

        BlockPos dirt = c.offset(2, 1, 2);
        rift.setBlockAndUpdate(dirt, Blocks.DIRT.defaultBlockState());
        player.snapTo(dirt.getX() + 0.5, dirt.getY(), dirt.getZ() + 2.5, 180, 0);
        player.gameMode.destroyBlock(dirt);
        h.assertTrue(rift.getBlockState(dirt).is(Blocks.DIRT), "nothing can be broken");

        h.assertTrue(player.teleport(new TeleportTransition(overworld, Vec3.atCenterOf(stone), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING)) == null
                && player.level() == rift, "no way out");

        player.snapTo(Rift.centre(island).getX() + RiftIsland.EAST + 20, c.getY() + 1, c.getZ(), 0, 0);
        float health = player.getHealth();
        Rift.onTick(new PlayerTickEvent.Post(player));
        h.assertTrue(player.position().distanceTo(Rift.arrival(island)) < 1, "pulled back from beyond the island: " + player.position());
        h.assertTrue(player.getHealth() < health, "and it hurts");
        h.assertTrue(!player.getAbilities().mayBuild, "his hands cannot build");

        trials(h, rift, player, island);
        ending(h, player);
        creatures(h);

        // down in a pocket there is no walking out of: the island fetches him
        var trap = RiftIsland.plan(server).traps().longStream().mapToObj(BlockPos::of).filter(t -> t.getY() < 110).findAny().orElseThrow();
        BlockPos lost = Rift.centre(island).atY(0).offset(trap);
        player.setHealth(player.getMaxHealth());
        player.snapTo(lost.getX() + 0.5, lost.getY(), lost.getZ() + 0.5, 0, 0);
        player.setOnGround(true);
        Rift.onTick(new PlayerTickEvent.Post(player));
        h.assertTrue(player.position().distanceTo(Rift.arrival(island)) < 1, "fetched out of a trap: " + player.position());
        player.setOnGround(false);

        // head under in the Ichor: the island tears him out again
        BlockPos pit = c.offset(3, 1, 3);
        rift.setBlockAndUpdate(pit, Rift.ICHOR.get().defaultBlockState());
        player.snapTo(pit.getX() + 0.5, pit.getY() + 0.5 - player.getEyeHeight(), pit.getZ() + 0.5, 0, 0);
        player.setHealth(player.getMaxHealth());
        Rift.onTick(new PlayerTickEvent.Post(player));
        h.assertTrue(player.position().distanceTo(Rift.arrival(island)) < 1, "pulled out of the Ichor: " + player.position());
        h.assertTrue(rift.getBlockState(pit).getDestroySpeed(rift, pit) < 0 && rift.getBlockState(pit).getCollisionShape(rift, pit).isEmpty(),
                "Ichor cannot be dug and holds nobody up");
        rift.setBlockAndUpdate(pit, Blocks.AIR.defaultBlockState());

        player.getInventory().add(new ItemStack(Items.DIAMOND, 3));
        player.hurtServer(rift, rift.damageSources().genericKill(), Float.MAX_VALUE);
        h.assertTrue(!player.isAlive(), "dead");
        h.assertTrue(data.anyGrave(stone), "his things are in a grave");
        h.assertTrue(data.fate(stone).level() == 1, "and the stone has grown by his death: " + data.fate(stone));
        data.fates().remove(Long.toString(stone.asLong())); // or its rot would creep over the other tests
        h.assertTrue(rift.getEntitiesOfClass(net.minecraft.world.entity.item.ItemEntity.class, player.getBoundingBox().inflate(6)).isEmpty(),
                "nothing dropped on the island");
        BlockPos grave = Rift.gravePos(stone);
        h.assertTrue(overworld.getBlockState(grave).is(Rift.GRAVE.get()), "the grave stands outside: " + grave);
        overworld.removeBlock(grave, false);
        Rift.tendGrave(overworld, stone);
        h.assertTrue(overworld.getBlockState(grave).is(Rift.GRAVE.get()), "a lost grave block stands again");

        ServerPlayer other = survivor(h);
        players.add(other);
        Rift.claim(other, grave);
        h.assertTrue(data.anyGrave(stone), "nobody else can take them");

        // leaving by the mod's own door
        ServerPlayer third = survivor(h);
        players.add(third);
        h.assertTrue(Rift.enter(third, stone), "in");
        Rift.leave(third);
        h.assertTrue(third.level().dimension() == Level.OVERWORLD && !Rift.locked(server, third.getUUID()) && third.getAbilities().mayBuild,
                "out again, free");

        var kept = data.claim(player.getUUID(), stone);
        h.assertTrue(kept.stream().filter(s -> s.is(Items.DIAMOND)).mapToInt(ItemStack::getCount).sum() == 3, "the diamonds waited: " + kept);
        data.left(player.getUUID());
        overworld.removeBlock(grave, false);
    }

    /**
     * A survival player whose connection swallows everything: he changes dimension and is seen by the level, so mod
     * payloads would go to him, and a connection to nowhere cannot take those.
     */
    private static ServerPlayer survivor(GameTestHelper h) {
        var player = (ServerPlayer) h.makeMockServerPlayer(GameType.SURVIVAL);
        Connection connection = new Connection(PacketFlow.SERVERBOUND);
        new EmbeddedChannel(connection);
        new ServerGamePacketListenerImpl(h.getLevel().getServer(), connection, player,
                CommonListenerCookie.createInitial(player.getGameProfile(), false)) { // sets player.connection
            @Override
            public void send(Packet<?> packet) {}
        };
        player.connection.markClientLoaded(); // until then nothing can hurt a player
        return player;
    }

    /** A mock player must leave its level's list too, or the next tick sends to its connection to nowhere. */
    private static void remove(ServerPlayer p) {
        ((ServerLevel) p.level()).removePlayerImmediately(p, net.minecraft.world.entity.Entity.RemovalReason.DISCARDED);
    }

    private RiftTest() {}
}
