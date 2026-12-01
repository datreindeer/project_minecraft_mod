package com.mechanical;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import com.mechanical.wildlife.WildHorse;

import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.tags.TagKey;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.equipment.Equippable;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Bronze Age transport: the {@link CartEntity} (Wooden Wheels cut with the Bronze Saw) and horse taming. Wild Horses are
 * won over by hand-feeding ({@link WildHorse#feed}), led on a Rope Halter and become a {@link com.mechanical.wildlife.TameHorse}
 * that is ridden bareback, better with a Hide Saddle Blanket. Data: scripts/gen_cart.py, textures: scripts/gen_cart_textures.py.
 */
public final class Carting {
    /** Hand feed for wild and tame horses: grain, sheaves, wheat, hay, apples, carrots. */
    public static final TagKey<Item> HORSE_FEED = TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, "horse_feed"));
    /** Who wears the Hide Saddle Blanket (only the tamed wild horse has a model for it). */
    public static final TagKey<EntityType<?>> WEARS_HIDE_BLANKET = TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(MODID, "wears_hide_saddle_blanket"));

    public static final DeferredHolder<EntityType<?>, EntityType<CartEntity>> CART = ENTITY_TYPES.registerEntityType("cart",
            CartEntity::new, MobCategory.MISC, b -> b.noLootTable().sized(1.5F, 1.0F).clientTrackingRange(10));
    public static final DeferredItem<TravoisEntity.Placer> CART_ITEM = ITEMS.registerItem("cart", p -> new TravoisEntity.Placer(p, CART), p -> p.stacksTo(1));
    /** Iron Age: the four-wheeled {@link WagonEntity}, drawn by a pair of horses (docs/wagon-plan.md). */
    public static final DeferredHolder<EntityType<?>, EntityType<WagonEntity>> WAGON = ENTITY_TYPES.registerEntityType("wagon",
            WagonEntity::new, MobCategory.MISC, b -> b.noLootTable().sized(2.0F, 1.2F).clientTrackingRange(10));
    public static final DeferredItem<TravoisEntity.Placer> WAGON_ITEM = ITEMS.registerItem("wagon", p -> new TravoisEntity.Placer(p, WAGON), p -> p.stacksTo(1));
    /** Iron Age: the horse-drawn {@link PloughEntity}, tilling a 5-wide strip into rich farmland. */
    public static final DeferredHolder<EntityType<?>, EntityType<PloughEntity>> PLOUGH = ENTITY_TYPES.registerEntityType("mouldboard_plough",
            PloughEntity::new, MobCategory.MISC, b -> b.noLootTable().sized(1.0F, 0.9F).clientTrackingRange(10));
    public static final DeferredItem<TravoisEntity.Placer> PLOUGH_ITEM = ITEMS.registerItem("mouldboard_plough", p -> new TravoisEntity.Placer(p, PLOUGH), p -> p.stacksTo(1));
    public static final DeferredItem<Item> IRON_RIMMED_WHEEL = ITEMS.registerSimpleItem("iron_rimmed_wheel", p -> p.stacksTo(16));
    public static final DeferredItem<Item> WOODEN_WHEEL = ITEMS.registerSimpleItem("wooden_wheel", p -> p.stacksTo(16));
    public static final DeferredItem<RopeHalterItem> ROPE_HALTER = ITEMS.registerItem("rope_halter", RopeHalterItem::new, p -> p.stacksTo(16));
    /** Goes in the horse's saddle slot (vanilla equippable): full speed and full jumps instead of bareback's. */
    public static final DeferredItem<Item> HIDE_SADDLE_BLANKET = ITEMS.registerSimpleItem("hide_saddle_blanket", p -> p.stacksTo(1)
            .component(DataComponents.EQUIPPABLE, Equippable.builder(EquipmentSlot.SADDLE)
                    .setEquipSound(SoundEvents.ARMOR_EQUIP_LEATHER)
                    .setAllowedEntities(BuiltInRegistries.acquireBootstrapRegistrationLookup(BuiltInRegistries.ENTITY_TYPE).getOrThrow(WEARS_HIDE_BLANKET))
                    .setEquipOnInteract(true)
                    .setCanBeSheared(true)
                    .setShearingSound(SoundEvents.SADDLE_UNEQUIP)
                    .build()));

    public static void init() {
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(Carting::untieLivestock);
        net.neoforged.neoforge.common.NeoForge.EVENT_BUS.addListener(Carting::feedVanillaHorse);
    }

    /** Plain vanilla horse (not our tame one, nor a donkey etc.) that nobody has tamed yet. */
    static boolean isUntamedVanillaHorse(LivingEntity e) {
        return e.getClass() == net.minecraft.world.entity.animal.equine.Horse.class && !((net.minecraft.world.entity.animal.equine.Horse) e).isTamed() && !e.isBaby();
    }

    /** Horse feed in hand on an untamed vanilla horse starts the same taming as on a Wild Horse. */
    private static void feedVanillaHorse(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        ItemStack stack = event.getItemStack();
        if (event.getTarget() instanceof LivingEntity target && stack.is(HORSE_FEED) && isUntamedVanillaHorse(target)) {
            event.setCancellationResult(WildHorse.feedVanilla((net.minecraft.world.entity.animal.equine.Horse) target, event.getEntity(), stack));
            event.setCanceled(true);
        }
    }

    /** Sneak + right-click a farm animal on a cart or wagon with an empty hand: untie it and lead it off. */
    private static void untieLivestock(net.neoforged.neoforge.event.entity.player.PlayerInteractEvent.EntityInteract event) {
        Player player = event.getEntity();
        if (event.getHand() == InteractionHand.MAIN_HAND && player.isShiftKeyDown() && player.getMainHandItem().isEmpty()
                && event.getTarget() instanceof net.minecraft.world.entity.animal.Animal animal && TravoisEntity.untie(animal, player)) {
            event.setCanceled(true);
            event.setCancellationResult(InteractionResult.SUCCESS);
        }
    }

    /** Rope Halter: put it on a Wild Horse that trusts you enough ({@link WildHorse#HALTER_TRUST}) to lead it. */
    public static class RopeHalterItem extends Item {
        public RopeHalterItem(Properties properties) {
            super(properties);
        }

        @Override
        public InteractionResult interactLivingEntity(ItemStack stack, Player player, LivingEntity target, InteractionHand hand) {
            if (isUntamedVanillaHorse(target)) return WildHorse.halterVanilla((net.minecraft.world.entity.animal.equine.Horse) target, player, stack);
            return target instanceof WildHorse horse && !horse.isBaby() ? horse.halter(player, stack) : InteractionResult.PASS;
        }
    }

    private Carting() {}
}
