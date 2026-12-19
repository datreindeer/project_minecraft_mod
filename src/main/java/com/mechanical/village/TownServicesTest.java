package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.mechanical.Coins;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * docs/town-life-plan.md, phases 2-4 (the towns' services). town_smith_mend: a worn tool mended whole for coins by its metal and
 * wear, nothing done without the coins. town_smith_reinforce: a quarter more durability, only once. town_saddlebags: nine slots
 * that keep what is put in them and fall to the ground with the bags when the horse dies. town_stable_hire: a hired horse for the
 * fee and deposit; run out, it goes home and the deposit is kept; left at a stablemaster, the deposit comes back.
 * town_inn_rent: a guest bed (no resident's) becomes the player's spawn for a silver, and stops being it when the days run out.
 * town_vault: what is put in costs a copper, is there from any town, and comes back whole from the saved data (as after a
 * restart), whatever the player loses. town_maps: a map marks the place it is sold for. town_rumour: a rumoured place goes on
 * the player's map pale, turns whole once they have been there, and a resident tells one a day.
 * town_fair_day: one day in four by the town's seed, the fair's caravan sets up on the square from 08, once, leaving at 18; the
 * stallkeeper says so. town_fair_goods: the fair brings the other climate's seeds every other time, never a kind at home in the
 * town's own climate, and its kinds come only to fairs.
 */
@EventBusSubscriber(modid = MODID)
public final class TownServicesTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    static final Map<String, Consumer<GameTestHelper>> TESTS = new java.util.LinkedHashMap<>();

    static {
        TESTS.put("town_smith_mend", TownServicesTest::mend);
        TESTS.put("town_smith_reinforce", TownServicesTest::reinforce);
        TESTS.put("town_saddlebags", TownServicesTest::saddlebags);
        TESTS.put("town_stable_hire", TownServicesTest::hire);
        TESTS.put("town_inn_rent", TownServicesTest::innRent);
        TESTS.put("town_vault", TownServicesTest::vault);
        TESTS.put("town_maps", TownServicesTest::maps);
        TESTS.put("town_rumour", TownServicesTest::rumour);
        TESTS.put("town_fair_day", TownServicesTest::fairDay);
        TESTS.put("town_fair_goods", TownServicesTest::fairGoods);
        TESTS.forEach((n, f) -> TEST_FUNCTIONS.register(n, () -> f));
    }

    static void init(IEventBus bus) {
        TEST_FUNCTIONS.register(bus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "town_services"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String n : TESTS.keySet())
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, n), new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION,
                    Identifier.fromNamespaceAndPath(MODID, n)), com.mechanical.TestArea.of(env, 3000, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        TownLifeTest.check(h, ok, what);
    }

    private static void mend(GameTestHelper h) {
        ServerPlayer p = TownLifeTest.player(h.getLevel(), "town-smith-test");
        ItemStack pick = new ItemStack(Items.IRON_PICKAXE);
        pick.setDamageValue(pick.getMaxDamage() / 2);
        p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, pick);
        TownServices.mend(p, pick);
        check(h, pick.getDamageValue() > 0, "no coins, no mending");
        int price = TownServices.mendPrice(pick);
        check(h, price == 20, "half an iron tool's worth (40) is 20 copper, not " + price);
        Coins.give(p, 100);
        TownServices.mend(p, pick);
        check(h, pick.getDamageValue() == 0 && Coins.worth(p) == 100 - price, "mended whole for " + price + ": damage " + pick.getDamageValue() + ", worth " + Coins.worth(p));
        ItemStack worn = new ItemStack(Items.STONE_PICKAXE);
        worn.setDamageValue(worn.getMaxDamage() - 1);
        check(h, TownServices.mendPrice(worn) < price, "stone costs less to mend than iron");
        h.succeed();
    }

    private static void reinforce(GameTestHelper h) {
        ServerPlayer p = TownLifeTest.player(h.getLevel(), "town-smith-test2");
        ItemStack sword = new ItemStack(Items.IRON_SWORD);
        int max = sword.getMaxDamage(), price = TownServices.reinforcePrice(sword);
        Coins.give(p, 3 * price);
        TownServices.reinforce(p, sword);
        check(h, sword.getMaxDamage() == Math.round(max * TownServices.REINFORCE) && sword.has(TownServices.REINFORCED.get()), "a quarter more: " + sword.getMaxDamage());
        int left = Coins.worth(p);
        TownServices.reinforce(p, sword);
        check(h, sword.getMaxDamage() == Math.round(max * TownServices.REINFORCE) && Coins.worth(p) == left, "only once, and the second asks nothing");
        h.succeed();
    }

    private static Horse horse(GameTestHelper h, ServerPlayer owner) {
        ServerLevel level = h.getLevel();
        Horse horse = net.minecraft.world.entity.EntityTypes.HORSE.create(level, EntitySpawnReason.EVENT);
        BlockPos at = h.absolutePos(new BlockPos(5, 1, 5));
        horse.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
        horse.tameWithName(owner);
        horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
        level.addFreshEntity(horse);
        return horse;
    }

    private static void saddlebags(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = TownLifeTest.player(level, "town-bags-test");
        Horse horse = horse(h, p);
        check(h, !TownServices.hasBags(horse), "a horse has no bags of its own");
        TownServices.put(horse);
        var bags = TownServices.bags(horse);
        check(h, bags.getContainerSize() == 9, "nine slots");
        bags.setItem(4, new ItemStack(Items.APPLE, 7));
        check(h, TownServices.bags(horse).getItem(4).getCount() == 7, "what is put in the bags stays in them");
        horse.kill(level);
        h.startSequence().thenExecuteAfter(2, () -> {
            List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(horse.blockPosition()).inflate(4));
            check(h, drops.stream().anyMatch(e -> e.getItem().is(TownServices.SADDLEBAGS.get())) && drops.stream().anyMatch(e -> e.getItem().is(Items.APPLE)),
                    "a dead horse drops its bags and what was in them: " + drops.stream().map(e -> e.getItem().toString()).toList());
        }).thenExecute(h::succeed);
    }

    private static void hire(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {2500};
        TownResidents.Town stable = TownLifeTest.town(h, clock, "stablemaster", h.absolutePos(new BlockPos(4, 1, 4)));
        TownResident.watched = true;
        ServerPlayer p = TownLifeTest.player(level, "town-hire-test");
        Horse[] hired = new Horse[1];
        h.startSequence()
                .thenExecute(() -> check(h, TownResidents.tick(level, stable, true) == 1, "the stablemaster should be set down at work"))
                .thenExecuteAfter(5, () -> {
                    TownResident master = TownLifeTest.one(h);
                    p.snapTo(master.getX(), master.getY(), master.getZ() - 1.5, 0, 0);
                    TownServices.hire(p, master);
                    check(h, TownServices.Book.get(level).hires.values().stream().noneMatch(x -> x.player().equals(p.getUUID())), "no coins, no horse");
                    Coins.give(p, 2 * (TownServices.HIRE_FEE + TownServices.HIRE_DEPOSIT));
                    int before = Coins.worth(p);
                    TownServices.hire(p, master);
                    TownServices.Hire mine = TownServices.Book.get(level).hires.values().stream().filter(x -> x.player().equals(p.getUUID())).findFirst().orElse(null);
                    check(h, mine != null && Coins.worth(p) == before - TownServices.HIRE_FEE - TownServices.HIRE_DEPOSIT, "the fee and deposit paid, the hire booked");
                    hired[0] = level.getEntity(mine.horse()) instanceof Horse x ? x : null;
                    check(h, hired[0] != null && hired[0].isTamed() && hired[0].getData(TownServices.HIRED) == mine.id(), "a tame hired horse by the stable");
                    // run out: three days later it goes home, the deposit kept
                    TownServices.Book book = TownServices.Book.get(level);
                    book.hires.put(mine.id(), new TownServices.Hire(mine.id(), mine.player(), mine.horse(), mine.town(), level.getOverworldClockTime() - 1, mine.deposit()));
                    int kept = Coins.worth(p);
                    TownServices.step(level, id -> id.equals(p.getUUID()) ? p : null);
                    check(h, hired[0].isRemoved() && !book.hires.containsKey(mine.id()) && Coins.worth(p) == kept, "a hire run out goes home and keeps the deposit");
                    // a second hire, brought back to the stablemaster: the deposit back
                    TownServices.hire(p, master);
                    TownServices.Hire again = book.hires.values().stream().filter(x -> x.player().equals(p.getUUID())).findFirst().orElse(null);
                    check(h, again != null, "a new hire after the old one ended");
                    int paid = Coins.worth(p);
                    TownServices.step(level, id -> id.equals(p.getUUID()) ? p : null);
                    check(h, !book.hires.containsKey(again.id()) && Coins.worth(p) == paid + TownServices.HIRE_DEPOSIT && !(level.getEntity(again.horse()) instanceof Horse x && x.isAlive()),
                            "left unridden at the stablemaster the horse goes in and the deposit comes back: " + Coins.worth(p) + " vs " + paid);
                    master.discard();
                })
                .thenExecute(h::succeed);
    }

    private static void innRent(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {2500};
        TownResidents.Town inn = TownLifeTest.town(h, clock, "innkeeper", h.absolutePos(new BlockPos(4, 1, 4)));
        // the innkeeper's own bed (the made-up town's at post + 3 east) and a guest bed farther off
        BlockPos own = h.absolutePos(new BlockPos(7, 1, 4)), guest = h.absolutePos(new BlockPos(10, 1, 9));
        for (BlockPos head : new BlockPos[] {own, guest}) {
            level.setBlock(head.south(), net.minecraft.world.level.block.Blocks.BED.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState()
                    .setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.NORTH)
                    .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.FOOT), 3);
            level.setBlock(head, net.minecraft.world.level.block.Blocks.BED.pick(net.minecraft.world.item.DyeColor.RED).defaultBlockState()
                    .setValue(net.minecraft.world.level.block.BedBlock.FACING, net.minecraft.core.Direction.NORTH)
                    .setValue(net.minecraft.world.level.block.BedBlock.PART, net.minecraft.world.level.block.state.properties.BedPart.HEAD), 3);
        }
        TownResident.watched = true;
        ServerPlayer p = TownLifeTest.player(level, "town-inn-test");
        h.startSequence()
                .thenExecute(() -> check(h, TownResidents.tick(level, inn, true) == 1, "the innkeeper should be set down"))
                .thenExecuteAfter(5, () -> {
                    TownResident keeper = TownLifeTest.one(h);
                    check(h, guest.equals(TownInn.guestBed(level, keeper)), "the guest bed is the one nobody sleeps in: " + TownInn.guestBed(level, keeper));
                    TownInn.rent(p, keeper);
                    check(h, p.getRespawnConfig() == null || !p.getRespawnConfig().respawnData().pos().equals(guest), "no silver, no bed");
                    Coins.give(p, TownInn.ROOM_PRICE);
                    TownInn.rent(p, keeper);
                    check(h, p.getRespawnConfig() != null && p.getRespawnConfig().respawnData().pos().equals(guest) && Coins.worth(p) == 0, "the bed is the player's spawn for a silver");
                    TownInn.expire(p);
                    check(h, p.getRespawnConfig() != null, "it holds while the days last");
                    TownInn.Room room = p.getData(TownInn.ROOM).orElseThrow();
                    check(h, room.until() == level.getOverworldClockTime() + TownInn.ROOM_DAYS * com.mechanical.Calendar.CLOCK_DAY, "three days");
                    p.setData(TownInn.ROOM, java.util.Optional.of(new TownInn.Room(room.bed(), level.getOverworldClockTime() - 1)));
                    TownInn.expire(p);
                    check(h, p.getRespawnConfig() == null && p.getData(TownInn.ROOM).isEmpty(), "run out, the bed is no longer the spawn");
                    keeper.discard();
                })
                .thenExecute(h::succeed);
    }

    private static void vault(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = TownLifeTest.player(level, "town-vault-test");
        var chest = TownVault.chest(level, p);
        check(h, !chest.canPlaceItem(0, new ItemStack(Items.DIAMOND)), "no coin, nothing goes in");
        Coins.give(p, 3);
        chest.setItem(0, new ItemStack(Items.DIAMOND, 5));
        check(h, Coins.worth(p) == 2, "a deposit costs a copper: worth " + Coins.worth(p));
        chest.getItem(0).grow(2); // merged into the stack, as a shift-click does
        chest.setChanged();
        check(h, Coins.worth(p) == 1, "adding to a stack is a deposit too");
        chest.removeItem(0, 1);
        check(h, Coins.worth(p) == 1, "taking out is free");
        var other = TownVault.chest(level, p); // another town's steward: the same vault
        check(h, other.getItem(0).is(Items.DIAMOND) && other.getItem(0).getCount() == 6, "the same vault in every town: " + other.getItem(0));
        p.getInventory().clearContent(); // whatever the player loses
        // the saved data written and read back, as across a restart
        var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
        var saved = TownVault.Vaults.CODEC.encodeStart(ops, TownVault.Vaults.get(level)).getOrThrow();
        TownVault.Vaults back = TownVault.Vaults.CODEC.parse(ops, saved).getOrThrow();
        var kept = back.chests.get(p.getUUID());
        check(h, kept != null && kept.nonEmptyItemCopyStream().anyMatch(s -> s.is(Items.DIAMOND) && s.getCount() == 6), "the vault comes back whole from its saved data");
        h.succeed();
    }

    private static void maps(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos far = h.absolutePos(new BlockPos(2, 1, 2)).offset(900, 0, -400);
        for (String kind : new String[] {"town", "tribe_village", "ruin"}) {
            ItemStack map = TownInn.map(level, new TownInn.Place(kind, "Somewhere", far));
            var data = net.minecraft.world.item.MapItem.getSavedData(map, level);
            check(h, map.is(Items.FILLED_MAP) && data != null, "a filled map with its data");
            var marks = map.get(net.minecraft.core.component.DataComponents.MAP_DECORATIONS);
            check(h, marks != null && marks.decorations().values().stream().anyMatch(d -> Math.abs(d.x() - far.getX()) < 1 && Math.abs(d.z() - far.getZ()) < 1),
                    kind + ": the map marks the place it is sold for");
        }
        // in a world with town lands the places are real ones; the test world has none, so none are offered (and nothing breaks)
        for (TownInn.Place pl : TownInn.places(level, h.absolutePos(BlockPos.ZERO), 1)) {
            if (pl.kind().equals("ruin")) continue;
            check(h, TownLands.nearest(level, pl.at().getX(), pl.at().getZ(), 8, pl.kind().equals("tribe_village")) != null, "a map to a real " + pl.kind());
        }
        h.succeed();
    }

    private static void rumour(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {2500};
        TownResidents.Town inn = TownLifeTest.town(h, clock, "innkeeper", h.absolutePos(new BlockPos(4, 1, 4)));
        TownResident.watched = true;
        ServerPlayer p = TownLifeTest.player(level, "town-rumour-test");
        BlockPos there = h.absolutePos(new BlockPos(4, 1, 4)).offset(1500, 0, 300);
        h.startSequence()
                .thenExecute(() -> check(h, TownResidents.tick(level, inn, true) == 1, "the innkeeper should be set down"))
                .thenExecuteAfter(5, () -> {
                    TownResident keeper = TownLifeTest.one(h);
                    check(h, TownInn.tells(keeper), "the innkeeper has news");
                    TownInn.tell(p, keeper, new TownInn.Place("town", "Farhold", there));
                    var heard = p.getData(TownInn.RUMOURS);
                    check(h, heard.size() == 1 && heard.getFirst().name().equals("Farhold") && !heard.getFirst().visited(), "the town is heard of: " + heard);
                    check(h, !TownInn.tells(keeper), "one rumour a day");
                    TownInn.tell(p, keeper, new TownInn.Place("tribe_village", "Mudwick", there.offset(400, 0, 0)));
                    check(h, p.getData(TownInn.RUMOURS).size() == 1, "no second rumour the same day");
                    String json = TownInn.withRumours(p, "{\"landmarks\":[]}");
                    check(h, json.contains("Farhold") && json.contains("\"heard\":true"), "the map gets the place, pale: " + json);
                    p.snapTo(there.getX(), there.getY(), there.getZ(), 0, 0);
                    TownInn.visit(p);
                    check(h, p.getData(TownInn.RUMOURS).getFirst().visited() && !TownInn.withRumours(p, "{\"landmarks\":[]}").contains("heard"), "been there, no longer pale");
                    clock[0] += com.mechanical.Calendar.CLOCK_DAY;
                    check(h, TownInn.tells(keeper), "the next day there is news again");
                    keeper.discard();
                })
                .thenExecute(h::succeed);
    }

    private static void fairDay(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        long[] clock = {2500};
        TownResidents.Town town = TownLifeTest.town(h, clock, "stallkeeper", h.absolutePos(new BlockPos(4, 1, 4)));
        long key = town.key();
        int d = 20;
        while (!TownFair.fairDay(key, d)) d++;
        for (int k = 1; k < TownFair.EVERY; k++) check(h, !TownFair.fairDay(key, d + k) && TownFair.untilFair(key, d + k) == TownFair.EVERY - k, "one day in " + TownFair.EVERY);
        check(h, TownFair.fairDay(key, d + TownFair.EVERY), "every " + TownFair.EVERY + "th day");
        BlockPos stop = h.absolutePos(new BlockPos(16, 1, 14)), middle = h.absolutePos(new BlockPos(16, 1, 26));
        TownWork.place(key, TownFair.STOP, stop);
        TownWork.place(key, TownFair.STOP, middle);
        long day = d;
        TownResident.watched = true;
        h.startSequence()
                .thenExecute(() -> {
                    check(h, TownResidents.tick(level, town, true) == 1, "the stallkeeper should be set down");
                    clock[0] = (day - 1) * com.mechanical.Calendar.CLOCK_DAY + 4000;
                    check(h, TownFair.tick(level, town) == null, "no fair the day before");
                    clock[0] = day * com.mechanical.Calendar.CLOCK_DAY + 1000;
                    check(h, TownFair.tick(level, town) == null, "not before 08");
                })
                .thenExecuteAfter(5, () -> {
                    TownResident keeper = TownLifeTest.one(h);
                    var before = TownFair.news(level, keeper);
                    check(h, before != null && before.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                            && t.getKey().endsWith("fair.this_morning"), "the stallkeeper tells of the fair this morning: " + before);
                    clock[0] = day * com.mechanical.Calendar.CLOCK_DAY + 3000;
                    var leader = TownFair.tick(level, town);
                    check(h, leader != null && leader.entityTags().contains(com.mechanical.people.Caravans.FAIR), "the fair's caravan comes at 09");
                    check(h, leader.blockPosition().distSqr(stop) < 64, "on the square, at its stop: " + leader.blockPosition() + " " + stop); // the leader stands up to 3 aside and 6 back from the stop (Caravans.spawn)
                    long dusk = level.getGameTime() + TownFair.CLOSE - 3000;
                    check(h, com.mechanical.people.Caravans.leavesAt(leader) == dusk, "it leaves at 18: " + com.mechanical.people.Caravans.leavesAt(leader) + " " + dusk);
                    check(h, level.getEntitiesOfClass(com.mechanical.people.Tribesperson.class, leader.getBoundingBox().inflate(16))
                            .stream().allMatch(t -> com.mechanical.people.Caravans.leavesAt(t) == dusk), "the whole caravan leaves together");
                    check(h, TownFair.tick(level, town) == null, "one caravan a fair");
                    var news = TownFair.news(level, keeper);
                    check(h, news != null && news.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                            && t.getKey().endsWith("fair.today"), "the stallkeeper tells of the fair: " + news);
                    clock[0] = (day + 1) * com.mechanical.Calendar.CLOCK_DAY + 3000;
                    var next = TownFair.news(level, keeper);
                    check(h, next != null && next.getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                            && t.getKey().endsWith("fair.days") && t.getArgs()[0].equals(TownFair.EVERY - 1), "and when the next one is: " + next);
                    com.mechanical.people.Caravans.leaveAllNow(leader);
                    keeper.discard();
                })
                .thenExecute(h::succeed);
    }

    private static void fairGoods(GameTestHelper h) {
        long key = h.getLevel().getRandom().nextLong();
        for (Medieval.Style style : Medieval.Style.values()) {
            int seeds = 0;
            for (long day = 0; day < 80; day++) {
                if (!TownFair.fairDay(key, day)) continue;
                String kind = TownFair.kind(key, day, style);
                check(h, !TownFair.KINDS.get(kind).contains(style), kind + " is at home in a " + style + " town");
                if (TownFair.SEEDS.contains(kind)) {
                    seeds++;
                    check(h, kind.equals(style == Medieval.Style.TEMPERATE ? "southern_seeds" : "northern_seeds"), "the other climate's seeds: " + kind + " in " + style);
                }
            }
            check(h, seeds >= 8, "seeds every other fair in a " + style + " town: " + seeds);
        }
        java.util.function.Function<String, List<String>> sells = k -> {
            var kind = com.mechanical.people.TraderKinds.get(Identifier.fromNamespaceAndPath(MODID, k));
            if (kind == null) throw h.assertionException("no trader kind " + k);
            check(h, kind.weight() == 0, k + " comes only to fairs");
            for (var g : kind.sells()) check(h, net.minecraft.core.registries.BuiltInRegistries.ITEM.containsKey(Identifier.parse(g.item())), k + ": no item " + g.item());
            return kind.sells().stream().map(com.mechanical.people.TraderKinds.Good::item).toList();
        };
        List<String> south = sells.apply("southern_seeds"), north = sells.apply("northern_seeds");
        sells.apply("maps");
        check(h, south.contains("mechanical:date_palm_sapling") && south.contains("mechanical:olive_sapling") && !south.contains("mechanical:apple_sapling"), "the south's trees: " + south);
        check(h, north.contains("mechanical:apple_sapling") && north.contains("minecraft:wheat_seeds") && !north.contains("mechanical:date_palm_sapling"), "the north's: " + north);
        h.succeed();
    }

    private TownServicesTest() {}
}
