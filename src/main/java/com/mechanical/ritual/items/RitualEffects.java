package com.mechanical.ritual.items;

import static com.mechanical.Mechanical.MODID;
import static com.mechanical.ritual.items.RitualItems.*;

import java.util.List;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mechanical.Blood;
import com.mechanical.Temperature;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.Equipment;
import com.mechanical.wildlife.night.NightFauna;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.EntityTypeTags;
import net.minecraft.tags.FluidTags;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.monster.skeleton.Skeleton;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.Tags;
import net.neoforged.neoforge.event.entity.living.LivingChangeTargetEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.event.entity.player.CriticalHitEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;
import net.neoforged.neoforge.event.tick.EntityTickEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * What the ritual uniques do (docs/ritual-circles-plan.md "Unique items: effects"). Values are Level III; each is multiplied by
 * {@link RitualItems#scale} (x0.6 .. 1.5, cooldowns divided). Weapons act from the main hand, the rest while worn in any
 * accessory slot. Temperature asks {@link #insulation} and {@link #temperature}; client DynamicLights asks {@link #wispLight}.
 */
@EventBusSubscriber(modid = MODID)
public final class RitualEffects {
    static final float RIME_CHANCE = 0.25F, MANTLE_COLD = 0.5F, DODGE = 0.10F, POISONED_BONUS = 0.2F, STILL_GUARD = 0.10F, UNDEAD_BONUS = 0.5F;
    static final int RIME_SLOW = 60, MANTLE_SLOW = 20, BLEED = 60, SCARAB = 800, ROOT_EVERY = 10, ROOT = 20, SAPLING_EVERY = 80,
            HEARTWOOD = 600, POISON = 80, POISON_MAX = 2, STUN = 30, CROWN = 400, CROWN_COOLDOWN = 3600;
    static final double WINTER_RADIUS = 5, HEARTWOOD_RANGE = 8, SHIMMER_RADIUS = 6, SHROUD = 0.5;
    static final float WINTER_CHILL = 2, SAPLING_HEAL = 1, HEARTWOOD_HEAL = 8;
    static final String DATA = MODID + "_ritual", GUARD = MODID + ".crown_guard", GUARD_OWNER = MODID + "_guard_owner", GUARD_UNTIL = MODID + "_guard_until";

    /** The worn unique of this kind (any accessory slot), or EMPTY. */
    static ItemStack wearing(Player player, Item item) {
        for (Accessory slot : Accessory.values()) {
            ItemStack stack = Equipment.get(player, slot);
            if (stack.is(item)) return stack;
        }
        return ItemStack.EMPTY;
    }

    private static CompoundTag data(Player player) {
        CompoundTag tag = player.getPersistentData().getCompoundOrEmpty(DATA);
        player.getPersistentData().put(DATA, tag);
        return tag;
    }

    private static int ticks(double base, ItemStack stack) {
        return (int) Math.round(base * scale(stack));
    }

    private static long cooldown(double base, ItemStack stack) {
        return Math.round(base / scale(stack));
    }

    /** Every n-th hit of the Rootbite Axe roots: 10 at Level III, fewer hits at higher levels. */
    static int rootEvery(ItemStack stack) {
        return Math.max(2, (int) Math.round(ROOT_EVERY / scale(stack)));
    }

    /** Share of the distance at which undead notice the wearer of the Chalk-Pale Shroud. */
    static double shroud(ItemStack stack) {
        return Math.max(0.1, 1 - SHROUD * scale(stack));
    }

    // ---------------------------------------------------------------- temperature hooks

    /** Share of the cold a worn piece keeps out (Temperature#insulation), 0 for anything but the Hoarfrost Mantle. */
    public static float insulation(ItemStack worn) {
        return worn.is(HOARFROST_MANTLE.get()) ? (float) Math.min(1, MANTLE_COLD * scale(worn)) : 0;
    }

    /**
     * Where the body is heading, after the uniques (Temperature#target): the Heart of Winter is colder everywhere but never lets
     * you freeze, the Mirage Cloak keeps the heat off (not the Magma Vents'), the Miner's Oath keeps out the cave's cold.
     */
    public static float temperature(Player player, float t, float air) {
        if (!wearing(player, HEART_OF_WINTER.get()).isEmpty()) t = Math.max(t - WINTER_CHILL, Temperature.FREEZING_BELOW + 1);
        if (!wearing(player, MIRAGE_CLOAK.get()).isEmpty() && air < Temperature.MAGMA_VENT_AIR) t = Math.min(t, Temperature.COOLED_MAX);
        BlockPos pos = player.blockPosition();
        if (!wearing(player, MINERS_OATH.get()).isEmpty() && pos.getY() < Temperature.CAVE_TOP && !player.level().canSeeSky(pos))
            t = Math.max(t, Temperature.COMFORT);
        return t;
    }

    /** Light the Lantern of the Drowned's will-o-wisp gives its wearer (client DynamicLights), else 0. */
    public static int wispLight(Player player) {
        return wearing(player, LANTERN_OF_THE_DROWNED.get()).isEmpty() ? 0 : 12;
    }

    // ---------------------------------------------------------------- hits taken and struck

    @SubscribeEvent
    static void onIncoming(LivingIncomingDamageEvent event) {
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level)) return;
        Entity attacker = event.getSource().getEntity();
        if (target instanceof Player player && attacker != null && attacker != player) {
            ItemStack mirage = wearing(player, MIRAGE_CLOAK.get());
            if (!mirage.isEmpty() && level.getRandom().nextFloat() < DODGE * scale(mirage)) { // a shimmer, and the blow passes through
                event.setCanceled(true);
                level.sendParticles(ParticleTypes.WHITE_ASH, player.getX(), player.getY() + 1, player.getZ(), 16, 0.4, 0.6, 0.4, 0.02);
                level.playSound(null, player.blockPosition(), SoundEvents.SAND_BREAK, SoundSource.PLAYERS, 0.8F, 1.4F);
                return;
            }
            ItemStack signet = wearing(player, SCARAB_SIGNET.get());
            CompoundTag data = data(player);
            if (!signet.isEmpty() && level.getGameTime() >= data.getLongOr("scarab", 0)) { // the shell takes it and cracks
                event.setCanceled(true);
                data.putLong("scarab", level.getGameTime() + cooldown(SCARAB, signet));
                level.sendParticles(ParticleTypes.WAX_OFF, player.getX(), player.getY() + 1, player.getZ(), 12, 0.4, 0.6, 0.4, 0.1);
                level.playSound(null, player.blockPosition(), SoundEvents.SHIELD_BLOCK.value(), SoundSource.PLAYERS, 0.9F, 1.3F);
                return;
            }
            ItemStack heartstone = wearing(player, HEARTSTONE_AMULET.get());
            if (!heartstone.isEmpty() && standsStill(player)) event.setAmount(event.getAmount() * (float) (1 - STILL_GUARD * scale(heartstone)));
            ItemStack mantle = wearing(player, HOARFROST_MANTLE.get());
            if (!mantle.isEmpty() && attacker instanceof LivingEntity hitter)
                hitter.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks(MANTLE_SLOW, mantle), 1), player);
        }
        if (event.getSource().getDirectEntity() instanceof Player player && event.getSource().is(DamageTypes.PLAYER_ATTACK)) {
            ItemStack weapon = player.getMainHandItem();
            if (weapon.is(BARROWBLADE.get()) && target.getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD))
                event.setAmount(event.getAmount() * (float) (1 + UNDEAD_BONUS * scale(weapon)));
            if (weapon.is(BOGBOUND_DAGGER.get()) && target.hasEffect(MobEffects.POISON))
                event.setAmount(event.getAmount() * (float) (1 + POISONED_BONUS * scale(weapon)));
        }
    }

    static boolean standsStill(Player player) {
        Vec3 moved = player instanceof ServerPlayer sp ? sp.getKnownMovement() : player.getDeltaMovement();
        return moved.horizontalDistanceSqr() < 1.0E-4;
    }

    /** The weapons' own powers, on a blow struck by hand. */
    @SubscribeEvent
    static void onHit(LivingDamageEvent.Post event) {
        if (!(event.getSource().getDirectEntity() instanceof Player player) || player == event.getEntity()
                || !event.getSource().is(DamageTypes.PLAYER_ATTACK) || event.getHealthDamage() <= 0) return;
        LivingEntity target = event.getEntity();
        if (!(target.level() instanceof ServerLevel level)) return;
        ItemStack weapon = player.getMainHandItem();
        if (weapon.is(RIME_EDGE.get()) && level.getRandom().nextFloat() < RIME_CHANCE * scale(weapon)) {
            target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks(RIME_SLOW, weapon), 1), player);
            level.sendParticles(ParticleTypes.SNOWFLAKE, target.getX(), target.getY(0.6), target.getZ(), 10, 0.3, 0.4, 0.3, 0.02);
        } else if (weapon.is(GLASSWIND_BLADE.get()) && Blood.bleeds(target)) {
            target.addEffect(new MobEffectInstance(NightFauna.BLEEDING, ticks(BLEED, weapon)), player);
        } else if (weapon.is(ROOTBITE_AXE.get())) {
            CompoundTag data = data(player);
            int hits = data.getIntOr("rootbite", 0) + 1;
            if (hits >= rootEvery(weapon)) { // roots burst up round its feet
                hits = 0;
                target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks(ROOT, weapon), 9), player);
                level.sendParticles(ParticleTypes.COMPOSTER, target.getX(), target.getY() + 0.2, target.getZ(), 14, 0.4, 0.1, 0.4, 0.05);
            }
            data.putInt("rootbite", hits);
        } else if (weapon.is(BOGBOUND_DAGGER.get())) {
            MobEffectInstance poison = target.getEffect(MobEffects.POISON);
            int amp = poison == null ? 0 : Math.min(POISON_MAX, poison.getAmplifier() + 1);
            target.addEffect(new MobEffectInstance(MobEffects.POISON, ticks(POISON, weapon), amp), player);
        }
    }

    /** The Colossus Maul: a critical hit stuns (slow and weak) and throws the target back. */
    @SubscribeEvent
    static void onCrit(CriticalHitEvent event) {
        Player player = event.getEntity();
        ItemStack weapon = player.getMainHandItem();
        if (!event.isCriticalHit() || !weapon.is(COLOSSUS_MAUL.get()) || !(event.getTarget() instanceof LivingEntity target)
                || !(player.level() instanceof ServerLevel level)) return;
        target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, ticks(STUN, weapon), 3), player);
        target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, ticks(STUN, weapon), 1), player);
        target.knockback(1.2 * scale(weapon), player.getX() - target.getX(), player.getZ() - target.getZ(), player.damageSources().playerAttack(player), 0);
        level.sendParticles(ParticleTypes.CRIT, target.getX(), target.getY(0.8), target.getZ(), 12, 0.3, 0.3, 0.3, 0.2);
        level.playSound(null, target.blockPosition(), SoundEvents.MACE_SMASH_GROUND, SoundSource.PLAYERS, 0.8F, 0.9F);
    }

    @SubscribeEvent
    static void onEffect(MobEffectEvent.Applicable event) {
        if (event.getEffectInstance().getEffect().is(MobEffects.POISON) && event.getEntity() instanceof Player player
                && !wearing(player, MIRE_CLOAK.get()).isEmpty())
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    /** The Chalk-Pale Shroud: undead notice you from a shorter way off. */
    @SubscribeEvent
    static void onVisibility(LivingEvent.LivingVisibilityEvent event) {
        if (event.getEntity() instanceof Player player && event.getLookingEntity() != null && event.getLookingEntity().getType().builtInRegistryHolder().is(EntityTypeTags.UNDEAD)) {
            ItemStack shroud = wearing(player, CHALK_PALE_SHROUD.get());
            if (!shroud.isEmpty()) event.modifyVisibility(shroud(shroud));
        }
    }

    // ---------------------------------------------------------------- worn, each tick

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || !(player.level() instanceof ServerLevel level) || player.isSpectator()) return;
        int age = player.tickCount;
        if (age % 10 != 0) return;
        ItemStack winter = wearing(player, HEART_OF_WINTER.get());
        if (!winter.isEmpty()) {
            player.setTicksFrozen(0);
            double r = WINTER_RADIUS * scale(winter);
            for (LivingEntity foe : level.getEntitiesOfClass(LivingEntity.class, player.getBoundingBox().inflate(r), e -> e instanceof Enemy && e.isAlive()))
                foe.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 30, 0, true, false));
            if (age % 40 == 0) level.sendParticles(ParticleTypes.SNOWFLAKE, player.getX(), player.getY() + 1, player.getZ(), 4, r / 3, 0.5, r / 3, 0.01);
        }
        ItemStack mire = wearing(player, MIRE_CLOAK.get());
        if (!mire.isEmpty()) {
            player.removeEffect(MobEffects.POISON);
            if (player.isInWater()) player.addEffect(new MobEffectInstance(MobEffects.DOLPHINS_GRACE, 30, 0, true, false));
            // shortcut: mud does not slow anyone in this mod yet, so the cloak only answers water; add mud here if a slowing mud block comes
        }
        ItemStack lantern = wearing(player, LANTERN_OF_THE_DROWNED.get());
        if (!lantern.isEmpty()) {
            if (player.isEyeInFluid(FluidTags.WATER)) player.addEffect(new MobEffectInstance(MobEffects.NIGHT_VISION, 300, 0, true, false));
            Vec3 wisp = player.position().add(player.getLookAngle().yRot(0.9F).scale(0.8)).add(0, 1.9 + Math.sin(age / 12.0) * 0.15, 0);
            level.sendParticles(ParticleTypes.SOUL_FIRE_FLAME, wisp.x, wisp.y, wisp.z, 1, 0.04, 0.04, 0.04, 0.0);
            if (age % 30 == 0) level.sendParticles(ParticleTypes.GLOW, wisp.x, wisp.y, wisp.z, 1, 0.1, 0.1, 0.1, 0.0);
        }
        ItemStack oath = wearing(player, MINERS_OATH.get());
        if (!oath.isEmpty() && age % 40 == 0) shimmer(player, level, (int) Math.round(SHIMMER_RADIUS * scale(oath)));
        ItemStack sapling = wearing(player, SAPLING_CLOAK.get());
        if (!sapling.isEmpty() && age % SAPLING_EVERY == 0 && player.getHealth() < player.getMaxHealth()
                && (level.getBlockState(player.getOnPos()).is(BlockTags.DIRT) || level.getBiome(player.blockPosition()).is(BiomeTags.IS_FOREST))) {
            player.heal(SAPLING_HEAL * (float) scale(sapling));
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, player.getX(), player.getY() + 0.3, player.getZ(), 3, 0.3, 0.1, 0.3, 0);
        }
        ItemStack heartwood = wearing(player, HEARTWOOD_CHARM.get());
        if (!heartwood.isEmpty()) heartwood(player, level, heartwood);
        tryCrown(player, level);
    }

    /** Ores within reach glint for the wearer alone. */
    private static void shimmer(ServerPlayer player, ServerLevel level, int r) {
        int shown = 0;
        for (BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-r, -r, -r), player.blockPosition().offset(r, r, r))) {
            if (!level.getBlockState(pos).is(Tags.Blocks.ORES)) continue;
            level.sendParticles(player, ParticleTypes.WAX_ON, true, false, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 3, 0.35, 0.35, 0.35, 0);
            if (++shown >= 16) return;
        }
    }

    /** The Heartwood Charm: when it is ready and anyone near is hurt, it heals you and every player within reach. */
    private static void heartwood(ServerPlayer player, ServerLevel level, ItemStack charm) {
        CompoundTag data = data(player);
        if (level.getGameTime() < data.getLongOr("heartwood", 0)) return;
        List<Player> near = level.getEntitiesOfClass(Player.class, player.getBoundingBox().inflate(HEARTWOOD_RANGE), p -> p.isAlive() && !p.isSpectator());
        if (near.stream().noneMatch(p -> p.getHealth() < p.getMaxHealth())) return;
        for (Player p : near) {
            p.heal(HEARTWOOD_HEAL * (float) scale(charm));
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, p.getX(), p.getY() + 1, p.getZ(), 8, 0.4, 0.6, 0.4, 0);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.AZALEA_LEAVES_PLACE, SoundSource.PLAYERS, 1.0F, 0.8F);
        data.putLong("heartwood", level.getGameTime() + cooldown(HEARTWOOD, charm));
    }

    // ---------------------------------------------------------------- Crown of the Mound

    /**
     * Below half health with the Crown of the Mound worn and its cooldown over: two skeleton guards rise beside you and fight
     * for {@link #CROWN} ticks (scaled). True when they rose.
     */
    public static boolean tryCrown(Player player, ServerLevel level) {
        ItemStack crown = wearing(player, CROWN_OF_THE_MOUND.get());
        if (crown.isEmpty() || player.getHealth() >= player.getMaxHealth() / 2 || !player.isAlive()) return false;
        CompoundTag data = data(player);
        if (level.getGameTime() < data.getLongOr("crown", 0)) return false;
        data.putLong("crown", level.getGameTime() + cooldown(CROWN_COOLDOWN, crown));
        for (int side : new int[] {-1, 1}) {
            Skeleton guard = EntityTypes.SKELETON.create(level, EntitySpawnReason.MOB_SUMMONED);
            if (guard == null) continue;
            Vec3 at = player.position().add(player.getLookAngle().yRot((float) Math.PI / 2).multiply(1, 0, 1).normalize().scale(1.5 * side));
            guard.snapTo(at.x, player.getY(), at.z, player.getYRot(), 0);
            guard.addTag(GUARD);
            guard.getPersistentData().putString(GUARD_OWNER, player.getUUID().toString());
            guard.getPersistentData().putLong(GUARD_UNTIL, level.getGameTime() + ticks(CROWN, crown));
            level.addFreshEntity(guard); // Undead arms it on joining; the guard's own kit comes after
            guard.targetSelector.removeAllGoals(g -> true);
            guard.setItemSlot(EquipmentSlot.MAINHAND, new ItemStack(Items.IRON_SWORD));
            guard.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.CHAINMAIL_HELMET)); // keeps the sun off
            guard.setCustomName(Component.translatable("entity.mechanical.crown_guard").withStyle(ChatFormatting.GRAY));
            for (EquipmentSlot slot : EquipmentSlot.values()) guard.setDropChance(slot, 0);
            level.sendParticles(ParticleTypes.SOUL, at.x, player.getY() + 0.5, at.z, 12, 0.3, 0.6, 0.3, 0.02);
        }
        level.playSound(null, player.blockPosition(), SoundEvents.SKELETON_AMBIENT, SoundSource.PLAYERS, 1.0F, 0.6F);
        return true;
    }

    public static boolean isGuard(@Nullable Entity entity) {
        return entity != null && entity.entityTags().contains(GUARD);
    }

    private static @Nullable Player owner(Entity guard, ServerLevel level) {
        String id = guard.getPersistentData().getStringOr(GUARD_OWNER, "");
        return id.isEmpty() ? null : level.getPlayerByUUID(UUID.fromString(id));
    }

    /** A guard serves its time, then crumbles; meanwhile it goes for what threatens its owner. */
    @SubscribeEvent
    static void onGuardTick(EntityTickEvent.Post event) {
        if (!(event.getEntity() instanceof Skeleton guard) || !(guard.level() instanceof ServerLevel level) || guard.tickCount % 10 != 0 || !isGuard(guard)) return;
        Player owner = owner(guard, level);
        if (owner == null || level.getGameTime() >= guard.getPersistentData().getLongOr(GUARD_UNTIL, 0)) {
            level.sendParticles(ParticleTypes.ASH, guard.getX(), guard.getY() + 1, guard.getZ(), 20, 0.3, 0.6, 0.3, 0.02);
            guard.discard();
            return;
        }
        if (guard.getTarget() == null || !guard.getTarget().isAlive()) {
            level.getEntitiesOfClass(Mob.class, owner.getBoundingBox().inflate(12), m -> m instanceof Enemy && m.isAlive() && !isGuard(m)).stream()
                    .min(java.util.Comparator.comparingDouble(m -> m.distanceToSqr(owner))).ifPresent(guard::setTarget);
        }
        if (guard.distanceToSqr(owner) > 24 * 24) guard.teleportTo(owner.getX(), owner.getY(), owner.getZ());
    }

    /** Guards never turn on players, and nothing makes them fight each other. */
    @SubscribeEvent
    static void onTarget(LivingChangeTargetEvent event) {
        LivingEntity next = event.getNewAboutToBeSetTarget();
        if (isGuard(event.getEntity()) && (next instanceof Player || isGuard(next))) event.setCanceled(true);
    }

    // ---------------------------------------------------------------- tooltip

    @SubscribeEvent
    static void onTooltip(ItemTooltipEvent event) {
        ItemStack stack = event.getItemStack();
        if (!isUnique(stack)) return;
        String id = net.minecraft.core.registries.BuiltInRegistries.ITEM.getKey(stack.getItem()).getPath();
        List<Component> lines = event.getToolTip();
        int at = Math.min(1, lines.size());
        lines.add(at++, Component.translatable("tooltip.mechanical.ritual_level", roman(level(stack))).withStyle(ChatFormatting.GOLD));
        for (String l : wrap(Component.translatable("item.mechanical." + id + ".effect", args(id, stack)).getString()))
            lines.add(at++, Component.literal(l).withStyle(ChatFormatting.GRAY));
        if (stack.is(HEART_OF_WINTER.get()) || stack.is(COLOSSUS_MAUL.get()))
            for (String l : wrap(Component.translatable("item.mechanical." + id + ".drawback").getString()))
                lines.add(at++, Component.literal(l).withStyle(ChatFormatting.RED));
    }

    /** Text cut at word breaks into lines of at most ~40 characters, so a tooltip stays narrow enough to fit at GUI scale 3. */
    static List<String> wrap(String text) {
        List<String> out = new java.util.ArrayList<>();
        StringBuilder line = new StringBuilder();
        for (String word : text.split(" ")) {
            if (!line.isEmpty() && line.length() + 1 + word.length() > 40) {
                out.add(line.toString());
                line.setLength(0);
            }
            if (!line.isEmpty()) line.append(' ');
            line.append(word);
        }
        if (!line.isEmpty()) out.add(line.toString());
        return out;
    }

    /** The scaled numbers in a unique's effect line, in the order its lang string takes them. */
    static Object[] args(String id, ItemStack stack) {
        double m = scale(stack);
        return switch (id) {
            case "rime_edge" -> new Object[] {pct(RIME_CHANCE * m), sec(RIME_SLOW * m)};
            case "hoarfrost_mantle" -> new Object[] {pct(insulation(stack)), sec(MANTLE_SLOW * m)};
            case "heart_of_winter" -> new Object[] {num(WINTER_RADIUS * m)};
            case "glasswind_blade" -> new Object[] {sec(BLEED * m)};
            case "mirage_cloak" -> new Object[] {pct(DODGE * m)};
            case "scarab_signet" -> new Object[] {sec(SCARAB / m)};
            case "rootbite_axe" -> new Object[] {rootEvery(stack), sec(ROOT * m)};
            case "sapling_cloak" -> new Object[] {num(SAPLING_HEAL * m / 2), sec(SAPLING_EVERY)};
            case "heartwood_charm" -> new Object[] {num(HEARTWOOD_HEAL * m / 2), num(HEARTWOOD_RANGE), sec(HEARTWOOD / m)};
            case "bogbound_dagger" -> new Object[] {sec(POISON * m), pct(POISONED_BONUS * m)};
            case "lantern_of_the_drowned" -> new Object[] {num(1 + m)};
            case "colossus_maul" -> new Object[] {sec(STUN * m)};
            case "miners_oath" -> new Object[] {num(Math.round(SHIMMER_RADIUS * m))};
            case "heartstone_amulet" -> new Object[] {pct(STILL_GUARD * m)};
            case "barrowblade" -> new Object[] {pct(UNDEAD_BONUS * m)};
            case "chalk_pale_shroud" -> new Object[] {pct(shroud(stack))};
            case "crown_of_the_mound" -> new Object[] {sec(CROWN * m), sec(CROWN_COOLDOWN / m)};
            default -> new Object[0];
        };
    }

    private static String num(double v) {
        return Math.abs(v - Math.rint(v)) < 0.05 ? String.valueOf((int) Math.rint(v)) : String.format(java.util.Locale.ROOT, "%.1f", v);
    }

    private static String pct(double share) {
        return Math.round(share * 100) + "%";
    }

    private static String sec(double ticks) {
        return num(ticks / 20);
    }

    private RitualEffects() {}
}
