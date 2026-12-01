package com.mechanical.rift;

import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Map;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.ProjectileUtil;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.ToolMaterial;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.minecraft.world.level.Level;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.MobEffectEvent;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The items found only in the Rift (TODO #19; ids, rarity and zones for the loot tables: docs/rift-items.md): magic and
 * weapon materials (common), Umbrite (rare), and the unique weapons, staffs and the Sunless armour (ultra rare). The four
 * Rift gems are registered with the others in {@link com.mechanical.Gemstones}. Data: scripts/gen_rift_items.py.
 */
@EventBusSubscriber(modid = MODID)
public final class RiftItems {
    // ---- common: materials ----
    public static final List<DeferredItem<Item>> MATERIALS = List.of(material("husk_marrow"), material("sunless_ash"),
            material("ichor_clot"), material("wraith_thread"), material("shackle_iron"), material("runed_shard"));

    // ---- rare: the new metal ----
    public static final DeferredItem<Item> UMBRITE_INGOT = ITEMS.registerSimpleItem("umbrite_ingot", p -> p.rarity(Rarity.RARE));
    public static final DeferredItem<Item> UMBRITE_NUGGET = ITEMS.registerSimpleItem("umbrite_nugget", p -> p.rarity(Rarity.RARE));

    // ---- ultra rare: weapons ----
    private static final TagKey<Item> REPAIR = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, "umbrite_repair"));
    public static final ToolMaterial UMBRITE = new ToolMaterial(BlockTags.INCORRECT_FOR_DIAMOND_TOOL, 3200, 9.0F, 4.0F, 18, REPAIR);
    /** Share of the damage dealt that the Thirsting Blade heals. */
    public static final float THIRST = 0.25F;
    public static final DeferredItem<Item> THIRSTING_BLADE = ITEMS.registerSimpleItem("thirsting_blade",
            p -> unique(p.sword(UMBRITE, 3.0F, -2.2F), "thirsting_blade"));
    public static final DeferredItem<Item> GAOLBREAKER = ITEMS.registerSimpleItem("gaolbreaker",
            p -> unique(p.axe(UMBRITE, 6.0F, -3.0F), "gaolbreaker"));
    public static final DeferredItem<Item> EYEPIERCER = ITEMS.registerSimpleItem("eyepiercer",
            p -> unique(p.spear(UMBRITE, 1.0F, 1.1F, 0.5F, 2.2F, 10.0F, 6.5F, 5.1F, 10.5F, 4.6F), "eyepiercer"));

    // ---- ultra rare: staffs ----
    /** What a staff does to the creature its wielder looks at. */
    public enum Spell {
        CINDER(16, 5.0F, 60, 250, 0xFF7A18, SoundEvents.FIRECHARGE_USE),
        CHAIN(20, 2.0F, 100, 250, 0x7ADCD4, SoundEvents.TRIDENT_RETURN),
        SUNLESS(32, 12.0F, 160, 150, 0xF8C024, SoundEvents.EVOKER_CAST_SPELL);

        final double range;
        final float damage;
        final int cooldown, uses, colour;
        final SoundEvent sound;

        Spell(double range, float damage, int cooldown, int uses, int colour, SoundEvent sound) {
            this.range = range;
            this.damage = damage;
            this.cooldown = cooldown;
            this.uses = uses;
            this.colour = colour;
            this.sound = sound;
        }
    }

    public static final DeferredItem<Staff> CINDER_STAFF = staff("cinder_staff", Spell.CINDER);
    public static final DeferredItem<Staff> CHAIN_STAFF = staff("chain_staff", Spell.CHAIN);
    public static final DeferredItem<Staff> SUNLESS_STAFF = staff("sunless_staff", Spell.SUNLESS);

    /** Right-click: the spell strikes the creature in sight. Nothing in sight costs nothing. */
    public static class Staff extends Item {
        private final Spell spell;

        public Staff(Properties p, Spell spell) {
            super(p);
            this.spell = spell;
        }

        @Override
        public InteractionResult use(Level level, Player player, InteractionHand hand) {
            ItemStack stack = player.getItemInHand(hand);
            if (player.getCooldowns().isOnCooldown(stack)) return InteractionResult.PASS;
            if (!(level instanceof ServerLevel server)) return InteractionResult.SUCCESS;
            // blocks stop the gaze; other players only where PvP lets this one strike them
            if (!(ProjectileUtil.getHitResultOnViewVector(player,
                    e -> e instanceof LivingEntity l && l.isAlive() && !e.isSpectator()
                            && !(e instanceof Player other && !player.canHarmPlayer(other)), spell.range) instanceof EntityHitResult hit)
                    || !(hit.getEntity() instanceof LivingEntity target)
                    || !target.hurtServer(server, level.damageSources().indirectMagic(player, player), spell.damage))
                return InteractionResult.FAIL;
            switch (spell) {
                case CINDER -> target.igniteForSeconds(6);
                case CHAIN -> {
                    drag(target, player, 1.6);
                    target.addEffect(new MobEffectInstance(MobEffects.SLOWNESS, 60, 2), player);
                }
                case SUNLESS -> {
                    target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 160), player);
                    target.addEffect(new MobEffectInstance(MobEffects.BLINDNESS, 60), player);
                }
            }
            Vec3 from = player.getEyePosition().add(player.getLookAngle()).subtract(0, 0.2, 0), to = target.getBoundingBox().getCenter();
            int steps = (int) (from.distanceTo(to) * 3) + 1;
            for (int i = 0; i <= steps; i++) {
                Vec3 at = from.lerp(to, (double) i / steps);
                server.sendParticles(new DustParticleOptions(spell.colour, 1.1F), at.x, at.y, at.z, 1, 0.03, 0.03, 0.03, 0);
            }
            server.playSound(null, player.blockPosition(), spell.sound, SoundSource.PLAYERS, 1.0F, 0.9F);
            player.getCooldowns().addCooldown(stack, spell.cooldown);
            stack.hurtAndBreak(1, player, hand);
            return InteractionResult.SUCCESS;
        }
    }

    /** Pulls {@code target} toward {@code to}; knockback resistance holds against it. */
    private static void drag(LivingEntity target, LivingEntity to, double strength) {
        Vec3 way = to.position().subtract(target.position());
        double s = Math.min(strength, way.length() * 0.3) * Math.max(0, 1 - target.getAttributeValue(Attributes.KNOCKBACK_RESISTANCE));
        if (s <= 0) return;
        target.setDeltaMovement(way.normalize().scale(s).add(0, 0.25, 0));
        target.syncVelocity = true; // sends the pull to a struck player too
    }

    // ---- ultra rare: the Sunless armour ----
    public static final ArmorMaterial SUNLESS = new ArmorMaterial(40, Map.of(ArmorType.HELMET, 3, ArmorType.CHESTPLATE, 8,
            ArmorType.LEGGINGS, 6, ArmorType.BOOTS, 3, ArmorType.BODY, 11), 18, SoundEvents.ARMOR_EQUIP_NETHERITE, 3.0F, 0.1F, REPAIR,
            ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(MODID, "sunless")));
    public static final DeferredItem<Item> SUNLESS_HOOD = armor("sunless_hood", ArmorType.HELMET);
    public static final DeferredItem<Item> SUNLESS_CUIRASS = armor("sunless_cuirass", ArmorType.CHESTPLATE);
    public static final DeferredItem<Item> SUNLESS_GREAVES = armor("sunless_greaves", ArmorType.LEGGINGS);
    public static final DeferredItem<Item> SUNLESS_SABATONS = armor("sunless_sabatons", ArmorType.BOOTS);

    public static boolean wearsSunlessSet(LivingEntity e) {
        return e.getItemBySlot(EquipmentSlot.HEAD).is(SUNLESS_HOOD.get()) && e.getItemBySlot(EquipmentSlot.CHEST).is(SUNLESS_CUIRASS.get())
                && e.getItemBySlot(EquipmentSlot.LEGS).is(SUNLESS_GREAVES.get()) && e.getItemBySlot(EquipmentSlot.FEET).is(SUNLESS_SABATONS.get());
    }

    @SubscribeEvent
    static void onEffect(MobEffectEvent.Applicable event) {
        var effect = event.getEffectInstance().getEffect();
        if ((effect.is(MobEffects.DARKNESS) || effect.is(MobEffects.BLINDNESS) || effect.is(MobEffects.WITHER))
                && wearsSunlessSet(event.getEntity()))
            event.setResult(MobEffectEvent.Applicable.Result.DO_NOT_APPLY);
    }

    /** The weapons' own powers, on a blow struck by hand (not a staff's magic or a thrown thing). */
    @SubscribeEvent
    static void onHit(LivingDamageEvent.Post event) {
        if (!(event.getSource().getDirectEntity() instanceof Player player) || player == event.getEntity()
                || !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.PLAYER_ATTACK) && !event.getSource().is(net.minecraft.world.damagesource.DamageTypes.SPEAR)
                || event.getHealthDamage() <= 0) return;
        ItemStack weapon = player.getMainHandItem();
        LivingEntity target = event.getEntity();
        if (weapon.is(THIRSTING_BLADE.get())) player.heal(event.getHealthDamage() * THIRST);
        else if (weapon.is(GAOLBREAKER.get())) drag(target, player, 0.8);
        else if (weapon.is(EYEPIERCER.get())) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 160), player);
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160), player);
        }
    }

    // ---- registration ----

    private static DeferredItem<Item> material(String name) {
        return ITEMS.registerSimpleItem(name);
    }

    private static Item.Properties unique(Item.Properties p, String loreKey) {
        return p.rarity(Rarity.EPIC).fireResistant().component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.mechanical." + loreKey + ".lore").withStyle(ChatFormatting.DARK_PURPLE, ChatFormatting.ITALIC))));
    }

    private static DeferredItem<Staff> staff(String name, Spell spell) {
        return ITEMS.registerItem(name, p -> new Staff(p, spell), p -> unique(p.durability(spell.uses).repairable(REPAIR), name));
    }

    private static DeferredItem<Item> armor(String name, ArmorType type) {
        return ITEMS.registerSimpleItem(name, p -> unique(p.humanoidArmor(SUNLESS, type), "sunless"));
    }

    public static void init() {} // loads the class, so the items are registered in time

    private RiftItems() {}
}
