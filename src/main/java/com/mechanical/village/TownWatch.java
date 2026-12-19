package com.mechanical.village;

import static com.mechanical.Mechanical.ENTITY_TYPES;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mechanical.Calendar;
import com.mechanical.capital.GateWinchBlockEntity;
import com.mechanical.people.Tribe;
import com.mechanical.village.TownResidents.Person;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * A town land's own watchman (docs/town-lands-plan.md, phase 8): a man of the town in a kettle helmet, mail and a tabard in its
 * arms, never one of the Capital's guards. He fights as the old town guards do ({@link TownGuard}: blade or bow by distance,
 * shared foes, shots past people), but keeps a shift: the day watch holds the gates, the castle gate and a stretch of the wall
 * from 06 to 20, the night watch has the gatekeepers, the wall and the castle gate from 19 to 07. Off watch he walks back along
 * the roads and sleeps in his bed (the barracks, or a cot in the watch house by his gate). The gatekeeper winds the portcullis
 * up at night for a player whose standing is not bad, and turns away one whose is. Like the residents he is never saved: the
 * roster ({@link TownResidents}) sets him down where his watch says, and a dead one's bed gets a newcomer after some days.
 */
public class TownWatch extends TownGuard {
    public static final DeferredHolder<EntityType<?>, EntityType<TownWatch>> TYPE = ENTITY_TYPES.registerEntityType("town_watchman", TownWatch::new,
            MobCategory.MISC, b -> b.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10));
    /** The watch's posts: the wall's gates and gatekeepers, the castle's gate, the wall walk, the castle, the streets round the square. */
    static final Set<String> JOBS = Set.of("guard_gate", "gatekeeper", "castle_gate", "guard_wall", "guard_castle", "patrol");
    private static final List<String> DAY = List.of("guard_gate", "castle_gate", "patrol", "guard_wall", "guard_castle");
    private static final List<String> NIGHT = List.of("gatekeeper", "castle_gate", "patrol", "guard_wall", "guard_castle", "guard_gate");
    /** Faces under the helmet: four men, then two women (client/village/TownWatchRenderer). */
    public static final int FACES = 6;
    private static final EntityDataAccessor<Integer> FACE = SynchedEntityData.defineId(TownWatch.class, EntityDataSerializers.INT);

    TownResidents.@Nullable Town home;
    @Nullable Person person;
    /** Where he is (true: his post), and where he walks to (null: there). */
    boolean posted;
    @Nullable Boolean going;
    private final List<BlockPos> way = new ArrayList<>();
    private int next, tries, still, hopTicks;
    /** Times one of the watch got nowhere for three tries and was set down on his next waypoint (the tests count them). */
    static int stuck;
    private Vec3 lastPos = Vec3.ZERO;
    private boolean near = true, fought;
    /** When the gatekeeper last spoke to each player. */
    private final Map<UUID, Long> spoke = new HashMap<>();

    public TownWatch(EntityType<? extends TownWatch> type, Level level) {
        super(type, level);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.TRAPDOOR, -1);
        getNavigation().setRequiredPathLength(128);
    }

    public static void init() {}

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FACE, 0);
    }

    public int face() {
        return entityData.get(FACE);
    }

    // ---- who keeps the watch ----

    private record Bed(BlockPos at, @Nullable BlockPos door, boolean castle) {}

    private record Spot(String job, BlockPos at, Direction facing, boolean castle) {}

    private static BlockPos world(TownLand t, int x, int z) {
        return new BlockPos(t.cx + x, t.ground(x, z), t.cz + z);
    }

    /**
     * The watch of a town land, slots from {@code first} on: one man to each of the barracks' beds and the watch houses' cots,
     * every other bed the night watch's. Each watch fills its posts in order (the night's gatekeepers first) from the nearest free
     * bed of its own. A village has none.
     */
    static List<Person> people(TownLand t, int first) {
        if (t.village) return List.of();
        List<Bed> beds = new ArrayList<>();
        List<Spot> spots = new ArrayList<>();
        BlockPos castleGate = null;
        for (TownLand.Building b : t.buildings) {
            boolean castle = b.name.equals("castle");
            List<BlockPos> gate = new ArrayList<>();
            for (Medieval.Post p : t.drawn(b).plan().posts)
                switch (p.job()) {
                    case "bed_soldier", "bed_watch" -> beds.add(new Bed(p.at(), castle ? null : world(t, b.doorX, b.doorZ), castle));
                    case "guard_gate" -> {
                        if (castle) gate.add(p.at());
                        spots.add(new Spot(castle ? "castle_gate" : "guard_gate", p.at(), p.facing(), castle));
                    }
                    case "guard_castle" -> spots.add(new Spot("guard_castle", p.at(), p.facing(), true));
                    default -> {}
                }
            if (castle && !gate.isEmpty()) castleGate = new BlockPos(gate.stream().mapToInt(BlockPos::getX).sum() / gate.size(),
                    gate.getFirst().getY(), gate.stream().mapToInt(BlockPos::getZ).sum() / gate.size());
        }
        TownWall wall = t.wall();
        List<BlockPos> feet = wall.stairFeet();
        List<Medieval.Post> walk = new ArrayList<>();
        for (Medieval.Post p : wall.posts()) {
            if (p.job().equals("guard_wall")) walk.add(p);
            else spots.add(new Spot(p.job(), p.at(), p.facing(), false));
        }
        // the wall's men spread round it, not bunched on one side: every post in turn by the golden ratio
        List<Integer> order = new ArrayList<>();
        for (int i = 0; i < walk.size(); i++) order.add(i);
        order.sort(Comparator.comparingDouble(i -> i * 0.6180339887 % 1));
        Map<BlockPos, BlockPos> paceTo = new HashMap<>();
        for (int i : order) {
            Medieval.Post p = walk.get(i);
            spots.add(new Spot("guard_wall", p.at(), p.facing(), false));
            paceTo.put(p.at(), walk.get((i + 1) % walk.size()).at());
        }
        double[] sq = t.square();
        for (int s = -1; s <= 1; s += 2) spots.add(new Spot("patrol", world(t, (int) sq[0] + 8 * s, (int) sq[1]), Direction.NORTH, false));
        List<Person> out = new ArrayList<>();
        boolean[] used = new boolean[beds.size()];
        for (int shift = 0; shift < 2; shift++)
            for (String job : shift == 0 ? DAY : NIGHT)
                for (Spot s : spots) {
                    if (!s.job.equals(job)) continue;
                    int best = -1;
                    for (int k = shift; k < beds.size(); k += 2)
                        if (!used[k] && (best < 0 || beds.get(k).at.distSqr(s.at) < beds.get(best).at.distSqr(s.at))) best = k;
                    if (best < 0) break;
                    used[best] = true;
                    Bed b = beds.get(best);
                    boolean high = job.equals("guard_wall");
                    BlockPos foot = high ? feet.stream().min(Comparator.comparingDouble(f -> f.distSqr(s.at))).orElse(null) : null;
                    BlockPos homeDoor = b.castle ? s.castle ? null : castleGate : b.door; // the castle's men keep inside it for a post inside it
                    BlockPos workDoor = foot != null ? foot : s.castle && !b.castle && job.equals("guard_castle") ? castleGate : null;
                    out.add(new Person(first + out.size(), job, (int) Math.floorMod(TownResidents.mix(first + out.size(), 13), (long) FACES), b.at, homeDoor, null,
                            s.at, s.facing, workDoor, paceTo.get(s.at), shift == 1));
                }
        return out;
    }

    // ---- his watch ----

    /** Whether he is on watch at clock time: each a few minutes early or late, so the change of watch is not all at once. */
    static boolean onDuty(long clock, Person p) {
        int minute = (int) ((Math.floorMod(clock, Calendar.CLOCK_DAY) * 60 / 1000 + 360) % 1440);
        int t = Math.floorMod(minute + (int) Math.floorMod(TownResidents.mix(p.slot(), 5) >>> 8, 21L) - 10, 1440);
        return p.late() ? t >= 19 * 60 || t < 7 * 60 : t >= 6 * 60 && t < 20 * 60;
    }

    /** One of the town's watch, set down where his watch says: at his post, or abed. */
    static TownWatch make(ServerLevel level, TownResidents.Town town, Person p, int gen) {
        TownWatch w = TYPE.get().create(level, EntitySpawnReason.EVENT);
        if (w == null) return null;
        w.home = town;
        w.person = p;
        w.entityData.set(FACE, (int) Math.floorMod(TownResidents.mix(p.look() + 31L * gen, town.key()), (long) FACES));
        boolean duty = onDuty(town.clock().applyAsLong(level), p);
        BlockPos at = duty ? p.post() : TownResident.bedside(level, p.bed());
        w.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, p.facing().toYRot(), 0);
        w.posted = duty;
        if (duty) w.takePost();
        else w.lieDown(level);
        return w;
    }

    /** A reserve the barracks turns out in an alarm (TownAlarm): from its door, till {@code until}; never saved. */
    static @Nullable TownWatch reserve(ServerLevel level, TownResidents.Town town, BlockPos door, boolean bow, long until) {
        TownWatch w = TYPE.get().create(level, EntitySpawnReason.EVENT);
        if (w == null) return null;
        w.home = town; // answers his town's calls; with no person he keeps no watch
        w.entityData.set(FACE, level.getRandom().nextInt(FACES));
        w.snapTo(door.getX() + 0.5, door.getY(), door.getZ() + 0.5, level.getRandom().nextFloat() * 360, 0);
        w.setup(door, bow);
        w.reserve(until);
        return level.addFreshEntity(w) ? w : null;
    }

    @Override
    protected boolean free() {
        return person == null || posted && going == null && !isSleeping();
    }

    @Override
    public boolean isImmobile() {
        return super.isImmobile() || isSleeping();
    }

    @Override
    public boolean shouldBeSaved() {
        return person == null && until == 0 && super.shouldBeSaved();
    }

    @Override
    public boolean removeWhenFarAway(double distance) {
        return false;
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (home != null && person != null && level() instanceof ServerLevel level) TownResidents.died(level, home, person.slot());
        if (isSleeping()) stopSleeping();
    }

    @Override
    public void aiStep() {
        // abed his mind does not run (isImmobile): the watch's hour wakes him
        if (isSleeping() && person != null && home != null && tickCount % 20 == 0 && level() instanceof ServerLevel level && onDuty(home.clock().applyAsLong(level), person))
            stopSleeping();
        super.aiStep();
    }

    @Override
    public void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (person == null || home == null || isRemoved()) return;
        if (tickCount % 20 == 0) near = TownResident.watched || level.hasNearbyAlivePlayer(getX(), getY(), getZ(), TownResident.NEAR);
        boolean duty = onDuty(home.clock().applyAsLong(level), person);
        if (isSleeping()) {
            if (!duty) return;
            stopSleeping();
        }
        if (getTarget() != null) { // the fight first, then on his way again
            fought = true;
            return;
        }
        if (fought) { // called away from his post or his way: back along the roads from where he stands
            fought = false;
            if (going != null || posted && distanceToSqr(Vec3.atCenterOf(person.post())) > 16 * 16) {
                if (going == null) going = duty;
                start(level, going);
            }
        }
        if (going == null ? posted != duty : going != duty) start(level, duty);
        if (going != null) walk(level);
        else if (posted && person.job().equals("gatekeeper") && tickCount % 10 == 0) keepGate(level, null);
    }

    /** Off to his post ({@code toPost}) or his bed: out of the door, along the roads, in at the other door. */
    private void start(ServerLevel level, boolean toPost) {
        way.clear();
        BlockPos homeDoor = person.homeDoor(), workDoor = person.workDoor();
        BlockPos from = going != null ? null : toPost ? homeDoor : workDoor, into = toPost ? workDoor : homeDoor; // turned back on the way: from where he stands
        BlockPos end = toPost ? person.post() : TownResident.bedside(level, person.bed());
        if (from != null) way.add(from);
        if (from != null || into != null) way.addAll(home.ways().between(from != null ? from : blockPosition(), into != null ? into : end));
        if (into != null) way.add(into);
        way.add(end);
        going = toPost;
        posted = false;
        next = tries = still = hopTicks = 0;
        hop();
    }

    private void hop() {
        BlockPos t = way.get(next);
        getNavigation().moveTo(t.getX() + 0.5, t.getY(), t.getZ() + 0.5, 0.75);
    }

    private void walk(ServerLevel level) {
        BlockPos t = way.get(next);
        boolean last = next == way.size() - 1;
        Vec3 to = Vec3.atBottomCenterOf(t);
        double off = to.subtract(position()).horizontalDistance();
        if (off < (last ? 0.7 : 1.6) && Math.abs(to.y - getY()) < 2) {
            if (last) {
                arrive(level);
                return;
            }
            next++;
            tries = still = hopTicks = 0;
            if (near) hop();
            return;
        }
        if (!near) { // nobody to see him: from waypoint to waypoint
            getNavigation().stop();
            if (tickCount % 40 == 0) teleportTo(to.x, to.y, to.z);
            return;
        }
        if (last && off < 1.8 && Math.abs(to.y - getY()) < 0.6) { // the last step onto his spot, straight: vanilla's path calls itself done a block short
            getNavigation().stop();
            getMoveControl().setWantedPosition(to.x, to.y, to.z, 0.5);
        } else if (getNavigation().isDone() || tickCount % 60 == 0) hop();
        if (tickCount % 20 == 0) {
            TownNight.passGate(level, this); // the watch calls up to have a shut gate wound up for him
            still = position().distanceToSqr(lastPos) < 0.25 ? still + 20 : 0;
            lastPos = position();
        }
        if (still >= 60 || ++hopTicks > 900) {
            still = hopTicks = 0;
            if (++tries >= 3) {
                stuck++;
                com.mechanical.Mechanical.LOGGER.warn("Watchman {} ({}) got nowhere at {} on his way to {}, set down there", person.slot(), person.job(), blockPosition().toShortString(), t.toShortString());
                teleportTo(to.x, to.y, to.z);
                tries = 0;
            } else {
                getNavigation().stop();
                hop();
            }
        }
    }

    private void arrive(ServerLevel level) {
        way.clear();
        getNavigation().stop();
        posted = going;
        going = null;
        if (posted) takePost();
        else lieDown(level);
    }

    /** At his post he does what it asks: stands at a gate facing out, paces the wall walk, or walks the streets round the square. */
    private void takePost() {
        switch (person.job()) {
            case "guard_wall" -> setupWall(person.post(), person.rest() != null ? person.rest() : person.post());
            case "patrol" -> setup(person.post(), (person.slot() & 1) == 1);
            default -> setupSentry(person.post(), person.facing().toYRot(), heraldry());
        }
        if (person.late()) { // the night watch carries a lantern
            setItemSlot(net.minecraft.world.entity.EquipmentSlot.OFFHAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.LANTERN));
            setDropChance(net.minecraft.world.entity.EquipmentSlot.OFFHAND, 0);
        }
    }

    private Heraldry heraldry() {
        Tribe t = town();
        return t != null ? Heraldry.of(t.id) : Heraldry.DEFAULT;
    }

    /** In his bed, or on the cot of the watch house (no bed: he lies down on it all the same). */
    private void lieDown(ServerLevel level) {
        BlockPos bed = person.bed();
        BlockState s = level.getBlockState(bed);
        clearHome();
        if (s.getBlock() instanceof BedBlock) {
            startSleeping(bed);
            return;
        }
        if (s.isAir()) return; // nothing to lie on: stands by it
        double top = s.getCollisionShape(level, bed).isEmpty() ? 0.5 : s.getCollisionShape(level, bed).max(Direction.Axis.Y);
        setPos(bed.getX() + 0.5, bed.getY() + top, bed.getZ() + 0.5);
        setPose(Pose.SLEEPING);
        setSleepingPos(bed);
        setDeltaMovement(Vec3.ZERO);
    }

    // ---- the gatekeeper ----

    /** Standing bad enough to be kept out at night: anything below neutral. */
    static boolean unwelcome(@Nullable Tribe town, Player player) {
        return town != null && !player.isCreative() && town.reputation(player) < 0;
    }

    /** At night, whoever comes to his gate: wound up for a moment for one in good standing, turned away with a word for one in bad. */
    void keepGate(ServerLevel level, @Nullable List<? extends Player> callers) {
        GateWinchBlockEntity w = TownNight.winch(level, person.post(), 16);
        if (w == null || w.broken()) return;
        boolean dark = w.night != null ? w.night.getAsBoolean() : level.isDarkOutside();
        if (!dark) return;
        BlockPos m = w.middle();
        Tribe town = town();
        long now = level.getGameTime();
        for (Player p : callers != null ? callers : level.getEntitiesOfClass(Player.class, new AABB(m).inflate(7, 4, 7), p -> p.isAlive() && !p.isSpectator())) {
            boolean bad = unwelcome(town, p);
            if (!bad) w.letThrough(now + 100);
            Long last = spoke.get(p.getUUID());
            if (last != null && now - last < (bad ? 200 : 1200)) continue;
            spoke.put(p.getUUID(), now);
            getLookControl().setLookAt(p);
            if (p instanceof ServerPlayer sp) {
                sp.sendSystemMessage(Component.translatable("entity.mechanical.town_watchman.says", getDisplayName(),
                        Component.translatable("entity.mechanical.town_watchman." + (bad ? "refuse" : "let_in") + "." + (char) ('a' + getRandom().nextInt(3)))));
                if (!bad) Towns.award(sp, "town_after_dark");
            }
        }
    }
}
