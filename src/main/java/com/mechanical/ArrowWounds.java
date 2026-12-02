package com.mechanical;

import com.mechanical.skills.SkillPerks;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.WeakHashMap;
import java.util.function.Supplier;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.RandomSource;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.animal.Animal;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;

/**
 * An arrow hit rolls an outcome (see {@link #roll}): perfect shot (instant kill), serious wound (bleeds until death), shallow
 * wound (bleeds 10-20 s, then the arrows fall out) or graze (just the hit). Stuck arrows make the animal bleed: it keeps running, sprays more and more blood and
 * loses health faster and faster until it dies. Then the arrows fall out next to the body; poor arrows may have broken
 * (a feather is left instead).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class ArrowWounds {
    /** The arrows stuck in an animal (one stack of 1 per arrow). */
    public static final Supplier<AttachmentType<List<ItemStack>>> STUCK = Mechanical.ATTACHMENTS.register("stuck_arrows", () -> AttachmentType
            .<List<ItemStack>>builder(() -> List.of())
            .serialize(ItemStack.CODEC.listOf().fieldOf("arrows"))
            .sync(ItemStack.OPTIONAL_LIST_STREAM_CODEC) // the client draws each by its parts (StuckArrowLayer)
            .build());
    /** Set by a real wound (Blood#wounds), cleared when stanched or healed: low health from anything else doesn't bleed (Blood#isBleeding). */
    public static final Supplier<AttachmentType<Boolean>> WOUNDED = Mechanical.ATTACHMENTS.register("wounded", () -> AttachmentType
            .builder(() -> false)
            .serialize(com.mojang.serialization.Codec.BOOL.fieldOf("wounded"))
            .build());

    /** Game time a shallow wound stops bleeding (arrows fall out then); 0 = a serious wound that bleeds until death. */
    public static final Supplier<AttachmentType<Long>> SHALLOW_END = Mechanical.ATTACHMENTS.register("shallow_wound_end", () -> AttachmentType
            .builder(() -> 0L)
            .serialize(com.mojang.serialization.Codec.LONG.fieldOf("end"))
            .build());

    // ---- tunables: what one arrow hit does ----
    /** Perfect shot (instant kill): base chance and bonuses for a full draw, a high hit and a target that had not noticed the shooter. */
    static final double PERFECT_BASE = 0.03, PERFECT_FULL_DRAW = 0.04, PERFECT_HEADSHOT = 0.05, PERFECT_UNAWARE = 0.04;
    /** Animals above this max health take a heavy hit (+50% of the arrow's damage) instead of dying. */
    static final float PERFECT_MAX_HEALTH = 30F;
    static final float PERFECT_HEAVY_EXTRA = 0.5F;
    /** Chance that the arrow sticks and bleeds at all: base, extra when already wounded, extra for barbed arrows. */
    static final double BLEED_BASE = 0.35, BLEED_WOUNDED = 0.20, BLEED_BARBED = 0.25;
    /** Health left (fraction, after the hit): above SAFE only shallow wounds; below DEEP bleeding is near certain. */
    static final double HP_SAFE = 0.75, HP_DEEP = 0.40, BLEED_DEEP_MIN = 0.92;
    /** Among bleeding wounds, the chance of a serious one: at SAFE health ... at DEEP health (barbed: extra). */
    static final double SERIOUS_AT_SAFE = 0.15, SERIOUS_AT_DEEP = 0.80, SERIOUS_BARBED = 0.15;
    /** A shallow wound bleeds this many ticks (min + random up to extra): 10-20 s. */
    static final int SHALLOW_MIN_TICKS = 200, SHALLOW_EXTRA_TICKS = 200;

    private static final float BLEED_PER_ARROW = 1.0F;
    /** Ticks between bleed hits: starts slow, gets faster the longer the wound bleeds. */
    private static final int BLEED_START_INTERVAL = 60, BLEED_MIN_INTERVAL = 20;
    /** Server-side: when each animal got its first arrow. */
    private static final Map<LivingEntity, Long> WOUNDED_AT = new WeakHashMap<>();

    public static void init() {}

    /** Arrows stick in animals and in tribespeople. */
    private static boolean stick(LivingEntity entity) {
        return entity instanceof Animal || entity instanceof com.mechanical.people.Tribesperson;
    }

    public static int count(LivingEntity entity) {
        return entity.getData(STUCK).size();
    }

    public enum Outcome { PERFECT, SERIOUS, SHALLOW, GRAZE }

    /** The chance of a perfect shot from the shot's quality plus the Archery perk bonus. */
    static double perfectChance(boolean fullDraw, boolean high, boolean unaware, double perkBonus) {
        return PERFECT_BASE + (fullDraw ? PERFECT_FULL_DRAW : 0) + (high ? PERFECT_HEADSHOT : 0) + (unaware ? PERFECT_UNAWARE : 0) + perkBonus;
    }

    /** What an arrow hit does, from the health left after it. Tribespeople never get a perfect shot. */
    static Outcome roll(double hp, boolean person, boolean wounded, boolean barbed, double perfectChance, double bleedBonus, RandomSource r) {
        if (!person && r.nextDouble() < perfectChance) return Outcome.PERFECT;
        double bleed = BLEED_BASE + bleedBonus + (wounded ? BLEED_WOUNDED : 0) + (barbed ? BLEED_BARBED : 0);
        if (hp < HP_DEEP) bleed = Math.max(bleed, BLEED_DEEP_MIN);
        if (r.nextDouble() >= Math.min(bleed, 1)) return Outcome.GRAZE;
        double serious = hp > HP_SAFE ? 0 : SERIOUS_AT_DEEP - (SERIOUS_AT_DEEP - SERIOUS_AT_SAFE) * Math.max(0, hp - HP_DEEP) / (HP_SAFE - HP_DEEP);
        if (hp <= HP_SAFE && barbed) serious += SERIOUS_BARBED;
        return r.nextDouble() < serious ? Outcome.SERIOUS : Outcome.SHALLOW;
    }

    private static boolean striking;

    /** An instant kill; a big animal only takes a heavy hit. True if it died. */
    static boolean strikePerfect(LivingEntity entity, ServerLevel level, DamageSource source, float arrowDamage) {
        boolean kill = entity.getMaxHealth() <= PERFECT_MAX_HEALTH;
        striking = true;
        try {
            entity.setInvulnerableTime(0);
            entity.hurtServer(level, source, kill ? entity.getHealth() + 1000F : arrowDamage * PERFECT_HEAVY_EXTRA);
        } finally {
            striking = false;
        }
        return !entity.isAlive();
    }

    private static boolean hidesBlood(LivingEntity animal) {
        return animal instanceof com.mechanical.wildlife.WildAnimal wild && wild.bloodOnlyWhenBleeding() && !Blood.isBleeding(animal);
    }

    @SubscribeEvent
    static void onHurt(LivingDamageEvent.Post event) {
        LivingEntity entity = event.getEntity();
        if (!stick(entity) || entity.level().isClientSide()
                || !(event.getSource().getDirectEntity() instanceof AbstractArrow arrow) || arrow.pickup != AbstractArrow.Pickup.ALLOWED) return;
        if (striking || !(entity.level() instanceof ServerLevel level)) return;
        List<ItemStack> was = entity.getData(STUCK);
        ItemStack arrowStack = arrow.getPickupItemStackOrigin().copyWithCount(1);
        Player shooter = arrow.getOwner() instanceof Player p ? p : null;
        boolean person = entity instanceof com.mechanical.people.Tribesperson;
        boolean barbed = arrowStack.is(Mechanical.BARBED_ARROW.get());
        boolean unaware = was.isEmpty() && !(entity instanceof Mob m && m.getTarget() != null);
        double perfect = perfectChance(arrow.isCritArrow(), arrow.getY() > entity.getY() + entity.getBbHeight() * 0.75, unaware,
                shooter == null ? 0 : SkillPerks.ARCHERY_DEADEYE.value(shooter));
        double hp = entity.getHealth() / entity.getMaxHealth();
        Outcome out = roll(hp, person, !was.isEmpty() || entity.getData(WOUNDED), barbed, perfect,
                shooter == null ? 0 : SkillPerks.HUNT_WOUNDS.value(shooter), level.getRandom());
        if (out == Outcome.PERFECT) {
            level.sendParticles(ParticleTypes.CRIT, entity.getX(), entity.getEyeY(), entity.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
            level.playSound(null, entity, SoundEvents.ARROW_HIT_PLAYER, SoundSource.PLAYERS, 1.0F, 1.5F);
            Blood.spray(level, entity.getX(), entity.getY() + entity.getBbHeight() * 0.7, entity.getZ(), 10);
            addStuck(entity, was, arrowStack);
            if (strikePerfect(entity, level, event.getSource(), event.getOriginalDamage())) return;
            // a big animal survives the heavy hit with the arrow in; the wound is serious or shallow
            out = roll(entity.getHealth() / entity.getMaxHealth(), false, true, barbed, 0, 0, level.getRandom());
            if (out == Outcome.GRAZE) out = Outcome.SHALLOW;
        } else if (out != Outcome.GRAZE) addStuck(entity, was, arrowStack);
        if (out == Outcome.GRAZE) {
            dropArrow(level, entity, arrowStack, shooter);
        } else if (out == Outcome.SERIOUS) {
            entity.removeData(SHALLOW_END);
        } else if (was.isEmpty() || entity.getData(SHALLOW_END) > 0) {
            long end = level.getGameTime() + SHALLOW_MIN_TICKS + level.getRandom().nextInt(SHALLOW_EXTRA_TICKS + 1);
            entity.setData(SHALLOW_END, Math.max(end, entity.getData(SHALLOW_END)));
        }
        if (out != Outcome.GRAZE) WOUNDED_AT.putIfAbsent(entity, level.getGameTime());
        if (!hidesBlood(entity)) Blood.spray(level, entity.getX(), entity.getY() + entity.getBbHeight() * 0.6, entity.getZ(), out == Outcome.SERIOUS ? 6 : 3);
    }

    private static void addStuck(LivingEntity entity, List<ItemStack> was, ItemStack arrow) {
        List<ItemStack> stuck = new ArrayList<>(was);
        stuck.add(arrow);
        entity.setData(STUCK, List.copyOf(stuck));
    }

    @SubscribeEvent
    static void onTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof LivingEntity animal) || !stick(animal) || !(animal.level() instanceof ServerLevel level) || !animal.isAlive()) return;
        List<ItemStack> stuck = animal.getData(STUCK);
        if (stuck.isEmpty()) return;
        // vanilla lets stuck arrows fall out over time; ours stay until death
        if (animal.getArrowCount() != stuck.size()) animal.setArrowCount(stuck.size());
        long shallowEnd = animal.getData(SHALLOW_END);
        if (shallowEnd > 0 && level.getGameTime() >= shallowEnd) { // a shallow wound stops: the arrows work loose
            pullOut(animal, level);
            animal.removeData(WOUNDED);
            return;
        }
        long bleeding = level.getGameTime() - WOUNDED_AT.computeIfAbsent(animal, a -> level.getGameTime());
        if (animal.tickCount % 20 == 0) {
            Player near = level.getNearestPlayer(animal, 48);
            AnimalFear.panic(animal, near != null ? near.position() : animal.position());
        }
        if (animal.tickCount % 10 == 0 && !hidesBlood(animal)) {
            int drops = (int) Math.min(14, 1 + bleeding / 80) * stuck.size();
            Blood.spray(level, animal.getX(), animal.getY() + animal.getBbHeight() * 0.6, animal.getZ(), Math.min(drops, 24));
        }
        int interval = (int) Math.max(BLEED_MIN_INTERVAL, BLEED_START_INTERVAL - bleeding / 20);
        if (animal.tickCount % interval == 0) {
            float damage = 0;
            for (ItemStack arrow : stuck) damage += arrow.is(Mechanical.BARBED_ARROW.get()) ? BLEED_PER_ARROW * 2 : BLEED_PER_ARROW;
            // people bind their wounds: arrows bleed them down to one heart, never to death
            if (animal instanceof com.mechanical.people.Tribesperson) damage = Math.min(damage, animal.getHealth() - 2.0F);
            if (damage > 0) animal.hurtServer(level, level.damageSources().generic(), damage);
        }
    }

    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        LivingEntity entity = event.getEntity();
        if (entity.level() instanceof ServerLevel level) pullOut(entity, level);
    }

    /** The stuck arrows fall out next to it (poor ones may have broken) and the wound stops bleeding. */
    static void pullOut(LivingEntity entity, ServerLevel level) {
        List<ItemStack> stuck = entity.getData(STUCK);
        if (stuck.isEmpty()) return;
        entity.setArrowCount(0);
        Player shooter = entity.getLastHurtByPlayer();
        for (ItemStack arrow : stuck) dropArrow(level, entity, arrow, shooter);
        entity.removeData(SHALLOW_END);
        entity.setData(STUCK, List.of());
        WOUNDED_AT.remove(entity);
    }

    /** An arrow lands by the entity; a poor one may have broken (a feather is left instead). */
    private static void dropArrow(ServerLevel level, LivingEntity entity, ItemStack arrow, Player shooter) {
        boolean breaks = level.getRandom().nextFloat() < ArrowParts.stats(arrow).breaks() && !(shooter != null && SkillPerks.HUNT_ARROW.roll(shooter));
        ItemEntity item = new ItemEntity(level, entity.getX(), entity.getY() + 0.3, entity.getZ(), breaks ? new ItemStack(Items.FEATHER) : arrow.copy());
        item.setDefaultPickUpDelay();
        level.addFreshEntity(item);
    }

    private ArrowWounds() {}
}
