package com.mechanical.people;

import java.util.Map;
import java.util.WeakHashMap;

import org.jspecify.annotations.Nullable;

import com.mechanical.Coins;
import com.mechanical.FirePit;
import com.mechanical.worldgen.Waystones;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.PathfinderMob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.LookAtPlayerGoal;
import net.minecraft.world.entity.ai.goal.RandomLookAroundGoal;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.storage.ValueInput;
import net.minecraft.world.level.storage.ValueOutput;
import net.minecraft.world.phys.Vec3;

/**
 * One of the Stone Watchers, at its post by a waystone (StoneWatchers): it glides round the stone over the rune circle,
 * stopping now and then (and always for someone close by), calls the stone's gem to pulse, and now and then lifts its arms
 * and feeds it a stream of rune light. Right-click: its quests. It cannot be
 * harmed: a blow only costs standing, throws the attacker back in a burst of runes and sends the Watcher blinking to the
 * stone's other side. At a hostile standing it has nothing for you until a Gold Coin is laid in its hand.
 */
public class StoneWatcher extends PathfinderMob implements TribeDialog.Talker {
    /** The waystone look it serves, for its colours and sparks. */
    private static final EntityDataAccessor<Integer> LOOK = SynchedEntityData.defineId(StoneWatcher.class, EntityDataSerializers.INT);
    /** Ticks left of feeding the stone (arms raised), synced for the model. */
    private static final EntityDataAccessor<Integer> CASTING = SynchedEntityData.defineId(StoneWatcher.class, EntityDataSerializers.INT);
    public static final int CAST_TICKS = 50, CAST_EVERY = 220, PULSE_EVERY = 45;
    public static final int HARM = -15, ATONE = 12;
    /** How far from its stone it suffers no monster, and the health from which one is a boss and not its business. */
    public static final double GUARD_RANGE = 16.0, BOSS_HEALTH = 80.0;
    private static final String[] NAMES = {"Ysolde", "Vard", "Eirun", "Hollin", "Saga", "Orm", "Runa", "Teodrik", "Askel", "Mirja", "Brage", "Edda"};

    @Nullable BlockPos post;
    /** Where on its round it is, which way it goes, and ticks left standing (negative: ticks it has walked). Not saved. */
    double angle;
    private int way = 1, pause;
    private final Map<Player, Long> warned = new WeakHashMap<>();

    public StoneWatcher(EntityType<? extends StoneWatcher> type, Level level) {
        super(type, level);
        setPersistenceRequired();
    }

    public static AttributeSupplier.Builder createAttributes() {
        return PathfinderMob.createMobAttributes().add(Attributes.MAX_HEALTH, 100.0).add(Attributes.MOVEMENT_SPEED, 0.2)
                .add(Attributes.KNOCKBACK_RESISTANCE, 1.0).add(Attributes.FOLLOW_RANGE, 16.0);
    }

    void setUp(BlockPos stone, Waystones.Look look) {
        post = stone.immutable();
        hover();
        setLook(look);
        String name = NAMES[Math.floorMod(Long.hashCode(stone.asLong()), NAMES.length)];
        setCustomName(Component.translatable("entity.mechanical.stone_watcher.named", name, Tribe.of(Tribe.WATCHERS).name()));
        setCustomNameVisible(false);
    }

    public @Nullable BlockPos post() {
        return post;
    }

    public Waystones.Look look() {
        return Waystones.Look.values()[Math.floorMod(entityData.get(LOOK), Waystones.Look.values().length)];
    }

    void setLook(Waystones.Look look) {
        entityData.set(LOOK, look.ordinal());
    }

    void setCasting(int ticks) {
        entityData.set(CASTING, ticks);
    }

    public int casting() {
        return entityData.get(CASTING);
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        super.defineSynchedData(builder);
        builder.define(LOOK, Waystones.Look.GREY.ordinal());
        builder.define(CASTING, 0);
    }

    @Override
    protected void addAdditionalSaveData(ValueOutput output) {
        super.addAdditionalSaveData(output);
        if (post != null) output.store("post", BlockPos.CODEC, post);
        output.putInt("look", entityData.get(LOOK));
    }

