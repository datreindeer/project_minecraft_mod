package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.mechanical.Coins;
import com.mechanical.people.OakQuests.Task;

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
import net.minecraft.world.entity.Mob;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * docs/town-life-plan.md, phases 8-12 (the towns' tasks). town_board_daily: a board of 3 to 5 notices a day, the same all day and
 * for everyone, its goods the store's shortest, a new board the next day. town_board_deliver: goods brought fill the store and are
 * paid once; two notices at a time. town_board_cull: only the notice's own wolves count, and their deaths pay at the herder.
 * town_board_escort: the cart walks its legs to the village and is paid there; its leader killed, the notice fails and its paper
 * goes. town_board_missing: the lost one is set down out there, waits until found, follows the player and is paid for at home.
 * town_request_baker: the baker asks for wheat only while the store is short of flour, and what is brought goes into it.
 * town_request_favour: each request done takes a twentieth off that resident's prices, never more than a quarter, and no one
 * else's. town_request_harvest: helping the farmer, crops round the fields may be cut and sown, nothing else, and only there.
 * town_defence_reward: a night's kills are paid from the next dawn, once, with more for a Blood Moon; a night of too few is paid
 * but not counted defended. town_watch_badge: the third night defended brings the Watch Badge, and worn on the neck it makes one
 * of the watch.
 */
@EventBusSubscriber(modid = MODID)
public final class TownQuestsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    static final Map<String, Consumer<GameTestHelper>> TESTS = new java.util.LinkedHashMap<>();

    static {
        TESTS.put("town_board_daily", TownQuestsTest::daily);
        TESTS.put("town_board_deliver", TownQuestsTest::deliver);
        TESTS.put("town_board_cull", TownQuestsTest::cull);
        TESTS.put("town_board_escort", TownQuestsTest::escort);
        TESTS.put("town_board_missing", TownQuestsTest::missing);
        TESTS.put("town_request_baker", TownQuestsTest::requestBaker);
        TESTS.put("town_request_favour", TownQuestsTest::requestFavour);
        TESTS.put("town_request_harvest", TownQuestsTest::requestHarvest);
        TESTS.put("town_defence_reward", TownQuestsTest::defenceReward);
        TESTS.put("town_watch_badge", TownQuestsTest::watchBadge);
        TESTS.forEach((n, f) -> TEST_FUNCTIONS.register(n, () -> f));
    }

    static void init(IEventBus bus) {
        TEST_FUNCTIONS.register(bus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "town_quests"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String n : TESTS.keySet())
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, n), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION,
                    Identifier.fromNamespaceAndPath(MODID, n)), com.mechanical.TestArea.of(env, 3000, true)));
    }

    static void check(GameTestHelper h, boolean ok, String what) {
        TownLifeTest.check(h, ok, what);
    }

    /** A made-up town of these jobs, one each, in a row at work (08:30 by clock[0]); its store full but for wheat. */
    static TownResidents.Town town(GameTestHelper h, long[] clock, String... jobs) {
        TownResidents.Town one = TownLifeTest.town(h, clock, jobs[0], h.absolutePos(new BlockPos(4, 1, 4)));
        List<TownResidents.Person> people = new ArrayList<>();
        for (int i = 0; i < jobs.length; i++) {
            BlockPos post = h.absolutePos(new BlockPos(4 + i * 4, 1, 4));
            people.add(new TownResidents.Person(i, jobs[i], TownResidents.LOOKS.getOrDefault(jobs[i], 0), post.south(3), null, null, post, Direction.NORTH, null, null, false));
        }
        TownResidents.Town town = new TownResidents.Town(one.key(), "Testby", people, one.ways(), one.clock());
        TownWork.Stock s = TownWork.stock(h.getLevel(), town.key());
        s.last = Long.MAX_VALUE; // nobody's work counted on top
        for (String g : TownNotices.WANTS.keySet()) s.add(g, g.equals("wheat") ? -1000 : 100);
        return town;
    }

    static TownResident resident(GameTestHelper h, String job) {
        return h.getLevel().getEntitiesOfClass(TownResident.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(64),
                r -> r.isAlive() && r.person != null && r.person.job().equals(job)).stream().findFirst().orElseThrow(() -> h.assertionException("no " + job + ": "
                + h.getLevel().getEntitiesOfClass(TownResident.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(200)).stream()
                        .map(r -> (r.person == null ? "?" : r.person.job()) + "@" + r.blockPosition() + (r.isAlive() ? "" : " dead")).toList() + " near " + h.absolutePos(BlockPos.ZERO)));
    }

    static int index(List<TownNotices.Notice> board, Task task, String what) {
        for (int i = 0; i < board.size(); i++) if (board.get(i).task() == task && (what == null || board.get(i).what().equals(what))) return i;
        return -1;
    }

    private static void daily(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {40 * com.mechanical.Calendar.CLOCK_DAY + 2500};
        TownResidents.Town town = town(h, clock, "miller", "smith", "weaver", "shepherd", "sawyer");
        List<TownNotices.Notice> a = TownNotices.board(level, town);
        check(h, a.size() >= 3 && a.size() <= 5, "3 to 5 notices: " + a.size());
        check(h, a.equals(TownNotices.board(level, town)), "the same board all day");
        check(h, index(a, Task.BRING, "wheat") >= 0, "wheat, the store's shortest good, is asked for: " + a);
        ServerPlayer p = TownLifeTest.player(level, "board-a"), q = TownLifeTest.player(level, "board-b");
        TownNotices.take(p, town, 0);
        TownNotices.take(q, town, 0);
        check(h, p.getInventory().countItem(TownNotices.POSTED_NOTICE.get()) == 1 && q.getInventory().countItem(TownNotices.POSTED_NOTICE.get()) == 1,
                "each player takes the same notice");
        long day = TownNotices.day(level, town);
        clock[0] += com.mechanical.Calendar.CLOCK_DAY;
        TownNotices.board(level, town);
        check(h, TownNotices.data(level).boards.get(Long.toString(town.key())).day() == day + 1, "a new board the next dawn");
        h.succeed();
    }

    private static void deliver(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {41 * com.mechanical.Calendar.CLOCK_DAY + 2500};
        TownResidents.Town town = town(h, clock, "miller", "smith", "weaver", "sawyer");
        while (TownNotices.board(level, town).size() < 4) clock[0] += com.mechanical.Calendar.CLOCK_DAY; // a day of four, to try a third
        ServerPlayer p = TownLifeTest.player(level, "board-deliver");
        TownResident.watched = true;
        h.startSequence()
                .thenExecute(() -> check(h, TownResidents.tick(level, town, true) == 4, "four residents set down"))
                .thenExecuteAfter(5, () -> {
                    List<TownNotices.Notice> board = TownNotices.board(level, town);
                    int i = index(board, Task.BRING, "wheat");
                    TownNotices.Notice n = board.get(i);
                    check(h, n.poster().equals("miller"), "the miller wants the wheat: " + n.poster());
                    TownNotices.take(p, town, i);
                    TownResident miller = resident(h, "miller");
                    p.snapTo(miller.getX(), miller.getY(), miller.getZ() + 1.5, 0, 0);
                    check(h, TownNotices.buttons(miller, p) != 0 && TownNotices.buttons(resident(h, "smith"), p) == 0, "only the miller takes the notice");
                    TownNotices.handIn(p, miller);
                    check(h, Coins.worth(p) == 0 && p.getInventory().countItem(TownNotices.POSTED_NOTICE.get()) == 1, "no wheat, no pay");
                    p.getInventory().add(new ItemStack(Items.WHEAT, 20));
                    double before = TownWork.stock(level, town.key()).get("wheat");
                    TownNotices.handIn(p, miller);
                    check(h, Coins.worth(p) == n.pay() && p.getInventory().countItem(Items.WHEAT) == 4, "paid " + Coins.worth(p) + " of " + n.pay() + " for 16 wheat");
                    check(h, TownWork.stock(level, town.key()).get("wheat") == before + n.count(), "the wheat goes into the store");
                    check(h, p.getInventory().countItem(TownNotices.POSTED_NOTICE.get()) == 0, "the notice is handed over");
                    TownNotices.take(p, town, i);
                    check(h, p.getInventory().countItem(TownNotices.POSTED_NOTICE.get()) == 0, "a notice done today is not taken again");
                    int taken = 0;
                    for (int k = 0; k < board.size(); k++) if (k != i) {
                        TownNotices.take(p, town, k);
                        taken++;
                    }
                    check(h, taken > TownNotices.MAX_TAKEN && p.getInventory().countItem(TownNotices.POSTED_NOTICE.get()) == TownNotices.MAX_TAKEN, "two notices at a time");
                    gone(h, town);
                    discardWolves(h, p);
                })
                .thenExecute(h::succeed);
    }

    /** The player's notice's wolves (only theirs: the tests stand close together). */
    static void discardWolves(GameTestHelper h, ServerPlayer p) {
        h.getLevel().getEntitiesOfClass(Mob.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(96),
                m -> m.getPersistentData().getStringOr(TownNotices.MARK, "").startsWith(p.getUUID().toString())).forEach(Mob::discard);
    }

    /** The made-up town's residents (only its own). */
    static void gone(GameTestHelper h, TownResidents.Town town) {
        h.getLevel().getEntitiesOfClass(TownResident.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(64), r -> r.town == town).forEach(TownResident::discard);
    }

    /** Today's board of the town made these notices (the tests' town has no village near and no lost). */
    static void pin(ServerLevel level, TownResidents.Town town, TownNotices.Notice... notices) {
        TownNotices.data(level).boards.put(Long.toString(town.key()), new TownNotices.Board(TownNotices.day(level, town), List.of(notices)));
    }

    /** Stone under a strip x 0..70, z -4..12 (the test's own ground ends at 30). */
    static void road(GameTestHelper h) {
        for (int x = -2; x <= 70; x++)
            for (int z = -4; z <= 12; z++) {
                h.getLevel().setBlock(h.absolutePos(new BlockPos(x, 0, z)), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
                for (int y = 1; y <= 4; y++) h.getLevel().setBlock(h.absolutePos(new BlockPos(x, y, z)), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), 3);
            }
    }

    private static void escort(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {60 * com.mechanical.Calendar.CLOCK_DAY + 2500};
        TownResidents.Town town = town(h, clock, "steward");
        road(h);
        BlockPos village = h.absolutePos(new BlockPos(46, 1, 4));
        pin(level, town, new TownNotices.Notice(Task.ESCORT, "Mudwick", 1, 150, "steward", village),
                new TownNotices.Notice(Task.ESCORT, "Farhold", 1, 150, "steward", village));
        ServerPlayer p = TownLifeTest.player(level, "board-escort"), q = TownLifeTest.player(level, "board-escort-2");
        p.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 1, 4))));
        q.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 1, 8))));
        TownNotices.take(p, town, 0);
        TownNotices.Taken t = TownNotices.data(level).of(p).getLast();
        check(h, t.who != null && level.getEntity(t.who) instanceof com.mechanical.people.Tribesperson, "the cart's caravan sets out");
        t.done |= 1; // no ambush here: the cart's guards against a pack is no test of the notice
        TownNotices.take(q, town, 1);
        TownNotices.Taken u = TownNotices.data(level).of(q).getLast();
        ((net.minecraft.world.entity.LivingEntity) level.getEntity(u.who)).kill(level);
        check(h, u.over && q.getInventory().countItem(TownNotices.POSTED_NOTICE.get()) == 0, "its leader dead, the notice fails and its paper goes");
        h.succeedWhen(() -> {
            check(h, Coins.worth(p) == 150, "the cart is not there yet: " + level.getEntity(t.who).blockPosition() + " to " + village);
            check(h, p.getInventory().countItem(TownNotices.POSTED_NOTICE.get()) == 0, "the paper is handed in");
            com.mechanical.people.Caravans.leaveAllNow((com.mechanical.people.Tribesperson) level.getEntity(t.who));
        });
    }

    private static void missing(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {61 * com.mechanical.Calendar.CLOCK_DAY + 2500};
        TownResidents.Town town = town(h, clock, "weaver");
        road(h);
        BlockPos out = h.absolutePos(new BlockPos(26, 1, 26)); // inside the test's own loaded ground
        pin(level, town, new TownNotices.Notice(Task.FIND, "Ylva", 1, 120, "weaver", out));
        ServerPlayer p = TownLifeTest.player(level, "board-missing");
        p.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(4, 1, 4))));
        TownNotices.take(p, town, 0);
        TownNotices.Taken t = TownNotices.data(level).of(p).getLast();
        h.startSequence()
                .thenExecuteAfter(30, () -> {
                    check(h, t.who != null && level.getEntity(t.who) instanceof TownResident r && TownEscorts.lost(r), "the lost one is out there: who " + t.who + " ticking " + level.isPositionEntityTicking(out) + " over " + t.over + " paper " + p.getInventory().countItem(TownNotices.POSTED_NOTICE.get()) + " notice " + TownNotices.notice(level, t) + " entity " + (t.who == null ? null : level.getEntity(t.who)));
                    TownResident lost = (TownResident) level.getEntity(t.who);
                    check(h, lost.blockPosition().closerThan(out, 3), "where the notice says: " + lost.blockPosition());
                    p.snapTo(lost.getX() + 2, lost.getY(), lost.getZ(), 0, 0);
                })
                .thenExecuteAfter(30, () -> {
                    TownResident lost = (TownResident) level.getEntity(t.who);
                    check(h, lost.blockPosition().closerThan(out, 3) && Coins.worth(p) == 0, "not found, it waits");
                    TownEscorts.found(p, lost);
                    p.snapTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(h.absolutePos(new BlockPos(5, 1, 6))));
                })
                .thenWaitUntil(() -> check(h, Coins.worth(p) == 120, "brought home, paid: " + Coins.worth(p)))
                .thenExecute(() -> check(h, level.getEntity(t.who) == null, "home, the lost one goes in"))
                .thenExecute(h::succeed);
    }

    private static void requestBaker(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {70 * com.mechanical.Calendar.CLOCK_DAY + 2500};
        TownResidents.Town town = town(h, clock, "baker");
        ServerPlayer p = TownLifeTest.player(level, "request-baker");
        TownResident.watched = true;
        h.startSequence()
                .thenExecute(() -> TownResidents.tick(level, town, true))
                .thenExecuteAfter(5, () -> {
                    TownResident baker = resident(h, "baker");
                    TownWork.Stock s = TownWork.stock(level, town.key());
                    s.add("flour", 100);
                    check(h, TownRequests.buttons(baker, p) == 0, "flour in store: the baker asks nothing");
                    s.add("flour", -1000);
                    check(h, TownRequests.buttons(baker, p) != 0, "no flour: the baker asks for help");
                    TownRequests.help(p, baker);
                    check(h, TownRequests.favour(p, baker) == 0, "nothing brought, no favour");
                    p.getInventory().add(new ItemStack(Items.WHEAT, 12));
                    TownRequests.help(p, baker);
                    check(h, p.getInventory().countItem(Items.WHEAT) == 0 && s.get("flour") == 12 && TownRequests.favour(p, baker) == 1, "the wheat goes to her flour, her favour won");
                    gone(h, town);
                })
                .thenExecute(h::succeed);
    }

    private static void requestFavour(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {71 * com.mechanical.Calendar.CLOCK_DAY + 2500};
        TownResidents.Town town = town(h, clock, "baker", "weaver");
        ServerPlayer p = TownLifeTest.player(level, "request-favour");
        TownResident.watched = true;
        h.startSequence()
                .thenExecute(() -> TownResidents.tick(level, town, true))
                .thenExecuteAfter(5, () -> {
                    TownResident baker = resident(h, "baker"), weaver = resident(h, "weaver");
                    TownWork.Stock s = TownWork.stock(level, town.key());
                    for (int i = 0; i < 8; i++) {
                        s.add("flour", -1000);
                        p.getInventory().add(new ItemStack(Items.WHEAT, 12));
                        TownRequests.help(p, baker);
                    }
                    check(h, TownRequests.favour(p, baker) == TownRequests.MAX_FAVOUR, "favour stops at " + TownRequests.MAX_FAVOUR + ": " + TownRequests.favour(p, baker));
                    check(h, TownRequests.discount(p, baker, 20) == 5 && TownRequests.discount(p, weaver, 20) == 0, "a quarter off the baker's prices, nothing off the weaver's");
                    s.add("bread", 100);
                    p.snapTo(baker.getX(), baker.getY(), baker.getZ() - 1.5, 0, 0);
                    check(h, baker.openTrade(p), "the baker trades");
                    var o = baker.getOffers().stream().filter(x -> TownWork.coin(x.getBaseCostA()) && x.getBaseCostA().getCount() >= 4).findFirst().orElse(null);
                    check(h, o == null || o.getSpecialPriceDiff() <= -(o.getBaseCostA().getCount() / 4) + 0, "her prices are lower: " + (o == null ? "-" : o.getSpecialPriceDiff()));
                    baker.setTradingPlayer(null);
                    gone(h, town);
                })
                .thenExecute(h::succeed);
    }

    private static void requestHarvest(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {72 * com.mechanical.Calendar.CLOCK_DAY + 2500};
        TownResidents.Town town = town(h, clock, "farmer");
        ServerPlayer p = TownLifeTest.player(level, "request-harvest");
        TownResident.watched = true;
        h.startSequence()
                .thenExecute(() -> TownResidents.tick(level, town, true))
                .thenExecuteAfter(5, () -> {
                    TownResident farmer = resident(h, "farmer");
                    BlockPos field = h.absolutePos(new BlockPos(10, 1, 12));
                    net.minecraft.world.level.block.state.BlockState ripe = net.minecraft.world.level.block.Blocks.WHEAT.defaultBlockState()
                            .setValue(net.minecraft.world.level.block.CropBlock.AGE, 7);
                    check(h, !TownRequests.harvest(p, field, ripe), "not helping: no cutting");
                    check(h, TownRequests.buttons(farmer, p) != 0, "the farmer asks for help");
                    TownRequests.help(p, farmer);
                    check(h, TownRequests.buttons(farmer, p) == 0, "and asks no more while you help");
                    check(h, TownRequests.harvest(p, field, ripe), "helping: the wheat may be cut");
                    check(h, !TownRequests.harvest(p, field, net.minecraft.world.level.block.Blocks.STONE.defaultBlockState()), "but nothing else");
                    check(h, !TownRequests.harvest(p, field.offset(TownRequests.FIELDS + 10, 0, 0), ripe), "and not far from the farmer's fields");
                    level.setBlock(field.below(), net.minecraft.world.level.block.Blocks.FARMLAND.defaultBlockState(), 3);
                    check(h, TownRequests.sowing(p, field.below(), null, new ItemStack(Items.WHEAT_SEEDS)), "seeds may be sown on its farmland");
                    check(h, !TownRequests.sowing(p, field.below(), null, new ItemStack(Items.OAK_SAPLING)), "but not a sapling");
                    for (int i = 1; i < TownRequests.SHEAVES; i++) TownRequests.harvest(p, field, ripe);
                    check(h, !TownRequests.harvest(p, field, ripe) && TownRequests.favour(p, farmer) == 1, "sixteen sheaves: thanked, the fields closed again");
                    gone(h, town);
                })
                .thenExecute(h::succeed);
    }

    private static void cull(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {50 * com.mechanical.Calendar.CLOCK_DAY + 2500};
        TownResidents.Town town = town(h, clock, "shepherd", "miller");
        while (index(TownNotices.board(level, town), Task.HUNT, null) < 0) clock[0] += com.mechanical.Calendar.CLOCK_DAY;
        ServerPlayer p = TownLifeTest.player(level, "board-cull");
        TownResident.watched = true;
        h.startSequence()
                .thenExecute(() -> check(h, TownResidents.tick(level, town, true) == 2, "two residents set down"))
                .thenExecuteAfter(5, () -> {
                    List<TownNotices.Notice> board = TownNotices.board(level, town);
                    int i = index(board, Task.HUNT, null);
                    TownNotices.Notice n = board.get(i);
                    TownNotices.take(p, town, i);
                    List<Mob> pack = h.getLevel().getEntitiesOfClass(Mob.class, new AABB(h.absolutePos(BlockPos.ZERO)).inflate(96),
                            m -> m.getPersistentData().getStringOr(TownNotices.MARK, "").startsWith(p.getUUID().toString()));
                    check(h, pack.size() == n.count(), "the notice's pack is out: " + pack.size() + " of " + n.count());
                    TownResident shepherd = resident(h, "shepherd");
                    p.snapTo(shepherd.getX(), shepherd.getY(), shepherd.getZ() + 1.5, 0, 0);
                    Mob stranger = com.mechanical.wildlife.Wildlife.GREY_WOLF.get().create(level, net.minecraft.world.entity.EntitySpawnReason.EVENT);
                    stranger.snapTo(shepherd.getX() + 6, shepherd.getY(), shepherd.getZ(), 0, 0);
                    level.addFreshEntity(stranger);
                    stranger.kill(level);
                    for (int k = 0; k < pack.size() - 1; k++) pack.get(k).kill(level);
                    TownNotices.handIn(p, shepherd);
                    check(h, Coins.worth(p) == 0, "a wolf short (another pack's does not count), no pay");
                    pack.getLast().kill(level);
                    TownNotices.handIn(p, shepherd);
                    check(h, Coins.worth(p) == n.pay(), "the whole pack down, paid: " + Coins.worth(p));
                    stranger.discard();
                    gone(h, town);
                })
                .thenExecute(h::succeed);
    }

    private static void defenceReward(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = TownLifeTest.player(level, "defence-reward");
        long town = System.nanoTime(), night = 80 * com.mechanical.Calendar.CLOCK_DAY + 15000, day = com.mechanical.Calendar.CLOCK_DAY;
        TownDefence.kill(level, p, town, night, false);
        TownDefence.kill(level, p, town, night + 100, true);
        TownDefence.kill(level, p, town, night + 200, false);
        TownDefence.pay(p, town, night + 300, null);
        check(h, Coins.worth(p) == 0 && TownDefence.owed(level, p, town) == 3, "paid only from dawn: " + Coins.worth(p));
        TownDefence.pay(p, town, night + day, null);
        int first = 3 * TownDefence.PER_KILL + TownDefence.BLOOD_MOON;
        check(h, Coins.worth(p) == first && TownDefence.owed(level, p, town) == 0, "3 kills and a Blood Moon paid at dawn: " + Coins.worth(p));
        TownDefence.pay(p, town, night + 2 * day, null);
        check(h, Coins.worth(p) == first, "paid once");
        check(h, TownDefence.bloodNights(level, p, town) == 1, "a Blood Moon night defended");
        TownDefence.kill(level, p, town, night + 2 * day, false);
        TownDefence.kill(level, p, town, night + 2 * day, false);
        TownDefence.pay(p, town, night + 3 * day, null);
        check(h, Coins.worth(p) == first + 2 * TownDefence.PER_KILL, "two kills paid: " + Coins.worth(p));
        check(h, TownDefence.Data.get(level).of(p, town).nights == 1, "two kills are no night defended");
        h.succeed();
    }

    private static void watchBadge(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = TownLifeTest.player(level, "watch-badge");
        long town = System.nanoTime(), day = com.mechanical.Calendar.CLOCK_DAY, night = 90 * day + 15000;
        for (int n = 0; n < TownDefence.BADGE_NIGHTS; n++) {
            check(h, p.getInventory().countItem(TownDefence.WATCH_BADGE.get()) == 0, "no badge before night " + (n + 1));
            for (int k = 0; k < TownDefence.NIGHT_KILLS; k++) TownDefence.kill(level, p, town, night + n * day, false);
            TownDefence.pay(p, town, night + (n + 1) * day, null);
        }
        check(h, p.getInventory().countItem(TownDefence.WATCH_BADGE.get()) == 1, "the badge after three nights");
        check(h, !TownDefence.ofTheWatch(p), "carried, not worn: not of the watch");
        com.mechanical.equipment.Equipment.of(p).set(com.mechanical.equipment.Accessory.NECK, new ItemStack(TownDefence.WATCH_BADGE.get()));
        check(h, TownDefence.ofTheWatch(p), "worn on the neck: of the watch");
        for (int k = 0; k < TownDefence.NIGHT_KILLS; k++) TownDefence.kill(level, p, town, night + 5 * day, false);
        TownDefence.pay(p, town, night + 6 * day, null);
        check(h, p.getInventory().countItem(TownDefence.WATCH_BADGE.get()) == 1, "one badge only");
        h.succeed();
    }
}
