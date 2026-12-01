package com.mechanical.rift;

import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Map;
import java.util.stream.Stream;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.core.particles.ParticleTypes;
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

    /** Common too: finds with no use yet, kept for later recipes, quests and trades. */
    public static final List<DeferredItem<Item>> CURIOS = Stream.of("wretch_fang", "ashen_hide", "hollow_skull", "gallows_feather",
            "weeping_eye", "ichor_vial", "bottled_whisper", "mourning_wax", "torn_litany", "tattered_banner", "gaol_key", "sunless_coin",
            "acolyte_mask", "cracked_bell").map(RiftItems::material).toList();

    // ---- rare: the new metal ----
    public static final DeferredItem<Item> UMBRITE_INGOT = ITEMS.registerSimpleItem("umbrite_ingot",
            p -> lore(p.rarity(Rarity.RARE), "umbrite_ingot", ChatFormatting.DARK_GRAY));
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
        CINDER(16, 5.0F, 60, 250),
        CHAIN(20, 2.0F, 100, 250),
        SUNLESS(32, 12.0F, 160, 150);

        final double range;
        final float damage;
        final int cooldown, uses;

        Spell(double range, float damage, int cooldown, int uses) {
            this.range = range;
            this.damage = damage;
            this.cooldown = cooldown;
            this.uses = uses;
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
            effects(server, spell, player, target);
            player.getCooldowns().addCooldown(stack, spell.cooldown);
            stack.hurtAndBreak(1, player, hand);
            return InteractionResult.SUCCESS;
        }
    }

    // ---- how the magic looks and sounds ----

    /** Each spell's own beam from the staff to the struck creature, what bursts there, and its voice at both ends. */
    private static void effects(ServerLevel level, Spell spell, Player caster, LivingEntity target) {
        Vec3 from = caster.getEyePosition().add(caster.getLookAngle()).subtract(0, 0.2, 0), to = target.getBoundingBox().getCenter();
        Vec3 along = to.subtract(from).normalize();
        Vec3 side = along.cross(new Vec3(0, 1, 0));
        side = side.lengthSqr() < 1.0E-4 ? new Vec3(1, 0, 0) : side.normalize();
        Vec3 up = side.cross(along);
        int steps = (int) (from.distanceTo(to) * 5) + 1;
        for (int i = 0; i <= steps; i++) {
            Vec3 at = from.lerp(to, (double) i / steps);
            switch (spell) {
                case CINDER -> { // a ragged tongue of fire, smoke curling off it
                    dot(level, ParticleTypes.FLAME, at, 2, 0.06, 0.005);
                    if (i % 4 == 0) dot(level, ParticleTypes.SMOKE, at.add(0, 0.12, 0), 1, 0.05, 0.01);
                }
                case CHAIN -> { // links: pale iron, each turned a quarter from the last, a soul wisp now and then
                    Vec3 across = (i / 3) % 2 == 0 ? side : up;
                    double bow = Math.sin((i % 3) * Math.PI / 2) * 0.12;
                    dot(level, new DustParticleOptions(0x928A96, 0.7F), at.add(across.scale(bow)), 1, 0, 0);
                    dot(level, new DustParticleOptions(0x57505C, 0.7F), at.subtract(across.scale(bow)), 1, 0, 0);
                    if (i % 7 == 0) dot(level, ParticleTypes.SOUL_FIRE_FLAME, at, 1, 0.05, 0.01);
                }
                case SUNLESS -> { // a gold core with two black strands winding round it
                    double turn = i * 0.55;
                    Vec3 coil = side.scale(Math.cos(turn) * 0.22).add(up.scale(Math.sin(turn) * 0.22));
                    dot(level, new DustParticleOptions(0xFFD458, 1.3F), at, 1, 0, 0);
                    dot(level, new DustParticleOptions(0x1C0C10, 0.9F), at.add(coil), 1, 0, 0);
                    dot(level, new DustParticleOptions(0x1C0C10, 0.9F), at.subtract(coil), 1, 0, 0);
                }
            }
        }
        switch (spell) {
            case CINDER -> {
                dot(level, ParticleTypes.LAVA, to, 8, 0.2, 0);
                dot(level, ParticleTypes.FLAME, to, 30, 0.1, 0.12);
                voice(level, caster, SoundEvents.BLAZE_SHOOT, 0.8F, 0.6F);
                voice(level, target, SoundEvents.FIRECHARGE_USE, 1.0F, 0.7F);
            }
            case CHAIN -> {
                dot(level, ParticleTypes.SOUL, to, 12, 0.35, 0.03);
                voice(level, caster, SoundEvents.TRIDENT_RETURN, 1.0F, 0.5F);
                voice(level, target, SoundEvents.ANVIL_LAND, 0.35F, 1.8F);
            }
            case SUNLESS -> { // the Eye opens on the struck one: a gold lid round a black pupil, square to the caster
                for (int i = 0; i < 40; i++) {
                    double a = i * Math.PI / 20;
                    dot(level, new DustParticleOptions(0xFFD458, 1.2F), to.add(side.scale(Math.cos(a) * 1.1))
                            .add(up.scale(Math.sin(a) * 0.55 * Math.abs(Math.sin(a)))), 1, 0, 0);
                }
                for (int i = -4; i <= 4; i++) dot(level, new DustParticleOptions(0x100408, 1.4F), to.add(up.scale(i * 0.1)), 2, 0.03, 0);
                dot(level, ParticleTypes.END_ROD, to, 14, 0.1, 0.15);
                voice(level, caster, SoundEvents.EVOKER_CAST_SPELL, 1.0F, 0.5F);
                voice(level, target, SoundEvents.WITHER_SHOOT, 0.6F, 0.5F);
            }
        }
    }

    private static void dot(ServerLevel level, ParticleOptions particle, Vec3 at, int count, double spread, double speed) {
        level.sendParticles(particle, at.x, at.y, at.z, count, spread, spread, spread, speed);
    }

    private static void voice(ServerLevel level, LivingEntity at, SoundEvent sound, float volume, float pitch) {
        level.playSound(null, at.getX(), at.getY(), at.getZ(), sound, SoundSource.PLAYERS, volume, pitch);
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
        if (!(target.level() instanceof ServerLevel level)) return;
        Vec3 wound = target.getBoundingBox().getCenter();
        if (weapon.is(THIRSTING_BLADE.get())) {
            player.heal(event.getHealthDamage() * THIRST);
            Vec3 mouth = player.getBoundingBox().getCenter();
            for (int i = 0; i <= 10; i++) // blood drawn back to the wielder
                dot(level, new DustParticleOptions(0xB40C18, 1.0F - i * 0.05F), wound.lerp(mouth, i / 10.0), 2, 0.07, 0);
            voice(level, target, SoundEvents.HONEY_BLOCK_BREAK, 0.9F, 0.6F);
        } else if (weapon.is(GAOLBREAKER.get())) {
            drag(target, player, 0.8);
            dot(level, ParticleTypes.CRIT, wound, 14, 0.25, 0.3);
            voice(level, target, SoundEvents.ANVIL_LAND, 0.3F, 1.4F);
        } else if (weapon.is(EYEPIERCER.get())) {
            target.addEffect(new MobEffectInstance(MobEffects.GLOWING, 160), player);
            target.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 160), player);
            dot(level, ParticleTypes.ENCHANTED_HIT, wound, 16, 0.3, 0.2);
            dot(level, new DustParticleOptions(0xFFD458, 1.2F), target.getEyePosition(), 8, 0.2, 0);
            voice(level, target, SoundEvents.AMETHYST_BLOCK_BREAK, 1.0F, 0.5F);
        }
    }

    // ---- registration ----

    private static DeferredItem<Item> material(String name) {
        return ITEMS.registerSimpleItem(name, p -> lore(p, name, ChatFormatting.DARK_GRAY));
    }

    /** The line of story under an item's name (lang key item.mechanical.&lt;key&gt;.lore). */
    private static Item.Properties lore(Item.Properties p, String key, ChatFormatting colour) {
        return p.component(DataComponents.LORE, new ItemLore(List.of(
                Component.translatable("item.mechanical." + key + ".lore").withStyle(colour, ChatFormatting.ITALIC))));
    }

    private static Item.Properties unique(Item.Properties p, String loreKey) {
        return lore(p.rarity(Rarity.EPIC).fireResistant(), loreKey, ChatFormatting.DARK_PURPLE);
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