    @Override
    protected void readAdditionalSaveData(ValueInput input) {
        super.readAdditionalSaveData(input);
        post = input.read("post", BlockPos.CODEC).orElse(null);
        if (post != null) {
            hover();
            angle = Math.atan2(getZ() - post.getZ() - 0.5, getX() - post.getX() - 0.5);
        }
        entityData.set(LOOK, input.getIntOr("look", Waystones.Look.GREY.ordinal()));
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(2, new LookAtPlayerGoal(this, Player.class, 12.0F));
        goalSelector.addGoal(4, new RandomLookAroundGoal(this));
    }

    /** At its post it floats: nothing of the platform stops it or drags it down. */
    void hover() {
        setNoGravity(true);
        noPhysics = true;
    }

    /** Its round: out over the steps' side of the circle by the stone's faces, drawn in where it passes inside the pylons. */
    static Vec3 path(BlockPos stone, double angle) {
        double r = 2.0 + 0.9 * Math.abs(Math.cos(2 * angle));
        return new Vec3(stone.getX() + 0.5 + Math.cos(angle) * r, stone.getY() + 0.12, stone.getZ() + 0.5 + Math.sin(angle) * r);
    }

    private void patrol(ServerLevel level) {
        setDeltaMovement(Vec3.ZERO);
        boolean company = level.getNearestPlayer(getX(), getY(), getZ(), 3.0, p -> !p.isSpectator()) != null;
        if (casting() == 0 && !company) {
            if (pause > 0) {
                if (--pause == 0 && getRandom().nextInt(3) == 0) way = -way;
            } else {
                angle += way * 0.03;
                // at least three seconds under way before it may stop to rest
                if (--pause < -60 && getRandom().nextInt(120) == 0) pause = 30 + getRandom().nextInt(60);
                else if (pause == 0) pause = -1;
            }
        }
        Vec3 step = path(post, angle).subtract(position());
        if (step.lengthSqr() > 36) {
            blink(level, path(post, angle));
        } else if (step.lengthSqr() > 1.0E-4) {
            if (step.lengthSqr() > 0.0144) step = step.normalize().scale(0.12);
            setPos(position().add(step));
            if (step.horizontalDistanceSqr() > 0.001) setYRot((float) (Math.atan2(step.z, step.x) * 180 / Math.PI) - 90);
        }
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    @Override
    public boolean isPushable() {
        return false;
    }

    // ---- its watch and its magic ----

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        int glow = look().glow;
        // a slow double helix of sparks round the Watcher
        if (tickCount % 6 == 0) {
            double a = tickCount * 0.11;
            for (int i = 0; i < 2; i++)
                level.sendParticles(StoneWatchers.orbit(glow), getX(), getY() + 0.15, getZ(), 0, 0.75, 0.035, a + i * Math.PI, 1.0);
        }
        if (post == null) return;
        if (tickCount % 100 == 0 && level.isLoaded(post) && !level.getBlockState(post).is(Waystones.WAYSTONE.get())) {
            discard(); // its stone is gone (only creative can take one): so is its watch
            return;
        }
        patrol(level);
        if (tickCount % 10 == 0) smite(level, Vec3.atBottomCenterOf(post), GUARD_RANGE, look().glow, 0xFFFFFF);
        Vec3 gem = gem(post);
        if (tickCount % PULSE_EVERY == 0) pulse(level, gem, glow);
        int cast = casting();
        if (cast > 0) {
            entityData.set(CASTING, cast - 1);
            getLookControl().setLookAt(gem);
            // two streams of light from the raised hands into the gem
            Vec3 side = Vec3.directionFromRotation(0, yBodyRot + 90).scale(0.55);
            for (int s = -1; s <= 1; s += 2) {
                Vec3 hand = position().add(side.scale(s)).add(0, 1.85, 0);
                double t = (tickCount % 10) / 10.0;
                for (int i = 0; i < 3; i++) {
                    double k = (t + i) / 3.0;
                    Vec3 p = hand.lerp(gem, k).add(0, Math.sin(k * Math.PI) * 0.4, 0);
                    level.sendParticles(StoneWatchers.mote(glow), p.x, p.y, p.z, 1, 0.03, 0.03, 0.03, 0);
                }
            }
            if (cast == 1) {
                pulse(level, gem, glow);
                pulse(level, gem.add(0, 0.5, 0), glow);
                level.playSound(null, post, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.2F, 0.6F);
            }
        } else if (tickCount % CAST_EVERY == 0) {
            entityData.set(CASTING, CAST_TICKS);
            level.playSound(null, blockPosition(), SoundEvents.ILLUSIONER_PREPARE_MIRROR, SoundSource.NEUTRAL, 0.5F, 0.8F);
        }
    }

