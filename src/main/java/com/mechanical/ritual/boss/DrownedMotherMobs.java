package com.mechanical.ritual.boss;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Drowned Mother's registrations (the Swamp boss of the Ritual Circles, docs/ritual-circles-plan.md): she, her leeches,
 * her will-o'-wisps and the two lanterns of her Tide of Mire. Art, lang and data: scripts/gen_drowned_mother.py.
 */
@EventBusSubscriber(modid = MODID)
public final class DrownedMotherMobs {
    public static final DeferredHolder<EntityType<?>, EntityType<DrownedMother>> MOTHER = ENTITY_TYPES.registerEntityType("drowned_mother",
            DrownedMother::new, MobCategory.MONSTER, b -> b.noLootTable().sized(1.1F, 2.3F).eyeHeight(2.0F).clientTrackingRange(10).fireImmune());
    /** A Silverfish underneath (its model, its scuttle), drawn as a leech. */
    public static final DeferredHolder<EntityType<?>, EntityType<DrownedMotherLeech>> LEECH = ENTITY_TYPES.registerEntityType("drowned_mother_leech",
            DrownedMotherLeech::new, MobCategory.MONSTER, b -> b.noLootTable().sized(0.4F, 0.3F).clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<DrownedMotherWisp>> WISP = ENTITY_TYPES.registerEntityType("drowned_mother_wisp",
            DrownedMotherWisp::new, MobCategory.MONSTER, b -> b.noLootTable().sized(0.5F, 0.5F).clientTrackingRange(8).fireImmune());
    public static final DeferredHolder<EntityType<?>, EntityType<DrownedMotherLantern>> LANTERN = ENTITY_TYPES.registerEntityType("drowned_mother_lantern",
            DrownedMotherLantern::new, MobCategory.MISC, b -> b.noLootTable().sized(0.7F, 2.2F).clientTrackingRange(10).fireImmune());
    public static final DeferredItem<SpawnEggItem> SPAWN_EGG = ITEMS.registerItem("drowned_mother_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(MOTHER.get()));

    public static void init(IEventBus modEventBus) {
        DrownedMotherTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(MOTHER.get(), DrownedMother.createAttributes().build());
        event.put(LEECH.get(), Silverfish.createAttributes().build());
        event.put(WISP.get(), DrownedMotherWisp.createAttributes().build());
    }

    private DrownedMotherMobs() {}
}
