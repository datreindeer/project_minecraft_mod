package com.mechanical.village;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import java.util.ArrayList;
import java.util.List;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.capital.CapitalWorker;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.AbstractBedBlock;
import net.minecraft.world.level.block.BedBlock;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.pathfinder.Path;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Someone who lives in a town land (docs/town-lands-plan.md, phase 6): a Capital worker or craftsman in looks and motion, with a
 * day of its own. It sleeps in its bed, eats at home, works at its post (mode 2), takes its break on the square, and walks between
 * them along the town's roads, a short vanilla hop from one waypoint to the next, on the right-hand side of the road. Near a
 * player it walks every step; farther off it jumps from waypoint to waypoint. It is never saved: {@link TownResidents} keeps the
 * roster and sets each one down where the clock says whenever a player comes near. Its variant packs its look (bits 0-7: a
 * worker's job, then {@link #CITIZENS} + a citizen's role), gender (bit 8) and skin (bits 9-15).
 */
public class TownResident extends CapitalWorker implements MayorQuests.Ruler {
    public static final DeferredHolder<EntityType<?>, EntityType<TownResident>> TYPE = ENTITY_TYPES.registerEntityType("town_resident", TownResident::new,
            MobCategory.MISC, b -> b.sized(0.6F, 1.85F).eyeHeight(1.68F).clientTrackingRange(10).fireImmune());
    public static final DeferredItem<SpawnEggItem> EGG = ITEMS.registerItem("town_resident_spawn_egg", SpawnEggItem::new, p -> p.spawnEgg(TYPE.get()));

    /** Looks from here on are the Capital citizens' roles. */
    public static final int CITIZENS = com.mechanical.capital.WorkerJob.values().length;
    /** Within this of a player it walks every step. */
    static final double NEAR = 64;
    private static final double SPEED = 0.9;

    enum Place { BED, HOME, WORK, BREAK }

    /** Times a resident got nowhere for three tries and was set down on its next waypoint (the tests and the trial count them). */
    static int stuck;
    /** The tests and the trial: every resident walks every step, as if a player stood by. */
    static boolean watched;

    TownResidents.@Nullable Town town;
    TownResidents.@Nullable Person person;
    /** Where it is, or walks from; where it walks to (null when there). */
    Place at = Place.HOME;
    @Nullable Place going;
    final List<BlockPos> way = new ArrayList<>();
    int next;
    private int tries, still, hopTicks, yield, workTimer;
    private Vec3 lastPos = Vec3.ZERO;
    private boolean near = true;
    private final List<BlockPos> opened = new ArrayList<>();

    public TownResident(EntityType<? extends TownResident> type, Level level) {
        super(type, level);
        getNavigation().setCanOpenDoors(true);
        setPathfindingMalus(net.minecraft.world.level.pathfinder.PathType.TRAPDOOR, -1); // a shut trapdoor at head height (a shop's shutter) counts as open to the search
        getNavigation().setRequiredPathLength(128); // the search stops at 64 blocks walked: from a castle chamber round to its stair and back is more
    }