    /**
     * The nearest monster it can see within {@code range} of {@code centre} dies in a lash of its magic. Named ones are
     * somebody's, and bosses are left alone, or a stone would win a player's fights for them.
     */
    void smite(ServerLevel level, Vec3 centre, double range, int colour, int other) {
        Mob found = null;
        double best = Double.MAX_VALUE;
        for (Mob m : level.getEntitiesOfClass(Mob.class, new AABB(centre, centre).inflate(range, 8, range), m -> m instanceof Enemy && m.isAlive())) {
            double far = distanceToSqr(m);
            if (far < best && !m.hasCustomName() && m.getMaxHealth() < BOSS_HEALTH
                    && Math.hypot(m.getX() - centre.x, m.getZ() - centre.z) <= range && hasLineOfSight(m)) {
                found = m;
                best = far;
            }
        }
        if (found == null) return;
        Vec3 from = position().add(0, 2.0, 0), to = found.position().add(0, found.getBbHeight() * 0.5, 0);
        int steps = (int) (from.distanceTo(to) * 4) + 2;
        for (int i = 0; i <= steps; i++) {
            Vec3 p = from.lerp(to, (double) i / steps);
            level.sendParticles(StoneWatchers.mote(i % 2 == 0 ? colour : other), p.x, p.y, p.z, 1, 0.04, 0.04, 0.04, 0);
        }
        for (int i = 0; i < 36; i++)
            level.sendParticles(StoneWatchers.mote(i % 3 == 0 ? other : colour), to.x, to.y, to.z, 0,
                    getRandom().nextGaussian(), getRandom().nextGaussian(), getRandom().nextGaussian(), 0.16);
        level.playSound(null, blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.NEUTRAL, 0.8F, 1.3F);
        found.hurtServer(level, level.damageSources().indirectMagic(this, this), Float.MAX_VALUE);
    }

    /** The middle of the stone's gems (inside the head of the stone, which wears one on each rune face). */
    static Vec3 gem(BlockPos stone) {
        return new Vec3(stone.getX() + 0.5, stone.getY() + 2.31, stone.getZ() + 0.5);
    }

    /** A ring of sparks flung out from the gem, and a few that circle it upward. */
    static void pulse(ServerLevel level, Vec3 gem, int glow) {
        for (int i = 0; i < 24; i++) {
            double a = i * Math.PI / 12;
            level.sendParticles(StoneWatchers.mote(glow), gem.x + Math.cos(a) * 0.5, gem.y, gem.z + Math.sin(a) * 0.5, 0, Math.cos(a), 0, Math.sin(a), 0.16);
        }
        for (int i = 0; i < 6; i++)
            level.sendParticles(StoneWatchers.orbit(glow), gem.x, gem.y - 0.5, gem.z, 0, 0.65, 0.03, i * Math.PI / 3, 1.0);
    }

    private void burst(ServerLevel level) {
        for (int i = 0; i < 40; i++)
            level.sendParticles(StoneWatchers.mote(look().glow), getX(), getY() + 1.1, getZ(), 0,
                    getRandom().nextGaussian(), getRandom().nextGaussian() * 0.6, getRandom().nextGaussian(), 0.12);
    }

    /** Gone in a burst of runes, and there again at {@code to}. */
    private void blink(ServerLevel level, Vec3 to) {
        burst(level);
        teleportTo(to.x, to.y, to.z);
        burst(level);
        level.playSound(null, blockPosition(), SoundEvents.ILLUSIONER_MIRROR_MOVE, SoundSource.NEUTRAL, 1.0F, 1.0F);
    }

