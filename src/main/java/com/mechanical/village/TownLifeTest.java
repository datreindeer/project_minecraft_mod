package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.io.IOException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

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
import net.minecraft.server.packs.resources.Resource;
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
 * docs/town-life-plan.md. Phase 1: town_goods_unique (the new goods are sold in the towns' special sets and in no other trade or
 * caravan), town_goods_climate (a desert town sells dates and rugs and never the wool cloak; a temperate one the other way round;
 * never more than three; town-forged tools a tenth better), town_goods_store (the baker's Journey Bread sells out with the store).
 */
@EventBusSubscriber(modid = MODID)
public final class TownLifeTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    static final Map<String, Consumer<GameTestHelper>> TESTS = new java.util.LinkedHashMap<>();

    static {
        TESTS.put("town_goods_unique", TownLifeTest::unique);
        TESTS.put("town_goods_climate", TownLifeTest::climate);
        TESTS.put("town_goods_store", TownLifeTest::store);
        TESTS.forEach((n, f) -> TEST_FUNCTIONS.register(n, () -> f));
    }

    static void init(IEventBus bus) {
        TEST_FUNCTIONS.register(bus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "town_life"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String n : TESTS.keySet())
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, n), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION,
                    Identifier.fromNamespaceAndPath(MODID, n)), com.mechanical.TestArea.of(env, 3000, true)));
    }

    static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    static final List<String> NEW_GOODS = List.of("fine_wool_cloak", "woven_rug", "beaded_necklace", "journey_bread", "warming_draught", "cooling_draught");

    /** The text of every data file of a kind (villager_trade, trader_kind), by id. */
    private static Map<Identifier, String> files(ServerLevel level, String dir) {
        Map<Identifier, String> out = new java.util.HashMap<>();
        for (Map.Entry<Identifier, Resource> e : level.getServer().getResourceManager().listResources(dir, id -> id.getPath().endsWith(".json")).entrySet())
            try (var in = e.getValue().openAsReader()) {
                out.put(e.getKey(), in.lines().reduce("", String::concat));
            } catch (IOException x) {
                throw new RuntimeException(x);
            }
        return out;
    }

    private static void unique(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Set<String> sold = new HashSet<>();
        for (var e : files(level, "villager_trade").entrySet())
            for (String g : NEW_GOODS)
                if (e.getValue().contains("\"mechanical:" + g + "\"")) {
                    check(h, e.getKey().getPath().startsWith("villager_trade/town_goods/"), g + " is sold outside the towns' special goods: " + e.getKey());
                    sold.add(g);
                }
        check(h, sold.containsAll(NEW_GOODS), "every new good should be sold in some town: only " + sold);
        for (var e : files(level, "trader_kind").entrySet())
            for (String g : NEW_GOODS) check(h, !e.getValue().contains("mechanical:" + g), "a caravan sells " + g + ": " + e.getKey());
        for (TownGoods.Special s : TownGoods.SPECIALS)
            check(h, level.registryAccess().lookupOrThrow(Registries.TRADE_SET).containsKey(Identifier.fromNamespaceAndPath(MODID, "town_goods/" + s.set())),
                    "no trade set for " + s.set());
        h.succeed();
    }

    /** What a town's special goods hold (the trade files' text, all of its sets together). */
    private static String goods(ServerLevel level, List<TownGoods.Special> chosen) {
        StringBuilder out = new StringBuilder();
        Map<Identifier, String> all = files(level, "villager_trade");
        for (TownGoods.Special s : chosen)
            all.forEach((id, text) -> {
                if (id.getPath().startsWith("villager_trade/town_goods/" + s.set() + "/")) out.append(text);
            });
        return out.toString();
    }

    private static void climate(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        Set<String> jobs = Set.of("smith", "baker", "weaver", "herbalist", "stallkeeper", "farmer");
        for (long seed = 1; seed <= 40; seed++) {
            List<TownGoods.Special> desert = TownGoods.specials(seed, Medieval.Style.DESERT, jobs), temperate = TownGoods.specials(seed, Medieval.Style.TEMPERATE, jobs);
            check(h, desert.size() == TownGoods.MAX && temperate.size() == TownGoods.MAX, "three special goods to a town");
            String d = goods(level, desert), t = goods(level, temperate);
            check(h, d.contains("mechanical:dried_dates") && d.contains("mechanical:woven_rug") && !d.contains("fine_wool_cloak"), "a desert town sells dates and rugs, no cloak: " + desert);
            check(h, t.contains("fine_wool_cloak") && !t.contains("woven_rug") && !t.contains("cooling_draught"), "a temperate town sells the cloak, no rug: " + temperate);
            String s = goods(level, TownGoods.specials(seed, Medieval.Style.SAVANNA, jobs));
            check(h, s.contains("beaded_necklace") && !s.contains("fine_wool_cloak"), "a savanna town sells beads");
        }
        check(h, TownGoods.specials(7, Medieval.Style.DESERT, Set.of("farmer")).isEmpty(), "no trade, no special goods");
        // town-forged: a tenth more durability and speed, once
        net.minecraft.world.item.ItemStack pick = new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.IRON_PICKAXE);
        int before = pick.getMaxDamage();
        TownGoods.forge(pick);
        TownGoods.forge(pick);
        check(h, pick.getMaxDamage() == Math.round(before * TownGoods.FORGED) && pick.has(TownGoods.TOWN_FORGED.get()), "a town-forged pickaxe lasts a tenth longer, once: " + pick.getMaxDamage());
        h.succeed();
    }

    /** A made-up town of one person at a post (its bed beside it, ways straight lines), the clock in clock[0]. */
    static TownResidents.Town town(GameTestHelper h, long[] clock, String job, BlockPos post) {
        ServerLevel level = h.getLevel();
        for (int x = -2; x <= 30; x++)
            for (int z = -2; z <= 30; z++) {
                level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), Blocks.STONE.defaultBlockState(), 3);
                for (int y = 1; y <= 4; y++) level.setBlock(h.absolutePos(new BlockPos(x, y, z)), Blocks.AIR.defaultBlockState(), 3);
            }
        TownResidents.Person p = new TownResidents.Person(0, job, TownResidents.LOOKS.getOrDefault(job, 0), post.east(3), null, null, post, Direction.NORTH, null, null, false);
        TownResidents.Ways straight = (from, to) -> {
            List<BlockPos> out = new ArrayList<>();
            int n = (int) Math.ceil(Math.sqrt(from.distSqr(to)) / 5);
            for (int k = 1; k < n; k++) out.add(new BlockPos(from.getX() + (to.getX() - from.getX()) * k / n, from.getY(), from.getZ() + (to.getZ() - from.getZ()) * k / n));
            return out;
        };
        return new TownResidents.Town(post.asLong() ^ System.nanoTime() << 16, "test", List.of(p), straight, l -> clock[0]);
    }

    static TownResident one(GameTestHelper h) {
        List<TownResident> all = h.getLevel().getEntitiesOfClass(TownResident.class, new AABB(Vec3.atCenterOf(h.absolutePos(new BlockPos(-4, -2, -4))),
                Vec3.atCenterOf(h.absolutePos(new BlockPos(34, 6, 34)))), TownResident::isAlive);
        if (all.size() != 1) throw h.assertionException("one resident expected, " + all.size() + " found");
        return all.getFirst();
    }

    static ServerPlayer player(ServerLevel level, String name) {
        return FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), name));
    }

    private static void store(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {2500}; // 08:30, at work
        TownResidents.Town baker = town(h, clock, "baker", h.absolutePos(new BlockPos(4, 1, 4)));
        TownResident.watched = true;
        ServerPlayer p = player(level, "town-goods-test");
        h.startSequence()
                .thenExecute(() -> check(h, TownResidents.tick(level, baker, true) == 1, "the baker should be set down at work"))
                .thenExecuteAfter(5, () -> {
                    TownResident r = one(h);
                    TownWork.Stock s = TownWork.stock(level, baker.key());
                    s.add("bread", 50);
                    p.snapTo(r.getX(), r.getY(), r.getZ() - 1.5, 0, 0);
                    check(h, r.openTrade(p), "a baker at work should trade");
                    MerchantOffer bread = r.getOffers().stream().filter(o -> o.getResult().is(TownGoods.JOURNEY_BREAD.get())).findFirst().orElse(null);
                    check(h, bread != null && !bread.isOutOfStock(), "the town's baker should sell Journey Bread: " + r.getOffers().size() + " offers");
                    check(h, TownGoods.ware(bread.getResult()), "Journey Bread counts as a town ware");
                    r.setTradingPlayer(null);
                    s.add("bread", -100);
                    check(h, r.openTrade(p) && bread.isOutOfStock(), "with no bread in store the Journey Bread should be sold out");
                    r.setTradingPlayer(null);
                    r.discard();
                })
                .thenExecute(h::succeed);
    }

    private TownLifeTest() {}
}
