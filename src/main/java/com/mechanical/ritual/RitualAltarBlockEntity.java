package com.mechanical.ritual;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Predicate;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.ritual.items.RitualEffects;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.network.protocol.Packet;
import net.minecraft.network.protocol.game.ClientGamePacketListener;
import net.minecraft.network.protocol.game.ClientboundBlockEntityDataPacket;
import net.minecraft.server.level.ServerBossEvent;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.BossEvent;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.OwnableEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

/**
 * A Ritual Circle's altar: which circle it is (level 1-5, biome group), who has used it up (synced, so each player's
 * client draws his own Eye: shut, open while a ritual runs, cracked once he has won it) and whether a ritual runs.
 * The run itself (docs/ritual-circles-plan.md "Rules decided by Claude"): {@link #begin} takes everyone standing in the
 * inner ring, a {@link Ritual#COUNTDOWN} in which leaving the ring drops you out, then the barrier seals
 * ({@link #barrier}) and the waves come. Losing every participant (dead, gone, logged out) fails it: the monsters go,
 * nothing is used up. The boss dying wins it: the survivors are added to {@link #usedBy}. A run is not saved: an
 * altar loaded with a ritual running has nobody in it and fails at once.
 * <p>Waves ({@link RitualWaves}): each comes out at the four obelisks after a {@link RitualWaves#TELL} of embers; the next
 * {@link Ritual#NEXT_WAVE} after the last of one dies; the last wave is the group's boss ({@link RitualBosses}). Any
 * monster that comes into the sealed arena some other way (a Necromancer's Draugr, a boss's adds) is one of the
 * ritual's. A win leaves each survivor his share in a {@link RitualCacheBlockEntity} by the altar ({@link RitualRewards}).
 */
public class RitualAltarBlockEntity extends BlockEntity {
    private int ritualLevel = 1;
    private Ritual.Group group = Ritual.Group.PLAINS;
    private final Set<UUID> usedBy = new HashSet<>();
    private boolean running, sealed;

    // the run, server only
    final Map<UUID, ServerPlayer> participants = new LinkedHashMap<>();
    int countdown, wave, waves, nextIn, started;
    final List<Mob> mobs = new ArrayList<>();
    /** The next wave, shown by its tell until {@link #tell} runs out; {@code bossNext} if it is the boss. */
    final List<Pending> pending = new ArrayList<>();
    boolean bossNext;
    int tell;
    @Nullable LivingEntity boss;
    @Nullable ServerBossEvent bar;

    public RitualAltarBlockEntity(BlockPos pos, BlockState state) {
        super(RitualBlocks.ALTAR_ENTITY.get(), pos, state);
    }

    public int ritualLevel() {
        return ritualLevel;
    }

    public Ritual.Group group() {
        return group;
    }

    public Set<UUID> usedBy() {
        return usedBy;
    }

    public boolean running() {
        return running;
    }

    /** The barrier stands (the countdown is over). */
    public boolean sealed() {
        return sealed;
    }

    public Map<UUID, ServerPlayer> participants() {
        return participants;
    }

    record Pending(EntityType<? extends Mob> type, Vec3 at, boolean elite) {}

    public @Nullable LivingEntity boss() {
        return boss;
    }

    /** A fresh circle: this level and group, used by nobody. */
    public void setup(int level, Ritual.Group group) {
        this.ritualLevel = Mth.clamp(level, 1, Ritual.LEVELS);
        this.group = group;
        usedBy.clear();
        sync();
    }

    // ------------------------------------------------------------------ geometry

    /** The middle of the circle on its floor (the altar's own block stands on the floor). */
    public Vec3 centre() {
        return new Vec3(worldPosition.getX() + 0.5, worldPosition.getY(), worldPosition.getZ() + 0.5);
    }

    double across(double x, double z) {
        return Math.hypot(x - (worldPosition.getX() + 0.5), z - (worldPosition.getZ() + 0.5));
    }

