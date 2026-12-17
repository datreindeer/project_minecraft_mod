package com.mechanical.hostile;

import java.util.EnumSet;
import java.util.Map;
import java.util.WeakHashMap;

import com.mechanical.Mechanical;
import com.mechanical.NightDangers;
import com.mechanical.Undead;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.BlockParticleOption;
import net.minecraft.core.particles.ItemParticleOption;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.tags.ItemTags;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.ai.attributes.AttributeInstance;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.ai.goal.Goal;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;

/**
 * What a Draugr does beyond vanilla's zombie: climbs out of the earth, scents people it cannot see, and throws itself at
 * its prey; the Brute slams the ground instead, the Warrior stands behind its shield, and some crawl on without their legs.
 * The entity's pose (synced by vanilla, not saved) tells clients which of these to show (client/hostile/DraugrClient).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class DraugrGoals {
    public static final int EMERGE_TICKS = 44, SNIFF_TICKS = 50;
    static final int WIND_UP = 14, IN_AIR = 16;
    public static final int SLAM_WIND = 22, SLAM_REST = 14, STUN = 45, THROW_WIND = 26;
    static final double LEAP_MIN = 2.6, LEAP_MAX = 5.5, GAUNT_LEAP = 8, SLAM_REACH = 3.4;
    private static final double SCENT = 24;
    /** Lost its legs (saved): it crawls, low enough to get in under things, its pose SITTING. */
    public static final String CRAWLER_TAG = "mechanical.draugr_crawler";
    private static final String LEGS_TAG = "mechanical.draugr_legs";
    private static final Identifier CRAWL = Identifier.fromNamespaceAndPath(Mechanical.MODID, "draugr_crawl");
    private static final Map<Zombie, Guard> GUARDS = new WeakHashMap<>();

    /** {@code fresh}: new in the world, so it may still have to dig itself out. */
    public static void add(Zombie zombie, boolean fresh) {
        boolean runic = zombie instanceof RunicDraugr, draugr = runic || zombie.getType() == EntityTypes.ZOMBIE, drowned = zombie.getType() == EntityTypes.DROWNED;
        if (fresh && (draugr || zombie.getType() == EntityTypes.HUSK) && inEarth(zombie)) zombie.goalSelector.addGoal(-1, new Emerge(zombie));
        if (!drowned) zombie.goalSelector.addGoal(5, new Sniff(zombie));
        Undead.ZombieLook look = look(zombie);
        zombie.goalSelector.addGoal(1, look == Undead.ZombieLook.BRUTE ? new Slam(zombie) : runic ? new Throw(zombie) : new Leap(zombie, look == Undead.ZombieLook.GAUNT));
        if (look == Undead.ZombieLook.WARRIOR) {
            Guard guard = new Guard(zombie);
            GUARDS.put(zombie, guard);
            zombie.goalSelector.addGoal(0, guard);
        }
        if (isCrawler(zombie)) zombie.setPose(Pose.SITTING);
    }

    /** Its look, or null for the husk, the drowned and the risen villager, who have but one. */
    private static Undead.ZombieLook look(Zombie zombie) {
        return zombie.getType() == EntityTypes.ZOMBIE ? Undead.zombieLook(zombie) : null;
    }

    public static boolean isCrawler(Zombie zombie) {
        return zombie.entityTags().contains(CRAWLER_TAG);
    }

    private static Pose rest(Zombie zombie) {
        return isCrawler(zombie) ? Pose.SITTING : Pose.STANDING;
    }

    /** Cut half down, some lose their legs and come on regardless. */
    @SubscribeEvent
    static void onHurt(LivingDamageEvent.Post event) {
        if (!(event.getEntity() instanceof Zombie zombie) || zombie.level().isClientSide() || !zombie.isAlive() || event.getInflictedDamage() < 3
                || zombie.getHealth() > zombie.getMaxHealth() / 2 || zombie.entityTags().contains(LEGS_TAG) || zombie.isInWater()) return;
        Undead.ZombieLook look = look(zombie);
        if (look == null ? zombie.getType() != EntityTypes.HUSK : look.ordinal() >= Undead.ZombieLook.BRUTE.ordinal()) return;
        zombie.addTag(LEGS_TAG); // rolled once
        if (zombie.getRandom().nextFloat() < 0.35F) crawl(zombie);
    }

    static void crawl(Zombie zombie) {
        zombie.addTag(CRAWLER_TAG);
        zombie.setPose(Pose.SITTING);
        AttributeInstance speed = zombie.getAttribute(Attributes.MOVEMENT_SPEED);
        if (speed != null) speed.addOrReplacePermanentModifier(new AttributeModifier(CRAWL, -0.4, AttributeModifier.Operation.ADD_MULTIPLIED_BASE));
        if (zombie.level() instanceof ServerLevel level) {
            level.sendParticles(new ItemParticleOption(ParticleTypes.ITEM, Items.BONE), zombie.getX(), zombie.getY() + 0.5, zombie.getZ(), 14, 0.2, 0.2, 0.2, 0.08);
            zombie.playSound(SoundEvents.SKELETON_HURT, 1.0F, 0.6F);
        }
    }

    /** The Warrior's shield takes what comes from the front while it stands on guard: go round it, wait for its blow, or use an axe. */
    @SubscribeEvent
    static void onIncoming(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Zombie zombie && zombie.level() instanceof ServerLevel && GUARDS.get(zombie) instanceof Guard guard && guard.takes(event.getSource()))
            event.setCanceled(true);
    }

    private static BlockState ground(Zombie zombie) {
        return zombie.level().getBlockState(BlockPos.containing(zombie.getX(), zombie.getY() - 0.2, zombie.getZ()));
    }

    private static boolean inEarth(Zombie zombie) {
        BlockState ground = ground(zombie);
        return !zombie.isPassenger() && !zombie.isInWater()
                && (ground.is(BlockTags.DIRT) || ground.is(BlockTags.SAND) || ground.is(Blocks.GRASS_BLOCK) || ground.is(Blocks.GRAVEL) || ground.is(Blocks.SNOW_BLOCK));
    }

    private static void earth(Zombie zombie, int count, double spread) {
        if (zombie.level() instanceof ServerLevel level && !ground(zombie).isAir())
            level.sendParticles(new BlockParticleOption(ParticleTypes.BLOCK, ground(zombie)), zombie.getX(), zombie.getY() + 0.1, zombie.getZ(), count, spread, 0.1, spread, 0.05);
    }

    /** Shared: holds one pose for as long as it runs, and is not broken off. */
    private abstract static class Posed extends Goal {
        final Zombie mob;
        int ticks;

        Posed(Zombie mob) {
            this.mob = mob;
            setFlags(EnumSet.of(Flag.MOVE, Flag.LOOK, Flag.JUMP));
        }

        void pose(Pose pose) {
            if (mob.isAlive()) mob.setPose(pose); // the dead keep DYING
        }

        @Override
        public void start() {
            ticks = 0;
            mob.getNavigation().stop();
        }

        @Override
        public void stop() {
            pose(rest(mob));
        }

        @Override
        public boolean requiresUpdateEveryTick() {
            return true;
        }
    }

    static class Emerge extends Posed {
        private boolean done;

        Emerge(Zombie mob) {
            super(mob);
            mob.setPose(Pose.EMERGING); // from the first tick: it is never seen standing there first
        }

        @Override
        public boolean canUse() {
            return !done;
        }

        @Override
        public boolean canContinueToUse() {
            return ticks < EMERGE_TICKS;
        }

        @Override
        public boolean isInterruptable() {
            return false;
        }

        @Override
        public void tick() {
            if (ticks++ % 4 == 0) {
                earth(mob, 8, 0.25);
                mob.playSound(ground(mob).getSoundType().getBreakSound(), 0.8F, 0.6F + mob.getRandom().nextFloat() * 0.2F);
            }
            if (ticks == 16) mob.playAmbientSound();
        }

        @Override
        public void stop() {
            done = true;
            super.stop();
        }
    }

    /** With nothing to chase it stops, head up; a player near enough is scented through walls, and it shambles that way. */
    static class Sniff extends Posed {
        Sniff(Zombie mob) {
            super(mob);
        }

        @Override
        public boolean canUse() {
            return mob.getTarget() == null && !isCrawler(mob) && mob.onGround() && mob.getNavigation().isDone() && mob.getRandom().nextInt(reducedTickDelay(160)) == 0;
        }

        @Override
        public boolean canContinueToUse() {
            return ticks < SNIFF_TICKS && mob.getTarget() == null;
        }

        @Override
        public void start() {
            super.start();
            pose(Pose.SNIFFING);
            mob.playSound(SoundEvents.SNIFFER_SNIFFING, 0.6F, 0.6F);
        }

        @Override
        public void tick() {
            ticks++;
        }

        @Override
        public void stop() {
            super.stop();
            if (ticks < SNIFF_TICKS) return;
            Player player = mob.level().getNearestPlayer(mob.getX(), mob.getY(), mob.getZ(), SCENT, p -> !((Player) p).isCreative() && !p.isSpectator());
            if (player != null && !NightDangers.nearFire(mob.level(), player.position(), 20)) mob.getNavigation().moveTo(player.getX(), player.getY(), player.getZ(), 0.9);
        }
    }

    /** Draws back (the warning), then throws itself at where its prey stood: a step aside makes it miss. */
    static class Leap extends Posed {
        private int ready;
        private Vec3 at = Vec3.ZERO;
        private boolean hit;
        private final double reach;
        private final int rest;

        Leap(Zombie mob, boolean gaunt) {
            super(mob);
            reach = gaunt ? GAUNT_LEAP : LEAP_MAX;
            rest = gaunt ? 35 : 70;
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mob.getTarget();
            if (target == null || !target.isAlive() || mob.tickCount < ready || !mob.onGround() || mob.isPassenger() || mob.isInWater() || isCrawler(mob)) return false;
            double d = mob.distanceTo(target);
            return d >= LEAP_MIN && d <= reach && Math.abs(target.getY() - mob.getY()) < 1.5 && mob.getSensing().hasLineOfSight(target);
        }

        @Override
        public boolean canContinueToUse() {
            return ticks < WIND_UP || ticks < WIND_UP + IN_AIR && (ticks < WIND_UP + 3 || !mob.onGround());
        }

        @Override
        public void start() {
            super.start();
            hit = false;
            at = mob.getTarget().position();
            pose(Pose.ROARING);
            mob.playSound(SoundEvents.ZOMBIE_VILLAGER_AMBIENT, 1.0F, 0.55F);
        }

        @Override
        public void tick() {
            ticks++;
            LivingEntity target = mob.getTarget();
            if (ticks < WIND_UP) {
                if (target != null && ticks < WIND_UP - 5) at = target.position(); // the last moments it no longer follows
                mob.getLookControl().setLookAt(at.x, at.y + 1, at.z, 30, 30);
            } else if (ticks == WIND_UP) {
                pose(Pose.LONG_JUMPING);
                Vec3 to = at.subtract(mob.position()).multiply(1, 0, 1);
                double d = Math.max(0.1, to.length());
                mob.setDeltaMovement(to.scale((Math.min(d, reach) + 0.6) / 6.8 / d).add(0, 0.36, 0));
                mob.setYRot((float) (Math.toDegrees(Math.atan2(to.z, to.x)) - 90));
                mob.yBodyRot = mob.yHeadRot = mob.getYRot();
            } else if (!hit && target != null && mob.level() instanceof ServerLevel level && mob.getBoundingBox().inflate(0.35, 0.1, 0.35).intersects(target.getBoundingBox())) {
                hit = true;
                mob.doHurtTarget(level, target);
            }
        }

        @Override
        public void stop() {
            super.stop();
            if (ticks >= WIND_UP) earth(mob, 10, 0.4);
            ready = mob.tickCount + rest + mob.getRandom().nextInt(rest);
        }
    }

    /** The Brute: the great fist goes up, and the ground shakes for everyone standing on it near by. Jump, or step back. */
    static class Slam extends Posed {
        private int ready;

        Slam(Zombie mob) {
            super(mob);
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mob.getTarget();
            return target != null && target.isAlive() && mob.tickCount >= ready && mob.onGround() && mob.distanceTo(target) < SLAM_REACH;
        }

        @Override
        public boolean canContinueToUse() {
            return ticks < SLAM_WIND + SLAM_REST;
        }

        @Override
        public boolean isInterruptable() {
            return false;
        }

        @Override
        public void start() {
            super.start();
            pose(Pose.ROARING);
            mob.playSound(SoundEvents.RAVAGER_ROAR, 0.8F, 0.7F);
        }

        @Override
        public void tick() {
            if (++ticks < SLAM_WIND) {
                if (mob.getTarget() != null) mob.getLookControl().setLookAt(mob.getTarget(), 30, 30);
                return;
            }
            if (ticks > SLAM_WIND || !(mob.level() instanceof ServerLevel level)) return;
            pose(Pose.DIGGING);
            earth(mob, 70, 1.3);
            mob.playSound(SoundEvents.MACE_SMASH_GROUND_HEAVY, 1.0F, 0.7F);
            for (LivingEntity near : level.getEntitiesOfClass(LivingEntity.class, mob.getBoundingBox().inflate(SLAM_REACH, 0.5, SLAM_REACH),
                    e -> e.onGround() && e.isAlive() && !(e instanceof Enemy) && mob.distanceTo(e) < SLAM_REACH)) {
                if (!near.hurtServer(level, mob.damageSources().mobAttack(mob), (float) mob.getAttributeValue(Attributes.ATTACK_DAMAGE) * 1.3F)) continue;
                Vec3 away = near.position().subtract(mob.position()).multiply(1, 0, 1).normalize();
                near.push(away.x * 0.9, 0.45, away.z * 0.9);
                near.syncVelocity = true;
            }
        }

        @Override
        public void stop() {
            super.stop();
            ready = mob.tickCount + 60 + mob.getRandom().nextInt(50);
        }
    }

    /** The Runic one: a rune lights up in his raised hand, and he throws it; it bursts where it lands. */
    static class Throw extends Posed {
        private int ready;

        Throw(Zombie mob) {
            super(mob);
        }

        @Override
        public boolean canUse() {
            LivingEntity target = mob.getTarget();
            if (target == null || !target.isAlive() || mob.tickCount < ready || !mob.onGround() || mob.isInWater()) return false;
            double d = mob.distanceTo(target);
            return d > 3.5 && d < 14 && mob.getSensing().hasLineOfSight(target);
        }

        @Override
        public boolean canContinueToUse() {
            return ticks < THROW_WIND + 10;
        }

        @Override
        public void start() {
            super.start();
            pose(Pose.ROARING);
            mob.playSound(SoundEvents.EVOKER_PREPARE_ATTACK, 0.8F, 0.6F);
        }

        @Override
        public void tick() {
            ticks++;
            LivingEntity target = mob.getTarget();
            if (target == null) return;
            mob.getLookControl().setLookAt(target, 30, 30);
            if (!(mob.level() instanceof ServerLevel level)) return;
            if (ticks < THROW_WIND && ticks % 2 == 0) { // growing in the raised right hand
                Vec3 hand = mob.position().add(new Vec3(-0.4, 2.45, 0.1).yRot((float) Math.toRadians(-mob.yBodyRot)));
                level.sendParticles(com.mechanical.magic.SpellParticles.glow(RunicDraugr.GLOW, 1 + 2.5F * ticks / THROW_WIND), hand.x, hand.y, hand.z, 1, 0.03, 0.03, 0.03, 0);
            }
            if (ticks != THROW_WIND) return;
            pose(Pose.STANDING);
            mob.swing(net.minecraft.world.InteractionHand.MAIN_HAND, net.minecraft.world.item.component.SwingAnimation.DEFAULT);
            Vec3 from = mob.getEyePosition().add(0, 0.4, 0), to = target.position().add(0, target.getBbHeight() * 0.5, 0).subtract(from);
            com.mechanical.magic.SpellBolt.shoot(NightMagic.THROWN_RUNE, mob, from, to.add(0, to.length() * 0.08, 0), 5);
            mob.playSound(SoundEvents.EVOKER_CAST_SPELL, 0.8F, 0.8F);
        }

        @Override
        public void stop() {
            super.stop();
            ready = mob.tickCount + 70 + mob.getRandom().nextInt(50);
        }
    }

    /** The Warrior's shield. Runs only while the guard is broken: it staggers, open to anything. */
    static class Guard extends Posed {
        static final int HOLDS = 4;
        private int left = HOLDS;
        private boolean broken;

        Guard(Zombie mob) {
            super(mob);
        }

        boolean takes(DamageSource source) {
            Vec3 from = source.getSourcePosition();
            if (from == null || source.is(DamageTypeTags.BYPASSES_SHIELD) || mob.getTarget() == null || broken || mob.getPose() != Pose.STANDING || mob.getCurrentSwing() != null) return false;
            Vec3 to = from.subtract(mob.position()).multiply(1, 0, 1).normalize();
            if (to.dot(Vec3.directionFromRotation(0, mob.yBodyRot)) < 0.35) return false;
            boolean axe = source.getDirectEntity() instanceof LivingEntity by && by.getMainHandItem().is(ItemTags.AXES);
            broken = --left <= 0 || axe;
            mob.playSound(broken ? SoundEvents.SHIELD_BREAK.value() : SoundEvents.SHIELD_BLOCK.value(), 1.0F, 0.8F);
            return true;
        }

        @Override
        public boolean canUse() {
            return broken;
        }

        @Override
        public boolean canContinueToUse() {
            return ticks < STUN;
        }

        @Override
        public boolean isInterruptable() {
            return false;
        }

        @Override
        public void start() {
            super.start();
            pose(Pose.SLIDING);
        }

        @Override
        public void tick() {
            ticks++;
        }

        @Override
        public void stop() {
            super.stop();
            broken = false;
            left = HOLDS;
        }
    }

    private DraugrGoals() {}
}
