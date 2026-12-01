package com.mechanical.deepfolk;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Map;
import java.util.function.Consumer;

import com.mechanical.BloomeryBlockEntity;
import com.mechanical.Coins;
import com.mechanical.KilnBlockEntity;
import com.mechanical.TestArea;
import com.mechanical.worldgen.DwarfHall;
import com.mechanical.worldgen.SurtLair;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.attribute.EnvironmentAttributes;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.trading.MerchantOffer;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.Biomes;
import net.minecraft.world.level.biome.MobSpawnSettings;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Game tests for the deep folk: the Dwarf's trades (raw ore for coin, lamps and iron heads, nothing of a later age; a
 * trade is counted; struck, he holds a grudge), a dwarf hall built in solid Deep Rock (lit, stocked, inhabited), where
 * Muspels live (the depth rule, the Underworld biomes' spawns, not in the band) and what they are (fire-proof, burning
 * claws, embers as loot and a hot fuel), Surt (asleep until woken, a boss bar's phases: at half health his sword lights
 * and Muspels come; the shard on his death, Fire Resistance in the hand) and the lairs' one chosen chunk per region.
 */
@EventBusSubscriber(modid = MODID)
public final class DeepFolkTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Map<String, Consumer<GameTestHelper>> TESTS = new java.util.LinkedHashMap<>();

    static {
        TESTS.put("deepfolk_dwarf_trade", DeepFolkTest::dwarfTrade);
        TESTS.put("deepfolk_dwarf_hall", DeepFolkTest::dwarfHall);
        TESTS.put("deepfolk_muspel", DeepFolkTest::muspel);
        TESTS.put("deepfolk_surt", DeepFolkTest::surt);
        TESTS.put("deepfolk_surt_lair_regions", DeepFolkTest::lairRegions);
        TESTS.forEach((name, fn) -> TEST_FUNCTIONS.register(name, () -> fn));
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        for (String name : TESTS.keySet()) {
            var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, name), new TestEnvironmentDefinition.AllOf(List.of()));
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, name), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, name)), TestArea.of(env, 600, true)));
        }
    }

    /** Stone floor at y 0, air above up to {@code height}, x/z 0..16. */
    private static void floor(GameTestHelper h, int height) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) {
            h.setBlock(x, 0, z, Blocks.STONE);
            for (int y = 1; y <= height; y++) h.setBlock(x, y, z, Blocks.AIR);
        }
    }

    /** What {@code who}'s loot table gives once (killed by a generic hit). */
    private static List<ItemStack> loot(ServerLevel level, String table, net.minecraft.world.entity.Entity who) {
        var t = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(MODID, table)));
        return t.getRandomItems(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, who.position())
                .withParameter(LootContextParams.THIS_ENTITY, who).withParameter(LootContextParams.DAMAGE_SOURCE, level.damageSources().generic())
                .create(LootContextParamSets.ENTITY));
    }

    private static List<ItemStack> chestLoot(ServerLevel level, String table, Vec3 at) {
        var t = level.getServer().reloadableRegistries().getLootTable(ResourceKey.create(Registries.LOOT_TABLE, Identifier.fromNamespaceAndPath(MODID, table)));
        return t.getRandomItems(new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, at).create(LootContextParamSets.CHEST));
    }

    /** The dwarf buys every raw ore and raw ore block for coin and sells light and iron heads; a trade counts; a blow sours him. */
    private static void dwarfTrade(GameTestHelper h) {
        floor(h, 4);
        Dwarf d = h.spawn(DeepFolk.DWARF.get(), new BlockPos(8, 1, 8));
        var offers = d.getOffers();
        List<Item> raw = List.of(Items.RAW_COPPER, com.mechanical.BronzeOres.CASSITERITE.get(), com.mechanical.IronOres.RAW_GALENA.get(), Items.RAW_IRON,
                Items.RAW_GOLD, Items.RAW_COPPER_BLOCK, com.mechanical.BronzeOres.RAW_TIN_BLOCK_ITEM.get(), com.mechanical.IronOres.RAW_GALENA_BLOCK_ITEM.get(),
                Items.RAW_IRON_BLOCK, Items.RAW_GOLD_BLOCK);
        for (Item r : raw) h.assertTrue(offers.stream().anyMatch(o -> o.getBaseCostA().is(r) && isCoin(o.getResult())),
                "he buys " + BuiltInRegistries.ITEM.getKey(r) + " for coin");
        for (Item s : List.of(Items.LANTERN, com.mechanical.Bronze.BRONZE_LANTERN_ITEM.get(), com.mechanical.Smithing.IRON_PICKAXE_HEAD.get()))
            h.assertTrue(offers.stream().anyMatch(o -> o.getResult().is(s) && isCoin(o.getBaseCostA())), "he sells " + BuiltInRegistries.ITEM.getKey(s));
        h.assertFalse(offers.stream().anyMatch(o -> BuiltInRegistries.ITEM.getKey(o.getResult().getItem()).getPath().startsWith("steel")),
                "nothing of the Steel Age");
        MerchantOffer first = offers.get(0);
        int uses = first.getUses();
        d.notifyTrade(first);
        h.assertTrue(first.getUses() == uses + 1, "a trade is counted");
        Player p = h.makeMockPlayer(GameType.SURVIVAL);
        p.snapTo(h.absoluteVec(new Vec3(8.5, 1, 10.5)));
        d.hurtServer(h.getLevel(), h.getLevel().damageSources().playerAttack(p), 1.0F);
        h.assertTrue(d.isAlive() && d.getLastHurtByMob() == p, "he was struck");
        h.succeed();
    }

    private static boolean isCoin(ItemStack s) {
        return s.is(Coins.COPPER_COIN.get()) || s.is(Coins.SILVER_COIN.get()) || s.is(Coins.GOLD_COIN.get());
    }

    /** A hall cut into solid Deep Rock: lanterns, the worktable and stores, a dwarf at home in it. */
    private static void dwarfHall(GameTestHelper h) {
        var deep = BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(MODID, "deep_rock"));
        for (int x = 0; x <= 16; x++) for (int z = 2; z <= 14; z++) for (int y = 0; y <= 7; y++) h.setBlock(x, y, z, deep);
        BlockPos c = h.absolutePos(new BlockPos(8, 2, 8));
        h.assertTrue(DwarfHall.solid(h.getLevel(), c, Direction.EAST), "solid rock reads as a site");
        DwarfHall.build(h.getLevel(), h.getLevel().getRandom(), c, Direction.EAST, 2);
        AABB box = new AABB(c).inflate(8, 4, 8);
        int lanterns = 0, barrels = 0;
        for (BlockPos p : BlockPos.betweenClosed(c.offset(-8, -2, -6), c.offset(8, 5, 6))) {
            if (h.getLevel().getBlockState(p).is(Blocks.LANTERN)) lanterns++;
            if (h.getLevel().getBlockState(p).is(Blocks.BARREL)) barrels++;
        }
        h.assertTrue(lanterns >= 3, "lit by lanterns (" + lanterns + ")");
        h.assertTrue(barrels == 3, "three barrels of stores");
        h.assertTrue(h.getLevel().getBlockState(c.below()).getBlock() != Blocks.AIR && h.getLevel().getBlockState(c).isAir(), "a floor and room");
        h.assertFalse(DwarfHall.solid(h.getLevel(), c, Direction.EAST), "a hall already there is no longer solid rock");
        h.startSequence().thenWaitUntil(() -> h.assertTrue(!h.getLevel().getEntitiesOfClass(Dwarf.class, box).isEmpty(), "a dwarf lives there"))
                .thenExecute(() -> {
                    Dwarf d = h.getLevel().getEntitiesOfClass(Dwarf.class, box).get(0);
                    h.assertTrue(d.hasHome() && d.getHomePosition().equals(c), "his home is the hall");
                    List<ItemStack> stores = chestLoot(h.getLevel(), "chests/dwarf_hall", Vec3.atCenterOf(c));
                    h.assertFalse(stores.isEmpty(), "the barrel holds stores");
                }).thenSucceed();
    }

    private static boolean monsterIn(ServerLevel level, ResourceKey<Biome> key, EntityType<?> type) {
        Biome biome = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(key).value();
        MobSpawnSettings s = biome.getModifiedEnvironmentAttributes().applyModifier(EnvironmentAttributes.NATURAL_MOB_SPAWNS, MobSpawnSettings.EMPTY);
        return s.getMobsToSpawn(MobCategory.MONSTER).unwrap().stream().anyMatch(w -> w.value().type() == type);
    }

    /** Muspels: in the Underworld's biomes and halls only; fire-proof, burning claws, embers that burn hot. */
    private static void muspel(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        for (var b : List.of(Biomes.NETHER_WASTES, Biomes.BASALT_DELTAS, Biomes.CRIMSON_FOREST, Biomes.SOUL_SAND_VALLEY, Biomes.WARPED_FOREST))
            h.assertTrue(monsterIn(level, b, DeepFolk.MUSPEL.get()), "Muspels in " + b.identifier());
        h.assertFalse(monsterIn(level, Biomes.DRIPSTONE_CAVES, DeepFolk.MUSPEL.get()), "not in the caves above");
        h.assertTrue(DeepFolk.muspelDepth(-120) && DeepFolk.muspelDepth(-210), "in the halls");
        h.assertFalse(DeepFolk.muspelDepth(-70) || DeepFolk.muspelDepth(-90) || DeepFolk.muspelDepth(-240), "not in the band, the roof or the lava sea's bed");
        floor(h, 4);
        Muspel m = h.spawn(DeepFolk.MUSPEL.get(), new BlockPos(4, 1, 8));
        h.assertTrue(m.fireImmune(), "fire-proof");
        var pig = h.spawn(net.minecraft.world.entity.EntityTypes.PIG, new BlockPos(5, 1, 8));
        m.doHurtTarget(level, pig);
        h.assertTrue(pig.isOnFire(), "its claws set alight");
        List<ItemStack> drops = loot(level, "entities/muspel", m);
        h.assertTrue(drops.stream().anyMatch(s -> s.is(DeepFolk.MUSPEL_EMBER.get())), "it leaves embers");
        ItemStack ember = new ItemStack(DeepFolk.MUSPEL_EMBER.get());
        h.assertTrue(KilnBlockEntity.FUELS.stream().anyMatch(f -> f.item().test(ember) && f.maxTemp() > KilnBlockEntity.FUELS.getLast().maxTemp()),
                "an ember burns hotter than charcoal in the kiln");
        h.assertTrue(BloomeryBlockEntity.FUELS.stream().anyMatch(f -> f.item().test(ember)), "and burns in the Bloomery");
        h.succeed();
    }

    /** Surt: asleep, woken; at half health his sword lights and two Muspels come; the shard drops and wards off fire. */
    private static void surt(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h, 8);
        Surt s = h.spawn(DeepFolk.SURT.get(), new BlockPos(8, 1, 8));
        h.assertFalse(s.isAwake(), "he sits asleep");
        s.wake();
        h.assertTrue(s.isAwake() && s.action() == Surt.RISE, "woken, he rises");
        AABB box = new AABB(s.blockPosition()).inflate(10, 4, 10);
        h.startSequence()
                .thenWaitUntil(() -> h.assertTrue(s.action() != Surt.RISE, "risen"))
                .thenExecute(() -> s.setHealth(s.getMaxHealth() * 0.45F))
                .thenWaitUntil(() -> h.assertTrue(s.isFlaming(), "at half health his sword bursts into flame"))
                .thenWaitUntil(() -> h.assertTrue(level.getEntitiesOfClass(Muspel.class, box).size() >= 1, "Muspels climb out of the fire"))
                .thenExecute(() -> {
                    h.assertTrue(level.getEntitiesOfClass(Muspel.class, box).size() <= 2, "two at most");
                    List<ItemStack> drops = loot(level, "entities/surt", s);
                    h.assertTrue(drops.stream().anyMatch(i -> i.is(DeepFolk.SURT_SWORD_SHARD.get())), "he leaves the shard of his sword");
                    Player p = h.makeMockPlayer(GameType.SURVIVAL);
                    p.setItemInHand(net.minecraft.world.InteractionHand.OFF_HAND, new ItemStack(DeepFolk.SURT_SWORD_SHARD.get()));
                    p.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, ItemStack.EMPTY);
                    DeepFolk.shardWard(p); // what the player tick does once a second (a mock player isn't ticked)
                    h.assertTrue(p.hasEffect(MobEffects.FIRE_RESISTANCE), "the shard in hand keeps the fire off");
                })
                .thenSucceed();
    }

    /** Exactly one chunk in each lair region may hold Surt's lair. */
    private static void lairRegions(GameTestHelper h) {
        for (long seed : new long[] {0L, 20261201L, -77L}) for (int[] r : new int[][] {{0, 0}, {1, -1}, {-3, 2}}) {
            int n = 0;
            for (int cx = 0; cx < SurtLair.REGION; cx++) for (int cz = 0; cz < SurtLair.REGION; cz++)
                if (SurtLair.chosen(seed, r[0] * SurtLair.REGION + cx, r[1] * SurtLair.REGION + cz)) n++;
            h.assertTrue(n == 1, "one lair chunk in region " + r[0] + "," + r[1] + " of seed " + seed + " (" + n + ")");
        }
        h.succeed();
    }
}
