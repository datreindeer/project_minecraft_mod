package com.mechanical.village;

import java.util.ArrayList;
import java.util.Arrays;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.PriorityQueue;
import java.util.UUID;
import java.util.concurrent.CompletableFuture;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.ToLongFunction;

import org.jspecify.annotations.Nullable;

import com.mechanical.Calendar;
import com.mechanical.Mechanical;
import com.mechanical.capital.CitizenRole;
import com.mechanical.capital.WorkerJob;
import com.mechanical.village.TownResident.Place;
import com.mechanical.worldgen.region.TownSites;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.npc.villager.AbstractVillager;
import net.minecraft.world.entity.npc.wanderingtrader.WanderingTrader;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * The people of the town lands (docs/town-lands-plan.md, phase 6). Who lives where and works where follows from the land's plan:
 * one resident to each bed (but the soldiers', guards', guild's and mage's, and the inn's guest beds); the work posts the buildings
 * mark go first to those who sleep in the same building, then to the nearest free bed of a home; everyone left works a field.
 * The roster (saved) keeps only who is alive, since when one is dead, and how many have lived in each bed; a dead one's bed gets
 * a newcomer after {@link #REPLACE_DAYS}. A town nobody is near is paused: its residents are not saved with their chunks, and
 * whenever a player comes near, each is set down where the clock says (in bed at night, at work by day) as its chunk ticks.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class TownResidents {
    static final int REPLACE_DAYS = 3;
    /** Beds the watch (TownWatch) and the soldiers keep: not residents' beds. */
    private static final java.util.Set<String> AWAY = java.util.Set.of("soldier", "watch", "guard");

    /** Who rules a town (phase 9): its lord or its lady, by the town's seed (the other is the consort). */
    static String ruler(long seed) {
        return (mix(seed, 9) & 1) == 0 ? "lord" : "lady";
    }

    /** A town's guild: 0 magic, 1 archery, 2 melee, by the town's seed (TownBuildings builds it so). */
    static int guildKind(long seed) {
        return (int) Math.floorMod(seed >>> 20, 3L);
    }

    /** Hands to a field: the beds left over past them stay empty (phase 7: the town's trades fill most beds, the fields the rest). */
    static final int FIELD_HANDS = 4;

    /** One resident as the plan has them (world coordinates). A door is the cell just outside it; a null door: in the open. */
    record Person(int slot, String job, int look, BlockPos bed, @Nullable BlockPos homeDoor, @Nullable BlockPos homeSpot, BlockPos post, Direction facing,
            @Nullable BlockPos workDoor, @Nullable BlockPos rest, boolean late) {}

    /** The waypoints between two cells, both left out, no two more than about six blocks apart. */
    interface Ways {
        List<BlockPos> between(BlockPos from, BlockPos to);
    }

    /** A town's people, the way about it and its clock. */
    record Town(long key, String name, List<Person> people, Ways ways, ToLongFunction<ServerLevel> clock) {}

    private TownResidents() {}

    public static void init() {
        GuildRanks.init();
        GuildGoods.init();
        TownResident.init();
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(TownResident.TYPE.get(), PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.25)
                .add(Attributes.FOLLOW_RANGE, 64.0).add(Attributes.ATTACK_DAMAGE, 3.0).build()); // a village's folk strike with their tools
    }

    // ---- the day ----

    /** Where someone should be at clock time: each a little early or late, so a street does not set off all at once. */
    static Place due(long clock, Person p) {
        int minute = (int) ((Math.floorMod(clock, Calendar.CLOCK_DAY) * 60 / 1000 + 360) % 1440);
        int t = Math.floorMod(minute + (int) Math.floorMod(mix(p.slot(), 7) >>> 8, 41L) - 20, 1440);
        int wake = p.late() ? 8 * 60 : 6 * 60, sleep = p.late() ? 23 * 60 : 21 * 60; // the innkeeper keeps the inn open late
        if (t < wake || t >= sleep) return Place.BED;
        if (t < wake + 60) return Place.HOME;
        if (t < 12 * 60) return Place.WORK;
        if (t < 13 * 60) return Place.BREAK;
        if (t < 18 * 60 || p.late()) return Place.WORK;
        if (t < 20 * 60 && p.rest() != null && (p.slot() & 1) == 0) return Place.BREAK; // half of them meet on the square of an evening
        return Place.HOME;
    }

    static long mix(long a, long b) {
        long h = a * 0x9E3779B97F4A7C15L + b * 0xBF58476D1CE4E5B9L;
        h = (h ^ h >>> 30) * 0xBF58476D1CE4E5B9L;
        return h ^ h >>> 31;
    }

    // ---- who lives where ----

    private static int w(WorkerJob j) {
        return j.ordinal();
    }

    private static int c(CitizenRole r) {
        return TownResident.CITIZENS + r.ordinal();
    }

    /** Each job of the town's buildings and the Capital figure that does it best. */
    static final Map<String, Integer> LOOKS = Map.ofEntries(Map.entry("smith", w(WorkerJob.BLACKSMITH)), Map.entry("smith_help", w(WorkerJob.BLACKSMITH)),
            Map.entry("tanner", c(CitizenRole.LEATHERWORKER)), Map.entry("weaver", c(CitizenRole.WEAVER)), Map.entry("potter", c(CitizenRole.POTTER)),
            Map.entry("carpenter", c(CitizenRole.CARPENTER)), Map.entry("sawyer", c(CitizenRole.CARPENTER)), Map.entry("miller", w(WorkerJob.DOCKER)),
            Map.entry("farmer", w(WorkerJob.FARMER)), Map.entry("milker", w(WorkerJob.STABLEHAND)), Map.entry("hen_keeper", w(WorkerJob.FARMER)),
            Map.entry("shepherd", w(WorkerJob.STABLEHAND)), Map.entry("beekeeper", w(WorkerJob.GARDENER)), Map.entry("charcoaler", w(WorkerJob.WOODCUTTER)),
            Map.entry("woodcutter", w(WorkerJob.WOODCUTTER)), Map.entry("miner", w(WorkerJob.STONEMASON)), Map.entry("fisher", w(WorkerJob.FISHER)),
            Map.entry("stablehand", w(WorkerJob.STABLEHAND)), Map.entry("cook", w(WorkerJob.COOK)), Map.entry("servant", w(WorkerJob.CLEANER)),
            Map.entry("steward", w(WorkerJob.SCRIBE)), Map.entry("storekeeper", w(WorkerJob.CARTER)), Map.entry("lord", c(CitizenRole.NOBLE)),
            Map.entry("lady", c(CitizenRole.NOBLE)), Map.entry("attendant", w(WorkerJob.LAUNDRESS)), Map.entry("baker", w(WorkerJob.BAKER)),
            Map.entry("innkeeper", w(WorkerJob.INNKEEPER)), Map.entry("child", c(CitizenRole.NOBLECHILD)),
            // the guild's and the mage's look is their own (TownGuild): these never show
            Map.entry("guild_master", w(WorkerJob.SCRIBE)), Map.entry("guild_member", w(WorkerJob.SCRIBE)), Map.entry("guild_train", w(WorkerJob.SCRIBE)),
            Map.entry("town_mage", w(WorkerJob.APOTHECARY)),
            // phase 7: more hands in the workplaces, the market stalls, the church, and the trades of the town houses' workshops
            Map.entry("farmhand", w(WorkerJob.FARMER)), Map.entry("tapster", c(CitizenRole.CHEESEWINE)), Map.entry("stallkeeper", w(WorkerJob.SELLER)),
            Map.entry("priest", w(WorkerJob.CANDLEKEEPER)), Map.entry("armorer", w(WorkerJob.BLACKSMITH)), Map.entry("toolsmith", w(WorkerJob.BLACKSMITH)),
            Map.entry("weaponsmith", c(CitizenRole.WEAPONSELLER)), Map.entry("butcher", w(WorkerJob.BUTCHER)), Map.entry("fisherman", w(WorkerJob.FISHER)),
            Map.entry("cartographer", w(WorkerJob.SCRIBE)), Map.entry("librarian", c(CitizenRole.BOOKSELLER)), Map.entry("cleric", w(WorkerJob.APOTHECARY)),
            Map.entry("herbalist", w(WorkerJob.APOTHECARY)), Map.entry("fletcher", c(CitizenRole.COOPER)), Map.entry("leatherworker", c(CitizenRole.COBBLER)),
            Map.entry("mason", w(WorkerJob.STONEMASON)), Map.entry("clothier", w(WorkerJob.TAILOR)), Map.entry("alewife", c(CitizenRole.CHEESEWINE)),
            Map.entry("saddler", c(CitizenRole.COBBLER)), Map.entry("stablemaster", w(WorkerJob.STABLEHAND)), // town-life-plan phase 2
            Map.entry("moneychanger", c(CitizenRole.JEWELLER)), Map.entry("goldsmith", c(CitizenRole.JEWELLER)), Map.entry("minstrel", w(WorkerJob.CRIER)));

    /** The trade a town house's work block stands for (by block id), as a job above; a composter's holder works the fields. */
    static final Map<String, String> CRAFTS = Map.ofEntries(Map.entry("barrel", "fisherman"), Map.entry("smoker", "butcher"), Map.entry("blast_furnace", "armorer"),
            Map.entry("cartography_table", "cartographer"), Map.entry("brewing_stand", "cleric"), Map.entry("fletching_table", "fletcher"),
            Map.entry("cauldron", "leatherworker"), Map.entry("lectern", "librarian"), Map.entry("stonecutter", "mason"), Map.entry("loom", "clothier"),
            Map.entry("smithing_table", "toolsmith"), Map.entry("grindstone", "weaponsmith"), Map.entry("bread_oven", "baker"), Map.entry("ale_keg", "alewife"),
            Map.entry("herb_table", "herbalist"), Map.entry("apiary_bench", "beekeeper"), Map.entry("counting_table", "moneychanger"),
            Map.entry("goldsmiths_bench", "goldsmith"), Map.entry("music_stand", "minstrel"));

    /** More hands at a workplace: for each post of the job, this many more of the given job beside it. */
    static final Map<String, Map.Entry<String, Integer>> HANDS = Map.ofEntries(Map.entry("tanner", Map.entry("tanner", 1)), Map.entry("potter", Map.entry("potter", 1)),
            Map.entry("miller", Map.entry("miller", 1)), Map.entry("baker", Map.entry("baker", 1)), Map.entry("innkeeper", Map.entry("tapster", 2)),
            Map.entry("miner", Map.entry("miner", 1)), Map.entry("charcoaler", Map.entry("charcoaler", 2)), Map.entry("woodcutter", Map.entry("woodcutter", 2)),
            Map.entry("milker", Map.entry("milker", 1)), Map.entry("shepherd", Map.entry("shepherd", 1)), Map.entry("hen_keeper", Map.entry("hen_keeper", 1)),
            Map.entry("beekeeper", Map.entry("beekeeper", 1)), Map.entry("fisher", Map.entry("fisher", 1)), Map.entry("attendant", Map.entry("attendant", 1)),
            Map.entry("farmer", Map.entry("farmhand", 2)));

    /** The dialog lines a job speaks (entity.mechanical.town_resident.&lt;job&gt;.line.a/b). */
    static String lines(String job) {
        return job.equals("smith_help") ? "smith" : job;
    }

    private record Bed(BlockPos at, TownLand.Building in, String who) {}

    private record Job(String job, BlockPos at, Direction facing, TownLand.Building in) {}

    private static BlockPos world(TownLand t, int x, int z) {
        return new BlockPos(t.cx + x, t.ground(x, z), t.cz + z);
    }

    private static @Nullable BlockPos door(TownLand t, TownLand.Building b) {
        return b.name.equals("castle") || b.name.isEmpty() ? null : world(t, b.doorX, b.doorZ); // the castle's folk never leave it; a stall stands in the open
    }

    static BlockPos doorOf(TownLand t, TownLand.Building b) {
        return world(t, b.doorX, b.doorZ);
    }

    /** Nothing of the plan's to stand in at p (air, or no block of the plan's: the ground outside). */
    private static boolean open(Medieval m, BlockPos p) {
        BlockState s = m.blocks.get(p);
        return s == null || s.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO).isEmpty();
    }

    /**
     * Nothing of any of the town's plans at p or over it (no fountain, bench, stall or its awning), nothing to stand in on the eight cells
     * round it (a block clear of a bench's end or the fountain's kerb) and no water under it: a spot to stand on in the open.
     */
    static boolean bare(TownLand t, BlockPos p) {
        int x = p.getX() - t.cx, z = p.getZ() - t.cz;
        for (TownLand.Building b : t.touching(x - 1, z - 1, x + 1, z + 1)) {
            Map<BlockPos, BlockState> m = t.drawn(b).plan().blocks;
            BlockState at = m.get(p), over = m.get(p.above()), under = m.get(p.below());
            if (at != null && !at.isAir() || over != null && !over.isAir() || under != null && !under.getFluidState().isEmpty()) return false;
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) {
                    BlockPos c = p.offset(dx, 0, dz);
                    if (high(m.get(c)) || high(m.get(c.above())) || wet(m.get(c))) return false;
                }
        }
        return true;
    }

    /** Room to stand at p in every one of the town's plans: nothing higher than a carpet at p or over it, no water at p or under it. */
    static boolean roomy(TownLand t, BlockPos p) {
        int x = p.getX() - t.cx, z = p.getZ() - t.cz;
        for (TownLand.Building b : t.touching(x, z, x, z)) {
            Map<BlockPos, BlockState> m = t.drawn(b).plan().blocks;
            if (high(m.get(p)) || high(m.get(p.above())) || wet(m.get(p)) || wet(m.get(p.below()))) return false;
        }
        return true;
    }

    private static boolean high(@Nullable BlockState s) {
        if (s == null) return false;
        var shape = s.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
        return !shape.isEmpty() && shape.max(Direction.Axis.Y) > 0.2;
    }

    private static boolean wet(@Nullable BlockState s) {
        return s != null && !s.getFluidState().isEmpty();
    }

    /**
     * Up to n free cells round a post, on its level and floor, for more hands at the same work (nearest first, not on another post), each
     * with room round it for the tool it swings (nothing solid on its four sides, nor two ahead toward the work) and a step apart.
     */
    private static List<BlockPos> beside(TownLand t, Medieval m, BlockPos post, BlockPos work, int n) {
        List<BlockPos> out = new ArrayList<>();
        boolean outside = m.blocks.get(post.below()) == null;
        java.util.Set<BlockPos> taken = new java.util.HashSet<>();
        for (Medieval.Post p : m.posts) taken.add(p.at());
        for (int r = 2; r <= 4 && out.size() < n; r++)
            for (int dx = -r; dx <= r && out.size() < n; dx++)
                for (int dz = -r; dz <= r && out.size() < n; dz++) {
                    if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                    BlockPos c = post.offset(dx, 0, dz);
                    boolean floor = outside ? m.blocks.get(c.below()) == null || !open(m, c.below()) : !open(m, c.below());
                    if (!floor || !open(m, c) || !open(m, c.above()) || !roomy(t, c) || taken.contains(c) || out.stream().anyMatch(o -> o.distManhattan(c) < 3)) continue;
                    Direction to = Direction.getApproximateNearest(work.getX() - c.getX(), 0, work.getZ() - c.getZ());
                    if (!swing(t, c, to)) continue;
                    out.add(c);
                }
        return out;
    }

    /** Room to swing a tool at p facing f: nothing solid on its four sides or two ahead (a hoe's blade, a hammer's arc). */
    static boolean swing(TownLand t, BlockPos p, Direction f) {
        for (Direction d : Direction.Plane.HORIZONTAL) if (!roomy(t, p.relative(d))) return false;
        return roomy(t, p.relative(f, 2));
    }

    /** The residents of a town land, as its plan has them. */
    static List<Person> people(TownLand t) {
        List<Bed> beds = new ArrayList<>();
        List<Job> jobs = new ArrayList<>();
        Map<TownLand.Building, BlockPos> hearth = new HashMap<>();
        Map<String, Integer> nobles = new HashMap<>();
        String ruler = ruler(t.site.seed());
        List<TownLand.Building> all = new ArrayList<>(t.buildings);
        all.addAll(t.small); // the market stalls
        for (TownLand.Building b : all) {
            Medieval m = t.drawn(b).plan();
            for (Medieval.Home h : m.homes.values()) {
                for (BlockPos p : h.beds()) beds.add(new Bed(p, b, ""));
                for (BlockPos w : h.work()) { // a town house's workshop: its holder works at home, at the work block
                    BlockState s = m.blocks.get(w);
                    String craft = s == null ? null : CRAFTS.get(net.minecraft.core.registries.BuiltInRegistries.BLOCK.getKey(s.getBlock()).getPath());
                    if (craft == null) continue;
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        BlockPos c = w.relative(d);
                        if (open(m, c) && open(m, c.above()) && !open(m, c.below()) && roomy(t, c)) {
                            jobs.add(new Job(craft, c, d.getOpposite(), b));
                            break;
                        }
                    }
                }
            }
            for (Medieval.Post p : m.posts) {
                String j = p.job();
                if (j.startsWith("bed_")) {
                    if (!AWAY.contains(j.substring(4))) beds.add(new Bed(p.at(), b, j.substring(4)));
                } else if (j.equals("hearth") || j.equals("table")) hearth.putIfAbsent(b, p.at());
                else if (j.equals("lord") || j.equals("lady")) { // the ruler keeps the seat in the hall (the first), the consort the chamber (the second)
                    if (j.equals(ruler) == (nobles.merge(j, 1, Integer::sum) == 1)) jobs.add(new Job(j, p.at(), p.facing(), b));
                } else if (LOOKS.containsKey(j)) {
                    jobs.add(new Job(j, p.at(), p.facing(), b));
                    var hands = HANDS.get(j);
                    BlockPos work = p.at().relative(p.facing()); // more hands turn to the same work, not the way the first one looks
                    if (hands != null) for (BlockPos c : beside(t, m, p.at(), work, hands.getValue()))
                        jobs.add(new Job(hands.getKey(), c, Direction.getApproximateNearest(work.getX() - c.getX(), 0, work.getZ() - c.getZ()), b));
                }
            }
        }
        int[] bedOf = new int[jobs.size()];
        Arrays.fill(bedOf, -1);
        boolean[] used = new boolean[beds.size()];
        for (int pass = 0; pass < 3; pass++) // in the same building: its own bed, any bed there, then the nearest free bed of a home
            for (int i = 0; i < jobs.size(); i++) {
                Job j = jobs.get(i);
                if (bedOf[i] >= 0 || pass == 2 && j.in.name.equals("castle")) continue;
                double best = Double.MAX_VALUE;
                for (int k = 0; k < beds.size(); k++) {
                    Bed b = beds.get(k);
                    if (used[k]) continue;
                    boolean fits = switch (pass) {
                        case 0 -> b.in == j.in && j.job.startsWith(b.who) && !b.who.isEmpty();
                        case 1 -> b.in == j.in;
                        default -> b.in.name.equals("home");
                    };
                    double d = pass == 2 ? b.at.distSqr(j.at) : 0;
                    if (fits && d < best) {
                        best = d;
                        bedOf[i] = k;
                    }
                }
                if (bedOf[i] >= 0) used[bedOf[i]] = true;
            }
        List<Person> out = new ArrayList<>();
        double[] sq = t.square();
        List<BlockPos> square = new ArrayList<>();
        for (int x = (int) sq[0] - 16; x <= sq[0] + 16; x += 2)
            for (int z = (int) sq[1] - 16; z <= sq[1] + 16; z += 2) {
                double d = Math.hypot(x - sq[0], z - sq[1]);
                if (d >= 6 && d <= 15 && t.kind(x, z) == TownLand.SQUARE && bare(t, world(t, x, z))) square.add(world(t, x, z));
            }
        java.util.Collections.shuffle(square, new java.util.Random(t.site.seed())); // dealt out in turn: no two on one spot while spots last
        BlockPos middle = world(t, (int) sq[0], (int) sq[1]);
        for (int i = 0; i < jobs.size(); i++) {
            if (bedOf[i] < 0) continue;
            Job j = jobs.get(i);
            Bed b = beds.get(bedOf[i]);
            out.add(person(t, out.size(), j.job, b, hearth, j.at, j.facing, door(t, j.in), square, middle));
        }
        // the rest work the fields: spots inside a field, a few to a field, the nearest free one; in through the field's gap in its fence
        Map<Integer, int[]> gates = t.fieldGates();
        List<int[]> spots = new ArrayList<>();
        for (int x = -t.R + 2; x <= t.R - 2; x += 5)
            for (int z = -t.R + 2; z <= t.R - 2; z += 5) {
                boolean in = gates.containsKey(t.which(x, z));
                for (int d = -3; d <= 3 && in; d += 3) in = t.kind(x + d, z) == TownLand.FIELD && t.kind(x, z + d) == TownLand.FIELD && t.which(x + d, z) == t.which(x, z);
                int fx = x, fz = z; // three in from the fence and clear of a date grove's palms: the hoe swings over the crop only
                if (in && t.trees.stream().noneMatch(o -> Math.abs(o[0] - fx) <= 2 && Math.abs(o[1] - fz) <= 2)) spots.add(new int[] {x, z, t.which(x, z)});
            }
        Map<Integer, Integer> perField = new HashMap<>();
        boolean[] taken = new boolean[spots.size()];
        for (int k = 0; k < beds.size(); k++) {
            Bed b = beds.get(k);
            if (used[k] || b.in.name.equals("inn") || b.in.name.equals("castle")) continue; // the inn's other beds are for guests, the castle's for its own folk
            int best = -1;
            double bd = Double.MAX_VALUE;
            for (int s = 0; s < spots.size(); s++) {
                int[] f = spots.get(s);
                double d = Math.hypot(t.cx + f[0] - b.at.getX(), t.cz + f[1] - b.at.getZ());
                if (!taken[s] && perField.getOrDefault(f[2], 0) < FIELD_HANDS && d < bd) {
                    bd = d;
                    best = s;
                }
            }
            if (best < 0) continue;
            taken[best] = true;
            int[] f = spots.get(best);
            perField.merge(f[2], 1, Integer::sum);
            int[] gate = gates.get(f[2]);
            out.add(person(t, out.size(), "farmer", b, hearth, world(t, f[0], f[1]), Direction.from2DDataValue((int) Math.floorMod(mix(f[0], f[1]), 4L)),
                    world(t, gate[0], gate[1]), square, middle));
        }
        out.addAll(TownWatch.people(t, out.size())); // the watch (phase 8)
        return List.copyOf(out);
    }

    private static Person person(TownLand t, int slot, String job, Bed b, Map<TownLand.Building, BlockPos> hearth, BlockPos post, Direction facing, @Nullable BlockPos workDoor,
            List<BlockPos> square, BlockPos middle) {
        BlockPos work = workDoor != null ? workDoor : post;
        // a break on the square for those who work within reach of it, not for the castle's folk (it lies before their gate, but the way out is long)
        BlockPos rest = null;
        if (!square.isEmpty() && !b.in.name.equals("castle") && work.distSqr(middle) < 200 * 200) {
            rest = square.removeFirst(); // to the back of the line: shared only once every spot has someone
            square.add(rest);
        }
        return new Person(slot, job, LOOKS.get(job), b.at, door(t, b.in), hearth.get(b.in), post, facing, workDoor, rest, job.equals("innkeeper"));
    }

    // ---- the way about a town: its roads as waypoints ----

    /** The town's roads: a node every six blocks or so along each, joined along it and where roads meet. */
    static final class Roads implements Ways {
        private final TownLand t;
        private final double[][] nodes;
        private final int[][] links;
        /** The way in to each field from its road: from just outside its gate to the road, every few cells (by the gate's world cell). */
        private final Map<Long, List<BlockPos>> fields = new HashMap<>();

        Roads(TownLand t) {
            this.t = t;
            t.fieldPaths().forEach((w, cells) -> {
                List<BlockPos> l = new ArrayList<>();
                for (int i = 0; i < cells.size(); i += 5) l.add(at(cells.get(i)[0], cells.get(i)[1]));
                if ((cells.size() - 1) % 5 != 0) l.add(at(cells.getLast()[0], cells.getLast()[1]));
                int[] g = t.fieldGates().get(w);
                fields.put(world(t, g[0], g[1]).asLong(), l);
            });
            List<double[]> n = new ArrayList<>();
            List<int[]> road = new ArrayList<>(); // first and last node of each
            List<List<Integer>> join = new ArrayList<>();
            for (double[][] l : t.roads.values()) {
                int first = n.size();
                for (int i = 0; i < l.length; i += 12) n.add(l[i]);
                if ((l.length - 1) % 12 != 0) n.add(l[l.length - 1]);
                road.add(new int[] {first, n.size() - 1});
            }
            for (int i = 0; i < n.size(); i++) join.add(new ArrayList<>());
            for (int[] r : road) for (int i = r[0]; i < r[1]; i++) link(join, i, i + 1);
            for (int a = 0; a < road.size(); a++) // where roads meet: an end on another road, or two crossing
                for (int i = road.get(a)[0]; i <= road.get(a)[1]; i++)
                    for (int b = a + 1; b < road.size(); b++) {
                        boolean end = i == road.get(a)[0] || i == road.get(a)[1];
                        for (int k = road.get(b)[0]; k <= road.get(b)[1]; k++) {
                            boolean otherEnd = k == road.get(b)[0] || k == road.get(b)[1];
                            if (dist(n.get(i), n.get(k)) < (end || otherEnd ? 9 : 5)) link(join, i, k);
                        }
                    }
            nodes = n.toArray(double[][]::new);
            links = join.stream().map(j -> j.stream().mapToInt(Integer::intValue).toArray()).toArray(int[][]::new);
        }

        private static void link(List<List<Integer>> join, int a, int b) {
            if (join.get(a).contains(b)) return;
            join.get(a).add(b);
            join.get(b).add(a);
        }

        private static double dist(double[] a, double[] b) {
            return Math.hypot(a[0] - b[0], a[1] - b[1]);
        }

        private int nearest(double x, double z) {
            int best = 0;
            for (int i = 1; i < nodes.length; i++) if (Math.hypot(nodes[i][0] - x, nodes[i][1] - z) < Math.hypot(nodes[best][0] - x, nodes[best][1] - z)) best = i;
            return best;
        }

        @Override
        public List<BlockPos> between(BlockPos from, BlockPos to) {
            List<BlockPos> out = fields.get(from.asLong()), in = fields.get(to.asLong()), all = new ArrayList<>();
            if (out != null) all.addAll(out);
            all.addAll(route(out != null ? out.getLast() : from, in != null ? in.getLast() : to));
            if (in != null) all.addAll(in.reversed());
            return all;
        }

        private List<BlockPos> route(BlockPos from, BlockPos to) {
            double fx = from.getX() - t.cx, fz = from.getZ() - t.cz, tx = to.getX() - t.cx, tz = to.getZ() - t.cz;
            int a = nearest(fx, fz), b = nearest(tx, tz);
            List<BlockPos> out = new ArrayList<>();
            double direct = Math.hypot(tx - fx, tz - fz);
            if (direct < 40 && direct <= Math.hypot(nodes[a][0] - fx, nodes[a][1] - fz) + Math.hypot(nodes[b][0] - tx, nodes[b][1] - tz) + 8) {
                line(fx, fz, tx, tz, out);
                return out;
            }
            int[] path = path(a, b);
            line(fx, fz, nodes[path[0]][0], nodes[path[0]][1], out);
            for (int i = 0; i < path.length; i++) {
                double[] p = nodes[path[i]], q = nodes[path[Math.max(0, i - 1)]], r = nodes[path[Math.min(path.length - 1, i + 1)]];
                double dx = r[0] - q[0], dz = r[1] - q[1], len = Math.hypot(dx, dz);
                double x = p[0], z = p[1];
                if (len > 0.1) { // keeps to the right of the road, so two who meet pass each other
                    double rx = x - dz / len * 1.3, rz = z + dx / len * 1.3;
                    byte k = t.kind((int) Math.round(rx), (int) Math.round(rz));
                    if (k == TownLand.ROAD || k == TownLand.LANE || k == TownLand.SQUARE || k == TownLand.BRIDGE) {
                        x = rx;
                        z = rz;
                    }
                }
                out.add(at(x, z));
                if (i + 1 < path.length) line(p[0], p[1], nodes[path[i + 1]][0], nodes[path[i + 1]][1], out); // two nodes joined across a crossing may lie apart
            }
            line(nodes[path[path.length - 1]][0], nodes[path[path.length - 1]][1], tx, tz, out);
            return out;
        }

        /** The way's cell at x, z; on the square the nearest one off its fountain, benches and stalls (the roads meet in its middle). */
        private BlockPos at(double x, double z) {
            // one who set off from past the land's edge (a watchman after a foe) heads in by its edge
            int ix = Math.clamp(Math.round(x), -t.R, t.R), iz = Math.clamp(Math.round(z), -t.R, t.R);
            BlockPos p = world(t, ix, iz);
            if (t.kind(ix, iz) != TownLand.SQUARE || roomy(t, p)) return p;
            for (int r = 1; r <= 4; r++)
                for (int dx = -r; dx <= r; dx++)
                    for (int dz = -r; dz <= r; dz++) {
                        if (Math.max(Math.abs(dx), Math.abs(dz)) != r) continue;
                        BlockPos q = world(t, ix + dx, iz + dz);
                        if (t.kind(ix + dx, iz + dz) == TownLand.SQUARE && roomy(t, q)) return q;
                    }
            return p;
        }

        /** Points every six blocks or less strictly between a and b. */
        private void line(double ax, double az, double bx, double bz, List<BlockPos> out) {
            int n = (int) Math.ceil(Math.hypot(bx - ax, bz - az) / 6);
            for (int k = 1; k < n; k++) out.add(at(ax + (bx - ax) * k / n, az + (bz - az) * k / n));
        }

        /** The shortest way along the roads from node a to b, both in. */
        private int[] path(int a, int b) {
            double[] cost = new double[nodes.length];
            int[] from = new int[nodes.length];
            Arrays.fill(cost, Double.MAX_VALUE);
            Arrays.fill(from, -1);
            cost[a] = 0;
            PriorityQueue<double[]> open = new PriorityQueue<>((p, q) -> Double.compare(p[0], q[0]));
            open.add(new double[] {0, a});
            while (!open.isEmpty()) {
                double[] e = open.poll();
                int n = (int) e[1];
                if (n == b) break;
                if (e[0] > cost[n]) continue;
                for (int m : links[n]) {
                    double c = cost[n] + dist(nodes[n], nodes[m]);
                    if (c < cost[m]) {
                        cost[m] = c;
                        from[m] = n;
                        open.add(new double[] {c, m});
                    }
                }
            }
            if (from[b] < 0 && a != b) return new int[] {a, b}; // not joined: straight across from one to the other (vanilla's hops find the way)
            List<Integer> back = new ArrayList<>();
            for (int n = b; n != a; n = from[n]) back.add(n);
            back.add(a);
            int[] out = new int[back.size()];
            for (int i = 0; i < out.length; i++) out[i] = back.get(out.length - 1 - i);
            return out;
        }
    }

    // ---- the roster ----

    /** Per town, per bed: how many have lived in it (high half) and the day the last one died plus one (low half; 0: alive). */
    static final class Roster extends SavedData {
        static final Codec<Roster> CODEC = Codec.unboundedMap(Codec.STRING, Codec.LONG.listOf()).xmap(m -> {
            Roster r = new Roster();
            m.forEach((k, v) -> r.towns.put(Long.parseLong(k), new ArrayList<>(v)));
            return r;
        }, r -> {
            Map<String, List<Long>> m = new HashMap<>();
            r.towns.forEach((k, v) -> m.put(Long.toString(k), List.copyOf(v)));
            return m;
        }).fieldOf("towns").codec();
        static final SavedDataType<Roster> TYPE = new SavedDataType<>(net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "town_residents"), Roster::new, CODEC);
        final Map<Long, List<Long>> towns = new HashMap<>();

        static Roster get(ServerLevel level) {
            return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
        }

        long get(long town, int slot) {
            List<Long> l = towns.get(town);
            return l == null || slot >= l.size() ? 0 : l.get(slot);
        }

        void set(long town, int slot, long value) {
            List<Long> l = towns.computeIfAbsent(town, k -> new ArrayList<>());
            while (l.size() <= slot) l.add(0L);
            l.set(slot, value);
            setDirty();
        }
    }

    static long deadSince(long state) {
        return (state & 0xFFFFFFFFL) - 1;
    }

    static int generation(long state) {
        return (int) (state >>> 32);
    }

    /** Whom the roster has living in each bed, by town: the entity standing for them while it is loaded. */
    static final Map<Long, Map<Integer, UUID>> LIVE = new ConcurrentHashMap<>();
    private static final Map<Long, CompletableFuture<Town>> TOWNS = new ConcurrentHashMap<>();

    static void died(ServerLevel level, Town town, int slot) {
        Roster r = Roster.get(level);
        long day = Calendar.day(town.clock().applyAsLong(level));
        r.set(town.key(), slot, (long) generation(r.get(town.key(), slot)) << 32 | (day + 1));
        Map<Integer, UUID> live = LIVE.get(town.key());
        if (live != null) live.remove(slot);
    }

    /** The look of the {@code gen}th to live in a bed: the job's figure, a gender and a skin of their own. */
    static int variant(long town, Person p, int gen) {
        long h = mix(town ^ p.slot(), gen + 11);
        boolean female = p.job().equals("lady") || !p.job().equals("lord") && (h & 1) == 0;
        return p.look() | (female ? 1 << 8 : 0) | (int) Math.floorMod(h >>> 8, 5L) << 9;
    }

    /** One pass over a town: newcomers into the beds of those dead long enough, and everyone not there set down where the clock says, if a player is near. */
    static int tick(ServerLevel level, Town town, boolean anywhere) {
        Roster r = Roster.get(level);
        long clock = town.clock().applyAsLong(level), day = Calendar.day(clock);
        Map<Integer, UUID> live = LIVE.computeIfAbsent(town.key(), k -> new ConcurrentHashMap<>());
        int made = 0;
        for (Person p : town.people()) {
            if (TownTitles.housed(level, town.key(), p.bed())) continue; // the house is a lord's now (TownTitles)
            long st = r.get(town.key(), p.slot());
            if (deadSince(st) >= 0) {
                if (day - deadSince(st) < REPLACE_DAYS) continue;
                r.set(town.key(), p.slot(), st = (long) (generation(st) + 1) << 32);
            }
            if (TownGuild.own(p)) { // the guild's and the mage: figures of their own
                if (made < 12) made += TownGuild.tick(level, town, p, due(clock, p), live, anywhere);
                continue;
            }
            UUID id = live.get(p.slot());
            if (id != null && level.getEntity(id) instanceof net.minecraft.world.entity.LivingEntity e && e.isAlive()) continue;
            if (made >= 12) continue; // a few a pass: a player walking in does not stall the server
            boolean watch = TownWatch.JOBS.contains(p.job());
            Place due = due(clock, p);
            BlockPos at = watch ? TownWatch.onDuty(clock, p) ? p.post() : p.bed() : due == Place.BED || due == Place.HOME ? p.bed() : due == Place.BREAK && p.rest() != null ? p.rest() : p.post();
            if (!level.isPositionEntityTicking(at) || !anywhere && !level.hasNearbyAlivePlayer(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 2 * TownResident.NEAR)) continue;
            if (watch) {
                TownWatch w = TownWatch.make(level, town, p, generation(st));
                if (w == null) continue;
                level.addFreshEntity(w);
                live.put(p.slot(), w.getUUID());
                made++;
                continue;
            }
            TownResident e = TownResident.TYPE.get().create(level, EntitySpawnReason.EVENT);
            if (e == null) continue;
            e.live(town, p, variant(town.key(), p, generation(st)));
            e.settle(level, due);
            level.addFreshEntity(e);
            live.put(p.slot(), e.getUUID());
            made++;
        }
        return made;
    }

    /** A town land's residents; null while they are still being worked out (off the server thread). */
    static @Nullable Town town(ServerLevel level, TownSites.Site site) {
        CompletableFuture<Town> f = TOWNS.computeIfAbsent(site.seed(), k -> CompletableFuture.supplyAsync(() -> {
            long t0 = System.nanoTime();
            TownLand land = TownLands.plan(level, site);
            Town town = new Town(site.seed(), TownLands.name(level.getSeed(), site), people(land), new Roads(land), ServerLevel::getOverworldClockTime);
            TownWork.places(site.seed(), land);
            Mechanical.LOGGER.info("Town residents of {}: {} in {} ms", town.name(), town.people().size(), (System.nanoTime() - t0) / 1_000_000);
            return town;
        }));
        if (!f.isDone()) return null;
        if (f.isCompletedExceptionally()) {
            Mechanical.LOGGER.error("Town residents of {} {} failed", site.x(), site.z(), f.exceptionNow());
            TOWNS.remove(site.seed(), f);
            return null;
        }
        return f.join();
    }

    /** For the server trial: lands to keep going with nobody near. */
    static final Map<Long, TownSites.Site> ALWAYS = new ConcurrentHashMap<>();

    @SubscribeEvent
    static void onTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD || level.getGameTime() % 20 != 0) return;
        Map<Long, TownSites.Site> active = new HashMap<>();
        for (ServerPlayer p : level.players()) {
            TownSites.Site s = TownLands.site(level, p.getBlockX(), p.getBlockZ(), 96);
            if (s != null) active.put(s.seed(), s);
        }
        active.putAll(ALWAYS);
        for (TownSites.Site s : active.values()) {
            Town town = town(level, s);
            if (town == null) continue;
            TownWork.advance(level, town);
            tick(level, town, ALWAYS.containsKey(s.seed()));
            TownFair.tick(level, town);
        }
    }

    @SubscribeEvent
    static void onStop(ServerStoppingEvent event) {
        LIVE.clear();
        TOWNS.clear();
        ALWAYS.clear();
        TownWork.forget();
    }

    /** The old villager towns' folk do not move onto a town land (its own residents are people). */
    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.loadedFromDisk() || !(event.getEntity() instanceof AbstractVillager) || event.getEntity() instanceof WanderingTrader
                || !(event.getLevel() instanceof ServerLevel level)) return;
        if (TownLands.at(level, event.getEntity().blockPosition()) != null) event.setCanceled(true);
    }

    // ---- /town residents ----

    /** What /town residents says about the land at pos; {@code again}: everyone there sent away, to be set down afresh. */
    public static String report(ServerLevel level, BlockPos pos, boolean again) {
        TownSites.Site site = TownLands.at(level, pos);
        if (site == null) return "!Stand inside a town land";
        Town town = town(level, site);
        if (town == null) return "The residents of this town are still being worked out, try again in a moment";
        Map<Integer, UUID> live = LIVE.computeIfAbsent(town.key(), k -> new ConcurrentHashMap<>());
        Roster r = Roster.get(level);
        int here = 0, dead = 0, sent = 0;
        Map<String, Integer> jobs = new java.util.TreeMap<>();
        for (Person p : town.people()) {
            jobs.merge(p.job(), 1, Integer::sum);
            if (deadSince(r.get(town.key(), p.slot())) >= 0) dead++;
            UUID id = live.get(p.slot());
            if (id != null && level.getEntity(id) instanceof net.minecraft.world.entity.LivingEntity e && e.isAlive()) {
                here++;
                if (again && !(e instanceof com.mechanical.people.Wizard)) { // the mage stays: it is saved, and dies only once
                    if (e.isSleeping()) e.stopSleeping();
                    e.discard();
                    live.remove(p.slot());
                    sent++;
                }
            }
        }
        return town.name() + ": " + town.people().size() + " residents, " + here + " about now, " + dead + " dead" + (again ? ", " + sent + " set down afresh" : "")
                + ", stuck so far " + TownResident.stuck + "; " + jobs + "; store " + TownWork.stock(level, town.key()).goods.entrySet().stream().map(e -> e.getKey() + " " + (int) Math.floor(e.getValue())).toList();
    }
}