    /** Standing inside the inner ring, on the floor or not far over it. */
    public boolean inRing(Entity e) {
        int floor = worldPosition.getY();
        return e.level() == level && across(e.getX(), e.getZ()) <= Ritual.INNER && e.getY() >= floor - 0.5 && e.getY() <= floor + Ritual.HEIGHT;
    }

    /** A block inside the barrier's cylinder (with its floor and lid). */
    public boolean inArena(BlockPos p) {
        int floor = worldPosition.getY();
        return across(p.getX() + 0.5, p.getZ() + 0.5) <= Ritual.BARRIER + 0.5 && p.getY() >= floor - 1 && p.getY() <= floor + Ritual.HEIGHT + 1;
    }

    // ------------------------------------------------------------------ the run

    /** Starts a ritual with these players (all standing in the ring, checked by Ritual.start). */
    public void begin(List<ServerPlayer> who) {
        if (!(level instanceof ServerLevel sl) || running || who.isEmpty()) return;
        participants.clear();
        for (ServerPlayer p : who) participants.put(p.getUUID(), p);
        running = true;
        sealed = false;
        countdown = Ritual.COUNTDOWN;
        wave = nextIn = 0;
        waves = Ritual.waves(ritualLevel);
        Ritual.RUNNING.add(this);
        Vec3 c = centre();
        sl.playSound(null, worldPosition, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 1.5F, 0.6F);
        sl.sendParticles(RitualProps.flame(RitualProps.look(group)), c.x, c.y + 2.4, c.z, 30, 0.6, 0.3, 0.6, 0.02);
        started = who.size();
        for (ServerPlayer p : who) {
            p.sendSystemMessage(Component.translatable("message.mechanical.ritual.begins"));
            award(p, "ritual_start");
        }
        sync();
        hudAll();
    }

    void serverTick() {
        if (!running || !(level instanceof ServerLevel sl)) return;
        participants.values().removeIf(p -> {
            boolean out = !p.isAlive() || p.hasDisconnected() || p.isRemoved() || p.isSpectator();
            if (out) left(p, "message.mechanical.ritual.out");
            return out;
        });
        if (!sealed) {
            participants.values().removeIf(p -> {
                if (inRing(p)) return false;
                left(p, "message.mechanical.ritual.dropped");
                return true;
            });
            if (participants.isEmpty()) {
                fail();
                return;
            }
            if (--countdown > 0) {
                if (countdown % 20 == 0) hudAll();
                return;
            }
            sealed = true;
            sl.playSound(null, worldPosition, SoundEvents.BEACON_ACTIVATE, SoundSource.BLOCKS, 2.0F, 0.5F);
            for (ServerPlayer p : participants.values()) p.sendOverlayMessage(Component.translatable("message.mechanical.ritual.sealed"));
            sync();
            startWave(1);
            return;
        }
        if (participants.isEmpty()) {
            fail();
            return;
        }
        barrier(sl, sl.players());
        mobs.removeIf(m -> !m.isAlive() || m.isRemoved());
        if (tell > 0) {
            showTell(sl);
        } else if (boss != null) {
            if (bar != null) bar.setProgress(Mth.clamp(boss.getHealth() / boss.getMaxHealth(), 0, 1));
            if (boss.getHealth() <= 0) {
                win();
                return;
            }
            if (boss.isRemoved()) { // gone without dying (Peaceful, despawned): nobody won
                fail();
                return;
            }
        } else if (mobs.isEmpty()) {
            if (nextIn <= 0) nextIn = Ritual.NEXT_WAVE;
            else if (--nextIn == 0) startWave(wave + 1);
        }
        if (sl.getGameTime() % 20 == 0) {
            for (LivingEntity e : all()) if (e instanceof Mob m && (m.getTarget() == null || !m.getTarget().isAlive())) m.setTarget(nearest(m));
            for (Mob m : monsters(sl)) free(m);
        }
        if (sl.getGameTime() % 10 == 0) hudAll();
    }

