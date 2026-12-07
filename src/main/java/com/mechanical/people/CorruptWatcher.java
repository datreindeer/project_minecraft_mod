package com.mechanical.people;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.worldgen.CorruptWaystones;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingFallEvent;

/**
 * The Stone Watchers at a Large Corrupt Waystone (worldgen.CorruptWaystones): four to eight stand round it and pour
 * their magic into it to keep it whole, and one more, the Warden, stands before it. Until a player has passed
 * {@link #CALM_STAGE} of the Watchers' trials the Warden bids them stand back; come close (or touch the stone) anyway and
 * he lifts them off the ground, drains them to their last half heart and flings them away, and the next time he drains
 * them to death. The Warden also catches the things that crawl out of the stone (RiftWretch). Like every Watcher, none
 * of them can be killed.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public class CorruptWatcher extends StoneWatcher {
    /** -1 the Warden, else which place in the ring. */
    private static final EntityDataAccessor<Integer> SEAT = SynchedEntityData.defineId(CorruptWatcher.class, EntityDataSerializers.INT);
    /** The stone's anchor, for the client's beams. */
    private static final EntityDataAccessor<BlockPos> STONE = SynchedEntityData.defineId(CorruptWatcher.class, EntityDataSerializers.BLOCK_POS);
    /** The entity id of the player the Warden is draining, or -1. */
    private static final EntityDataAccessor<Integer> DRAINING = SynchedEntityData.defineId(CorruptWatcher.class, EntityDataSerializers.INT);

    public static final int LEADER = -1;
    /** Trials of the Watch to have passed before the Warden lets a player near. */
    public static final int CALM_STAGE = 5;
    public static final double RING = 10.5, WARDEN_DISTANCE = 15.0, DRAIN_RANGE = 8.5, WARN_RANGE = 25.0;
    public static final int DRAIN_TICKS = 70, GRACE_TICKS = 60;
    public static final double PLATFORM_GUARD = 28.0;
    /** The stone's dark magic: its red and its black. The Watchers' own is their biome's ({@link #magic}). */
    public static final int RED = 0xE8140C, BLACK = 0x0B0003;

    /** Set the first time the Warden drains this player: the next time he does not stop. */
    public static final Supplier<AttachmentType<Boolean>> DRAINED = Mechanical.ATTACHMENTS.register("rift_drained",
            () -> AttachmentType.<Boolean>builder(() -> false).serialize(Codec.BOOL.fieldOf("drained")).copyOnDeath().build());
    public static final ResourceKey<DamageType> RIFT_DRAIN =
            ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "rift_drain"));

    /** Players thrown clear, and until which game time their landing is forgiven. */
    private static final Map<UUID, Long> SOFT_LANDING = new HashMap<>();

    private record Drain(ServerPlayer player, long start, float health, Vec3 hover, boolean lethal) {}

    private final Map<UUID, Drain> drains = new HashMap<>();
    private final Map<UUID, Long> grace = new HashMap<>(), told = new HashMap<>();
    private int nextWretches = 200, spoken;

    public CorruptWatcher(EntityType<? extends CorruptWatcher> type, Level level) {
        super(type, level);
    }

    static void init() {} // loads the class, so DRAINED is registered in time

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(SEAT, LEADER);
        builder.define(STONE, BlockPos.ZERO);
        builder.define(DRAINING, -1);
    }

    public int seat() {
        return entityData.get(SEAT);
    }

    public boolean leader() {
        return seat() == LEADER;
    }

    public BlockPos stone() {
        return entityData.get(STONE);
    }

    public int draining() {
        return entityData.get(DRAINING);
    }

    // ---- their colours ----

    /** The look of the biome the stone stands in, as at any waystone. */
    private void wearBiome() {
        setLook(com.mechanical.worldgen.Waystones.look(level().getBiome(post)));
    }

    /** The colour of their magic. */
    public int magic() {
        return look().glow;
    }

    /** A bright (nearly white) thread of the same colour. */
    public int pale() {
        return pale(magic());
    }

    public static int pale(int colour) {
        return (colour >> 1 & 0x7F7F7F) + 0x7F7F7F;
    }

    /**
     * The tug of war in a ring Watcher's beam: how far along it (0 at the hands, 1 at the stone) its magic reaches before
     * the stone's red has it. About three quarters, surging and giving way, each seat in its own time.
     */
    public static float tug(int seat, double time) {
        double phase = (seat + 1) * 2.4;
        return (float) (0.75 + 0.08 * Math.sin(time * 0.045 + phase) + 0.04 * Math.sin(time * 0.13 + phase * 2.3));
    }

    // ---- who stands where ----

    /** How many hold the ring at the stone with this anchor: four to eight. */
    public static int ringSize(BlockPos anchor) {
        return 4 + Math.floorMod(Long.hashCode(anchor.asLong() * 0x9E3779B97F4A7C15L), 5);
    }

    /** The middle of the stone, at its foot. */
    public static Vec3 centre(BlockPos anchor) {
        return new Vec3(anchor.getX() + CorruptWaystones.WIDTH / 2, anchor.getY(), anchor.getZ() + CorruptWaystones.WIDTH / 2);
    }

    /** A seat's place: the ring spread evenly and open toward the front, where the Warden stands further out. */
    public static Vec3 home(BlockPos anchor, int seat) {
        Direction face = CorruptWaystones.face(anchor);
        double front = Math.atan2(face.getStepZ(), face.getStepX());
        double a = seat == LEADER ? front : front + (seat + 0.5) * Math.PI * 2 / ringSize(anchor);
        double r = seat == LEADER ? WARDEN_DISTANCE : RING;
        Vec3 at = centre(anchor).add(Math.cos(a) * r, 0, Math.sin(a) * r);
        return new Vec3(Math.floor(at.x) + 0.5, anchor.getY() + 0.05, Math.floor(at.z) + 0.5); // over its pedestal's rune
    }

    void take(BlockPos anchor, int seat) {
        post = anchor.immutable();
        entityData.set(SEAT, seat);
        entityData.set(STONE, post);
        wearBiome();
        hover();
        Vec3 at = home(anchor, seat), to = centre(anchor).subtract(at);
        float yaw = (float) (Math.atan2(to.z, to.x) * 180 / Math.PI) - 90;
        if (seat == LEADER) yaw += 180; // the Warden's back is to the stone: he watches who comes
        snapTo(at.x, at.y, at.z, yaw, 0);
        yBodyRot = yHeadRot = yaw;
        setCustomName(Component.translatable(seat == LEADER ? "entity.mechanical.corrupt_watcher.warden" : "entity.mechanical.corrupt_watcher"));
        setCustomNameVisible(false);
    }

    public static List<CorruptWatcher> around(Level level, BlockPos anchor) {
        return level.getEntitiesOfClass(CorruptWatcher.class, new AABB(anchor).inflate(32), w -> w.isAlive() && anchor.equals(w.post()));
    }

    /** Asked by the stone every other second: with someone near and the entities loaded, every empty seat is taken. */
    public static void muster(ServerLevel level, BlockPos anchor) {
        if (level.getNearestPlayer(anchor.getX(), anchor.getY(), anchor.getZ(), 80, false) == null) return;
        for (int i = 0; i < 4; i++)
            if (!level.areEntitiesLoaded(ChunkPos.pack(anchor.offset(i < 2 ? -16 : 19, 0, i % 2 == 0 ? -16 : 19)))) return;
        musterNow(level, anchor);
    }

    static void musterNow(ServerLevel level, BlockPos anchor) {
        Set<Integer> taken = new HashSet<>();
        for (CorruptWatcher w : around(level, anchor)) if (!taken.add(w.seat())) w.discard();
        for (int seat = LEADER; seat < ringSize(anchor); seat++) {
            if (taken.contains(seat)) continue;
            CorruptWatcher w = StoneWatchers.CORRUPT_WATCHER.get().create(level, EntitySpawnReason.TRIGGERED);
            if (w == null) return;
            w.take(anchor, seat);
            level.addFreshEntity(w);
        }
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        output.putInt("seat", seat());
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        entityData.set(SEAT, input.getIntOr("seat", LEADER));
        if (post() != null) entityData.set(STONE, post());
    }

    @Override
    protected void registerGoals() {} // they do not look about them: every one has a task

    // ---- the watch ----

    @Override
    protected void customServerAiStep(ServerLevel level) {
        BlockPos anchor = post();
        if (anchor == null) return;
        if (tickCount % 100 == 0 && level.isLoaded(anchor) && !level.getBlockState(anchor).is(CorruptWaystones.STONE.get())) {
            discard(); // its stone is gone (only creative can take one)
            return;
        }
        if (tickCount == 1) wearBiome(); // also those saved before they wore it
        setDeltaMovement(Vec3.ZERO);
        Vec3 home = home(anchor, seat());
        if (position().distanceToSqr(home) > 0.01) setPos(home);
        if (leader() && tickCount % 4 == 0) // his own storm: red and black motes winding up round him
            for (int i = 0; i < 2; i++)
                level.sendParticles(StoneWatchers.orbit(i == 0 ? magic() : pale()), getX(), getY() + 0.2, getZ(), 0, 1.3, 0.05, tickCount * 0.13 + i * Math.PI, 1.0);
        // every one of them has an eye out, each in its own tick: nothing hostile lives long on the platform
        if ((tickCount + (seat() + 1) * 3) % 20 == 0) smite(level, centre(anchor), PLATFORM_GUARD, magic(), 0xFFFFFF);
        if (stable(level, anchor)) setCasting(0); // the work is done: they only stand watch over what they won
        else if (leader()) warden(level, anchor);
        else channel(level, anchor);
    }

    /** Whether the stone at this anchor has been made stable. */
    public static boolean stable(Level level, BlockPos anchor) {
        var state = level.getBlockState(anchor);
        return state.is(CorruptWaystones.STONE.get()) && state.getValue(CorruptWaystones.StoneBlock.STABLE);
    }

    /** One of the ring: arms up, never resting, its magic pouring into the stone (the beam is client.CorruptClient's). */
    private void channel(ServerLevel level, BlockPos anchor) {
        setCasting(CAST_TICKS / 2);
        face(centre(anchor));
        if (tickCount % 3 == 0) {
            Vec3 to = beamEnd(anchor, position());
            Vec3 from = position().add(0, 2.1, 0);
            float meet = tug(seat(), level.getGameTime());
            double k = getRandom().nextDouble();
            // motes drift in toward the meeting point: theirs from the hands, the stone's from the stone
            Vec3 p = from.lerp(to, k), go = to.subtract(from).normalize().scale(k < meet ? 0.12 : -0.12);
            int colour = k < meet ? magic() : getRandom().nextBoolean() ? RED : BLACK;
            level.sendParticles(StoneWatchers.mote(colour), p.x, p.y, p.z, 0, go.x, go.y, go.z, 1);
            Vec3 clash = from.lerp(to, meet); // sparks where the two grind together
            level.sendParticles(StoneWatchers.mote(getRandom().nextBoolean() ? pale() : RED), clash.x, clash.y, clash.z, 0,
                    getRandom().nextGaussian(), getRandom().nextGaussian(), getRandom().nextGaussian(), 0.09);
        }
        if (getRandom().nextInt(160) == 0) level.playSound(null, blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.NEUTRAL, 0.7F, 0.5F);
    }

    /** Where a ring beam from a Watcher at {@code from} meets the stone: on its own side of it, high up. */
    public static Vec3 beamEnd(BlockPos anchor, Vec3 from) {
        Vec3 c = centre(anchor);
        return c.add(onFace(from.subtract(c), 11.5));
    }

    /** From the stone's middle: the point on its square face toward {@code way}, {@code up} over its foot. */
    public static Vec3 onFace(Vec3 way, double up) {
        Vec3 out = new Vec3(way.x, 0, way.z).normalize();
        double skin = (CorruptWaystones.WIDTH / 2 + 0.1) / Math.max(Math.abs(out.x), Math.abs(out.z));
        return new Vec3(out.x * skin, up, out.z * skin);
    }

    private void face(Vec3 to) {
        float yaw = (float) (Math.atan2(to.z - getZ(), to.x - getX()) * 180 / Math.PI) - 90;
        setYRot(yaw);
        yBodyRot = yHeadRot = yaw;
    }

    /** The Warden: keeps people back, drains those who will not stay back, and catches what comes out of the stone. */
    private void warden(ServerLevel level, BlockPos anchor) {
        long now = level.getGameTime();
        Vec3 centre = centre(anchor);
        Player watched = null;
        double nearest = Double.MAX_VALUE;
        boolean company = false;
        for (ServerPlayer p : level.players()) {
            double far = Math.hypot(p.getX() - centre.x, p.getZ() - centre.z);
            if (!p.isAlive() || p.isSpectator() || Math.abs(p.getY() - centre.y) > 16 || far > 64) continue;
            company = true;
            if (far < nearest && far < WARN_RANGE + 5) {
                nearest = far;
                watched = p;
            }
            if (far < 40) FirePit.award(p, "wilderness/corrupt_waystone");
            if (p.isCreative() || calm(p) || drains.containsKey(p.getUUID())) continue;
            if (far < DRAIN_RANGE) provoke(p);
            else if (far < WARN_RANGE && now - told.getOrDefault(p.getUUID(), -1000L) >= 400) {
                told.put(p.getUUID(), now);
                say(p, p.getData(DRAINED) ? "chat.mechanical.warden.warn_again" : "chat.mechanical.warden.warn");
                face(p.position());
                level.playSound(null, blockPosition(), SoundEvents.EVOKER_PREPARE_ATTACK, SoundSource.HOSTILE, 1.0F, 0.6F);
            }
        }
        tickDrains(level, now);
        boolean catching = !level.getEntitiesOfClass(RiftWretch.class, getBoundingBox().inflate(24), w -> w.captor() == getId()).isEmpty();
        setCasting(!drains.isEmpty() || catching ? CAST_TICKS / 2 : 0);
        Entity target = drains.isEmpty() ? watched : drains.values().iterator().next().player();
        if (catching && drains.isEmpty()) face(centre);
        else if (target != null) face(target.position());
        else face(position().scale(2).subtract(centre));
        if (company && --nextWretches <= 0) {
            nextWretches = 300 + getRandom().nextInt(500);
            release(level, anchor, 1 + getRandom().nextInt(4));
        }
    }

    /** Lets {@code count} wretches out of the stone's cracks; the Warden has each of them at once. */
    void release(ServerLevel level, BlockPos anchor, int count) {
        for (int i = 0; i < count; i++) {
            RiftWretch w = StoneWatchers.RIFT_WRETCH.get().create(level, EntitySpawnReason.TRIGGERED);
            if (w == null) return;
            double a = getRandom().nextDouble() * Math.PI * 2;
            Vec3 from = centre(anchor).add(Math.cos(a) * 2.3, 3.0 + getRandom().nextDouble() * 12.0, Math.sin(a) * 2.3);
            w.snapTo(from.x, from.y, from.z, (float) (a * 180 / Math.PI) - 90, 0);
            w.burstOut(this, i, new Vec3(Math.cos(a) * 0.45, 0.12, Math.sin(a) * 0.45));
            level.addFreshEntity(w);
            for (int s = 0; s < 14; s++)
                level.sendParticles(StoneWatchers.mote(s % 2 == 0 ? RED : BLACK), from.x, from.y, from.z, 0,
                        Math.cos(a) + getRandom().nextGaussian() * 0.4, getRandom().nextGaussian() * 0.4, Math.sin(a) + getRandom().nextGaussian() * 0.4, 0.2);
            level.playSound(null, BlockPos.containing(from), SoundEvents.VEX_CHARGE, SoundSource.HOSTILE, 1.2F, 0.5F);
        }
    }

    // ---- the drain ----

    /** Whether the Warden lets this player near: the fifth trial of the Watch is passed. */
    public static boolean calm(Player player) {
        return OakQuests.of(OakQuests.Line.WATCHERS, player).stage() >= CALM_STAGE;
    }

    /** A player laid a hand on the stone with this anchor. */
    public static void touched(ServerPlayer player, BlockPos anchor) {
        if (player.isSpectator()) return;
        if (stable(player.level(), anchor)) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.rift.closed"));
            return;
        }
        if (calm(player) || player.isCreative()) { // he lets this one by: the stone is the way into the Rift
            com.mechanical.rift.Rift.touch(player, anchor);
            return;
        }
        around((ServerLevel) player.level(), anchor).stream().filter(CorruptWatcher::leader).findFirst().ifPresent(w -> w.provoke(player));
    }

    /** Takes hold of the player; the first time to the last half heart, after that to death. */
    void provoke(ServerPlayer player) {
        long now = player.level().getGameTime();
        if (drains.containsKey(player.getUUID()) || now < grace.getOrDefault(player.getUUID(), 0L) || !player.isAlive()) return;
        boolean lethal = player.getData(DRAINED);
        player.setData(DRAINED, true); // from the first moment: leaving the game does not undo it
        player.stopRiding();
        drains.put(player.getUUID(), new Drain(player, now, player.getHealth(), player.position().add(0, 2.6, 0), lethal));
        entityData.set(DRAINING, player.getId());
        // levitation also keeps the server from kicking the floating player for flying
        player.addEffect(new MobEffectInstance(MobEffects.LEVITATION, DRAIN_TICKS + 20, 0, false, false));
        say(player, lethal ? "chat.mechanical.warden.kill" : "chat.mechanical.warden.drain");
        player.level().playSound(null, blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.6F, 0.5F);
    }

    private void tickDrains(ServerLevel level, long now) {
        for (var it = drains.entrySet().iterator(); it.hasNext();) {
            Drain d = it.next().getValue();
            ServerPlayer p = d.player();
            if (!p.isAlive() || p.isRemoved() || p.hasDisconnected() || p.level() != level) {
                it.remove();
                continue;
            }
            long t = now - d.start();
            if (p.isCreative() || p.isSpectator()) {
                p.removeEffect(MobEffects.LEVITATION);
                it.remove();
            } else if (t < DRAIN_TICKS) {
                Vec3 pull = d.hover().subtract(p.position()).scale(0.18);
                if (pull.lengthSqr() > 0.09) pull = pull.normalize().scale(0.3);
                p.setDeltaMovement(pull);
                p.syncVelocity = true;
                p.fallDistance = 0;
                if (t >= 15) { // the life runs out of them, and nothing they eat or drink holds it
                    float floor = d.lethal() ? 0.5F : 1.0F;
                    float left = d.health() + (floor - d.health()) * (t - 15) / (DRAIN_TICKS - 16);
                    p.setAbsorptionAmount(0);
                    if (left < p.getHealth()) p.setHealth(Math.max(floor, left));
                }
                stream(level, p.position().add(0, 1.1, 0));
                if (t % 14 == 0) level.playSound(null, p.blockPosition(), SoundEvents.WARDEN_HEARTBEAT, SoundSource.HOSTILE, 2.0F, 1.0F);
            } else {
                it.remove();
                p.removeEffect(MobEffects.LEVITATION);
                grace.put(p.getUUID(), now + GRACE_TICKS);
                if (d.lethal()) {
                    p.hurtServer(level, level.damageSources().source(RIFT_DRAIN, this), Float.MAX_VALUE);
                } else {
                    p.setHealth(Math.min(p.getHealth(), 1.0F));
                    fling(level, p);
                    say(p, "chat.mechanical.warden.after");
                    told.put(p.getUUID(), now);
                }
            }
        }
        if (drains.isEmpty()) entityData.set(DRAINING, -1);
    }

    /** Thrown clear of the stone; the landing does not hurt. */
    private void fling(ServerLevel level, ServerPlayer p) {
        Vec3 c = centre(post()), away = new Vec3(p.getX() - c.x, 0, p.getZ() - c.z);
        away = away.lengthSqr() < 0.01 ? position().subtract(c).normalize() : away.normalize();
        p.setDeltaMovement(away.x * 1.9, 0.75, away.z * 1.9);
        p.syncVelocity = true;
        p.fallDistance = 0;
        SOFT_LANDING.put(p.getUUID(), level.getGameTime() + 200);
        for (int i = 0; i < 60; i++)
            level.sendParticles(StoneWatchers.mote(i % 2 == 0 ? magic() : pale()), p.getX(), p.getY() + 1, p.getZ(), 0,
                    getRandom().nextGaussian(), getRandom().nextGaussian(), getRandom().nextGaussian(), 0.2);
        level.playSound(null, p.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 1.0F, 1.2F);
    }

    /** Light torn out of {@code from} toward the Warden's hands. */
    private void stream(ServerLevel level, Vec3 from) {
        Vec3 to = position().add(0, 2.0, 0);
        for (int i = 0; i < 4; i++) {
            Vec3 p = from.add(getRandom().nextGaussian() * 0.25, getRandom().nextGaussian() * 0.4, getRandom().nextGaussian() * 0.25);
            Vec3 go = to.subtract(p).scale(0.07);
            level.sendParticles(StoneWatchers.mote(i % 2 == 0 ? magic() : pale()), p.x, p.y, p.z, 0, go.x, go.y, go.z, 1);
        }
    }

    @SubscribeEvent
    static void softLanding(LivingFallEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Long until = SOFT_LANDING.remove(p.getUUID());
        if (until != null && p.level().getGameTime() <= until) event.setCanceled(true);
    }

    // ---- hands off ----

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, damage); // /kill
        if (source.getEntity() instanceof ServerPlayer p && !p.isCreative()) {
            p.sendOverlayMessage(Component.translatable("message.mechanical.corrupt_waystone.untouchable"));
            level.playSound(null, blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.NEUTRAL, 1.0F, 0.6F);
        }
        return false;
    }

    @Override
    protected String idleVoice() {
        BlockPos anchor = post();
        if (anchor == null || stable(level(), anchor)) return "watcher";
        return leader() ? "warden" : "watcher_strain";
    }

    @Override
    public int getAmbientSoundInterval() {
        return 600; // a whole ring of them
    }

    private void say(Player player, String key) {
        player.sendSystemMessage(Component.translatable("chat.mechanical.tribesperson.says", getDisplayName(), Component.translatable(key)));
        // shouted aloud from where it stands (scripts/gen_voices.py)
        playSound(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("mechanical", "voice." + key)), 2.0F, 1.0F);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        if (!leader()) {
            sp.sendOverlayMessage(Component.translatable("message.mechanical.corrupt_waystone.channeling"));
        } else if (hand == InteractionHand.MAIN_HAND && !com.mechanical.rift.RiftVictory.replace(sp)) {
            if (calm(sp)) { // what he knows, one piece at a time
                TribeDialog.open(sp, this, Component.translatable("chat.mechanical.warden.calm." + spoken++ % 5), 0);
                FirePit.award(sp, "wilderness/rift_warden");
            } else {
                TribeDialog.open(sp, this, Component.translatable(sp.getData(DRAINED) ? "chat.mechanical.warden.warn_again" : "chat.mechanical.warden.back"), 0);
            }
        }
        return InteractionResult.SUCCESS;
    }
}
