package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.mechanical.Calendar;
import com.mechanical.village.TownResident.Place;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.properties.BedPart;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Town residents on a little land of their own (a bed, a way of waypoints, a workplace): town_resident_day: set down asleep at
 * night, at work by day; walks from bed to work and back to bed by the clock. town_resident_unstuck: past a wall across the
 * way, through a door into a hut and back again, with nobody stuck. town_resident_replace: one who dies has a newcomer in its
 * bed after the days have passed, not before. town_resident_plan: a whole land's residents, each with a bed, a post and a way
 * along the roads from home to work with no gap in it.
 */
@EventBusSubscriber(modid = MODID)
public final class TownResidentTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] NAMES = {"town_resident_day", "town_resident_unstuck", "town_resident_replace", "town_resident_plan"};

    static {
        TEST_FUNCTIONS.register(NAMES[0], () -> TownResidentTest::day);
        TEST_FUNCTIONS.register(NAMES[1], () -> TownResidentTest::unstuck);
        TEST_FUNCTIONS.register(NAMES[2], () -> TownResidentTest::replace);
        TEST_FUNCTIONS.register(NAMES[3], () -> TownResidentTest::plan);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
        TownLordTest.init(modEventBus);
        TownGuildTest.init(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "town_residents"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String n : NAMES)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, n), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION,
                    Identifier.fromNamespaceAndPath(MODID, n)), com.mechanical.TestArea.of(env, 3000, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    /** Clock times (06:00 is 0): 02:00, 08:30, 22:30, well inside their hours whichever way a resident is early or late. */
    private static final long NIGHT = 20000, MORNING = 2500, LATE = 16500;

    /** A stone floor, a bed with its head south at rel -10, 1, -10, and a town of one whose ways are straight lines. */
    private static TownResidents.Town land(GameTestHelper h, long[] clock, BlockPos post, Direction facing, BlockPos workDoor) {
        ServerLevel level = h.getLevel();
        for (int x = -14; x <= 30; x++)
            for (int z = -14; z <= 30; z++) {
                level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 1; y <= 4; y++) level.setBlock(h.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState(), 3);
            }
        BlockPos bed = h.absolutePos(new BlockPos(-10, 1, -10));
        var red = Blocks.BED.pick(DyeColor.RED).defaultBlockState().setValue(BedBlock.FACING, Direction.SOUTH);
        level.setBlock(bed, red.setValue(BedBlock.PART, BedPart.HEAD), 3);
        level.setBlock(bed.north(), red.setValue(BedBlock.PART, BedPart.FOOT), 3);
        TownResidents.Person p = new TownResidents.Person(0, "farmer", TownResidents.LOOKS.get("farmer"), bed, h.absolutePos(new BlockPos(-10, 1, -6)), null,
                post, facing, workDoor, null, false);
        TownResident.watched = true;
        TownResidents.Ways straight = (from, to) -> {
            List<BlockPos> out = new ArrayList<>();
            int n = (int) Math.ceil(Math.sqrt(from.distSqr(to)) / 5);
            for (int k = 1; k < n; k++) out.add(new BlockPos(from.getX() + (to.getX() - from.getX()) * k / n, from.getY(), from.getZ() + (to.getZ() - from.getZ()) * k / n));
            return out;
        };
        return new TownResidents.Town(bed.asLong() ^ System.nanoTime() << 16, "test", List.of(p), straight, l -> clock[0]);
    }

    private static TownResident one(GameTestHelper h) {
        List<TownResident> all = h.getLevel().getEntitiesOfClass(TownResident.class, new AABB(Vec3.atCenterOf(h.absolutePos(new BlockPos(-16, -2, -16))),
                Vec3.atCenterOf(h.absolutePos(new BlockPos(32, 6, 32)))), TownResident::isAlive);
        if (all.size() != 1) throw h.assertionException("one resident expected, " + all.size() + " found");
        return all.getFirst();
    }

    private static boolean atPost(TownResident r) {
        return r.at == Place.WORK && r.going == null && r.mode() == 2 && r.position().distanceTo(Vec3.atBottomCenterOf(r.person.post())) < 1.0;
    }

    private static void day(GameTestHelper h) {
        long[] clock = {NIGHT};
        BlockPos post = h.absolutePos(new BlockPos(26, 1, 26));
        TownResidents.Town town = land(h, clock, post, Direction.EAST, null);
        int stuck0 = TownResident.stuck;
        h.startSequence()
                .thenExecute(() -> check(h, TownResidents.tick(h.getLevel(), town, true) == 1, "at night the resident should be set down"))
                .thenExecuteAfter(5, () -> {
                    TownResident r = one(h);
                    check(h, r.isSleeping() && r.getSleepingPos().orElseThrow().equals(town.people().getFirst().bed()), "set down at night it should lie asleep in its bed");
                    check(h, TownResidents.tick(h.getLevel(), town, true) == 0, "nobody is set down twice");
                    r.discard(); // a player went away and came back in the morning: set down at work
                    clock[0] = MORNING;
                    TownResidents.tick(h.getLevel(), town, true);
                })
                .thenExecuteAfter(5, () -> {
                    TownResident r = one(h);
                    check(h, atPost(r), "set down by day it should stand at its post at work, not " + r.at + " at " + r.position());
                    r.discard(); // and again at night: this time it walks to work in the morning
                    clock[0] = NIGHT;
                    TownResidents.tick(h.getLevel(), town, true);
                })
                .thenExecuteAfter(5, () -> clock[0] = MORNING)
                .thenWaitUntil(() -> {
                    TownResident r = one(h);
                    check(h, !r.isSleeping() && atPost(r), "it should have walked from its bed to work, now " + r.at + "/" + r.going + " at " + r.position());
                })
                .thenExecute(() -> clock[0] = LATE)
                .thenWaitUntil(() -> check(h, one(h).isSleeping(), "of a night it should walk home and lie down in its bed, now at " + one(h).position()))
                .thenExecute(() -> {
                    check(h, TownResident.stuck == stuck0, "nobody should have got stuck");
                    h.succeed();
                });
    }

    private static void unstuck(GameTestHelper h) {
        long[] clock = {LATE};
        ServerLevel level = h.getLevel();
        BlockPos post = h.absolutePos(new BlockPos(25, 1, 26)), door = h.absolutePos(new BlockPos(25, 1, 22));
        TownResidents.Town town = land(h, clock, post, Direction.SOUTH, door.north(2));
        for (int x = -4; x <= 14; x++) for (int y = 1; y <= 3; y++) level.setBlock(h.absolutePos(new BlockPos(x, y, 8)), Blocks.COBBLESTONE.defaultBlockState(), 3);
        for (int x = 22; x <= 28; x++) // the hut, its door in the north wall
            for (int z = 22; z <= 29; z++)
                for (int y = 1; y <= 3; y++)
                    if (x == 22 || x == 28 || z == 22 || z == 29) level.setBlock(h.absolutePos(new BlockPos(x, y, z)), Blocks.COBBLESTONE.defaultBlockState(), 3);
        level.setBlock(door, Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.LOWER), 3);
        level.setBlock(door.above(), Blocks.OAK_DOOR.defaultBlockState().setValue(DoorBlock.FACING, Direction.SOUTH).setValue(DoorBlock.HALF, DoubleBlockHalf.UPPER), 3);
        int stuck0 = TownResident.stuck;
        h.startSequence()
                .thenExecute(() -> TownResidents.tick(level, town, true))
                .thenExecuteAfter(5, () -> clock[0] = MORNING)
                .thenWaitUntil(() -> check(h, atPost(one(h)), "it should get past the wall and through the door to its post, now at " + one(h).position()))
                .thenExecuteAfter(30, () -> {
                    check(h, !level.getBlockState(door).getValue(DoorBlock.OPEN), "it should shut the door behind it");
                    clock[0] = LATE;
                })
                .thenWaitUntil(() -> check(h, one(h).isSleeping(), "it should find its way back out and home to bed, now at " + one(h).position()))
                .thenExecute(() -> clock[0] = MORNING)
                .thenWaitUntil(() -> check(h, atPost(one(h)), "and to work again, now at " + one(h).position()))
                .thenExecute(() -> {
                    check(h, TownResident.stuck == stuck0, (TownResident.stuck - stuck0) + " times it got stuck and was set down");
                    h.succeed();
                });
    }

    private static void replace(GameTestHelper h) {
        long[] clock = {MORNING};
        TownResidents.Town town = land(h, clock, h.absolutePos(new BlockPos(6, 1, 6)), Direction.NORTH, null);
        ServerLevel level = h.getLevel();
        java.util.UUID[] first = new java.util.UUID[1];
        h.startSequence()
                .thenExecute(() -> TownResidents.tick(level, town, true))
                .thenExecuteAfter(5, () -> {
                    TownResident r = one(h);
                    first[0] = r.getUUID();
                    r.kill(level);
                })
                .thenExecuteAfter(5, () -> {
                    long st = TownResidents.Roster.get(level).get(town.key(), 0);
                    check(h, TownResidents.deadSince(st) == Calendar.day(clock[0]), "the roster should have it dead since today");
                    check(h, TownResidents.tick(level, town, true) == 0, "nobody should move into its bed the same day");
                    clock[0] += (TownResidents.REPLACE_DAYS - 1) * (long) Calendar.CLOCK_DAY;
                    check(h, TownResidents.tick(level, town, true) == 0, "nor before " + TownResidents.REPLACE_DAYS + " days have passed");
                    clock[0] += Calendar.CLOCK_DAY;
                    check(h, TownResidents.tick(level, town, true) == 1, "after " + TownResidents.REPLACE_DAYS + " days a newcomer should move in");
                })
                .thenExecuteAfter(5, () -> {
                    TownResident r = one(h);
                    long st = TownResidents.Roster.get(level).get(town.key(), 0);
                    check(h, !r.getUUID().equals(first[0]) && atPost(r), "the newcomer should be someone new, at work");
                    check(h, TownResidents.deadSince(st) < 0 && TownResidents.generation(st) == 1, "the roster should have the bed's second resident alive");
                    h.succeed();
                });
    }

    private static void plan(GameTestHelper h) {
        TownLand t = new TownLand(new com.mechanical.worldgen.region.TownSites.Site(3000, -500, 4242, 5, com.mechanical.worldgen.region.TownSites.LARGE), Heraldry.DEFAULT,
                (x, z) -> 80 + (int) Math.round(7 * Math.sin(x / 60.0) * Math.cos(z / 75.0)));
        List<TownResidents.Person> people = TownResidents.people(t);
        TownResidents.Roads roads = new TownResidents.Roads(t);
        java.util.Map<String, Integer> jobs = new java.util.TreeMap<>();
        int far = 0, square = 0;
        for (TownResidents.Person p : people) {
            jobs.merge(p.job(), 1, Integer::sum);
            if (p.rest() != null) square++;
            if (p.homeDoor() == null) continue; // the castle's folk stay inside it
            BlockPos a = p.homeDoor(), b = p.workDoor() != null ? p.workDoor() : p.post();
            List<BlockPos> way = new ArrayList<>(roads.between(a, b));
            way.addFirst(a);
            way.add(b);
            for (int i = 1; i < way.size(); i++) {
                double gap = Math.sqrt(way.get(i).distSqr(way.get(i - 1)));
                check(h, gap < 12, p.job() + " " + p.slot() + ": a gap of " + Math.round(gap) + " between waypoints at " + way.get(i).toShortString());
                far = Math.max(far, (int) gap);
                BlockPos w = way.get(i);
                if (i < way.size() - 1 && t.kind(w.getX() - t.cx, w.getZ() - t.cz) == TownLand.SQUARE) // the doors and posts at the ends are checked as such
                    check(h, TownResidents.roomy(t, w), p.job() + " " + p.slot() + ": a waypoint on the square's " + id(block(t, w)) + " at " + w.toShortString());
            }
        }
        com.mechanical.Mechanical.LOGGER.info("town_resident_plan: {} residents ({} beds), {} break on the square, widest step {}; {}", people.size(), t.beds(), square, far, jobs);
        check(h, people.size() >= 70, "only " + people.size() + " residents");
        check(h, jobs.getOrDefault("baker", 0) >= 1 && jobs.getOrDefault("innkeeper", 0) == 1 && jobs.getOrDefault("smith", 0) == 1, "a baker, an innkeeper and a smith: " + jobs);
        spots(h, t, people, "large: ");
        TownLand small = new TownLand(new com.mechanical.worldgen.region.TownSites.Site(3000, -500, 977, 2, com.mechanical.worldgen.region.TownSites.SMALL), Heraldry.DEFAULT, (x, z) -> 80);
        spots(h, small, TownResidents.people(small), "small: ");
        h.succeed();
    }

    /** What the town's plans have at p (the first that has anything), or null. */
    private static net.minecraft.world.level.block.state.@org.jspecify.annotations.Nullable BlockState block(TownLand t, BlockPos p) {
        int x = p.getX() - t.cx, z = p.getZ() - t.cz;
        for (TownLand.Building b : t.touching(x, z, x, z)) {
            var s = t.drawn(b).plan().blocks.get(p);
            if (s != null) return s;
        }
        return null;
    }

    private static String id(net.minecraft.world.level.block.state.@org.jspecify.annotations.Nullable BlockState s) {
        return s == null ? "" : net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
    }

    /**
     * Where they stand: breaks on the square on bare ground (no fountain, bench, stall or awning), no two on one spot; every post free of
     * anything solid and of water; the smith at his anvil, a stall keeper at the counter, the ruler before the high seat, all facing it.
     */
    private static void spots(GameTestHelper h, TownLand t, List<TownResidents.Person> people, String what) {
        java.util.Set<BlockPos> rests = new java.util.HashSet<>();
        List<String> bad = new ArrayList<>(), facingNothing = new ArrayList<>();
        String ruler = TownResidents.ruler(t.site.seed());
        for (TownResidents.Person p : people) {
            String who = p.job() + " " + p.slot() + " at " + p.post().toShortString();
            if (p.rest() != null && !TownWatch.JOBS.contains(p.job())) { // the watch's is the next post of its round
                if (!TownResidents.bare(t, p.rest())) bad.add(who + " takes its break in the way of " + id(block(t, p.rest())) + " at " + p.rest().toShortString());
                if (!rests.add(p.rest())) bad.add(who + " takes its break on a spot already taken, " + p.rest().toShortString());
            }
            if (!TownResidents.roomy(t, p.post())) bad.add(who + " stands in " + id(block(t, p.post())) + "/" + id(block(t, p.post().above())) + " or water");
            String ahead = id(block(t, p.post().relative(p.facing()))), behind = id(block(t, p.post().relative(p.facing().getOpposite())));
            if (p.job().equals("smith") && !ahead.contains("anvil")) bad.add(who + " should face his anvil, not " + ahead);
            if (p.job().equals("stallkeeper") && !ahead.contains("stall_counter")) bad.add(who + " should face the stall's counter, not " + ahead);
            if (p.job().equals(ruler) && !behind.contains("high_seat")) bad.add(who + " should stand at the high seat, not before " + behind);
            if (ahead.isEmpty() && !p.job().equals("farmer")) facingNothing.add(p.job());
            if (p.job().equals("guild_train")) { // room to swing a staff or a blade: nothing next to it, its mark a cell off
                for (net.minecraft.core.Direction d : net.minecraft.core.Direction.Plane.HORIZONTAL)
                    if (d != p.facing() && !TownResidents.roomy(t, p.post().relative(d))) bad.add(who + " trains pressed against " + id(block(t, p.post().relative(d))));
                if (!TownResidents.roomy(t, p.post().relative(p.facing()))) bad.add(who + " stands right in its mark, " + id(block(t, p.post().relative(p.facing()))));
            }
            if ((p.job().equals("farmer") || p.job().equals("farmhand")) && !TownResidents.swing(t, p.post(), p.facing()))
                bad.add(who + " has no room for its hoe facing " + p.facing());
        }
        com.mechanical.Mechanical.LOGGER.info("town_resident_plan {}{} breaks on distinct spots; posts facing nothing: {}", what, rests.size(), facingNothing);
        check(h, bad.isEmpty(), what + bad.size() + " badly placed: " + bad);
    }

    private TownResidentTest() {}
}
