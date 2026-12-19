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

    private static final ResourceKey<Consumer<GameTestHelper>> GUARD_KINDS = ResourceKey.create(Registries.TEST_FUNCTION,
            Identifier.fromNamespaceAndPath(MODID, "capital_guard_kinds"));

    private static final ResourceKey<Consumer<GameTestHelper>> COURT_KINDS = ResourceKey.create(Registries.TEST_FUNCTION,
            Identifier.fromNamespaceAndPath(MODID, "capital_court_kinds"));

    static {
        TEST_FUNCTIONS.register("capital_court_kinds", () -> CapitalTest::courtKinds);
        TEST_FUNCTIONS.register("capital_blocks", () -> CapitalTest::blocks);
        TEST_FUNCTIONS.register("capital_guard_kinds", () -> CapitalTest::guardKinds);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "capital"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(BLOCKS.identifier(), new FunctionGameTestInstance(BLOCKS, TestArea.of(env, 20, true)));
        event.registerTest(COURT_KINDS.identifier(), new FunctionGameTestInstance(COURT_KINDS, TestArea.of(env, 200, true)));
        event.registerTest(GUARD_KINDS.identifier(), new FunctionGameTestInstance(GUARD_KINDS, TestArea.of(env, 200, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException(what);
    }

    /**
     * Every guard kind spawns as itself and takes no harm; a solo patrol walks off towards its second waypoint and a squad's
     * followers keep to their leader.
     */
    /**
     * The East Craft Market: pieces inside their boxes, on its own ground; every lane mouth, every cell under the market roof and every shop floor reached
     * on foot; every piece of furniture as set and held, every castle_eastmarket_* used; light 7 or more under the roof and on every shop floor; its people
     * at their posts, each once; level ground with no ramp; no house on it.
     */
    private static void eastMarket(GameTestHelper h) {
        Direction[] face = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        int[] box = new int[4];
        java.util.Map<BlockPos, BlockState> em = new java.util.HashMap<>();
        java.util.List<String> parts = new java.util.ArrayList<>(), lost = new java.util.ArrayList<>();
        CapitalSink sink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) lost.add(parts.getLast() + " " + x + " " + y + " " + z);
                em.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalEastMarket.parts()) {
            parts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(sink, BlockPos.ZERO, 0), 64));
        }
        int g = 64 + CapitalEastMarket.LEVEL;
        java.util.List<CapitalCraftsShape.Spot> spots = CapitalEastMarket.spots();
        com.mechanical.Mechanical.LOGGER.info("The East Craft Market: {} parts, {} blocks, {} pieces of furniture, {} people", parts.size(), em.size(), spots.size(), CapitalEastMarket.POSTS.size());
        check(h, parts.subList(0, parts.size() - 1).equals(CapitalEastMarket.pieces().stream().map(CapitalCraftsShape.Piece::name).toList()) && parts.contains("eastmarket roof frame")
                && parts.contains("eastmarket weighhouse") && parts.contains("eastmarket rope walk") && parts.getLast().equals("eastmarket people"), "the East Craft Market's parts: " + parts);
        check(h, lost.isEmpty(), "the East Craft Market's parts should build inside their boxes: " + lost.size() + ", first " + (lost.isEmpty() ? "" : lost.getFirst()));
        java.util.List<String> off = em.keySet().stream().filter(q -> !CapitalEastMarket.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, em.size() > 15_000 && off.isEmpty(), "the East Craft Market should be built on its own ground only: " + em.size() + ", off " + off.size() + " " + off.subList(0, Math.min(12, off.size())));
        java.util.function.Predicate<BlockPos> open = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() > g : at.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> stand = q -> !open.test(q.below()) && open.test(q) && open.test(q.above());
        java.util.Set<BlockPos> trod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> walk = new java.util.ArrayDeque<>();
        BlockPos start = new BlockPos(336, g + 1, -42);
        trod.add(start);
        walk.add(start);
        while (!walk.isEmpty()) {
            BlockPos q = walk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalEastMarket.plot(n.getX(), n.getZ()) && stand.test(n) && trod.add(n)) walk.add(n);
                }
        }
        // where each street comes in (the plot's cell nearest the mouth), every standable cell under the roof, every shop floor
        java.util.List<BlockPos> want = new java.util.ArrayList<>();
        for (int[] m : new int[][] {{282, -42}, {294, -84}, {336, -96}, {371, -83}, {377, -77}, {389, -42}, {377, -21}, {336, -8}, {296, -19}}) want.add(new BlockPos(m[0], g + 1, m[1]));
        java.util.List<BlockPos> roof = new java.util.ArrayList<>(), floors = new java.util.ArrayList<>();
        for (int x = CapitalEastMarketShape.RX0; x <= CapitalEastMarketShape.RX1; x++)
            for (int z = CapitalEastMarketShape.ROOF_N; z <= CapitalEastMarketShape.ROOF_S; z++) if (stand.test(new BlockPos(x, g + 1, z))) roof.add(new BlockPos(x, g + 1, z));
        Object[][] houses = {{CapitalEastMarketShape.ROPEMAKER, CapitalEastMarketShape.ROPE_AT}, {CapitalEastMarketShape.TURNER, CapitalEastMarketShape.TURNER_AT},
                {CapitalEastMarketShape.FURRIER, CapitalEastMarketShape.FURRIER_AT}, {CapitalEastMarketShape.WEIGHHOUSE, CapitalEastMarketShape.WEIGH_AT}};
        for (Object[] ha : houses) {
            CapitalCraftsShape.House hs = (CapitalCraftsShape.House) ha[0];
            for (int lx = 1; lx < hs.w() - 1; lx++)
                for (int lz = 1; lz < CapitalCraftsShape.D - 1; lz++) {
                    int[] p = CapitalEastMarketShape.at(hs, (int[]) ha[1], lx, lz);
                    BlockPos q = new BlockPos(p[0], g + 1, p[1]);
                    if (stand.test(q)) floors.add(q);
                }
        }
        want.addAll(roof);
        want.addAll(floors);
        java.util.List<String> cut = want.stream().filter(q -> !trod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, roof.size() > 500 && floors.size() > 150 && cut.isEmpty(), "every lane mouth, the market roof and every shop floor of the East Craft Market should be reached on foot: " + roof.size() + " roof cells, "
                + floors.size() + " floor cells, cut off " + cut.size() + " " + cut.subList(0, Math.min(8, cut.size())));
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> used = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> there = q -> em.get(q) == null ? q.getY() <= g : !em.get(q).isAir();
        for (CapitalCraftsShape.Spot sp : spots) {
            BlockPos q = new BlockPos(sp.x(), g + sp.y(), sp.z());
            BlockState want1 = CapitalFurniture.of(sp.what(), face[sp.facing()], sp.part());
            used.add(want1.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalCraftsShape.STANDS -> there.test(q.below());
                case CapitalCraftsShape.LEANS -> there.test(q.relative(face[sp.facing()].getOpposite()));
                case CapitalCraftsShape.HUNG -> there.test(q.above());
                default -> true;
            };
            if (!CapitalEastMarket.plot(sp.x(), sp.z()) || em.get(q) != want1 || !held) bad.add(sp.what() + " " + q.toShortString() + " " + em.get(q) + (held ? "" : " not held"));
        }
        check(h, spots.size() > 1000 && bad.isEmpty(), "the East Craft Market's furniture should stand as set, each piece held: " + spots.size() + ", wrong " + bad.size() + " " + bad.subList(0, Math.min(8, bad.size())));
        java.util.List<String> unused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_eastmarket_") && !used.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, unused.isEmpty(), "every piece of the East Craft Market's own furniture should be set somewhere: unused " + unused);
        check(h, em.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the East Craft Market's real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> light = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> glow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : em.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                light.put(e.getKey(), e.getValue().getLightEmission());
                glow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> shut = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() <= g : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!glow.isEmpty()) {
            BlockPos q = glow.poll();
            int v = light.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (shut.test(n) || light.getOrDefault(n, 0) >= v) continue;
                light.put(n, v);
                glow.add(n);
            }
        }
        java.util.List<BlockPos> lit = new java.util.ArrayList<>(roof);
        lit.addAll(floors);
        java.util.List<String> dark = lit.stream().filter(q -> light.getOrDefault(q, 0) < 7).map(q -> q.toShortString() + " " + light.getOrDefault(q, 0)).toList();
        check(h, dark.isEmpty(), "nothing dark under the East Craft Market's roof or in its shops (light 7 or more): " + lit.size() + " cells, dark " + dark.size() + " " + dark.subList(0, Math.min(8, dark.size())));
        java.util.Set<BlockPos> posts = new java.util.HashSet<>();
        java.util.List<String> pbad = new java.util.ArrayList<>();
        for (CapitalEastMarket.Post post : CapitalEastMarket.POSTS) {
            BlockPos q = new BlockPos(post.x(), g + post.y(), post.z());
            if (!posts.add(q) || !trod.contains(q) || light.getOrDefault(q, 0) < 4) pbad.add(post.who() + " " + q.toShortString() + " light " + light.getOrDefault(q, 0) + (trod.contains(q) ? "" : " not reached"));
        }
        check(h, pbad.isEmpty() && CapitalEastMarket.POSTS.size() >= 40, "the East Craft Market's people should each have a free, lit post: " + CapitalEastMarket.POSTS.size() + " " + pbad);
        java.util.List<String> ways = new java.util.ArrayList<>();
        for (int x = CapitalEastMarketGrounds.X0; x <= CapitalEastMarketGrounds.X1; x++)
            for (int z = CapitalEastMarketGrounds.Z0; z <= CapitalEastMarketGrounds.Z1; z++)
                if (CapitalEastMarket.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalEastMarket.LEVEL || CapitalWays.WAYS.at(x, z) != null)) ways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, ways.isEmpty(), "the East Craft Market's ground should be level and cross no ramp or stair: " + ways.size() + " " + ways.subList(0, Math.min(12, ways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalEastMarket.plot(q[0], q[1]) && !CapitalEastMarket.skirt(q[0], q[1]), "no house on the East Craft Market's ground or against it: " + house.x0() + " " + house.z0());
    }

    /**
     * The four inns: pieces inside their boxes, each on its own ground; every room of every inn (taproom, kitchen, store, cellar,
     * each guest room, the stables) reached on foot from the street; every piece of furniture as set and held, every castle_inn_*
     * used; light 7 or more on every floor; their people at their posts, each once; level ground with no ramp; no house on them.
     */
    private static void inns(GameTestHelper h) {
        Direction[] face = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        int[] box = new int[4];
        java.util.Map<BlockPos, BlockState> em = new java.util.HashMap<>();
        java.util.List<String> parts = new java.util.ArrayList<>(), lost = new java.util.ArrayList<>();
        CapitalSink sink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) lost.add(parts.getLast() + " " + x + " " + y + " " + z);
                em.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalInns.parts()) {
            parts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(sink, BlockPos.ZERO, 0), 64));
        }
        java.util.function.ToIntFunction<BlockPos> ground = q -> 64 + CapitalInns.level(q.getX(), q.getZ());
        java.util.List<CapitalCraftsShape.Spot> spots = CapitalInns.spots();
        com.mechanical.Mechanical.LOGGER.info("The inns: {} parts, {} blocks, {} pieces of furniture, {} people", parts.size(), em.size(), spots.size(), CapitalInns.POSTS.size());
        check(h, parts.subList(0, parts.size() - 1).equals(CapitalInns.pieces().stream().map(CapitalCraftsShape.Piece::name).toList()) && parts.contains("inns coach house")
                && parts.contains("inns coach stables") && parts.contains("inns pear garden") && parts.getLast().equals("inns people"), "the inns' parts: " + parts);
        check(h, lost.isEmpty(), "the inns' parts should build inside their boxes: " + lost.size() + ", first " + (lost.isEmpty() ? "" : lost.getFirst()));
        java.util.List<String> off = em.keySet().stream().filter(q -> !CapitalInns.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, em.size() > 25_000 && off.isEmpty(), "the inns should be built on their own ground only: " + em.size() + ", off " + off.size() + " " + off.subList(0, Math.min(12, off.size())));
        java.util.function.Predicate<BlockPos> open = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() > ground.applyAsInt(q) : at.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> stand = q -> !open.test(q.below()) && open.test(q) && open.test(q.above());
        java.util.Set<BlockPos> trod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> walk = new java.util.ArrayDeque<>();
        for (int i = 0; i < CapitalInnShape.INNS.size(); i++) { // from every cell along each plot's rim
            int[] b = CapitalInnGrounds.bounds(i);
            for (int x = b[0]; x <= b[2]; x++)
                for (int z = b[1]; z <= b[3]; z++) {
                    BlockPos q = new BlockPos(x, 64 + CapitalInnShape.INNS.get(i).level() + 1, z);
                    if (CapitalInns.plot(x, z) && CapitalInnGrounds.edge(x, z) == 1 && stand.test(q) && trod.add(q)) walk.add(q);
                }
        }
        while (!walk.isEmpty()) {
            BlockPos q = walk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalInns.plot(n.getX(), n.getZ()) && stand.test(n) && trod.add(n)) walk.add(n);
                }
        }
        java.util.List<BlockPos> floors = new java.util.ArrayList<>();
        java.util.Set<String> roomsSeen = new java.util.HashSet<>();
        for (CapitalInnShape.Room r : CapitalInnShape.rooms())
            for (int lx = Math.min(r.x0(), r.x1()); lx <= Math.max(r.x0(), r.x1()); lx++)
                for (int lz = Math.min(r.z0(), r.z1()); lz <= Math.max(r.z0(), r.z1()); lz++) {
                    int[] p = CapitalInnShape.at(r.inn(), lx, lz);
                    BlockPos q = new BlockPos(p[0], 64 + r.inn().level() + r.y() + 1, p[1]);
                    if (stand.test(q)) {
                        floors.add(q);
                        roomsSeen.add(r.inn().key() + " " + r.name());
                    }
                }
        java.util.List<String> cut = floors.stream().filter(q -> !trod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, roomsSeen.size() == CapitalInnShape.rooms().size() && cut.isEmpty(), "every room of every inn should have floor and be reached on foot from the street: " + roomsSeen.size() + " of " + CapitalInnShape.rooms().size()
                + " rooms, " + floors.size() + " floor cells, cut off " + cut.size() + " " + cut.subList(0, Math.min(8, cut.size())));
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> used = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> there = q -> em.get(q) == null ? q.getY() <= ground.applyAsInt(q) : !em.get(q).isAir();
        for (CapitalCraftsShape.Spot sp : spots) {
            BlockPos q = new BlockPos(sp.x(), 64 + CapitalInns.level(sp.x(), sp.z()) + sp.y(), sp.z());
            BlockState want1 = CapitalFurniture.of(sp.what(), face[sp.facing()], sp.part());
            used.add(want1.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalCraftsShape.STANDS -> there.test(q.below());
                case CapitalCraftsShape.LEANS -> there.test(q.relative(face[sp.facing()].getOpposite()));
                case CapitalCraftsShape.HUNG -> there.test(q.above());
                default -> true;
            };
            if (!CapitalInns.plot(sp.x(), sp.z()) || em.get(q) != want1 || !held) bad.add(sp.what() + " " + q.toShortString() + " " + em.get(q) + (held ? "" : " not held"));
        }
        check(h, spots.size() > 1000 && bad.isEmpty(), "the inns' furniture should stand as set, each piece held: " + spots.size() + ", wrong " + bad.size() + " " + bad.subList(0, Math.min(8, bad.size())));
        java.util.List<String> unused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_inn_") && !used.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, unused.isEmpty(), "every piece of the inns' own furniture should be set somewhere: unused " + unused);
        check(h, em.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the inns' real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> light = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> glow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : em.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                light.put(e.getKey(), e.getValue().getLightEmission());
                glow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> shut = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() <= ground.applyAsInt(q) : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!glow.isEmpty()) {
            BlockPos q = glow.poll();
            int v = light.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (shut.test(n) || light.getOrDefault(n, 0) >= v) continue;
                light.put(n, v);
                glow.add(n);
            }
        }
        java.util.List<String> dark = floors.stream().filter(q -> light.getOrDefault(q, 0) < 7).map(q -> q.toShortString() + " " + light.getOrDefault(q, 0)).toList();
        check(h, dark.isEmpty(), "nothing dark in the inns (light 7 or more on every floor): " + floors.size() + " cells, dark " + dark.size() + " " + dark.subList(0, Math.min(8, dark.size())));
        java.util.Set<BlockPos> posts = new java.util.HashSet<>();
        java.util.List<String> pbad = new java.util.ArrayList<>();
        for (CapitalInns.Post post : CapitalInns.POSTS) {
            BlockPos q = new BlockPos(post.x(), 64 + post.level() + post.y(), post.z());
            if (!posts.add(q) || !trod.contains(q) || light.getOrDefault(q, 0) < 4) pbad.add(post.who() + " " + q.toShortString() + " light " + light.getOrDefault(q, 0) + (trod.contains(q) ? "" : " not reached"));
        }
        check(h, pbad.isEmpty() && CapitalInns.POSTS.size() >= 40, "the inns' people should each have a free, lit post: " + CapitalInns.POSTS.size() + " " + pbad);
        java.util.List<String> ways = new java.util.ArrayList<>();
        for (int i = 0; i < CapitalInnShape.INNS.size(); i++) {
            int[] b = CapitalInnGrounds.bounds(i);
            int lv = CapitalInnShape.INNS.get(i).level();
            for (int x = b[0]; x <= b[2]; x++)
                for (int z = b[1]; z <= b[3]; z++)
                    if (CapitalInnGrounds.inn(x, z) == i && (CapitalPlan.PLAN.level(x, z) != lv || CapitalWays.WAYS.at(x, z) != null)) ways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        }
        check(h, ways.isEmpty(), "the inns' ground should be level and cross no ramp or stair: " + ways.size() + " " + ways.subList(0, Math.min(12, ways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalInns.plot(q[0], q[1]) && !CapitalInns.skirt(q[0], q[1]), "no house on an inn's ground or against it: " + house.x0() + " " + house.z0());
    }

    /**
     * The barracks: pieces inside their boxes, all on their own ground; every room (the gatehouse's, the dormitories, the mess and
     * kitchen, the armoury, the smith's corner, the store, the office, each stall) reached on foot from the main street; every piece
     * of furniture as set and held, every castle_barracks_* used; light 7 or more on every floor; the guard at their posts, each
     * once; level ground with no ramp; no house on them.
     */
    private static void barracks(GameTestHelper h) {
        Direction[] face = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        int[] box = new int[4];
        java.util.Map<BlockPos, BlockState> em = new java.util.HashMap<>();
        java.util.List<String> parts = new java.util.ArrayList<>(), lost = new java.util.ArrayList<>();
        CapitalSink sink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) lost.add(parts.getLast() + " " + x + " " + y + " " + z);
                em.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalBarracks.parts()) {
            parts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(sink, BlockPos.ZERO, 0), 64));
        }
        java.util.function.ToIntFunction<BlockPos> ground = q -> 64 + CapitalBarracks.LEVEL;
        java.util.List<CapitalCraftsShape.Spot> spots = CapitalBarracks.spots();
        com.mechanical.Mechanical.LOGGER.info("The barracks: {} parts, {} blocks, {} pieces of furniture, {} people", parts.size(), em.size(), spots.size(), CapitalBarracks.POSTS.size());
        check(h, parts.subList(0, parts.size() - 1).equals(CapitalBarracks.pieces().stream().map(CapitalCraftsShape.Piece::name).toList()) && parts.contains("barracks gatehouse")
                && parts.contains("barracks mess") && parts.contains("barracks yard") && parts.getLast().equals("barracks people"), "the barracks' parts: " + parts);
        check(h, lost.isEmpty(), "the barracks' parts should build inside their boxes: " + lost.size() + ", first " + (lost.isEmpty() ? "" : lost.getFirst()));
        java.util.List<String> off = em.keySet().stream().filter(q -> !CapitalBarracks.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, em.size() > 25_000 && off.isEmpty(), "the barracks should be built on their own ground only: " + em.size() + ", off " + off.size() + " " + off.subList(0, Math.min(12, off.size())));
        java.util.function.Predicate<BlockPos> open = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() > ground.applyAsInt(q) : at.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> stand = q -> !open.test(q.below()) && open.test(q) && open.test(q.above());
        java.util.Set<BlockPos> trod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> walk = new java.util.ArrayDeque<>();
        for (int z = CapitalBarracksShape.LZ0; z <= CapitalBarracksShape.LZ1; z++) { // from the lane's mouth on the main street
            BlockPos q = new BlockPos(CapitalBarracksShape.LANE_X0, 64 + CapitalBarracks.LEVEL + 1, z);
            if (stand.test(q) && trod.add(q)) walk.add(q);
        }
        while (!walk.isEmpty()) {
            BlockPos q = walk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalBarracks.plot(n.getX(), n.getZ()) && stand.test(n) && trod.add(n)) walk.add(n);
                }
        }
        java.util.List<BlockPos> floors = new java.util.ArrayList<>();
        java.util.Set<String> roomsSeen = new java.util.HashSet<>();
        for (CapitalBarracksShape.Room r : CapitalBarracksShape.rooms())
            for (int x = r.x0(); x <= r.x1(); x++)
                for (int z = r.z0(); z <= r.z1(); z++) {
                    BlockPos q = new BlockPos(x, 64 + CapitalBarracks.LEVEL + r.y() + 1, z);
                    if (stand.test(q)) {
                        floors.add(q);
                        roomsSeen.add(r.name());
                    }
                }
        java.util.List<String> cut = floors.stream().filter(q -> !trod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, roomsSeen.size() == CapitalBarracksShape.rooms().size() && cut.isEmpty(), "every room of the barracks should have floor and be reached on foot from the street: " + roomsSeen.size() + " of " + CapitalBarracksShape.rooms().size()
                + " rooms, " + floors.size() + " floor cells, cut off " + cut.size() + " " + cut.subList(0, Math.min(8, cut.size())));
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> used = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> there = q -> em.get(q) == null ? q.getY() <= ground.applyAsInt(q) : !em.get(q).isAir();
        for (CapitalCraftsShape.Spot sp : spots) {
            BlockPos q = new BlockPos(sp.x(), 64 + CapitalBarracks.LEVEL + sp.y(), sp.z());
            BlockState want1 = CapitalFurniture.of(sp.what(), face[sp.facing()], sp.part());
            used.add(want1.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalCraftsShape.STANDS -> there.test(q.below());
                case CapitalCraftsShape.LEANS -> there.test(q.relative(face[sp.facing()].getOpposite()));
                case CapitalCraftsShape.HUNG -> there.test(q.above());
                default -> true;
            };
            if (!CapitalBarracks.plot(sp.x(), sp.z()) || em.get(q) != want1 || !held) bad.add(sp.what() + " " + q.toShortString() + " " + em.get(q) + (held ? "" : " not held"));
        }
        check(h, spots.size() > 600 && bad.isEmpty(), "the barracks' furniture should stand as set, each piece held: " + spots.size() + ", wrong " + bad.size() + " " + bad.subList(0, Math.min(8, bad.size())));
        java.util.List<String> unused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_barracks_") && !used.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, unused.isEmpty(), "every piece of the barracks' own furniture should be set somewhere: unused " + unused);
        check(h, em.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the barracks' real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> light = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> glow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : em.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                light.put(e.getKey(), e.getValue().getLightEmission());
                glow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> shut = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() <= ground.applyAsInt(q) : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!glow.isEmpty()) {
            BlockPos q = glow.poll();
            int v = light.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (shut.test(n) || light.getOrDefault(n, 0) >= v) continue;
                light.put(n, v);
                glow.add(n);
            }
        }
        java.util.List<String> dark = floors.stream().filter(q -> light.getOrDefault(q, 0) < 7).map(q -> q.toShortString() + " " + light.getOrDefault(q, 0)).toList();
        check(h, dark.isEmpty(), "nothing dark in the barracks (light 7 or more on every floor): " + floors.size() + " cells, dark " + dark.size() + " " + dark.subList(0, Math.min(8, dark.size())));
        java.util.Set<BlockPos> posts = new java.util.HashSet<>();
        java.util.List<String> pbad = new java.util.ArrayList<>();
        for (CapitalBarracks.Post post : CapitalBarracks.POSTS) {
            BlockPos q = new BlockPos(post.x(), 64 + CapitalBarracks.LEVEL + post.y(), post.z());
            if (!posts.add(q) || !trod.contains(q) || light.getOrDefault(q, 0) < 4) pbad.add(post.who() + " " + q.toShortString() + " light " + light.getOrDefault(q, 0) + (trod.contains(q) ? "" : " not reached"));
        }
        check(h, pbad.isEmpty() && CapitalBarracks.POSTS.size() >= 40, "the barracks' people should each have a free, lit post: " + CapitalBarracks.POSTS.size() + " " + pbad);
        java.util.List<String> ways = new java.util.ArrayList<>();
        for (int x = CapitalBarracksShape.LANE_X0; x <= CapitalBarracksShape.X1; x++)
            for (int z = CapitalBarracksShape.Z0; z <= CapitalBarracksShape.Z1; z++)
                if (CapitalBarracks.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalBarracks.LEVEL || CapitalWays.WAYS.at(x, z) != null)) ways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, ways.isEmpty(), "the barracks' ground should be level and cross no ramp or stair: " + ways.size() + " " + ways.subList(0, Math.min(12, ways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalBarracks.plot(q[0], q[1]) && !CapitalBarracks.skirt(q[0], q[1]), "no house on the barracks' ground or against it: " + house.x0() + " " + house.z0());
    }

    /**
     * The gaol: pieces inside their boxes, all on its own ground; every room (the gatehouse's, the keep's halls and corridors,
     * every cell, the debtors' rooms, the dungeon) reached on foot from the street (a locked cell through its cell door);
     * every piece of furniture as set and held, every castle_prison_* used; light 7 or more on every floor; the people at
     * their posts, each once; level ground with no ramp; no house on it.
     */
    private static void prison(GameTestHelper h) {
        Direction[] face = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        int[] box = new int[4];
        java.util.Map<BlockPos, BlockState> em = new java.util.HashMap<>();
        java.util.List<String> parts = new java.util.ArrayList<>(), lost = new java.util.ArrayList<>();
        CapitalSink sink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) lost.add(parts.getLast() + " " + x + " " + y + " " + z);
                em.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalPrison.parts()) {
            parts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(sink, BlockPos.ZERO, 0), 64));
        }
        java.util.function.ToIntFunction<BlockPos> ground = q -> 64 + CapitalPrison.LEVEL;
        java.util.List<CapitalCraftsShape.Spot> spots = CapitalPrison.spots();
        com.mechanical.Mechanical.LOGGER.info("The gaol: {} parts, {} blocks, {} pieces of furniture, {} people", parts.size(), em.size(), spots.size(), CapitalPrison.POSTS.size());
        check(h, parts.subList(0, parts.size() - 1).equals(CapitalPrison.pieces().stream().map(CapitalCraftsShape.Piece::name).toList()) && parts.contains("prison gatehouse")
                && parts.contains("prison dungeon") && parts.contains("prison yard") && parts.getLast().equals("prison people"), "the gaol' parts: " + parts);
        check(h, lost.isEmpty(), "the gaol' parts should build inside their boxes: " + lost.size() + ", first " + (lost.isEmpty() ? "" : lost.getFirst()));
        java.util.List<String> off = em.keySet().stream().filter(q -> !CapitalPrison.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, em.size() > 15_000 && off.isEmpty(), "the gaol should be built on their own ground only: " + em.size() + ", off " + off.size() + " " + off.subList(0, Math.min(12, off.size())));
        net.minecraft.world.level.block.Block cellDoor = CapitalFurniture.of("cell_door", Direction.NORTH, 0).getBlock();
        java.util.function.Predicate<BlockPos> open = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() > ground.applyAsInt(q) : at.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || at.getBlock() == cellDoor || at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> stand = q -> !open.test(q.below()) && open.test(q) && open.test(q.above());
        java.util.Set<BlockPos> trod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> walk = new java.util.ArrayDeque<>();
        for (int x = CapitalPrisonShape.PX0 - 1; x <= CapitalPrisonShape.PX1 + 1; x++) { // from the street before the gate
            BlockPos q = new BlockPos(x, 64 + CapitalPrison.LEVEL + 1, CapitalPrisonShape.Z0);
            if (stand.test(q) && trod.add(q)) walk.add(q);
        }
        while (!walk.isEmpty()) {
            BlockPos q = walk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalPrison.plot(n.getX(), n.getZ()) && stand.test(n) && trod.add(n)) walk.add(n);
                }
        }
        java.util.List<BlockPos> floors = new java.util.ArrayList<>();
        java.util.Set<String> roomsSeen = new java.util.HashSet<>();
        for (CapitalPrisonShape.Room r : CapitalPrisonShape.rooms())
            for (int x = r.x0(); x <= r.x1(); x++)
                for (int z = r.z0(); z <= r.z1(); z++) {
                    BlockPos q = new BlockPos(x, 64 + CapitalPrison.LEVEL + r.y() + 1, z);
                    if (stand.test(q)) {
                        floors.add(q);
                        roomsSeen.add(r.name());
                    }
                }
        java.util.List<String> cut = floors.stream().filter(q -> !trod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, roomsSeen.size() == CapitalPrisonShape.rooms().size() && cut.isEmpty(), "every room of the gaol should have floor and be reached on foot from the street: " + roomsSeen.size() + " of " + CapitalPrisonShape.rooms().size()
                + " rooms, " + floors.size() + " floor cells, cut off " + cut.size() + " " + cut.subList(0, Math.min(8, cut.size())));
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> used = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> there = q -> em.get(q) == null ? q.getY() <= ground.applyAsInt(q) : !em.get(q).isAir();
        for (CapitalCraftsShape.Spot sp : spots) {
            BlockPos q = new BlockPos(sp.x(), 64 + CapitalPrison.LEVEL + sp.y(), sp.z());
            BlockState want1 = CapitalFurniture.of(sp.what(), face[sp.facing()], sp.part());
            used.add(want1.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalCraftsShape.STANDS -> there.test(q.below());
                case CapitalCraftsShape.LEANS -> there.test(q.relative(face[sp.facing()].getOpposite()));
                case CapitalCraftsShape.HUNG -> there.test(q.above());
                default -> true;
            };
            if (!CapitalPrison.plot(sp.x(), sp.z()) || em.get(q) != want1 || !held) bad.add(sp.what() + " " + q.toShortString() + " " + em.get(q) + (held ? "" : " not held"));
        }
        check(h, spots.size() > 500 && bad.isEmpty(), "the gaol' furniture should stand as set, each piece held: " + spots.size() + ", wrong " + bad.size() + " " + bad.subList(0, Math.min(8, bad.size())));
        java.util.List<String> unused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_prison_") && !used.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, unused.isEmpty(), "every piece of the gaol' own furniture should be set somewhere: unused " + unused);
        check(h, em.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the gaol' real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> light = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> glow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : em.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                light.put(e.getKey(), e.getValue().getLightEmission());
                glow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> shut = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() <= ground.applyAsInt(q) : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!glow.isEmpty()) {
            BlockPos q = glow.poll();
            int v = light.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (shut.test(n) || light.getOrDefault(n, 0) >= v) continue;
                light.put(n, v);
                glow.add(n);
            }
        }
        java.util.List<String> dark = floors.stream().filter(q -> light.getOrDefault(q, 0) < 7).map(q -> q.toShortString() + " " + light.getOrDefault(q, 0)).toList();
        check(h, dark.isEmpty(), "nothing dark in the gaol (light 7 or more on every floor): " + floors.size() + " cells, dark " + dark.size() + " " + dark.subList(0, Math.min(8, dark.size())));
        java.util.Set<BlockPos> posts = new java.util.HashSet<>();
        java.util.List<String> pbad = new java.util.ArrayList<>();
        for (CapitalPrison.Post post : CapitalPrison.POSTS) {
            BlockPos q = new BlockPos(post.x(), 64 + CapitalPrison.LEVEL + post.y(), post.z());
            if (!posts.add(q) || !trod.contains(q) || light.getOrDefault(q, 0) < 4) pbad.add(post.who() + " " + q.toShortString() + " light " + light.getOrDefault(q, 0) + (trod.contains(q) ? "" : " not reached"));
        }
        check(h, pbad.isEmpty() && CapitalPrison.POSTS.size() >= 35, "the gaol' people should each have a free, lit post: " + CapitalPrison.POSTS.size() + " " + pbad);
        java.util.List<String> ways = new java.util.ArrayList<>();
        for (int x = CapitalPrisonShape.X0; x <= CapitalPrisonShape.X1; x++)
            for (int z = CapitalPrisonShape.Z0; z <= CapitalPrisonShape.Z1; z++)
                if (CapitalPrison.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalPrison.LEVEL || CapitalWays.WAYS.at(x, z) != null)) ways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, ways.isEmpty(), "the gaol' ground should be level and cross no ramp or stair: " + ways.size() + " " + ways.subList(0, Math.min(12, ways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalPrison.plot(q[0], q[1]) && !CapitalPrison.skirt(q[0], q[1]), "no house on the gaol' ground or against it: " + house.x0() + " " + house.z0());
    }

    /**
     * The stables: pieces inside their boxes, all on its own ground; every room (the tower's, the stalls and loose boxes,
     * the aisle, the feed room, the grooms' quarters and the hayloft upstairs, the coach house, the tack room, the forge)
     * reached on foot from the street; every piece of furniture as set and held, every castle_stables_* used; light 7 or more
     * on every floor; the people at their posts, each once; level ground with no ramp; no house on it.
     */
    private static void stables(GameTestHelper h) {
        Direction[] face = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        int[] box = new int[4];
        java.util.Map<BlockPos, BlockState> em = new java.util.HashMap<>();
        java.util.List<String> parts = new java.util.ArrayList<>(), lost = new java.util.ArrayList<>();
        CapitalSink sink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) lost.add(parts.getLast() + " " + x + " " + y + " " + z);
                em.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalStables.parts()) {
            parts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(sink, BlockPos.ZERO, 0), 64));
        }
        java.util.function.ToIntFunction<BlockPos> ground = q -> 64 + CapitalStables.LEVEL;
        java.util.List<CapitalCraftsShape.Spot> spots = CapitalStables.spots();
        com.mechanical.Mechanical.LOGGER.info("The stables: {} parts, {} blocks, {} pieces of furniture, {} people", parts.size(), em.size(), spots.size(), CapitalStables.POSTS.size());
        check(h, parts.subList(0, parts.size() - 1).equals(CapitalStables.pieces().stream().map(CapitalCraftsShape.Piece::name).toList()) && parts.contains("stables gate tower")
                && parts.contains("stables north range") && parts.contains("stables paddock") && parts.getLast().equals("stables people"), "the stables' parts: " + parts);
        check(h, lost.isEmpty(), "the stables' parts should build inside their boxes: " + lost.size() + ", first " + (lost.isEmpty() ? "" : lost.getFirst()));
        java.util.List<String> off = em.keySet().stream().filter(q -> !CapitalStables.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, em.size() > 10_000 && off.isEmpty(), "the stables should be built on their own ground only: " + em.size() + ", off " + off.size() + " " + off.subList(0, Math.min(12, off.size())));
        net.minecraft.world.level.block.Block cellDoor = CapitalFurniture.of("cell_door", Direction.NORTH, 0).getBlock();
        java.util.function.Predicate<BlockPos> open = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() > ground.applyAsInt(q) : at.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || at.getBlock() == cellDoor || at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> stand = q -> !open.test(q.below()) && open.test(q) && open.test(q.above());
        java.util.Set<BlockPos> trod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> walk = new java.util.ArrayDeque<>();
        for (int z = CapitalStablesShape.PZ0; z <= CapitalStablesShape.PZ1; z++) { // from the street before the arch
            BlockPos q = new BlockPos(CapitalStablesShape.X1, 64 + CapitalStables.LEVEL + 1, z);
            if (stand.test(q) && trod.add(q)) walk.add(q);
        }
        while (!walk.isEmpty()) {
            BlockPos q = walk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalStables.plot(n.getX(), n.getZ()) && stand.test(n) && trod.add(n)) walk.add(n);
                }
        }
        java.util.List<BlockPos> floors = new java.util.ArrayList<>();
        java.util.Set<String> roomsSeen = new java.util.HashSet<>();
        for (CapitalStablesShape.Room r : CapitalStablesShape.rooms())
            for (int x = r.x0(); x <= r.x1(); x++)
                for (int z = r.z0(); z <= r.z1(); z++) {
                    BlockPos q = new BlockPos(x, 64 + CapitalStables.LEVEL + r.y() + 1, z);
                    if (stand.test(q)) {
                        floors.add(q);
                        roomsSeen.add(r.name());
                    }
                }
        java.util.List<String> cut = floors.stream().filter(q -> !trod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, roomsSeen.size() == CapitalStablesShape.rooms().size() && cut.isEmpty(), "every room of the stables should have floor and be reached on foot from the street: " + roomsSeen.size() + " of " + CapitalStablesShape.rooms().size()
                + " rooms, " + floors.size() + " floor cells, cut off " + cut.size() + " " + cut.subList(0, Math.min(8, cut.size())));
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> used = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> there = q -> em.get(q) == null ? q.getY() <= ground.applyAsInt(q) : !em.get(q).isAir();
        for (CapitalCraftsShape.Spot sp : spots) {
            BlockPos q = new BlockPos(sp.x(), 64 + CapitalStables.LEVEL + sp.y(), sp.z());
            BlockState want1 = CapitalFurniture.of(sp.what(), face[sp.facing()], sp.part());
            used.add(want1.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalCraftsShape.STANDS -> there.test(q.below());
                case CapitalCraftsShape.LEANS -> there.test(q.relative(face[sp.facing()].getOpposite()));
                case CapitalCraftsShape.HUNG -> there.test(q.above());
                default -> true;
            };
            if (!CapitalStables.plot(sp.x(), sp.z()) || em.get(q) != want1 || !held) bad.add(sp.what() + " " + q.toShortString() + " " + em.get(q) + (held ? "" : " not held"));
        }
        check(h, spots.size() > 400 && bad.isEmpty(), "the stables' furniture should stand as set, each piece held: " + spots.size() + ", wrong " + bad.size() + " " + bad.subList(0, Math.min(8, bad.size())));
        java.util.List<String> unused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_stables_") && !used.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, unused.isEmpty(), "every piece of the stables' own furniture should be set somewhere: unused " + unused);
        check(h, em.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the stables' real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> light = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> glow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : em.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                light.put(e.getKey(), e.getValue().getLightEmission());
                glow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> shut = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() <= ground.applyAsInt(q) : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!glow.isEmpty()) {
            BlockPos q = glow.poll();
            int v = light.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (shut.test(n) || light.getOrDefault(n, 0) >= v) continue;
                light.put(n, v);
                glow.add(n);
            }
        }
        java.util.List<String> dark = floors.stream().filter(q -> light.getOrDefault(q, 0) < 7).map(q -> q.toShortString() + " " + light.getOrDefault(q, 0)).toList();
        check(h, dark.isEmpty(), "nothing dark in the stables (light 7 or more on every floor): " + floors.size() + " cells, dark " + dark.size() + " " + dark.subList(0, Math.min(8, dark.size())));
        java.util.Set<BlockPos> posts = new java.util.HashSet<>();
        java.util.List<String> pbad = new java.util.ArrayList<>();
        for (CapitalStables.Post post : CapitalStables.POSTS) {
            BlockPos q = new BlockPos(post.x(), 64 + CapitalStables.LEVEL + post.y(), post.z());
            if (!posts.add(q) || !trod.contains(q) || light.getOrDefault(q, 0) < 4) pbad.add(post.who() + " " + q.toShortString() + " light " + light.getOrDefault(q, 0) + (trod.contains(q) ? "" : " not reached"));
        }
        check(h, pbad.isEmpty() && CapitalStables.POSTS.size() >= 25, "the stables' people should each have a free, lit post: " + CapitalStables.POSTS.size() + " " + pbad);
        java.util.List<String> ways = new java.util.ArrayList<>();
        for (int x = CapitalStablesShape.X0; x <= CapitalStablesShape.X1; x++)
            for (int z = CapitalStablesShape.Z0; z <= CapitalStablesShape.Z1; z++)
                if (CapitalStables.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalStables.LEVEL || CapitalWays.WAYS.at(x, z) != null)) ways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, ways.isEmpty(), "the stables' ground should be level and cross no ramp or stair: " + ways.size() + " " + ways.subList(0, Math.min(12, ways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalStables.plot(q[0], q[1]) && !CapitalStables.skirt(q[0], q[1]), "no house on the stables' ground or against it: " + house.x0() + " " + house.z0());
    }

    /**
     * The noble quarter: pieces inside their boxes, all on its own ground; every room of the four mansions (the stair hall,
     * salon, dining hall, library, bedchambers, music room or solar, kitchen, servants' rooms, orangery) reached on foot from
     * the square; every piece of furniture as set and held, every castle_nobles_* used; light 7 or more
     * on every floor; the people at their posts, each once; level ground with no ramp; no house on it.
     */
    private static void nobles(GameTestHelper h) {
        Direction[] face = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        int[] box = new int[4];
        java.util.Map<BlockPos, BlockState> em = new java.util.HashMap<>();
        java.util.List<String> parts = new java.util.ArrayList<>(), lost = new java.util.ArrayList<>();
        CapitalSink sink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) lost.add(parts.getLast() + " " + x + " " + y + " " + z);
                em.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalNobles.parts()) {
            parts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(sink, BlockPos.ZERO, 0), 64));
        }
        java.util.function.ToIntFunction<BlockPos> ground = q -> 64 + CapitalNobles.LEVEL;
        java.util.List<CapitalCraftsShape.Spot> spots = CapitalNobles.spots();
        com.mechanical.Mechanical.LOGGER.info("The noble quarter: {} parts, {} blocks, {} pieces of furniture, {} people", parts.size(), em.size(), spots.size(), CapitalNobles.POSTS.size());
        check(h, parts.subList(0, parts.size() - 1).equals(CapitalNobles.pieces().stream().map(CapitalCraftsShape.Piece::name).toList()) && parts.contains("nobles varne")
                && parts.contains("nobles sorel") && parts.contains("nobles square") && parts.getLast().equals("nobles people"), "the noble quarter's parts: " + parts);
        check(h, lost.isEmpty(), "the noble quarter's parts should build inside their boxes: " + lost.size() + ", first " + (lost.isEmpty() ? "" : lost.getFirst()));
        java.util.List<String> off = em.keySet().stream().filter(q -> !CapitalNobles.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, em.size() > 10_000 && off.isEmpty(), "the noble quarter should be built on their own ground only: " + em.size() + ", off " + off.size() + " " + off.subList(0, Math.min(12, off.size())));
        net.minecraft.world.level.block.Block cellDoor = CapitalFurniture.of("cell_door", Direction.NORTH, 0).getBlock();
        java.util.function.Predicate<BlockPos> open = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() > ground.applyAsInt(q) : at.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || at.getBlock() == cellDoor || at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> stand = q -> !open.test(q.below()) && open.test(q) && open.test(q.above());
        java.util.Set<BlockPos> trod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> walk = new java.util.ArrayDeque<>();
        for (int x = CapitalNoblesShape.SX0; x <= CapitalNoblesShape.SX1; x++) { // from the square
            BlockPos q = new BlockPos(x, 64 + CapitalNobles.LEVEL + 1, CapitalNoblesGrounds.FZ - 7);
            if (stand.test(q) && trod.add(q)) walk.add(q);
        }
        while (!walk.isEmpty()) {
            BlockPos q = walk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalNobles.plot(n.getX(), n.getZ()) && stand.test(n) && trod.add(n)) walk.add(n);
                }
        }
        java.util.List<BlockPos> floors = new java.util.ArrayList<>();
        java.util.Set<String> roomsSeen = new java.util.HashSet<>();
        for (CapitalNoblesShape.Room r : CapitalNoblesShape.rooms())
            for (int x = r.x0(); x <= r.x1(); x++)
                for (int z = r.z0(); z <= r.z1(); z++) {
                    BlockPos q = new BlockPos(x, 64 + CapitalNobles.LEVEL + r.y() + 1, z);
                    if (stand.test(q)) {
                        floors.add(q);
                        roomsSeen.add(r.name());
                    }
                }
        java.util.List<String> cut = floors.stream().filter(q -> !trod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, roomsSeen.size() == CapitalNoblesShape.rooms().size() && cut.isEmpty(), "every room of the noble quarter should have floor and be reached on foot from the street: " + roomsSeen.size() + " of " + CapitalNoblesShape.rooms().size()
                + " rooms, " + floors.size() + " floor cells, cut off " + cut.size() + " " + cut.subList(0, Math.min(8, cut.size())));
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> used = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> there = q -> em.get(q) == null ? q.getY() <= ground.applyAsInt(q) : !em.get(q).isAir();
        for (CapitalCraftsShape.Spot sp : spots) {
            BlockPos q = new BlockPos(sp.x(), 64 + CapitalNobles.LEVEL + sp.y(), sp.z());
            BlockState want1 = CapitalFurniture.of(sp.what(), face[sp.facing()], sp.part());
            used.add(want1.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalCraftsShape.STANDS -> there.test(q.below());
                case CapitalCraftsShape.LEANS -> there.test(q.relative(face[sp.facing()].getOpposite()));
                case CapitalCraftsShape.HUNG -> there.test(q.above());
                default -> true;
            };
            if (!CapitalNobles.plot(sp.x(), sp.z()) || em.get(q) != want1 || !held) bad.add(sp.what() + " " + q.toShortString() + " " + em.get(q) + (held ? "" : " not held"));
        }
        check(h, spots.size() > 1000 && bad.isEmpty(), "the noble quarter's furniture should stand as set, each piece held: " + spots.size() + ", wrong " + bad.size() + " " + bad.subList(0, Math.min(8, bad.size())));
        java.util.List<String> unused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_nobles_") && !used.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, unused.isEmpty(), "every piece of the noble quarter's own furniture should be set somewhere: unused " + unused);
        check(h, em.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the noble quarter's real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> light = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> glow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : em.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                light.put(e.getKey(), e.getValue().getLightEmission());
                glow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> shut = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() <= ground.applyAsInt(q) : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!glow.isEmpty()) {
            BlockPos q = glow.poll();
            int v = light.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (shut.test(n) || light.getOrDefault(n, 0) >= v) continue;
                light.put(n, v);
                glow.add(n);
            }
        }
        java.util.List<String> dark = floors.stream().filter(q -> light.getOrDefault(q, 0) < 7).map(q -> q.toShortString() + " " + light.getOrDefault(q, 0)).toList();
        check(h, dark.isEmpty(), "nothing dark in the noble quarter (light 7 or more on every floor): " + floors.size() + " cells, dark " + dark.size() + " " + dark.subList(0, Math.min(8, dark.size())));
        java.util.Set<BlockPos> posts = new java.util.HashSet<>();
        java.util.List<String> pbad = new java.util.ArrayList<>();
        for (CapitalNobles.Post post : CapitalNobles.POSTS) {
            BlockPos q = new BlockPos(post.x(), 64 + CapitalNobles.LEVEL + post.y(), post.z());
            if (!posts.add(q) || !trod.contains(q) || light.getOrDefault(q, 0) < 4) pbad.add(post.who() + " " + q.toShortString() + " light " + light.getOrDefault(q, 0) + (trod.contains(q) ? "" : " not reached"));
        }
        check(h, pbad.isEmpty() && CapitalNobles.POSTS.size() >= 50, "the noble quarter's people should each have a free, lit post: " + CapitalNobles.POSTS.size() + " " + pbad);
        java.util.List<String> ways = new java.util.ArrayList<>();
        for (int x = CapitalNoblesShape.X0; x <= CapitalNoblesShape.X1; x++)
            for (int z = CapitalNoblesShape.Z0; z <= CapitalNoblesShape.Z1; z++)
                if (CapitalNobles.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalNobles.LEVEL || CapitalWays.WAYS.at(x, z) != null)) ways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, ways.isEmpty(), "the noble quarter's ground should be level and cross no ramp or stair: " + ways.size() + " " + ways.subList(0, Math.min(12, ways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalNobles.plot(q[0], q[1]) && !CapitalNobles.skirt(q[0], q[1]), "no house on the noble quarter's ground or against it: " + house.x0() + " " + house.z0());
    }

    /**
     * The slum: pieces inside their boxes, all on its own ground; every room (each family's, the soup kitchen, the
     * dosshouse's floors, the gin shop, the pawnbroker's, the rat-catcher's, the chapel) reached on foot from Rag Lane; every
     * piece of furniture as set and held, every castle_slum_* used; light 7 or more on every floor; the people at their
     * posts, each once; level ground with no ramp; no house on it.
     */
    private static void slum(GameTestHelper h) {
        Direction[] face = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        int[] box = new int[4];
        java.util.Map<BlockPos, BlockState> em = new java.util.HashMap<>();
        java.util.List<String> parts = new java.util.ArrayList<>(), lost = new java.util.ArrayList<>();
        CapitalSink sink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) lost.add(parts.getLast() + " " + x + " " + y + " " + z);
                em.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalSlum.parts()) {
            parts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(sink, BlockPos.ZERO, 0), 64));
        }
        java.util.function.ToIntFunction<BlockPos> ground = q -> 64 + CapitalSlum.LEVEL;
        java.util.List<CapitalCraftsShape.Spot> spots = CapitalSlum.spots();
        com.mechanical.Mechanical.LOGGER.info("The slum: {} parts, {} blocks, {} pieces of furniture, {} people", parts.size(), em.size(), spots.size(), CapitalSlum.POSTS.size());
        check(h, parts.subList(0, parts.size() - 1).equals(CapitalSlum.pieces().stream().map(CapitalCraftsShape.Piece::name).toList()) && parts.contains("slum soup kitchen")
                && parts.contains("slum dosshouse") && parts.contains("slum yards") && parts.getLast().equals("slum people"), "the slum's parts: " + parts);
        check(h, lost.isEmpty(), "the slum's parts should build inside their boxes: " + lost.size() + ", first " + (lost.isEmpty() ? "" : lost.getFirst()));
        java.util.List<String> off = em.keySet().stream().filter(q -> !CapitalSlum.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, em.size() > 5_000 && off.isEmpty(), "the slum should be built on their own ground only: " + em.size() + ", off " + off.size() + " " + off.subList(0, Math.min(12, off.size())));
        net.minecraft.world.level.block.Block cellDoor = CapitalFurniture.of("cell_door", Direction.NORTH, 0).getBlock();
        java.util.function.Predicate<BlockPos> open = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() > ground.applyAsInt(q) : at.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || at.getBlock() == cellDoor || at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> stand = q -> !open.test(q.below()) && open.test(q) && open.test(q.above());
        java.util.Set<BlockPos> trod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> walk = new java.util.ArrayDeque<>();
        for (int x = CapitalSlumShape.X0; x <= CapitalSlumShape.X1; x++) { // from Rag Lane
            BlockPos q = new BlockPos(x, 64 + CapitalSlum.LEVEL + 1, 419);
            if (stand.test(q) && trod.add(q)) walk.add(q);
        }
        while (!walk.isEmpty()) {
            BlockPos q = walk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalSlum.plot(n.getX(), n.getZ()) && stand.test(n) && trod.add(n)) walk.add(n);
                }
        }
        java.util.List<BlockPos> floors = new java.util.ArrayList<>();
        java.util.Set<String> roomsSeen = new java.util.HashSet<>();
        for (CapitalSlumShape.Room r : CapitalSlumShape.rooms())
            for (int x = r.x0(); x <= r.x1(); x++)
                for (int z = r.z0(); z <= r.z1(); z++) {
                    BlockPos q = new BlockPos(x, 64 + CapitalSlum.LEVEL + r.y() + 1, z);
                    if (stand.test(q)) {
                        floors.add(q);
                        roomsSeen.add(r.name());
                    }
                }
        java.util.List<String> cut = floors.stream().filter(q -> !trod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, roomsSeen.size() == CapitalSlumShape.rooms().size() && cut.isEmpty(), "every room of the slum should have floor and be reached on foot from the street: " + roomsSeen.size() + " of " + CapitalSlumShape.rooms().size()
                + " rooms, " + floors.size() + " floor cells, cut off " + cut.size() + " " + cut.subList(0, Math.min(8, cut.size())));
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> used = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> there = q -> em.get(q) == null ? q.getY() <= ground.applyAsInt(q) : !em.get(q).isAir();
        for (CapitalCraftsShape.Spot sp : spots) {
            BlockPos q = new BlockPos(sp.x(), 64 + CapitalSlum.LEVEL + sp.y(), sp.z());
            BlockState want1 = CapitalFurniture.of(sp.what(), face[sp.facing()], sp.part());
            used.add(want1.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalCraftsShape.STANDS -> there.test(q.below());
                case CapitalCraftsShape.LEANS -> there.test(q.relative(face[sp.facing()].getOpposite()));
                case CapitalCraftsShape.HUNG -> there.test(q.above());
                default -> true;
            };
            if (!CapitalSlum.plot(sp.x(), sp.z()) || em.get(q) != want1 || !held) bad.add(sp.what() + " " + q.toShortString() + " " + em.get(q) + (held ? "" : " not held"));
        }
        check(h, spots.size() > 300 && bad.isEmpty(), "the slum's furniture should stand as set, each piece held: " + spots.size() + ", wrong " + bad.size() + " " + bad.subList(0, Math.min(8, bad.size())));
        java.util.List<String> unused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_slum_") && !used.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, unused.isEmpty(), "every piece of the slum's own furniture should be set somewhere: unused " + unused);
        check(h, em.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the slum's real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> light = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> glow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : em.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                light.put(e.getKey(), e.getValue().getLightEmission());
                glow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> shut = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() <= ground.applyAsInt(q) : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!glow.isEmpty()) {
            BlockPos q = glow.poll();
            int v = light.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (shut.test(n) || light.getOrDefault(n, 0) >= v) continue;
                light.put(n, v);
                glow.add(n);
            }
        }
        java.util.List<String> dark = floors.stream().filter(q -> light.getOrDefault(q, 0) < 7).map(q -> q.toShortString() + " " + light.getOrDefault(q, 0)).toList();
        check(h, dark.isEmpty(), "nothing dark in the slum (light 7 or more on every floor): " + floors.size() + " cells, dark " + dark.size() + " " + dark.subList(0, Math.min(8, dark.size())));
        java.util.Set<BlockPos> posts = new java.util.HashSet<>();
        java.util.List<String> pbad = new java.util.ArrayList<>();
        for (CapitalSlumShape.Post post : CapitalSlum.POSTS) {
            BlockPos q = new BlockPos(post.x(), 64 + CapitalSlum.LEVEL + post.y(), post.z());
            if (!posts.add(q) || !trod.contains(q) || light.getOrDefault(q, 0) < 4) pbad.add(post.who() + " " + q.toShortString() + " light " + light.getOrDefault(q, 0) + (trod.contains(q) ? "" : " not reached"));
        }
        check(h, pbad.isEmpty() && CapitalSlum.POSTS.size() >= 40, "the slum's people should each have a free, lit post: " + CapitalSlum.POSTS.size() + " " + pbad);
        java.util.List<String> ways = new java.util.ArrayList<>();
        for (int x = CapitalSlumShape.X0; x <= CapitalSlumShape.X1; x++)
            for (int z = CapitalSlumShape.Z0; z <= CapitalSlumShape.Z1; z++)
                if (CapitalSlum.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalSlum.LEVEL || CapitalWays.WAYS.at(x, z) != null)) ways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, ways.isEmpty(), "the slum's ground should be level and cross no ramp or stair: " + ways.size() + " " + ways.subList(0, Math.min(12, ways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalSlum.plot(q[0], q[1]) && !CapitalSlum.skirt(q[0], q[1]), "no house on the slum's ground or against it: " + house.x0() + " " + house.z0());
    }

    private static void forecourt(GameTestHelper h) {
        Direction[] face = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        int[] box = new int[4];
        java.util.Map<BlockPos, BlockState> em = new java.util.HashMap<>();
        java.util.List<String> parts = new java.util.ArrayList<>(), lost = new java.util.ArrayList<>();
        CapitalSink sink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) lost.add(parts.getLast() + " " + x + " " + y + " " + z);
                em.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalForecourt.parts()) {
            parts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(sink, BlockPos.ZERO, 0), 64));
        }
        java.util.function.ToIntFunction<BlockPos> ground = q -> 64 + CapitalForecourt.LEVEL;
        java.util.List<CapitalCraftsShape.Spot> spots = CapitalForecourt.spots();
        com.mechanical.Mechanical.LOGGER.info("The forecourt: {} parts, {} blocks, {} pieces of furniture, {} people", parts.size(), em.size(), spots.size(), CapitalForecourt.POSTS.size());
        check(h, parts.subList(0, parts.size() - 1).equals(CapitalForecourt.pieces().stream().map(CapitalCraftsShape.Piece::name).toList()) && parts.contains("forecourt customs house")
                && parts.contains("forecourt hospice") && parts.contains("forecourt grounds") && parts.getLast().equals("forecourt people"), "the forecourt's parts: " + parts);
        check(h, lost.isEmpty(), "the forecourt's parts should build inside their boxes: " + lost.size() + ", first " + (lost.isEmpty() ? "" : lost.getFirst()));
        java.util.List<String> off = em.keySet().stream().filter(q -> !CapitalForecourt.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, em.size() > 5_000 && off.isEmpty(), "the forecourt should be built on their own ground only: " + em.size() + ", off " + off.size() + " " + off.subList(0, Math.min(12, off.size())));
        net.minecraft.world.level.block.Block cellDoor = CapitalFurniture.of("cell_door", Direction.NORTH, 0).getBlock();
        java.util.function.Predicate<BlockPos> open = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() > ground.applyAsInt(q) : at.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || at.getBlock() == cellDoor || at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> stand = q -> !open.test(q.below()) && open.test(q) && open.test(q.above());
        java.util.Set<BlockPos> trod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> walk = new java.util.ArrayDeque<>();
        for (int x = -10; x <= 20; x++) // from the muster ground before the gate
            for (int dy = 0; dy <= 2; dy++) {
                BlockPos q = new BlockPos(x, 64 + CapitalForecourt.LEVEL + dy, 600);
                if (stand.test(q) && trod.add(q)) walk.add(q);
            }
        while (!walk.isEmpty()) {
            BlockPos q = walk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalForecourt.plot(n.getX(), n.getZ()) && stand.test(n) && trod.add(n)) walk.add(n);
                }
        }
        java.util.List<BlockPos> floors = new java.util.ArrayList<>();
        java.util.Set<String> roomsSeen = new java.util.HashSet<>();
        for (CapitalSlumShape.Room r : CapitalForecourtShape.rooms())
            for (int x = r.x0(); x <= r.x1(); x++)
                for (int z = r.z0(); z <= r.z1(); z++) {
                    BlockPos q = new BlockPos(x, 64 + CapitalForecourt.LEVEL + r.y() + 1, z);
                    if (stand.test(q)) {
                        floors.add(q);
                        roomsSeen.add(r.name());
                    }
                }
        java.util.List<String> cut = floors.stream().filter(q -> !trod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, roomsSeen.size() == CapitalForecourtShape.rooms().size() && cut.isEmpty(), "every room of the forecourt should have floor and be reached on foot from the street: " + roomsSeen.size() + " of " + CapitalForecourtShape.rooms().size()
                + " rooms, " + floors.size() + " floor cells, cut off " + cut.size() + " " + cut.subList(0, Math.min(8, cut.size())));
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> used = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> there = q -> em.get(q) == null ? q.getY() <= ground.applyAsInt(q) : !em.get(q).isAir();
        for (CapitalCraftsShape.Spot sp : spots) {
            BlockPos q = new BlockPos(sp.x(), 64 + CapitalForecourt.LEVEL + sp.y(), sp.z());
            BlockState want1 = CapitalFurniture.of(sp.what(), face[sp.facing()], sp.part());
            used.add(want1.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalCraftsShape.STANDS -> there.test(q.below());
                case CapitalCraftsShape.LEANS -> there.test(q.relative(face[sp.facing()].getOpposite()));
                case CapitalCraftsShape.HUNG -> there.test(q.above());
                default -> true;
            };
            if (!CapitalForecourt.plot(sp.x(), sp.z()) || em.get(q) != want1 || !held) bad.add(sp.what() + " " + q.toShortString() + " " + em.get(q) + (held ? "" : " not held"));
        }
        check(h, spots.size() > 200 && bad.isEmpty(), "the forecourt's furniture should stand as set, each piece held: " + spots.size() + ", wrong " + bad.size() + " " + bad.subList(0, Math.min(8, bad.size())));
        java.util.List<String> unused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_forecourt_") && !used.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, unused.isEmpty(), "every piece of the forecourt's own furniture should be set somewhere: unused " + unused);
        check(h, em.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the forecourt's real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> light = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> glow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : em.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                light.put(e.getKey(), e.getValue().getLightEmission());
                glow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> shut = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() <= ground.applyAsInt(q) : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!glow.isEmpty()) {
            BlockPos q = glow.poll();
            int v = light.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (shut.test(n) || light.getOrDefault(n, 0) >= v) continue;
                light.put(n, v);
                glow.add(n);
            }
        }
        java.util.List<String> dark = floors.stream().filter(q -> light.getOrDefault(q, 0) < 7).map(q -> q.toShortString() + " " + light.getOrDefault(q, 0)).toList();
        check(h, dark.isEmpty(), "nothing dark in the forecourt (light 7 or more on every floor): " + floors.size() + " cells, dark " + dark.size() + " " + dark.subList(0, Math.min(8, dark.size())));
        java.util.Set<BlockPos> posts = new java.util.HashSet<>();
        java.util.List<String> pbad = new java.util.ArrayList<>();
        for (CapitalSlumShape.Post post : CapitalForecourt.POSTS) {
            BlockPos q = new BlockPos(post.x(), 64 + CapitalForecourt.LEVEL + post.y(), post.z());
            if (!posts.add(q) || !trod.contains(q) || light.getOrDefault(q, 0) < 4) pbad.add(post.who() + " " + q.toShortString() + " light " + light.getOrDefault(q, 0) + (trod.contains(q) ? "" : " not reached"));
        }
        check(h, pbad.isEmpty() && CapitalForecourt.POSTS.size() >= 40, "the forecourt's people should each have a free, lit post: " + CapitalForecourt.POSTS.size() + " " + pbad);
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalForecourt.plot(q[0], q[1]) && !CapitalForecourt.skirt(q[0], q[1]), "no house on the forecourt's ground or against it: " + house.x0() + " " + house.z0());
    }

    /**
     * The catacombs: pieces inside their boxes, all within the catacombs' box, and nothing over the parvis but the ossuary
     * chapel (the parvis's paving and the three blocks under it untouched elsewhere); every room reached on foot from the
     * parvis before the chapel's gate, the flooded gallery by its stepping stones; every piece of furniture as set and held,
     * every castle_catacombs_* used; no unseen lights, and light 4 or more on every floor (the catacombs only: sparse
     * candles and lanterns, eerie on purpose, see docs/capital-plan.md); the people at their posts, each once; no house on
     * the chapel's ground or against it.
     */
    private static void catacombs(GameTestHelper h) {
        Direction[] face = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        int[] box = new int[4];
        java.util.Map<BlockPos, BlockState> em = new java.util.HashMap<>();
        java.util.List<String> parts = new java.util.ArrayList<>(), lost = new java.util.ArrayList<>();
        CapitalSink sink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) lost.add(parts.getLast() + " " + x + " " + y + " " + z);
                em.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalCatacombs.parts()) {
            parts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(sink, BlockPos.ZERO, 0), 64));
        }
        int g = 64 + CapitalCatacombsShape.LEVEL;
        java.util.function.ToIntFunction<BlockPos> ground = q -> g;
        java.util.List<CapitalCraftsShape.Spot> spots = CapitalCatacombs.spots();
        com.mechanical.Mechanical.LOGGER.info("The catacombs: {} parts, {} blocks, {} pieces of furniture, {} people", parts.size(), em.size(), spots.size(), CapitalCatacombs.POSTS.size());
        check(h, parts.subList(0, parts.size() - 1).equals(CapitalCatacombs.pieces().stream().map(CapitalCraftsShape.Piece::name).toList()) && parts.contains("catacombs ossuary")
                && parts.contains("catacombs flooded gallery") && parts.getLast().equals("catacombs people"), "the catacombs' parts: " + parts);
        check(h, lost.isEmpty(), "the catacombs' parts should build inside their boxes: " + lost.size() + ", first " + (lost.isEmpty() ? "" : lost.getFirst()));
        java.util.List<String> off = em.keySet().stream().filter(q -> !CapitalCatacombs.plot(q.getX(), q.getZ()) || q.getY() >= g - 3 && !CapitalCatacombs.surface(q.getX(), q.getZ())
                && !(q.getX() >= CapitalCatacombsShape.AX - 1 && q.getX() <= CapitalCatacombsShape.AX + 3 && q.getZ() <= -295 && q.getZ() >= -306 && q.getY() < g)).map(BlockPos::toShortString).sorted().toList();
        check(h, em.size() > 15_000 && off.isEmpty(), "the catacombs should be cut in their own box, under the parvis but for the chapel and its stair: " + em.size() + ", off " + off.size() + " " + off.subList(0, Math.min(12, off.size())));
        java.util.function.Predicate<BlockPos> open = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() > ground.applyAsInt(q) : at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> stand = q -> !open.test(q.below()) && open.test(q) && open.test(q.above());
        java.util.Set<BlockPos> trod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> walk = new java.util.ArrayDeque<>();
        for (int x = 59; x <= 61; x++) { // from the parvis before the chapel's gate
            BlockPos q = new BlockPos(x, g + 1, CapitalCatacombsShape.CZ1 + 2);
            if (stand.test(q) && trod.add(q)) walk.add(q);
        }
        while (!walk.isEmpty()) {
            BlockPos q = walk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalCatacombs.plot(n.getX(), n.getZ()) && n.getY() <= g + 1 && stand.test(n) && trod.add(n)) walk.add(n);
                }
        }
        java.util.List<BlockPos> floors = new java.util.ArrayList<>();
        java.util.Set<String> roomsSeen = new java.util.HashSet<>();
        for (CapitalCatacombsShape.Room r : CapitalCatacombsShape.rooms())
            for (int x = r.x0(); x <= r.x1(); x++)
                for (int z = r.z0(); z <= r.z1(); z++) {
                    BlockPos q = new BlockPos(x, g + r.y() + 1, z);
                    if (stand.test(q)) {
                        floors.add(q);
                        roomsSeen.add(r.name());
                    }
                }
        java.util.List<String> cut = floors.stream().filter(q -> !trod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, roomsSeen.size() == CapitalCatacombsShape.rooms().size() && cut.isEmpty(), "every room of the catacombs should have floor and be reached on foot from the parvis: " + roomsSeen.size() + " of "
                + CapitalCatacombsShape.rooms().size() + " rooms " + roomsSeen + ", " + floors.size() + " floor cells, cut off " + cut.size() + " " + cut.subList(0, Math.min(8, cut.size())));
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> used = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> there = q -> em.get(q) == null ? q.getY() <= ground.applyAsInt(q) : !em.get(q).isAir();
        for (CapitalCraftsShape.Spot sp : spots) {
            BlockPos q = new BlockPos(sp.x(), g + sp.y(), sp.z());
            BlockState want1 = CapitalFurniture.of(sp.what(), face[sp.facing()], sp.part());
            used.add(want1.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalCraftsShape.STANDS -> there.test(q.below());
                case CapitalCraftsShape.LEANS -> there.test(q.relative(face[sp.facing()].getOpposite()));
                case CapitalCraftsShape.HUNG -> there.test(q.above());
                default -> true;
            };
            if (!CapitalCatacombs.plot(sp.x(), sp.z()) || em.get(q) != want1 || !held) bad.add(sp.what() + " " + q.toShortString() + " " + em.get(q) + (held ? "" : " not held"));
        }
        check(h, spots.size() > 500 && bad.isEmpty(), "the catacombs' furniture should stand as set, each piece held: " + spots.size() + ", wrong " + bad.size() + " " + bad.subList(0, Math.min(8, bad.size())));
        java.util.List<String> unused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_catacombs_") && !used.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, unused.isEmpty(), "every piece of the catacombs' own furniture should be set somewhere: unused " + unused);
        check(h, em.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the catacombs' real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> light = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> glow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : em.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                light.put(e.getKey(), e.getValue().getLightEmission());
                glow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> shut = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() <= ground.applyAsInt(q) : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!glow.isEmpty()) {
            BlockPos q = glow.poll();
            int v = light.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (shut.test(n) || light.getOrDefault(n, 0) >= v) continue;
                light.put(n, v);
                glow.add(n);
            }
        }
        java.util.List<String> dark = floors.stream().filter(q -> light.getOrDefault(q, 0) < 4).map(q -> q.toShortString() + " " + light.getOrDefault(q, 0)).toList();
        check(h, dark.isEmpty(), "nothing quite dark in the catacombs (light 4 or more on every floor): " + floors.size() + " cells, dark " + dark.size() + " " + dark.subList(0, Math.min(40, dark.size())));
        java.util.Set<BlockPos> posts = new java.util.HashSet<>();
        java.util.List<String> pbad = new java.util.ArrayList<>();
        for (CapitalSlumShape.Post post : CapitalCatacombs.POSTS) {
            BlockPos q = new BlockPos(post.x(), g + post.y(), post.z());
            if (!posts.add(q) || !trod.contains(q) || light.getOrDefault(q, 0) < 4) pbad.add(post.who() + " " + q.toShortString() + " light " + light.getOrDefault(q, 0) + (trod.contains(q) ? "" : " not reached"));
        }
        check(h, pbad.isEmpty() && CapitalCatacombs.POSTS.size() >= 9, "the catacombs' people should each have a free, lit post: " + CapitalCatacombs.POSTS.size() + " " + pbad);
        for (int x = CapitalCatacombsShape.CX0; x <= CapitalCatacombsShape.CX1; x++) // the chapel stands where the Cathedral kept the parvis free for it
            for (int z = CapitalCatacombsShape.CZ0; z <= CapitalCatacombsShape.CZ1; z++)
                check(h, CapitalCathedral.plot(x, z) && CapitalPlan.PLAN.level(x, z) == CapitalCatacombsShape.LEVEL, "the ossuary chapel should stand on the Cathedral's level parvis: " + x + " " + z);
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalCatacombs.surface(q[0], q[1]), "no house on the ossuary chapel's ground: " + house.x0() + " " + house.z0());
    }

    /**
     * The sewers and the Thieves' Market: pieces inside their boxes, all of it under the ground but where it comes up at the
     * outfalls, the grates and the gin shop's cellar, never under the Bank's, the gaol's or the catacombs' ground; every
     * floor reached on foot from the gin shop's taproom down the trapdoor; every piece of furniture as set and held, every
     * castle_sewers_* and castle_thieves_* used; light 4 or more on every floor, 7 in the market hall; the people at their
     * posts; the grates in the street's own ground and no house over a grate or an outfall.
     */
    private static void sewers(GameTestHelper h) {
        Direction[] face = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        int[] box = new int[4];
        java.util.Map<BlockPos, BlockState> em = new java.util.HashMap<>();
        java.util.List<String> parts = new java.util.ArrayList<>(), lost = new java.util.ArrayList<>();
        CapitalSink sink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) lost.add(parts.getLast() + " " + x + " " + y + " " + z);
                em.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalSewers.parts()) {
            parts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(sink, BlockPos.ZERO, 0), 64));
        }
        int g0 = 64 + CapitalSewersShape.LEVEL;
        java.util.function.ToIntBiFunction<Integer, Integer> groundAt = (x, z) -> CapitalRing.planWet(new int[] {x, z}) ? g0 - CapitalGround.BED : g0 + CapitalPlan.PLAN.level(x, z);
        java.util.function.ToIntFunction<BlockPos> ground = q -> groundAt.applyAsInt(q.getX(), q.getZ());
        java.util.List<CapitalCraftsShape.Spot> spots = CapitalSewers.spots();
        com.mechanical.Mechanical.LOGGER.info("The sewers and the Thieves' Market: {} parts, {} blocks, {} pieces of furniture, {} people", parts.size(), em.size(), spots.size(), CapitalSewers.posts().size());
        check(h, parts.subList(0, parts.size() - 2).equals(CapitalSewers.pieces().stream().map(CapitalCraftsShape.Piece::name).toList()) && parts.getLast().equals("thieves people")
                && parts.stream().allMatch(n -> n.startsWith("sewers ") || n.startsWith("thieves ")), "the sewers' parts: " + parts);
        check(h, lost.isEmpty(), "the sewers' parts should build inside their boxes: " + lost.size() + ", first " + (lost.isEmpty() ? "" : lost.getFirst()));
        java.util.List<String> off = em.keySet().stream().filter(q -> !CapitalSewers.plot(q.getX(), q.getZ()) || !CapitalSewers.surface(q.getX(), q.getZ())
                && (q.getY() >= ground.applyAsInt(q) - 1 || CapitalRing.planWet(new int[] {q.getX(), q.getZ()})) || CapitalBank.plot(q.getX(), q.getZ()) || CapitalPrison.plot(q.getX(), q.getZ())
                || CapitalCatacombs.plot(q.getX(), q.getZ())).map(q -> q.toShortString() + " g" + ground.applyAsInt(q)).sorted().toList();
        check(h, em.size() > 40_000 && off.isEmpty(), "the sewers should lie under the ground (two blocks of it over them at least) but at the outfalls, grates and the gin cellar: " + em.size() + ", off " + off.size() + " " + off.subList(0, Math.min(12, off.size())));
        java.util.function.Predicate<BlockPos> climb = q -> em.get(q) != null && (em.get(q).getBlock() instanceof net.minecraft.world.level.block.LadderBlock || em.get(q).getBlock() instanceof net.minecraft.world.level.block.TrapDoorBlock);
        java.util.function.Predicate<BlockPos> open = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() > ground.applyAsInt(q) : climb.test(q) || at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() && at.getFluidState().isEmpty();
        };
        java.util.function.Predicate<BlockPos> solid = q -> em.get(q) == null ? q.getY() <= ground.applyAsInt(q) : !em.get(q).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        java.util.function.Predicate<BlockPos> stand = q -> open.test(q) && open.test(q.above()) && (solid.test(q.below()) || climb.test(q) || climb.test(q.below()));
        java.util.function.Predicate<BlockPos> gin = q -> q.getX() >= CapitalSewersShape.GX0 && q.getX() <= CapitalSewersShape.GX1 && q.getZ() >= CapitalSewersShape.GZ0 && q.getZ() <= CapitalSewersShape.GZ1;
        java.util.Set<BlockPos> trod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> walk = new java.util.ArrayDeque<>();
        BlockPos start = new BlockPos(CapitalSewersShape.HX, g0 + 1, CapitalSewersShape.HZ + 1); // in the gin shop's taproom, beside the trapdoor
        check(h, stand.test(start), "the gin shop's taproom floor by the trapdoor should be stood on");
        trod.add(start);
        walk.add(start);
        while (!walk.isEmpty()) {
            BlockPos q = walk.poll();
            java.util.List<BlockPos> next = new java.util.ArrayList<>();
            for (Direction d : Direction.Plane.HORIZONTAL) for (int dy = -1; dy <= 1; dy++) next.add(q.relative(d).above(dy));
            if (climb.test(q) || climb.test(q.below()) || climb.test(q.above())) {
                next.add(q.above());
                next.add(q.below());
            }
            for (BlockPos n : next)
                if (CapitalSewers.plot(n.getX(), n.getZ()) && n.getY() <= (gin.test(n) ? g0 + 1 : CapitalSewers.surface(n.getX(), n.getZ()) ? g0 + 20 : ground.applyAsInt(n) - 1) && stand.test(n) && trod.add(n)) walk.add(n); // under the ground, or in the taproom
        }
        net.minecraft.world.level.block.Block beam = CapitalSewers.state(CapitalCraftsShape.c(CapitalCraftsShape.BEAM, 1), BlockPos.ZERO).getBlock(); // tie beams overhead are no floor
        java.util.function.Predicate<BlockPos> outside = q -> q.getZ() >= -230 && q.getZ() <= -220 && q.getX() > 189 || q.getZ() >= 27 && q.getZ() <= 41 && q.getX() > 157;
        java.util.List<BlockPos> floors = em.entrySet().stream().filter(e -> e.getValue().isAir() && em.get(e.getKey().below()) != null && !(em.get(e.getKey().below()).getBlock() instanceof CapitalFurniture.Piece) && em.get(e.getKey().below()).getBlock() != beam && stand.test(e.getKey()) && !outside.test(e.getKey()))
                .map(java.util.Map.Entry::getKey).toList();
        java.util.List<String> cut = floors.stream().filter(q -> !trod.contains(q)).map(BlockPos::toShortString).sorted().toList();
        check(h, floors.size() > 3000 && cut.isEmpty(), "every floor of the sewers and the market should be reached on foot from the gin shop's trapdoor: " + floors.size() + " floor cells, cut off " + cut.size() + " "
                + cut.subList(0, Math.min(10, cut.size())));
        java.util.List<String> bad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> used = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> there = q -> em.get(q) == null ? q.getY() <= ground.applyAsInt(q) : !em.get(q).isAir() && em.get(q).getFluidState().isEmpty();
        for (CapitalCraftsShape.Spot sp : spots) {
            BlockPos q = new BlockPos(sp.x(), g0 + sp.y(), sp.z());
            BlockState want1 = CapitalFurniture.of(sp.what(), face[sp.facing()], sp.part());
            used.add(want1.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalCraftsShape.STANDS -> there.test(q.below());
                case CapitalCraftsShape.LEANS -> there.test(q.relative(face[sp.facing()].getOpposite()));
                case CapitalCraftsShape.HUNG -> there.test(q.above());
                default -> true;
            };
            if (!CapitalSewers.plot(sp.x(), sp.z()) || em.get(q) != want1 || !held) bad.add(sp.what() + " " + q.toShortString() + " " + em.get(q) + (held ? "" : " not held"));
        }
        check(h, spots.size() > 400 && bad.isEmpty(), "the sewers' furniture should stand as set, each piece held: " + spots.size() + ", wrong " + bad.size() + " " + bad.subList(0, Math.min(8, bad.size())));
        java.util.List<String> unused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> (e.getKey().identifier().getPath().startsWith("castle_sewers_")
                || e.getKey().identifier().getPath().startsWith("castle_thieves_")) && !used.contains(e.getValue())).map(e -> e.getKey().identifier().getPath()).toList();
        check(h, unused.isEmpty(), "every piece of the sewers' and the market's own furniture should be set somewhere: unused " + unused);
        check(h, em.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the sewers' real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> light = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> glow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : em.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                light.put(e.getKey(), e.getValue().getLightEmission());
                glow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> shut = q -> {
            BlockState at = em.get(q);
            return at == null ? q.getY() <= ground.applyAsInt(q) : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!glow.isEmpty()) {
            BlockPos q = glow.poll();
            int v = light.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (shut.test(n) || light.getOrDefault(n, 0) >= v) continue;
                light.put(n, v);
                glow.add(n);
            }
        }
        java.util.function.Predicate<BlockPos> inHall = q -> q.getX() >= CapitalSewersShape.MX0 && q.getX() <= CapitalSewersShape.MX1 && q.getZ() >= CapitalSewersShape.MZ0 && q.getZ() <= CapitalSewersShape.MZ1;
        java.util.List<String> dark = floors.stream().filter(q -> light.getOrDefault(q, 0) < (inHall.test(q) ? 7 : 4)).map(q -> q.toShortString() + " " + light.getOrDefault(q, 0)).sorted().toList();
        check(h, dark.isEmpty(), "nothing quite dark in the sewers (light 4 or more on every floor, 7 in the market hall): " + floors.size() + " cells, dark " + dark.size() + " " + dark.subList(0, Math.min(30, dark.size())));
        java.util.Set<BlockPos> posts = new java.util.HashSet<>();
        java.util.List<String> pbad = new java.util.ArrayList<>();
        for (CapitalSlumShape.Post post : CapitalSewers.posts()) {
            BlockPos q = new BlockPos(post.x(), g0 + post.y(), post.z());
            if (!posts.add(q) || !trod.contains(q) || light.getOrDefault(q, 0) < 4) pbad.add(post.who() + " " + q.toShortString() + " light " + light.getOrDefault(q, 0) + (trod.contains(q) ? "" : " not reached"));
        }
        check(h, pbad.isEmpty() && CapitalSewers.THIEVES_POSTS.size() >= 18 && CapitalSewers.SEWER_POSTS.size() >= 3, "the sewers' people should each have a free, lit post: " + CapitalSewers.posts().size() + " " + pbad);
        for (int[] gr : CapitalSewersShape.GRATES)
            check(h, !CapitalRing.planWet(new int[] {gr[0], gr[1]}) && CapitalPlan.PLAN.level(gr[0], gr[1]) == gr[3], "a sewer grate should lie in the street's own ground: " + gr[0] + " " + gr[1] + " level " + CapitalPlan.PLAN.level(gr[0], gr[1]));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int x = house.x0(); x <= house.x1(); x++)
                for (int z = house.z0(); z <= house.z1(); z++)
                    for (int[] w : CapitalSewersShape.HEADWALLS) check(h, x < w[0] || x > w[2] || z < w[1] || z > w[3], "no house on an outfall's headwall: " + house.x0() + " " + house.z0() + " at " + x + " " + z);
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] gr : CapitalSewersShape.GRATES) check(h, gr[0] < house.x0() || gr[0] > house.x1() || gr[1] < house.z0() || gr[1] > house.z1(), "no house over a sewer grate: " + house.x0() + " " + house.z0() + " at " + gr[0] + " " + gr[1]);
    }

    private static void guardKinds(GameTestHelper h) {
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        for (int x = -4; x <= 20; x++)
            for (int z = -4; z <= 20; z++) level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
        for (GuardKind k : GuardKind.values()) {
            BlockPos at = h.absolutePos(new BlockPos(1 + k.ordinal(), 1, 15));
            CapitalGuard g = CapitalGuard.postUp(level, k, at, at.getY(), 0);
            check(h, g != null && g.kind() == k, "a " + k + " should spawn as itself");
            float hp = g.getHealth();
            check(h, !g.hurtServer(level, level.damageSources().generic(), 10) && g.getHealth() == hp, k + " should take no harm");
        }
        BlockPos a = h.absolutePos(new BlockPos(2, 1, 2)), b = h.absolutePos(new BlockPos(14, 1, 2));
        CapitalGuard solo = CapitalGuard.spawnSolo(level, GuardKind.SPEARMAN, List.of(a, b));
        check(h, solo != null && solo.mode() == 1, "a solo patrol should be in mode 1");
        BlockPos l0 = h.absolutePos(new BlockPos(4, 1, 8)), l1 = h.absolutePos(new BlockPos(14, 1, 8));
        List<CapitalGuard> squad = CapitalGuard.spawnSquad(level, GuardKind.SERGEANT, List.of(GuardKind.SPEARMAN, GuardKind.CROSSBOWMAN), List.of(l0, l1));
        check(h, squad.size() == 3 && squad.get(0).slot() == 0 && squad.get(2).slot() == 2 && squad.get(2).mode() == 2, "a squad of three should be set in columns");
        h.runAfterDelay(80, () -> {
            check(h, solo.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(a)) >= 4, "the solo patrol should walk off towards its second waypoint");
            CapitalGuard lead = squad.get(0);
            check(h, lead.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(l0)) >= 3, "the squad's leader should march");
            for (CapitalGuard f : squad.subList(1, squad.size()))
                check(h, f.position().subtract(lead.position()).horizontalDistance() <= 5, "a follower should keep within 5 blocks of the leader");
            h.succeed();
        });
    }

    /** Every court kind spawns as itself and takes no harm, children are smaller; a page runs its errand and a maid goes to work. */
    private static void courtKinds(GameTestHelper h) {
        net.minecraft.server.level.ServerLevel level = h.getLevel();
        for (int x = -4; x <= 20; x++)
            for (int z = -4; z <= 20; z++) level.setBlock(h.absolutePos(new BlockPos(x, 0, z)), net.minecraft.world.level.block.Blocks.STONE.defaultBlockState(), 3);
        CapitalCourt king = null, princess = null;
        for (CourtKind k : CourtKind.values()) {
            BlockPos at = h.absolutePos(new BlockPos(1 + k.ordinal(), 1, 15));
            CapitalCourt c = CapitalCourt.spawn(level, k, List.of(at), 0);
            check(h, c != null && c.kind() == k, "a " + k + " should spawn as itself");
            float hp = c.getHealth();
            check(h, !c.hurtServer(level, level.damageSources().generic(), 10) && c.getHealth() == hp, k + " should take no harm");
            if (k == CourtKind.KING) king = c;
            if (k == CourtKind.PRINCESS) princess = c;
        }
        check(h, princess.getBbHeight() < king.getBbHeight(), "the princess should be smaller than the king");
        BlockPos a = h.absolutePos(new BlockPos(2, 1, 2)), b = h.absolutePos(new BlockPos(14, 1, 2));
        CapitalCourt page = CapitalCourt.spawn(level, CourtKind.PAGE, List.of(a, b), 0);
        BlockPos m0 = h.absolutePos(new BlockPos(2, 1, 8)), m1 = h.absolutePos(new BlockPos(14, 1, 8));
        CapitalCourt maid = CapitalCourt.spawn(level, CourtKind.MAID, List.of(m0, m1), 0);
        check(h, page != null && maid != null, "a page and a maid should spawn");
        h.runAfterDelay(30, () -> check(h, maid.mode() == 2, "the maid should be at work at her workspot"));
        double[] far = {0}; // the page may be back at its start by tick 150, so remember how far it ever got
        for (int t = 10; t <= 150; t += 10)
            h.runAfterDelay(t, () -> far[0] = Math.max(far[0], page.position().distanceTo(net.minecraft.world.phys.Vec3.atBottomCenterOf(a))));
        h.runAfterDelay(151, () -> {
            check(h, far[0] >= 4, "the page should run towards its second waypoint");
            h.succeed();
        });
    }

    private static void blocks(GameTestHelper h) {
        // the castle's people: every one is an op of its builders, and there are neither none nor a crowd
        int[] folk = {0};
        CapitalSink count = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, net.minecraft.world.level.block.state.BlockState s, CapitalSink.When when) {}

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {
                folk[0]++;
            }
        };
        for (CapitalCastle.Part part : CapitalCastle.parts()) part.build().accept(new CapitalCastle(new CapitalWall(count, BlockPos.ZERO, 0), 64));
        com.mechanical.Mechanical.LOGGER.info("The castle's people: {}", folk[0]);
        check(h, folk[0] >= 60 && folk[0] <= 220, "the castle should have its household, guards and workers set out (60..220): " + folk[0]);
        // the Melee Guild: its ten parts, each writing inside its own box (what falls outside a part's chunks is lost), and
        // the wall, the roof, a ring's sand and its kerb where the plan has them
        java.util.Map<BlockPos, BlockState> melee = new java.util.HashMap<>();
        int[] cast = {0}; // its people: an op each, set once by the build
        int[] box = new int[4];
        java.util.List<String> names = new java.util.ArrayList<>(), astray = new java.util.ArrayList<>();
        CapitalSink record = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) astray.add(names.getLast() + " " + x + " " + y + " " + z);
                if (when == null) melee.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {
                cast[0]++;
            }
        };
        for (CapitalCastle.Part part : CapitalMeleeGuild.parts()) {
            names.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(record, BlockPos.ZERO, 0), 64));
        }
        int mg = 64 + CapitalMeleeGuild.LEVEL;
        com.mechanical.Mechanical.LOGGER.info("The Melee Guild: {} parts, {} blocks", names.size(), melee.size());
        check(h, names.equals(List.of("melee yard", "melee hall", "melee wing", "melee gate tower", "melee west tower", "melee east tower", "melee rooms", "melee furniture", "melee yard props", "melee surrounds")), "the Melee Guild's parts: " + names);
        check(h, cast[0] == CapitalMeleeSpawns.SPOTS.size() && cast[0] == 27, "the Melee Guild's build should set its 27 people once each: " + cast[0]);
        check(h, astray.isEmpty(), "the Melee Guild's parts should build inside their boxes: " + astray.size() + ", first " + (astray.isEmpty() ? "" : astray.getFirst()));
        for (int[] p : new int[][] {{-330, mg + 5, CapitalMeleeGuild.HZ1}, {CapitalMeleeGuild.WX0, mg + 3, 50}, {CapitalMeleeGuild.GATE_X + 4, mg + 30, CapitalMeleeGuild.GATE[3]}})
            check(h, melee.getOrDefault(new BlockPos(p[0], p[1], p[2]), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()).is(CapitalBlocks.MARTIAL_RUBBLE.get()), "rubble wall at " + java.util.Arrays.toString(p) + ": " + melee.get(new BlockPos(p[0], p[1], p[2])));
        boolean tiled = false;
        for (int y = mg + CapitalMeleeGuild.EAVE; y < mg + 40 && !tiled; y++) {
            BlockState r = melee.get(new BlockPos(-330, y, 10));
            tiled = r != null && (r.is(CapitalBlocks.MARTIAL_TILE.get()) || r.is(CapitalBlocks.MARTIAL_TILE_STAIRS.get()) || r.is(CapitalBlocks.MARTIAL_TILE_SLAB.get()));
        }
        check(h, tiled, "the hall should be roofed with martial tile over (-330, 10)");
        int[] ring = CapitalMeleeGuild.RINGS[0];
        BlockState middle = melee.get(new BlockPos(ring[0], mg, ring[1])), kerb = melee.get(new BlockPos(ring[0] + 10, mg, ring[1]));
        check(h, middle != null && (middle.is(com.mechanical.EarthBlocks.PACKED_SAND.get()) || middle.is(com.mechanical.EarthBlocks.TRODDEN_EARTH.get())), "a ring's middle should be sand or trodden earth: " + middle);
        check(h, kerb != null && kerb.is(CapitalBlocks.MARTIAL_DRESSED.get()), "a ring's kerb should be dressed stone: " + kerb);
        check(h, !CapitalHouses.HOUSES.built(-345, 50) && !CapitalHouses.HOUSES.built(-300, 5), "no town house on the Melee Guild's plot");
        // its furniture: the high seat on its dais, the forge at the stack's mouth, and no piece in a doorway or on a stair's foot
        check(h, melee.get(new BlockPos(-295, mg + 2, -7)) == CapitalFurniture.of("melee_high_seat", Direction.SOUTH, 0), "the high seat on the dais: " + melee.get(new BlockPos(-295, mg + 2, -7)));
        check(h, melee.get(new BlockPos(CapitalMeleeGuild.GATE_X, mg + 11, CapitalMeleeGuild.GATE[3] + 1)) == CapitalFurniture.of("melee_great_banner", Direction.SOUTH, 0), "the war banner over the gate");
        check(h, melee.get(new BlockPos(-311, mg + 1, 49)) == CapitalFurniture.of("melee_ring_post", Direction.NORTH, 2), "a ring's post: " + melee.get(new BlockPos(-311, mg + 1, 49)));
        check(h, melee.get(new BlockPos(CapitalMeleeGuild.WX1 + 1, mg + 7, 40)).is(CapitalBlocks.MARTIAL_TILE_STAIRS.get()), "the lean-to's roof along the wing");
        check(h, melee.get(new BlockPos(-240, mg + 1, 3)) == CapitalFurniture.of("melee_forge_hearth", Direction.WEST, 0), "the forge hearth: " + melee.get(new BlockPos(-240, mg + 1, 3)));
        for (int[] b : CapitalMeleeRooms.CLEAR)
            for (int x = b[0]; x <= b[3]; x++)
                for (int z = b[2]; z <= b[4]; z++)
                    for (int y = mg + b[1] + 1; y <= mg + b[1] + 2; y++) {
                        BlockState at = melee.get(new BlockPos(x, y, z));
                        check(h, at == null || at.isAir() || at.is(net.minecraft.world.level.block.Blocks.LADDER), "the way at " + x + " " + (y - mg) + " " + z + " should be free: " + at);
                    }

        // the Cathedral's shell: its pieces each inside their own box, the way in from the south door to the ambulatory and
        // down to the crypt, the vault closed over the nave, the spires' tips where the plan has them, no house on its ground
        java.util.Map<BlockPos, BlockState> church = new java.util.HashMap<>();
        java.util.List<String> pieces = new java.util.ArrayList<>(), lost = new java.util.ArrayList<>();
        CapitalSink churchSink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) lost.add(pieces.getLast() + " " + x + " " + y + " " + z);
                church.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalCathedral.parts()) {
            pieces.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(churchSink, BlockPos.ZERO, 0), 64));
        }
        int cg = 64 + CapitalCathedral.LEVEL;
        com.mechanical.Mechanical.LOGGER.info("The Cathedral: {} parts, {} blocks", pieces.size(), church.size());
        check(h, pieces.size() == 45 && pieces.getLast().equals("cathedral people") && pieces.subList(0, 33).equals(java.util.stream.Stream.concat(CapitalCathedralShape.pieces().stream().map(CapitalCathedralShape.Piece::name),
                CapitalCathedralGrounds.pieces().stream().map(CapitalCathedralGrounds.Piece::name)).toList()) && pieces.subList(33, 44).stream().allMatch(n -> n.endsWith(" furniture") || n.endsWith(" lamps")),
                "the Cathedral's parts: " + pieces);
        check(h, lost.isEmpty(), "the Cathedral's parts should build inside their boxes: " + lost.size() + ", first " + (lost.isEmpty() ? "" : lost.getFirst()));
        check(h, church.size() > 300_000 && church.size() < 450_000, "the Cathedral and its close should be some 370,000 blocks: " + church.size());
        // unwritten cells are the ground up to the plan's level there and air over it; plants and lamps' lights stop no one
        java.util.function.Predicate<BlockPos> open = q -> {
            BlockState at = church.get(q);
            return at == null ? q.getY() > 64 + CapitalPlan.PLAN.level(q.getX(), q.getZ())
                    : at.is(net.minecraft.world.level.block.Blocks.LADDER) || at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> stand = q -> !open.test(q.below()) && !(church.get(q.below()) != null && church.get(q.below()).getBlock() instanceof CapitalBlocks.PlaneBlock) && open.test(q) && open.test(q.above());
        java.util.Set<BlockPos> walked = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> walk = new java.util.ArrayDeque<>();
        BlockPos door = new BlockPos(60, cg + 2, -320);
        check(h, stand.test(door), "the steps before the Cathedral's middle door: " + church.get(door.below()));
        walked.add(door);
        walk.add(door);
        while (!walk.isEmpty()) {
            BlockPos q = walk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (n.getX() >= -16 && n.getX() <= 185 && n.getZ() >= -556 && n.getZ() <= -286 && stand.test(n) && walked.add(n)) walk.add(n);
                }
        }
        for (int[] q : new int[][] {{60, 3, -340}, {60, 3, -456}, {60, 3, -520}, {60, 3, -530}, {60, 3, -480}, {60, 4, -498}, {34, 3, -378}, {86, 3, -408}, {14, 3, -474}, {10, 3, -456}, {110, 3, -456}, {36, 3, -400}, {34, 3, -338}, {86, 3, -338}})
            check(h, walked.contains(new BlockPos(q[0], cg + q[1], q[2])), "the Cathedral's floor at " + java.util.Arrays.toString(q) + " should be reached on foot from the south door");
        check(h, walked.stream().anyMatch(q -> q.getY() == cg - 7), "the crypt should be reached on foot from the church");
        for (int x = 47; x <= 73; x++) {
            boolean closed = false;
            for (int y = cg + 43; y <= cg + 61 && !closed; y++) closed = church.get(new BlockPos(x, y, -400)) != null && !open.test(new BlockPos(x, y, -400));
            check(h, closed, "the nave's vault should be closed over x " + x);
        }
        check(h, church.get(new BlockPos(60, cg + 59, -400)) != null && !open.test(new BlockPos(60, cg + 59, -400)), "the vault's crown at +59: " + church.get(new BlockPos(60, cg + 59, -400)));
        for (int x : new int[] {36, 84})
            check(h, church.get(new BlockPos(x, cg + 135, -339)) != null && church.get(new BlockPos(x, cg + 135, -339)).is(CapitalBlocks.CATHEDRAL_FINIAL.get()), "a spire's finial at +135 over x " + x);
        check(h, church.keySet().stream().noneMatch(q -> q.getY() > cg + 135), "nothing of the Cathedral over +135");
        check(h, church.get(new BlockPos(60, cg + 2, -456)).is(CapitalBlocks.CATHEDRAL_SIGIL.get()), "the sigil under the crossing");
        check(h, walked.contains(new BlockPos(124, cg - 9, -474)) && walked.contains(new BlockPos(124, cg - 9, -438)), "the perron's two flights should lead from the east portal down to the lower graveyard");
        // the close: from the parvis to the cloister, the chapter house, the sacristy, round the chevet, and down to the lych gate and out of both gates
        for (int[] q : new int[][] {{60, 1, -300}, {3, 1, -410}, {14, 1, -400}, {-5, 1, -406}, {14, 1, -366}, {98, 3, -488}, {105, 1, -400}, {60, 1, -548}, {-12, 1, -346},
                {160, -9, -400}, {160, -9, -354}, {160, -9, -349}, {182, -9, -427}})
            check(h, walked.contains(new BlockPos(q[0], cg + q[1], q[2])), "the close at " + java.util.Arrays.toString(q) + " should be reached on foot from the south door");
        check(h, CapitalCathedral.spots().size() > 300, "the close's places for furniture: " + CapitalCathedral.spots().size());
        // the furniture: every piece of the set stands somewhere, each has its floor, wall or chain (CapitalCathedralRooms checks as it sets: nothing left out), the
        // ways are free, the floor has light, the great pieces are where the plan has them, and no unseen light is left where a piece now stands
        java.util.List<CapitalCathedralRooms.Put> puts = CapitalCathedral.furniture();
        check(h, CapitalCathedral.unfurnished().isEmpty(), "the Cathedral's furniture: " + CapitalCathedral.unfurnished().size() + " not set or dark, first " + (CapitalCathedral.unfurnished().isEmpty() ? "" : CapitalCathedral.unfurnished().getFirst()));
        java.util.Set<String> placed = new java.util.HashSet<>();
        for (CapitalCathedralRooms.Put p : puts) placed.add("castle_" + p.id());
        for (CapitalFurnitureList.Def d : CapitalFurnitureList.DEFS)
            if (d.name().startsWith("castle_cathedral_")) check(h, placed.contains(d.name()), "the Cathedral should use " + d.name());
        com.mechanical.Mechanical.LOGGER.info("The Cathedral's furniture: {} pieces of {} kinds", puts.size(), placed.size());
        check(h, puts.size() > 3000, "the Cathedral's furniture: " + puts.size());
        for (CapitalCathedralRooms.Put p : puts) {
            BlockPos q = new BlockPos(p.x(), cg + p.y(), p.z());
            check(h, church.get(q) == CapitalFurniture.of(p.id(), Direction.from2DDataValue((p.facing() + 2) % 4), p.part()), "the Cathedral's " + p.id() + " at " + q + ": " + church.get(q));
            if (p.hold() == CapitalCathedralRooms.STANDS) {
                BlockState under = church.get(q.below());
                check(h, under != null && !under.isAir() && !under.is(net.minecraft.world.level.block.Blocks.LIGHT), "nothing under the Cathedral's " + p.id() + " at " + q);
            } else if (p.hold() == CapitalCathedralRooms.LEANS) {
                BlockState behind = church.get(q.relative(Direction.from2DDataValue(p.facing() % 4)));
                check(h, behind != null && !behind.isAir() && !behind.is(net.minecraft.world.level.block.Blocks.LIGHT), "no wall behind the Cathedral's " + p.id() + " at " + q + ": " + behind);
            } else if (p.hold() == CapitalCathedralRooms.HUNG) {
                BlockState over = church.get(q.above());
                check(h, over != null && !over.isAir() && !over.is(net.minecraft.world.level.block.Blocks.LIGHT), "nothing over the Cathedral's " + p.id() + " at " + q);
            }
        }
        for (int[] b : CapitalCathedralRooms.CLEAR) // centre alley, cross alley, aisles, transept, chapel ways, crypt stairs, portals, ladders, cloister walks, doors
            for (int x = b[0]; x <= b[3]; x++)
                for (int z = b[2]; z <= b[4]; z++)
                    for (int y = cg + b[1]; y <= cg + b[1] + 1; y++) {
                        BlockState at = church.get(new BlockPos(x, y, z));
                        check(h, at == null || at.isAir() || at.is(net.minecraft.world.level.block.Blocks.LADDER) || at.is(net.minecraft.world.level.block.Blocks.LIGHT)
                                || at == CapitalFurniture.of("cathedral_ledger", at.hasProperty(CapitalBlocks.Facing.FACING) ? at.getValue(CapitalBlocks.Facing.FACING) : Direction.NORTH, at.hasProperty(CapitalFurniture.PART) ? at.getValue(CapitalFurniture.PART) : 0),
                                "the Cathedral's way at " + x + " " + (y - cg) + " " + z + " should be free: " + at);
                    }
        for (CapitalCathedralRooms.Put p : puts) // every chapel's gate: the cell left in its iron screen, and no piece on the graveyard's gravel walks
            if (p.id().equals("cathedral_grille") && p.part() == 0 && p.y() == 3) {
                boolean alongZ = p.facing() % 2 == 1;
                BlockPos q = new BlockPos(p.x(), cg + 3, p.z());
                boolean gap = false;
                for (int d = -6; d <= 6 && !gap; d++) {
                    BlockPos g = alongZ ? q.north(d) : q.east(d);
                    gap = open.test(g) && open.test(g.above()) && !open.test(g.below());
                }
                check(h, gap, "the chapel's screen at " + q + " should have its gate open");
            } else if (!p.id().equals("cathedral_kneeler") && !p.id().equals("cathedral_bier") && p.y() < 0 && p.y() > -11 && p.x() > 122 && // the kneeler before the high cross and the bier in the hut's yard stand on the gravel on purpose
                     church.get(new BlockPos(p.x(), cg + p.y() - 1, p.z())) != null)
                check(h, !church.get(new BlockPos(p.x(), cg + p.y() - 1, p.z())).is(CapitalBlocks.CATHEDRAL_GRAVEL.get()), "the graveyard's walk at " + p.x() + " " + p.z() + " should be free of " + p.id());
        check(h, church.get(new BlockPos(60, cg + 5, -506)) == CapitalFurniture.of("cathedral_altar", Direction.SOUTH, 2), "the high altar: " + church.get(new BlockPos(60, cg + 5, -506)));
        check(h, church.get(new BlockPos(51, cg + 4, -499)) == CapitalFurniture.of("cathedral_cathedra", Direction.EAST, 0), "the cathedra: " + church.get(new BlockPos(51, cg + 4, -499)));
        check(h, church.get(new BlockPos(60, cg + 13, -337)) == CapitalFurniture.of("cathedral_organ_console", Direction.NORTH, 0), "the organ's console on its gallery: " + church.get(new BlockPos(60, cg + 13, -337)));
        check(h, church.get(new BlockPos(31, cg + 65, -344)) == CapitalFurniture.of("cathedral_great_bell", Direction.NORTH, 0), "a bell in the west tower: " + church.get(new BlockPos(31, cg + 65, -344)));
        check(h, CapitalCathedral.unposted().isEmpty(), "the Cathedral's posts: " + CapitalCathedral.unposted());
        check(h, church.get(new BlockPos(60, cg + 2, -400)).is(CapitalBlocks.CATHEDRAL_CARPET.get()) && church.get(new BlockPos(60, cg + 2, -450)).is(CapitalBlocks.CATHEDRAL_INLAY.get()), "the runner and the crossing's marbles");
        check(h, CapitalCathedral.plot(60, -400) && CapitalCathedral.plot(-10, -400) && CapitalCathedral.plot(150, -420) && !CapitalCathedral.plot(-30, -400) && !CapitalCathedral.plot(60, -280), "the Cathedral's ground");
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses) {
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalCathedral.plot(q[0], q[1]) && !CapitalCathedral.skirt(q[0], q[1]), "no house on the Cathedral's ground or against the graveyard's wall: " + house.x0() + " " + house.z0());
        }

        // the Temple and its park: its pieces each inside their own box, the ways from the west gate into the circle, its court, both halls,
        // the lodge, over the bridge, out on the pavilion and to the north gate; its water closed in; the court open to the sky; no house in the park
        java.util.Map<BlockPos, BlockState> temple = new java.util.HashMap<>();
        java.util.List<String> tparts = new java.util.ArrayList<>(), tlost = new java.util.ArrayList<>();
        CapitalSink templeSink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) tlost.add(tparts.getLast() + " " + x + " " + y + " " + z);
                temple.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalTemple.parts()) {
            tparts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(templeSink, BlockPos.ZERO, 0), 64));
        }
        int tg = 64 + CapitalTemple.LEVEL, tx = CapitalTempleShape.CX, tz = CapitalTempleShape.CZ;
        com.mechanical.Mechanical.LOGGER.info("The Temple: {} parts, {} blocks, {} people", tparts.size(), temple.size(), CapitalTemple.POSTS.size());
        check(h, java.util.stream.Stream.concat(CapitalTempleShape.pieces().stream().map(CapitalTempleShape.Piece::name), CapitalTempleGrounds.pieces().stream().map(CapitalTempleGrounds.Piece::name)).toList().equals(tparts.subList(0, 12))
                && tparts.size() == 13 && tparts.getLast().equals("temple people"), "the Temple's parts: " + tparts);
        check(h, tlost.isEmpty(), "the Temple's parts should build inside their boxes: " + tlost.size() + ", first " + (tlost.isEmpty() ? "" : tlost.getFirst()));
        check(h, temple.size() > 120_000 && temple.size() < 400_000, "the Temple and its park should be some 200,000 blocks: " + temple.size());
        java.util.function.Predicate<BlockPos> topen = q -> {
            BlockState at = temple.get(q);
            return at == null ? q.getY() > tg : at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> tstand = q -> !topen.test(q.below()) && topen.test(q) && topen.test(q.above());
        java.util.Set<BlockPos> trod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> twalk = new java.util.ArrayDeque<>();
        BlockPos tgate = new BlockPos(291, tg + 1, -345);
        check(h, tstand.test(tgate), "the way in under the Temple's west gate: " + temple.get(tgate) + " over " + temple.get(tgate.below()));
        trod.add(tgate);
        twalk.add(tgate);
        while (!twalk.isEmpty()) {
            BlockPos q = twalk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalTemple.plot(n.getX(), n.getZ()) && tstand.test(n) && trod.add(n)) twalk.add(n);
                }
        }
        for (int[] q : new int[][] {{375, 2, -330}, {tx + 15, 2, tz}, {tx - 8, 1, tz + 1}, {tx, 2, -294}, {427, 2, tz - 3}, {400, 1, -432}, {385, 2, -394}, {338, 3, -362}, {322, 1, -370}, {429, 1, -368}, {405, 1, -250}, {460, 1, -318}})
            check(h, trod.contains(new BlockPos(q[0], tg + q[1], q[2])), "the Temple's ground at " + java.util.Arrays.toString(q) + " should be reached on foot from the west gate");
        check(h, trod.stream().noneMatch(q -> !CapitalTemple.plot(q.getX() + 1, q.getZ()) || !CapitalTemple.plot(q.getX() - 1, q.getZ()) || !CapitalTemple.plot(q.getX(), q.getZ() + 1) || !CapitalTemple.plot(q.getX(), q.getZ() - 1))
                || trod.stream().filter(q -> !CapitalTemple.plot(q.getX() + 1, q.getZ()) || !CapitalTemple.plot(q.getX() - 1, q.getZ()) || !CapitalTemple.plot(q.getX(), q.getZ() + 1) || !CapitalTemple.plot(q.getX(), q.getZ() - 1))
                        .allMatch(q -> CapitalTempleGrounds.gate(q.getX(), q.getZ())), "the park's wall should be crossed at its two gates only");
        int wet = 0;
        for (java.util.Map.Entry<BlockPos, BlockState> e : temple.entrySet()) { // water, and what stands in water: closed in below and on its four sides
            if (e.getValue().getFluidState().isEmpty()) continue;
            wet++;
            for (Direction d : new Direction[] {Direction.DOWN, Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST}) {
                BlockPos q = e.getKey().relative(d);
                BlockState by = temple.get(q);
                check(h, by == null ? q.getY() <= tg : !by.getFluidState().isEmpty() || by.isCollisionShapeFullBlock(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO),
                        "the Temple's water at " + e.getKey() + " should be held in toward " + d + ": " + by);
            }
        }
        check(h, wet > 900, "the Temple's pond, pools and basin: " + wet + " blocks of water");
        boolean roofed = false, sky = true;
        java.util.function.Predicate<BlockState> tbark = st -> st.is(CapitalBlocks.TEMPLE_BARK.get()) || st.is(CapitalBlocks.TEMPLE_BARK_MOSSY.get());
        for (int y = tg + 2; y <= tg + 13; y++) {
            roofed |= temple.get(new BlockPos(tx + 15, y, tz)) != null && temple.get(new BlockPos(tx + 15, y, tz)).is(CapitalBlocks.TEMPLE_ROOF_SLAB.get());
            BlockState over = temple.get(new BlockPos(tx + 6, y, tz + 5));
            sky &= over == null || over.isAir() || over.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty() || over.is(net.minecraft.tags.BlockTags.LEAVES) || tbark.test(over);
        }
        check(h, roofed && sky, "the ambulatory should be under the bronze roof and the court open to the sky: " + roofed + " " + sky);
        check(h, temple.entrySet().stream().noneMatch(e -> e.getKey().getY() > tg + 13 && !e.getValue().is(net.minecraft.tags.BlockTags.LEAVES) && !e.getValue().is(net.minecraft.tags.BlockTags.LOGS) && !tbark.test(e.getValue()) && !(e.getValue().getBlock() instanceof CapitalFurniture.Piece)), "nothing built of the Temple over +13");
        check(h, temple.get(new BlockPos(tx, tg + 10, tz)) != null && tbark.test(temple.get(new BlockPos(tx, tg + 10, tz))), "the great tree in the court: " + temple.get(new BlockPos(tx, tg + 10, tz)));
        // the great tree's wood is one piece: from its bole every cell of bark is reached over faces; its boughs reach far and high; no leaf of it far from wood
        java.util.Set<BlockPos> bark = new java.util.HashSet<>(), reached = new java.util.HashSet<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : temple.entrySet()) if (tbark.test(e.getValue())) bark.add(e.getKey());
        java.util.ArrayDeque<BlockPos> grow = new java.util.ArrayDeque<>(List.of(new BlockPos(tx, tg + 10, tz)));
        reached.add(grow.peek());
        while (!grow.isEmpty()) {
            BlockPos q = grow.poll();
            for (Direction d : Direction.values()) if (bark.contains(q.relative(d)) && reached.add(q.relative(d))) grow.add(q.relative(d));
        }
        check(h, reached.size() == bark.size() && bark.size() > 600, "the great tree's wood should be one piece, every cell joined to the bole over a face: " + reached.size() + " of " + bark.size());
        check(h, bark.stream().anyMatch(q -> Math.hypot(q.getX() - tx, q.getZ() - tz) > 15) && bark.stream().anyMatch(q -> q.getY() >= tg + 26), "its boughs should reach out over the roof and its bole up into the crown");
        check(h, temple.entrySet().stream().filter(e -> net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(e.getValue().getBlock()).getPath().startsWith("castle_temple_root")
                && Math.hypot(e.getKey().getX() - tx, e.getKey().getZ() - tz) <= 8).count() >= 10,
                "the great tree's roots should run out from its foot");
        // the bridge: a thin arch with water and air under its crown, a low kerb; the garden's gravel raked in beds
        check(h, temple.get(new BlockPos(338, tg + 2, -362)).is(CapitalBlocks.TEMPLE_DRESSED_SLAB.get()) && temple.get(new BlockPos(338, tg + 1, -362)).isAir() && temple.get(new BlockPos(338, tg + 1, -364)).isAir()
                && temple.get(new BlockPos(336, tg + 3, -362)).is(CapitalBlocks.TEMPLE_DRESSED_SLAB.get()) && temple.get(new BlockPos(336, tg + 4, -362)).isAir(),
                "the park's bridge should be a thin arch, open under its crown, its kerb half a block: " + temple.get(new BlockPos(338, tg + 2, -362)) + " " + temple.get(new BlockPos(338, tg + 1, -362)));
        check(h, temple.values().stream().filter(st -> st.is(CapitalBlocks.TEMPLE_RAKED.get())).count() > 60 && temple.get(new BlockPos(451, tg, -326)).is(CapitalBlocks.TEMPLE_MOSS.get()),
                "the moss garden's raked beds, an island of moss under the stones in them");
        check(h, temple.get(new BlockPos(tx - 8, tg, tz)).is(CapitalBlocks.TEMPLE_CHANNEL.get()) && temple.get(new BlockPos(367, tg, -340)).is(CapitalBlocks.TEMPLE_CHANNEL.get()), "the rill in its channel, in the court and in the park");
        check(h, temple.get(new BlockPos(350, tg, -357)).is(CapitalBlocks.TEMPLE_STEPPING_STONE.get()) && temple.get(new BlockPos(322, tg, -378)).is(CapitalBlocks.TEMPLE_PLANKS_SLAB.get()), "the stepping stones and the boardwalk");
        // the furniture: every piece of the set stands somewhere; each on a floor, under a ceiling or bough, or against a wall, as it is made
        java.util.function.Function<BlockState, String> tpiece = st -> {
            String id = net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath();
            return id.startsWith("castle_temple_") ? id.substring(14) : null;
        };
        java.util.function.Predicate<BlockPos> tsolid = q -> temple.get(q) == null ? q.getY() <= tg : !temple.get(q).getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        java.util.Set<String> tplaced = new java.util.TreeSet<>(), hung = java.util.Set.of("hanging_lamp", "hanging_moss"), leans = java.util.Set.of("rafter", "spout", "jar_shelf", "garden_tools", "linen_hanging");
        java.util.List<String> tbad = new java.util.ArrayList<>();
        java.util.List<int[]> tlit = new java.util.ArrayList<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : temple.entrySet()) {
            BlockState st = e.getValue();
            BlockPos q = e.getKey();
            if (st.getLightEmission() > 0) tlit.add(new int[] {q.getX(), q.getY(), q.getZ(), st.getLightEmission()});
            String id = tpiece.apply(st);
            if (id == null) continue;
            tplaced.add(id);
            BlockState below = temple.get(q.below());
            boolean ok = hung.contains(id) ? tsolid.test(q.above())
                    : leans.contains(id) ? tsolid.test(q.relative(st.getValue(CapitalBlocks.Facing.FACING).getOpposite())) || below != null && id.equals(tpiece.apply(below))
                    : id.equals("tea_set") || id.equals("finial") ? below != null : id.startsWith("root") ? tsolid.test(q.below()) || below != null && below.is(net.minecraft.world.level.block.Blocks.WATER) : tsolid.test(q.below()) || below != null && id.equals(tpiece.apply(below));
            if (!ok || !CapitalTemple.plot(q.getX(), q.getZ())) tbad.add(id + " " + q.toShortString());
        }
        check(h, tplaced.equals(java.util.Arrays.stream(CapitalTempleShape.F).map(n -> n.substring(7)).collect(java.util.stream.Collectors.toCollection(java.util.TreeSet::new))),
                "every piece of the Temple's furniture should stand somewhere: " + tplaced.size() + " of " + CapitalTempleShape.F.length + " " + tplaced);
        check(h, tbad.isEmpty(), "the Temple's furniture should each have its floor, ceiling or wall: " + tbad.size() + " " + tbad.subList(0, Math.min(12, tbad.size())));
        // nothing dark under the roofs: light of 3 or more on every floor of the circle (as the crow flies through air: lamps hang free there)
        java.util.List<String> tdark = new java.util.ArrayList<>();
        for (int x = tx - 24; x <= tx + 24; x++)
            for (int z = tz - 24; z <= tz + 24; z++) {
                double d = Math.hypot(x - tx, z - tz);
                if (d <= CapitalTempleShape.COURT || d > CapitalTempleShape.PLINTH) continue;
                int best = 0;
                for (int[] l : tlit) best = Math.max(best, l[3] - Math.abs(l[0] - x) - Math.abs(l[1] - tg - 2) - Math.abs(l[2] - z));
                if (best < 3) tdark.add(x + " " + z + " " + best);
            }
        check(h, tdark.isEmpty(), "no dark floor under the Temple's roof: " + tdark.size() + " " + tdark.subList(0, Math.min(8, tdark.size())));
        check(h, tlit.size() > 100, "the Temple's lamps and lanterns: " + tlit.size());
        // the people: nine, each at a post that is free, on a floor, in the park
        check(h, CapitalTemple.POSTS.size() == 9 && CapitalTemple.POSTS.stream().filter(s -> s.kind() == ClericKind.ELDER).count() == 1 && CapitalClericSpawns.SPOTS.isEmpty(), "the Temple's nine people, one elder, none set twice");
        for (CapitalTemple.Post s : CapitalTemple.POSTS) {
            BlockPos q = new BlockPos(s.x(), tg + s.y(), s.z());
            check(h, CapitalTemple.plot(s.x(), s.z()) && tsolid.test(q.below()) && (s.placed() || topen.test(q)) && topen.test(q.above()),
                    "the Temple's post of the " + s.kind() + " at " + q.toShortString() + ": " + temple.get(q) + " over " + temple.get(q.below()));
            BlockState faced = temple.get(q.relative(Direction.from2DDataValue((s.facing() + 2) % 4)));
            if (s.kind() != ClericKind.SHRINEKEEPER && s.kind() != ClericKind.ACOLYTE) check(h, faced != null && tpiece.apply(faced) != null, "the " + s.kind() + " at " + q.toShortString() + " should face a piece of furniture: " + faced);
        }
        check(h, CapitalTemple.plot(397, -330) && CapitalTemple.plot(320, -370) && CapitalTemple.plot(460, -300) && !CapitalTemple.plot(275, -345) && !CapitalTemple.plot(400, -445), "the Temple's ground");
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalTemple.plot(q[0], q[1]), "no house in the Temple's park: " + house.x0() + " " + house.z0());

        // the Library in its walls: its pieces each inside their own box; the ways from the forecourt through the loggia into the reading hall, up both
        // galleries and the turret to its lantern, into both wings and their upper floors, down to the strongroom, through the court and the garden to
        // its gate and into both side yards; the hall under its roof; the places kept for furniture free; light on every floor; no house on its ground
        java.util.Map<BlockPos, BlockState> library = new java.util.HashMap<>();
        java.util.List<String> lparts = new java.util.ArrayList<>(), llost = new java.util.ArrayList<>();
        CapitalSink librarySink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) llost.add(lparts.getLast() + " " + x + " " + y + " " + z);
                library.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalLibrary.parts()) {
            lparts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(librarySink, BlockPos.ZERO, 0), 64));
        }
        int lg = 64 + CapitalLibrary.LEVEL;
        com.mechanical.Mechanical.LOGGER.info("The Library: {} parts, {} blocks, {} pieces of furniture, {} people", lparts.size(), library.size(), CapitalLibrary.spots().size(), CapitalLibrary.POSTS.size());
        check(h, lparts.subList(0, 11).equals(CapitalLibrary.pieces().stream().map(CapitalLibraryShape.Piece::name).toList()) && lparts.size() == 12 && lparts.contains("library reading hall") && lparts.contains("library court")
                && lparts.getLast().equals("library people"), "the Library's parts: " + lparts);
        check(h, llost.isEmpty(), "the Library's parts should build inside their boxes: " + llost.size() + ", first " + (llost.isEmpty() ? "" : llost.getFirst()));
        check(h, library.size() > 30_000 && library.size() < 45_000, "the Library and its grounds should be some 36,000 blocks: " + library.size());
        java.util.function.Predicate<BlockPos> lopen = q -> {
            BlockState at = library.get(q);
            return at == null ? q.getY() > lg : at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> lstand = q -> !lopen.test(q.below()) && !(library.get(q.below()) != null && library.get(q.below()).getBlock() instanceof CapitalBlocks.PlaneBlock) && lopen.test(q) && lopen.test(q.above());
        java.util.Set<BlockPos> ltrod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> lwalk = new java.util.ArrayDeque<>();
        BlockPos lgate = new BlockPos(55, lg + 1, -127);
        check(h, lstand.test(lgate), "the way in from the well square to the Library's forecourt: " + library.get(lgate) + " over " + library.get(lgate.below()));
        ltrod.add(lgate);
        lwalk.add(lgate);
        while (!lwalk.isEmpty()) {
            BlockPos q = lwalk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalLibrary.plot(n.getX(), n.getZ()) && lstand.test(n) && ltrod.add(n)) lwalk.add(n);
                }
        }
        for (int[] q : new int[][] {{55, 4, -170}, {55, 10, -179}, {55, 16, -179}, {55, 10, -156}, {55, 16, -163}, {90, 34, -163}, {32, 4, -188}, {34, 4, -200}, {34, 10, -198}, {76, 4, -200}, {76, 10, -200},
                {76, 11, -195}, {76, 10, -188}, {76, -4, -200}, {55, 4, -190}, {42, 4, -195}, {55, 1, -215}, {55, 1, -227}, {18, 1, -170}, {93, 1, -170}, {25, 4, -171}, {86, 16, -171}, {27, 16, -171}})
            check(h, ltrod.contains(new BlockPos(q[0], lg + q[1], q[2])), "the Library at " + java.util.Arrays.toString(q) + " should be reached on foot from the forecourt");
        for (int x = CapitalLibraryShape.HX0 + 1; x < CapitalLibraryShape.HX1; x++) {
            boolean closed = false;
            for (int y = lg + CapitalLibraryShape.CORN; y <= lg + 36 && !closed; y++) closed = !lopen.test(new BlockPos(x, y, CapitalLibraryShape.HZC));
            check(h, closed, "the reading hall's roof should be closed over x " + x);
        }
        check(h, library.get(new BlockPos(55, lg + CapitalLibraryShape.G1, -154)) == CapitalBlocks.LIBRARY_SIGIL.get().defaultBlockState().setValue(CapitalBlocks.KindBlock.KIND, 1), "the open book over the Library's door: " + library.get(new BlockPos(55, lg + CapitalLibraryShape.G1, -154)));
        int ltop = library.entrySet().stream().filter(e -> !e.getValue().is(net.minecraft.tags.BlockTags.LEAVES) && !e.getValue().isAir()).mapToInt(e -> e.getKey().getY()).max().orElse(0) - lg;
        check(h, ltop >= 40 && ltop <= 46 && library.values().stream().anyMatch(st -> st.is(CapitalBlocks.LIBRARY_ARMILLARY.get())), "the turret's armillary should be the Library's top, some 43 up (the Cathedral's ridge is 104 over its own ground, ten higher): " + ltop);
        // the furniture: every piece stands where the shape set it, on a floor, against a wall or under something as its kind asks; every castle_library_*
        // block is used; nothing of plain blocks stands in for furniture
        java.util.List<CapitalLibraryShape.Spot> lspots = CapitalLibrary.spots();
        java.util.List<String> lbad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> lused = new java.util.HashSet<>();
        Direction[] lface = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        java.util.function.Predicate<BlockPos> lthere = q -> library.get(q) == null ? q.getY() <= lg : !library.get(q).isAir();
        for (CapitalLibraryShape.Spot sp : lspots) {
            BlockPos q = new BlockPos(sp.x(), lg + sp.y(), sp.z());
            BlockState want = CapitalFurniture.of("library_" + sp.what(), lface[sp.facing()], sp.part());
            lused.add(want.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalLibraryShape.STANDS -> lthere.test(q.below());
                case CapitalLibraryShape.LEANS -> lthere.test(q.relative(lface[sp.facing()].getOpposite()));
                case CapitalLibraryShape.HUNG -> lthere.test(q.above());
                default -> true;
            };
            if (!CapitalLibrary.plot(sp.x(), sp.z()) || library.get(q) != want || !held) lbad.add(sp.what() + " " + q.toShortString() + " " + library.get(q) + (held ? "" : " not held"));
        }
        check(h, lspots.size() > 1000 && lbad.isEmpty(), "the Library's furniture should stand as set, each piece held: " + lspots.size() + ", wrong " + lbad.size() + " " + lbad.subList(0, Math.min(8, lbad.size())));
        java.util.List<String> lunused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_library_") && !lused.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, lused.size() == 61 && lunused.isEmpty(), "every piece of the Library's furniture should be set somewhere: " + lused.size() + " kinds, unused " + lunused);
        check(h, library.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT) || st.getBlock() instanceof CapitalFurniture.Piece && !lused.contains(st.getBlock())
                && !net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(st.getBlock()).getPath().equals("castle_street_bollard")), "the Library's own furniture and real lamps only: no unseen lights, no other set's pieces");
        // light: what the lamps really give, spreading one less a block through all that is not a whole block (slabs and stairs counted as whole), is 7 or
        // more on every floor walked inside the hall, the frontispiece, the wings and the turret
        java.util.Map<BlockPos, Integer> llight = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> lglow = new java.util.ArrayDeque<>();
        int llamps = 0;
        for (java.util.Map.Entry<BlockPos, BlockState> e : library.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                llight.put(e.getKey(), e.getValue().getLightEmission());
                lglow.add(e.getKey());
                llamps++;
            }
        java.util.function.Predicate<BlockPos> lshut = q -> {
            BlockState at = library.get(q);
            return at == null ? q.getY() <= lg : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!lglow.isEmpty()) {
            BlockPos q = lglow.poll();
            int v = llight.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (lshut.test(n) || llight.getOrDefault(n, 0) >= v) continue;
                llight.put(n, v);
                lglow.add(n);
            }
        }
        java.util.List<String> ldark = new java.util.ArrayList<>();
        int lfloor = 0;
        for (BlockPos q : ltrod) {
            int x = q.getX(), z = q.getZ();
            boolean in = x > CapitalLibraryShape.HX0 && x < CapitalLibraryShape.HX1 && z > CapitalLibraryShape.HZ0 && z < CapitalLibraryShape.HZ1
                    || x > CapitalLibraryShape.PX0 && x < CapitalLibraryShape.PX1 && z >= CapitalLibraryShape.HZ1 && z < CapitalLibraryShape.PZ1
                    || (x > CapitalLibraryShape.WX0 && x < CapitalLibraryShape.WX1 || x > CapitalLibraryShape.EX0 && x < CapitalLibraryShape.EX1) && z > CapitalLibraryShape.WZ0 && z <= CapitalLibraryShape.HZ0
                    || Math.abs(x - CapitalLibraryShape.TX) <= 3 && Math.abs(z - CapitalLibraryShape.TZ) <= 3;
            if (!in || library.get(q.below()) != null && library.get(q.below()).getBlock() instanceof CapitalFurniture.Piece) continue; // not the top of a bench
            lfloor++;
            if (llight.getOrDefault(q, 0) < 7) ldark.add(q.toShortString() + " " + llight.getOrDefault(q, 0));
        }
        check(h, lfloor > 3300 && llamps > 250 && ldark.isEmpty(), "no dark floor in the Library (light 7 or more): " + lfloor + " cells, " + llamps + " lamps, dark " + ldark.size() + " " + ldark.subList(0, Math.min(8, ldark.size())));
        // the staff: fifteen posts, each its own free cell on a floor that is reached on foot, lit; none set twice by the city's table
        java.util.Set<BlockPos> lposts = new java.util.HashSet<>();
        for (CapitalLibrary.Post post : CapitalLibrary.POSTS) {
            BlockPos q = new BlockPos(post.x(), lg + post.y(), post.z());
            check(h, lposts.add(q) && ltrod.contains(q) && (llight.getOrDefault(q, 0) >= 7 || post.kind() == WorkerJob.GARDENER), "the Library's " + post.who() + " should have a free, lit post (the gardener's is out in the court) on a floor at " + q.toShortString() + ": " + library.get(q) + " over " + library.get(q.below()));
        }
        check(h, CapitalLibrary.POSTS.size() == 15 && CapitalLibrary.POSTS.stream().filter(q -> q.kind() == TownRole.LIBRARIAN).count() == 4 && CapitalLibrary.POSTS.stream().filter(q -> q.kind() == TownRole.SCHOLAR).count() == 3,
                "the Library's staff: " + CapitalLibrary.POSTS.size());
        check(h, CapitalLibrary.plot(55, -171) && CapitalLibrary.plot(55, -140) && CapitalLibrary.plot(55, -220) && CapitalLibrary.plot(18, -170) && !CapitalLibrary.plot(10, -170) && !CapitalLibrary.plot(55, -235) && !CapitalLibrary.plot(20, -220)
                && CapitalLibrary.skirt(13, -170) && !CapitalLibrary.skirt(8, -170), "the Library's ground");
        for (int x = CapitalLibraryGrounds.X0; x <= CapitalLibraryGrounds.X1; x++)
            for (int z = CapitalLibraryGrounds.Z0; z <= CapitalLibraryGrounds.Z1; z++)
                if (CapitalLibrary.plot(x, z)) check(h, CapitalPlan.PLAN.level(x, z) == CapitalLibrary.LEVEL && CapitalWays.WAYS.at(x, z) == null, "the Library's ground should be level and cross no street: " + x + " " + z);
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalLibrary.plot(q[0], q[1]) && !CapitalLibrary.skirt(q[0], q[1]), "no house on the Library's ground or against its walls: " + house.x0() + " " + house.z0());

        // the Great Square: its pieces each inside their own box; the way on foot from each of its four roads to the others, round the fountain, onto the
        // dais, to the well, through every arcade and behind every booth; every piece of furniture as set and held; lit by its own lamps; its people
        java.util.Map<BlockPos, BlockState> square = new java.util.HashMap<>();
        java.util.List<String> qparts = new java.util.ArrayList<>(), qlost = new java.util.ArrayList<>();
        CapitalSink squareSink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) qlost.add(qparts.getLast() + " " + x + " " + y + " " + z);
                square.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalSquare.parts()) {
            qparts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(squareSink, BlockPos.ZERO, 0), 64));
        }
        int qg = 64 + CapitalSquare.LEVEL;
        java.util.List<CapitalSquareShape.Spot> qspots = CapitalSquare.spots();
        com.mechanical.Mechanical.LOGGER.info("The Great Square: {} parts, {} blocks, {} pieces of furniture, {} people", qparts.size(), square.size(), qspots.size(), CapitalSquare.POSTS.size());
        check(h, qparts.size() == CapitalSquare.pieces().size() + 1 && qparts.subList(0, qparts.size() - 1).equals(CapitalSquare.pieces().stream().map(CapitalSquareShape.Piece::name).toList()) && qparts.contains("square fountain") && qparts.contains("square terrace")
                && qparts.getLast().equals("square people"), "the Great Square's parts: " + qparts);
        check(h, qlost.isEmpty(), "the Great Square's parts should build inside their boxes: " + qlost.size() + ", first " + (qlost.isEmpty() ? "" : qlost.getFirst()));
        java.util.List<String> qoff = square.entrySet().stream().filter(e -> !CapitalSquare.plot(e.getKey().getX(), e.getKey().getZ()) && !e.getValue().is(net.minecraft.tags.BlockTags.LEAVES))
                .map(e -> e.getKey().toShortString() + " " + net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(e.getValue().getBlock()).getPath()).sorted().toList();
        check(h, square.size() > 15_000 && qoff.isEmpty(), "the Great Square should be built on its own ground only (but for its trees' crowns): " + square.size() + ", off " + qoff.size() + " " + qoff.subList(0, Math.min(12, qoff.size())));
        java.util.function.Predicate<BlockPos> qopen = q -> {
            BlockState at = square.get(q);
            return at == null ? q.getY() > qg : at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> qstand = q -> !qopen.test(q.below()) && qopen.test(q) && qopen.test(q.above());
        java.util.Set<BlockPos> qtrod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> qwalk = new java.util.ArrayDeque<>();
        java.util.List<BlockPos> qwant = new java.util.ArrayList<>();
        for (int[] m : CapitalSquareGrounds.MOUTHS) qwant.add(new BlockPos(m[0] + Integer.signum(CapitalSquareShape.CX - m[0]) * 3, qg + 1, m[1] + Integer.signum(CapitalSquareShape.CZ - m[1]) * 3));
        qwant.add(new BlockPos(CapitalSquareShape.CX + 20, qg + 3, CapitalSquareShape.CZ)); // up the terrace's steps, by its east way and its north
        qwant.add(new BlockPos(CapitalSquareShape.CX, qg + 3, CapitalSquareShape.CZ - 20));
        qwant.add(new BlockPos(CapitalSquareShape.DAIS[0], qg + 2, CapitalSquareShape.DAIS[1]));
        qwant.add(new BlockPos(CapitalSquareShape.WELL[0] + 1, qg + 1, CapitalSquareShape.WELL[1]));
        Direction[] qface = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};
        for (int[] a : CapitalSquareShape.ARCADES) // under each arcade's roof
            qwant.add(new BlockPos(a[0] + a[3] * 4, qg + 1, a[1] + (1 - a[3]) * 4).relative(qface[a[4]], 2));
        for (int[] b : CapitalSquareGrounds.booths(CapitalSquare.LAND)) qwant.add(new BlockPos(b[0] + 1, qg + 1, b[1] + (b[2] == 0 ? 1 : -1)));
        qtrod.add(qwant.getFirst());
        qwalk.add(qwant.getFirst());
        while (!qwalk.isEmpty()) {
            BlockPos q = qwalk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalSquare.plot(n.getX(), n.getZ()) && qstand.test(n) && qtrod.add(n)) qwalk.add(n);
                }
        }
        for (BlockPos q : qwant) check(h, qtrod.contains(q), "the Great Square at " + q.toShortString() + " should be reached on foot from the castle road: " + square.get(q) + " over " + square.get(q.below()));
        java.util.List<String> qbad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> qused = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> qthere = q -> square.get(q) == null ? q.getY() <= qg : !square.get(q).isAir();
        for (CapitalSquareShape.Spot sp : qspots) {
            BlockPos q = new BlockPos(sp.x(), qg + sp.y(), sp.z());
            BlockState want = CapitalFurniture.of(sp.what(), qface[sp.facing()], sp.part());
            qused.add(want.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalSquareShape.STANDS -> qthere.test(q.below());
                case CapitalSquareShape.LEANS -> qthere.test(q.relative(qface[sp.facing()].getOpposite()));
                default -> true;
            };
            if (square.get(q) != want || !held) qbad.add(sp.what() + " " + q.toShortString() + " " + square.get(q) + (held ? "" : " not held"));
        }
        check(h, qspots.size() > 1000 && qbad.isEmpty(), "the Great Square's furniture should stand as set, each piece held: " + qspots.size() + ", wrong " + qbad.size() + " " + qbad.subList(0, Math.min(8, qbad.size())));
        java.util.List<String> qunused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_square_") && !e.getKey().identifier().getPath().startsWith("castle_square_shade") && !qused.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, qunused.isEmpty(), "every piece of the Great Square's furniture should be set somewhere: " + qused.size() + " kinds, unused " + qunused);
        check(h, square.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT) || st.is(net.minecraft.world.level.block.Blocks.WATER)), "real lamps and a sculpted fountain: no unseen lights, no water blocks");
        // light: what the lamps give, spreading one less a block; out of doors, so the measure is that hardly any walked cell is left black
        java.util.Map<BlockPos, Integer> qlight = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> qglow = new java.util.ArrayDeque<>();
        int qlamps = 0;
        for (java.util.Map.Entry<BlockPos, BlockState> e : square.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                qlight.put(e.getKey(), e.getValue().getLightEmission());
                qglow.add(e.getKey());
                qlamps++;
            }
        while (!qglow.isEmpty()) {
            BlockPos q = qglow.poll();
            int v = qlight.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                BlockState at = square.get(n);
                if (n.getY() > qg + 14 || (at == null ? n.getY() <= qg : at.isSolidRender()) || qlight.getOrDefault(n, 0) >= v) continue;
                qlight.put(n, v);
                qglow.add(n);
            }
        }
        long qdark = qtrod.stream().filter(q -> qlight.getOrDefault(q, 0) < 2).count();
        check(h, qtrod.size() > 11_000 && qlamps > 150 && qdark * 25 < qtrod.size(), "the Great Square by night should be lit by its lamps (under 4% of its walked ground at light 0 or 1): " + qtrod.size() + " cells, " + qlamps + " lamp blocks, dark " + qdark);
        // its people: each a post of their own on walked ground (the sellers behind their tables), none black dark
        java.util.Set<BlockPos> qposts = new java.util.HashSet<>();
        java.util.List<String> qpbad = new java.util.ArrayList<>();
        for (CapitalSquare.Post post : CapitalSquare.POSTS) {
            BlockPos q = new BlockPos(post.x(), qg + post.y(), post.z());
            if (!qposts.add(q) || !qtrod.contains(q) || qlight.getOrDefault(q, 0) < 4) qpbad.add(post.who() + " " + q.toShortString() + " light " + qlight.getOrDefault(q, 0) + (qtrod.contains(q) ? "" : " not reached"));
        }
        check(h, qpbad.isEmpty(), "the Great Square's people should each have a free, lit post: " + qpbad);
        check(h, CapitalSquare.POSTS.size() >= 30 && CapitalSquare.POSTS.stream().filter(q -> q.kind() instanceof GuardKind).count() == 6, "the Great Square's people: " + CapitalSquare.POSTS.size());
        java.util.List<String> qways = new java.util.ArrayList<>();
        for (int x = CapitalSquareShape.X0; x <= CapitalSquareShape.X1; x++)
            for (int z = CapitalSquareShape.Z0; z <= CapitalSquareShape.Z1; z++)
                if (CapitalSquare.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalSquare.LEVEL || CapitalWays.WAYS.at(x, z) != null)) qways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, qways.isEmpty(), "the Great Square's ground should be level and cross no ramp or stair: " + qways.size() + " " + qways);
        check(h, CapitalSquare.plot(-58, 132) && CapitalSquare.plot(-100, 140) && !CapitalSquare.plot(-58, 60) && !CapitalSquare.plot(40, 132), "the Great Square's ground");
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalSquare.plot(q[0], q[1]), "no house on the Great Square: " + house.x0() + " " + house.z0());

        // the Market Hall: its pieces each inside their own box; every aisle, the walk, every keeper's place and the yard reached on foot from the street;
        // every piece of furniture as set and held, every castle_market_* used; light 7 or more on every floor walked inside; its people at their posts
        java.util.Map<BlockPos, BlockState> market = new java.util.HashMap<>();
        java.util.List<String> mparts = new java.util.ArrayList<>(), mlost = new java.util.ArrayList<>();
        CapitalSink marketSink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) mlost.add(mparts.getLast() + " " + x + " " + y + " " + z);
                market.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalMarket.parts()) {
            mparts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(marketSink, BlockPos.ZERO, 0), 64));
        }
        int mkg = 64 + CapitalMarket.LEVEL;
        java.util.List<CapitalMarketShape.Spot> mspots = CapitalMarket.spots();
        com.mechanical.Mechanical.LOGGER.info("The Market Hall: {} parts, {} blocks, {} pieces of furniture, {} people", mparts.size(), market.size(), mspots.size(), CapitalMarket.POSTS.size());
        check(h, mparts.subList(0, mparts.size() - 1).equals(CapitalMarket.pieces().stream().map(CapitalMarketShape.Piece::name).toList()) && mparts.contains("market hall") && mparts.contains("market yard")
                && mparts.getLast().equals("market people"), "the Market Hall's parts: " + mparts);
        check(h, mlost.isEmpty(), "the Market Hall's parts should build inside their boxes: " + mlost.size() + ", first " + (mlost.isEmpty() ? "" : mlost.getFirst()));
        java.util.List<String> moff = market.entrySet().stream().filter(e -> !CapitalMarket.plot(e.getKey().getX(), e.getKey().getZ()) && !e.getValue().is(net.minecraft.tags.BlockTags.LEAVES))
                .map(e -> e.getKey().toShortString()).sorted().toList();
        check(h, market.size() > 15_000 && moff.isEmpty(), "the Market Hall should be built on its own ground only: " + market.size() + ", off " + moff.size() + " " + moff.subList(0, Math.min(12, moff.size())));
        java.util.function.Predicate<BlockPos> mopen = q -> {
            BlockState at = market.get(q);
            return at == null ? q.getY() > mkg : at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> mstand = q -> !mopen.test(q.below()) && mopen.test(q) && mopen.test(q.above());
        java.util.Set<BlockPos> mtrod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> mwalk = new java.util.ArrayDeque<>();
        BlockPos mstreet = new BlockPos(CapitalMarketGrounds.X0 + 2, mkg + 1, CapitalMarketShape.HZC);
        mtrod.add(mstreet);
        mwalk.add(mstreet);
        while (!mwalk.isEmpty()) {
            BlockPos q = mwalk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalMarket.plot(n.getX(), n.getZ()) && mstand.test(n) && mtrod.add(n)) mwalk.add(n);
                }
        }
        java.util.List<BlockPos> mwant = new java.util.ArrayList<>();
        for (int k = 0; k < 12; k++) { // both aisles and the walk in every bay (the tavern's tables fill the south aisle's middle in bays 9 and 10)
            mwant.add(new BlockPos(CapitalMarketShape.bay(k) + 3, mkg + 1, (CapitalMarketShape.HZ0 + CapitalMarketShape.AZ0) / 2));
            mwant.add(new BlockPos(CapitalMarketShape.bay(k) + (k == 9 || k == 10 ? 1 : 3), mkg + 1, (CapitalMarketShape.AZ1 + CapitalMarketShape.HZ1) / 2));
            mwant.add(new BlockPos(CapitalMarketShape.bay(k) + 3, mkg + 1, CapitalMarketShape.HZC));
        }
        mwant.add(new BlockPos(CapitalMarketShape.HX1 + 8, mkg + 1, CapitalMarketShape.HZC)); // the yard, the promenade, the lane
        mwant.add(new BlockPos(CapitalMarketShape.HX0 + 10, mkg + 1, CapitalMarketGrounds.Z0 + 3));
        mwant.add(new BlockPos(CapitalMarketShape.HX0 + 10, mkg + 1, CapitalMarketGrounds.Z1 - 2));
        for (BlockPos q : mwant) check(h, mtrod.contains(q), "the Market Hall at " + q.toShortString() + " should be reached on foot from the street: " + market.get(q) + " over " + market.get(q.below()));
        java.util.List<String> mbad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> mused = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> mthere = q -> market.get(q) == null ? q.getY() <= mkg : !market.get(q).isAir();
        for (CapitalMarketShape.Spot sp : mspots) {
            BlockPos q = new BlockPos(sp.x(), mkg + sp.y(), sp.z());
            BlockState want = CapitalFurniture.of(sp.what(), qface[sp.facing()], sp.part());
            mused.add(want.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalMarketShape.STANDS -> mthere.test(q.below());
                case CapitalMarketShape.LEANS -> mthere.test(q.relative(qface[sp.facing()].getOpposite()));
                case CapitalMarketShape.HUNG -> mthere.test(q.above());
                default -> true;
            };
            if (!CapitalMarket.plot(sp.x(), sp.z()) || market.get(q) != want || !held) mbad.add(sp.what() + " " + q.toShortString() + " " + market.get(q) + (held ? "" : " not held"));
        }
        check(h, mspots.size() > 700 && mbad.isEmpty(), "the Market Hall's furniture should stand as set, each piece held: " + mspots.size() + ", wrong " + mbad.size() + " " + mbad.subList(0, Math.min(8, mbad.size())));
        java.util.List<String> munused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_market_") && !mused.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, munused.isEmpty() && mused.size() == CapitalMarketShape.F_SET.length, "every piece of the Market Hall's furniture should be set somewhere: " + mused.size() + " kinds, unused " + munused);
        check(h, market.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the Market Hall's real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> mlight = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> mglow = new java.util.ArrayDeque<>();
        int mlamps = 0;
        for (java.util.Map.Entry<BlockPos, BlockState> e : market.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                mlight.put(e.getKey(), e.getValue().getLightEmission());
                mglow.add(e.getKey());
                mlamps++;
            }
        java.util.function.Predicate<BlockPos> mshut = q -> {
            BlockState at = market.get(q);
            return at == null ? q.getY() <= mkg : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!mglow.isEmpty()) {
            BlockPos q = mglow.poll();
            int v = mlight.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (mshut.test(n) || mlight.getOrDefault(n, 0) >= v) continue;
                mlight.put(n, v);
                mglow.add(n);
            }
        }
        java.util.List<String> mdark = new java.util.ArrayList<>();
        int mfloor = 0;
        for (BlockPos q : mtrod) {
            int x = q.getX(), z = q.getZ();
            if (x <= CapitalMarketShape.HX0 || x >= CapitalMarketShape.HX1 || z <= CapitalMarketShape.HZ0 || z >= CapitalMarketShape.HZ1
                    || market.get(q.below()) != null && market.get(q.below()).getBlock() instanceof CapitalFurniture.Piece) continue; // indoors, not the top of a bench
            mfloor++;
            if (mlight.getOrDefault(q, 0) < 7) mdark.add(q.toShortString() + " " + mlight.getOrDefault(q, 0));
        }
        check(h, mfloor > 1200 && mlamps > 120 && mdark.isEmpty(), "no dark floor in the Market Hall (light 7 or more): " + mfloor + " cells, " + mlamps + " lamps, dark " + mdark.size() + " " + mdark.subList(0, Math.min(8, mdark.size())));
        java.util.Set<BlockPos> mposts = new java.util.HashSet<>();
        java.util.List<String> mpbad = new java.util.ArrayList<>();
        for (CapitalMarket.Post post : CapitalMarket.POSTS) {
            BlockPos q = new BlockPos(post.x(), mkg + post.y(), post.z());
            if (!mposts.add(q) || !mtrod.contains(q) || mlight.getOrDefault(q, 0) < 4) mpbad.add(post.who() + " " + q.toShortString() + " light " + mlight.getOrDefault(q, 0) + (mtrod.contains(q) ? "" : " not reached"));
        }
        check(h, mpbad.isEmpty() && CapitalMarket.POSTS.size() >= 24, "the Market Hall's people should each have a free, lit post: " + CapitalMarket.POSTS.size() + " " + mpbad);
        java.util.List<String> mways = new java.util.ArrayList<>();
        for (int x = CapitalMarketGrounds.X0; x <= CapitalMarketGrounds.X1; x++)
            for (int z = CapitalMarketGrounds.Z0; z <= CapitalMarketGrounds.Z1; z++)
                if (CapitalMarket.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalMarket.LEVEL || CapitalWays.WAYS.at(x, z) != null)) mways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, mways.isEmpty(), "the Market Hall's ground should be level and cross no ramp or stair: " + mways.size() + " " + mways.subList(0, Math.min(12, mways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalMarket.plot(q[0], q[1]) && !CapitalMarket.skirt(q[0], q[1]), "no house on the Market Hall's ground or against it: " + house.x0() + " " + house.z0());

        // the Craft Streets: pieces inside their boxes; both ends of Craft Street, both lanes and every workshop floor reached on foot; every piece of
        // furniture as set and held, every castle_craft_* used; light 7 or more on every workshop floor; its people at their posts, each once
        java.util.Map<BlockPos, BlockState> crafts = new java.util.HashMap<>();
        java.util.List<String> kparts = new java.util.ArrayList<>(), klost = new java.util.ArrayList<>();
        CapitalSink craftsSink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) klost.add(kparts.getLast() + " " + x + " " + y + " " + z);
                crafts.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalCrafts.parts()) {
            kparts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(craftsSink, BlockPos.ZERO, 0), 64));
        }
        int kg = 64 + CapitalCrafts.LEVEL;
        java.util.List<CapitalCraftsShape.Spot> kspots = CapitalCrafts.spots();
        com.mechanical.Mechanical.LOGGER.info("The Craft Streets: {} parts, {} blocks, {} pieces of furniture, {} people", kparts.size(), crafts.size(), kspots.size(), CapitalCrafts.POSTS.size());
        check(h, kparts.subList(0, kparts.size() - 1).equals(CapitalCrafts.pieces().stream().map(CapitalCraftsShape.Piece::name).toList()) && kparts.contains("crafts blacksmith") && kparts.contains("crafts guild hall")
                && kparts.getLast().equals("crafts people"), "the Craft Streets' parts: " + kparts);
        check(h, klost.isEmpty(), "the Craft Streets' parts should build inside their boxes: " + klost.size() + ", first " + (klost.isEmpty() ? "" : klost.getFirst()));
        java.util.List<String> koff = crafts.keySet().stream().filter(q -> !CapitalCrafts.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, crafts.size() > 20_000 && koff.isEmpty(), "the Craft Streets should be built on their own ground only: " + crafts.size() + ", off " + koff.size() + " " + koff.subList(0, Math.min(12, koff.size())));
        java.util.function.Predicate<BlockPos> kopen = q -> {
            BlockState at = crafts.get(q);
            return at == null ? q.getY() > kg : at.getBlock() instanceof net.minecraft.world.level.block.DoorBlock || at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> kstand = q -> !kopen.test(q.below()) && kopen.test(q) && kopen.test(q.above());
        java.util.Set<BlockPos> ktrod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> kwalk = new java.util.ArrayDeque<>();
        BlockPos kstreet = new BlockPos(-320, kg + 1, (CapitalCraftsShape.RZ0 + CapitalCraftsShape.RZ1) / 2);
        ktrod.add(kstreet);
        kwalk.add(kstreet);
        while (!kwalk.isEmpty()) {
            BlockPos q = kwalk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalCrafts.plot(n.getX(), n.getZ()) && kstand.test(n) && ktrod.add(n)) kwalk.add(n);
                }
        }
        java.util.List<BlockPos> kwant = new java.util.ArrayList<>(java.util.List.of(new BlockPos(CapitalCraftsGrounds.X1 - 1, kg + 1, 269), new BlockPos(CapitalCraftsGrounds.HX0, kg + 1, 269),
                new BlockPos(-336, kg + 1, CapitalCraftsGrounds.NZ0), new BlockPos(-336, kg + 1, CapitalCraftsGrounds.SZ1), new BlockPos(CapitalCraftsShape.GX - 3, kg + 1, 269)));
        java.util.List<BlockPos> kfloors = new java.util.ArrayList<>();
        for (CapitalCraftsShape.House hs : CapitalCraftsShape.HOUSES)
            for (int lx = 1; lx < hs.w() - 1; lx++)
                for (int lz = 1; lz < CapitalCraftsShape.D - 1; lz++) {
                    int[] p = CapitalCraftsShape.at(hs, lx, lz);
                    BlockPos q = new BlockPos(p[0], kg + 1, p[1]);
                    if (kstand.test(q)) kfloors.add(q);
                }
        kwant.addAll(kfloors);
        java.util.List<String> kcut = kwant.stream().filter(q -> !ktrod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, kfloors.size() > 400 && kcut.isEmpty(), "the Craft Streets, both lanes and every workshop floor should be reached on foot: " + kfloors.size() + " floor cells, cut off " + kcut.size() + " " + kcut.subList(0, Math.min(8, kcut.size())));
        java.util.List<String> kbad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> kused = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> kthere = q -> crafts.get(q) == null ? q.getY() <= kg : !crafts.get(q).isAir();
        for (CapitalCraftsShape.Spot sp : kspots) {
            BlockPos q = new BlockPos(sp.x(), kg + sp.y(), sp.z());
            BlockState want = CapitalFurniture.of(sp.what(), qface[sp.facing()], sp.part());
            kused.add(want.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalCraftsShape.STANDS -> kthere.test(q.below());
                case CapitalCraftsShape.LEANS -> kthere.test(q.relative(qface[sp.facing()].getOpposite()));
                case CapitalCraftsShape.HUNG -> kthere.test(q.above());
                default -> true;
            };
            if (!CapitalCrafts.plot(sp.x(), sp.z()) || crafts.get(q) != want || !held) kbad.add(sp.what() + " " + q.toShortString() + " " + crafts.get(q) + (held ? "" : " not held"));
        }
        check(h, kspots.size() > 400 && kbad.isEmpty(), "the Craft Streets' furniture should stand as set, each piece held: " + kspots.size() + ", wrong " + kbad.size() + " " + kbad.subList(0, Math.min(8, kbad.size())));
        java.util.List<String> kunused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_craft_") && !kused.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, kunused.isEmpty() && kused.size() == CapitalCraftsShape.F_SET.length, "every piece of the Craft Streets' furniture should be set somewhere: " + kused.size() + " kinds, unused " + kunused);
        check(h, crafts.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the Craft Streets' real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> klight = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> kglow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : crafts.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                klight.put(e.getKey(), e.getValue().getLightEmission());
                kglow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> kshut = q -> {
            BlockState at = crafts.get(q);
            return at == null ? q.getY() <= kg : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!kglow.isEmpty()) {
            BlockPos q = kglow.poll();
            int v = klight.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (kshut.test(n) || klight.getOrDefault(n, 0) >= v) continue;
                klight.put(n, v);
                kglow.add(n);
            }
        }
        java.util.List<String> kdark = kfloors.stream().filter(q -> klight.getOrDefault(q, 0) < 7).map(q -> q.toShortString() + " " + klight.getOrDefault(q, 0)).toList();
        check(h, kdark.isEmpty(), "no dark workshop floor in the Craft Streets (light 7 or more): " + kfloors.size() + " cells, dark " + kdark.size() + " " + kdark.subList(0, Math.min(8, kdark.size())));
        java.util.Set<BlockPos> kposts = new java.util.HashSet<>();
        java.util.List<String> kpbad = new java.util.ArrayList<>();
        for (CapitalCrafts.Post post : CapitalCrafts.POSTS) {
            BlockPos q = new BlockPos(post.x(), kg + post.y(), post.z());
            if (!kposts.add(q) || !ktrod.contains(q) || klight.getOrDefault(q, 0) < 4) kpbad.add(post.who() + " " + q.toShortString() + " light " + klight.getOrDefault(q, 0) + (ktrod.contains(q) ? "" : " not reached"));
        }
        check(h, kpbad.isEmpty() && CapitalCrafts.POSTS.size() >= 30, "the Craft Streets' people should each have a free, lit post: " + CapitalCrafts.POSTS.size() + " " + kpbad);
        java.util.List<String> kways = new java.util.ArrayList<>();
        for (int x = CapitalCraftsGrounds.X0; x <= CapitalCraftsGrounds.X1; x++)
            for (int z = CapitalCraftsGrounds.NZ0; z <= CapitalCraftsGrounds.SZ1; z++)
                if (CapitalCrafts.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalCrafts.LEVEL || CapitalWays.WAYS.at(x, z) != null)) kways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, kways.isEmpty(), "the Craft Streets' ground should be level and cross no ramp or stair: " + kways.size() + " " + kways.subList(0, Math.min(12, kways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalCrafts.plot(q[0], q[1]) && !CapitalCrafts.skirt(q[0], q[1]), "no house on the Craft Streets' ground or against it: " + house.x0() + " " + house.z0());

        eastMarket(h);
        inns(h);
        barracks(h);
        prison(h);
        stables(h);
        nobles(h);
        slum(h);
        forecourt(h);
        catacombs(h);
        sewers(h);

        // the Bank: pieces inside their boxes; every room from the street to the vault reached on foot; every piece of furniture as set and held, every
        // castle_bank_* used; light 7 or more on every floor of the house, the vault's too; its people at their posts, each once
        java.util.Map<BlockPos, BlockState> bank = new java.util.HashMap<>();
        java.util.List<String> bparts = new java.util.ArrayList<>(), blost = new java.util.ArrayList<>();
        CapitalSink bankSink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) blost.add(bparts.getLast() + " " + x + " " + y + " " + z);
                bank.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalBank.parts()) {
            bparts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(bankSink, BlockPos.ZERO, 0), 64));
        }
        int bg = 64 + CapitalBank.LEVEL;
        java.util.List<CapitalBankShape.Spot> bspots = CapitalBank.spots();
        com.mechanical.Mechanical.LOGGER.info("The Bank: {} parts, {} blocks, {} pieces of furniture, {} people", bparts.size(), bank.size(), bspots.size(), CapitalBank.POSTS.size());
        check(h, bparts.subList(0, bparts.size() - 1).equals(CapitalBank.pieces().stream().map(CapitalBankShape.Piece::name).toList()) && bparts.contains("bank vault") && bparts.contains("bank hall")
                && bparts.getLast().equals("bank people"), "the Bank's parts: " + bparts);
        check(h, blost.isEmpty(), "the Bank's parts should build inside their boxes: " + blost.size() + ", first " + (blost.isEmpty() ? "" : blost.getFirst()));
        java.util.List<String> boff = bank.keySet().stream().filter(q -> !CapitalBank.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, bank.size() > 12_000 && boff.isEmpty(), "the Bank should be built on its own ground only: " + bank.size() + ", off " + boff.size() + " " + boff.subList(0, Math.min(12, boff.size())));
        java.util.function.Predicate<BlockPos> bopen = q -> {
            BlockState at = bank.get(q);
            return at == null ? q.getY() > bg : at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> bstand = q -> !bopen.test(q.below()) && bopen.test(q) && bopen.test(q.above());
        java.util.Set<BlockPos> btrod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> bwalk = new java.util.ArrayDeque<>();
        BlockPos bstreet = new BlockPos(CapitalBankGrounds.east(CapitalBankShape.ZC), bg + 1, CapitalBankShape.ZC);
        btrod.add(bstreet);
        bwalk.add(bstreet);
        while (!bwalk.isEmpty()) {
            BlockPos q = bwalk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalBank.plot(n.getX(), n.getZ()) && bstand.test(n) && btrod.add(n)) bwalk.add(n);
                }
        }
        int fl = bg + CapitalBankShape.FL + 1, up = bg + CapitalBankShape.UP + 1, vf = bg + CapitalBankShape.VF + 1;
        java.util.List<BlockPos> bwant = new java.util.ArrayList<>(java.util.List.of( // a cell in every room: the hall, the exchange, the guard room, the counting room, the guards' room, the stair hall,
                new BlockPos(-139, fl, 62), new BlockPos(-139, fl, 50), new BlockPos(-133, fl, 50), new BlockPos(-140, fl, 73), new BlockPos(-150, fl, 50), new BlockPos(-151, fl, 60), // the receiving room;
                new BlockPos(-151, fl, 74), new BlockPos(-138, up, 53), new BlockPos(-151, up, 50), new BlockPos(-150, up, 62), new BlockPos(-151, up, 73), new BlockPos(-145, up, 73), // the records room and its
                new BlockPos(-138, up, 71), new BlockPos(-151, vf, 52), new BlockPos(-144, vf, 51), new BlockPos(-137, vf, 50), new BlockPos(-137, vf, 54), // annex, the boardroom, the director's rooms; the vault's
                new BlockPos(CapitalBankShape.PX0, fl, CapitalBankShape.ZC), new BlockPos(-145, bg + 1, 80)));
        java.util.List<BlockPos> bfloors = new java.util.ArrayList<>();
        for (int x = CapitalBankShape.X0 + 1; x < CapitalBankShape.X1; x++)
            for (int z = CapitalBankShape.Z0 + 1; z < CapitalBankShape.Z1; z++)
                for (int y = vf; y < bg + CapitalBankShape.TOP; y++) {
                    BlockPos q = new BlockPos(x, y, z);
                    if (bstand.test(q) && !(bank.get(q.below()) != null && bank.get(q.below()).getBlock() instanceof CapitalFurniture.Piece)) bfloors.add(q);
                }
        bwant.addAll(bfloors);
        java.util.List<String> bcut = bwant.stream().filter(q -> !btrod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, bfloors.size() > 800 && bcut.isEmpty(), "every room of the Bank, the vault too, should be reached on foot from the street: " + bfloors.size() + " floor cells, cut off " + bcut.size() + " " + bcut.subList(0, Math.min(8, bcut.size())));
        java.util.List<String> bbad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> bused = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> bthere = q -> bank.get(q) == null ? q.getY() <= bg : !bank.get(q).isAir();
        for (CapitalBankShape.Spot sp : bspots) {
            BlockPos q = new BlockPos(sp.x(), bg + sp.y(), sp.z());
            BlockState want = CapitalFurniture.of(sp.what(), qface[sp.facing()], sp.part());
            bused.add(want.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalBankShape.STANDS -> bthere.test(q.below());
                case CapitalBankShape.LEANS -> bthere.test(q.relative(qface[sp.facing()].getOpposite()));
                case CapitalBankShape.HUNG -> bthere.test(q.above());
                default -> true;
            };
            if (!CapitalBank.plot(sp.x(), sp.z()) || bank.get(q) != want || !held) bbad.add(sp.what() + " " + q.toShortString() + " " + bank.get(q) + (held ? "" : " not held"));
        }
        check(h, bspots.size() > 500 && bbad.isEmpty(), "the Bank's furniture should stand as set, each piece held: " + bspots.size() + ", wrong " + bbad.size() + " " + bbad.subList(0, Math.min(8, bbad.size())));
        java.util.List<String> bunused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_bank_") && !bused.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, bunused.isEmpty() && bused.size() == CapitalBankShape.F_SET.length, "every piece of the Bank's furniture should be set somewhere: " + bused.size() + " kinds, unused " + bunused);
        check(h, bank.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the Bank's real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> blight = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> bglow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : bank.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                blight.put(e.getKey(), e.getValue().getLightEmission());
                bglow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> bshut = q -> {
            BlockState at = bank.get(q);
            return at == null ? q.getY() <= bg : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!bglow.isEmpty()) {
            BlockPos q = bglow.poll();
            int v = blight.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (bshut.test(n) || blight.getOrDefault(n, 0) >= v) continue;
                blight.put(n, v);
                bglow.add(n);
            }
        }
        java.util.List<String> bdark = bfloors.stream().filter(q -> blight.getOrDefault(q, 0) < 7).map(q -> q.toShortString() + " " + blight.getOrDefault(q, 0)).toList();
        check(h, bdark.isEmpty() && bfloors.stream().anyMatch(q -> q.getY() == vf), "no dark floor in the Bank, the vault's included (light 7 or more): " + bfloors.size() + " cells, dark " + bdark.size() + " " + bdark.subList(0, Math.min(8, bdark.size())));
        java.util.Set<BlockPos> bposts = new java.util.HashSet<>();
        java.util.List<String> bpbad = new java.util.ArrayList<>();
        for (CapitalBank.Post post : CapitalBank.POSTS) {
            BlockPos q = new BlockPos(post.x(), bg + post.y(), post.z());
            if (!bposts.add(q) || !btrod.contains(q) || blight.getOrDefault(q, 0) < 4) bpbad.add(post.who() + " " + q.toShortString() + " light " + blight.getOrDefault(q, 0) + (btrod.contains(q) ? "" : " not reached"));
        }
        check(h, bpbad.isEmpty() && CapitalBank.POSTS.size() >= 15, "the Bank's people should each have a free, lit post: " + CapitalBank.POSTS.size() + " " + bpbad);
        java.util.List<String> bways = new java.util.ArrayList<>();
        for (int x = CapitalBankGrounds.GX0; x <= -99; x++)
            for (int z = CapitalBankGrounds.GZ0; z <= CapitalBankGrounds.GZ1; z++)
                if (CapitalBank.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalBank.LEVEL || CapitalWays.WAYS.at(x, z) != null)) bways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, bways.isEmpty(), "the Bank's ground should be level and cross no ramp or stair: " + bways.size() + " " + bways.subList(0, Math.min(12, bways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalBank.plot(q[0], q[1]) && !CapitalBank.skirt(q[0], q[1]), "no house on the Bank's ground or against it: " + house.x0() + " " + house.z0());

        // the Order Hall: pieces inside their boxes, on its own ground; every booth and room reached on foot from the forecourt; every piece of furniture as set
        // and held, every castle_order_* used; light 7 or more on every floor of the house; its people at their posts, each once
        java.util.Map<BlockPos, BlockState> ord = new java.util.HashMap<>();
        java.util.List<String> oparts = new java.util.ArrayList<>(), olost = new java.util.ArrayList<>();
        CapitalSink ordSink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) olost.add(oparts.getLast() + " " + x + " " + y + " " + z);
                ord.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalOrders.parts()) {
            oparts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(ordSink, BlockPos.ZERO, 0), 64));
        }
        int og = 64 + CapitalOrders.LEVEL;
        java.util.List<CapitalOrdersShape.Spot> ospots = CapitalOrders.spots();
        com.mechanical.Mechanical.LOGGER.info("The Order Hall: {} parts, {} blocks, {} pieces of furniture, {} people", oparts.size(), ord.size(), ospots.size(), CapitalOrders.POSTS.size());
        check(h, oparts.subList(0, oparts.size() - 1).equals(CapitalOrders.pieces().stream().map(CapitalOrdersShape.Piece::name).toList()) && oparts.contains("order booths")
                && oparts.contains("order hall") && oparts.getLast().equals("order people"), "the Order Hall's parts: " + oparts);
        check(h, olost.isEmpty(), "the Order Hall's parts should build inside their boxes: " + olost.size() + ", first " + (olost.isEmpty() ? "" : olost.getFirst()));
        java.util.List<String> ooff = ord.keySet().stream().filter(q -> !CapitalOrders.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, ord.size() > 6_000 && ooff.isEmpty(), "the Order Hall should be built on its own ground only: " + ord.size() + ", off " + ooff.size() + " " + ooff.subList(0, Math.min(12, ooff.size())));
        java.util.function.Predicate<BlockPos> oopen = q -> {
            BlockState at = ord.get(q);
            return at == null ? q.getY() > og : at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> ostand = q -> !oopen.test(q.below()) && oopen.test(q) && oopen.test(q.above());
        java.util.Set<BlockPos> otrod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> owalk = new java.util.ArrayDeque<>();
        BlockPos ofore = new BlockPos(CapitalOrdersShape.XC, og + 1, 170);
        otrod.add(ofore);
        owalk.add(ofore);
        while (!owalk.isEmpty()) {
            BlockPos q = owalk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalOrders.plot(n.getX(), n.getZ()) && ostand.test(n) && otrod.add(n)) owalk.add(n);
                }
        }
        int ofl = og + CapitalOrdersShape.FL + 1, ogf = og + CapitalOrdersShape.GF + 1;
        java.util.List<BlockPos> owant = new java.util.ArrayList<>(java.util.List.of( // the office, the store, the couriers' room, the gallery, the yard
                new BlockPos(-125, ofl, 200), new BlockPos(-117, ofl, 201), new BlockPos(-109, ofl, 201), new BlockPos(-118, ogf, 200), new BlockPos(-100, og + 1, 192)));
        for (CapitalOrders.Post post : CapitalOrders.POSTS)
            if (post.kind() == TownRole.ORDERCLERK) owant.add(new BlockPos(post.x(), og + post.y(), post.z())); // every booth, at its clerk's cell
        java.util.List<String> ocut = owant.stream().filter(q -> !otrod.contains(q)).map(BlockPos::toShortString).toList();
        check(h, ocut.isEmpty(), "every booth and room of the Order Hall should be reached on foot from the forecourt: cut off " + ocut);
        java.util.List<BlockPos> ofloors = new java.util.ArrayList<>();
        for (int x = CapitalOrdersShape.X0 + 1; x < CapitalOrdersShape.X1; x++)
            for (int z = CapitalOrdersShape.Z0 + 1; z < CapitalOrdersShape.Z1; z++)
                for (int y = ofl; y <= og + CapitalOrdersShape.PLATE; y++) {
                    BlockPos q = new BlockPos(x, y, z);
                    if (ostand.test(q) && !(ord.get(q.below()) != null && ord.get(q.below()).getBlock() instanceof CapitalFurniture.Piece)) ofloors.add(q);
                }
        java.util.List<String> obad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> oused = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> othere = q -> ord.get(q) == null ? q.getY() <= og : !ord.get(q).isAir();
        for (CapitalOrdersShape.Spot sp : ospots) {
            BlockPos q = new BlockPos(sp.x(), og + sp.y(), sp.z());
            BlockState want = CapitalFurniture.of(sp.what(), qface[sp.facing()], sp.part());
            oused.add(want.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalOrdersShape.STANDS -> othere.test(q.below());
                case CapitalOrdersShape.LEANS -> othere.test(q.relative(qface[sp.facing()].getOpposite()));
                case CapitalOrdersShape.HUNG -> othere.test(q.above());
                default -> true;
            };
            if (!CapitalOrders.plot(sp.x(), sp.z()) || ord.get(q) != want || !held) obad.add(sp.what() + " " + q.toShortString() + " " + ord.get(q) + (held ? "" : " not held"));
        }
        check(h, ospots.size() > 400 && obad.isEmpty(), "the Order Hall's furniture should stand as set, each piece held: " + ospots.size() + ", wrong " + obad.size() + " " + obad.subList(0, Math.min(8, obad.size())));
        java.util.List<String> ounused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_order_") && !oused.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, ounused.isEmpty() && oused.size() == CapitalOrdersShape.F_SET.length, "every piece of the Order Hall's furniture should be set somewhere: " + oused.size() + " kinds, unused " + ounused);
        check(h, ord.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the Order Hall's real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> olight = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> oglow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : ord.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                olight.put(e.getKey(), e.getValue().getLightEmission());
                oglow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> oshut = q -> {
            BlockState at = ord.get(q);
            return at == null ? q.getY() <= og : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!oglow.isEmpty()) {
            BlockPos q = oglow.poll();
            int v = olight.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (oshut.test(n) || olight.getOrDefault(n, 0) >= v) continue;
                olight.put(n, v);
                oglow.add(n);
            }
        }
        java.util.List<String> odark = ofloors.stream().filter(q -> olight.getOrDefault(q, 0) < 7).map(q -> q.toShortString() + " " + olight.getOrDefault(q, 0)).toList();
        check(h, ofloors.size() > 400 && odark.isEmpty() && ofloors.stream().anyMatch(q -> q.getY() == ogf), "no dark floor in the Order Hall, the gallery's included (light 7 or more): " + ofloors.size() + " cells, dark " + odark.size() + " " + odark.subList(0, Math.min(8, odark.size())));
        java.util.Set<BlockPos> oposts = new java.util.HashSet<>();
        java.util.List<String> opbad = new java.util.ArrayList<>();
        for (CapitalOrders.Post post : CapitalOrders.POSTS) {
            BlockPos q = new BlockPos(post.x(), og + post.y(), post.z());
            if (!oposts.add(q) || !otrod.contains(q) || olight.getOrDefault(q, 0) < 4) opbad.add(post.who() + " " + q.toShortString() + " light " + olight.getOrDefault(q, 0) + (otrod.contains(q) ? "" : " not reached"));
        }
        check(h, opbad.isEmpty() && CapitalOrders.POSTS.size() >= 18, "the Order Hall's people should each have a free, lit post: " + CapitalOrders.POSTS.size() + " " + opbad);
        java.util.List<String> oways = new java.util.ArrayList<>();
        for (int x = CapitalOrdersGrounds.GX0; x <= CapitalOrdersGrounds.GX1; x++)
            for (int z = CapitalOrdersGrounds.GZ0; z <= CapitalOrdersGrounds.GZ1; z++)
                if (CapitalOrders.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalOrders.LEVEL || CapitalWays.WAYS.at(x, z) != null)) oways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, oways.isEmpty(), "the Order Hall's ground should be level and cross no ramp or stair: " + oways.size() + " " + oways.subList(0, Math.min(12, oways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalOrders.plot(q[0], q[1]) && !CapitalOrders.skirt(q[0], q[1]), "no house on the Order Hall's ground or against it: " + house.x0() + " " + house.z0());

        // the Arena: its parts in order, each inside its box, on its own ground only; walked from the forecourt to the sand, every tier, the royal box, every room and the upper ring;
        // its furniture as set and held, every castle_arena_* used; light 7 or more on every roofed floor; its people at their posts, each once
        java.util.Map<BlockPos, BlockState> arn = new java.util.HashMap<>();
        java.util.List<String> aparts = new java.util.ArrayList<>(), alost = new java.util.ArrayList<>();
        CapitalSink arSink = new CapitalSink() {
            @Override
            public void set(int x, int y, int z, BlockState s, CapitalSink.When when) {
                if (x < box[0] || x > box[2] || z < box[1] || z > box[3]) alost.add(aparts.getLast() + " " + x + " " + y + " " + z);
                arn.put(new BlockPos(x, y, z), s);
            }

            @Override
            public void op(int x0, int z0, int x1, int z1, CapitalSink.Op op) {}
        };
        for (CapitalCastle.Part part : CapitalArena.parts()) {
            aparts.add(part.name());
            System.arraycopy(new int[] {part.x0(), part.z0(), part.x1(), part.z1()}, 0, box, 0, 4);
            part.build().accept(new CapitalCastle(new CapitalWall(arSink, BlockPos.ZERO, 0), 64));
        }
        int ag = 64 + CapitalArena.LEVEL;
        java.util.List<CapitalArenaShape.Spot> aspots = CapitalArena.spots();
        com.mechanical.Mechanical.LOGGER.info("The Arena: {} parts, {} blocks, {} pieces of furniture, {} people", aparts.size(), arn.size(), aspots.size(), CapitalArena.POSTS.size());
        check(h, aparts.subList(0, aparts.size() - 1).equals(CapitalArena.pieces().stream().map(CapitalArenaShape.Piece::name).toList()) && aparts.contains("arena stands")
                && aparts.contains("arena royal box") && aparts.getLast().equals("arena people"), "the Arena's parts: " + aparts);
        check(h, alost.isEmpty(), "the Arena's parts should build inside their boxes: " + alost.size() + ", first " + (alost.isEmpty() ? "" : alost.getFirst()));
        java.util.List<String> aoff = arn.keySet().stream().filter(q -> !CapitalArena.plot(q.getX(), q.getZ())).map(BlockPos::toShortString).sorted().toList();
        check(h, arn.size() > 60_000 && aoff.isEmpty(), "the Arena should be built on its own ground only: " + arn.size() + ", off " + aoff.size() + " " + aoff.subList(0, Math.min(12, aoff.size())));
        java.util.function.Predicate<BlockPos> aopen = q -> {
            BlockState at = arn.get(q);
            return at == null ? q.getY() > ag : at.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
        };
        java.util.function.Predicate<BlockPos> astand = q -> !aopen.test(q.below()) && aopen.test(q) && aopen.test(q.above());
        java.util.Set<BlockPos> atrod = new java.util.HashSet<>();
        java.util.ArrayDeque<BlockPos> awalk = new java.util.ArrayDeque<>();
        BlockPos afore = new BlockPos(-365, ag + 1, 244);
        atrod.add(afore);
        awalk.add(afore);
        while (!awalk.isEmpty()) {
            BlockPos q = awalk.poll();
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = -1; dy <= 1; dy++) {
                    BlockPos n = q.relative(d).above(dy);
                    if (CapitalArena.plot(n.getX(), n.getZ()) && astand.test(n) && (dy != 1 || aopen.test(q.above(2))) && (dy != -1 || aopen.test(n.above(2))) && atrod.add(n)) awalk.add(n);
                }
        }
        int[][] awant = {{-425, 1, 245}, {-392, 1, 244}, {-454, 8, 244}, {-459, 8, 244}, {-433, 1, 213}, {-418, 1, 213}, {-431, 1, 274}, {-418, 1, 275}, {-425, 1, 210}, {-425, 1, 280}, // sand, royal box, back hall, rooms, passages
                {-466, 8, 245}, {-385, 8, 245}, {-425, 8, 205}, {-474, 1, 245}, {-425, 1, 190}, {-425, 1, 298}}; // the upper ring, the court, the yards
        java.util.List<String> acut = new java.util.ArrayList<>();
        for (int[] w : awant)
            if (!atrod.contains(new BlockPos(w[0], ag + w[1], w[2]))) acut.add(w[0] + " " + w[1] + " " + w[2]);
        for (int k = 1; k <= 8; k++) { // every tier, somewhere
            final int kk = k;
            if (atrod.stream().noneMatch(q -> CapitalArenaShape.tier(CapitalArenaShape.rc(q.getX(), q.getZ())) == kk && CapitalArenaShape.rc(q.getX(), q.getZ()) < CapitalArenaShape.WALL_IN && q.getY() >= ag + 5 + kk && q.getY() <= ag + 7 + kk))
                acut.add("tier " + k);
        }
        check(h, acut.isEmpty(), "the sand, every tier, the royal box and every room of the Arena should be reached on foot from the forecourt: cut off " + acut);
        java.util.List<String> abad = new java.util.ArrayList<>();
        java.util.Set<net.minecraft.world.level.block.Block> aused = new java.util.HashSet<>();
        java.util.function.Predicate<BlockPos> athere = q -> arn.get(q) == null ? q.getY() <= ag : !arn.get(q).isAir();
        for (CapitalArenaShape.Spot sp : aspots) {
            BlockPos q = new BlockPos(sp.x(), ag + sp.y(), sp.z());
            BlockState want = CapitalFurniture.of(sp.what(), qface[sp.facing()], sp.part());
            aused.add(want.getBlock());
            boolean held = switch (sp.hold()) {
                case CapitalArenaShape.STANDS -> athere.test(q.below());
                case CapitalArenaShape.LEANS -> athere.test(q.relative(qface[sp.facing()].getOpposite()));
                case CapitalArenaShape.HUNG -> athere.test(q.above());
                default -> true;
            };
            if (!CapitalArena.plot(sp.x(), sp.z()) || arn.get(q) != want || !held) abad.add(sp.what() + " " + q.toShortString() + " " + arn.get(q) + (held ? "" : " not held"));
        }
        check(h, aspots.size() > 2_000 && abad.isEmpty(), "the Arena's furniture should stand as set, each piece held: " + aspots.size() + ", wrong " + abad.size() + " " + abad.subList(0, Math.min(8, abad.size())));
        java.util.List<String> aunused = net.minecraft.core.registries.BuiltInRegistries.BLOCK.entrySet().stream().filter(e -> e.getKey().identifier().getPath().startsWith("castle_arena_") && !aused.contains(e.getValue()))
                .map(e -> e.getKey().identifier().getPath()).toList();
        check(h, aunused.isEmpty() && aused.size() == CapitalArenaShape.F_SET.length, "every piece of the Arena's furniture should be set somewhere: " + aused.size() + " kinds, unused " + aunused);
        check(h, arn.values().stream().noneMatch(st -> st.is(net.minecraft.world.level.block.Blocks.LIGHT)), "the Arena's real lamps only: no unseen lights");
        java.util.Map<BlockPos, Integer> alight = new java.util.HashMap<>();
        java.util.ArrayDeque<BlockPos> aglow = new java.util.ArrayDeque<>();
        for (java.util.Map.Entry<BlockPos, BlockState> e : arn.entrySet())
            if (e.getValue().getLightEmission() > 0) {
                alight.put(e.getKey(), e.getValue().getLightEmission());
                aglow.add(e.getKey());
            }
        java.util.function.Predicate<BlockPos> ashut = q -> {
            BlockState at = arn.get(q);
            return at == null ? q.getY() <= ag : at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock;
        };
        while (!aglow.isEmpty()) {
            BlockPos q = aglow.poll();
            int v = alight.get(q) - 1;
            if (v <= 0) continue;
            for (Direction d : Direction.values()) {
                BlockPos n = q.relative(d);
                if (ashut.test(n) || alight.getOrDefault(n, 0) >= v) continue;
                alight.put(n, v);
                aglow.add(n);
            }
        }
        java.util.function.Predicate<BlockPos> aroofed = q -> { // a whole block somewhere over it (not furniture, curve stone or arch stone)
            for (int y = q.getY() + 2; y <= q.getY() + 20; y++) {
                BlockState at = arn.get(new BlockPos(q.getX(), y, q.getZ()));
                if (at != null && (at.isSolidRender() || at.getBlock() instanceof net.minecraft.world.level.block.SlabBlock || at.getBlock() instanceof net.minecraft.world.level.block.StairBlock)) return true;
            }
            return false;
        };
        java.util.List<String> adark = new java.util.ArrayList<>();
        int afloors = 0;
        for (int x = CapitalArenaGrounds.GX0; x <= CapitalArenaGrounds.GX1; x++)
            for (int z = CapitalArenaGrounds.GZ0; z <= CapitalArenaGrounds.GZ1; z++) {
                double r = CapitalArenaShape.rc(x, z);
                if (!CapitalArena.plot(x, z) || r >= CapitalArenaShape.WALL_IN && r < CapitalArenaShape.WALL_OUT + 1.5 && !(x >= CapitalArenaShape.GX0 && z >= CapitalArenaShape.GZ0 && z <= CapitalArenaShape.GZ1)) continue; // not the wall's own openings and ledges
                for (int y = ag + 1; y <= ag + 22; y++) {
                    BlockPos q = new BlockPos(x, y, z);
                    if (!astand.test(q) || !aroofed.test(q) || arn.get(q.below()) != null && arn.get(q.below()).getBlock() instanceof CapitalFurniture.Piece) continue;
                    afloors++;
                    if (alight.getOrDefault(q, 0) < 7) adark.add(q.toShortString() + " " + alight.getOrDefault(q, 0));
                }
            }
        check(h, afloors > 1_000 && adark.isEmpty(), "no dark roofed floor in the Arena (light 7 or more): " + afloors + " cells, dark " + adark.size() + " " + adark.subList(0, Math.min(8, adark.size())));
        java.util.Set<BlockPos> aposts = new java.util.HashSet<>();
        java.util.List<String> apbad = new java.util.ArrayList<>();
        for (CapitalArena.Post post : CapitalArena.POSTS) {
            BlockPos q = new BlockPos(post.x(), ag + post.y(), post.z());
            if (!aposts.add(q) || !atrod.contains(q) || aroofed.test(q) && alight.getOrDefault(q, 0) < 4) apbad.add(post.who() + " " + q.toShortString() + " light " + alight.getOrDefault(q, 0) + (atrod.contains(q) ? "" : " not reached"));
        }
        check(h, apbad.isEmpty() && CapitalArena.POSTS.size() >= 30, "the Arena's people should each have a free post, lit if under a roof: " + CapitalArena.POSTS.size() + " " + apbad);
        java.util.List<String> aways = new java.util.ArrayList<>();
        for (int x = CapitalArenaGrounds.GX0; x <= CapitalArenaGrounds.GX1; x++)
            for (int z = CapitalArenaGrounds.GZ0; z <= CapitalArenaGrounds.GZ1; z++)
                if (CapitalArena.plot(x, z) && (CapitalPlan.PLAN.level(x, z) != CapitalArena.LEVEL || CapitalWays.WAYS.at(x, z) != null)) aways.add(x + " " + z + " " + CapitalPlan.PLAN.level(x, z) + (CapitalWays.WAYS.at(x, z) != null ? "w" : ""));
        check(h, aways.isEmpty(), "the Arena's ground should be level and cross no ramp or stair: " + aways.size() + " " + aways.subList(0, Math.min(12, aways.size())));
        for (CapitalHouses.House house : CapitalHouses.HOUSES.houses)
            for (int[] q : new int[][] {{house.x0(), house.z0()}, {house.x1(), house.z1()}, {house.x0(), house.z1()}, {house.x1(), house.z0()}})
                check(h, !CapitalArena.plot(q[0], q[1]) && !CapitalArena.skirt(q[0], q[1]), "no house on the Arena's ground or against it: " + house.x0() + " " + house.z0());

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
        check(h, wu.ways.size() >= 15 && wu.ways.stream().anyMatch(w -> w.kind() == CapitalWays.Kind.SQUARE && w.x() == CapitalCastle.AXIS),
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
        // houses: on city-block land, never on each other, wall to wall or 2 apart at their gables, enough to fill the city
        var houses = CapitalHouses.HOUSES.houses;
        check(h, houses.size() >= 1500, "the city's blocks should be filled with houses, only " + houses.size());
        java.util.Map<Long, Integer> taken = new java.util.HashMap<>();
        for (int i = 0; i < houses.size(); i++) {
            var hs = houses.get(i);
            check(h, hs.len() >= 6 && hs.wid() >= 6 && ((hs.door().getAxis() == net.minecraft.core.Direction.Axis.Z) == hs.ridgeX()) != hs.gable(), "a house should be at least 6 x 6 with its ridge along its door's wall (a store across it): " + hs);
            for (int x = hs.x0(); x <= hs.x1(); x++)
                for (int z = hs.z0(); z <= hs.z1(); z++) {
                    check(h, CapitalHouses.HOUSES.built(x, z), "house " + hs + " should stand on a city block at " + x + ", " + z);
                    Integer o = taken.put((long) x << 32 ^ (z & 0xffffffffL), i);
                    check(h, o == null, "two houses at " + x + ", " + z);
                }
        }
        // every house's door can be reached: its door step joins a street, square, quay or lane over open ground on one level
        {
            java.util.Set<Long> taken2 = taken.keySet();
            int far = 0;
            for (var hs : houses) {
                int[] st = CapitalHouses.doorStep(hs);
                // walk from the step over free ground to a way, at most 400 blocks
                java.util.ArrayDeque<int[]> w = new java.util.ArrayDeque<>();
                java.util.Set<Long> v = new java.util.HashSet<>();
                w.add(st);
                v.add((long) st[0] << 32 ^ (st[1] & 0xffffffffL));
                boolean ok = false;
                while (!w.isEmpty() && v.size() < 20000 && !ok) {
                    int[] c = w.poll();
                    int kind = plan.kind(c[0], c[1]);
                    String kn = plan.kinds.get(kind);
                    if (CapitalHouses.HOUSES.lane(c[0], c[1]) || CapitalHouses.HOUSES.anyQuay(c[0], c[1]) || kn.equals("street") || kn.equals("main_street") || kn.equals("square") || kn.equals("bridge")) {
                        ok = true;
                        break;
                    }
                    for (int[] d : new int[][] {{1, 0}, {-1, 0}, {0, 1}, {0, -1}}) {
                        int nx = c[0] + d[0], nz = c[1] + d[1];
                        long key = (long) nx << 32 ^ (nz & 0xffffffffL);
                        if (v.contains(key) || taken2.contains(key) || plan.level(nx, nz) != plan.level(c[0], c[1])) continue;
                        String nk = plan.kinds.get(plan.kind(nx, nz));
                        if (!CapitalHouses.HOUSES.built(nx, nz) && !CapitalHouses.HOUSES.lane(nx, nz) && !CapitalHouses.HOUSES.anyQuay(nx, nz)
                                && !nk.equals("street") && !nk.equals("main_street") && !nk.equals("square") && !nk.equals("bridge")) continue;
                        v.add(key);
                        w.add(new int[] {nx, nz});
                    }
                }
                if (!ok) far++;
            }
            check(h, far == 0, far + " houses have no way to their door");
            if (java.nio.file.Files.exists(java.nio.file.Path.of("capitalmap.flag"))) { // a picture of the plan, houses and lanes
                var img = new java.awt.image.BufferedImage(plan.width, plan.height, java.awt.image.BufferedImage.TYPE_INT_RGB);
                for (int z = 0; z < plan.height; z++)
                    for (int x = 0; x < plan.width; x++) {
                        int px = plan.x0 + x, pz = plan.z0 + z;
                        String kn = plan.kinds.get(plan.kind(px, pz));
                        int c = kn.equals("street") ? 0x505050 : kn.equals("main_street") ? 0x202020 : kn.equals("square") ? 0x8080a0 : kn.equals("water") ? 0x3050c0
                                : kn.equals("green") ? 0x308030 : CapitalHouses.HOUSES.built(px, pz) ? 0xc8b48c : 0x98bc78;
                        if (CapitalHouses.HOUSES.lane(px, pz)) c = 0xe0e000;
                        if (taken2.contains((long) px << 32 ^ (pz & 0xffffffffL))) c = 0xa04030;
                        img.setRGB(x, z, c);
                    }
                for (var hs : houses) {
                    int[] st = CapitalHouses.doorStep(hs);
                    int x = st[0] - plan.x0, z = st[1] - plan.z0;
                    if (x >= 0 && z >= 0 && x < plan.width && z < plan.height) img.setRGB(x, z, 0xffffff);
                }
                try {
                    javax.imageio.ImageIO.write(img, "png", new java.io.File("capitalmap.png"));
                } catch (java.io.IOException e) {
                    throw new java.io.UncheckedIOException(e);
                }
            }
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
