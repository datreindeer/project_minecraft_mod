package com.mechanical.capital;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.capital.CapitalBlocks.AshlarBlock;
import com.mechanical.capital.CapitalBlocks.ArrowLoopBlock;
import com.mechanical.capital.CapitalBlocks.LoopPart;
import com.mechanical.capital.CapitalBlocks.MerlonBlock;
import com.mechanical.worldgen.ModBiomes;
import com.mechanical.worldgen.region.RegionCheck;
import com.mechanical.worldgen.region.RegionEngine;
import com.mechanical.worldgen.region.RouterValues;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * capital_blocks: the wall's connected textures follow their neighbours and positions. Ashlar placed in its default
 * state takes its place in the pattern from its position; three merlons in a row join (ends free, middle joined both
 * ways) and wear the cap only on top; three stacked arrow loops become bottom, middle and top, and lose the join when the
 * top one is broken. And the plan (CapitalPlan) reads whole and lays the wall's towers and gates where the drawing has them,
 * and the region engine lays the land round the world's Capital to it and gives it its biome.
 */
@EventBusSubscriber(modid = MODID)
public final class CapitalTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> BLOCKS = ResourceKey.create(Registries.TEST_FUNCTION,
            Identifier.fromNamespaceAndPath(MODID, "capital_blocks"));

    static {
        TEST_FUNCTIONS.register("capital_blocks", () -> CapitalTest::blocks);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "capital"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(BLOCKS.identifier(), new FunctionGameTestInstance(BLOCKS, TestArea.of(env, 20, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    private static void blocks(GameTestHelper h) {
        // ashlar: /setblock-style placement in the default state is corrected to the pattern place of its position
        BlockPos a = new BlockPos(3, 2, 3);
        h.setBlock(a, CapitalBlocks.ASHLAR.get().defaultBlockState());
        BlockState s = h.getBlockState(a);
        BlockPos abs = h.absolutePos(a);
        check(h, s.getValue(AshlarBlock.PX) == Math.floorMod(abs.getX(), 8) && s.getValue(AshlarBlock.PY) == Math.floorMod(abs.getY(), 8)
                && s.getValue(AshlarBlock.PZ) == Math.floorMod(abs.getZ(), 8), "ashlar should take its place from its position, is " + s);

        // three merlons facing south along x, a fourth on the middle one
        BlockState m = CapitalBlocks.MERLON.get().defaultBlockState().setValue(MerlonBlock.FACING, Direction.SOUTH);
        for (int x = 5; x <= 7; x++) h.setBlock(new BlockPos(x, 2, 8), m);
        h.setBlock(new BlockPos(6, 3, 8), m);
        BlockState west = h.getBlockState(new BlockPos(5, 2, 8)), mid = h.getBlockState(new BlockPos(6, 2, 8)), east = h.getBlockState(new BlockPos(7, 2, 8));
        // facing south, the clockwise side is west; the neighbours' updates joined them (no pass of our own)
        check(h, mid.getValue(MerlonBlock.POS) && mid.getValue(MerlonBlock.NEG), "the middle merlon should join both ways: " + mid);
        check(h, !west.getValue(MerlonBlock.POS) && west.getValue(MerlonBlock.NEG), "the west merlon's west end should be free: " + west);
        check(h, east.getValue(MerlonBlock.POS) && !east.getValue(MerlonBlock.NEG), "the east merlon's east end should be free: " + east);
        check(h, !mid.getValue(MerlonBlock.TOP) && west.getValue(MerlonBlock.TOP), "only uncovered merlons wear the cap");

        // arrow loops stacked three high
        BlockState l = CapitalBlocks.ARROW_LOOP.get().defaultBlockState().setValue(ArrowLoopBlock.FACING, Direction.EAST);
        for (int y = 2; y <= 4; y++) h.setBlock(new BlockPos(10, y, 3), l);
        check(h, h.getBlockState(new BlockPos(10, 2, 3)).getValue(ArrowLoopBlock.PART) == LoopPart.BOTTOM
                && h.getBlockState(new BlockPos(10, 3, 3)).getValue(ArrowLoopBlock.PART) == LoopPart.MIDDLE
                && h.getBlockState(new BlockPos(10, 4, 3)).getValue(ArrowLoopBlock.PART) == LoopPart.TOP, "stacked loops should be bottom, middle, top");
        h.destroyBlock(new BlockPos(10, 4, 3));
        check(h, h.getBlockState(new BlockPos(10, 3, 3)).getValue(ArrowLoopBlock.PART) == LoopPart.TOP,
                "with the top loop broken the middle one should become the top");

        // a portcullis three wide and three high wound up over y 2..4 comes down course by course and goes back up
        BlockState grille = CapitalBlocks.PORTCULLIS.get().defaultBlockState().setValue(CapitalBlocks.PortcullisBlock.AXIS, Direction.Axis.X);
        for (int x = 3; x <= 5; x++)
            for (int y = 5; y <= 7; y++) h.setBlock(new BlockPos(x, y, 14), grille.setValue(CapitalBlocks.PortcullisBlock.BOTTOM, y == 5));
        h.setBlock(new BlockPos(4, 9, 14), CapitalBlocks.GATE_WINCH.get().defaultBlockState());
        GateWinchBlockEntity winch = (GateWinchBlockEntity) h.getLevel().getBlockEntity(h.absolutePos(new BlockPos(4, 9, 14)));
        winch.configure(h.absolutePos(new BlockPos(3, 2, 14)), Direction.EAST, 3, 3, 3);
        for (int k = 0; k < 3; k++) check(h, winch.step(true), "the portcullis should come down unhindered");
        check(h, !winch.step(true), "a shut portcullis goes no lower");
        check(h, h.getBlockState(new BlockPos(5, 2, 14)).getValue(CapitalBlocks.PortcullisBlock.BOTTOM)
                && !h.getBlockState(new BlockPos(5, 4, 14)).getValue(CapitalBlocks.PortcullisBlock.BOTTOM)
                && h.getBlockState(new BlockPos(4, 5, 14)).isAir(), "shut, the grille should stand on y 2..4 with spikes at the foot");
        for (int k = 0; k < 3; k++) winch.step(false);
        check(h, h.getBlockState(new BlockPos(3, 2, 14)).isAir() && h.getBlockState(new BlockPos(3, 5, 14)).getValue(CapitalBlocks.PortcullisBlock.BOTTOM),
                "wound up, the grille should be back over y 5..7");

        // the plan: read whole, the wall's towers go once round in order, and a gate stands at each of the drawing's gates
        CapitalPlan plan = CapitalPlan.PLAN;
        check(h, plan.level(-232, -450) == 46 && "castle".equals(plan.districtName(-232, -450)), "the inner bailey should be the castle at +46");
        check(h, "water".equals(plan.kindName(330, 250)) && plan.level(900, 900) == -1, "the harbour basin should be water, far out outside");
        check(h, "main_street".equals(plan.kindName(-190, -135)) && "main_street".equals(plan.kindName(0, 440)) && "street".equals(plan.kindName(-200, 358)),
                "the parade and gate A's road should be main streets, the lane by the market an ordinary street");
        BlockState pv = CapitalGround.paving(CapitalBlocks.Paving.FAN, -13, 21, 9, 0, 0.8, new BlockPos.MutableBlockPos());
        check(h, pv.getBlock() instanceof CapitalBlocks.PavingBlock && pv.getValue(CapitalBlocks.PavingBlock.PX) == 3 && pv.getValue(CapitalBlocks.PavingBlock.PZ) == 5,
                "street paving should take its place in the 8 x 8 picture from its position, is " + pv);
        // every crossing of a terrace edge by paving has its way up, but at bridge heads (built with the bridges) and on the
        // castle's inner bailey edge (its curtain wall); each way meets the paving at both ends at the plan's levels and climbs
        // at most a half block a row on a ramp, a block a row on a stair
        CapitalWays wu = CapitalWays.WAYS;
        for (CapitalWays.Crossing x : wu.crossings)
            check(h, x.way() >= 0 || x.why().startsWith("a bridge head") || x.why().startsWith("the castle's inner bailey"),
                    "the crossing at " + x.x() + ", " + x.z() + " (" + x.low() + " to " + x.high() + ") has no way up: " + x.why());
        check(h, wu.ways.size() >= 15 && wu.ways.stream().anyMatch(w -> w.kind() == CapitalWays.Kind.SQUARE && w.x() == -190),
                "there should be ways up everywhere, the castle's long stair among them: " + wu.ways.size());
        for (CapitalWays.Way w : wu.ways) {
            double[] lo = w.point(w.qa() - 1, 0), hi = w.point(w.qb() + 1, 0);
            check(h, plan.level((int) Math.round(lo[0]), (int) Math.round(lo[1])) == w.low() && plan.level((int) Math.round(hi[0]), (int) Math.round(hi[1])) == w.high(),
                    "the way at " + w.x() + ", " + w.z() + " should start at level " + w.low() + " and end at " + w.high());
            int last = 2 * w.low();
            for (int q = w.qa(); q <= w.qb() + 1; q++) {
                double[] pt = w.point(q, 0);
                CapitalWays.Col col = wu.at((int) Math.round(pt[0]), (int) Math.round(pt[1]));
                int y2 = col == null || col.type() == CapitalWays.WALL ? 2 * w.high() : col.y2();
                check(h, y2 >= last && y2 - last <= (w.kind() == CapitalWays.Kind.RAMP ? 1 : 2), "the way at " + w.x() + ", " + w.z() + " jumps at row " + q);
                last = y2;
            }
            double[] top = w.point(w.qb(), 0);
            CapitalWays.Col end = wu.at((int) Math.round(top[0]), (int) Math.round(top[1]));
            check(h, end != null && end.y2() == 2 * w.high(), "the way at " + w.x() + ", " + w.z() + " should meet the street above flush, its top row is " + end);
        }
        // bridges (CapitalBridges): every block of the plan's bridges is under a built bridge; each deck meets the paving past
        // both ends at its level, climbs at most a half block a row, keeps air over the water under every arch, and its piers
        // stand in the river
        CapitalBridges br = CapitalBridges.BRIDGES;
        check(h, br.failed.isEmpty() && br.bridges.size() >= 4, "every bridge region should get its bridge: " + br.bridges.size() + " built, " + br.failed);
        for (int x = plan.x0; x < plan.x0 + plan.width; x++)
            for (int z = plan.z0; z < plan.z0 + plan.height; z++) {
                if (!"bridge".equals(plan.kindName(x, z))) continue;
                final int fx = x, fz = z;
                check(h, br.bridges.stream().anyMatch(b -> {
                    int q = (fx - b.x()) * b.ax() + (fz - b.z()) * b.az(), c = (fx - b.x()) * b.px() + (fz - b.z()) * b.pz();
                    return q >= b.qa() && q <= b.qb() && c >= b.ca() && c <= b.cb();
                }), "the plan's bridge at " + x + ", " + z + " should be under a built bridge");
            }
        for (CapitalBridges.Bridge b : br.bridges) {
            String at = "the bridge at " + b.x() + ", " + b.z();
            com.mechanical.Mechanical.LOGGER.info("capital bridge at {}, {}: rows {}..{} x {}..{}, ends {} and {}, {}, clear {}..{}, arches {}", b.x(), b.z(), b.qa(), b.qb(),
                    b.ca(), b.cb(), b.lowA(), b.lowB(), b.paving(), b.w0(), b.w1(), b.arches());
            int cm = (b.ca() + b.cb()) / 2;
            for (int e = 0; e < 2; e++) {
                int q = e == 0 ? b.qa() - 1 : b.qb() + 1;
                int[] p = b.point(q, cm);
                String k = plan.kindName(p[0], p[1]);
                check(h, ("street".equals(k) || "main_street".equals(k) || "quay".equals(k)) && 2 * plan.level(p[0], p[1]) == b.y2(e == 0 ? b.qa() : b.qb()),
                        at + " should meet the " + k + " past its end " + e + " at level " + plan.level(p[0], p[1]) + ", its deck is at " + b.y2(e == 0 ? b.qa() : b.qb()) / 2.0);
            }
            for (int q = b.qa(); q < b.qb(); q++) check(h, Math.abs(b.y2(q + 1) - b.y2(q)) <= 1, at + " should climb at most a half block a row, jumps at row " + q);
            check(h, b.arches().size() >= 2 && b.arches().size() <= 4, at + " should stand on 2 to 4 arches, has " + b.arches().size());
            for (CapitalBridges.Arch ar : b.arches()) {
                check(h, ar.span() == b.arches().getFirst().span() && ar.head() >= 0, at + " should have equal arches with air over the water: " + ar);
                for (int q = ar.q0(); q < ar.q0() + ar.span(); q++) check(h, (b.y2(q) >> 1) >= ar.head() + 2, at + "'s deck cuts into its arch at row " + q);
            }
            for (int i = 0; i + 1 < b.arches().size(); i++)
                for (int q = b.arches().get(i).q0() + b.arches().get(i).span(); q < b.arches().get(i + 1).q0(); q++)
                    for (int c = b.ca(); c <= b.cb(); c++) {
                        int[] p = b.point(q, c);
                        String k = plan.kindName(p[0], p[1]);
                        check(h, "water".equals(k) || "bridge".equals(k), at + "'s pier at row " + q + " should stand in the river, not on " + k);
                    }
        }
        for (CapitalWays.Crossing x : wu.crossings)
            if (x.way() < 0) com.mechanical.Mechanical.LOGGER.info("capital crossing without a way at {}, {} ({} to {}): {}", x.x(), x.z(), x.low(), x.high(), x.why());
        // relief and banks (CapitalRelief): nothing moves off open land (paving, plots but the castle towers' feet, ways and
        // water keep their levels), and across open land of one level no step is more than one block, nor is any plant ground
        // off open ground or green
        CapitalRelief rel = CapitalRelief.RELIEF_MAP;
        int banked = 0;
        for (int x = plan.x0; x < plan.x0 + plan.width - 1; x++)
            for (int z = plan.z0; z < plan.z0 + plan.height - 1; z++) {
                int o = rel.lift(x, z);
                if (!rel.open(x, z) || wu.at(x, z) != null) {
                    check(h, o == 0 && !rel.wild(x, z), "the land at " + x + ", " + z + " (" + plan.kindName(x, z) + ") should keep its plan level and bear no plants, is moved " + o);
                    continue;
                }
                if (rel.onBank(x, z)) banked++;
                for (int[] d : new int[][] {{1, 0}, {0, 1}})
                    if (rel.open(x + d[0], z + d[1]) && plan.level(x + d[0], z + d[1]) == plan.level(x, z))
                        check(h, Math.abs(o - rel.lift(x + d[0], z + d[1])) <= 1, "the bank or relief at " + x + ", " + z + " steps more than a block");
            }
        check(h, banked > 10000, "open terraces should meet in banks, only " + banked + " blocks are banked");
        // plots: every district has a fill and a different border block; a plot is one district, and its border ring is the
        // plot blocks beside ground off it, so a border block always touches that ground (or the plan's edge) and a fill never does
        for (int d = 1; d < plan.districts.size(); d++) {
            BlockState[] b = CapitalGround.PLOT[d];
            check(h, b != null && b.length == 2 && b[0] != b[1], "district " + plan.districts.get(d) + " should have a fill and a border block");
        }
        int plots = 0;
        for (int x = plan.x0; x < plan.x0 + plan.width; x++)
            for (int z = plan.z0; z < plan.z0 + plan.height; z++) {
                int pd = plan.plotDistrict(x, z);
                check(h, (pd >= 0) == "building".equals(plan.kindName(x, z)), "the plot at " + x + ", " + z + " should match the plan's building ground");
                if (pd < 0) continue;
                plots++;
                boolean touches = false;
                for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                    int q = plan.plotDistrict(x + d[0], z + d[1]);
                    touches |= q < 0;
                    check(h, q < 0 || q == pd, "the plot at " + x + ", " + z + " should be one district");
                }
                check(h, touches == plan.plotBorder(x, z), "the plot's border at " + x + ", " + z + " should be the blocks beside ground off it");
            }
        check(h, plots > 100000, "the plan should have its plots, only " + plots + " blocks");
        // houses: on their district's plot inside its border, never on each other (an alley between), enough of them
        var houses = CapitalHouses.HOUSES.houses;
        check(h, houses.size() >= 15, "the harbour should have its houses, only " + houses.size());
        java.util.Set<Long> taken = new java.util.HashSet<>();
        for (var hs : houses) {
            check(h, hs.len() >= 5 && hs.wid() >= 5 && hs.len() >= hs.wid(), "a house should be at least 5 x 5 with its ridge along its long side: " + hs);
            for (int x = hs.x0() - 1; x <= hs.x1() + 1; x++)
                for (int z = hs.z0() - 1; z <= hs.z1() + 1; z++) {
                    boolean foot = x >= hs.x0() && x <= hs.x1() && z >= hs.z0() && z <= hs.z1();
                    if (foot) check(h, CapitalHouses.styled(x, z) && !plan.plotBorder(x, z), "house " + hs + " should stand inside its plot's border at " + x + ", " + z);
                    check(h, !foot || !taken.contains((long) x << 32 ^ (z & 0xffffffffL)), "two houses at " + x + ", " + z);
                }
            for (int x = hs.x0() - 1; x <= hs.x1() + 1; x++)
                for (int z = hs.z0() - 1; z <= hs.z1() + 1; z++) taken.add((long) x << 32 ^ (z & 0xffffffffL)); // footprint and its alley
        }
        check(h, Math.abs(plan.radiusAt(Math.PI / 2) - 561) < 3, "the wall should cross due south near 561, is " + plan.radiusAt(Math.PI / 2));
        CapitalRing.Layout lay = CapitalRing.layout(CapitalRing.FULL_RADIUS);
        double turn = 0;
        for (int i = 0; i < lay.towers().size(); i++) {
            var p = lay.towers().get(i);
            var q = lay.towers().get((i + 1) % lay.towers().size());
            double d = Math.atan2(q.cz(), q.cx()) - Math.atan2(p.cz(), p.cx());
            d = Math.atan2(Math.sin(d), Math.cos(d));
            check(h, d > 0, "tower " + i + " should come after the one before it round the ring");
            turn += d;
        }
        check(h, Math.abs(turn - 2 * Math.PI) < 1e-6, "the towers should go once round");
        var ways = CapitalRing.gateWays(CapitalRing.FULL_RADIUS);
        check(h, ways.size() == 4, "four land gates, not " + ways.size());
        for (CapitalPlan.Gate g : plan.gates)
            check(h, ways.stream().anyMatch(w -> Math.hypot(w[0] - g.x(), w[1] - g.z()) < 40), "a gate should stand at the drawing's gate " + g.name());

        // the land round this world's Capital (region engine): the plan's level inside, level with each land gate's floor
        // just outside it, and the Capital's own biome climate
        RegionEngine e = RegionEngine.of(RegionCheck.engineSeed(h.getLevel().getSeed()));
        RegionEngine.Capital c = e.capital();
        float castle = e.get(RegionEngine.Field.HEIGHT, c.x() - 232, c.z() - 450);
        check(h, Math.abs(castle - (c.ground() + 47)) < 0.01, "the castle's land should be laid to ground + 47 = " + (c.ground() + 47) + ", is " + castle);
        var insides = CapitalRing.gateInsides(CapitalRing.FULL_RADIUS);
        for (int i = 0; i < ways.size(); i++) {
            int lv = plan.level(insides.get(i)[0], insides.get(i)[1]);
            if (lv < 0) continue;
            float out = e.get(RegionEngine.Field.HEIGHT, c.x() + ways.get(i)[0], c.z() + ways.get(i)[1]);
            check(h, Math.abs(out - (c.ground() + 1 + lv)) < 0.5, "outside gate " + i + " the land should lie at the city's " + (c.ground() + 1 + lv) + ", is " + out);
        }
        check(h, RouterValues.get(e, RouterValues.Kind.TEMPERATURE, c.x(), c.z()) == ModBiomes.CAPITAL_T
                && RouterValues.get(e, RouterValues.Kind.TEMPERATURE, c.x() + 2000, c.z()) < 3, "only the Capital should have its biome's climate");
        h.succeed();
    }

    private CapitalTest() {}
}