    public static void init() {}

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 8.0F, 1.0F) {
            @Override
            public boolean canUse() {
                return !isSleeping() && mode() != 2 && super.canUse();
            }
        });
    }

    /** Sets who it is; the look's gender and skin come with the variant. */
    void live(TownResidents.Town town, TownResidents.Person person, int variant) {
        this.town = town;
        this.person = person;
        entityData.set(VARIANT, CapitalWorker.placed(variant, true)); // the town's own furniture: no worksite of the model's
    }

    /** Sets it down at a place as if it had always been there: in bed asleep, at work, at home or on its break. */
    void settle(ServerLevel level, Place p) {
        at = p;
        going = null;
        way.clear();
        BlockPos s = spot(level, p);
        snapTo(s.getX() + 0.5, s.getY(), s.getZ() + 0.5, p == Place.WORK ? person.facing().toYRot() : getRandom().nextFloat() * 360, 0);
        yBodyRot = yHeadRot = getYRot();
        arrive(level);
    }

    @Override
    protected boolean mortal() {
        return true;
    }

    @Override
    public boolean shouldBeSaved() {
        return person == null && super.shouldBeSaved(); // an egg's keeps; a town's is set down again by the roster
    }

    @Override
    public void die(DamageSource source) {
        super.die(source);
        if (town != null && person != null && level() instanceof ServerLevel level) TownResidents.died(level, town, person.slot());
        if (isSleeping()) stopSleeping();
    }

    @Override
    public void tick() {
        long t = System.nanoTime();
        super.tick();
        TownResidentTrial.nanos += System.nanoTime() - t;
    }

    // ---- its day ----

    @Override
    protected void act(ServerLevel level) {
        if (person == null || town == null) {
            super.act(level);
            return;
        }
        if (hold > 0) { // someone spoke to it
            hold--;
            getNavigation().stop();
            return;
        }
        if (tickCount % 20 == 0) near = watched || level.hasNearbyAlivePlayer(getX(), getY(), getZ(), NEAR);
        if (TownNight.fight(this, level)) return; // a village's folk take on a foe themselves
        boolean flee = TownNight.flees(this, level);
        Place due = flee ? Place.HOME : TownResidents.due(town.clock().applyAsLong(level), person);
        if (flee && going != null && going != Place.HOME) start(level, due); // turns for home where it stands
        if (isSleeping()) {
            if (due == Place.BED) return;
            stopSleeping();
        }
        if (going == null && due != at) start(level, due);
        if (going != null) walk(level);
        else stay(level);
        if (!opened.isEmpty()) closeDoors(level);
    }

    /** The door's front cell (outside) a place lies behind, or null for one in the open. */
    private @Nullable BlockPos door(Place p) {
        return switch (p) {
            case BED, HOME -> person.homeDoor();
            case WORK -> person.workDoor();
            case BREAK -> person.rest() == null ? person.workDoor() : null;
        };
    }

    /** Where it stands at a place (beside its bed for the bed: it lies down from there). */
    BlockPos spot(ServerLevel level, Place p) {
        return switch (p) {
            case BED -> bedside(level, person.bed());
            case HOME -> person.homeSpot() != null ? stand(level, person.homeSpot()) : bedside(level, person.bed());
            case WORK -> stand(level, person.post());
            case BREAK -> person.rest() != null ? stand(level, person.rest()) : stand(level, person.post());
        };
    }

    /** p, or the nearest sound spot round it where something stands on p (a stall, a bench); p itself where none is loaded. */
    static BlockPos stand(Level level, BlockPos p) {
        if (!level.hasChunkAt(p) || sound(level, p)) return p;
        for (int r = 1; r <= 2; r++)
            for (int dy : new int[] {0, 1, -1})
                for (int dx = -r; dx <= r; dx++)
                    for (int dz = -r; dz <= r; dz++) {
                        BlockPos q = p.offset(dx, dy, dz);
                        if (Math.max(Math.abs(dx), Math.abs(dz)) == r && sound(level, q)) return q;
                    }
        return p;
    }

    /** The cell beside a bed someone gets up into (the bed's foot end when nothing else is free). */
    static BlockPos bedside(Level level, BlockPos bed) {
        BlockState s = level.getBlockState(bed);
        if (!(s.getBlock() instanceof BedBlock)) return stand(level, bed);
        Direction f = s.getValue(BedBlock.FACING);
        return AbstractBedBlock.findStandUpPosition(TYPE.get(), level, bed, f, f.toYRot()).map(BlockPos::containing).orElse(bed.above());
    }

    /** The waypoints from where it is to {@code to}: out of the door, along the roads, in at the other door, to the spot. */
    private void start(ServerLevel level, Place to) {
        BlockPos from = going != null || !way.isEmpty() ? null : door(at), into = door(to); // turned on its way, or after a fight: from where it stands
        way.clear();
        boolean same = from != null ? from.equals(into) : into == null && person.homeDoor() == null; // no doors at all: the castle's, who stay inside it
        if (!same) {
            BlockPos a = from != null ? from : blockPosition(), b = into != null ? into : spot(level, to);
            if (from != null) way.add(from);
            way.addAll(town.ways().between(a, b));
            if (into != null) way.add(into);
        }
        way.add(spot(level, to));
        going = to;
        next = 0;
        tries = still = hopTicks = 0;
        setMode(1);
        hop();
    }

    /** On its way again after a fight, or back to the place it left. */
    void resume(ServerLevel level) {
        start(level, going != null ? going : at);
    }

    private void hop() {
        BlockPos t = way.get(next);
        getNavigation().moveTo(t.getX() + 0.5, t.getY(), t.getZ() + 0.5, SPEED);
    }

    private void walk(ServerLevel level) {
        while (next < way.size() - 1 && level.hasChunkAt(way.get(next)) && !sound(level, way.get(next))) { // a waypoint on a fountain, a stall, a step: a block up, or passed over
            BlockPos up = way.get(next).above();
            if (sound(level, up)) way.set(next, up);
            else next++;
        }
        BlockPos t = way.get(next);
        boolean last = next == way.size() - 1;
        Vec3 to = Vec3.atBottomCenterOf(t);
        double off = to.subtract(position()).horizontalDistance();
        if (off < (last ? 0.4 : 1.6) && Math.abs(to.y - getY()) < 2) {
            if (last) {
                TownResidentTrial.arrivals++;
                at = going;
                going = null;
                arrive(level);
                return;
            }
            next++;
            tries = still = hopTicks = 0;
            if (near) hop();
            return;
        }
        if (!near) { // nobody to see it: from waypoint to waypoint, about a walker's pace
            getNavigation().stop();
            if (tickCount % 40 == 0) teleportTo(to.x, to.y, to.z);
            return;
        }
        if (yield > 0) {
            yield--;
            if (yield == 0) hop();
            return;
        }
        if (tickCount % 5 == 0 && giveWay(level)) return;
        if (last && off < 1.8 && Math.abs(to.y - getY()) < 0.6) { // the last step onto its spot, straight: vanilla's path calls itself done a block short
            getNavigation().stop();
            getMoveControl().setWantedPosition(to.x, to.y, to.z, SPEED * 0.6);
        } else if (getNavigation().isDone() || tickCount % 60 == 0) hop();
        openDoors(level);
        if (tickCount % 20 == 0) { // not moving (a detour round a stair still counts as moving)
            still = position().distanceToSqr(lastPos) < 0.25 ? still + 20 : 0;
            lastPos = position();
        }
        if (still >= 60 || ++hopTicks > 900) { // three seconds on the spot, or half a minute on one hop: look for the way again; at the third time set it down there
            still = hopTicks = 0;
            if (last && off < 1.5 && Math.abs(to.y - getY()) < 1.5) { // its spot, a step away past a table's edge: steps onto it
                teleportTo(to.x, to.y, to.z);
            } else if (++tries >= 3) {
                stuck++;
                Mechanical.LOGGER.warn("Town resident {} ({}) got nowhere at {} on its way to {}, set down there", person.slot(), person.job(), blockPosition().toShortString(), t.toShortString());
                teleportTo(to.x, to.y, to.z);
                tries = 0;
            } else {
                getNavigation().stop();
                hop();
            }
        }
    }

    /** A player just ahead: a step to the right and a moment's wait. */
    private boolean giveWay(ServerLevel level) {
        Player p = level.getNearestPlayer(this, 2.5);
        if (p == null || p.isSpectator()) return false;
        Vec3 ahead = Vec3.directionFromRotation(0, getYRot()), toPlayer = p.position().subtract(position()).multiply(1, 0, 1).normalize();
        if (ahead.dot(toPlayer) < 0.4) return false;
        getNavigation().stop();
        Vec3 right = new Vec3(-ahead.z, 0, ahead.x);
        getMoveControl().setWantedPosition(getX() + right.x * 1.5, getY(), getZ() + right.z * 1.5, SPEED);
        yield = 20;
        return true;
    }

    private void arrive(ServerLevel level) {
        way.clear();
        getNavigation().stop();
        switch (at) {
            case BED -> {
                if (level.getBlockState(person.bed()).getBlock() instanceof BedBlock) startSleeping(person.bed()); // no bed left: stands beside where it was
                setMode(0);
            }
            case WORK -> {
                BlockPos s = blockPosition();
                teleportTo(s.getX() + 0.5, getY(), s.getZ() + 0.5); // on the middle of its post, not half on the next block
                face(person.facing().toYRot());
                workTimer = 600 + getRandom().nextInt(1200);
                setMode(2);
            }
            default -> setMode(0);
        }
    }

    /** At work: works 30-90 s, stops for a breath of 5-15 s, works again, facing its work; elsewhere it stands easy. */
    private void stay(ServerLevel level) {
        if (at != Place.WORK) return;
        if (--workTimer <= 0) {
            setMode(mode() == 2 ? 0 : 2);
            workTimer = mode() == 2 ? 600 + getRandom().nextInt(1200) : 100 + getRandom().nextInt(200);
        }
        if (mode() == 2) face(person.facing().toYRot());
    }

    private void face(float yaw) {
        yBodyRot = yHeadRot = yaw;
        setYRot(yaw);
    }

    private void setMode(int m) {
        if (mode() != m) entityData.set(MODE, m);
    }

    // ---- doors: opened on its way, shut behind it ----

    private void openDoors(ServerLevel level) {
        Path path = getNavigation().getPath();
        if (path == null) return;
        for (int i = Math.max(0, path.getNextNodeIndex() - 1); i < Math.min(path.getNodeCount(), path.getNextNodeIndex() + 2); i++) {
            BlockPos d = path.getNodePos(i);
            BlockState s = level.getBlockState(d);
            if (DoorBlock.isWoodenDoor(level, d) && !s.getValue(DoorBlock.OPEN) && d.distToCenterSqr(position()) < 4.5) {
                ((DoorBlock) s.getBlock()).setOpen(this, level, s, d, true);
                opened.add(d);
            }
        }
    }

    private void closeDoors(ServerLevel level) {
        opened.removeIf(d -> {
            if (d.distToCenterSqr(position()) < 6.25 && going != null) return false;
            if (d.distToCenterSqr(position()) < 2.25) return false; // still in it
            BlockState s = level.getBlockState(d);
            if (s.getBlock() instanceof DoorBlock door && s.getValue(DoorBlock.OPEN)) door.setOpen(this, level, s, d, false);
            return true;
        });
    }

    // ---- talk; the lord or lady gives the town's quests (MayorQuests) ----

    /** The town it rules, found once (the tests set it: their land is no town land). */
    com.mechanical.people.@Nullable Tribe ruled;

    /** Whether this is the one who rules the town (the lord or the lady, by the town's seed). */
    public boolean rules() {
        return person != null && town != null && person.job().equals(TownResidents.ruler(town.key()));
    }

    @Override
    public com.mechanical.people.@Nullable Tribe ruled() {
        if (ruled == null && rules() && level() instanceof ServerLevel level) ruled = Towns.tribeAt(level, person.post());
        return ruled;
    }

    @Override
    public String who() {
        return "lord";
    }

    @Override
    public void answer(ServerPlayer player, int choice) {
        if (!rules()) return;
        if (choice == com.mechanical.people.TribeDialog.CHOOSE_QUEST) MayorQuests.open(player, this);
        else if (choice == com.mechanical.people.TribeDialog.CHOOSE_CAPITAL) MayorQuests.capital(player, this);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (player instanceof ServerPlayer sp && person != null) {
            if (isSleeping()) {
                sp.sendOverlayMessage(Component.translatable("entity.mechanical.town_resident.asleep"));
                return InteractionResult.SUCCESS;
            }
            hold = 100; // halts to hear them out
            getNavigation().stop();
            Towns.award(sp, "town_neighbour");
            if (hand == InteractionHand.MAIN_HAND && rules()) {
                MayorQuests.talk(sp, this);
                return InteractionResult.SUCCESS;
            }
            com.mechanical.people.TribeDialog.open(sp, this, Component.translatable("entity.mechanical.town_resident." + TownResidents.lines(person.job()) + ".line." + (random.nextBoolean() ? "b" : "a")), 0);
            return InteractionResult.SUCCESS;
        }
        return super.mobInteract(player, hand);
    }
}
