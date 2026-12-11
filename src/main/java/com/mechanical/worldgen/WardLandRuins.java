package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.RockBlock;
import com.mechanical.StoneFamilies;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoublePlantBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The land sites among the lesser ruins of The Warded Wood (docs/warded-wood-ruins-plan.md §4): the Hollow Steadings
 * ({@link HollowSteading}), The Quarry ({@link WardQuarry}) and the Beacon Hills ({@link BeaconHill}). Where they stand
 * is a pure function of the seed ({@link #plan}): inside the wall, off its clearing, the roads, the anchors and every
 * connected structure. A new world builds them all when it starts (SpawnMonument.onStarted, after Ashford), on generated
 * ground like Highwatch and Ashford; {@code /structure quarry|beacon_hills|hollow_steading [x z]} builds them in old
 * worlds. Visiting them awards Stone Age advancements (The Last Watch needs every Beacon Hill). Blocks' art and data:
 * scripts/gen_ward_land_ruins.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class WardLandRuins {
    /** Dolomite still in the quarry face: a row of wedge holes along the top, the split begun down its sides. */
    public static final DeferredBlock<Block> HALF_CUT_STONE = Mechanical.BLOCKS.registerBlock("half_cut_stone", Block::new,
            p -> p.mapColor(MapColor.QUARTZ).requiresCorrectToolForDrops().strength(1.5F, 6.0F).sound(SoundType.STONE));
    /** A rusted quarry pick, iron wedges and a mallet head lying where the cutters dropped them. */
    public static final DeferredBlock<Highwatch.Piece> RUSTED_QUARRY_TOOLS = Mechanical.BLOCKS.registerBlock("rusted_quarry_tools",
            p -> new Highwatch.Piece(p, Block.box(0, 0, 0, 16, 1.5, 16)), p -> p.mapColor(MapColor.TERRACOTTA_BROWN).strength(1.0F, 3.0F)
                    .sound(SoundType.CHAIN).noOcclusion().noCollision());
    /** The quarry crane's rope drum between its two cheeks, the crank snapped, the rope rotted to a few turns. */
    public static final DeferredBlock<Highwatch.Piece> BROKEN_WINDLASS = Mechanical.BLOCKS.registerBlock("broken_windlass",
            p -> new Highwatch.Piece(p, Block.box(1, 0, 1, 15, 13, 15)), p -> p.mapColor(MapColor.WOOD).strength(2.0F, 3.0F)
                    .sound(SoundType.WOOD).noOcclusion());

    static {
        for (var b : List.of(HALF_CUT_STONE, RUSTED_QUARRY_TOOLS, BROKEN_WINDLASS)) Mechanical.ITEMS.registerSimpleBlockItem(b);
    }

    public static void init(IEventBus modEventBus) {
        WardLandRuinsTest.init(modEventBus);
    }

    // ------------------------------------------------------------------ the plan

    public enum Kind {
        QUARRY, BEACON, STEADING
    }

    /** One site: its middle column, the way it faces (the quarry's ramp, the steading's field, the beacon's fall) and its build seed. */
    public record Site(Kind kind, int x, int z, Direction facing, long seed) {}

    /** Between any two of these sites; between two steadings; the beacons' count. */
    static final int APART = 160, STEADING_APART = 320, MIN_BEACONS = 4, MAX_BEACONS = 6;
    /** Reaches of the builds (blocks from the middle), for the placement's room checks. */
    static final int QUARRY_R = 26, BEACON_R = 10, STEADING_R = 20;

    private static final Map<Long, List<Site>> PLANS = new ConcurrentHashMap<>();

    /**
     * The three ruin planners run in a fixed order, each clear of the ones before by this much past both reaches: these land
     * sites first, then the Wardens' sites (WardRuins), then the roadside ones (WardRoadside). All from the seed alone.
     */
    static final int KEEP = 60;

    /** These sites as {x, z, reach}, for the planners after this one. */
    static List<int[]> footprints(RoadNetwork net) {
        return plan(net).stream().map(s -> new int[] {s.x, s.z, switch (s.kind) {
            case QUARRY -> QUARRY_R;
            case BEACON -> BEACON_R;
            case STEADING -> STEADING_R;
        }}).toList();
    }

    /** Whether a site of reach r at x,z keeps {@link #KEEP} past the reach of every earlier planner's footprint. */
    static boolean apart(List<int[]> before, int x, int z, int r) {
        for (int[] f : before) if (Math.hypot(f[0] - x, f[1] - z) < f[2] + r + KEEP) return false;
        return true;
    }

    /** Every land site of the seed's world (empty without a wall): one quarry, 4-6 beacons, a few steadings. */
    static List<Site> plan(RoadNetwork net) {
        long seed = net.world.state().getLevelSeed();
        List<Site> got = PLANS.get(seed);
        if (got != null) return got;
        got = new Planner(net).run();
        if (PLANS.size() > 8) PLANS.clear();
        PLANS.put(seed, got);
        return got;
    }

    /** Picks the sites from the seed's noise heights, wall line, anchors, roads and structures. Same answer on every thread. */
    private static final class Planner {
        final RoadNetwork net;
        final @Nullable WardLine line;
        final WardAnchors.@Nullable Anchors an;
        final long seed;
        final List<Site> out = new ArrayList<>();
        final Map<Long, Integer> heights = new HashMap<>();

        Planner(RoadNetwork net) {
            this.net = net;
            this.line = WardLine.of(net);
            this.an = line == null ? null : net.anchors().orElse(null);
            this.seed = net.world.state().getLevelSeed();
        }

        List<Site> run() {
            if (line == null || an == null) return List.of();
            quarry();
            beacons();
            steadings();
            return List.copyOf(out);
        }

        /** Dry ground height (noise), MIN_VALUE where water stands. */
        int h(int x, int z) {
            return heights.computeIfAbsent(BlockPos.asLong(x, 0, z), k -> WardAnchors.dry(net, x, z));
        }

        int sx() {
            return an.spawn().getX();
        }

        int sz() {
            return an.spawn().getZ();
        }

        /** How far the wall is from the spawn along a bearing. */
        double reach(double a) {
            for (int d = 32; d < WardLine.MAX + 400; d += 16)
                if (line.distance(sx() + Math.cos(a) * d, sz() + Math.sin(a) * d) >= 0) return d;
            return WardLine.MAX;
        }

        /** The cheap checks: well inside the wall, off the anchors and apart from the sites chosen so far. */
        boolean free(Kind kind, int x, int z, int r) {
            if (line.distance(x, z) > -(r + 70)) return false; // never in or near the clearing, the wall or its towers
            if (Math.hypot(x - sx(), z - sz()) < r + 110) return false; // Highwatch, its rubble and glade
            if (an.eldrin() != null && Math.hypot(x - an.eldrin().getX(), z - an.eldrin().getZ()) < r + 60) return false;
            if (an.lindholt() != null && Math.hypot(x - an.lindholt().getX(), z - an.lindholt().getZ()) < r + 70) return false;
            if (an.ashford() != null && Math.hypot(x - an.ashford().getX(), z - an.ashford().getZ()) < r + WardAnchors.ASHFORD_R + 30) return false;
            for (Site s : out)
                if (Math.hypot(x - s.x, z - s.z) < (kind == Kind.STEADING && s.kind == Kind.STEADING ? STEADING_APART : APART)) return false;
            return true;
        }

        /** The costly checks: no connected structure (Tribe Villages and others) near, no road or trail over the site. */
        boolean settled(int x, int z, int r) {
            if (!WardAnchors.clear(net, x, z, r + 24)) return false;
            Trails.Cover c = Trails.cover(net, new BoundingBox(x - r, -64, z - r, x + r, 320, z + r), 3.0);
            for (int dx = -r; dx <= r; dx += 2)
                for (int dz = -r; dz <= r; dz += 2) if (c.at(x + dx, z + dz)) return false;
            return true;
        }

        /** Highest minus lowest dry ground over a square of half width r (9 samples), MAX_VALUE if any is wet. */
        int spread(int x, int z, int r) {
            int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
            for (int dx = -r; dx <= r; dx += r)
                for (int dz = -r; dz <= r; dz += r) {
                    int g = h(x + dx, z + dz);
                    if (g == Integer.MIN_VALUE) return Integer.MAX_VALUE;
                    lo = Math.min(lo, g);
                    hi = Math.max(hi, g);
                }
            return hi - lo;
        }

        /** Polar grid round the spawn: {x, z} for bearings in [a0, a0 + w) and fractions of the way to the wall. */
        List<int[]> ring(double a0, double w, int bearings, double f0, double f1, double fStep) {
            List<int[]> c = new ArrayList<>();
            for (int i = 0; i < bearings; i++) {
                double a = a0 + w * (i + 0.5) / bearings, d = reach(a);
                for (double f = f0; f <= f1 + 1e-9; f += fStep)
                    c.add(new int[] {(int) Math.round(sx() + Math.cos(a) * d * f), (int) Math.round(sz() + Math.sin(a) * d * f)});
            }
            return c;
        }

        void shuffle(List<int[]> c, long salt) {
            java.util.Collections.shuffle(c, new java.util.Random(Trails.mix(seed ^ salt)));
        }

        /** The way down the land falls from x,z (over r), for a quarry's ramp. */
        Direction downhill(int x, int z, int r) {
            Direction best = Direction.SOUTH;
            int low = Integer.MAX_VALUE;
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int g = h(x + d.getStepX() * r, z + d.getStepZ() * r);
                if (g != Integer.MIN_VALUE && g < low) {
                    low = g;
                    best = d;
                }
            }
            return best;
        }

        /** One quarry: on high, firm and not too steep ground half way out to the wall; its ramp leaves downhill. */
        void quarry() {
            List<int[]> c = ring(0, Math.PI * 2, 36, 0.25, 0.75, 0.1);
            shuffle(c, 0x0A_2217L);
            List<int[]> scored = new ArrayList<>(); // {x, z, score}
            for (int[] p : c) {
                if (scored.size() >= 60) break;
                if (!free(Kind.QUARRY, p[0], p[1], QUARRY_R) || h(p[0], p[1]) == Integer.MIN_VALUE) continue;
                int s = spread(p[0], p[1], 18);
                if (s > 7) continue;
                scored.add(new int[] {p[0], p[1], h(p[0], p[1]) - 3 * s});
            }
            scored.sort(java.util.Comparator.<int[]>comparingInt(s -> -s[2]).thenComparingInt(s -> s[0]).thenComparingInt(s -> s[1]));
            for (int i = 0; i < Math.min(12, scored.size()); i++) {
                int[] p = scored.get(i);
                if (!settled(p[0], p[1], QUARRY_R)) continue;
                out.add(new Site(Kind.QUARRY, p[0], p[1], downhill(p[0], p[1], 20), Trails.mix(seed ^ 0x0A_2217L ^ p[0] * 31L ^ p[1])));
                return;
            }
        }

        /**
         * 4 to 6 signal fires, one per sector round Highwatch: the highest knoll (height and how far it stands over its
         * surroundings) between a third and four fifths of the way to the wall, climbed to its top; one Highwatch's top can
         * see over the land (the noise's ground, not its trees) where the sector has one.
         */
        void beacons() {
            long hs = Trails.mix(seed ^ 0xBEAC_0411L);
            int n = MIN_BEACONS + (int) ((hs >>> 40) % (MAX_BEACONS - MIN_BEACONS + 1));
            double a0 = ((hs >>> 11) % 10_000) / 10_000.0 * Math.PI * 2, w = Math.PI * 2 / n;
            int eye = h(sx(), sz()) == Integer.MIN_VALUE ? 90 : h(sx(), sz()) + Highwatch.MAX_H + 1;
            for (int k = 0; k < n; k++) {
                List<int[]> c = ring(a0 + k * w + w * 0.15, w * 0.7, 8, 0.3, 0.8, 0.05);
                List<int[]> scored = new ArrayList<>();
                for (int[] p : c) {
                    int g = h(p[0], p[1]);
                    if (g != Integer.MIN_VALUE && free(Kind.BEACON, p[0], p[1], BEACON_R)) scored.add(new int[] {p[0], p[1], g});
                }
                scored.sort(java.util.Comparator.<int[]>comparingInt(s -> -s[2]).thenComparingInt(s -> s[0]).thenComparingInt(s -> s[1]));
                List<int[]> top = new ArrayList<>(scored.subList(0, Math.min(12, scored.size())));
                for (int[] p : top) p[2] = p[2] + 2 * prominence(p[0], p[1]);
                top.sort(java.util.Comparator.<int[]>comparingInt(s -> -s[2]).thenComparingInt(s -> s[0]).thenComparingInt(s -> s[1]));
                int[] pick = null;
                for (int i = 0; i < Math.min(6, top.size()); i++) {
                    int[] p = climb(top.get(i)[0], top.get(i)[1]);
                    if (!free(Kind.BEACON, p[0], p[1], BEACON_R) || spread(p[0], p[1], 4) > 3 || !settled(p[0], p[1], BEACON_R)) continue;
                    if (pick == null) pick = p;
                    if (seen(eye, p[0], p[1])) {
                        pick = p;
                        break;
                    }
                }
                if (pick == null) continue;
                long s = Trails.mix(hs + k + 1);
                out.add(new Site(Kind.BEACON, pick[0], pick[1], Direction.from2DDataValue((int) ((s >>> 20) & 3)), s));
            }
        }

        /** How far x,z stands over the ground 28 blocks round it. */
        int prominence(int x, int z) {
            int sum = 0, n = 0;
            for (int i = 0; i < 8; i++) {
                int g = h(x + (int) Math.round(Math.cos(i * Math.PI / 4) * 28), z + (int) Math.round(Math.sin(i * Math.PI / 4) * 28));
                if (g == Integer.MIN_VALUE) continue;
                sum += g;
                n++;
            }
            return n == 0 ? 0 : h(x, z) - sum / n;
        }

        /** Up the slope from x,z to a top (steps of 8, then 4, then 2). */
        int[] climb(int x, int z) {
            for (int step : new int[] {8, 4, 2})
                for (int i = 0; i < 24; i++) {
                    int bx = x, bz = z, best = h(x, z);
                    for (int dx = -1; dx <= 1; dx++)
                        for (int dz = -1; dz <= 1; dz++) {
                            int g = h(x + dx * step, z + dz * step);
                            if (g > best) {
                                best = g;
                                bx = x + dx * step;
                                bz = z + dz * step;
                            }
                        }
                    if (bx == x && bz == z) break;
                    x = bx;
                    z = bz;
                }
            return new int[] {x, z};
        }

        /** Whether the ground between Highwatch's top (eye) and a fire 3 over x,z stays under the sight line. */
        boolean seen(int eye, int x, int z) {
            double d = Math.hypot(x - sx(), z - sz()), to = h(x, z) + 3;
            for (double s = 40; s < d - 24; s += 24) {
                int px = (int) Math.round(sx() + (x - sx()) * s / d), pz = (int) Math.round(sz() + (z - sz()) * s / d);
                int g = h(px, pz);
                if (g != Integer.MIN_VALUE && g + 1 >= eye + (to - eye) * s / d) return false;
            }
            return true;
        }

        /** A few old farmsteads on flat, dry land, well apart; more in a bigger wood. */
        void steadings() {
            double r = line.length() / (2 * Math.PI);
            int n = (int) Math.clamp(Math.round(Math.PI * r * r / 1.6e6), 3, 6);
            List<int[]> c = ring(0, Math.PI * 2, 48, 0.2, 0.85, 0.08);
            shuffle(c, 0x57EAD_1L);
            int found = 0, tried = 0;
            for (int[] p : c) {
                if (found >= n || tried >= 400) break;
                if (!free(Kind.STEADING, p[0], p[1], STEADING_R) || h(p[0], p[1]) == Integer.MIN_VALUE) continue;
                tried++;
                if (spread(p[0], p[1], 16) > 3 || !settled(p[0], p[1], STEADING_R)) continue;
                long s = Trails.mix(seed ^ 0x57EAD_1L ^ p[0] * 31L ^ p[1]);
                out.add(new Site(Kind.STEADING, p[0], p[1], Direction.from2DDataValue((int) ((s >>> 20) & 3)), s));
                found++;
            }
        }
    }

    // ------------------------------------------------------------------ building

    /** Builds one site where it stands; returns where a visitor counts as there (the beacon's hearth, the quarry's floor, the steading's door). */
    static BlockPos build(ServerLevel level, Site s) {
        return switch (s.kind) {
            case QUARRY -> WardQuarry.build(level, s.x, s.z, s.facing, s.seed).centre();
            case BEACON -> BeaconHill.build(level, s.x, s.z, s.facing, s.seed).centre();
            case STEADING -> HollowSteading.build(level, s.x, s.z, s.facing, s.seed).centre();
        };
    }

    /** New worlds (SpawnMonument.onStarted, after Ashford): every site of the seed built and recorded. */
    static void establish(ServerLevel level, RoadNetwork net) {
        long t0 = System.currentTimeMillis();
        List<Site> sites = plan(net);
        Data d = data(level);
        for (Site s : sites) {
            BlockPos at = build(level, s);
            d.marks.add(new Mark(s.kind.name(), at));
            Mechanical.LOGGER.info("Ward ruins: {} built at {}", s.kind, at.toShortString());
        }
        d.setDirty();
        Mechanical.LOGGER.info("Ward ruins: {} land sites in {} ms", sites.size(), System.currentTimeMillis() - t0);
    }

    /** Loads (generates) the chunks round a site of reach r, so the build and the trees it fells are whole. */
    static void load(ServerLevel level, int x, int z, int r) {
        for (int cx = (x - r - 16) >> 4; cx <= (x + r + 16) >> 4; cx++)
            for (int cz = (z - r - 16) >> 4; cz <= (z + r + 16) >> 4; cz++) level.getChunk(cx, cz);
    }

    // ------------------------------------------------------------------ the record, visits and advancements

    record Mark(String kind, BlockPos pos) {
        static final Codec<Mark> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.STRING.fieldOf("kind").forGetter(Mark::kind),
                BlockPos.CODEC.fieldOf("pos").forGetter(Mark::pos)).apply(i, Mark::new));
    }

    /** The sites built in this world (where a visit counts); the seed's beacons in their order, for The Last Watch. */
    static final class Data extends SavedData {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                Mark.CODEC.listOf().optionalFieldOf("marks", List.of()).forGetter((Data d) -> d.marks)).apply(i, Data::new));
        private static final SavedDataType<Data> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "ward_land_ruins"),
                () -> new Data(List.of()), CODEC);
        final List<Mark> marks;

        private Data(List<Mark> marks) {
            this.marks = new ArrayList<>(marks);
        }

        List<BlockPos> beacons() {
            return marks.stream().filter(m -> m.kind.equals(Kind.BEACON.name())).map(Mark::pos).toList();
        }
    }

    static Data data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(Data.TYPE);
    }

    /** Within this of a mark (horizontally, and 10 up or down) a player counts as visiting it. */
    static final int BEACON_NEAR = 9, QUARRY_NEAR = 20, STEADING_NEAR = 16;

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 40 != 17 || player.isSpectator()) return;
        if (!(player.level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        Data d = data(level);
        if (d.marks.isEmpty()) return;
        List<BlockPos> beacons = d.beacons();
        for (Mark m : d.marks) {
            BlockPos p = m.pos;
            if (Math.abs(player.getY() - p.getY()) > 10) continue;
            double dist = Math.hypot(player.getX() - p.getX() - 0.5, player.getZ() - p.getZ() - 0.5);
            if (m.kind.equals(Kind.BEACON.name()) && dist <= BEACON_NEAR) watch(player, beacons.indexOf(p), beacons.size());
            else if (m.kind.equals(Kind.QUARRY.name()) && dist <= QUARRY_NEAR) FirePit.award(player, "stone_age/where_the_ward_was_cut");
            else if (m.kind.equals(Kind.STEADING.name()) && dist <= STEADING_NEAR) FirePit.award(player, "stone_age/hollow_steading");
        }
    }

    /** The Last Watch: one criterion per beacon (beacon_0..5); those past this world's count are given with the first. */
    static void watch(ServerPlayer player, int index, int count) {
        var holder = player.level().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath(Mechanical.MODID, "stone_age/the_last_watch"));
        if (holder == null || index < 0 || index >= MAX_BEACONS || player.getAdvancements().getOrStartProgress(holder).isDone()) return;
        player.getAdvancements().award(holder, "beacon_" + index);
        for (int k = count; k < MAX_BEACONS; k++) player.getAdvancements().award(holder, "beacon_" + k);
    }

    // ------------------------------------------------------------------ the op commands

    @SubscribeEvent
    static void onCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("structure").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(command("quarry", Kind.QUARRY))
                .then(command("beacon_hills", Kind.BEACON))
                .then(command("hollow_steading", Kind.STEADING)));
    }

    /** /structure name: every site of this kind where the seed puts it (old worlds); /structure name x z: one there. */
    private static LiteralArgumentBuilder<CommandSourceStack> command(String name, Kind kind) {
        return Commands.literal(name)
                .executes(ctx -> run(ctx.getSource(), kind, null))
                .then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                                .executes(ctx -> run(ctx.getSource(), kind, new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0,
                                        IntegerArgumentType.getInteger(ctx, "z"))))));
    }

    private static int run(CommandSourceStack source, Kind kind, @Nullable BlockPos at) {
        ServerLevel level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("The Warded Wood's ruins stand in the overworld"));
            return 0;
        }
        Data d = data(level);
        if (at != null) {
            long seed = Trails.mix(level.getSeed() ^ BlockPos.asLong(at.getX(), 0, at.getZ()));
            Direction f = Direction.from2DDataValue((int) ((seed >>> 20) & 3));
            BlockPos b = build(level, new Site(kind, at.getX(), at.getZ(), f, seed));
            if (kind != Kind.BEACON) d.marks.add(new Mark(kind.name(), b)); // The Last Watch counts only the seed's beacons
            d.setDirty();
            source.sendSuccess(() -> Component.literal("Built " + kind.name().toLowerCase() + " at " + b.toShortString()), true);
            return 1;
        }
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        List<Site> sites = net == null ? List.of() : plan(net).stream().filter(s -> s.kind == kind).toList();
        if (sites.isEmpty()) {
            source.sendFailure(Component.literal("This world has no site for that inside The Old Ward: give x z"));
            return 0;
        }
        StringBuilder where = new StringBuilder();
        for (Site s : sites) {
            BlockPos b = build(level, s);
            Mark m = new Mark(kind.name(), b);
            if (!d.marks.contains(m)) d.marks.add(m);
            where.append(where.isEmpty() ? "" : ", ").append(b.toShortString());
        }
        d.setDirty();
        source.sendSuccess(() -> Component.literal("Built " + sites.size() + " " + kind.name().toLowerCase() + " at " + where), true);
        return sites.size();
    }

    // ------------------------------------------------------------------ the builders' shared tools

    /** What a build made: where a visit counts, and the solid blocks it placed (the tests check none floats). */
    record Built(BlockPos centre, Set<Long> solid) {}

    /** One build's hands: sets blocks without neighbour updates, keeps what solid it placed, joins fences and walls at the end. */
    static class Mason {
        final ServerLevel level;
        final RandomSource r;
        final Set<Long> solid = new HashSet<>();
        int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, y0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE, y1 = Integer.MIN_VALUE;

        Mason(ServerLevel level, long seed) {
            this.level = level;
            this.r = RandomSource.create(seed);
        }

        void set(BlockPos p, BlockState s) {
            level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (s.isSolid()) solid.add(p.asLong());
            else solid.remove(p.asLong());
            x0 = Math.min(x0, p.getX());
            x1 = Math.max(x1, p.getX());
            y0 = Math.min(y0, p.getY());
            y1 = Math.max(y1, p.getY());
            z0 = Math.min(z0, p.getZ());
            z1 = Math.max(z1, p.getZ());
        }

        void set(BlockPos p, Block b) {
            set(p, b.defaultBlockState());
        }

        BlockState get(BlockPos p) {
            return level.getBlockState(p);
        }

        /** The top solid ground block at x,z (past plants, leaves and logs). */
        BlockPos top(int x, int z) {
            return Waystones.ground(level, x, z).below();
        }

        boolean open(BlockPos p) {
            BlockState s = get(p);
            return (s.isAir() || s.canBeReplaced()) && s.getFluidState().isEmpty();
        }

        boolean wet(BlockPos top) {
            return !get(top.above()).getFluidState().isEmpty() || !get(top).getFluidState().isEmpty();
        }

        boolean sturdy(BlockPos p) {
            return get(p).isFaceSturdy(level, p, Direction.UP);
        }

        /** Plants, snow and other soft things over p, up to h blocks. */
        void clearOver(BlockPos p, int h) {
            for (int i = 1; i <= h; i++) {
                BlockPos q = p.above(i);
                BlockState s = get(q);
                if (s.isAir()) continue;
                if (s.canBeReplaced() && s.getFluidState().isEmpty() || s.is(BlockTags.LEAVES) || s.is(BlockTags.FLOWERS)) set(q, Blocks.AIR);
            }
        }

        /** A block at p with masonry filled under it down to solid ground (at most 6). */
        void founded(BlockPos p, BlockState s, BlockState fill) {
            set(p, s);
            BlockPos q = p.below();
            for (int i = 0; i < 6 && !get(q).isSolid(); i++, q = q.below()) set(q, fill);
        }

        /** A plant (or anything that must stand on something) at p if it is open and the plant may stand there. */
        boolean plant(BlockPos p, BlockState s) {
            if (!open(p) || !s.canSurvive(level, p)) return false;
            if (s.getBlock() instanceof DoublePlantBlock) {
                if (!open(p.above())) return false;
                DoublePlantBlock.placeAt(level, s, p, Block.UPDATE_CLIENTS);
            } else set(p, s);
            return true;
        }

        /** A loose rock of the given kind on sturdy ground at p. */
        void rock(BlockPos p, Block rock) {
            if (open(p) && sturdy(p.below())) set(p, rock.defaultBlockState().setValue(RockBlock.SIZE, 1 + r.nextInt(3)));
        }

        Block looseDolomite() {
            return StoneFamilies.LOOSE_ROCKS.containsKey("dolomite") ? StoneFamilies.LOOSE_ROCKS.get("dolomite").get() : Mechanical.LOOSE_STONE.get();
        }

        BlockState fam(String name) {
            return StoneFamilies.block(name).defaultBlockState();
        }

        /** Moss carpet over p's top if the spot is open. */
        void moss(BlockPos p) {
            if (open(p.above()) && sturdy(p)) set(p.above(), Blocks.MOSS_CARPET);
        }

        /** A tree from a configured feature (vanilla or the mod's) rooted at ground block g; false if it would not grow. */
        boolean tree(BlockPos g, ResourceKey<Feature> key) {
            BlockState was = get(g);
            set(g, Blocks.DIRT);
            if (!open(g.above())) set(g.above(), Blocks.AIR);
            var feats = level.registryAccess().lookupOrThrow(Registries.FEATURE);
            boolean ok = feats.get(key).map(t -> t.value().place(level, level.getChunkSource().getGenerator(), r, g.above())).orElse(false)
                    && get(g.above()).is(BlockTags.LOGS);
            set(g, ok ? Blocks.ROOTED_DIRT.defaultBlockState() : was);
            return ok;
        }

        static ResourceKey<Feature> feature(String id) {
            return ResourceKey.create(Registries.FEATURE, Identifier.parse(id));
        }

        /** Fences, walls, stairs and panes joined to what stands round them (all was set without neighbour updates). */
        void settle() {
            BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
            for (int x = x0 - 1; x <= x1 + 1; x++)
                for (int z = z0 - 1; z <= z1 + 1; z++)
                    for (int y = y0 - 1; y <= y1 + 1; y++) {
                        BlockState st = level.getBlockState(m.set(x, y, z));
                        if (!st.is(BlockTags.FENCES) && !st.is(BlockTags.STAIRS) && !st.is(BlockTags.WALLS) && !st.is(Blocks.IRON_CHAIN)) continue;
                        BlockState joined = Block.updateFromNeighbourShapes(st, level, m);
                        if (joined != st && !joined.isAir()) level.setBlock(m.immutable(), joined, Block.UPDATE_CLIENTS);
                    }
        }
    }

    private WardLandRuins() {}
}
