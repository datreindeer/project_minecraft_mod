package com.mechanical.folklore;

import java.util.List;
import java.util.function.DoubleFunction;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.worldgen.SpawnMonument;
import com.mechanical.worldgen.WardLine;
import com.mechanical.worldgen.WardWalk;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * An Echo (docs/warded-wood-ruins-plan.md §5): at dusk, now and then, the pale ghost of an Old Ward warden walks his
 * round, on the wall's line or round Highwatch. He comes some way off from a player, never close, and is gone when
 * anyone comes within {@link #FADE_NEAR} blocks, looks at him a while, strikes at him, or when dusk is over: he fades
 * (FADING counts up, the client draws him thinner) and leaves only mist. No harm, no drops, never saved; one per player's
 * area. The one who makes him fade earns Echo of the Watch. Model and skins: client.folklore.EchoClient, scripts/gen_echo.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public class Echo extends PathfinderMob {
    public static final DeferredHolder<EntityType<?>, EntityType<Echo>> ECHO = Mechanical.ENTITY_TYPES.registerEntityType(
            "echo", Echo::new, MobCategory.MISC, b -> b.sized(0.6F, 1.9F).clientTrackingRange(8));
    public static final String ADVANCEMENT = "stone_age/echo_of_the_watch";

    /** Dusk on the day clock: from sunset until the night has fallen. */
    static final int DUSK_FROM = 12000, DUSK_TO = 13300;
    /** He fades when a player comes this near; gone without a trace when none is this near. */
    static final double FADE_NEAR = 12, GONE_FAR = 96;
    /** Spawns this far from the player (on his round), only near Highwatch or the wall; one within AREA of a player. */
    static final double SPAWN_MIN = 20, SPAWN_MAX = 44, HIGHWATCH_NEAR = 64, WALL_NEAR = 48, AREA = 96;
    /** His round round Highwatch, just outside its plinth; on the wall he walks BEAT each way from where he came. */
    static final double RING = 11.5, BEAT = 36, SPEED = 0.07;
    /** Every CHECK ticks at dusk, each player has a 1 in CHANCE of an Echo near (if there is a place for one). */
    static final int CHECK = 100, CHANCE = 20;
    /** Ticks of being looked at before he goes; ticks his fading takes. */
    public static final int STARE = 50, FADE_TICKS = 30;

    private static final EntityDataAccessor<Integer> FADING = SynchedEntityData.defineId(Echo.class, EntityDataSerializers.INT);

    /** A walk: {x, z} at arc length s. */
    private @Nullable DoubleFunction<double[]> round;
    private double s, from;
    private int dir = 1, stare;
    private boolean loop;

    public Echo(EntityType<? extends Echo> type, Level level) {
        super(type, level);
        setNoGravity(true);
        noPhysics = true;
    }

    public static void init(IEventBus modEventBus) {
        EchoTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(ECHO.get(), createMobAttributes().add(Attributes.MAX_HEALTH, 20.0).add(Attributes.MOVEMENT_SPEED, 0.2).build());
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(FADING, 0);
    }

    /** 0 while he walks, then 1 to {@link #FADE_TICKS} as he fades. */
    public int fading() {
        return entityData.get(FADING);
    }

    // ---- when and where

    public static boolean isDusk(long dayTime) {
        long t = Math.floorMod(dayTime, 24000L);
        return t >= DUSK_FROM && t < DUSK_TO;
    }

    public static boolean isDusk(ServerLevel level) {
        return level.dimension() == Level.OVERWORLD && isDusk(level.getOverworldClockTime());
    }

    /** The wall to walk: the nearest point's arc length and distance, and the point at an arc length. */
    public interface Wall {
        /** {arc length, distance} of the wall's point nearest x,z. */
        double[] nearest(double x, double z);

        double[] at(double s);
    }

    static @Nullable Wall wall(ServerLevel level) {
        WardLine line = WardLine.ready(level);
        if (line == null) return null;
        return new Wall() {
            @Override
            public double[] nearest(double x, double z) {
                double[] out = new double[1];
                double d = WardWalk.nearest(line, x, z, out);
                return new double[] {out[0], d};
            }

            @Override
            public double[] at(double s) {
                return WardWalk.point(line, s);
            }
        };
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.getGameTime() % CHECK != 0 || !isDusk(level)) return;
        for (ServerPlayer p : level.players())
            if (!p.isSpectator() && level.getRandom().nextInt(CHANCE) == 0)
                trySpawn(level, p.position(), level.getRandom(), SpawnMonument.centre(level), wall(level));
    }

    /**
     * An Echo on his round some way from {@code near}: round Highwatch (centre {@code highwatch}) when near it, else on the
     * wall's line when near that; only at dusk and when none walks in the area already. The new Echo, or null.
     */
    public static @Nullable Echo trySpawn(ServerLevel level, Vec3 near, RandomSource random, @Nullable BlockPos highwatch, @Nullable Wall wall) {
        if (!isDusk(level) || !level.getEntitiesOfClass(Echo.class, AABB.ofSize(near, AREA * 2, 512, AREA * 2)).isEmpty()) return null;
        DoubleFunction<double[]> round;
        double start;
        boolean loop = false;
        if (highwatch != null && Math.hypot(near.x - highwatch.getX() - 0.5, near.z - highwatch.getZ() - 0.5) < HIGHWATCH_NEAR) {
            double cx = highwatch.getX() + 0.5, cz = highwatch.getZ() + 0.5;
            round = s -> new double[] {cx + RING * Math.cos(s / RING), cz + RING * Math.sin(s / RING)};
            start = 0;
            loop = true;
        } else {
            double[] n = wall == null ? null : wall.nearest(near.x, near.z);
            if (n == null || n[1] > WALL_NEAR) return null;
            round = wall::at;
            start = n[0];
        }
        for (int i = 0; i < 16; i++) {
            double s = loop ? random.nextDouble() * 2 * Math.PI * RING
                    : start + (random.nextBoolean() ? 1 : -1) * Mth.nextDouble(random, SPAWN_MIN, SPAWN_MAX);
            double[] p = round.apply(s);
            BlockPos col = BlockPos.containing(p[0], 0, p[1]);
            if (!level.isLoaded(col)) continue;
            double y = ground(level, p[0], p[1]);
            double d = near.distanceTo(new Vec3(p[0], y, p[1]));
            if (d < SPAWN_MIN || d > SPAWN_MAX + 8) continue;
            Echo echo = ECHO.get().create(level, EntitySpawnReason.EVENT);
            if (echo == null) return null;
            echo.walk(round, s, loop, random.nextBoolean() ? 1 : -1);
            echo.snapTo(p[0], y, p[1], 0, 0);
            level.addFreshEntity(echo);
            return echo;
        }
        return null;
    }

    /** The top he walks on at x,z: the wall's crown where it stands, else the ground. */
    static double ground(ServerLevel level, double x, double z) {
        return level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, Mth.floor(x), Mth.floor(z));
    }

    /** Sets him walking along {@code round} from arc length s, dir +1 or -1; {@code loop}: all the way round. */
    public void walk(DoubleFunction<double[]> round, double s, boolean loop, int dir) {
        this.round = round;
        this.s = this.from = s;
        this.loop = loop;
        this.dir = dir;
    }

    // ---- his round, and his going

    @Override
    public void aiStep() {
        super.aiStep();
        if (level() instanceof ServerLevel level) serverStep(level);
        else mist();
    }

    /** Client: mist curling off his hem, a faint trail of it behind him as he walks, and much more as he fades. */
    private void mist() {
        double dx = getX() - xo, dz = getZ() - zo;
        boolean walking = dx * dx + dz * dz > 1.0E-4;
        if (random.nextInt(walking ? 2 : 3) == 0)
            level().addParticle(ParticleTypes.WHITE_ASH, getRandomX(0.7) - dx * 4, getY() + random.nextDouble() * 0.7, getRandomZ(0.7) - dz * 4, 0, 0.01, 0);
        if (walking && random.nextInt(6) == 0)
            level().addParticle(ParticleTypes.END_ROD, getRandomX(0.5) - dx * 6, getY() + 0.2 + random.nextDouble() * 0.5, getRandomZ(0.5) - dz * 6,
                    -dx * 0.2, 0.004, -dz * 0.2);
        if (fading() > 0) {
            for (int i = 0; i < 3; i++)
                level().addParticle(ParticleTypes.WHITE_ASH, getRandomX(0.8), getY() + random.nextDouble() * 1.9, getRandomZ(0.8), 0, 0.02, 0);
            if (random.nextInt(2) == 0)
                level().addParticle(ParticleTypes.END_ROD, getRandomX(0.6), getY() + 0.3 + random.nextDouble() * 1.5, getRandomZ(0.6),
                        random.nextGaussian() * 0.01, 0.02, random.nextGaussian() * 0.01);
        }
    }

    private void serverStep(ServerLevel level) {
        int f = fading();
        if (f > 0) {
            entityData.set(FADING, f + 1);
            level.sendParticles(ParticleTypes.CLOUD, getX(), getY() + 1, getZ(), 2, 0.25, 0.5, 0.25, 0.005);
            if (f % 4 == 0) level.sendParticles(ParticleTypes.SOUL, getX(), getY() + 1.2, getZ(), 1, 0.2, 0.4, 0.2, 0.01);
            if (f + 1 >= FADE_TICKS) discard();
            return;
        }
        if (!isDusk(level)) {
            fade(null);
            return;
        }
        watch(level.players());
        if (round != null && fading() == 0) step(level);
    }

    /** Fades for the first of {@code players} near enough, or once one has looked at him long enough. */
    public void watch(List<? extends Player> players) {
        Player looking = null;
        for (Player p : players) {
            if (p.isSpectator() || p.level() != level()) continue;
            if (p.distanceTo(this) < FADE_NEAR) {
                fade(p);
                return;
            }
            if (looking == null && p.distanceTo(this) < GONE_FAR && isLookingAtMe(p, 0.025, true, true, getEyeY(), getY() + 1.0)) looking = p;
        }
        if (looking == null) stare = Math.max(0, stare - 1);
        else if (++stare >= STARE) fade(looking);
    }

    private void step(ServerLevel level) {
        s += dir * SPEED;
        if (!loop && Math.abs(s - from) > BEAT) { // the end of his beat: turn and walk back
            s = from + Math.copySign(BEAT, s - from);
            dir = -dir;
        }
        double[] p = round.apply(s);
        if (!level.isLoaded(BlockPos.containing(p[0], 0, p[1]))) {
            discard();
            return;
        }
        double y = ground(level, p[0], p[1]);
        y = Math.abs(y - getY()) > 6 ? y : getY() + (y - getY()) * 0.15; // glides up and down the broken crown
        float yaw = (float) Math.toDegrees(Math.atan2(p[1] - getZ(), p[0] - getX())) - 90;
        setPos(p[0], y, p[1]);
        setYRot(yaw);
        yBodyRot = yaw;
        yHeadRot = yaw + Mth.sin(tickCount * 0.02F) * 35; // looking out as he walks
    }

    /** Starts his fading (once); {@code by}, if a player, has seen an Echo. */
    public void fade(@Nullable Player by) {
        if (fading() > 0 || !(level() instanceof ServerLevel level)) return;
        entityData.set(FADING, 1);
        level.playSound(null, getX(), getY() + 1, getZ(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.NEUTRAL, 0.6F, 0.7F);
        if (by instanceof ServerPlayer sp) FirePit.award(sp, ADVANCEMENT);
    }

    @Override
    public void checkDespawn() {
        Player p = level().getNearestPlayer(this, -1);
        if (p != null && p.distanceTo(this) > GONE_FAR) discard();
    }

    @Override
    public boolean shouldBeSaved() {
        return false;
    }

    // ---- a ghost: no harm, no push, no drops, no steps

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, damage);
        if (source.getEntity() instanceof Player p) fade(p);
        return false;
    }

    @Override
    protected boolean shouldDropLoot(ServerLevel level) {
        return false;
    }

    @Override
    protected void dropExperience(ServerLevel level, @Nullable Entity killer) {}

    @Override
    public boolean isPushable() {
        return false;
    }

    @Override
    protected void doPush(Entity entity) {}

    @Override
    public boolean canBeHitByProjectile() {
        return false;
    }

    @Override
    public boolean causeFallDamage(double fallDistance, float damageModifier, DamageSource source) {
        return false;
    }

    @Override
    protected void playStepSound(BlockPos pos, BlockState state) {}

    @Override
    protected @Nullable SoundEvent getAmbientSound() {
        return SoundEvents.SOUL_ESCAPE.value();
    }

    @Override
    public int getAmbientSoundInterval() {
        return 400;
    }

    @Override
    protected float getSoundVolume() {
        return 0.25F;
    }

    @Override
    protected @Nullable SoundEvent getHurtSound(DamageSource source) {
        return null;
    }

    @Override
    protected @Nullable SoundEvent getDeathSound() {
        return null;
    }
}
