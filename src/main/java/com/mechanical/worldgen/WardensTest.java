package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.Trees;
import com.mechanical.people.PlaceTitles;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.QuartPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.commands.FillBiomeCommand;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.item.BoneMealItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.biome.Biome;
import net.minecraft.world.level.biome.BiomeResolver;
import net.minecraft.world.level.biome.MultiNoiseBiomeSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SaplingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.densityfunction.SamplerContext;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** The Wardens' Clearing: the ring's width and place, rivers kept, the seed's spots, saplings that never grow, the titles. */
@EventBusSubscriber(modid = MODID)
public final class WardensTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"wardens_clearing_ring", "wardens_clearing_spots", "wardens_clearing_saplings", "wardens_clearing_titles"};

    static {
        TEST_FUNCTIONS.register("wardens_clearing_ring", () -> WardensTest::ring);
        TEST_FUNCTIONS.register("wardens_clearing_spots", () -> WardensTest::spots);
        TEST_FUNCTIONS.register("wardens_clearing_saplings", () -> WardensTest::saplings);
        TEST_FUNCTIONS.register("wardens_clearing_titles", () -> WardensTest::titles);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "wardens_clearing"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 200, true)));
    }

    static final long[] SEEDS = {12345, 777, 4242};

    /** Width 80-130 everywhere; the real resolver puts the biome in the ring (rivers and seas kept) and nowhere far in or out. */
    private static void ring(GameTestHelper h) {
        for (long seed : SEEDS) {
            RoadNetwork net = RoadNetwork.forSeed(h.getLevel().getServer(), seed);
            WardLine line = WardLine.of(net);
            h.assertTrue(line != null, "seed " + seed + " has a wall");
            for (double s = 0; s < line.length(); s += 7) {
                double[] p = line.point(s);
                for (int k = 0; k < 3; k++) {
                    double w = WardensClearing.width(line, s, p[0] + k * 37, p[1] - k * 23);
                    h.assertTrue(w >= WardensClearing.NARROWEST && w <= WardensClearing.WIDEST, "width " + w + " at s " + s + " (seed " + seed + ")");
                }
            }
            var source = (MultiNoiseBiomeSource) net.world.gen().getBiomeSource();
            var sampler = net.world.rs().createClimateSampler(SamplerContext.EMPTY_UNCACHED);
            BiomeResolver resolver = source.createResolver(sampler);
            int inRing = 0, clearing = 0, kept = 0, wrongKept = 0, far = 0;
            double minW = 1e9, maxW = 0;
            for (int i = 0; i < 360; i++) {
                double a = i * Math.PI / 180, c = Math.cos(a), sn = Math.sin(a), r0 = line.radiusAt(c, sn);
                // the ring along this ray: first and last radius inside it
                double first = Double.NaN, last = Double.NaN;
                for (double r = r0 - 30; r < r0 + 200; r += 1) {
                    if (WardensClearing.inRing(line, r * c, r * sn)) {
                        if (Double.isNaN(first)) first = r;
                        last = r;
                    }
                }
                h.assertTrue(!Double.isNaN(first), "the ring crosses ray " + i + " (seed " + seed + ")");
                h.assertTrue(line.distance(first * c, first * sn) >= -1, "the ring starts at the wall, not inside it: ray " + i);
                double span = line.nearest(last * c, last * sn, null); // the width is across the wall, not along the ray
                minW = Math.min(minW, span);
                maxW = Math.max(maxW, span);
                for (double d : new double[] {-120, 20, 60, span + 60}) {
                    double r = r0 + d;
                    int x = (int) Math.round(r * c), z = (int) Math.round(r * sn);
                    int y = net.world.gen().getBaseHeight(x, z, Heightmap.Types.OCEAN_FLOOR_WG, net.world.heights(), net.world.rs());
                    Holder<Biome> got = resolver.getNoiseBiome(QuartPos.fromBlock(x), QuartPos.fromBlock(y), QuartPos.fromBlock(z));
                    Holder<Biome> raw = WardLine.biome(source, sampler, x, z);
                    boolean ring = WardensClearing.inRing(line, x, z);
                    if (!ring) {
                        // the biome is decided per quart (4 blocks): only count samples clear of the ring's edge
                        if (WardensClearing.ring(line, x, z) > 6 && got.is(ModBiomes.WARDENS_CLEARING)) far++;
                        continue;
                    }
                    inRing++;
                    if (got.is(ModBiomes.WARDENS_CLEARING)) clearing++;
                    if (WardensClearing.keeps(raw)) {
                        kept++;
                        if (got.is(ModBiomes.WARDENS_CLEARING)) wrongKept++;
                    }
                }
            }
            h.assertTrue(minW >= WardensClearing.NARROWEST - 2 && maxW <= WardensClearing.WIDEST + 2,
                    "ring 80-130 wide on every ray: " + (int) minW + "-" + (int) maxW + " (seed " + seed + ")");
            h.assertTrue(far == 0, far + " samples far in or out are Wardens' Clearing (seed " + seed + ")");
            h.assertTrue(wrongKept == 0, wrongKept + " of " + kept + " river/sea/coast samples in the ring were turned (seed " + seed + ")");
            h.assertTrue(clearing >= (inRing - kept) * 0.9, "the ring is Wardens' Clearing: " + clearing + " of " + inRing + " (" + kept + " water/coast, seed " + seed + ")");
            com.mechanical.Mechanical.LOGGER.info("wardens_clearing_ring: seed {}: width {}-{}, {} of {} ring samples clearing, {} kept (water/coast)", seed,
                    (int) minW, (int) maxW, clearing, inRing, kept);
        }
        h.succeed();
    }

    /** Cairns every 150-250 blocks, 4-8 posts, one barrow, all inside the ring. */
    private static void spots(GameTestHelper h) {
        for (long seed : SEEDS) {
            RoadNetwork net = RoadNetwork.forSeed(h.getLevel().getServer(), seed);
            WardLine line = WardLine.of(net);
            List<WardensClearing.Spot> cairns = WardensClearing.cairns(line), posts = WardensClearing.posts(line);
            h.assertTrue(cairns.size() >= line.length() / 250 - 1, "cairns round the ring: " + cairns.size());
            for (int i = 1; i < cairns.size(); i++) {
                double gap = cairns.get(i).s() - cairns.get(i - 1).s();
                h.assertTrue(gap >= 150 && gap <= 250, "cairn spacing " + gap);
            }
            h.assertTrue(posts.size() >= 4 && posts.size() <= 8, "4-8 posts: " + posts.size());
            for (var s : cairns) h.assertTrue(WardensClearing.inRing(line, s.x(), s.z()), "cairn in the ring");
            for (var s : posts) h.assertTrue(WardensClearing.inRing(line, s.x(), s.z()), "post in the ring");
            WardensClearingFeature.Barrow b = WardensClearingFeature.barrow(net, line);
            h.assertTrue(b != null && WardensClearing.inRing(line, b.x(), b.z()), "the barrow stands in the ring (seed " + seed + ")");
            h.assertTrue(WardensClearingFeature.barrow(net, line) == b, "one barrow a world");
        }
        h.succeed();
    }

    /** A sapling in the clearing never grows (random ticks, bone meal, which is kept); the same sapling outside does. */
    private static void saplings(GameTestHelper h) {
        var level = h.getLevel();
        Holder<Biome> clearing = level.registryAccess().lookupOrThrow(Registries.BIOME).getOrThrow(ModBiomes.WARDENS_CLEARING);
        h.assertFalse(clearing.value().getGenerationSettings().features().stream().flatMap(set -> set.stream())
                .anyMatch(f -> f.unwrapKey().orElseThrow().identifier().getPath().equals("moonwood_wild")), "no wild Moonwood in the clearing");
        BlockPos in = h.absolutePos(new BlockPos(3, 1, 3)), out = h.absolutePos(new BlockPos(13, 1, 13));
        Holder<Biome> was = level.getBiome(in);
        FillBiomeCommand.fill(level, in.offset(-3, -2, -3), in.offset(3, 12, 3), clearing);
        h.assertTrue(level.getBiome(in).is(ModBiomes.WARDENS_CLEARING), "the corner is Wardens' Clearing now");
        h.assertTrue(!level.getBiome(out).is(ModBiomes.WARDENS_CLEARING), "the other corner is not");
        try {
            for (Block sap : new Block[] {Blocks.OAK_SAPLING, Trees.WOODS.get("beech").sapling().get()}) {
                for (BlockPos p : new BlockPos[] {in, out}) {
                    for (int y = 0; y < 10; y++) for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) level.setBlock(p.offset(dx, y, dz), Blocks.AIR.defaultBlockState(), 3);
                    level.setBlock(p.below(), Blocks.DIRT.defaultBlockState(), 3);
                    level.setBlock(p, sap.defaultBlockState(), 3);
                }
                BlockState s = level.getBlockState(in);
                for (int i = 0; i < 400; i++) level.getBlockState(in).randomTick(level, in, level.getRandom());
                h.assertTrue(level.getBlockState(in).is(BlockTags.SAPLINGS), "random ticks do not grow a " + sap + " in the clearing");
                ItemStack meal = new ItemStack(Items.BONE_MEAL, 64);
                for (int i = 0; i < 30; i++) BoneMealItem.applyBonemeal(meal, level, in, null);
                h.assertTrue(level.getBlockState(in).is(BlockTags.SAPLINGS) && level.getBlockState(in).getValue(SaplingBlock.STAGE) <= 1, "bone meal does not grow it");
                h.assertTrue(meal.getCount() == 64, "the bone meal is kept: " + meal.getCount());
                for (int i = 0; i < 40 && level.getBlockState(out).is(BlockTags.SAPLINGS); i++) BoneMealItem.applyBonemeal(meal, level, out, null);
                h.assertTrue(level.getBlockState(out).is(BlockTags.LOGS), "outside the clearing the " + sap + " grows: " + level.getBlockState(out));
                h.assertTrue(s.is(sap), "placed");
            }
        } finally {
            FillBiomeCommand.fill(level, in.offset(-3, -2, -3), in.offset(3, 12, 3), was);
            for (BlockPos p : new BlockPos[] {in, out})
                for (int y = 0; y < 14; y++) for (int dx = -4; dx <= 4; dx++) for (int dz = -4; dz <= 4; dz++) level.setBlock(p.offset(dx, y, dz), Blocks.AIR.defaultBlockState(), 3);
        }
        h.succeed();
    }

    /** Walking out along a ray: leave the wood once, enter the clearing once, leave it once; walking along its edge never flickers. */
    private static void titles(GameTestHelper h) {
        WardLine line = WardLine.of(RoadNetwork.forSeed(h.getLevel().getServer(), 12345));
        int m = PlaceTitles.MARGIN;
        for (int i = 0; i < 16; i++) {
            double a = i * Math.PI / 8 + 0.1, c = Math.cos(a), s = Math.sin(a), r0 = line.radiusAt(c, s);
            boolean wood = true, ring = false;
            int woodChanges = 0, ringChanges = 0;
            for (double r = r0 - 60; r < r0 + 220; r += 1) {
                boolean w = PlaceTitles.inside(wood, line.distance(r * c, r * s), m), g = PlaceTitles.inside(ring, WardensClearing.ring(line, r * c, r * s), m);
                if (w != wood) woodChanges++;
                if (g != ring) ringChanges++;
                wood = w;
                ring = g;
            }
            h.assertTrue(woodChanges == 1 && ringChanges == 2 && !ring, "ray " + i + ": wood " + woodChanges + ", clearing " + ringChanges);
            // along the outer edge, wandering 8 blocks either side of where this ray leaves the ring
            double edge = r0;
            for (double r = r0; r < r0 + 220; r += 1) if (WardensClearing.inRing(line, r * c, r * s)) edge = r;
            boolean st = false;
            for (int k = 0; k < 200; k++) {
                double rr = edge + 8 * Math.sin(k * 0.37);
                st = PlaceTitles.inside(st, WardensClearing.ring(line, rr * c, rr * s), m);
            }
            h.assertTrue(!st, "no flicker along the outer edge");
        }
        h.succeed();
    }

    private WardensTest() {}
}
