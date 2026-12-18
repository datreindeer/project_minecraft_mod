package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.capital.CapitalBlocks;
import com.mechanical.capital.CapitalBlocks.PortcullisBlock;
import com.mechanical.capital.GateWinchBlockEntity;
import com.mechanical.people.Tribe;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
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
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The town by night (phase 8). town_gate_night: a gate's portcullis comes down at night and goes up by day; battered down it
 * stands open till dawn, then hangs again. town_gatekeeper: at night the gatekeeper winds it up for a player in good standing
 * and keeps it down for one in bad. town_no_monsters: no monster the world spawns comes up on a land; eggs and animals do.
 * town_watch_fight: a watchman kills a husk that walks in. town_village_fight: a village's resident takes on a husk itself.
 * town_watch_shift: the day watch sleeps at night, walks to his post in the morning and back to bed at night.
 * town_watch_plan: a large and a small town's watch: a gatekeeper by night at every gate, sentries by day, men on the wall.
 * town_gate_posts: each gatehouse of a wall built for real; at nightfall its gatekeeper walks from inside the town to his post on
 * the cobbles just inside the grille.
 */
@EventBusSubscriber(modid = MODID)
public final class TownWatchTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] NAMES = {"town_gate_night", "town_gatekeeper", "town_no_monsters", "town_watch_fight", "town_village_fight", "town_watch_plan", "town_watch_shift", "town_gate_posts"};

    static {
        TEST_FUNCTIONS.register(NAMES[0], () -> TownWatchTest::gateNight);
        TEST_FUNCTIONS.register(NAMES[1], () -> TownWatchTest::gatekeeper);
        TEST_FUNCTIONS.register(NAMES[2], () -> TownWatchTest::noMonsters);
        TEST_FUNCTIONS.register(NAMES[3], () -> TownWatchTest::watchFight);
        TEST_FUNCTIONS.register(NAMES[4], () -> TownWatchTest::villageFight);
        TEST_FUNCTIONS.register(NAMES[5], () -> TownWatchTest::plan);
        TEST_FUNCTIONS.register(NAMES[6], () -> TownWatchTest::shift);
        TEST_FUNCTIONS.register(NAMES[7], () -> TownWatchTest::gatePosts);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "town_watch"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String n : NAMES)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, n), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION,
                    Identifier.fromNamespaceAndPath(MODID, n)), com.mechanical.TestArea.of(env, n.equals("town_gate_posts") ? 2400 : 1200, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    /** Clock times (06:00 is 0): 02:00 and 10:00. */
    private static final long NIGHT = 20000, DAY = 4000;
    private static final int W = 3, H = 4;

    /** A stone floor 30 across, cleared above. */
    private static void floor(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (int x = -2; x <= 28; x++)
            for (int z = -2; z <= 28; z++) {
                level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 1; y <= 12; y++) level.setBlock(h.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState(), 3);
            }
    }

    /** A grille 3 wide and 4 high along x from rel 10,1,12 on its windlass above, hung at {@code raised}; the night as {@code night} says. */
    private static GateWinchBlockEntity gate(GameTestHelper h, int raised, boolean[] night) {
        ServerLevel level = h.getLevel();
        BlockPos foot = h.absolutePos(new BlockPos(10, 1, 12)), winch = h.absolutePos(new BlockPos(11, 10, 13));
        for (int i = 0; i < W; i++)
            for (int y = 0; y < H; y++)
                level.setBlock(foot.offset(i, raised + y, 0), CapitalBlocks.PORTCULLIS.get().defaultBlockState().setValue(PortcullisBlock.AXIS, Direction.Axis.X)
                        .setValue(PortcullisBlock.BOTTOM, y == 0), 3);
        level.setBlock(winch, CapitalBlocks.GATE_WINCH.get().defaultBlockState(), 3);
        GateWinchBlockEntity w = (GateWinchBlockEntity) level.getBlockEntity(winch);
        w.configure(foot, Direction.EAST, W, H, raised);
        w.night = () -> night[0];
        return w;
    }

    private static boolean down(GameTestHelper h) {
        return h.getLevel().getBlockState(h.absolutePos(new BlockPos(11, 1, 12))).is(CapitalBlocks.PORTCULLIS.get());
    }

    private static boolean up(GameTestHelper h) {
        return !down(h) && h.getLevel().getBlockState(h.absolutePos(new BlockPos(11, 1 + H, 12))).is(CapitalBlocks.PORTCULLIS.get());
    }

    private static void gateNight(GameTestHelper h) {
        floor(h);
        boolean[] night = {false};
        GateWinchBlockEntity w = gate(h, H, night);
        h.startSequence()
                .thenExecuteAfter(20, () -> {
                    check(h, up(h), "by day the portcullis should stay up");
                    night[0] = true;
                })
                .thenWaitUntil(() -> check(h, down(h) && w.shut(), "at night the portcullis should come down"))
                .thenExecute(() -> night[0] = false)
                .thenWaitUntil(() -> check(h, up(h), "at dawn it should be wound up again"))
                .thenExecute(() -> night[0] = true)
                .thenWaitUntil(() -> check(h, down(h), "and down at night"))
                .thenExecute(() -> {
                    boolean broke = false;
                    for (int i = 0; i < GateWinchBlockEntity.HP && !broke; i++) broke = w.batter(1);
                    check(h, broke && w.broken() && !down(h), "battered " + GateWinchBlockEntity.HP + " times it should break and fall");
                    check(h, !w.batter(1), "a broken grille takes no more blows");
                })
                .thenExecuteAfter(40, () -> {
                    check(h, w.broken() && !down(h), "broken, it should stand open the rest of the night");
                    night[0] = false;
                })
                .thenWaitUntil(() -> check(h, !w.broken() && up(h), "at dawn it should be hung anew, wound up"))
                .thenExecute(h::succeed);
    }

    /** A town of one watchman, his bed and post as given, its tribe a town's. */
    private static TownResidents.Town town(GameTestHelper h, long[] clock, String job, BlockPos post, boolean night) {
        BlockPos bed = h.absolutePos(new BlockPos(1, 1, 1));
        TownResidents.Person p = new TownResidents.Person(0, job, 0, bed, null, null, post, Direction.SOUTH, null, null, night);
        TownResident.watched = true;
        return new TownResidents.Town(bed.asLong() ^ System.nanoTime() << 16, "test", List.of(p), (a, b) -> List.of(), l -> clock[0]);
    }

    private static TownWatch watchman(GameTestHelper h, TownResidents.Town town) {
        TownWatch w = TownWatch.make(h.getLevel(), town, town.people().getFirst(), 0);
        w.town = Towns.id(new ChunkPos((int) (town.key() & 0xFFFF), 9000));
        h.getLevel().addFreshEntity(w);
        return w;
    }

    private static void gatekeeper(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        boolean[] night = {true};
        GateWinchBlockEntity gate = gate(h, 0, night);
        long[] clock = {NIGHT};
        TownWatch keeper = watchman(h, town(h, clock, "gatekeeper", h.absolutePos(new BlockPos(11, 1, 15)), true));
        Player good = h.makeMockPlayer(GameType.SURVIVAL), bad = h.makeMockPlayer(GameType.SURVIVAL);
        BlockPos outside = h.absolutePos(new BlockPos(11, 1, 9));
        good.setPos(outside.getX() + 0.5, outside.getY(), outside.getZ() + 0.5);
        bad.setPos(outside.getX() + 0.5, outside.getY(), outside.getZ() + 0.5);
        h.startSequence()
                .thenExecuteAfter(10, () -> {
                    check(h, keeper.posted && keeper.duty() == TownGuard.Duty.SENTRY, "the night's gatekeeper should be at his post");
                    Tribe t = keeper.town();
                    check(h, t != null, "he should know his town");
                    t.addReputation(bad, -20);
                    check(h, TownWatch.unwelcome(t, bad) && !TownWatch.unwelcome(t, good), "standing below neutral is bad, neutral is not");
                    keeper.keepGate(level, List.of(bad));
                })
                .thenExecuteAfter(60, () -> {
                    check(h, down(h) && gate.shut(), "for a player in bad standing the gate should stay shut");
                    keeper.keepGate(level, List.of(good));
                })
                .thenWaitUntil(() -> check(h, up(h), "for a player in good standing he should wind the portcullis up"))
                .thenWaitUntil(() -> check(h, down(h), "and let it down again once they are through"))
                .thenExecute(h::succeed);
    }

    private static Mob mob(ServerLevel level, EntityType<? extends Mob> type, BlockPos at, EntitySpawnReason reason) {
        Mob m = type.create(level, reason);
        m.setPos(at.getX() + 0.5, at.getY(), at.getZ() + 0.5);
        m.finalizeSpawn(level, level.getCurrentDifficultyAt(m.blockPosition()), reason, null);
        return m;
    }

    private static void noMonsters(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos at = h.absolutePos(new BlockPos(5, 1, 5));
        check(h, TownNight.keepsOut(mob(level, EntityTypes.ZOMBIE, at, EntitySpawnReason.NATURAL), p -> true), "a natural zombie on a land should be stopped");
        check(h, TownNight.keepsOut(mob(level, EntityTypes.SPIDER, at, EntitySpawnReason.NATURAL), p -> true), "a natural spider on a land should be stopped");
        check(h, TownNight.keepsOut(mob(level, EntityTypes.PHANTOM, at, EntitySpawnReason.NATURAL), p -> true), "a phantom spawned over a land should be stopped");
        check(h, TownNight.keepsOut(mob(level, EntityTypes.SKELETON, at, EntitySpawnReason.EVENT), p -> true), "a blood moon's skeleton on a land should be stopped");
        check(h, !TownNight.keepsOut(mob(level, EntityTypes.ZOMBIE, at, EntitySpawnReason.NATURAL), p -> false), "a natural zombie off the land should spawn");
        check(h, !TownNight.keepsOut(mob(level, EntityTypes.ZOMBIE, at, EntitySpawnReason.SPAWN_ITEM_USE), p -> true), "a zombie from an egg should spawn");
        check(h, !TownNight.keepsOut(mob(level, EntityTypes.COW, at, EntitySpawnReason.NATURAL), p -> true), "a cow should spawn on a land");
        check(h, !TownNight.keepsOut(mob(level, TownWatch.TYPE.get(), at, EntitySpawnReason.EVENT), p -> true), "the watch should come");
        h.succeed();
    }

    private static Husk husk(GameTestHelper h, BlockPos rel) {
        Husk husk = h.spawn(EntityTypes.HUSK, rel);
        husk.setPersistenceRequired();
        return husk;
    }

    private static void watchFight(GameTestHelper h) {
        floor(h);
        long[] clock = {DAY};
        TownWatch w = watchman(h, town(h, clock, "patrol", h.absolutePos(new BlockPos(5, 1, 5)), false));
        Husk husk = husk(h, new BlockPos(16, 1, 16));
        h.startSequence()
                .thenWaitUntil(() -> check(h, !husk.isAlive(), "the watchman should kill the husk, it has " + husk.getHealth() + " hp"))
                .thenExecute(() -> {
                    check(h, w.isAlive() && husk.getLastHurtByMob() == w, "it should be the watchman who killed it");
                    h.succeed();
                });
    }

    private static void villageFight(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        long[] clock = {DAY};
        BlockPos bed = h.absolutePos(new BlockPos(1, 1, 1)), post = h.absolutePos(new BlockPos(8, 1, 8));
        TownResident.watched = true;
        // slot 1: one of the two in three of a village who stand and fight; no watch in the land
        TownResidents.Person p = new TownResidents.Person(1, "farmer", TownResidents.LOOKS.get("farmer"), bed, null, null, post, Direction.NORTH, null, null, false);
        TownResidents.Town village = new TownResidents.Town(bed.asLong() ^ System.nanoTime() << 16, "test", List.of(p), (a, b) -> List.of(), l -> clock[0]);
        TownResident r = TownResident.TYPE.get().create(level, EntitySpawnReason.EVENT);
        r.live(village, p, TownResidents.variant(village.key(), p, 0));
        r.settle(level, TownResident.Place.WORK);
        level.addFreshEntity(r);
        Husk husk = husk(h, new BlockPos(14, 1, 14));
        h.startSequence()
                .thenWaitUntil(() -> check(h, husk.getLastHurtByMob() == r, "the villager should go for the husk with its tools"))
                .thenExecute(h::succeed);
    }

    private static void plan(GameTestHelper h) {
        for (int size : new int[] {com.mechanical.worldgen.region.TownSites.LARGE, com.mechanical.worldgen.region.TownSites.SMALL}) {
            TownLand t = new TownLand(new com.mechanical.worldgen.region.TownSites.Site(3000, -500, 4242, 5, size), Heraldry.DEFAULT,
                    (x, z) -> 80 + (int) Math.round(7 * Math.sin(x / 60.0) * Math.cos(z / 75.0)));
            List<TownResidents.Person> watch = TownResidents.people(t).stream().filter(p -> TownWatch.JOBS.contains(p.job())).toList();
            java.util.Map<String, Integer> day = new java.util.TreeMap<>(), night = new java.util.TreeMap<>();
            for (TownResidents.Person p : watch) (p.late() ? night : day).merge(p.job(), 1, Integer::sum);
            int gates = t.wall().gates().size();
            com.mechanical.Mechanical.LOGGER.info("town_watch_plan: size {}, {} gates, {} of the watch; day {}, night {}", size, gates, watch.size(), day, night);
            check(h, night.getOrDefault("gatekeeper", 0) == gates, "a gatekeeper by night at each of " + gates + " gates: " + night);
            check(h, day.getOrDefault("guard_gate", 0) >= gates && day.getOrDefault("patrol", 0) == 2, "sentries by day at the gates and two on the streets: " + day);
            check(h, night.getOrDefault("guard_wall", 0) >= 2, "men on the wall by night: " + night);
            for (TownResidents.Person p : watch) check(h, p.job().equals("guard_wall") == (p.rest() != null), "a wall man paces to the next post, nobody else");
        }
        h.succeed();
    }

    private static void shift(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        long[] clock = {NIGHT};
        BlockPos bed = h.absolutePos(new BlockPos(2, 1, 2)), post = h.absolutePos(new BlockPos(24, 1, 22));
        var red = Blocks.BED.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState().setValue(net.minecraft.world.level.block.BedBlock.FACING, Direction.SOUTH);
        level.setBlock(bed, red.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 3);
        level.setBlock(bed.north(), red.setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT), 3);
        TownResidents.Person p = new TownResidents.Person(0, "guard_gate", 0, bed, null, null, post, Direction.EAST, null, null, false);
        TownResident.watched = true;
        TownResidents.Town town = new TownResidents.Town(bed.asLong() ^ System.nanoTime() << 16, "test", List.of(p), STRAIGHT, l -> clock[0]);
        int stuck0 = TownWatch.stuck;
        TownWatch w = watchman(h, town);
        h.startSequence()
                .thenExecuteAfter(5, () -> {
                    check(h, w.isSleeping(), "the day watch should lie abed at night");
                    clock[0] = DAY;
                })
                .thenWaitUntil(() -> check(h, w.posted && w.going == null && w.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(post)) < 1.5,
                        "in the morning he should walk to his post, now at " + w.position()))
                .thenExecute(() -> {
                    check(h, w.duty() == TownGuard.Duty.SENTRY, "at the gate he stands sentry");
                    clock[0] = 16500; // 22:30
                })
                .thenWaitUntil(() -> check(h, w.isSleeping(), "at night he should walk back and lie down, now at " + w.position()))
                .thenExecute(() -> {
                    check(h, TownWatch.stuck == stuck0, "he should never get stuck");
                    h.succeed();
                });
    }

    /** Roads straight from one place to the other, a waypoint every five blocks. */
    private static final TownResidents.Ways STRAIGHT = (from, to) -> {
        List<BlockPos> out = new java.util.ArrayList<>();
        int n = (int) Math.ceil(Math.sqrt(from.distSqr(to)) / 5);
        for (int k = 1; k < n; k++) out.add(new BlockPos(from.getX() + (to.getX() - from.getX()) * k / n, from.getY(), from.getZ() + (to.getZ() - from.getZ()) * k / n));
        return out;
    };

    /** One gatehouse after the other of the preview wall, set down with its passage middle at rel 8,1,8; the night's gatekeeper walks from 16 blocks inside to his post. */
    private static void gatePosts(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        TownWall wall = TownWallPreview.wall();
        long[] clock = {DAY};
        int stuck0 = TownWatch.stuck;
        TownResident.watched = true; // he walks every step, as with a player by
        TownWatch[] keeper = {null};
        var seq = h.startSequence();
        for (TownWall.Gate g : wall.gates()) {
            Medieval.Post post = wall.posts().stream().filter(p -> p.job().equals("gatekeeper") && p.at().closerThan(g.middle(), 20)).findFirst().orElseThrow();
            BlockPos shift = h.absolutePos(new BlockPos(8, 1, 8)).subtract(g.middle()), at = post.at().offset(shift);
            seq.thenExecute(() -> {
                clock[0] = DAY;
                for (int x = -14; x <= 30; x++)
                    for (int z = -14; z <= 30; z++)
                        for (int y = 0; y <= TownWall.WALK + 4; y++) level.setBlock(h.absolutePos(new BlockPos(x, y, z)), (y == 0 ? Blocks.STONE : Blocks.AIR).defaultBlockState(), 2);
                BlockPos m = g.middle();
                wall.emit(m.getX() - 22, m.getZ() - 22, m.getX() + 22, m.getZ() + 22, (p, s) -> {
                    if (p.getY() >= m.getY() && p.getY() <= m.getY() + TownWall.WALK + 3) level.setBlock(p.offset(shift), s, 2);
                });
                GateWinchBlockEntity w = (GateWinchBlockEntity) level.getBlockEntity(g.winch().offset(shift));
                w.configure(g.foot().offset(shift), g.along(), g.width(), g.height(), g.height());
                w.night = () -> clock[0] == NIGHT;
                check(h, at.getY() == m.getY() + shift.getY(), "the gatekeeper's post should be on the passage's floor, not up in the hall: " + at.toShortString());
                BlockPos d = post.at().subtract(g.foot());
                check(h, d.getX() * g.out().getStepX() + d.getZ() * g.out().getStepZ() < 0, "his post should be inside the grille");
                BlockPos bed = m.offset(shift).relative(g.out(), -16);
                TownResidents.Person p = new TownResidents.Person(0, "gatekeeper", 0, bed, null, null, at, post.facing(), null, null, true);
                keeper[0] = watchman(h, new TownResidents.Town(bed.asLong() ^ System.nanoTime() << 16, "test", List.of(p), STRAIGHT, l -> clock[0]));
            }).thenExecuteAfter(5, () -> {
                check(h, !keeper[0].posted, "by day the night's gatekeeper should be off watch");
                clock[0] = NIGHT;
            }).thenWaitUntil(() -> check(h, keeper[0].posted && keeper[0].going == null && keeper[0].position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(at)) < 1.0,
                    "at nightfall the gatekeeper should reach his post " + at.toShortString() + " at the gate facing " + g.out() + ", now at " + keeper[0].position()))
                    .thenExecuteAfter(40, () -> { // stood a while: body, head and look all out through the gate, not at a wall or a door
                        float want = g.out().toYRot();
                        com.mechanical.Mechanical.LOGGER.info("town_gate_posts: gate out {} ({}): yRot {} body {} head {} at {} post {}", g.out(), want, keeper[0].getYRot(),
                                keeper[0].yBodyRot, keeper[0].getYHeadRot(), keeper[0].position(), at.toShortString());
                        for (float yaw : new float[] {keeper[0].getYRot(), keeper[0].yBodyRot, keeper[0].getYHeadRot()})
                            check(h, Math.abs(net.minecraft.util.Mth.wrapDegrees(yaw - want)) < 30, "at his post he should face out through the gate (" + g.out() + ", "
                                    + want + "): yRot " + keeper[0].getYRot() + " body " + keeper[0].yBodyRot + " head " + keeper[0].getYHeadRot());
                        check(h, TownWatch.stuck == stuck0, "he should never get stuck on the way");
                        check(h, keeper[0].getOffhandItem().is(net.minecraft.world.item.Items.LANTERN), "the night watch should carry a lantern");
                        com.mechanical.Mechanical.LOGGER.info("town_gate_posts: gatekeeper at his post facing {} after {} ticks", g.out(), keeper[0].tickCount);
                        keeper[0].discard();
                    });
        }
        seq.thenExecute(h::succeed);
    }

    private TownWatchTest() {}
}
