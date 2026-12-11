package com.mechanical.worldgen;

import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.EnumSet;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.mechanical.Calendar;
import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalFurniture;
import com.mechanical.people.HideFlapBlock;
import com.mechanical.people.LindholtFolk;
import com.mechanical.people.People;
import com.mechanical.worldgen.region.RegionCheck;
import com.mechanical.worldgen.region.RegionEngine;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.HorizontalDirectionalBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Lindholt (docs/wardens-clearing-plan.md §9): the one village of The Warded Wood, in every new world. Five families of
 * hunter-gatherers ({@link LindholtFolk}) in low log houses under turf roofs, with smoke holes and hides drying, round a fire
 * in a clearing. Old Aldric tells the saga of The Old Ward. Placed from the seed: 500 to 1,000 blocks from the World Spawn,
 * at least 200 inside the Ward (WardLine), on fairly flat ground near water and far from Eldrin's house. Its land (the 5 x 5
 * chunks round the fire's chunk) is drawn on the map and named on entering; no monster spawns on it. The dead come home
 * three days later at dawn; while one of a family lies dead by a player's hand, that family mourns (no trade, no tales).
 * Built with a new world, or by /structure lindholt in an old one.
 *
 * <p>Drawn with the fire at 0, 0 and Aldric's longhouse to the north (-z); {@code turn} is the way the drawing's south
 * faces in the world (towards the water).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Lindholt {
    /** Where it may stand: from the World Spawn, inside the Ward, from Eldrin's house. */
    static final int NEAR = 500, FAR = 1000, INSIDE = 200, FROM_ELDRIN = 350;
    /** Its land: this many chunks either way of the fire's chunk. */
    static final int LAND_CHUNKS = 2;
    public static final int FAMILIES = 5, DAYS_TO_RETURN = 3;

    /** One of the village: family (house), kind (LindholtFolk), skin, whether they trade, and their name (lang name.mechanical.lindholt.&lt;name&gt;). */
    public record Member(int family, int kind, int look, boolean trader, String name) {}

    public static final List<Member> ROSTER = List.of(
            new Member(0, LindholtFolk.ELDER, 0, false, "aldric"),
            new Member(0, LindholtFolk.GATHERER, 0, true, "hild"),
            new Member(0, LindholtFolk.CHILD, 0, false, "tova"),
            new Member(1, LindholtFolk.HUNTER, 0, false, "osric"),
            new Member(1, LindholtFolk.GATHERER, 1, false, "wenna"),
            new Member(1, LindholtFolk.CHILD, 1, false, "alf"),
            new Member(2, LindholtFolk.HUNTER, 1, true, "eadwin"),
            new Member(2, LindholtFolk.GATHERER, 2, false, "sige"),
            new Member(2, LindholtFolk.CHILD, 0, false, "brun"),
            new Member(2, LindholtFolk.CHILD, 1, false, "elfa"),
            new Member(3, LindholtFolk.HUNTER, 2, false, "leofric"),
            new Member(3, LindholtFolk.GATHERER, 0, false, "aelfrun"),
            new Member(4, LindholtFolk.HUNTER, 0, false, "brand"),
            new Member(4, LindholtFolk.GATHERER, 1, false, "ytha"),
            new Member(4, LindholtFolk.CHILD, 0, false, "odd"));

    /** A house: its door (outside), the spots by the beds for the night, a spot in the yard and the frame there, the hearth. */
    public record House(BlockPos door, List<BlockPos> beds, BlockPos yard, BlockPos rack, BlockPos hearth) {
        static final Codec<House> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.fieldOf("door").forGetter(House::door), BlockPos.CODEC.listOf().fieldOf("beds").forGetter(House::beds),
                BlockPos.CODEC.fieldOf("yard").forGetter(House::yard), BlockPos.CODEC.fieldOf("rack").forGetter(House::rack),
                BlockPos.CODEC.fieldOf("hearth").forGetter(House::hearth)).apply(i, House::new));

        /** Where {@code slot} spends the night. */
        public BlockPos bed(int slot) {
            int n = 0;
            for (int s = 0; s < slot; s++) if (ROSTER.get(s).family() == ROSTER.get(slot).family()) n++;
            return beds.get(n % beds.size());
        }
    }

    /** One of the roster lies dead since {@code day} (Calendar.day); {@code byPlayer}: a player killed them. */
    record Death(int slot, long day, boolean byPlayer) {
        static final Codec<Death> CODEC = RecordCodecBuilder.create(i -> i.group(Codec.INT.fieldOf("slot").forGetter(Death::slot),
                Codec.LONG.fieldOf("day").forGetter(Death::day), Codec.BOOL.fieldOf("by_player").forGetter(Death::byPlayer)).apply(i, Death::new));
    }

    static final class Data extends SavedData {
        private static final Codec<Data> CODEC = RecordCodecBuilder.create(i -> i.group(
                BlockPos.CODEC.optionalFieldOf("centre").forGetter((Data d) -> Optional.ofNullable(d.centre)),
                Direction.CODEC.optionalFieldOf("turn", Direction.SOUTH).forGetter((Data d) -> d.turn),
                House.CODEC.listOf().optionalFieldOf("houses", List.of()).forGetter((Data d) -> d.houses),
                Death.CODEC.listOf().optionalFieldOf("dead", List.of()).forGetter((Data d) -> d.dead))
                .apply(i, (c, t, h, dd) -> new Data(c.orElse(null), t, h, dd)));
        private static final SavedDataType<Data> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "lindholt"),
                () -> new Data(null, Direction.SOUTH, List.of(), List.of()), CODEC);

        @Nullable BlockPos centre;
        Direction turn;
        List<House> houses;
        final List<Death> dead;

        private Data(@Nullable BlockPos centre, Direction turn, List<House> houses, List<Death> dead) {
            this.centre = centre;
            this.turn = turn;
            this.houses = List.copyOf(houses);
            this.dead = new ArrayList<>(dead);
        }
    }

    static Data data(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(Data.TYPE);
    }

    /** Game tests: as if it had never been. */
    static void forget(ServerLevel level) {
        Data d = data(level);
        d.centre = null;
        d.houses = List.of();
        d.dead.clear();
    }

    // ------------------------------------------------------------------ queries

    /** The village fire, at the height one stands beside it; null in a world without Lindholt. */
    public static @Nullable BlockPos centre(ServerLevel level) {
        return level.dimension() == Level.OVERWORLD ? data(level).centre : null;
    }

    /** House {@code family}'s spots, or null. */
    public static @Nullable House house(ServerLevel level, int family) {
        List<House> h = data(level).houses;
        return family >= 0 && family < h.size() ? h.get(family) : null;
    }

    /** One of the twelve seats on the log benches round the fire (wrapping). */
    public static BlockPos seat(ServerLevel level, int i) {
        Data d = data(level);
        int[] s = SEATS[Math.floorMod(i, SEATS.length)];
        BlockPos p = at(d.centre, d.turn, s[0], 0, s[1]);
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, p);
    }

    private static final int[][] SEATS = {{-4, -1}, {-4, 0}, {-4, 1}, {4, -1}, {4, 0}, {4, 1}, {-1, -4}, {0, -4}, {1, -4}, {-1, 4}, {0, 4}, {1, 4}};

    /** Tests: night (true) or day (false) whatever the clock says; null: the clock decides. */
    static @Nullable Boolean nightOverride;

    /** Night, or a storm: everyone is home. */
    public static boolean night(ServerLevel level) {
        return nightOverride != null ? nightOverride : !level.isBrightOutside() || level.isThundering();
    }

    /** The land: x0, z0, x1, z1 (block bounds, x1/z1 exclusive), or null without a village. */
    static int @Nullable [] land(ServerLevel level) {
        BlockPos c = centre(level);
        if (c == null) return null;
        int x0 = ((c.getX() >> 4) - LAND_CHUNKS) * 16, z0 = ((c.getZ() >> 4) - LAND_CHUNKS) * 16, w = (LAND_CHUNKS * 2 + 1) * 16;
        return new int[] {x0, z0, x0 + w, z0 + w};
    }

    /** Whether x, z lies on Lindholt's land. */
    public static boolean inLand(ServerLevel level, double x, double z) {
        int[] b = land(level);
        return b != null && x >= b[0] && x < b[2] && z >= b[1] && z < b[3];
    }

    /** Signed distance to the land's edge, negative inside (for PlaceTitles); very far where there is no village. */
    public static double distance(ServerLevel level, double x, double z) {
        int[] b = land(level);
        if (b == null) return 1.0E9;
        double dx = Math.max(b[0] - x, x - b[2]), dz = Math.max(b[1] - z, z - b[3]);
        return dx > 0 || dz > 0 ? Math.hypot(Math.max(dx, 0), Math.max(dz, 0)) : Math.max(dx, dz);
    }

    /** Whether family {@code family} mourns: one of them lies dead by a player's hand and has not come back yet. */
    public static boolean mourning(ServerLevel level, int family) {
        return data(level).dead.stream().anyMatch(d -> d.byPlayer && ROSTER.get(d.slot).family() == family);
    }

    /** One of them has died: they come home in {@link #DAYS_TO_RETURN} days. */
    public static void died(ServerLevel level, LindholtFolk who, boolean byPlayer) {
        Data d = data(level);
        if (d.centre == null || d.dead.stream().anyMatch(x -> x.slot == who.slot())) return;
        d.dead.add(new Death(who.slot(), Calendar.day(level.getOverworldClockTime()), byPlayer));
        d.setDirty();
    }

    /** Talking to anyone of the village counts as having found it. */
    public static void visited(ServerPlayer player) {
        FirePit.award(player, "stone_age/lindholt");
    }

    /** Whether the dead may come back now: {@link #DAYS_TO_RETURN} days on, at dawn; a day later at any hour (nobody saw them come). */
    static boolean due(long died, long today, long clock) {
        long hour = Math.floorMod(clock, Calendar.CLOCK_DAY);
        boolean dawn = hour >= 23000 || hour < 2500;
        return today >= died + DAYS_TO_RETURN + 1 || today >= died + DAYS_TO_RETURN && dawn;
    }

    // ------------------------------------------------------------------ the land: no monster spawns, the map, the folk

    private static final Set<EntitySpawnReason> STOPPED = EnumSet.of(EntitySpawnReason.NATURAL, EntitySpawnReason.CHUNK_GENERATION,
            EntitySpawnReason.PATROL, EntitySpawnReason.EVENT, EntitySpawnReason.REINFORCEMENT, EntitySpawnReason.JOCKEY,
            EntitySpawnReason.SPAWNER, EntitySpawnReason.TRIAL_SPAWNER);

    /** Whether this new entity is a monster appearing on Lindholt's land by itself (those walking in, eggs and /summon still come). */
    static boolean keepsOut(ServerLevel level, Entity e) {
        return e instanceof Mob mob && SpawnGround.hostile(mob) && STOPPED.contains(mob.getSpawnType()) && inLand(level, mob.getX(), mob.getZ());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        if (keepsOut(level, event.getEntity())) event.setCanceled(true);
    }

    @SubscribeEvent
    static void tend(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 40 != 23 || player.level().dimension() != Level.OVERWORLD) return;
        ServerLevel level = (ServerLevel) player.level();
        Data d = data(level);
        if (d.centre == null) return;
        // marked from here, not when built, so a village from before the map knew it shows too
        if (player.tickCount % 400 == 23) com.mechanical.dashboard.Landmarks.only(level, "lindholt", d.centre.getX(), d.centre.getZ());
        if (d.centre.distSqr(player.blockPosition()) > 48 * 48) return;
        long clock = level.getOverworldClockTime();
        comeHome(level, Calendar.day(clock), clock);
        ensureFolk(level);
    }

    /** Anyone dead long enough is back in their house. */
    static void comeHome(ServerLevel level, long today, long clock) {
        Data d = data(level);
        if (d.dead.removeIf(x -> due(x.day, today, clock) && spawn(level, d, x.slot) != null)) d.setDirty();
    }

    /** Everyone of the roster who is neither alive about the village nor dead is made, at their house. */
    static void ensureFolk(ServerLevel level) {
        Data d = data(level);
        if (d.centre == null || !level.areEntitiesLoaded(ChunkPos.pack(d.centre))) return;
        AABB about = new AABB(d.centre).inflate(96, 64, 96);
        List<LindholtFolk> here = level.getEntitiesOfClass(LindholtFolk.class, about, Mob::isAlive);
        for (int slot = 0; slot < ROSTER.size(); slot++) {
            final int s = slot;
            if (d.dead.stream().anyMatch(x -> x.slot == s) || here.stream().anyMatch(f -> f.slot() == s)) continue;
            spawn(level, d, slot);
        }
    }

    private static @Nullable LindholtFolk spawn(ServerLevel level, Data d, int slot) {
        if (d.houses.size() <= ROSTER.get(slot).family()) return null;
        BlockPos p = d.houses.get(ROSTER.get(slot).family()).bed(slot);
        if (!level.isLoaded(p)) return null;
        LindholtFolk f = LindholtFolk.TYPE.get().create(level, EntitySpawnReason.TRIGGERED);
        if (f == null) return null;
        f.setSlot(slot);
        f.snapTo(p.getX() + 0.5, p.getY(), p.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
        level.addFreshEntity(f);
        return f;
    }

    // ------------------------------------------------------------------ where

    /**
     * The places Lindholt may stand for this seed, best first, judged from the region engine alone (no chunk is made): beside
     * a lake or river, {@link #NEAR}..{@link #FAR} from {@code spawn}, at least {@link #INSIDE} inside the Ward, at least
     * {@link #FROM_ELDRIN} from Eldrin's house (when there is one), with no water on the village ground and the ground flat.
     * Each is {x, z, way to the water as Direction.get2DDataValue, height spread}. {@code relax}: the second try, with the
     * limits eased by a fifth, for seeds where nothing fits.
     */
    static List<int[]> sites(RegionEngine engine, WardLine line, int sx, int sz, @Nullable BlockPos eldrin, boolean relax) {
        double k = relax ? 0.8 : 1.0;
        List<int[]> out = new ArrayList<>();
        Set<Long> seen = new HashSet<>();
        int[] water = new int[2];
        for (boolean lakes : new boolean[] {true, false})
            for (int[] w : engine.waters(sx, sz, FAR + 120, lakes, 4)) {
                double wd = Math.hypot(w[0] - sx, w[1] - sz);
                if (wd < NEAR - 120 || !seen.add((long) (w[0] >> 4) << 32 | (w[1] >> 4) & 0xFFFFFFFFL)) continue;
                for (Direction way : Direction.Plane.HORIZONTAL)
                    for (int off : new int[] {40, 56, 72}) {
                        int x = w[0] - way.getStepX() * off, z = w[1] - way.getStepZ() * off; // the water lies `way` of the village
                        double d = Math.hypot(x - sx, z - sz);
                        if (d < NEAR * k || d > FAR / k || line.distance(x, z) > -INSIDE * k) continue;
                        if (eldrin != null && Math.hypot(x - eldrin.getX(), z - eldrin.getZ()) < FROM_ELDRIN * k) continue;
                        float lo = Float.MAX_VALUE, hi = -Float.MAX_VALUE;
                        boolean dry = true;
                        for (int u = -28; u <= 28 && dry; u += 7)
                            for (int v = -28; v <= 28 && dry; v += 7) {
                                if (u * u + v * v > 30 * 30) continue;
                                if (engine.water(x + u, z + v, water)) dry = false;
                                float h = engine.get(RegionEngine.Field.HEIGHT, x + u, z + v);
                                lo = Math.min(lo, h);
                                hi = Math.max(hi, h);
                            }
                        if (!dry || hi - lo > (relax ? 9 : 6)) continue;
                        out.add(new int[] {x, z, way.get2DDataValue(), Math.round(hi - lo)});
                    }
            }
        // flattest first, then nearest the middle of the allowed ring; ties by position, so one seed always gives one answer
        out.sort(java.util.Comparator.<int[]>comparingInt(s -> s[3]).thenComparingDouble(s -> Math.abs(Math.hypot(s[0] - sx, s[1] - sz) - 750))
                .thenComparingInt(s -> s[0]).thenComparingInt(s -> s[1]));
        return out;
    }

    /** Tries the best sites on the generated ground and builds on the flattest dry one; null where none fits (or no Ward). */
    public static @Nullable BlockPos establishNear(ServerLevel level, BlockPos spawn) {
        WardLine line = WardLine.of(level);
        if (line == null) {
            Mechanical.LOGGER.info("Lindholt: no Warded Wood in this world, so no village");
            return null;
        }
        long t0 = System.currentTimeMillis();
        RegionEngine engine = RegionEngine.of(RegionCheck.engineSeed(level.getSeed()));
        BlockPos eldrin = EldrinHouse.centre(level);
        // the engine's ground is smoother than the real one, so the real ground judges: the flattest of the tries wins
        List<int[]> all = new ArrayList<>(sites(engine, line, spawn.getX(), spawn.getZ(), eldrin, false));
        for (int[] s : sites(engine, line, spawn.getX(), spawn.getZ(), eldrin, true))
            if (all.stream().noneMatch(t -> t[0] == s[0] && t[1] == s[1])) all.add(s);
        List<int[]> tried = new ArrayList<>();
        int[] best = null;
        int bestSpread = MAX_SPREAD + 1, wet = 0, touched = 0;
        for (int[] s : all) {
            if (bestSpread <= 4 || tried.size() >= 40 || System.currentTimeMillis() - t0 > 20_000) break; // each try makes chunks
            // spread the tries out instead of testing one spot shifted
            if (tried.stream().anyMatch(t -> Math.abs(t[0] - s[0]) < 64 && Math.abs(t[1] - s[1]) < 64)) continue;
            tried.add(s);
            int[] g = ground(level, s[0], s[1]);
            int spread = g == null ? -1 : g[1] - g[0];
            if (g == null) wet++;
            else if (spread < bestSpread) {
                if (EldrinHouse.untouched(level, new BlockPos(s[0], 0, s[1]), g[0], g[1])) {
                    best = s;
                    bestSpread = spread;
                } else touched++;
            }
        }
        Mechanical.LOGGER.info("Lindholt: {} sites, {} tried in {} ms ({} wet, {} lived in), flattest {}", all.size(), tried.size(),
                System.currentTimeMillis() - t0, wet, touched, best == null ? "none" : bestSpread + " blocks of rise");
        if (best == null) {
            Mechanical.LOGGER.warn("Lindholt: no site for the village in this world");
            return null;
        }
        Mechanical.LOGGER.info("Lindholt: {} blocks from spawn, {} inside the Ward", (int) Math.hypot(best[0] - spawn.getX(), best[1] - spawn.getZ()),
                (int) -line.distance(best[0], best[1]));
        return establish(level, best[0], best[1], Direction.from2DDataValue(best[2]));
    }

    /** The most a site's real ground may rise across the village (the houses stand on footings). */
    static final int MAX_SPREAD = 10;

    /** The lowest and highest generated ground across the village, or null where water lies on it. */
    private static int @Nullable [] ground(ServerLevel level, int x, int z) {
        int lo = Integer.MAX_VALUE, hi = Integer.MIN_VALUE;
        for (int u = -24; u <= 24; u += 8)
            for (int v = -24; v <= 24; v += 8) {
                BlockPos g = Waystones.ground(level, x + u, z + v);
                if (!level.getFluidState(g).isEmpty() || !level.getFluidState(g.below()).isEmpty()) return null;
                lo = Math.min(lo, g.getY());
                hi = Math.max(hi, g.getY());
            }
        return new int[] {lo, hi};
    }

    // ------------------------------------------------------------------ the command

    /**
     * /structure lindholt: for worlds made before it, builds the village where a new world would have had it. /structure
     * lindholt update: rebuilds it where it stands. /structure lindholt x z: builds it there.
     */
    public static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("lindholt")
                .executes(ctx -> run(ctx.getSource(), null, false))
                .then(Commands.literal("update").executes(ctx -> run(ctx.getSource(), null, true)))
                .then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                                .executes(ctx -> run(ctx.getSource(), new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0, IntegerArgumentType.getInteger(ctx, "z")), false))));
    }

    private static int run(CommandSourceStack source, @Nullable BlockPos at, boolean update) {
        ServerLevel level = source.getLevel();
        if (level.dimension() != Level.OVERWORLD) {
            source.sendFailure(Component.literal("Lindholt can only stand in the overworld"));
            return 0;
        }
        Data d = data(level);
        BlockPos c;
        if (update) c = d.centre == null ? null : establish(level, d.centre.getX(), d.centre.getZ(), d.turn);
        else if (at != null) c = establish(level, at.getX(), at.getZ(), d.centre != null ? d.turn : Direction.SOUTH);
        else if (d.centre != null) {
            source.sendFailure(Component.literal("Lindholt already stands at " + d.centre.toShortString() + " (/structure lindholt update rebuilds it)"));
            return 0;
        } else {
            BlockPos monument = SpawnMonument.centre(level);
            c = establishNear(level, monument != null ? monument : level.getRespawnData().pos());
        }
        if (c == null) {
            source.sendFailure(Component.literal("No place for Lindholt inside the Warded Wood: give x z"));
            return 0;
        }
        source.sendSuccess(() -> Component.literal("Built Lindholt at " + c.toShortString()), true);
        return 1;
    }

    // ------------------------------------------------------------------ building

    /**
     * The houses in the drawing: middle x, z, the way the door looks, half the length, and a lean-to on the gable end (1) or
     * not (0). Aldric's longhouse first; no two alike.
     */
    private static final int[][] HOUSES = {{0, -15, 0, 6, 0}, {16, -4, 1, 5, 1}, {11, 13, 2, 4, 0}, {-13, 11, 3, 5, 1}, {-17, -8, 3, 4, 0}};

    static BlockPos at(BlockPos c, Direction turn, int x, int y, int z) {
        return c.offset(new BlockPos(x, y, z).rotate(rotation(turn)));
    }

    static net.minecraft.world.level.block.Rotation rotation(Direction turn) {
        return switch (turn) {
            case WEST -> net.minecraft.world.level.block.Rotation.CLOCKWISE_90;
            case NORTH -> net.minecraft.world.level.block.Rotation.CLOCKWISE_180;
            case EAST -> net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90;
            default -> net.minecraft.world.level.block.Rotation.NONE;
        };
    }

    /** Builds the village with its fire at the chunk middle nearest x, z (the drawing's south turned {@code turn}), records it and peoples it. */
    public static BlockPos establish(ServerLevel level, int x, int z, Direction turn) {
        x = (x >> 4) * 16 + 8;
        z = (z >> 4) * 16 + 8;
        Data d = data(level);
        // built over itself: keep the old ground, the probe would find the old roofs
        boolean again = d.centre != null && d.centre.getX() == x && d.centre.getZ() == z;
        if (d.centre != null) clear(level, d); // never two villages: the standing one comes down first, moved or rebuilt
        int y = again ? d.centre.getY() : Waystones.ground(level, x, z).getY();
        BlockPos c = new BlockPos(x, y, z);
        Site s = new Site(level, c, turn, RandomSource.create(BlockPos.asLong(x, 0, z) ^ 0x4C494E44L));
        if (!again) clearTrees(s);
        // the floors first (built over itself, the old ones: the probe would find the old roofs), then the ground shaped to them
        int[] floors = new int[HOUSES.length];
        for (int i = 0; i < HOUSES.length; i++) floors[i] = again && i < d.houses.size() ? d.houses.get(i).door().getY() : floor(s, i);
        if (!again) {
            List<Pad> pads = new ArrayList<>(List.of(new Pad(c, Direction.NORTH, Direction.EAST, -6, 6, -6, 6, c.getY() - 1)));
            for (int i = 0; i < HOUSES.length; i++) pads.add(pad(s, i, floors[i]));
            grade(s, pads);
        }
        List<House> houses = new ArrayList<>();
        for (int i = 0; i < HOUSES.length; i++) houses.add(house(s, i, floors[i]));
        centrePlace(s);
        for (int i = 0; i < HOUSES.length; i++) path(s, houses.get(i).door, c);
        // the roads' lanes in between the houses to the fire place: drawn with the chunks, but the build has graded over them
        Trails.lanes(level, new net.minecraft.world.level.levelgen.structure.BoundingBox(x - 40, level.getMinY(), z - 40, x + 40, level.getMaxY(), z + 40));
        settle(s);
        d.centre = c;
        d.turn = turn;
        d.houses = List.copyOf(houses);
        d.dead.clear();
        d.setDirty();
        level.getEntitiesOfClass(LindholtFolk.class, new AABB(c).inflate(96, 64, 96), e -> true).forEach(Entity::discard);
        ensureFolk(level);
        com.mechanical.dashboard.Landmarks.only(level, "lindholt", c.getX(), c.getZ());
        return c;
    }

    /**
     * Takes the standing village down before it is built again (here or elsewhere): every one of its folk, and its houses
     * and fire place back to grass at their floors. What the build shaped of the ground, and the paths, stay.
     */
    static void clear(ServerLevel level, Data d) {
        for (LindholtFolk f : level.getEntities(LindholtFolk.TYPE.get(), e -> true)) f.discard();
        Site s = new Site(level, d.centre, d.turn, RandomSource.create(0));
        BlockState air = Blocks.AIR.defaultBlockState(), grass = Blocks.GRASS_BLOCK.defaultBlockState();
        for (int i = 0; i < Math.min(HOUSES.length, d.houses.size()); i++) {
            int[] h = HOUSES[i];
            int F = d.houses.get(i).door().getY(), half = h[3];
            Direction front = s.way(Direction.from2DDataValue(h[2])), side = front.getClockWise();
            BlockPos m = s.at(h[0], 0, h[1]);
            for (int a = -5; a <= 6; a++)
                for (int b = -half - 2; b <= half + 4; b++) {
                    BlockPos col = rel(m, front, side, a, b);
                    // the house itself (its room, eaves and lean-to) wholly; round it only what was set there, not the ground
                    boolean room = Math.abs(a) <= 4 && b >= -half - 1 && b <= half + 1 + h[4] * 2;
                    for (int y = F; y <= F + 8; y++) {
                        BlockState st = level.getBlockState(col.atY(y));
                        if (room || !(st.isAir() || st.is(BlockTags.DIRT) || st.is(BlockTags.BASE_STONE_OVERWORLD) || st.is(BlockTags.LOGS)
                                || st.is(BlockTags.LEAVES) || !st.getFluidState().isEmpty() || st.canBeReplaced()))
                            s.set(col.atY(y), air);
                    }
                    if (Math.abs(a) <= 3 && Math.abs(b) <= half) s.set(col.atY(F - 1), grass);
                }
        }
        for (int x = -6; x <= 6; x++)
            for (int z = -6; z <= 6; z++) {
                if (x * x + z * z > 36) continue;
                BlockPos col = d.centre.offset(x, 0, z);
                for (int y = d.centre.getY(); y <= d.centre.getY() + 4; y++) s.set(col.atY(y), air);
                s.set(col.atY(d.centre.getY() - 1), grass);
            }
    }

    /** One build: the drawing turned, and the blocks set quietly (neighbours joined in {@link #settle}). */
    record Site(ServerLevel level, BlockPos c, Direction turn, RandomSource r) {
        BlockPos at(int x, int y, int z) {
            return Lindholt.at(c, turn, x, y, z);
        }

        Direction way(Direction drawn) {
            return rotation(turn).rotate(drawn);
        }

        void set(BlockPos p, BlockState s) {
            level.setBlock(p, s, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            com.mechanical.capital.FurnitureStorage.stock(level, p);
        }

        BlockState stone() {
            int n = r.nextInt(10);
            return (n < 3 ? Blocks.MOSSY_COBBLESTONE : n < 5 ? Blocks.ANDESITE : n < 6 ? Blocks.TUFF : Blocks.COBBLESTONE).defaultBlockState();
        }
    }

    private static BlockState log(Block b, Direction.Axis axis) {
        return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
    }

    private static Block block(String id) {
        return BuiltInRegistries.BLOCK.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, id));
    }

    private static BlockState furniture(String name, Direction facing, int part) {
        return CapitalFurniture.of("lindholt_" + name, facing, part);
    }

    /**
     * Every tree whose trunk stands on the village ground is felled (a stump left where some stood), and the leaves no log holds
     * any more go with them, as leaves do (a leaf more than six steps from a log falls).
     */
    private static void clearTrees(Site s) {
        fellTrees(s.level, s.c, 27, 8, 36, s.r, 20);
    }

    /**
     * Fells every whole tree whose logs stand within {@code R} of {@code c} (y from c - below to c + above), and the wild
     * leaves no log holds any more within R + 6. A stump is left (one in three) where a tree stood further than
     * {@code stumpsFrom} from c. Trees standing outside keep every leaf, so nothing is left half cut.
     */
    static void fellTrees(ServerLevel level, BlockPos c, int R, int below, int above, RandomSource r, int stumpsFrom) {
        int M = 10, y0 = c.getY() - below, y1 = c.getY() + above;
        java.util.function.BiConsumer<BlockPos, BlockState> set = (p, st) -> level.setBlock(p, st, Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        Set<BlockPos> felled = new HashSet<>();
        for (int x = -R; x <= R; x++)
            for (int z = -R; z <= R; z++) {
                if (x * x + z * z > R * R) continue;
                BlockPos col = c.offset(x, 0, z);
                for (int y = y0; y < y1; y++) {
                    BlockPos p = col.atY(y);
                    BlockState st = level.getBlockState(p);
                    if (!st.is(BlockTags.LOGS) || felled.contains(p)) continue;
                    // the whole tree, through every log touching another
                    ArrayDeque<BlockPos> todo = new ArrayDeque<>(List.of(p));
                    BlockPos foot = p;
                    while (!todo.isEmpty() && felled.size() < 400000) {
                        BlockPos q = todo.poll();
                        if (!felled.add(q)) continue;
                        if (q.getY() < foot.getY()) foot = q;
                        for (BlockPos n : BlockPos.betweenClosed(q.offset(-1, -1, -1), q.offset(1, 1, 1)))
                            if (!felled.contains(n) && level.getBlockState(n).is(BlockTags.LOGS)) todo.add(n.immutable());
                    }
                    Block stump = stumpOf(level.getBlockState(foot));
                    for (BlockPos q : felled) if (level.getBlockState(q).is(BlockTags.LOGS)) set.accept(q, Blocks.AIR.defaultBlockState());
                    if (stump != null && r.nextInt(3) == 0 && Math.hypot(foot.getX() - c.getX(), foot.getZ() - c.getZ()) > stumpsFrom)
                        set.accept(foot, stump.defaultBlockState());
                }
            }
        // what lay on or hung from the felled wood (moss carpets on fallen logs, shelf fungi) goes with it
        for (BlockPos q : felled)
            for (Direction dir : Direction.values()) {
                BlockPos n = q.relative(dir);
                BlockState st = level.getBlockState(n);
                if (!st.isAir() && !st.is(BlockTags.LEAVES) && !st.is(BlockTags.LOGS) && !st.canSurvive(level, n)) set.accept(n, Blocks.AIR.defaultBlockState());
            }
        // leaves: a breadth-first count of steps from every log still standing; those more than six away fall
        int W = (R + M) * 2 + 1, H = y1 - y0;
        int ox = c.getX() - R - M, oz = c.getZ() - R - M;
        byte[] dist = new byte[W * W * H];
        ArrayDeque<int[]> q = new ArrayDeque<>();
        BlockPos.MutableBlockPos m = new BlockPos.MutableBlockPos();
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++)
                for (int y = 0; y < H; y++) {
                    BlockState st = level.getBlockState(m.set(ox + x, y0 + y, oz + z));
                    int i = (y * W + z) * W + x;
                    if (st.is(BlockTags.LOGS)) {
                        dist[i] = 1;
                        q.add(new int[] {x, y, z});
                    } else dist[i] = (byte) (st.is(BlockTags.LEAVES) ? 0 : -1);
                }
        while (!q.isEmpty()) {
            int[] p = q.poll();
            int dd = dist[(p[1] * W + p[2]) * W + p[0]];
            if (dd >= 7) continue;
            for (Direction dir : Direction.values()) {
                int x = p[0] + dir.getStepX(), y = p[1] + dir.getStepY(), z = p[2] + dir.getStepZ();
                if (x < 0 || z < 0 || y < 0 || x >= W || z >= W || y >= H) continue;
                int i = (y * W + z) * W + x;
                if (dist[i] != 0) continue;
                dist[i] = (byte) (dd + 1);
                q.add(new int[] {x, y, z});
            }
        }
        for (int x = 0; x < W; x++)
            for (int z = 0; z < W; z++)
                for (int y = 0; y < H; y++)
                    if (dist[(y * W + z) * W + x] == 0 && Math.hypot(x - R - M, z - R - M) < R + 6) {
                        m.set(ox + x, y0 + y, oz + z);
                        BlockState st = level.getBlockState(m);
                        // only the wild leaves: none a player or a build set down
                        if (st.is(BlockTags.LEAVES) && !st.getOptionalValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT).orElse(false))
                            set.accept(m.immutable(), Blocks.AIR.defaultBlockState());
                    }
    }

    /** The mod's stump of that log's wood, or null. */
    private static @Nullable Block stumpOf(BlockState log) {
        String id = BuiltInRegistries.BLOCK.getKey(log.getBlock()).getPath();
        if (!id.endsWith("_log")) return null;
        Block b = block(id.substring(0, id.length() - 4) + "_stump");
        return b == Blocks.AIR ? null : b;
    }

    /** A flat piece of ground the build stands on: a rectangle round {@code m} in the house's own a (front) and b (side) steps, its top at {@code top}. */
    record Pad(BlockPos m, Direction front, Direction side, int a0, int a1, int b0, int b1, int top) {
        /** How many steps x, z lies outside the rectangle (0 inside). */
        int steps(int x, int z) {
            int dx = x - m.getX(), dz = z - m.getZ();
            int a = dx * front.getStepX() + dz * front.getStepZ(), b = dx * side.getStepX() + dz * side.getStepZ();
            return Math.max(Math.max(a0 - a, a - a1), Math.max(Math.max(b0 - b, b - b1), 0));
        }
    }

    /** How far round a pad the ground is eased toward it, one block of rise per step. */
    private static final int EASE = 7;

    /** The pad of house {@code i}: the house, its eaves, the yard before the door and the lean-to, on the house's floor. */
    private static Pad pad(Site s, int i, int floor) {
        int[] h = HOUSES[i];
        Direction front = s.way(Direction.from2DDataValue(h[2]));
        return new Pad(s.at(h[0], 0, h[1]), front, front.getClockWise(), -4, 5, -h[3] - 1, h[3] + 1 + h[4] * 2, floor - 1);
    }

    /** The floor (the height one stands at) of house {@code i}: the middle height of the ground under it, so it is half cut in, half built up. */
    private static int floor(Site s, int i) {
        int[] h = HOUSES[i];
        Direction front = s.way(Direction.from2DDataValue(h[2])), side = front.getClockWise();
        BlockPos m = s.at(h[0], 0, h[1]);
        List<Integer> ys = new ArrayList<>();
        for (int a = -3; a <= 3; a++)
            for (int b = -h[3]; b <= h[3]; b++) {
                BlockPos c = rel(m, front, side, a, b);
                ys.add(Waystones.ground(s.level, c.getX(), c.getZ()).getY());
            }
        ys.sort(null);
        return ys.get(ys.size() / 2);
    }

    /**
     * Shapes the ground to the pads: flat on each, and round it eased back to the land around, a block of rise for each step
     * out, grass on top, so the houses sit in the slope (cut in where it rises, built up where it falls) and never on a bare
     * block of earth. Each column follows the nearest pad; nothing is cut out from under a tree still standing.
     */
    private static void grade(Site s, List<Pad> pads) {
        int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        for (Pad p : pads) {
            int r = Math.max(Math.max(-p.a0, p.a1), Math.max(-p.b0, p.b1)) + EASE;
            x0 = Math.min(x0, p.m.getX() - r);
            z0 = Math.min(z0, p.m.getZ() - r);
            x1 = Math.max(x1, p.m.getX() + r);
            z1 = Math.max(z1, p.m.getZ() + r);
        }
        ServerLevel level = s.level;
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                Pad near = null;
                int k = Integer.MAX_VALUE;
                for (Pad p : pads) {
                    int n = p.steps(x, z);
                    if (n < k) {
                        k = n;
                        near = p;
                    }
                }
                if (near == null || k > EASE) continue;
                int surface = Waystones.ground(level, x, z).getY() - 1, t = near.top;
                int want = k == 0 ? t : surface < t ? Math.max(surface, t - (k - 1)) : Math.min(surface, t + (k - 1));
                if (want == surface) continue;
                BlockPos col = new BlockPos(x, 0, z);
                if (want < surface) {
                    if (level.getBlockState(col.atY(surface + 1)).is(BlockTags.LOGS)) continue; // a tree's foot stays where it is
                    for (int y = want + 1; y <= surface + 1; y++) s.set(col.atY(y), Blocks.AIR.defaultBlockState());
                    BlockState under = level.getBlockState(col.atY(want));
                    if (under.is(BlockTags.DIRT) || under.is(Blocks.SAND) || under.is(Blocks.GRAVEL)) s.set(col.atY(want), Blocks.GRASS_BLOCK.defaultBlockState());
                } else {
                    for (int y = surface; y < want; y++) s.set(col.atY(y), Blocks.DIRT.defaultBlockState());
                    s.set(col.atY(want), Blocks.GRASS_BLOCK.defaultBlockState());
                    if (level.getBlockState(col.atY(want + 1)).canBeReplaced()) s.set(col.atY(want + 1), Blocks.AIR.defaultBlockState());
                }
            }
        // a half step of grass at the foot of each one-block rise round the pads, so the eased ground reads as a soft slope
        for (int x = x0; x <= x1; x++)
            for (int z = z0; z <= z1; z++) {
                int k = Integer.MAX_VALUE;
                boolean house = false;
                for (int n = 0; n < pads.size(); n++) {
                    Pad p = pads.get(n);
                    k = Math.min(k, p.steps(x, z));
                    // inside a house and under its eaves the floor stays flat (the yard row before the door may soften)
                    house |= n > 0 && new Pad(p.m, p.front, p.side, p.a0, p.a1 - 1, p.b0, p.b1, p.top).steps(x, z) == 0;
                }
                if (house || k > EASE + 1) continue;
                BlockPos air = Waystones.ground(level, x, z);
                if (!level.getBlockState(air.below()).is(Blocks.GRASS_BLOCK) || !level.getBlockState(air).canBeReplaced() || !level.getFluidState(air).isEmpty()) continue;
                for (Direction d : Direction.Plane.HORIZONTAL)
                    if (Waystones.ground(level, x + d.getStepX(), z + d.getStepZ()).getY() == air.getY() + 1) {
                        s.set(air, com.mechanical.EarthBlocks.GRASS_SLAB.get().defaultBlockState());
                        break;
                    }
            }
    }

    /** Where something set in the yard stands: on the ground of that column. */
    private static BlockPos onGround(Site s, BlockPos p) {
        return Waystones.ground(s.level, p.getX(), p.getZ());
    }

    /**
     * House {@code i}: a low log house 7 deep and {@code 2 half + 1} long, its door in the middle of the long side that faces
     * the fire, standing on its pad at floor {@code F}. Three courses of logs on a sill of field stone, their ends crossing out
     * past the corners. A roof of sod slopes overhanging the walls and gables, a ridge pole capped with sod, the smoke hole
     * left open in it over the hearth. Gables of wattle and daub with a wattle vent.
     * A hide hangs in the doorway. Inside: a packed-earth floor, the hearth ringed with stones, sleeping benches with furs
     * along the back wall, herbs and meat hung from the roof, a loom, a work bench (a Crafting Table, Tool Station, Fletching Table or
     * Leatherworking Bench in houses 0-3), tools, a bow and spears on the walls,
     * jars, baskets and firewood. Outside: a hide on its frame, a rack of hides, firewood, a lean-to on some. Returns its spots.
     */
    private static House house(Site s, int i, int F) {
        int[] h = HOUSES[i];
        Direction front = s.way(Direction.from2DDataValue(h[2])), side = front.getClockWise(), back = front.getOpposite();
        int half = h[3], L = -(half - 1), R = half - 1;
        boolean leanTo = h[4] == 1, hunter = i != 0;
        BlockPos m = s.at(h[0], 0, h[1]);
        ServerLevel level = s.level;
        int smoke = i == 0 ? -1 : 0; // the hearth's place along the house, under the smoke hole
        RandomSource r = s.r;
        // room for the house, its eaves and the lean-to
        for (int a = -4; a <= 4; a++)
            for (int b = -half - 1; b <= half + 1 + (leanTo ? 2 : 0); b++)
                for (int y = F; y <= F + 7; y++) s.set(rel(m, front, side, a, b).atY(y), Blocks.AIR.defaultBlockState());
        // the floor: packed earth, only a little rougher here and there; a sill of field stone under the walls
        for (int a = -3; a <= 3; a++)
            for (int b = -half; b <= half; b++) {
                BlockPos col = rel(m, front, side, a, b);
                boolean wall = Math.abs(a) == 3 || Math.abs(b) == half;
                int n = r.nextInt(25);
                BlockState sill = (n < 10 ? Blocks.ANDESITE : n < 18 ? Blocks.TUFF : Blocks.COBBLESTONE).defaultBlockState();
                s.set(col.atY(F - 1), wall ? sill : (n < 21 ? Blocks.PACKED_MUD : n < 24 ? Blocks.COARSE_DIRT : Blocks.MUD).defaultBlockState());
                if (!level.getBlockState(col.atY(F - 2)).isSolid()) s.set(col.atY(F - 2), wall ? sill : Blocks.DIRT.defaultBlockState());
            }
        // the walls: three courses of logs, crossing at the corners, the ends out past the gables (and under the eaves below)
        Block wood = i % 2 == 0 ? Blocks.SPRUCE_LOG : Blocks.OAK_LOG;
        for (int y = 0; y <= 2; y++)
            for (int a = -3; a <= 3; a++)
                for (int b = -half - 1; b <= half + 1; b++) {
                    boolean longWall = Math.abs(a) == 3, gable = Math.abs(b) == half, out = Math.abs(b) == half + 1;
                    if (a == 3 && b == 0 && y < 2 || !longWall && !gable || out && !longWall) continue; // the top course is the door's lintel
                    Direction.Axis axis = longWall && gable ? (y % 2 == 0 ? side.getAxis() : front.getAxis()) : longWall ? side.getAxis() : front.getAxis();
                    s.set(rel(m, front, side, a, b).atY(F + y), log(wood, axis));
                }
        for (int ea : new int[] {-4, 4})
            for (int eb : new int[] {-half, half}) s.set(rel(m, front, side, ea, eb).atY(F), log(wood, front.getAxis()));
        // the gables: wattle and daub over the logs up to the roof, framed in the middle, a wattle vent under the ridge
        for (int b : new int[] {-half, half}) {
            for (int a = -2; a <= 2; a++)
                s.set(rel(m, front, side, a, b).atY(F + 3), (a == 0 ? com.mechanical.EarthBlocks.FRAMED_WATTLE_AND_DAUB : com.mechanical.EarthBlocks.WATTLE_AND_DAUB).get().defaultBlockState());
            for (int a = -1; a <= 1; a++)
                s.set(rel(m, front, side, a, b).atY(F + 4), (a == 0 ? com.mechanical.EarthBlocks.WATTLE : com.mechanical.EarthBlocks.WATTLE_AND_DAUB).get().defaultBlockState());
        }
        // the roof: thick turf on boards and rafters, from eaves a block out past the walls and gables up to a turf-capped
        // ridge pole, the smoke hole left open over the hearth; grass tufts and flowers on it, more on some houses than others,
        // a ragged lip along most of the eaves; over the gables the slope has daub under it
        double green = new double[] {0.3, 0.55, 0.4, 0.65, 0.35}[i];
        for (int a = -4; a <= 4; a++)
            for (int b = -half - 1; b <= half + 1; b++) {
                BlockPos col = rel(m, front, side, a, b);
                boolean tuft = r.nextDouble() < green, gable = Math.abs(b) == half;
                if (a == 0) {
                    if (b != smoke) s.set(col.atY(F + 5), furniture("sod_ridge", front, (gable ? 2 : 0) + (tuft ? 1 : 0)));
                    continue;
                }
                Direction up = a > 0 ? back : front;
                int x = Math.abs(a);
                BlockState piece = gable && x <= 3 ? furniture("sod_gable", up, tuft ? 1 : 0)
                        : furniture("sod_slope", up, x == 4 && r.nextInt(10) < 7 ? 3 : tuft ? (r.nextDouble() < green ? 2 : 1) : 0);
                s.set(col.atY(F + 6 - x), piece);
            }
        // the doorway: a hide hung in it
        BlockPos door = rel(m, front, side, 3, 0).atY(F);
        s.set(door, People.HIDE_FLAP.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, front).setValue(HideFlapBlock.LOWER, true));
        s.set(door.above(), People.HIDE_FLAP.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, front));
        // the hearth: the fire on the floor ringed with flat stones laid flush, a Clay Cooking Pot in its embers that anyone may cook in
        BlockPos fl = m.atY(F);
        BlockPos hearth = rel(fl, front, side, 0, smoke);
        s.set(hearth, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true).setValue(CampfireBlock.SIGNAL_FIRE, false));
        s.set(hearth.above(), com.mechanical.Kitchen.CLAY_COOKING_POT.get().defaultBlockState());
        Direction[] ways = {front, side, back, side.getOpposite()};
        for (int da = -1; da <= 1; da++)
            for (int db = -1; db <= 1; db++)
                if (da != 0 || db != 0) s.set(rel(fl, front, side, da, smoke + db), furniture("hearth_stones", ways[r.nextInt(4)], r.nextInt(4)));
        // the sleeping benches along the back wall, furs on them; over them a bow, a hide and a shelf
        for (int b = L; b <= R; b++) // a bed for two to each pair of blocks, each with its pillow and its furs; an odd one a bed of its own
            s.set(rel(fl, front, side, -2, b), furniture("sleeping_bench", front, (b - L) % 2 == 0 ? (b == R ? 0 : 1) : 3));
        s.set(rel(fl, front, side, -2, L + 1).atY(F + 1), hunter ? furniture("wall_bow", front, 0) : furniture("wall_hide", front, 2));
        s.set(rel(fl, front, side, -2, smoke).atY(F + 1), hunter ? furniture("wall_hide", front, i % 3) : furniture("antler_skull", front, 0));
        s.set(rel(fl, front, side, -2, R - 1).atY(F + 1), furniture("wall_shelf", front, i % 2));
        // the gable ends: a trunk, a jar and a basket at one, jars at the other; a hide, a shelf over them
        s.set(rel(fl, front, side, -1, L), furniture("hide_trunk", side, 0));
        s.set(rel(fl, front, side, 0, L), com.mechanical.Pottery.STORAGE_JAR.get().defaultBlockState());
        s.set(rel(fl, front, side, 1, L), furniture("berry_basket", side, 0));
        s.set(rel(fl, front, side, 0, L).atY(F + 1), furniture("wall_hide", side, (i + 1) % 3));
        s.set(rel(fl, front, side, -1, L).atY(F + 1), furniture("wall_shelf", side, (i + 1) % 2));
        s.set(rel(fl, front, side, -1, R), com.mechanical.Pottery.STORAGE_JAR.get().defaultBlockState());
        s.set(rel(fl, front, side, 0, R), com.mechanical.Pottery.STORAGE_JAR.get().defaultBlockState());
        s.set(rel(fl, front, side, 0, R).atY(F + 1), furniture("wall_shelf", side.getOpposite(), i % 2));
        s.set(rel(fl, front, side, 1, R).atY(F + 1), furniture("wall_hide", side.getOpposite(), (i + 2) % 3));
        // along the front wall: the loom in one corner, the work bench in the other, tools and a bow over them, spears, and
        // firewood stacked by the door
        s.set(rel(fl, front, side, 2, L), com.mechanical.Weaving.WARP_WEIGHTED_LOOM.get().defaultBlockState().setValue(HorizontalDirectionalBlock.FACING, back));
        s.set(rel(fl, front, side, 2, L).atY(F + 1), furniture("wall_tools", back, 0));
        s.set(rel(fl, front, side, 2, L + 1).atY(F + 1), furniture("wall_bow", back, 0));
        // a real station in four of the houses, one each (house 4 keeps a plain bench): the village has what a player needs
        BlockState[] stations = {Blocks.CRAFTING_TABLE.defaultBlockState(), Mechanical.TOOL_STATION.get().defaultBlockState(),
                Blocks.FLETCHING_TABLE.defaultBlockState(), Mechanical.LEATHERWORKING_BENCH.get().defaultBlockState()};
        s.set(rel(fl, front, side, 2, R), i < stations.length ? stations[i] : furniture("workbench", back, 0));
        s.set(rel(fl, front, side, 2, R).atY(F + 1), furniture("wall_tools", back, 0));
        if (R - 1 > 1) s.set(rel(fl, front, side, 2, R - 1), hunter ? furniture("spear_rack", back, 0) : furniture("berry_basket", back, 0));
        s.set(rel(fl, front, side, 2, 1), Mechanical.FIREWOOD_PILES.get(i % 2 == 0 ? "spruce" : "oak").get().defaultBlockState()
                .setValue(com.mechanical.FirewoodPileBlock.LAYERS, 6 + r.nextInt(3)).setValue(com.mechanical.FirewoodPileBlock.AXIS, front.getAxis()));
        s.set(rel(fl, front, side, 2, -1), furniture("berry_basket", back, 0));
        s.set(rel(fl, front, side, 2, -1).atY(F + 1), furniture("wall_shelf", back, (i + 1) % 2));
        // by the fire: two stools and a fur rug
        s.set(rel(fl, front, side, 0, smoke - 2), furniture("stool", side, 0));
        s.set(rel(fl, front, side, 0, smoke + 2), furniture("stool", side.getOpposite(), 0));
        s.set(rel(fl, front, side, -1, smoke + 2), (i % 2 == 0 ? Mechanical.BEAR_RUG : Mechanical.WOLF_RUG).get().defaultBlockState()
                .setValue(HorizontalDirectionalBlock.FACING, side));
        // hung from purlins under the roof: herbs on the door side, meat on the other, meat in the smoke over the fire
        for (int b = L; b <= R; b += 2) s.set(rel(fl, front, side, 1, b).atY(F + 4), furniture("herb_bundle", front, (b / 2 + i) & 1));
        for (int b = L + 1; b <= R; b += 2) s.set(rel(fl, front, side, -1, b).atY(F + 4), furniture("meat_hang", front, (b / 2 + i) & 1));
        s.set(rel(fl, front, side, 0, smoke + 1).atY(F + 4), furniture("meat_hang", front, i % 2));
        s.set(rel(fl, front, side, 2, L + 2).atY(F + 3), furniture("herb_bundle", front, i % 2));
        s.set(rel(fl, front, side, -2, R - 2).atY(F + 3), furniture("herb_bundle", front, (i + 1) % 2));
        // outside: the hide frame and a rack of hides to one side of the door, firewood stacked under the gable eave
        s.set(onGround(s, rel(fl, front, side, 5, 3)), furniture("hide_frame", front, i % 2));
        s.set(onGround(s, rel(fl, front, side, 5, i % 2 == 0 ? 4 : -3)), Mechanical.DRYING_RACK.get().defaultBlockState().setValue(com.mechanical.DryingRackBlock.FACING, side)
                .setValue(com.mechanical.DryingRackBlock.HIDE, i % 2 == 0 ? com.mechanical.DryingRackBlock.WOLF_DRY : 2)
                .setValue(com.mechanical.DryingRackBlock.HIDE2, i % 2 == 0 ? 0 : 2));
        Block stump = block((i % 2 == 0 ? "spruce" : "oak") + "_stump");
        if (stump != Blocks.AIR) s.set(onGround(s, rel(fl, front, side, 5, i % 2 == 0 ? -3 : 5)), stump.defaultBlockState());
        int woodEnd = leanTo ? -1 : 1; // the end without the lean-to
        for (int a = -2; a <= 1; a++)
            s.set(rel(fl, front, side, a, woodEnd * (half + 1)), Mechanical.FIREWOOD_PILES.get(i % 2 == 0 ? "spruce" : "oak").get().defaultBlockState()
                    .setValue(com.mechanical.FirewoodPileBlock.LAYERS, a == 1 ? 3 + r.nextInt(3) : 8).setValue(com.mechanical.FirewoodPileBlock.AXIS, front.getAxis()));
        if (leanTo) { // a lean-to on the far gable: two posts, a roof of split poles and sod, firewood and a hide frame under it
            for (int a : new int[] {-2, 2}) {
                BlockPos post = rel(fl, front, side, a, half + 3);
                s.set(post, log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Y));
                s.set(post.above(), log(Blocks.STRIPPED_SPRUCE_LOG, Direction.Axis.Y));
            }
            for (int a = -3; a <= 3; a++)
                for (int b = half + 2; b <= half + 3; b++)
                    s.set(rel(fl, front, side, a, b).atY(F + 2), b == half + 3 ? furniture("sod_slope", side.getOpposite(), 1 + (a & 1))
                            : Blocks.SPRUCE_SLAB.defaultBlockState().setValue(net.minecraft.world.level.block.SlabBlock.TYPE, net.minecraft.world.level.block.state.properties.SlabType.TOP));
            for (int a = -1; a <= 1; a++)
                s.set(rel(fl, front, side, a, half + 2), Mechanical.FIREWOOD_PILES.get("spruce").get().defaultBlockState()
                        .setValue(com.mechanical.FirewoodPileBlock.LAYERS, 8).setValue(com.mechanical.FirewoodPileBlock.AXIS, front.getAxis()));
            s.set(rel(fl, front, side, -1, half + 3), Mechanical.DRYING_RACK.get().defaultBlockState().setValue(com.mechanical.DryingRackBlock.FACING, front)
                    .setValue(com.mechanical.DryingRackBlock.HIDE, com.mechanical.DryingRackBlock.MEAT + 1));
        }
        // the yard before the door trodden bare
        for (int a = 4; a <= 5; a++)
            for (int b = -1; b <= 1; b++)
                if (a == 4 || r.nextBoolean()) {
                    BlockPos g = onGround(s, rel(fl, front, side, a, b)).below();
                    if (level.getBlockState(g).is(Blocks.GRASS_BLOCK)) s.set(g, com.mechanical.TrampledPaths.WORN_GRASS.get().defaultBlockState());
                }
        List<BlockPos> beds = List.of(rel(fl, front, side, -1, L + 1), rel(fl, front, side, -1, R - 1), rel(fl, front, side, 1, L + 1), rel(fl, front, side, 1, R - 1));
        return new House(rel(fl, front, side, 4, 0), beds, rel(fl, front, side, 5, 2), rel(fl, front, side, 5, 3), hearth);
    }

    private static BlockPos rel(BlockPos m, Direction front, Direction side, int a, int b) {
        return m.relative(front, a).relative(side, b);
    }

    /** The fire in the middle: a ring of stones, log benches on four sides, meat smoking, the ground trodden bare round it. */
    private static void centrePlace(Site s) {
        ServerLevel level = s.level;
        for (int x = -6; x <= 6; x++)
            for (int z = -6; z <= 6; z++) {
                int d2 = x * x + z * z;
                if (d2 > 36) continue;
                BlockPos col = s.at(x, 0, z);
                BlockPos g = Waystones.ground(level, col.getX(), col.getZ());
                // level the ring to the fire's height
                for (int y = g.getY(); y < s.c.getY(); y++) s.set(col.atY(y), Blocks.DIRT.defaultBlockState());
                for (int y = s.c.getY(); y < g.getY(); y++) s.set(col.atY(y), Blocks.AIR.defaultBlockState());
                BlockPos top = col.atY(s.c.getY() - 1);
                if (d2 <= 2) s.set(top, s.stone());
                else if (d2 <= 25 && s.r.nextInt(5) != 0) s.set(top, com.mechanical.TrampledPaths.WORN_GRASS.get().defaultBlockState());
                else s.set(top, Blocks.GRASS_BLOCK.defaultBlockState());
            }
        s.set(s.c, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true));
        for (int[] st : new int[][] {{-1, -1}, {1, -1}, {-1, 1}, {1, 1}, {0, -1}, {0, 1}, {-1, 0}, {1, 0}})
            if (Math.abs(st[0]) + Math.abs(st[1]) == 2 || s.r.nextBoolean()) s.set(s.at(st[0], -1, st[1]), s.stone());
        // four benches, each looking at the fire; part 1 is the bench's left end as drawn facing north (CapitalFurniture)
        Direction[] faces = {Direction.EAST, Direction.WEST, Direction.SOUTH, Direction.NORTH};
        int[][] parts = {{1, 2, 3}, {3, 2, 1}, {3, 2, 1}, {1, 2, 3}};
        for (int k = 0; k < 4; k++)
            for (int j = 0; j < 3; j++) {
                int[] p = SEATS[k * 3 + j];
                s.set(s.at(p[0], 0, p[1]), furniture("log_bench", s.way(faces[k]), parts[k][j]));
            }
        // a smoking rack of meat by the fire, and the hunters' carcass pole
        s.set(s.at(3, 0, -3), com.mechanical.Preserving.SMOKING_RACK.get().defaultBlockState()
                .setValue(com.mechanical.SmokingRackBlock.CONTENT, com.mechanical.SmokingRackBlock.Content.SMOKED_MEAT)
                .setValue(com.mechanical.SmokingRackBlock.STRIPS, com.mechanical.SmokingRackBlock.MAX));
        s.set(s.at(-3, 0, 3), Mechanical.DRYING_RACK.get().defaultBlockState().setValue(com.mechanical.DryingRackBlock.FACING, s.way(Direction.NORTH))
                .setValue(com.mechanical.DryingRackBlock.HIDE, 11).setValue(com.mechanical.DryingRackBlock.HIDE2, 13));
    }

    /** A trodden way from a door to the fire: worn grass two wide, ragged at the edges. */
    private static void path(Site s, BlockPos door, BlockPos fire) {
        double dx = fire.getX() - door.getX(), dz = fire.getZ() - door.getZ(), len = Math.hypot(dx, dz);
        for (int t = 1; t < len - 5; t++) {
            double x = door.getX() + dx * t / len, z = door.getZ() + dz * t / len;
            for (int w = -1; w <= 1; w++) {
                if (w != 0 && s.r.nextInt(3) == 0) continue;
                int px = (int) Math.round(x - dz / len * w * 0.8), pz = (int) Math.round(z + dx / len * w * 0.8);
                BlockPos g = Waystones.ground(s.level, px, pz).below();
                BlockState st = s.level.getBlockState(g);
                if (st.is(Blocks.GRASS_BLOCK) || st.is(Blocks.DIRT) || st.is(Blocks.PODZOL) || st.is(Blocks.COARSE_DIRT))
                    s.set(g, com.mechanical.TrampledPaths.WORN_GRASS.get().defaultBlockState());
            }
        }
    }

    /** Fences, stairs and racks were set without looking at their neighbours: let them join up now. */
    private static void settle(Site s) {
        for (BlockPos p : BlockPos.betweenClosed(s.c.offset(-30, -4, -30), s.c.offset(30, 12, 30))) {
            BlockState state = s.level.getBlockState(p);
            if (!state.is(BlockTags.FENCES) && !state.is(BlockTags.STAIRS) && !state.is(Mechanical.DRYING_RACK.get())
                    && !(state.getBlock() instanceof com.mechanical.BarkRoofBlock)) continue;
            BlockState joined = Block.updateFromNeighbourShapes(state, s.level, p);
            if (joined != state && !joined.isAir()) s.level.setBlock(p, joined, Block.UPDATE_CLIENTS);
        }
    }

    private Lindholt() {}
}
