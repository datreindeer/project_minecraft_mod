package com.mechanical.ritual.boss;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Sun-Scoured King (ritual boss of the Sand circles, docs/ritual-circles-plan.md "Sand: The Sun-Scoured King") and what
 * he brings: his scarabs, Mummies, glass shards and the hazards on the floor (whirls, dunes, burial mounds). Art, lang and
 * tags: scripts/gen_sun_king.py. Drawn by client.ritual.boss.SunKingClient.
 */
@EventBusSubscriber(modid = MODID)
public final class SunKingEntities {
    /** At scale 1; {@link SunScouredKing#sizeFor} grows him 1.3 (Level I) to 2.5 (Level V) times. */
    public static final DeferredHolder<EntityType<?>, EntityType<SunScouredKing>> KING = ENTITY_TYPES.registerEntityType("sun_scoured_king",
            SunScouredKing::new, MobCategory.MONSTER, b -> b.sized(0.8F, 2.0F).eyeHeight(1.75F).fireImmune().noLootTable().clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<SunKingScarab>> SCARAB = ENTITY_TYPES.registerEntityType("sun_king_scarab",
            SunKingScarab::new, MobCategory.MONSTER, b -> b.sized(0.4F, 0.3F).eyeHeight(0.13F).fireImmune().noLootTable().clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<SunKingMummy>> MUMMY = ENTITY_TYPES.registerEntityType("sun_king_mummy",
            SunKingMummy::new, MobCategory.MONSTER, b -> b.sized(0.6F, 1.95F).eyeHeight(1.74F).fireImmune().noLootTable().clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<SunKingShard>> SHARD = ENTITY_TYPES.registerEntityType("sun_king_shard",
            SunKingShard::new, MobCategory.MISC, b -> b.noLootTable().sized(0.3F, 0.3F).clientTrackingRange(6).updateInterval(2));
    public static final DeferredHolder<EntityType<?>, EntityType<SunKingHazard>> HAZARD = ENTITY_TYPES.registerEntityType("sun_king_hazard",
            SunKingHazard::new, MobCategory.MISC, b -> b.noLootTable().sized(1.0F, 1.0F).clientTrackingRange(8).updateInterval(2).fireImmune().noSave());

    public static final DeferredItem<SpawnEggItem> KING_SPAWN_EGG = ITEMS.registerItem("sun_scoured_king_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(KING.get()));

    public static void init(IEventBus modEventBus) {
        SunKingTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(KING.get(), SunScouredKing.createAttributes().build());
        event.put(SCARAB.get(), Silverfish.createAttributes().add(Attributes.MOVEMENT_SPEED, 0.32).add(Attributes.ATTACK_DAMAGE, 2.0).build());
        event.put(MUMMY.get(), Zombie.createAttributes().add(Attributes.MAX_HEALTH, 34.0).add(Attributes.ATTACK_DAMAGE, 5.0)
                .add(Attributes.ARMOR, 4.0).add(Attributes.KNOCKBACK_RESISTANCE, 0.4).build());
    }

    private SunKingEntities() {}
}
