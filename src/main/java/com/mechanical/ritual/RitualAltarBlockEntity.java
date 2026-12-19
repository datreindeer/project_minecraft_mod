package com.mechanical.ritual;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.UUIDUtil;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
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
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * A Ritual Circle's altar: which circle it is (level 1-5, biome group), who has used it up (synced, so each player's
 * client draws his own Eye: shut, open while a ritual runs, cracked once he has won it) and whether a ritual runs.
 * The run itself (docs/ritual-circles-plan.md "Rules decided by Claude"): {@link #begin} takes everyone standing in the
 * inner ring, a {@link Ritual#COUNTDOWN} in which leaving the ring drops you out, then the barrier seals
 * ({@link #barrier}) and the waves come. Losing every participant (dead, gone, logged out) fails it: the monsters go,
 * nothing is used up. The boss dying wins it: the survivors are added to {@link #usedBy}. A run is not saved: an
 * altar loaded with a ritual running has nobody in it and fails at once.
 * <p>shortcut: phase 3 runs a dummy of one wave of three zombies and a named zombie boss; the real waves (phase 4),
 * Ritual Cache rewards (phase 5) and bosses (phase 7) replace {@link #startWave}.
 */
public class RitualAltarBlockEntity extends BlockEntity {
    private int ritualLevel = 1;
    private Ritual.Group group = Ritual.Group.PLAINS;
    private final Set<UUID> usedBy = new HashSet<>();
    private boolean running, sealed;

    // the run, server only
    final Map<UUID, ServerPlayer> participants = new LinkedHashMap<>();
    int countdown, wave, waves, nextIn;
    final List<Mob> mobs = new ArrayList<>();
    @Nullable Mob boss;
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

    public @Nullable Mob boss() {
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
        waves = Ritual.DUMMY_WAVES;
        Ritual.RUNNING.add(this);
        Vec3 c = centre();
        sl.playSound(null, worldPosition, SoundEvents.RESPAWN_ANCHOR_CHARGE, SoundSource.BLOCKS, 1.5F, 0.6F);
        sl.sendParticles(ParticleTypes.FLAME, c.x, c.y + 2.4, c.z, 30, 0.6, 0.3, 0.6, 0.02);
        for (ServerPlayer p : who) p.sendSystemMessage(Component.translatable("message.mechanical.ritual.begins"));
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
        if (boss != null) {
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
            for (Mob m : all()) if (m.getTarget() == null || !m.getTarget().isAlive()) m.setTarget(nearest(m));
        }
        if (sl.getGameTime() % 10 == 0) hudAll();
    }

    private List<Mob> all() {
        List<Mob> out = new ArrayList<>(mobs);
        if (boss != null && boss.isAlive()) out.add(boss);
        return out;
    }

    private @Nullable ServerPlayer nearest(Mob m) {
        ServerPlayer best = null;
        for (ServerPlayer p : participants.values()) if (best == null || p.distanceToSqr(m) < best.distanceToSqr(m)) best = p;
        return best;
    }

    /** Wave {@code n}: the last is the boss. */
    void startWave(int n) {
        if (!(level instanceof ServerLevel sl)) return;
        wave = n;
        nextIn = 0;
        if (n >= waves) {
            boss = spawn(sl, centre().add(0, 0, -2.5));
            if (boss == null) return;
            Component name = Component.translatable("gui.mechanical.ritual.boss." + group.key());
            boss.setCustomName(name);
            boss.setCustomNameVisible(true);
            boss.addTag(Ritual.BOSS_TAG);
            float hp = Ritual.bossHealth(ritualLevel, participants.size());
            boss.getAttribute(Attributes.MAX_HEALTH).setBaseValue(hp);
            boss.setHealth(hp);
            boss.getAttribute(Attributes.SCALE).setBaseValue(1.6);
            bar = new ServerBossEvent(UUID.randomUUID(), name, BossEvent.BossBarColor.RED, BossEvent.BossBarOverlay.NOTCHED_10);
            for (ServerPlayer p : participants.values()) bar.addPlayer(p);
            sl.playSound(null, worldPosition, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 1.0F, 0.7F);
        } else {
            for (int i = 0; i < Ritual.DUMMY_WAVE_SIZE; i++) {
                Mob m = spawn(sl, Vec3.atBottomCenterOf(RitualCircle.spawnPoint(worldPosition, i)));
                if (m != null) mobs.add(m);
            }
        }
        hudAll();
    }

    private @Nullable Mob spawn(ServerLevel sl, Vec3 at) {
        Zombie z = EntityTypes.ZOMBIE.create(sl, EntitySpawnReason.MOB_SUMMONED);
        if (z == null) return null;
        z.snapTo(at.x, at.y, at.z, sl.getRandom().nextFloat() * 360, 0);
        z.setPersistenceRequired();
        z.addTag(Ritual.MOB_TAG);
        z.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.LEATHER_HELMET)); // no burning in the sun
        var reinforce = z.getAttribute(Attributes.SPAWN_REINFORCEMENTS_CHANCE);
        if (reinforce != null) reinforce.setBaseValue(0);
        z.setTarget(nearest(z));
        sl.addFreshEntity(z);
        sl.sendParticles(ParticleTypes.FLAME, at.x, at.y + 1, at.z, 24, 0.3, 0.8, 0.3, 0.03);
        sl.sendParticles(ParticleTypes.LARGE_SMOKE, at.x, at.y + 1, at.z, 10, 0.3, 0.6, 0.3, 0.02);
        sl.playSound(null, at.x, at.y, at.z, SoundEvents.BLAZE_SHOOT, SoundSource.HOSTILE, 1.0F, 0.6F);
        return z;
    }

    /**
     * The wall: participants that reach it are pushed back, any that are past it (a teleport, a mount, another
     * dimension) are put back inside; other players are put outside; the ritual's monsters are kept in.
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
            boolean over = p.getY() + p.getBbHeight() > top + 0.2, under = p.getY() < c.y - 1.5;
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
        for (Mob m : all()) {
            double dx = m.getX() - c.x, dz = m.getZ() - c.z, d = Math.hypot(dx, dz);
            if (d > Ritual.BARRIER - 0.5 || m.getY() > top) {
                double k = d > Ritual.BARRIER - 1.5 ? (Ritual.BARRIER - 1.5) / d : 1;
                m.teleportTo(c.x + dx * k, Mth.clamp(m.getY(), c.y, top - m.getBbHeight()), c.z + dz * k);
            }
        }
    }

    /** The boss is dead: every participant still in has used the circle up. */
    void win() {
        if (level instanceof ServerLevel sl) {
            Vec3 c = centre();
            sl.playSound(null, worldPosition, SoundEvents.GLASS_BREAK, SoundSource.BLOCKS, 2.0F, 0.5F);
            sl.playSound(null, worldPosition, SoundEvents.RESPAWN_ANCHOR_DEPLETE.value(), SoundSource.BLOCKS, 1.5F, 0.7F);
            sl.sendParticles(ParticleTypes.LAVA, c.x, c.y + 2.4, c.z, 20, 0.5, 0.3, 0.5, 0.1);
        }
        for (ServerPlayer p : participants.values()) {
            usedBy.add(p.getUUID());
            p.sendSystemMessage(Component.translatable("message.mechanical.ritual.won"));
        }
        end();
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
            for (Mob m : all()) {
                if (!m.isAlive()) continue;
                sl.sendParticles(ParticleTypes.LARGE_SMOKE, m.getX(), m.getY() + 1, m.getZ(), 12, 0.3, 0.6, 0.3, 0.02);
                sl.sendParticles(ParticleTypes.FLAME, m.getX(), m.getY() + 1, m.getZ(), 8, 0.3, 0.6, 0.3, 0.02);
                m.discard();
            }
        mobs.clear();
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
        return mobs.size() + (boss != null && boss.isAlive() ? 1 : 0);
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
