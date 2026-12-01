package com.mechanical.rift;

import static com.mechanical.Mechanical.ENTITY_TYPES;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;

import com.mechanical.Mechanical;
import com.mechanical.people.LostWatcher;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.phys.AABB;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/** The Rift's creatures and the Lost Watcher: their registrations, and who is set at which post and when. */
public final class RiftCreatures {
    public static final Map<RiftMonster.Kind, DeferredHolder<EntityType<?>, EntityType<RiftMonster>>> MONSTERS =
            new EnumMap<>(RiftMonster.Kind.class);

    static {
        for (RiftMonster.Kind kind : RiftMonster.Kind.values()) {
            float wide = kind == RiftMonster.Kind.GATEWARDEN ? 1.7F : kind == RiftMonster.Kind.BLOODBOUND_KNIGHT ? 0.8F : 0.65F;
            float high = kind == RiftMonster.Kind.GATEWARDEN ? 3.8F : kind == RiftMonster.Kind.BLOODBOUND_KNIGHT ? 2.25F
                    : kind == RiftMonster.Kind.ASH_HUSK ? 1.75F : 2.1F;
            MONSTERS.put(kind, ENTITY_TYPES.registerEntityType(kind.id(), (type, level) -> new RiftMonster(kind, type, level),
                    MobCategory.MONSTER, b -> b.sized(wide, high).eyeHeight(high * 0.85F).clientTrackingRange(8).fireImmune().noSave()));
        }
    }

    /** A post wakes when someone comes this near (but not so near that its keeper appears in their face). */
    private static final double WAKE = 42, TOO_NEAR = 12;
    /** Island number to the posts that have had their keeper since the island was last empty. */
    private static final Map<Integer, Set<Integer>> TAKEN = new HashMap<>();

    public static void init(IEventBus modEventBus) {
        modEventBus.addListener(RiftCreatures::attributes);
    }

    private static void attributes(EntityAttributeCreationEvent event) {
        MONSTERS.forEach((kind, type) -> event.put(type.get(), kind.attributes().build()));
        event.put(com.mechanical.people.StoneWatchers.LOST_WATCHER.get(), LostWatcher.createAttributes().build());
    }

    /** The number of the island in whose square of the grid {@code pos} lies. */
    static int islandAt(BlockPos pos) {
        int x = Math.floorDiv(pos.getX() + Rift.SPACING / 2, Rift.SPACING), z = Math.floorDiv(pos.getZ() + Rift.SPACING / 2, Rift.SPACING);
        return z * Rift.PER_ROW + x;
    }

    /** Everyone left island {@code n}: its creatures are gone, and the next to come finds them all at their posts. */
    static void reset(ServerLevel level, int n) {
        if (TAKEN.remove(n) == null) return;
        BlockPos middle = Rift.centre(n);
        var box = new AABB(middle.getX() + RiftIsland.WEST, 0, middle.getZ() + RiftIsland.NORTH,
                middle.getX() + RiftIsland.EAST, 320, middle.getZ() + RiftIsland.SOUTH);
        level.getEntitiesOfClass(RiftMonster.class, box).forEach(RiftMonster::discard);
    }

    /** Resets every island nobody is on. */
    static void emptied(ServerLevel level) {
        for (int n : java.util.List.copyOf(TAKEN.keySet()))
            if (level.players().stream().noneMatch(p -> p.isAlive() && islandAt(p.blockPosition()) == n)) reset(level, n);
    }

    static void forgetAll() {
        TAKEN.clear();
    }

    /** Sets a keeper at every post this player has come near. */
    static void wake(ServerLevel level, ServerPlayer player, int n) {
        BlockPos middle = Rift.centre(n);
        var posts = RiftIsland.plan(level.getServer()).features().posts();
        Set<Integer> taken = TAKEN.computeIfAbsent(n, k -> new HashSet<>());
        for (int i = 0; i < posts.size(); i++) {
            if (taken.contains(i)) continue;
            var post = posts.get(i);
            BlockPos at = middle.atY(0).offset(post.pos());
            double flat = Math.hypot(at.getX() + 0.5 - player.getX(), at.getZ() + 0.5 - player.getZ());
            if (flat > WAKE || Math.abs(at.getY() - player.getY()) > 22 || flat < TOO_NEAR) continue;
            if (!level.hasChunkAt(at) || level.getBlockState(at.below()).isAir()) continue; // the island is still rising
            taken.add(i);
            if (post.kind() == RiftMonster.Kind.GATEWARDEN && RiftData.get(level.getServer()).fallen(n)) continue;
            RiftMonster monster = MONSTERS.get(post.kind()).get().create(level, EntitySpawnReason.TRIGGERED);
            if (monster == null) continue;
            monster.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, 0, 0);
            level.addFreshEntity(monster);
        }
    }

    /** The Lost Watcher kneels by the arrival of every island that anyone has come to. */
    static void keeper(ServerLevel level, int n) {
        BlockPos at = Rift.centre(n).atY(0).offset(RiftIsland.plan(level.getServer()).features().keeper());
        if (!level.hasChunkAt(at) || level.getBlockState(at.below()).isAir()) return;
        if (!level.getEntitiesOfClass(LostWatcher.class, new AABB(at).inflate(6)).isEmpty()) return;
        LostWatcher watcher = com.mechanical.people.StoneWatchers.LOST_WATCHER.get().create(level, EntitySpawnReason.TRIGGERED);
        if (watcher == null) return;
        watcher.settle(at);
        level.addFreshEntity(watcher);
    }

    private RiftCreatures() {}
}