    private List<LivingEntity> all() {
        List<LivingEntity> out = new ArrayList<>(mobs);
        if (boss != null && boss.isAlive()) out.add(boss);
        return out;
    }

    private @Nullable ServerPlayer nearest(LivingEntity m) {
        ServerPlayer best = null;
        for (ServerPlayer p : participants.values()) if (best == null || p.distanceToSqr(m) < best.distanceToSqr(m)) best = p;
        return best;
    }

    /** Wave {@code n} begins with its tell: the last is the boss, at the altar's far side; the others at the obelisks. */
    void startWave(int n) {
        if (!(level instanceof ServerLevel sl)) return;
        wave = n;
        nextIn = 0;
        pending.clear();
        bossNext = n >= waves;
        if (!bossNext) {
            int count = RitualWaves.count(ritualLevel, n, participants.size()), elites = RitualWaves.elites(ritualLevel, count);
            for (int i = 0; i < count; i++) {
                Vec3 at = Vec3.atBottomCenterOf(RitualCircle.spawnPoint(worldPosition, i % 4))
                        .add((sl.getRandom().nextDouble() - 0.5) * 2, 0, (sl.getRandom().nextDouble() - 0.5) * 2);
                pending.add(new Pending(RitualWaves.roll(group, ritualLevel, sl.getRandom()), at, i < elites));
            }
        }
        tell = RitualWaves.TELL;
        showTell(sl);
        hudAll();
    }

    /** On the open floor between the dais and the north brazier. */
    private Vec3 bossSpot() {
        return centre().add(0, 0, -4.5);
    }

    /** The tell's embers on every spot a monster of the coming wave will stand; at its end they are there. */
    private void showTell(ServerLevel sl) {
        if (bossNext) RitualWaves.tell(sl, bossSpot(), tell);
        else for (int i = 0; i < 4; i++) RitualWaves.tell(sl, Vec3.atBottomCenterOf(RitualCircle.spawnPoint(worldPosition, i)), tell);
        if (--tell > 0) return;
        if (bossNext) {
            spawnBoss(sl);
            return;
        }
        for (Pending p : pending) {
            Mob m = RitualWaves.make(sl, p.type(), p.at(), ritualLevel, p.elite());
            if (m == null) continue;
            m.addTag(Ritual.MOB_TAG);
            m.setTarget(nearest(m));
            if (sl.addFreshEntity(m)) mobs.add(m);
        }
        for (int i = 0; i < 4; i++) RitualWaves.arrive(sl, Vec3.atBottomCenterOf(RitualCircle.spawnPoint(worldPosition, i)));
        pending.clear();
        hudAll();
    }

