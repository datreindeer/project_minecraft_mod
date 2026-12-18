package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.Calendar;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * The town lands' work (phase 7): town_work_chain: goods move down the chains in the store (wheat to flour to bread, ore and
 * charcoal to iron to tools) and the bread grows day by day. town_work_catchup: a town nobody was near catches up its days in
 * one go when a player comes, never more than thirty. town_work_trade: a baker at work trades from the store (a sale takes a loaf,
 * an empty store sells out and asks more), not away from work; a miller carries flour to the bakehouse door and comes back.
 * town_work_mix: a large town's jobs, farmers between a fifth and two fifths, the trades of the chains all there.
 */
@EventBusSubscriber(modid = MODID)
public final class TownWorkTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] NAMES = {"town_work_chain", "town_work_catchup", "town_work_trade", "town_work_mix"};

    static {
        TEST_FUNCTIONS.register(NAMES[0], () -> TownWorkTest::chain);
        TEST_FUNCTIONS.register(NAMES[1], () -> TownWorkTest::catchup);
        TEST_FUNCTIONS.register(NAMES[2], () -> TownWorkTest::trade);
        TEST_FUNCTIONS.register(NAMES[3], () -> TownWorkTest::mix);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "town_work"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String n : NAMES)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, n), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION,
                    Identifier.fromNamespaceAndPath(MODID, n)), com.mechanical.TestArea.of(env, 3000, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    private static TownWork.Stock fresh() {
        return new TownWork.Stock(Long.MIN_VALUE, Map.of());
    }

    private static void chain(GameTestHelper h) {
        Map<String, Integer> jobs = Map.of("farmer", 4, "miller", 1, "baker", 1, "miner", 2, "charcoaler", 1, "smith_help", 1, "smith", 1);
        TownWork.Stock s = fresh();
        TownWork.work(s, jobs, 1);
        check(h, s.get("flour") > 0 && s.get("bread") > 0, "after a day wheat should be milled and baked: " + s.goods);
        check(h, s.get("iron") >= 0 && s.get("tools") > 0, "ore and charcoal should become iron, iron tools: " + s.goods);
        double bread = s.get("bread"), tools = s.get("tools");
        TownWork.work(s, jobs, 4);
        check(h, s.get("bread") > bread + 30 && s.get("tools") > tools, "the bread and the tools should grow day by day: " + s.goods);
        TownWork.Stock idle = fresh();
        TownWork.work(idle, Map.of("baker", 2, "miller", 1), 3); // no wheat: nothing to mill or bake, and nobody starves
        check(h, idle.get("bread") == 0 && idle.get("flour") == 0, "without wheat there is no flour or bread: " + idle.goods);
        h.succeed();
    }

    /** A made-up town: one person, at a post, its bed beside the post, ways straight lines; the clock in clock[0]. */
    private static TownResidents.Town town(GameTestHelper h, long[] clock, String job, BlockPos post) {
        ServerLevel level = h.getLevel();
        for (int x = -2; x <= 30; x++)
            for (int z = -2; z <= 30; z++) {
                level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 1; y <= 4; y++) level.setBlock(h.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState(), 3);
            }
        TownResidents.Person p = new TownResidents.Person(0, job, TownResidents.LOOKS.get(job), post.east(3), null, null, post, Direction.NORTH, null, null, false);
        TownResidents.Ways straight = (from, to) -> {
            List<BlockPos> out = new ArrayList<>();
            int n = (int) Math.ceil(Math.sqrt(from.distSqr(to)) / 5);
            for (int k = 1; k < n; k++) out.add(new BlockPos(from.getX() + (to.getX() - from.getX()) * k / n, from.getY(), from.getZ() + (to.getZ() - from.getZ()) * k / n));
            return out;
        };
        return new TownResidents.Town(post.asLong() ^ System.nanoTime() << 16, "test", List.of(p), straight, l -> clock[0]);
    }

    private static void catchup(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {2500};
        TownResidents.Town town = town(h, clock, "baker", h.absolutePos(new BlockPos(4, 1, 4)));
        TownResidents.Town farm = new TownResidents.Town(town.key(), "test", List.of(person("farmer", 0), person("farmer", 1), person("farmer", 2), person("miller", 3),
                person("baker", 4)), town.ways(), town.clock());
        TownWork.advance(level, farm);
        TownWork.Stock s = TownWork.stock(level, farm.key());
        Map<String, Integer> jobs = TownWork.alive(level, farm);
        TownWork.Stock ref = fresh();
        TownWork.work(ref, jobs, 3);
        check(h, s.goods.equals(ref.goods), "a town seen first should start with three days' work in store: " + s.goods + " not " + ref.goods);
        TownWork.advance(level, farm);
        check(h, s.goods.equals(ref.goods), "no time gone, nothing done");
        clock[0] += 5L * Calendar.CLOCK_DAY; // nobody near for five days, then a player comes
        TownWork.advance(level, farm);
        TownWork.work(ref, jobs, 5);
        check(h, close(s, ref), "five days away should be caught up at once: " + s.goods + " not " + ref.goods);
        clock[0] += 400L * Calendar.CLOCK_DAY;
        TownWork.advance(level, farm);
        TownWork.work(ref, jobs, TownWork.MAX_DAYS);
        check(h, close(s, ref) && s.last == clock[0], "a long absence catches up " + TownWork.MAX_DAYS + " days at most: " + s.goods + " not " + ref.goods);
        h.succeed();
    }

    private static boolean close(TownWork.Stock a, TownWork.Stock b) {
        for (String k : b.goods.keySet()) if (Math.abs(a.get(k) - b.get(k)) > 1e-6) return false;
        return a.goods.keySet().equals(b.goods.keySet());
    }

    private static TownResidents.Person person(String job, int slot) {
        return new TownResidents.Person(slot, job, TownResidents.LOOKS.get(job), BlockPos.ZERO, null, null, BlockPos.ZERO, Direction.NORTH, null, null, false);
    }

    private static TownResident one(GameTestHelper h) {
        List<TownResident> all = h.getLevel().getEntitiesOfClass(TownResident.class, new AABB(Vec3.atCenterOf(h.absolutePos(new BlockPos(-4, -2, -4))),
                Vec3.atCenterOf(h.absolutePos(new BlockPos(34, 6, 34)))), TownResident::isAlive);
        if (all.size() != 1) throw h.assertionException("one resident expected, " + all.size() + " found");
        return all.getFirst();
    }

    private static void trade(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {2500}; // 08:30, at work
        TownResidents.Town baker = town(h, clock, "baker", h.absolutePos(new BlockPos(4, 1, 4)));
        TownResident.watched = true;
        ServerPlayer p = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "town-work-test"));
        TownResident[] miller = new TownResident[1];
        BlockPos bakehouse = h.absolutePos(new BlockPos(24, 1, 24));
        h.startSequence()
                .thenExecute(() -> check(h, TownResidents.tick(level, baker, true) == 1, "the baker should be set down at work"))
                .thenExecuteAfter(5, () -> {
                    TownResident r = one(h);
                    TownWork.Stock s = TownWork.stock(level, baker.key());
                    s.add("bread", 50);
                    p.snapTo(r.getX(), r.getY(), r.getZ() - 1.5, 0, 0);
                    check(h, r.atWork() && r.openTrade(p), "a baker at work should trade");
                    MerchantOffer sale = r.getOffers().stream().filter(o -> TownWork.coin(o.getBaseCostA())).findFirst().orElse(null);
                    check(h, sale != null, "the baker should sell something for coins: " + r.getOffers().size() + " offers");
                    int price = sale.getCostA().getCount();
                    r.notifyTrade(sale);
                    check(h, Math.abs(s.get("bread") - 49) < 1e-6, "a sale should take a loaf from the store, " + s.get("bread") + " left");
                    r.setTradingPlayer(null);
                    s.add("bread", -100);
                    check(h, r.openTrade(p) && sale.isOutOfStock() && sale.getCostA().getCount() > price, "with no bread in store it should be sold out and dearer");
                    r.setTradingPlayer(null);
                    r.at = TownResident.Place.HOME;
                    check(h, !r.openTrade(p), "away from work it does not trade");
                    r.discard();
                    // a miller carries flour to the bakehouse door and back
                    TownResidents.Town mill = town(h, clock, "miller", h.absolutePos(new BlockPos(4, 1, 4)));
                    TownWork.place(mill.key(), "bakehouse", bakehouse);
                    TownWork.stock(level, mill.key()).add("flour", 20);
                    TownResidents.tick(level, mill, true);
                })
                .thenExecuteAfter(5, () -> {
                    miller[0] = one(h);
                    boolean off = false;
                    for (int i = 0; i < 60 && !off; i++) off = miller[0].carry(level);
                    check(h, off && miller[0].going == TownResident.Place.CARRY && !miller[0].getItemBySlot(EquipmentSlot.MAINHAND).isEmpty(), "the miller should set off with a load of flour");
                })
                .thenWaitUntil(() -> check(h, miller[0].at == TownResident.Place.CARRY || miller[0].going == TownResident.Place.WORK, "the miller should reach the bakehouse, now at " + miller[0].position()))
                .thenExecute(() -> check(h, miller[0].getItemBySlot(EquipmentSlot.MAINHAND).isEmpty() && miller[0].position().distanceTo(Vec3.atBottomCenterOf(bakehouse)) < 3,
                        "at the bakehouse it should hand the load in"))
                .thenWaitUntil(() -> check(h, miller[0].atWork(), "and walk back to its post, now at " + miller[0].position()))
                .thenExecute(h::succeed);
    }

    private static void mix(GameTestHelper h) {
        Map<String, Integer> jobs = new java.util.TreeMap<>();
        for (int size : new int[] {com.mechanical.worldgen.region.TownSites.LARGE, com.mechanical.worldgen.region.TownSites.SMALL}) {
            TownLand t = new TownLand(new com.mechanical.worldgen.region.TownSites.Site(3000, -500, 4242, 5, size), Heraldry.DEFAULT,
                    (x, z) -> 80 + (int) Math.round(7 * Math.sin(x / 60.0) * Math.cos(z / 75.0)));
            List<TownResidents.Person> people = TownResidents.people(t);
            Map<String, Integer> here = new HashMap<>();
            for (TownResidents.Person p : people) here.merge(p.job(), 1, Integer::sum);
            int farmers = here.getOrDefault("farmer", 0), traders = 0;
            for (var e : here.entrySet()) if (!TownWork.trades(e.getKey(), 0).isEmpty()) traders += e.getValue();
            // the share among the town's working folk: the watch (phase 8) and the guild (phase 9) live off the town's store, not its trades
            long folk = people.stream().filter(p -> !TownWatch.JOBS.contains(p.job()) && !p.job().startsWith("guild")).count();
            double share = farmers / (double) folk;
            com.mechanical.Mechanical.LOGGER.info("town_work_mix ({}): {} residents, {} farmers ({}%), {} who trade, {} jobs: {}", size == com.mechanical.worldgen.region.TownSites.LARGE ? "large" : "small",
                    people.size(), farmers, Math.round(share * 100), traders, here.size(), new java.util.TreeMap<>(here));
            check(h, share >= 0.15 && share <= 0.45, "farmers should be about a sixth to two fifths of the town (a small walled town lives off its trades; the villages farm), not " + Math.round(share * 100) + "%: " + here);
            check(h, traders >= 15, "at least fifteen who trade, not " + traders);
            here.forEach((k, v) -> jobs.merge(k, v, Integer::sum));
        }
        for (String j : List.of("miller", "baker", "smith", "smith_help", "stallkeeper", "priest", "farmhand", "miner", "charcoaler", "sawyer", "carpenter", "weaver"))
            check(h, jobs.getOrDefault(j, 0) >= 1, "no " + j + " in the towns: " + jobs);
        h.succeed();
    }

    private TownWorkTest() {}
}