    @Override
    public boolean hurtServer(ServerLevel level, DamageSource source, float damage) {
        if (source.is(net.minecraft.tags.DamageTypeTags.BYPASSES_INVULNERABILITY)) return super.hurtServer(level, source, damage);
        if (source.getEntity() instanceof Player player && !player.isCreative() && source.getDirectEntity() != null) {
            long now = level.getGameTime();
            if (now - warned.getOrDefault(player, -1000L) < 20) return false;
            warned.put(player, now);
            Tribe.of(Tribe.WATCHERS).addReputation(player, HARM);
            Vec3 away = player.position().subtract(position()).normalize();
            player.push(away.x * 1.4, 0.55, away.z * 1.4);
            player.syncVelocity = true;
            player.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 80));
            player.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 140, 1));
            player.hurtServer(level, level.damageSources().indirectMagic(this, this), 6.0F);
            level.playSound(null, blockPosition(), SoundEvents.EVOKER_CAST_SPELL, SoundSource.HOSTILE, 1.0F, 0.7F);
            say(player, "chat.mechanical.stone_watcher.harm");
            if (post != null) {
                angle += Math.PI / 2 * (1 + getRandom().nextInt(3));
                blink(level, path(post, angle));
            }
        }
        return false;
    }

    private void say(Player player, String key) {
        player.sendSystemMessage(Component.translatable("chat.mechanical.tribesperson.says", getDisplayName(), Component.translatable(key)));
        // shouted aloud from where it stands (scripts/gen_voices.py)
        playSound(net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("mechanical", "voice." + key)), 2.0F, 1.0F);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        ItemStack held = player.getItemInHand(hand);
        if (!isAlive() || held.is(StoneWatchers.SPAWN_EGG.get())) return super.mobInteract(player, hand);
        if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        FirePit.award(sp, "wilderness/stone_watcher");
        Tribe tribe = Tribe.of(Tribe.WATCHERS);
        if (tribe.hostileTo(player)) {
            if (!held.is(Coins.GOLD_COIN.get())) {
                TribeDialog.open(sp, this, NpcTalk.mood("watcher", tribe.reputation(player)), 0);
                return InteractionResult.CONSUME;
            }
            held.consume(1, player);
            tribe.addReputation(player, ATONE);
            say(player, "chat.mechanical.stone_watcher.atone");
            return InteractionResult.SUCCESS;
        }
        getLookControl().setLookAt(player);
        if (WardensLantern.holdingSnuffed(player) != null) { // the Ward's Curse: outside the Wood the Watchers know the light too
            if (!WardensLantern.mayLight(sp)) {
                TribeDialog.open(sp, this, Component.translatable("talk.mechanical.watcher.lantern_not_yet",
                        com.mechanical.skills.Skills.totalLevel(sp), WardensLantern.LIGHT_LEVEL), 0);
                return InteractionResult.SUCCESS;
            }
            WardensLantern.light(sp);
            WardensLantern.kindle((ServerLevel) level(), position().add(0, 2.0, 0), sp, 0xFFFFFF, look().glow);
            TribeDialog.open(sp, this, Component.translatable("talk.mechanical.watcher.lantern"), 0);
            return InteractionResult.SUCCESS;
        }
        TribeDialog.open(sp, this, NpcTalk.join(NpcTalk.mood("watcher", tribe.reputation(player)), OakQuests.questWords(OakQuests.Line.WATCHERS, player)),
                OakQuests.of(OakQuests.Line.WATCHERS, player).closed() ? 0 : TribeDialog.QUEST);
        return InteractionResult.SUCCESS;
    }

    @Override
    public void answer(ServerPlayer player, int choice) {
        if (choice == TribeDialog.CHOOSE_QUEST) OakQuests.open(player, this);
    }

    // ---- its voice ----

    @Override
    protected SoundEvent getAmbientSound() {
        String idle = idleVoice();
        return idle == null ? SoundEvents.BEACON_AMBIENT
                : SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier.fromNamespaceAndPath("mechanical", idle + ".idle"));
    }

    /** Whose mutterings these are (scripts/gen_voices.py), or null for only the hum. */
    protected String idleVoice() {
        return "watcher";
    }

    @Override
    public void playAmbientSound() {
        if (idleVoice() == null) super.playAmbientSound();
        else playSound(getAmbientSound(), 1.0F, 1.0F); // recorded as it should sound, not pitched like the hum
    }

    @Override
    public int getAmbientSoundInterval() {
        return 400;
    }

    @Override
    public float getVoicePitch() {
        return 1.4F;
    }
}
