package com.mechanical.magic;

import static com.mechanical.Mechanical.MODID;

import java.util.EnumMap;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.skills.Skill;
import com.mechanical.skills.SkillPerks;
import com.mechanical.skills.Skills;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageType;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.RegisterEvent;

/**
 * The spell system core (docs/staff-crafting-plan.md, "Spell-typer"). A staff casts the base spell of its element
 * ({@link #register}); right-click casts a CAST spell (mana, cooldown less the staff's Cooldown %), and holding right-click
 * keeps a CHANNEL spell going (mana per second drained per tick, slows like a drawn bow, stops when the mana runs out, on
 * release or on a hit of {@link #INTERRUPT_DAMAGE} or more). Each cast and each second of channel costs one durability.
 * Damage = base x (1 + power / 10) x (1 + affinity % / 100) x {@link #spellPower}. MAGIC XP: the mana spent / 5 when the spell reaches something
 * alive; a spell kill pays max health / 2, doubled for {@link #MAGICAL_CREATURES}. Server authoritative: the client only
 * starts the use and draws (client.SpellVisuals). Shift + right-click casts the inscribed rune's special spell ({@link Runes}).
 */
@EventBusSubscriber(modid = MODID)
public final class Spells {
    public static final ResourceKey<DamageType> DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(MODID, "spell"));
    /** Spell damage that goes through armour (Soul Wisp; in #minecraft:bypasses_armor). */
    public static final ResourceKey<DamageType> SOUL_DAMAGE = ResourceKey.create(Registries.DAMAGE_TYPE, Identifier.fromNamespaceAndPath(MODID, "spell_soul"));
    /** A spell kill of one of these pays double MAGIC XP. */
    public static final TagKey<EntityType<?>> MAGICAL_CREATURES = TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(MODID, "magical_creatures"));
    public static final int FIZZLE_COOLDOWN = 10, INTERRUPT_COOLDOWN = 20;
    /** A blinded mob takes no target further off than this. */
    public static final double BLIND_SIGHT = 2.5;
    /** A hit this big (health lost) breaks a channel. */
    public static final float INTERRUPT_DAMAGE = 4;
    /** A channel needs this many seconds of mana to start. */
    public static final float CHANNEL_START = 0.5F;
    /** A Blood spell costs health (its "mana" in HP) and is refused if it would leave less than this. */
    public static final float BLOOD_HEALTH_LEFT = 1;
    /** Health spent counts this many times over as mana for MAGIC XP. */
    public static final float BLOOD_XP = 3;

    /** What a player channels, seen by everyone near (client.SpellVisuals): 0 nothing, 1 a channel with no target, n >= 2 entity id n - 2. */
    public static final Supplier<AttachmentType<Integer>> CHANNEL = Mechanical.ATTACHMENTS.register("spell_channel", () -> AttachmentType
            .builder(() -> 0)
            .sync((holder, to) -> true, ByteBufCodecs.VAR_INT)
            .build());

    private static final Map<Element, Spell> BASE = new EnumMap<>(Element.class);
    /** MAGIC XP not yet paid out (fractions of a point from channel ticks), per player. */
    private static final Map<UUID, Float> XP_LEFT = new HashMap<>();

    /** Every spell sound (mechanical:spell.<name>), pointing at vanilla sounds in sounds.json until the ElevenLabs files come. */
    private static final Map<String, SoundEvent> SOUNDS = new LinkedHashMap<>();

    static {
        for (String name : List.of("fizzle", "mana_empty", "interrupt", "awaken", "fireball.cast", "fireball.impact", "ice_shard.cast", "ice_shard.impact", "arcane_beam.start",
                "arcane_beam.loop", "life_drain.start", "life_drain.loop", "stone_spike.cast", "stone_spike.impact", "gust.cast", "chain_spark.cast",
                "chain_spark.impact", "thorn_lash.cast", "thorn_lash.impact", "shade_bolt.cast", "shade_bolt.impact", "water_jet.start", "water_jet.loop", "sunbeam.start", "sunbeam.loop",
                "blood_lance.cast", "blood_lance.impact", "soul_wisp.cast", "soul_wisp.impact", "daze.cast", "daze.impact", "unmaking_beam.start",
                "unmaking_beam.loop", "starfall.cast", "starfall.impact", "moonbeam.start", "moonbeam.loop", "dawnlight.start", "dawnlight.loop",
                "ember_stream.start", "ember_stream.loop", "rune.inscribe", "rune.scrape", "flame_burst.cast", "frost_nova.cast", "dawnflare.cast",
                "dawnflare.impact", "dawnflare.end", "warding.cast", "warding.absorb", "warding.end", "thunderclap.cast", "updraft.cast", "updraft.loop",
                "quake.cast", "quake.loop", "bramble_field.cast", "bramble_field.loop", "veil.cast", "withering_ground.cast", "withering_ground.loop",
                "blood_rite.cast", "mind_snare.cast", "mind_snare.loop", "brood_call.cast", "brood_call.bite", "brood_call.end"))
            SOUNDS.put(name, SoundEvent.createVariableRangeEvent(Identifier.fromNamespaceAndPath(MODID, "spell." + name)));
        BaseSpells.init();
    }

    public static void init() {}

    /** Makes {@code spell} the base spell of its element (one per element; a later one replaces it). */
    public static Spell register(Spell spell) {
        BASE.put(spell.element(), spell);
        return spell;
    }

    public static @Nullable Spell base(Element element) {
        return BASE.get(element);
    }

    /** The base spell of a staff's element, or null (not a staff, or no spell for that element yet). */
    public static @Nullable Spell base(ItemStack staff) {
        StaffStats.Parts parts = staff.get(Staffs.STAFF_PARTS.get());
        return parts == null ? null : base(StaffStats.element(parts));
    }

    /** A spell sound by name ("fireball.cast"). */
    public static SoundEvent sound(String name) {
        SoundEvent s = SOUNDS.get(name);
        if (s == null) throw new IllegalArgumentException("no spell sound " + name);
        return s;
    }

    @SubscribeEvent
    static void registerSounds(RegisterEvent event) {
        SOUNDS.values().forEach(s -> event.register(Registries.SOUND_EVENT, s.location(), () -> s));
    }

    /** Damage multiplier of a staff for a spell of {@code element}: (1 + power / 10) x (1 + affinity / 100). */
    public static float multiplier(StaffStats.Stats stats, Element element) {
        return (float) ((1 + stats.power() / 10) * (1 + stats.affinities().getOrDefault(element, 0.0) / 100));
    }

    /** The caster's own share of every spell's strength: the Spell Power perk. */
    public static float spellPower(Player caster) {
        return (float) (1 + SkillPerks.MAGIC_POWER.value(caster));
    }

    /** A CAST spell's cooldown with this staff: base x (1 - cooldown %), at least one tick. */
    public static int cooldownTicks(Spell spell, StaffStats.Stats stats) {
        return Math.max(1, Math.round(spell.cooldown() * (float) (1 - Math.min(StaffStats.MAX_COOLDOWN, stats.cooldown()) / 100)));
    }

    public static DamageSource source(Level level, @Nullable Entity direct, Entity caster) {
        return source(level, direct, caster, DAMAGE);
    }

    public static DamageSource source(Level level, @Nullable Entity direct, Entity caster, ResourceKey<DamageType> type) {
        return new DamageSource(level.registryAccess().lookupOrThrow(Registries.DAMAGE_TYPE).getOrThrow(type), direct == null ? caster : direct, caster);
    }

    /** Damage from a spell (any of the spell damage types). */
    public static boolean isSpell(DamageSource source) {
        return source.is(DAMAGE) || source.is(SOUL_DAMAGE);
    }

    /** Blood spells are paid in health, not mana (their {@link Spell#mana} is the HP). */
    public static boolean costsHealth(Spell spell) {
        return spell.element() == Element.BLOOD;
    }

    /** What a cast counts as for MAGIC XP: its mana, or the health a Blood spell costs x {@link #BLOOD_XP}. */
    public static float xpMana(Spell spell) {
        return costsHealth(spell) ? spell.mana() * BLOOD_XP : spell.mana();
    }

    /** Where a spell leaves the caster: a little ahead of the eyes, to the staff side. */
    public static Vec3 tip(Player player, float partial) {
        Vec3 look = player.getViewVector(partial);
        float yaw = player.getViewYRot(partial) * Mth.DEG_TO_RAD;
        Vec3 right = new Vec3(-Mth.cos(yaw), 0, -Mth.sin(yaw));
        return player.getEyePosition(partial).add(look.scale(0.5)).add(right.scale(0.22)).add(0, -0.12, 0);
    }

    /** What the caster looks at within {@code range}: the first block, or a living thing it may strike (PvP respected). */
    public static HitResult ray(Player caster, double range) {
        return ProjectileUtil.getHitResultOnViewVector(caster, e -> e instanceof LivingEntity l && l.isAlive() && !e.isSpectator()
                && !(e instanceof Player other && !caster.canHarmPlayer(other)), range);
    }

    /** The living thing a ray struck, or null. */
    public static @Nullable LivingEntity struck(HitResult hit) {
        return hit instanceof EntityHitResult e && e.getEntity() instanceof LivingEntity l ? l : null;
    }

    static StaffStats.Stats stats(Player player, ItemStack staff) {
        return StaffStats.of(staff.get(Staffs.STAFF_PARTS.get()), Skills.level(player, Skill.MAGIC));
    }

    /** May an area spell touch {@code e}? Never the caster or the caster's tamed animals and mount, nor a player PvP protects. */
    public static boolean mayHarm(ServerPlayer caster, LivingEntity e) {
        return e != caster && e.isAlive() && !e.isSpectator() && BaseSpells.canStrike(caster, e) && !e.isPassengerOfSameVehicle(caster)
                && !(e instanceof net.minecraft.world.entity.OwnableEntity pet && pet.getOwner() == caster);
    }

    /**
     * A nova: {@code hit} on everyone within {@code radius} of the caster that the caster can see; true if it reached any. Its
     * ring is sent as a SpellFx named as the spell (the caster's feet, then the radius as x).
     */
    public static boolean nova(Spell.Cast c, float radius, java.util.function.Predicate<LivingEntity> hit) {
        ServerPlayer caster = c.caster();
        boolean struck = false;
        for (LivingEntity e : c.level().getEntitiesOfClass(LivingEntity.class, caster.getBoundingBox().inflate(radius), e -> mayHarm(caster, e)))
            if (Math.hypot(e.getX() - caster.getX(), e.getZ() - caster.getZ()) <= radius + e.getBbWidth() / 2 && caster.hasLineOfSight(e)) struck |= hit.test(e);
        SpellFx.send(c.level(), c.spell().id(), caster.position(), new Vec3(radius, 0, 0));
        return struck;
    }

    // ---- the staff's use (Staffs.StaffItem) ----

    public static InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack staff = player.getItemInHand(hand);
        if (!staff.has(Staffs.STAFF_PARTS.get())) return InteractionResult.PASS;
        if (player.isSecondaryUseActive()) return Runes.use(level, player, hand, staff);
        Spell spell = base(staff);
        if (spell == null || (spell.type() != Spell.Type.CAST && spell.type() != Spell.Type.CHANNEL)) {
            if (!level.isClientSide()) player.sendOverlayMessage(Component.translatable("message.mechanical.spell.none"));
            return InteractionResult.FAIL;
        }
        if (player.getCooldowns().isOnCooldown(staff)) return InteractionResult.PASS;
        if (spell == BaseSpells.STARFALL && player instanceof ServerPlayer sp && !BaseSpells.starfallSky(sp)) { // no sky for a star to fall from
            fizzle(sp, staff);
            return InteractionResult.FAIL;
        }
        boolean channel = spell.type() == Spell.Type.CHANNEL, blood = costsHealth(spell);
        if (blood ? player.getHealth() < spell.mana() + BLOOD_HEALTH_LEFT : Mana.get(player) < (channel ? spell.mana() * CHANNEL_START : spell.mana())) {
            if (player instanceof ServerPlayer sp) fizzle(sp, staff);
            return InteractionResult.FAIL;
        }
        if (channel) {
            player.startUsingItem(hand);
            if (player instanceof ServerPlayer sp) {
                sp.setData(CHANNEL, 1);
                play(sp, sound(spell.id() + ".start"), 0.9F, 1);
                award(sp, "bronze_age/first_spell");
            }
            return InteractionResult.CONSUME;
        }
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        if (blood) sp.setHealth(sp.getHealth() - spell.mana()); // paid straight from health: no hurt, no armour, nothing to block it
        else if (!Mana.trySpend(sp, spell.mana())) {
            fizzle(sp, staff);
            return InteractionResult.FAIL;
        }
        StaffStats.Stats stats = stats(sp, staff);
        if (spell.effect().run(new Spell.Cast(server, sp, staff, spell, multiplier(stats, spell.element()) * spellPower(sp), 0))) reward(sp, xpMana(spell));
        sp.getCooldowns().addCooldown(staff, cooldownTicks(spell, stats));
        award(sp, "bronze_age/first_spell");
        staff.hurtAndBreak(1, sp, hand);
        return InteractionResult.SUCCESS;
    }

    /** One tick of a held channel. */
    public static void useTick(Level level, LivingEntity entity, ItemStack staff, int remaining) {
        if (!(entity instanceof Player player)) return;
        Spell spell = base(staff);
        if (spell == null || spell.type() != Spell.Type.CHANNEL) return;
        float perTick = spell.mana() / 20;
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer sp)) {
            // the client lets go when its synced mana is gone or the server ended the channel (an interrupting hit)
            if (Mana.get(player) < perTick || (player.getTicksUsingItem() > 5 && player.getData(CHANNEL) == 0)) player.stopUsingItem();
            return;
        }
        int tick = player.getTicksUsingItem();
        if (!Mana.trySpend(sp, perTick)) {
            stop(sp, 0);
            fizzle(sp, staff, "mana_empty");
            return;
        }
        StaffStats.Stats stats = stats(sp, staff);
        if (spell.effect().run(new Spell.Cast(server, sp, staff, spell, multiplier(stats, spell.element()) * spellPower(sp), tick))) reward(sp, perTick);
        if (tick % 20 == 19) {
            staff.hurtAndBreak(1, sp, sp.getUsedItemHand());
            if (staff.isEmpty()) {
                stop(sp, 0);
                return;
            }
        }
        if (tick == 100) award(sp, "bronze_age/channeler");
    }

    /** Right-click let go. */
    public static void release(LivingEntity entity) {
        if (entity instanceof ServerPlayer sp) sp.setData(CHANNEL, 0);
    }

    /** Ends a channel from the server; a cooldown of {@code cooldown} ticks keeps it from starting again at once. */
    public static void stop(ServerPlayer player, int cooldown) {
        ItemStack staff = player.getUseItem();
        if (cooldown > 0 && !staff.isEmpty()) player.getCooldowns().addCooldown(staff, cooldown);
        player.stopUsingItem();
        player.setData(CHANNEL, 0);
    }

    /** Not enough mana: a dry crackle and a puff at the staff's head, and a short pause so holding the button doesn't spam it. */
    static void fizzle(ServerPlayer player, ItemStack staff) {
        fizzle(player, staff, "fizzle");
    }

    /** {@link #fizzle(ServerPlayer, ItemStack)} with the sound of why: not enough mana, mana run dry mid-channel, a broken channel. */
    static void fizzle(ServerPlayer player, ItemStack staff, String sound) {
        Vec3 at = tip(player, 1);
        player.level().sendParticles(ParticleTypes.SMOKE, at.x, at.y, at.z, 6, 0.06, 0.06, 0.06, 0.01);
        player.level().sendParticles(SpellParticles.spark(0xB8A8D0), at.x, at.y, at.z, 4, 0.08, 0.08, 0.08, 0.02);
        play(player, sound(sound), 0.6F, 1);
        if (!staff.isEmpty()) player.getCooldowns().addCooldown(staff, FIZZLE_COOLDOWN);
    }

    public static void play(Entity at, SoundEvent sound, float volume, float pitch) {
        at.level().playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
    }

    /** A lasting spell of kind {@code id} ended: its sound ("<id>.end"), if it has one. */
    static void playEnd(Entity at, String id) {
        SoundEvent end = SOUNDS.get(id + ".end");
        if (end != null) play(at, end, 0.8F, 1);
    }

    /** Once a second while a lasting spell of kind {@code id} stands: its one-second loop ("<id>.loop"), if it has one. */
    static void playLoop(Entity at, String id) {
        SoundEvent loop = SOUNDS.get(id + ".loop");
        if (loop != null) play(at, loop, 0.7F, 1);
    }

    static void award(ServerPlayer player, String path) {
        if (!(player instanceof FakePlayer)) Skills.award(player, path);
    }

    // ---- MAGIC XP ----

    /** The spell reached something alive: MAGIC XP for {@code mana} spent (mana / 5, fractions carried over). */
    public static void reward(ServerPlayer player, float mana) {
        float xp = XP_LEFT.getOrDefault(player.getUUID(), 0F) + mana / 5;
        int whole = (int) xp;
        XP_LEFT.put(player.getUUID(), xp - whole);
        Skills.addXp(player, Skill.MAGIC, whole);
    }

    /** XP for a spell kill: max health / 2, twice that for a magical creature. */
    public static int killXp(LivingEntity victim) {
        return Math.max(1, Math.round(victim.getMaxHealth() / 2 * (victim.getType().builtInRegistryHolder().is(MAGICAL_CREATURES) ? 2 : 1)));
    }

    // a spell kill pays MAGIC only: SkillHooks leaves spells out of Monster Hunting and Melee
    @SubscribeEvent
    static void onDeath(LivingDeathEvent event) {
        if (isSpell(event.getSource()) && event.getSource().getEntity() instanceof ServerPlayer p && !(event.getEntity() instanceof Player))
            Skills.addXp(p, Skill.MAGIC, killXp(event.getEntity()));
    }

    @SubscribeEvent
    static void onHurt(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getData(CHANNEL) != 0 && event.getInflictedDamage() >= INTERRUPT_DAMAGE) {
            stop(p, INTERRUPT_COOLDOWN);
            fizzle(p, ItemStack.EMPTY, "interrupt");
        }
    }

    /**
     * Dazed (Daze and Mind Snare leave a mob with Nausea, which mobs get from nothing else): it cannot pick a target until it
     * wears off. A blinded mob (Veil, Shade Bolt) finds only what is right beside it.
     */
    @SubscribeEvent
    static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity target = event.getNewAboutToBeSetTarget();
        if (target != null && event.getEntity() instanceof Mob mob && (mob.hasEffect(MobEffects.NAUSEA) || mob.hasEffect(MobEffects.BLINDNESS) && mob.distanceToSqr(target) > BLIND_SIGHT * BLIND_SIGHT))
            event.setCanceled(true);
    }

    /** A channel ended some other way (the staff put away, death): clear the mark. */
    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && p.getData(CHANNEL) != 0 && !p.isUsingItem()) p.setData(CHANNEL, 0);
    }

    private Spells() {}
}