    private void spawnBoss(ServerLevel sl) {
        LivingEntity b = RitualBosses.spawn(sl, group, bossSpot(), ritualLevel, participants.size());
        if (b == null) {
            fail();
            return;
        }
        mobs.remove(b); // taken in by Ritual.onJoin as it came into the arena
        boss = b;
        b.addTag(Ritual.BOSS_TAG);
        b.addTag(Ritual.MOB_TAG);
        float hp = Ritual.bossHealth(ritualLevel, participants.size());
        b.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
        b.setHealth(hp);
        b.getPersistentData().putFloat(RitualWiring.DAMAGE_TAKEN, Ritual.bossDamageTaken(ritualLevel, participants.size()));
        if (b instanceof Mob m) m.setTarget(nearest(m));
        bar = new ServerBossEvent(UUID.randomUUID(), b.getName(), BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
        for (ServerPlayer p : participants.values()) bar.addPlayer(p);
        RitualWaves.arrive(sl, bossSpot());
        sl.playSound(null, worldPosition, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0F, 0.7F);
        hudAll();
    }

    /** A monster that came into the sealed arena by other means than a wave (raised, summoned, split): one of the ritual's. */
    void takeIn(Mob m) {
        if (!sealed || mobs.contains(m) || m == boss) return;
        m.addTag(Ritual.MOB_TAG);
        mobs.add(m);
    }

    /** Every monster of this ritual: the waves', the boss, and what the boss brought itself (tagged, not in {@link #mobs}). */
    private Set<Mob> monsters(ServerLevel sl) {
        Set<Mob> out = new HashSet<>(near(sl, m -> m.entityTags().contains(Ritual.MOB_TAG)));
        for (LivingEntity e : all()) if (e instanceof Mob m) out.add(m);
        return out;
    }

    private List<Mob> near(ServerLevel sl, Predicate<Mob> which) {
        double r = Ritual.BARRIER + 5;
        return sl.getEntitiesOfClass(Mob.class, new AABB(centre(), centre()).inflate(r, 0, r).expandTowards(0, Ritual.HEIGHT + 4, 0).expandTowards(0, -4, 0),
                m -> m.isAlive() && which.test(m));
    }

    /** Moves a monster that stands in a block (an obelisk, the dais, a stone) to the nearest open spot in the arena. */
    void free(Mob m) {
        if (m.noPhysics || m.isPassenger() || fits(m, m.position())) return;
        for (double r = 0; r <= 5; r += 0.5)
            for (int i = 0, n = r == 0 ? 1 : 12; i < n; i++)
                for (double up = 0; up <= 1; up += 0.5) {
                    double a = i * Math.PI * 2 / n;
                    Vec3 to = m.position().add(Math.cos(a) * r, up, Math.sin(a) * r);
                    if (across(to.x, to.z) > Ritual.BARRIER - 0.1 - m.getBbWidth() / 2 || !fits(m, to)) continue;
                    m.teleportTo(to.x, to.y, to.z);
                    return;
                }
    }

    private static boolean fits(Mob m, Vec3 at) {
        return m.level().noBlockCollision(m, m.getDimensions(m.getPose()).makeBoundingBox(at).deflate(0.02));
    }

    /** Someone's own that came in with him: his pet, his mount, the guards his Crown of the Mound raised. */
    private boolean companion(Mob m) {
        return RitualEffects.isGuard(m) || m instanceof OwnableEntity o && o.getOwnerReference() != null && participants.containsKey(o.getOwnerReference().getUUID())
                || m.hasExactlyOnePlayerPassenger() || m.getLeashHolder() instanceof ServerPlayer p && participants.containsKey(p.getUUID());
    }

    /**
     * The wall: participants that reach it are pushed back, any that are past it (a teleport, a mount, another
     * dimension) are put back inside; other players are put outside; the ritual's monsters are kept in, and any other creature (an animal,
     * a villager, a monster of the night) out.
     */
    void barrier(ServerLevel sl, Iterable<ServerPlayer> others) {
        Vec3 c = centre();
        double top = c.y + Ritual.HEIGHT;
        for (ServerPlayer p : participants.values()) {
            if (p.level() != sl) {
                Ritual.move(p, sl, c.x + 2.5, c.y, c.z);
                continue;
            }
            double dx = p.getX() - c.x, dz = p.getZ() - c.z, d = Math.max(1.0E-3, Math.hypot(dx, dz));
            boolean over = p.getY() + p.getBbHeight() > top + 0.2, under = p.getY() < c.y - 4;
            if (d > Ritual.BARRIER || over || under) {
                if (p.isPassenger()) p.stopRiding();
                double k = d > Ritual.BARRIER - 1.2 ? (Ritual.BARRIER - 1.2) / d : 1;
                Ritual.move(p, sl, c.x + dx * k, Mth.clamp(p.getY(), c.y, top - p.getBbHeight() - 0.2), c.z + dz * k);
            } else if (d > Ritual.BARRIER - 0.8) {
                p.setDeltaMovement(-dx / d * 0.4, p.getDeltaMovement().y, -dz / d * 0.4);
                p.needsSync = true;
            }
        }
        for (ServerPlayer p : others) {
            if (participants.containsKey(p.getUUID()) || p.isSpectator() || p.isCreative() || p.level() != sl) continue;
            double dx = p.getX() - c.x, dz = p.getZ() - c.z, d = Math.hypot(dx, dz);
            if (d >= Ritual.BARRIER + 0.5 || p.getY() < c.y - 1.5 || p.getY() > top + 1) continue;
            if (d < 1.0E-3) {
                dx = 1;
                d = 1;
            }
            double k = (Ritual.BARRIER + 1.5) / d;
            if (p.isPassenger()) p.stopRiding();
            Ritual.move(p, sl, c.x + dx * k, p.getY(), c.z + dz * k);
        }
        for (Mob m : monsters(sl)) {
            double dx = m.getX() - c.x, dz = m.getZ() - c.z, d = Math.hypot(dx, dz), reach = Ritual.BARRIER - 0.1 - m.getBbWidth() / 2;
            if (d > reach || m.getY() > top || m.getY() < c.y - 4) {
                double k = d > reach ? (reach - 0.1) / d : 1;
                m.teleportTo(c.x + dx * k, Mth.clamp(m.getY(), c.y, Math.max(c.y, top - m.getBbHeight())), c.z + dz * k);
                free(m);
            }
        }
        for (Mob m : near(sl, m -> !m.entityTags().contains(Ritual.MOB_TAG) && !mobs.contains(m) && m != boss && !m.isPassenger() && !companion(m))) {
            double dx = m.getX() - c.x, dz = m.getZ() - c.z, d = Math.hypot(dx, dz), reach = Ritual.BARRIER + 0.1 + m.getBbWidth() / 2;
            if (d >= reach || m.getY() > top + 1) continue;
            if (d > reach - 1) m.teleportTo(c.x + dx / d * reach, m.getY(), c.z + dz / d * reach); // walked into it
            else {
                BlockPos out = Ritual.outside(sl, this, m.getX(), m.getZ()); // stood in the circle as it sealed
                m.teleportTo(out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
            }
        }
    }

    /** The boss is dead: every participant still in has used the circle up, and finds his reward in the cache. */
    void win() {
        if (level instanceof ServerLevel sl) {
            Vec3 c = centre();
            sl.playSound(null, worldPosition, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 2.0F, 0.5F);
            sl.playSound(null, worldPosition, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 1.5F, 0.7F);
            sl.sendParticles(ParticleTypes.LAVA, c.x, c.y + 2.4, c.z, 20, 0.5, 0.3, 0.5, 0.1);
        }
        RitualCacheBlockEntity cache = cache();
        for (ServerPlayer p : participants.values()) {
            usedBy.add(p.getUUID());
            if (cache != null && level instanceof ServerLevel sl) cache.give(p.getUUID(), RitualRewards.roll(sl, p, ritualLevel, group, sl.getRandom()));
            p.sendSystemMessage(Component.translatable("message.mechanical.ritual.won"));
            award(p, "ritual_win");
            if (ritualLevel == Ritual.LEVELS) award(p, "ritual_true_form");
            if (started == 1) award(p, "ritual_solo");
        }
        end();
    }

    /** A Folklore-tab advancement granted from here (gen_advancements.py, by_code). */
    static void award(ServerPlayer p, String id) {
        var holder = p.level().getServer().getAdvancements().get(Identifier.fromNamespaceAndPath(Mechanical.MODID, "folklore/" + id));
        if (holder != null) p.getAdvancements().award(holder, "done");
    }

    /** Where the cache stands: two blocks north of the altar, on the floor. */
    public BlockPos cachePos() {
        return worldPosition.north(2);
    }

    /** The cache by the altar, set there if it is not yet. */
    private @Nullable RitualCacheBlockEntity cache() {
        if (level == null) return null;
        BlockPos at = cachePos();
        if (!level.getBlockState(at).is(RitualBlocks.CACHE.get())) level.setBlock(at, RitualBlocks.CACHE.get().defaultBlockState(), Block.UPDATE_ALL);
        return level.getBlockEntity(at) instanceof RitualCacheBlockEntity c ? c : null;
    }

    /** Nobody left: the circle stays unused. */
    void fail() {
        if (level instanceof ServerLevel sl) {
            for (ServerPlayer p : sl.players())
                if (p.distanceToSqr(centre()) < 32 * 32) p.sendSystemMessage(Component.translatable("message.mechanical.ritual.failed"));
            sl.playSound(null, worldPosition, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 1.5F, 0.5F);
        }
        end();
    }

    private void end() {
        if (level instanceof ServerLevel sl)
            for (LivingEntity m : all()) {
                if (!m.isAlive()) continue;
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, m.getX(), m.getY() + 1, m.getZ(), 12, 0.3, 0.6, 0.3, 0.02);
                sl.sendParticles(RitualProps.flame(RitualProps.look(group)), m.getX(), m.getY() + 1, m.getZ(), 8, 0.3, 0.6, 0.3, 0.02);
                m.discard();
            }
        mobs.clear();
        pending.clear();
        bossNext = false;
        tell = 0;
        boss = null;
        if (bar != null) bar.removeAllPlayers();
        bar = null;
        for (ServerPlayer p : participants.values()) Ritual.hud(p, null);
        participants.clear();
        running = sealed = false;
        countdown = wave = nextIn = 0;
        Ritual.RUNNING.remove(this);
        sync();
    }

    /** A participant is out (dead, gone, left the ring in the countdown). */
    private void left(ServerPlayer p, String message) {
        if (bar != null) bar.removePlayer(p);
        Ritual.hud(p, null);
        if (!p.hasDisconnected()) p.sendSystemMessage(Component.translatable(message));
    }

    private void hudAll() {
        for (ServerPlayer p : participants.values()) Ritual.hud(p, this);
    }

    /** Enemies of this wave still alive. */
    public int enemiesLeft() {
        return mobs.size() + pending.size() + (boss != null && boss.isAlive() || bossNext && tell > 0 ? 1 : 0);
    }

    // ------------------------------------------------------------------ saving and sync

    private void sync() {
        setChanged();
        if (level != null) level.sendBlockUpdated(worldPosition, getBlockState(), getBlockState(), Block.UPDATE_ALL);
    }

    @Override
    public void setRemoved() {
        super.setRemoved();
        Ritual.RUNNING.remove(this);
        if (bar != null) bar.removeAllPlayers();
    }

    @Override
    protected void saveAdditional(ValueOutput output) {
        super.saveAdditional(output);
        output.putInt("level", ritualLevel);
        output.putString("group", group.key());
        output.store("used_by", UUIDUtil.CODEC.listOf(), List.copyOf(usedBy));
        output.putBoolean("running", running);
        output.putBoolean("sealed", sealed);
    }

    @Override
    protected void loadAdditional(ValueInput input) {
        super.loadAdditional(input);
        ritualLevel = Mth.clamp(input.getIntOr("level", 1), 1, Ritual.LEVELS);
        group = Ritual.Group.of(input.getStringOr("group", "plains"));
        usedBy.clear();
        input.read("used_by", UUIDUtil.CODEC.listOf()).ifPresent(usedBy::addAll);
        running = input.getBooleanOr("running", false);
        sealed = input.getBooleanOr("sealed", false);
    }

    @Override
    public void onLoad() {
        super.onLoad();
        if (running && level instanceof ServerLevel) Ritual.RUNNING.add(this); // nobody is in it: it fails on its first tick
    }

    @Override
    public Packet<ClientGamePacketListener> getUpdatePacket() {
        return ClientboundBlockEntityDataPacket.create(this);
    }

    @Override
    public CompoundTag getUpdateTag(HolderLookup.Provider registries) {
        return saveCustomOnly(registries);
    }
}
