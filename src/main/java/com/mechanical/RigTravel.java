package com.mechanical;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.animal.equine.AbstractHorse;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * What travels together through a waystone (worldgen.Waystones#teleport). A rig is a Travois, Cart, Wagon or Plough with
 * whoever pulls it, the second horse and a towed cart; passengers ride along on whatever they sit on. It is moved as it
 * stands, every part the same way over the ground, so no hitch is stretched.
 */
public final class RigTravel {
    /** How far from the stone (each way) the traveller may be put to find room for the whole rig. */
    private static final int SEARCH = 16;

    /**
     * The parts of {@code traveller}'s rig that move by themselves (passengers follow), the one the traveller is on or is
     * first. Empty without a rig: no vehicle, a parked one, one the traveller doesn't steer ({@link #steers}), or a
     * trader's caravan.
     */
    public static List<Entity> rig(Entity traveller) {
        Entity root = traveller.getRootVehicle();
        TravoisEntity head = root instanceof TravoisEntity t ? t : TravoisEntity.pulling(root);
        if (head == null && traveller instanceof Player player && root == player) {
            for (AbstractHorse h : player.level().getEntitiesOfClass(AbstractHorse.class, player.getBoundingBox().inflate(12), h -> h.getLeashHolder() == player))
                if ((head = TravoisEntity.pulling(h)) != null) break;
        }
        if (head == null) return List.of();
        while (head.puller() instanceof TravoisEntity ahead) head = ahead;
        Entity puller = head.puller();
        if (puller == null || !steers(traveller, head, puller)) return List.of();
        Set<Entity> parts = new LinkedHashSet<>();
        parts.add(root);
        parts.add(puller);
        for (TravoisEntity t = head; t != null; t = TravoisEntity.pulling(t)) {
            if (t instanceof CartEntity c && c.isCaravan() || t instanceof WagonEntity w && w.isCaravan()) return List.of();
            parts.add(t);
            if (t instanceof WagonEntity w && w.partner() != null) parts.add(w.partner());
        }
        return parts.stream().filter(e -> e == root || !e.isPassenger()).toList();
    }

    /**
     * May {@code traveller} take the rig along? Only pulling it, or riding or leading a horse of its team while no other
     * player rides the lead horse: a passenger can't carry off the driver and the load.
     */
    private static boolean steers(Entity traveller, TravoisEntity head, Entity puller) {
        if (puller == traveller) return true;
        if (!(puller instanceof AbstractHorse lead) || lead.getControllingPassenger() instanceof Player driver && driver != traveller) return false;
        AbstractHorse partner = head instanceof WagonEntity w ? w.partner() : null;
        for (AbstractHorse horse : partner == null ? List.of(lead) : List.of(lead, partner))
            if (traveller.getVehicle() == horse || horse.getLeashHolder() == traveller) return true;
        return false;
    }

    /**
     * Where each part of {@code rig} goes by the stone at {@code base}: all shifted alike, the first as near in front of the
     * runes as leaves every part on ground with room for it. Null if nowhere within {@link #SEARCH} blocks does.
     */
    public static Map<Entity, Vec3> room(ServerLevel level, BlockPos base, Direction face, List<Entity> rig) {
        // collision checks see an unloaded chunk as empty air
        for (int x = -2; x <= 2; x++) for (int z = -2; z <= 2; z++) level.getChunk((base.getX() >> 4) + x, (base.getZ() >> 4) + z);
        BlockPos front = base.relative(face, 2);
        List<BlockPos> tries = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(base.offset(-SEARCH, 0, -SEARCH), base.offset(SEARCH, 0, SEARCH))) tries.add(p.immutable());
        tries.sort(java.util.Comparator.comparingDouble(p -> p.distSqr(front)));
        Vec3 first = rig.get(0).position();
        next:
        for (BlockPos p : tries) {
            Map<Entity, Vec3> spots = new LinkedHashMap<>();
            for (Entity part : rig) {
                Vec3 offset = part.position().subtract(first);
                Vec3 at = ground(level, part, p.getX() + 0.5 + offset.x, base.getY(), p.getZ() + 0.5 + offset.z);
                if (at == null) continue next;
                spots.put(part, at);
            }
            return spots;
        }
        return null;
    }

    /** {@code part}'s place at x, z within three blocks of height {@code y}, or null. */
    private static Vec3 ground(ServerLevel level, Entity part, double x, int y, double z) {
        for (int step : new int[] {0, 1, -1, 2, -2, 3, -3}) {
            Vec3 at = new Vec3(x, y + step, z);
            if (fits(level, part, at)) return at;
        }
        return null;
    }

    private static boolean fits(ServerLevel level, Entity part, Vec3 at) {
        AABB box = part.getDimensions(part.getPose()).makeBoundingBox(at);
        if (level.noCollision(part, box.move(0, -0.5, 0))) return false; // nothing under it
        if (part instanceof AbstractHorse) box = box.expandTowards(0, 1.5, 0); // the rider
        // a wagon is far longer than its square box: check along its bed too
        double half = part instanceof WagonEntity ? WagonEntity.REAR : 0;
        Vec3 along = Vec3.directionFromRotation(0, part.getYRot());
        for (double d = -half; d <= half; d += 1) {
            AABB slice = box.move(along.scale(d));
            if (!level.noCollision(part, slice) || level.containsAnyLiquid(slice)) return false;
        }
        return true;
    }

    /**
     * Moves each part to its place, facing {@code yaw} (null: as it faces), with the carcasses that go along: on a player's
     * shoulders or hung on a horse's sides.
     */
    public static void move(ServerLevel level, Map<Entity, Vec3> spots, Float yaw) {
        // gathered before the move: a carcass left 12 blocks behind drops
        Map<CarcassEntity, Entity> bodies = new LinkedHashMap<>();
        for (Entity part : spots.keySet()) {
            for (Entity e : part.getSelfAndPassengers().toList()) {
                if (e instanceof Player p && CarcassHauling.hauled(p) instanceof CarcassEntity c && !c.isDragged()) bodies.put(c, e);
                if (e instanceof AbstractHorse horse) for (CarcassEntity c : HorseWork.sideCarcasses(horse)) bodies.put(c, e);
            }
        }
        spots.forEach((part, at) -> {
            part.teleportTo(level, at.x, at.y, at.z, Set.of(), yaw == null ? part.getYRot() : yaw, yaw == null ? part.getXRot() : 0, true);
            part.resetFallDistance();
            part.getPassengers().forEach(Entity::resetFallDistance);
        });
        // their next tick puts them back in place on the shoulders or the horse's side
        bodies.forEach((body, on) -> body.teleportTo(on.getX(), on.getY() + 1, on.getZ()));
    }

    private RigTravel() {}
}
