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
                    : kind == RiftMonster.Kind.ASH_HUSK ? 1.75F
                    : kind == RiftMonster.Kind.ASHEN_WRETCH ? 1.2F : 2.1F;
            MONSTERS.put(kind, ENTITY_TYPES.registerEntityType(kind.id(), (type, level) -> new RiftMonster(kind, type, level),
                    MobCategory.MONSTER, b -> b.sized(wide, high).eyeHeight(high * 0.85F).clientTrackingRange(8).fireImmune().noSave()));
        }
    }

    public static final DeferredHolder<EntityType<?>, EntityType<RiftBoss>> SUNLESS = ENTITY_TYPES.registerEntityType(
            "sunless_one", RiftBoss::new, MobCategory.MONSTER,
            b -> b.sized(2.4F, 6.0F).eyeHeight(5.2F).clientTrackingRange(10).fireImmune().noSave());
    /** Rift Wretches loose over the islands and out of fallen stones' craters (RiftFlyer). */
    public static final DeferredHolder<EntityType<?>, EntityType<RiftFlyer>> FREE_WRETCH = ENTITY_TYPES.registerEntityType(
            "free_wretch", RiftFlyer::new, MobCategory.MONSTER,
            b -> b.sized(1.1F, 0.9F).eyeHeight(0.6F).clientTrackingRange(10).fireImmune().noSave());
    /** At most this many wretches over one island, and none come down within this of the arrival. */
    private static final int FLOCK = 6;
    private static final double SAFE = 32;
    /** The boss's mark among the taken posts. */
    private static final int THRONE = -1;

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
        event.put(SUNLESS.get(), RiftBoss.createAttributes().build());
        event.put(FREE_WRETCH.get(), RiftFlyer.createAttributes().build());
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
        level.getEntitiesOfClass(RiftBoss.class, box).forEach(RiftBoss::discard);
        level.getEntitiesOfClass(RiftFlyer.class, box).forEach(RiftFlyer::discard);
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
        throne(level, player, n, taken);
        flock(level, player, n);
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

    /** Now and then a few wretches come down out of the red sky on whoever is under it, away from the arrival. */
    private static void flock(ServerLevel level, ServerPlayer player, int n) {
        var random = level.getRandom();
        if (player.getVehicle() instanceof RiftLift.Car) return; // a rider in the cage cannot fight them off
        if (random.nextInt(25) != 0 || !level.canSeeSky(player.blockPosition().above())) return;
        if (player.position().distanceTo(Rift.arrival(n)) < SAFE) return;
        BlockPos middle = Rift.centre(n);
        var box = new AABB(middle.getX() + RiftIsland.WEST, 0, middle.getZ() + RiftIsland.NORTH,
                middle.getX() + RiftIsland.EAST, 320, middle.getZ() + RiftIsland.SOUTH);
        int about = level.getEntitiesOfClass(RiftFlyer.class, box).size();
        double a = random.nextDouble() * Math.PI * 2;
        for (int i = 0, many = 2 + random.nextInt(2); i < many && about + i < FLOCK; i++) {
            RiftFlyer wretch = FREE_WRETCH.get().create(level, EntitySpawnReason.TRIGGERED);
            if (wretch == null) return;
            wretch.snapTo(player.getX() + Math.cos(a) * 24 + i * 2, Math.min(300, player.getY() + 16 + i), player.getZ() + Math.sin(a) * 24, 0, 0);
            wretch.setTarget(player);
            level.addFreshEntity(wretch);
        }
    }

    /** Someone stands on the throne floor: the Sunless One rises, or, if he is dead already, the way home is there. */
    private static void throne(ServerLevel level, ServerPlayer player, int n, Set<Integer> taken) {
        BlockPos arena = Rift.centre(n).offset(0, RiftBoss.ARENA_UP, -RiftBoss.ARENA_NORTH);
        if (player.getY() < arena.getY() - 1.5 || Math.hypot(player.getX() - arena.getX(), player.getZ() - arena.getZ()) > 31
                || !level.hasChunkAt(arena) || level.getBlockState(arena.below()).isAir()) return;
        if (RiftData.get(level.getServer()).slain(n)) {
            if (!level.getBlockState(arena.above()).is(RiftVictory.WAY_HOME.get()))
                level.setBlockAndUpdate(arena.above(), RiftVictory.WAY_HOME.get().defaultBlockState());
            return;
        }
        if (!taken.add(THRONE)) return;
        raisePillars(level, n, arena);
        RiftBoss boss = SUNLESS.get().create(level, EntitySpawnReason.TRIGGERED);
        if (boss == null) return;
        boss.snapTo(arena.getX() + 0.5, arena.getY(), arena.getZ() - 11.5, 0, 0);
        var here = level.players().stream().filter(p -> p.isAlive() && !p.isSpectator() && islandAt(p.blockPosition()) == n).toList();
        boss.rise(here.size());
        level.addFreshEntity(boss);
        here.forEach(p -> p.sendSystemMessage(net.minecraft.network.chat.Component.translatable("message.mechanical.rift.boss_wakes")));
        level.playSound(null, boss.blockPosition(), net.minecraft.sounds.SoundEvents.WITHER_SPAWN,
                net.minecraft.sounds.SoundSource.HOSTILE, 4.0F, 0.5F);
    }

    /** The arena's pillars as they were built, whatever the last fight left of them. */
    static void raisePillars(ServerLevel level, int n, BlockPos arena) {
        var plan = RiftIsland.plan(level.getServer());
        BlockPos middle = Rift.centre(n).atY(0);
        Set<BlockPos> wanted = new HashSet<>();
        for (int i = 0; i < 8; i++)
            for (BlockPos pos : RiftBoss.pillar(arena, i)) wanted.add(pos.subtract(middle));
        short[] b = plan.blocks();
        BlockPos.MutableBlockPos at = new BlockPos.MutableBlockPos();
        for (int i = 0; i < plan.size(); i++) {
            at.set(b[i * 4], b[i * 4 + 1], b[i * 4 + 2]);
            if (wanted.contains(at))
                level.setBlock(middle.offset(at), plan.palette()[b[i * 4 + 3]], net.minecraft.world.level.block.Block.UPDATE_CLIENTS
                        | net.minecraft.world.level.block.Block.UPDATE_KNOWN_SHAPE);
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
