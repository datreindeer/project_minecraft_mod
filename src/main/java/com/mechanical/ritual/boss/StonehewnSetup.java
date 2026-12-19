package com.mechanical.ritual.boss;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Registrations for the Mountain ritual boss {@link Stonehewn} and its brood (imps, gargoyles, pillars, boulders).
 * Boxes, skins, eggs and lang: scripts/gen_stonehewn.py. Drawn by client.ritual.boss.StonehewnClient.
 */
@EventBusSubscriber(modid = MODID)
public final class StonehewnSetup {
    public static final DeferredHolder<EntityType<?>, EntityType<Stonehewn>> STONEHEWN = ENTITY_TYPES.registerEntityType("stonehewn",
            Stonehewn::new, MobCategory.MONSTER, b -> b.sized(1.4F, 2.4F).eyeHeight(2.0F).fireImmune().noLootTable().clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<StonehewnImp>> IMP = ENTITY_TYPES.registerEntityType("stonehewn_imp",
            StonehewnImp::new, MobCategory.MONSTER, b -> b.sized(0.6F, 0.7F).eyeHeight(0.5F).fireImmune().noLootTable().clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<StonehewnPillar>> PILLAR = ENTITY_TYPES.registerEntityType("stonehewn_pillar",
            StonehewnPillar::new, MobCategory.MISC, b -> b.sized(1.0F, 5.4F).fireImmune().clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<StonehewnBoulder>> BOULDER = ENTITY_TYPES.registerEntityType("stonehewn_boulder",
            StonehewnBoulder::new, MobCategory.MISC, b -> b.sized(0.9F, 0.9F).fireImmune().clientTrackingRange(8).updateInterval(1));

    public static final DeferredItem<SpawnEggItem> STONEHEWN_SPAWN_EGG = ITEMS.registerItem("stonehewn_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(STONEHEWN.get()));
    public static final DeferredItem<SpawnEggItem> IMP_SPAWN_EGG = ITEMS.registerItem("stonehewn_imp_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(IMP.get()));

    public static void init(IEventBus modEventBus) {
        StonehewnTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(STONEHEWN.get(), Stonehewn.createAttributes().build());
        event.put(IMP.get(), StonehewnImp.createAttributes().build());
    }

    private StonehewnSetup() {}
}
