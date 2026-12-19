package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Medieval towns of every size, on flat and on hilly land: every door reachable from the gate, no step in the streets over
 * half a block, the church and mayor's house built, a bed for each house; and the real structure stands where /structure puts it.
 */
@EventBusSubscriber(modid = MODID)
public final class MedievalTownTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Identifier ID = Identifier.fromNamespaceAndPath(MODID, "medieval_town");
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, ID);

    static {
        TEST_FUNCTIONS.register("medieval_town", () -> MedievalTownTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(ID, new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(ID, new FunctionGameTestInstance(TEST, com.mechanical.TestArea.of(env, 40, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException("medieval_town: " + what);
    }

    private static BlockPos surface(GameTestHelper h, BlockPos column) {
        h.getLevel().getChunk(column);
        return h.getLevel().getHeightmapPos(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column).below();
    }

    private static void test(GameTestHelper h) {
        java.util.function.IntBinaryOperator flat = (x, z) -> 0;
        java.util.function.IntBinaryOperator hills = (x, z) -> (int) Math.round(9 * Math.sin(x / 13.0) * Math.cos(z / 17.0));
        for (Medieval.Style style : Medieval.Style.values()) {
            int seed = 0;
            for (int size = 0; size <= 2; size++)
                for (var land : List.of(flat, hills)) {
                    MedievalTown t = MedievalTown.plan(BlockPos.ZERO, 1000 + seed++, size, land, style);
                    String r = style + " " + t.report().getFirst();
                    com.mechanical.Mechanical.LOGGER.info("TOWN {}", r);
                    check(h, r.contains("steep joints 0,"), "a step over half a block (size " + size + "): " + r);
                    check(h, r.contains("doors cut off 0/"), "a door nobody can reach (size " + size + "): " + r);
                    check(h, r.contains("church") && r.contains("mayor"), "no church or mayor's house (size " + size + "): " + r);
                    check(h, t.beds() * 2 >= t.houses, "too few beds (size " + size + "): " + r);
                    check(h, t.storehouse() != null && t.lamps().size() >= 6 && t.beat().size() >= 12, "no storehouse, lamps or sweeper's round: " + r);
                    // a vanilla barrel is the fisherman's job site: only a fishmonger's work block may be one, or every villager fishes
                    java.util.Set<BlockPos> work = new java.util.HashSet<>();
                    for (Medieval.Home home : t.blocks().homes.values()) work.addAll(home.work());
                    t.blocks().blocks.forEach((p, s) -> check(h, !s.is(net.minecraft.world.level.block.Blocks.BARREL) || work.contains(p),
                            "a vanilla barrel that is no work block at " + p.toShortString() + ": " + r));
                    check(h, t.pits().isEmpty(), "a pit nobody gets out of at " + t.pits() + ": " + r);
                    var doorstep = t.blocks().blocks;
                    doorstep.forEach((p, s) -> {
                        if (!(s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock)) return;
                        var facing = s.getValue(net.minecraft.world.level.block.DoorBlock.FACING);
                        for (var way : new net.minecraft.core.Direction[] {facing, facing.getOpposite()})
                            for (int side = -1; side <= 1; side++) {
                                var beside = doorstep.get(p.relative(way).relative(way.getClockWise(), side));
                                check(h, beside == null || !beside.is(net.minecraft.world.level.block.Blocks.HAY_BLOCK), "hay on a doorstep at " + p.toShortString());
                            }
                    });
                    check(h, !t.blocks().signs.containsValue("Goods"), "a shop sign over a house with no trade: " + r);
                    check(h, t.blocks().blocks.entrySet().stream().anyMatch(e -> e.getValue().is(net.minecraft.world.level.block.Blocks.BELL)
                            && e.getKey().getY() == t.squareY() + 2), "no bell within reach on the square: " + r);
                    if (style == Medieval.Style.TEMPERATE) continue;
                    // nothing of the temperate town left over: no slate, grey stone brick or white plaster
                    for (var s : t.blocks().blocks.values()) {
                        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
                        check(h, !id.contains("deepslate") && !id.startsWith("stone_brick") && !id.equals("calcite") && !id.contains("mushroom"),
                                style + " town has " + id);
                    }
                }
        }
        // the planned town: every building of the drawn plan stands, either way round, and everyone has a home and a way to it
        java.util.Set<String> plans = new java.util.HashSet<>();
        for (int size = MedievalTown.PLANNED; size <= MedievalTown.VILLAGE; size++)
        for (int seed = 7; seed <= 14; seed++) {
            boolean village = size == MedievalTown.VILLAGE;
            MedievalTown t = MedievalTown.plan(BlockPos.ZERO, seed, size, flat, Medieval.Style.TEMPERATE);
            plans.add(size + "/" + MedievalTown.variant(seed, size) + "/" + MedievalTown.mirrored(seed));
            String r = "planned " + size + " plan " + MedievalTown.variant(seed, size) + (MedievalTown.mirrored(seed) ? " mirrored " : " ") + t.report().getFirst();
            com.mechanical.Mechanical.LOGGER.info("TOWN {}", r);
            for (String b : size == MedievalTown.PLANNED ? List.of("church", "smithy", "market", "mayor", "guildhall", "inn", "watch", "stable", "storehouse", "barn", "bakehouse", "almshouse")
                    : village ? List.of("barn") : List.of("church", "smithy", "mayor", "inn", "watch", "storehouse", "bakehouse"))
                check(h, r.contains(b + "@"), "the planned town has no " + b + ": " + r);
            check(h, r.contains("steep joints 0,") && r.contains("doors cut off 0/"), "a step or a door nobody can reach in the planned town: " + r);
            check(h, t.houses >= (size == MedievalTown.PLANNED ? 30 : village ? 5 : 14) && t.beds() >= t.houses, "too few houses or beds in the planned town: " + r);
            if (village) { // the town's own: no mayor, no storehouse; its fields instead
                long farmland = t.blocks().blocks.values().stream().filter(s -> s.is(net.minecraft.world.level.block.Blocks.FARMLAND)).count();
                check(h, t.storehouse() == null && t.mayorHall() == null && farmland > 400 && t.sentries().isEmpty(), "a village with a mayor, a storehouse, a watch or no fields (" + farmland + "): " + r);
                check(h, t.blocks().homes.values().stream().allMatch(home -> home.work().isEmpty() || t.blocks().blocks.get(home.work().getFirst()).is(net.minecraft.world.level.block.Blocks.COMPOSTER)),
                        "a village household whose head does not farm: " + r);
                long farmers = t.blocks().homes.values().stream().flatMap(home -> home.work().stream()).filter(p -> t.blocks().blocks.get(p).is(net.minecraft.world.level.block.Blocks.COMPOSTER)).count();
                long working = t.blocks().homes.values().stream().mapToLong(home -> home.work().size()).sum();
                com.mechanical.Mechanical.LOGGER.info("medieval_town: village {} farmers of {} at work, {} farmland a farmer", farmers, working, farmland / Math.max(1, farmers));
                check(h, farmers * 2 >= working && farmland / Math.max(1, farmers) >= 25, // the fields want far more hands than a village has beds: all it has are at least half farmers
                        "a village with too few or too many farmers for its fields (" + farmers + " of " + working + ", " + farmland + " farmland): " + r);
            } else check(h, t.storehouse() != null && t.mayorHall() != null && t.lamps().size() >= 6 && t.beat().size() >= 12, "no storehouse, mayor's hall, lamps or round: " + r);
            check(h, t.pits().isEmpty(), "a pit nobody gets out of at " + t.pits() + ": " + r);
            {
                double adults = 0, working = 0;
                for (Medieval.Home home : t.blocks().homes.values()) {
                    int n = home.beds().size();
                    adults += n >= 2 ? n - 0.35 : n;
                    working += Math.min(home.work().size(), n >= 2 ? n - 0.35 : n);
                    check(h, home.work().size() <= n, "a house with more work blocks than beds: " + r);
                }
                double share = working / Math.max(1, adults);
                com.mechanical.Mechanical.LOGGER.info("medieval_town: {} {} of {} grown-ups at work ({}%)", village ? "village" : "town", (int) working, (int) adults, (int) (share * 100));
                check(h, share >= 0.6 && share <= 0.9, "not three in four of the grown-ups at work (" + (int) (share * 100) + "%): " + r);
            }
            check(h, t.unreached().isEmpty(), "a bed or a stair's head nobody can walk to: " + t.unreached() + ": " + r);
            check(h, t.blocks().landings.size() >= (size == MedievalTown.PLANNED ? t.houses + 9 : village ? 0 : t.houses + 5), "kit houses without a stair (" + t.blocks().landings.size() + " stairs): " + r);
            // a block the villagers take for a place of work stands only where a household works, or as the priest's in the church:
            // any other would be claimed by whoever passes (the lamp of a street stall, a barrel of goods)
            java.util.Set<BlockPos> work = new java.util.HashSet<>();
            for (Medieval.Home home : t.blocks().homes.values()) work.addAll(home.work());
            java.util.List<String> stray = new java.util.ArrayList<>();
            int[] priest = {0}, smith = {0};
            t.blocks().blocks.forEach((p, s) -> {
                var poi = net.minecraft.world.entity.ai.village.poi.PoiTypes.forState(s);
                if (poi.isEmpty() || poi.get().is(net.minecraft.world.entity.ai.village.poi.PoiTypes.HOME) || poi.get().is(net.minecraft.world.entity.ai.village.poi.PoiTypes.MEETING)
                        || poi.get().is(net.minecraft.world.entity.ai.village.poi.PoiTypes.LIGHTNING_ROD) || work.contains(p)) return;
                if (s.is(net.minecraft.world.level.block.Blocks.BLAST_FURNACE) || s.is(net.minecraft.world.level.block.Blocks.SMITHING_TABLE)
                        || s.is(net.minecraft.world.level.block.Blocks.GRINDSTONE)) smith[0]++; // the smithy's three smiths
                else if (s.is(net.minecraft.world.level.block.Blocks.BREWING_STAND)) priest[0]++;
                else stray.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath() + "@" + p.toShortString());
            });
            check(h, stray.isEmpty() && priest[0] == (village ? 0 : 1) && smith[0] == (village ? 0 : 3), "work blocks out of place in the planned town (priest's stands " + priest[0] + ", smith's " + smith[0] + "): " + stray);
        }
        check(h, plans.size() == 12, "not every drawn plan and its mirror came up (two for each of the three sizes): " + plans);
        // the same drawn streets in the desert and on the savanna, built with their own houses
        for (Medieval.Style style : new Medieval.Style[] {Medieval.Style.DESERT, Medieval.Style.SAVANNA})
            for (int size = MedievalTown.PLANNED; size <= MedievalTown.VILLAGE; size++)
                for (int seed = 7; seed <= 9; seed++) {
                    MedievalTown t = MedievalTown.plan(BlockPos.ZERO, seed, size, flat, style);
                    String r = style + " planned " + size + " " + t.report().getFirst();
                    com.mechanical.Mechanical.LOGGER.info("TOWN {}", r);
                    check(h, r.contains("doors cut off 0/") && t.houses >= (size == MedievalTown.PLANNED ? 30 : size == MedievalTown.TOWN ? 14 : 5) && t.beds() >= t.houses,
                            "too few houses or beds, or a door nobody reaches: " + r);
                    check(h, size == MedievalTown.VILLAGE || r.contains("church@") && r.contains("mayor@") && r.contains("storehouse@"), "no church, mayor or storehouse: " + r);
                    check(h, t.pits().isEmpty(), "a pit nobody gets out of at " + t.pits() + ": " + r);
                }
        // every kit building as the planned town furnishes it, at every size: its stair's head on the top floor and every bed
        // can be walked to from the cell before its door, and the beds are as many as asked for
        var K = com.mechanical.capital.CapitalKit.Front.HOME;
        int built = 0;
        for (int w = 7; w <= 17; w++)
            for (int d = 8; d <= 17; d++)
                for (int v = 0; v < 12; v++) {
                    boolean house = v >= 9, cart = v >= 4 && v <= 6, shop = v == 7 || v == 11;
                    if (house ? w > 11 || d > 9 : w < 9 || d < 9) continue;
                    var front = cart ? com.mechanical.capital.CapitalKit.Front.CART : shop ? com.mechanical.capital.CapitalKit.Front.SHOP : K;
                    var k = new com.mechanical.capital.CapitalKit.Spec(w, d, v < 3 || v == 10 ? 2 : 1, cart ? 5 : 4, v == 5 || v == 6 || v == 9 && w <= 9, v != 9,
                            v == 1 ? 2 : (w + d + v) % 2, 1, v % 3, front, v == 5 || v == 6, !cart && w >= 9, !cart, v == 0, 0, w * 131L + d * 17 + v,
                            v == 0 || v == 3 || v == 8 ? com.mechanical.capital.CapitalKit.Style.STONE : com.mechanical.capital.CapitalKit.Style.TIMBER);
                    Medieval m = new Medieval().at(BlockPos.ZERO, net.minecraft.world.level.block.Rotation.values()[(w + d + v) % 4]).kit(k);
                    int seed = w * 7 + d * 3 + v, beds = v == 2 || v == 8 ? 4 : house ? 1 + (w + d) % 3 : 0;
                    switch (v) {
                        case 0 -> m.townHall(k, seed);
                        case 1 -> m.guildHall(k, seed);
                        case 2 -> m.inn(k, seed);
                        case 3 -> m.watchHouse(k, seed);
                        case 4 -> m.stables(k, seed);
                        case 5 -> m.storehouse(k, seed);
                        case 6 -> m.titheBarn(k, seed);
                        case 7 -> m.bakehouse(k, seed);
                        case 8 -> m.almsHouse(k, seed);
                        default -> m.household(w, d, beds, seed, true, com.mechanical.capital.CapitalKit.doorX(k));
                    }
                    String what = "kit building " + v + " of " + w + "x" + d;
                    BlockPos door = new BlockPos(com.mechanical.capital.CapitalKit.doorX(k), 0, -1).rotate(net.minecraft.world.level.block.Rotation.values()[(w + d + v) % 4]);
                    var lost = m.unreached(List.of(door), p -> p.getY() < 0);
                    check(h, m.landings.size() == 1 && lost.isEmpty(), what + ": no stair, or its head or a bed nobody can walk to: " + lost);
                    check(h, m.beds == beds, what + ": " + m.beds + " beds of " + beds);
                    if (v == 0) check(h, !m.blocks.containsKey(new BlockPos(com.mechanical.capital.CapitalKit.doorX(k), 0, 2).rotate(net.minecraft.world.level.block.Rotation.values()[(w + d + v) % 4]))
                            || m.blocks.get(new BlockPos(com.mechanical.capital.CapitalKit.doorX(k), 0, 2).rotate(net.minecraft.world.level.block.Rotation.values()[(w + d + v) % 4])).isAir(), what + ": the mayor's cell is taken");
                    built++;
                }
        com.mechanical.Mechanical.LOGGER.info("TOWN kit buildings walked: {}", built);
        // the structure itself, far from the other tests
        BlockPos from = h.absolutePos(BlockPos.ZERO);
        int x = (from.getX() >> 4 << 4) + 8 - 3600, z = (from.getZ() >> 4 << 4) + 8 + 3600;
        String placed = com.mechanical.worldgen.PlaceStructure.place(h.getLevel(), "medieval_town", x, z);
        check(h, placed == null, "the town was refused: " + placed);
        // most of its grown-ups are bound to a work block of their own house (vanilla's own job search fills any left free)
        BlockPos centre = new BlockPos(x, from.getY(), z);
        var grown = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, new net.minecraft.world.phys.AABB(centre).inflate(200, 120, 200), v -> !v.isBaby());
        long bound = grown.stream().filter(v -> v.getData(Households.WORK) != Long.MIN_VALUE
                || v.getBrain().hasMemoryValue(net.minecraft.world.entity.ai.memory.MemoryModuleType.JOB_SITE)).count();
        com.mechanical.Mechanical.LOGGER.info("medieval_town: built town, {} of {} grown-ups bound to a work block", bound, grown.size());
        check(h, grown.size() >= 20 && bound * 100 >= grown.size() * 55L && bound * 100 <= grown.size() * 92L,
                "not about three in four of the town's grown-ups have work: " + bound + " of " + grown.size());
        // the town is a people of its own: everyone starts at 0, trades from 0, and its guards turn at -40
        BlockPos mid = new BlockPos(x, h.getLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        com.mechanical.people.Tribe town = Towns.tribeAt(h.getLevel(), mid);
        check(h, town != null, "no town found inside its wall at " + mid.toShortString());
        // the miner takes nothing of the town's, in its streets or on its earthwork outside the wall; open land is his
        int out = 0;
        while (Towns.townAt(h.getLevel(), mid.offset(0, 0, -out)) != null) out++; // out through the north wall
        for (int back : new int[] {0, out - 3, out + 10}) {
            BlockPos ground = surface(h, mid.offset(0, 0, -back));
            check(h, !TownWorker.diggable(h.getLevel(), ground), "the miner may dig the town's ground " + back + " blocks out at " + ground.toShortString());
        }
        check(h, TownWorker.diggable(h.getLevel(), surface(h, mid.offset(400, 0, 400))), "the miner may not dig open land");
        check(h, Towns.isTown(town.id) && town.temperament == com.mechanical.people.Tribe.Temperament.TOWN, "the town is not a town people: " + town.temperament);
        check(h, town.temperament.start == 0 && town.temperament.minTrade == 0, "a town should start at 0 and trade from 0");
        check(h, Towns.tribeAt(h.getLevel(), mid.offset(400, 0, 400)) == null, "a town found where none stands");
        // one of its folk dies: the bed is noted, and a newcomer bound to it arrives when the time is up
        var folk = h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, new net.minecraft.world.phys.AABB(mid).inflate(70, 40, 70),
                v -> v.getData(Households.BED) != Long.MIN_VALUE);
        check(h, !folk.isEmpty(), "no villager bound to a bed in the town");
        var dead = folk.getFirst();
        BlockPos bed = BlockPos.of(dead.getData(Households.BED));
        dead.kill(h.getLevel());
        var vacant = h.getLevel().getDataStorage().computeIfAbsent(Households.Vacant.TYPE);
        check(h, vacant.slots.size() == 3 && vacant.slots.get(0) == bed.asLong() && vacant.slots.get(2) <= h.getLevel().getGameTime() + Households.WEEK,
                "the dead villager's bed is not waiting for a newcomer within a week: " + vacant.slots);
        vacant.slots.set(2, 0L);
        Households.arrive(h.getLevel());
        check(h, vacant.slots.isEmpty() && h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, new net.minecraft.world.phys.AABB(bed).inflate(2),
                v -> v.isAlive() && v.getData(Households.BED) == bed.asLong()).size() == 1, "no newcomer took the dead villager's bed at " + bed.toShortString());
        // a village by hand, and the town rebuilt where it stands: still the same people
        String hamlet = com.mechanical.worldgen.PlaceStructure.place(h.getLevel(), "medieval_village", x + 480, z);
        check(h, hamlet == null, "the village was refused: " + hamlet);
        BlockPos green = new BlockPos(x + 480, mid.getY(), z);
        check(h, Towns.protectedLand(h.getLevel(), green) && !Towns.protectedLand(h.getLevel(), mid) && !Towns.protectedLand(h.getLevel(), green.offset(0, 0, 200)),
                "only a village's ground is shut to players' tools");
        check(h, !h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, new net.minecraft.world.phys.AABB(green).inflate(60, 30, 60), a -> a.getData(Towns.BEAST)).isEmpty(),
                "no beasts of its own in the village's paddock");
        String rebuilt = com.mechanical.worldgen.MedievalTownStructure.rebuild(h.getLevel(), mid);
        check(h, !rebuilt.startsWith("!"), "the town was not rebuilt: " + rebuilt);
        com.mechanical.people.Tribe after = Towns.tribeAt(h.getLevel(), mid);
        check(h, after != null && after.id.equals(town.id), "the rebuilt town is another people");
        mayorQuests(h, town);
        houses(h);
        drover(h);
        // the village taken away: no village, no beasts, nothing built left on its land, so another can be built there
        com.mechanical.worldgen.MedievalTownStructure.razeAt(h.getLevel(), green);
        check(h, !Towns.protectedLand(h.getLevel(), green), "the razed village still holds its land");
        check(h, h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.animal.Animal.class, new net.minecraft.world.phys.AABB(green).inflate(60, 30, 60), a -> a.getData(Towns.BEAST)).isEmpty()
                && h.getLevel().getEntitiesOfClass(net.minecraft.world.entity.npc.villager.Villager.class, new net.minecraft.world.phys.AABB(green).inflate(40, 30, 40)).isEmpty(),
                "the razed village's folk or beasts are still there");
        hamlet = com.mechanical.worldgen.PlaceStructure.place(h.getLevel(), "medieval_village", x + 480, z);
        check(h, hamlet == null, "a village could not be built on the razed one's land: " + hamlet);
        h.succeed();
    }

    /** The drover: nothing for a poor man, an animal beside the buyer for gold, with change; the mayor's exchange keeps the coins' rates. */
    private static void drover(GameTestHelper h) {
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.snapTo(h.absoluteVec(new net.minecraft.world.phys.Vec3(3.5, 1, 3.5)));
        TownWorker w = h.spawn(TownFolk.WORKER.get(), new BlockPos(2, 1, 2));
        w.setup(TownWorker.Role.DROVER, w.blockPosition(), w.blockPosition(), w.blockPosition(), List.of(), List.of());
        TownWorker.Stock stock = w.stock();
        var box = new net.minecraft.world.phys.AABB(p.blockPosition()).inflate(1);
        check(h, !w.sell(p) && h.getLevel().getEntities(stock.type(), box, e -> true).isEmpty(), "the drover gave an animal away");
        p.getInventory().add(new net.minecraft.world.item.ItemStack(com.mechanical.Coins.GOLD_COIN.get(), stock.gold() + 1));
        check(h, w.sell(p) && h.getLevel().getEntities(stock.type(), box, e -> true).size() == 1, "no animal beside the buyer");
        check(h, com.mechanical.Coins.worth(p) == com.mechanical.Coins.GOLD, "the price is " + stock.gold() + " gold, left: " + com.mechanical.Coins.worth(p));
        var offers = h.spawn(TownFolk.MAYOR.get(), new BlockPos(4, 1, 2)).getOffers();
        check(h, offers.size() == 4 && offers.stream().allMatch(o -> !o.isOutOfStock()), "the mayor changes coins four ways");
    }

    /** The mayor's line: bread first, partial hand-ins add up, the tabard comes with the third, the last waits for friends. */
    private static void mayorQuests(GameTestHelper h, com.mechanical.people.Tribe town) {
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 10));
        check(h, MayorQuests.handIn(p, town) == 10 && MayorQuests.of(p, town).delivered() == 10, "10 of 64 bread should count");
        p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 60));
        MayorQuests.handIn(p, town);
        check(h, MayorQuests.of(p, town).stage() == 1 && p.getInventory().countItem(net.minecraft.world.item.Items.BREAD) == 6, "bread done, 6 left over");
        int rep = town.reputation(p);
        check(h, rep == MayorQuests.STANDING_PER_QUEST, "a quest should raise the standing by " + MayorQuests.STANDING_PER_QUEST + ", is " + rep);
        // the roads (the stage the bread leads to): only kills near this town count
        var middle = net.minecraft.world.level.ChunkPos.unpack(town.id.getLeastSignificantBits()).getMiddleBlockPosition(64);
        MayorQuests.slain(p, middle.offset(MayorQuests.HUNT_REACH + 20, 0, 0));
        MayorQuests.slain(p, middle.offset(40, 0, 0));
        check(h, MayorQuests.of(p, town).delivered() == 1, "one of the two kills was near the town: " + MayorQuests.of(p, town).delivered());
        // a skill quest: nothing without the level, the Tabard with it
        int captain = MayorQuests.QUESTS.stream().map(com.mechanical.people.OakQuests.Quest::id).toList().indexOf("captain");
        MayorQuests.set(p, town, new MayorQuests.Progress(captain, 0));
        MayorQuests.handIn(p, town);
        check(h, MayorQuests.of(p, town).stage() == captain, "the captaincy without the Melee level");
        p.setData(com.mechanical.skills.Skills.XP.get(), java.util.Map.of(com.mechanical.skills.Skill.MELEE.key(), com.mechanical.skills.Skills.xpForLevel(25)));
        MayorQuests.handIn(p, town);
        check(h, p.getInventory().countItem(MayorQuests.TOWN_TABARD.get()) == 1, "Melee 25 should give the Town Tabard");
        for (var q : MayorQuests.QUESTS) {
            check(h, q.item().get() != net.minecraft.world.item.Items.AIR && !q.rewards().get(0).get().isEmpty(), "quest " + q.id() + " has no icon or reward");
            check(h, q.id().equals("fealty") || (q.task() == com.mechanical.people.OakQuests.Task.SKILL) == MayorQuests.SKILLS.containsKey(q.id()), "quest " + q.id() + " and its skill disagree"); // the oath counts standing, not a skill
        }
        MayorQuests.set(p, town, new MayorQuests.Progress(MayorQuests.FRIEND_QUEST, 0));
        p.getInventory().add(new net.minecraft.world.item.ItemStack(com.mechanical.people.StoneWatchers.item("flawless_ruby")));
        check(h, MayorQuests.handIn(p, town) == 0, "the guild's gift is only for friends of the town");
        town.addReputation(p, com.mechanical.people.Tribe.FRIENDLY);
        MayorQuests.handIn(p, town);
        check(h, p.getInventory().countItem(MayorQuests.TOWN_SIGNET.get()) == 1, "a friend's ruby should give the Town Signet");
        town.addReputation(p, -200);
        check(h, MayorQuests.closed(p, town), "a disliked player gets no tasks");
    }

    /**
     * Every house plan in every style, built one after another in the test area: a villager on the lane before its door must
     * find a way in to each of its beds (up the stair where they are upstairs) and to its work block.
     */
    private static void houses(GameTestHelper h) {
        var level = h.getLevel();
        int flags = net.minecraft.world.level.block.Block.UPDATE_CLIENTS | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE;
        var ground = net.minecraft.world.level.block.Blocks.STONE.defaultBlockState();
        for (BlockPos p : BlockPos.betweenClosed(h.absolutePos(new BlockPos(-2, 0, 0)), h.absolutePos(new BlockPos(18, 0, 18)))) level.setBlock(p, ground, flags);
        BlockPos o = h.absolutePos(new BlockPos(4, 1, 6));
        var villager = h.spawnWithNoFreeWill(net.minecraft.world.entity.EntityTypes.VILLAGER, 1, 1, 1);
        int[][] sizes = {{7, 9}, {7, 7}, {5, 9}, {5, 7}, {9, 7}, {5, 6}, {5, 5}, {4, 7}, {4, 5}};
        int built = 0;
        for (Medieval.Style style : Medieval.Style.values())
            for (int[] size : sizes)
                for (int storeys = 1; storeys <= 2; storeys++)
                    for (boolean jetty : new boolean[] {false, true})
                        for (int door : new int[] {1, size[0] / 2, size[0] - 2}) {
                            int w = size[0], d = size[1], i = built++;
                            boolean[] flush = new boolean[w];
                            java.util.Arrays.fill(flush, true);
                            Medieval m = new Medieval(style).at(o, net.minecraft.world.level.block.Rotation.NONE);
                            m.house(new Medieval.House(w, d, storeys, i % 3, i % 4 == 0, i % 2 == 0, i % 5 == 0, MedievalTown.roof(style, i % 7), MedievalTown.plaster(style, i % 7)),
                                    jetty, 100 + i * 37, door, flush);
                            m.blocks.forEach((p, s) -> level.setBlock(p, s, flags));
                            String what = style + " house " + w + "x" + d + ", " + storeys + " storeys, door " + door + (jetty ? ", jetty" : "");
                            villager.snapTo(o.getX() + door + 0.5, o.getY(), o.getZ() - 2 + 0.5);
                            villager.setOnGround(true); // a navigation only plans from the ground
                            Medieval.Home home = m.homes.get(o);
                            java.util.List<BlockPos> goals = new java.util.ArrayList<>(home == null ? List.of() : home.beds());
                            if (home != null) goals.addAll(home.work());
                            for (BlockPos goal : goals) {
                                var path = villager.getNavigation().createPath(goal, 1);
                                check(h, path != null && path.canReach(), what + ": no way from the lane to " + level.getBlockState(goal).getBlock().getName().getString()
                                        + " at " + h.relativePos(goal).toShortString());
                            }
                            m.blocks.keySet().forEach(p -> level.setBlock(p, p.getY() < o.getY() ? ground : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), flags));
                        }
        com.mechanical.Mechanical.LOGGER.info("medieval_town: {} house plans walked", built);
        // the town's own buildings, in every style: the same walk to every bed and work block
        for (Medieval.Style style : Medieval.Style.values()) {
            java.util.Map<String, Consumer<Medieval>> big = new java.util.LinkedHashMap<>();
            big.put("inn", Medieval::inn);
            big.put("mayor's house", m -> m.mayorHouse(9, 9));
            big.put("smithy", Medieval::smithy);
            big.put("storehouse", Medieval::storehouse);
            big.forEach((name, build) -> {
                Medieval m = new Medieval(style).at(o, net.minecraft.world.level.block.Rotation.NONE);
                build.accept(m);
                m.blocks.forEach((p, s) -> level.setBlock(p, s, flags));
                Medieval.Home home = m.homes.get(o);
                java.util.List<BlockPos> goals = new java.util.ArrayList<>(home == null ? List.of() : home.beds());
                if (home != null) goals.addAll(home.work());
                for (BlockPos goal : goals) {
                    boolean reached = false;
                    for (int x = 0; x < 9 && !reached; x++) { // from somewhere on the lane before it
                        villager.snapTo(o.getX() + x + 0.5, o.getY(), o.getZ() - 2 + 0.5);
                        villager.setOnGround(true);
                        var path = villager.getNavigation().createPath(goal, 1);
                        reached = path != null && path.canReach();
                    }
                    check(h, reached, style + " " + name + ": no way from the lane to " + level.getBlockState(goal).getBlock().getName().getString()
                            + " at " + h.relativePos(goal).toShortString());
                }
                m.blocks.keySet().forEach(p -> level.setBlock(p, p.getY() < o.getY() ? ground : net.minecraft.world.level.block.Blocks.AIR.defaultBlockState(), flags));
            });
        }
    }

    private MedievalTownTest() {}
}
