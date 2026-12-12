package com.mechanical.magic;

import org.jspecify.annotations.Nullable;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.phys.Vec3;

/**
 * One spell (docs/staff-crafting-plan.md, "Spell-typer"): its id (lang {@code spell.mechanical.<id>}, sounds
 * {@code mechanical:spell.<id>.*}), element, type, mana (per cast for CAST, per second for CHANNEL), base cooldown in ticks
 * (CAST only), base damage (per cast, or per pulse of a channel) and what it does. A staff's base spell is the one
 * registered for its element ({@link Spells#register}, {@link Spells#base}).
 */
public record Spell(String id, Element element, Type type, float mana, int cooldown, float damage, Effect effect) {
    /**
     * CAST and CHANNEL are the base spells'. Runes also have NOVA (a ring round the caster: {@link Spells#nova}), ZONE (a place
     * that stays for a while: {@link SpellZone}) and SELF, all cast with one click. The others are for later spells.
     */
    public enum Type { CAST, CHANNEL, CHARGE, NOVA, ZONE, AURA, SELF, SUMMON, TRAP }

    /**
     * What the spell does, on the server. CAST: once per cast. CHANNEL: every tick it is held ({@link Cast#tick} counts from 0).
     * Return true when it reached a living target or did its effect this time: that pays the MAGIC XP for the mana spent
     * (none for a cast into the air). A projectile returns false and calls {@link Spells#reward} itself when it hits.
     */
    @FunctionalInterface
    public interface Effect {
        boolean run(Cast cast);
    }

    /** One cast, or one tick of a channel: the caster, the staff, the staff's damage multiplier for this spell. */
    public record Cast(ServerLevel level, ServerPlayer caster, ItemStack staff, Spell spell, float multiplier, int tick) {
        /** The spell's base damage with the staff's power and affinity. */
        public float damage() {
            return spell.damage() * multiplier;
        }

        /** Where the staff's head is (projectiles start and beams leave here). */
        public Vec3 tip() {
            return Spells.tip(caster, 1);
        }

        /** Spell damage from the caster, through {@code direct} (a projectile) or straight from the caster when null. */
        public DamageSource source(@Nullable Entity direct) {
            return Spells.source(level, direct, caster);
        }

        /** Hurts {@code target} with spell damage; true if it took it. */
        public boolean hurt(LivingEntity target, float amount) {
            return target.hurtServer(level, source(null), amount);
        }
    }
}
