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

/** The Barrow King's registrations (ritual boss, Plains/Downs). Art: scripts/gen_barrow_king.py. */
@EventBusSubscriber(modid = MODID)
public final class BarrowKingMobs {
    public static final DeferredHolder<EntityType<?>, EntityType<BarrowKing>> BARROW_KING = ENTITY_TYPES.registerEntityType("barrow_king",
            BarrowKing::new, MobCategory.MONSTER, b -> b.sized(0.8F, 2.2F).eyeHeight(1.95F).clientTrackingRange(10).noLootTable());
    /** Spawns a Level I King; {@code /summon mechanical:barrow_king ~ ~ ~ {ritual_level:5}} for the others. */
    public static final DeferredItem<SpawnEggItem> BARROW_KING_SPAWN_EGG = ITEMS.registerItem("barrow_king_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(BARROW_KING.get()));

    public static void init(IEventBus modEventBus) {
        BarrowKingTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(BARROW_KING.get(), BarrowKing.createAttributes().build());
    }

    private BarrowKingMobs() {}
}
