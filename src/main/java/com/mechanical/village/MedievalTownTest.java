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
                    if (style == Medieval.Style.TEMPERATE) continue;
                    // nothing of the temperate town left over: no slate, grey stone brick or white plaster
                    for (var s : t.blocks().blocks.values()) {
                        String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath();
                        check(h, !id.contains("deepslate") && !id.startsWith("stone_brick") && !id.equals("calcite") && !id.contains("mushroom"),
                                style + " town has " + id);
                    }
                }
        }
        // the structure itself, far from the other tests
        BlockPos from = h.absolutePos(BlockPos.ZERO);
        int x = (from.getX() >> 4 << 4) + 8 - 3600, z = (from.getZ() >> 4 << 4) + 8 + 3600;
        String placed = com.mechanical.worldgen.PlaceStructure.place(h.getLevel(), "medieval_town", x, z);
        check(h, placed == null, "the town was refused: " + placed);
        // the town is a people of its own: everyone starts at 0, trades from 0, and its guards turn at -40
        BlockPos mid = new BlockPos(x, h.getLevel().getHeight(net.minecraft.world.level.levelgen.Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z);
        com.mechanical.people.Tribe town = Towns.tribeAt(h.getLevel(), mid);
        check(h, town != null, "no town found inside its wall at " + mid.toShortString());
        check(h, Towns.isTown(town.id) && town.temperament == com.mechanical.people.Tribe.Temperament.TOWN, "the town is not a town people: " + town.temperament);
        check(h, town.temperament.start == 0 && town.temperament.minTrade == 0, "a town should start at 0 and trade from 0");
        check(h, Towns.tribeAt(h.getLevel(), mid.offset(400, 0, 400)) == null, "a town found where none stands");
        mayorQuests(h, town);
        h.succeed();
    }

    /** The mayor's line: bread first, partial hand-ins add up, the tabard comes with the third, the last waits for friends. */
    private static void mayorQuests(GameTestHelper h, com.mechanical.people.Tribe town) {
        var p = h.makeMockPlayer(net.minecraft.world.level.GameType.SURVIVAL);
        p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 10));
        check(h, MayorQuests.handIn(p, town) == 10 && MayorQuests.of(p, town).delivered() == 10, "10 of 24 bread should count");
        p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.BREAD, 20));
        MayorQuests.handIn(p, town);
        check(h, MayorQuests.of(p, town).stage() == 1 && p.getInventory().countItem(net.minecraft.world.item.Items.BREAD) == 6, "bread done, 6 left over");
        int rep = town.reputation(p);
        check(h, rep == MayorQuests.STANDING_PER_QUEST, "a quest should raise the standing by " + MayorQuests.STANDING_PER_QUEST + ", is " + rep);
        MayorQuests.set(p, town, new MayorQuests.Progress(2, 0));
        p.getInventory().add(new net.minecraft.world.item.ItemStack(com.mechanical.Ironworking.WROUGHT_IRON_INGOT.get(), 8));
        MayorQuests.handIn(p, town);
        check(h, p.getInventory().countItem(MayorQuests.TOWN_TABARD.get()) == 1, "the iron should give the Town Tabard");
        MayorQuests.set(p, town, new MayorQuests.Progress(MayorQuests.FRIEND_QUEST, 0));
        p.getInventory().add(new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.GOLD_INGOT, 6));
        check(h, MayorQuests.handIn(p, town) == 0, "the guild's gift is only for friends of the town");
        town.addReputation(p, com.mechanical.people.Tribe.FRIENDLY);
        MayorQuests.handIn(p, town);
        check(h, p.getInventory().countItem(MayorQuests.TOWN_SIGNET.get()) == 1, "a friend's gold should give the Town Signet");
        town.addReputation(p, -200);
        check(h, MayorQuests.closed(p, town), "a disliked player gets no tasks");
    }

    private MedievalTownTest() {}
}
