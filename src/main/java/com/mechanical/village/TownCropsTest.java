package com.mechanical.village;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.Farming;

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

/** A cold town and a hot one grow different crops, every one of them inside its own climate window at the town's temperature. */
@EventBusSubscriber(modid = MODID)
public final class TownCropsTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final Identifier ID = Identifier.fromNamespaceAndPath(MODID, "town_crops");

    static {
        TEST_FUNCTIONS.register("town_crops", () -> TownCropsTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(ID, new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(ID, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, ID), com.mechanical.TestArea.of(env, 8, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException("town_crops: " + what);
    }

    private static void test(GameTestHelper h) {
        for (long seed = 1; seed <= 20; seed++) {
            TownCrops cold = new TownCrops(seed, Medieval.Style.TEMPERATE, -0.35F);
            TownCrops hot = new TownCrops(seed, Medieval.Style.DESERT, 0.6F);
            check(h, !cold.fields.equals(hot.fields) && !cold.trees.equals(hot.trees), "seed " + seed + ": the same crops cold and hot: " + cold.fields + " " + cold.trees);
            for (TownCrops c : List.of(cold, hot)) {
                check(h, c.fields.size() >= 3 && !c.garden.isEmpty() && !c.bushes.isEmpty() && !c.trees.isEmpty(), "seed " + seed + " at " + c.temp + ": too little " + c.fields + c.garden + c.bushes + c.trees);
                for (List<TownCrops.Plant> all : List.of(c.fields, c.garden)) for (TownCrops.Plant p : all) {
                    Farming.Climate w = Farming.climate(TownGround.state(p.at(1)).getBlock());
                    check(h, w != null && w.min() < c.temp && c.temp < w.max(), p.id() + " at " + c.temp + " outside its window " + w);
                }
                for (List<TownCrops.Plant> all : List.of(c.herbs, c.bushes, c.trees)) for (TownCrops.Plant p : all) check(h, c.fit(p) > 0, p.id() + " at base " + c.base);
                for (int i = 0; i < 30; i++) c.tree((x, y, z, s) -> {}, 0, 64, 0, i); // every tree's blocks exist
                for (int i = 0; i < 6; i++) c.bed(i, 1); // and every bed's plant
                for (int i = 0; i < c.bushes.size(); i++) c.bush(i);
            }
            if (seed <= 3) for (float w : new float[] {-0.35F, 0, 0.3F}) for (Medieval.Style style : Medieval.Style.values()) {
                if (style != Medieval.Style.TEMPERATE && w != 0) continue;
                TownCrops c = new TownCrops(seed, style, w);
                com.mechanical.Mechanical.LOGGER.info("town_crops: seed {} {} {} (base {}, {}): fields {} garden {} herbs {} bushes {} trees {}", seed, style, w, c.base, c.temp,
                        c.fields.stream().map(TownCrops.Plant::id).toList(), c.garden.stream().map(TownCrops.Plant::id).toList(), c.herbs.stream().map(TownCrops.Plant::id).toList(),
                        c.bushes.stream().map(TownCrops.Plant::id).toList(), c.trees.stream().map(TownCrops.Plant::id).toList());
            }
        }
        // every orchard tree grows in its sapling's own shape: a trunk and a crown of its own leaves
        for (TownCrops.Plant p : TownCrops.TREES) {
            var f = h.getLevel().registryAccess().lookupOrThrow(Registries.FEATURE).getValue(Identifier.fromNamespaceAndPath(MODID, p.id()));
            check(h, f instanceof net.minecraft.world.level.levelgen.feature.TreeFeature, p.id() + " has no tree feature: " + f);
            java.util.Map<net.minecraft.core.BlockPos, net.minecraft.world.level.block.state.BlockState> out = new java.util.HashMap<>();
            TownCrops.grow((net.minecraft.world.level.levelgen.feature.TreeFeature) f, net.minecraft.util.RandomSource.create(1), out);
            long logs = out.values().stream().filter(s -> s.is(net.minecraft.tags.BlockTags.LOGS)).count();
            long leaves = out.values().stream().filter(s -> s.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock).count();
            check(h, logs >= 2 && leaves >= 12, p.id() + " grew " + logs + " logs and " + leaves + " leaves");
        }
        // drawn on a whole land, cold and hot: every column and every tree, and the cold land's fields hold its own crops
        for (var site : List.of(new com.mechanical.worldgen.region.TownSites.Site(0, -500, 99, 1, com.mechanical.worldgen.region.TownSites.SMALL, Medieval.Style.TEMPERATE, -0.35F),
                new com.mechanical.worldgen.region.TownSites.Site(0, -500, 99, 1, com.mechanical.worldgen.region.TownSites.SMALL, Medieval.Style.DESERT, 0.6F))) {
            TownLand t = new TownLand(site, Heraldry.DEFAULT, (x, z) -> 80);
            TownGround ground = new TownGround(t);
            java.util.Set<String> grown = new java.util.TreeSet<>();
            for (int x = -t.R; x <= t.R; x++) for (int z = -t.R; z <= t.R; z++)
                if (t.half(x, z) != Short.MIN_VALUE) ground.cover(x, z, 70, (y, st) -> {
                    if (st.getBlock() instanceof net.minecraft.world.level.block.CropBlock || st.getBlock() instanceof net.minecraft.world.level.block.StemBlock)
                        grown.add(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath());
                });
            for (int[] tree : t.trees) t.tree(tree, (x, y, z, st) -> {});
            for (TownCrops.Plant p : t.crops.fields) check(h, grown.stream().anyMatch(g -> p.id().contains(g)), site.style() + ": no " + p.id() + " in its fields: " + grown);
            com.mechanical.Mechanical.LOGGER.info("town_crops: {} land grows {}", site.style(), grown);
        }
        h.succeed();
    }
}
