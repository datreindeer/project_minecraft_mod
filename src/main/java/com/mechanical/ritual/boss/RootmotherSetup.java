package com.mechanical.ritual.boss;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import com.mechanical.Mechanical;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour.Properties;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** The Rootmother's registrations (ritual boss of the Forest): her, her roots, hearts and brood, the root wall, the egg. Assets: scripts/gen_rootmother.py. */
@EventBusSubscriber(modid = MODID)
public final class RootmotherSetup {
    public static final DeferredHolder<EntityType<?>, EntityType<Rootmother>> ROOTMOTHER = ENTITY_TYPES.registerEntityType("rootmother",
            Rootmother::new, MobCategory.MONSTER, b -> b.noLootTable().sized(1.0F, 2.2F).eyeHeight(1.9F).clientTrackingRange(10));
    public static final DeferredHolder<EntityType<?>, EntityType<RootmotherRoot>> ROOT = ENTITY_TYPES.registerEntityType("rootmother_root",
            RootmotherRoot::new, MobCategory.MISC, b -> b.noLootTable().noSave().sized(1.0F, 0.5F).clientTrackingRange(8).updateInterval(4));
    public static final DeferredHolder<EntityType<?>, EntityType<RootmotherHeart>> HEART = ENTITY_TYPES.registerEntityType("rootmother_heart",
            RootmotherHeart::new, MobCategory.MISC, b -> b.noLootTable().noSave().sized(1.0F, 1.4F).clientTrackingRange(8).updateInterval(10));
    public static final DeferredHolder<EntityType<?>, EntityType<RootmotherThornSpirit>> THORN_SPIRIT = ENTITY_TYPES.registerEntityType("thorn_spirit",
            RootmotherThornSpirit::new, MobCategory.MONSTER, b -> b.noLootTable().fireImmune().sized(0.5F, 0.5F).eyeHeight(0.3F).clientTrackingRange(8));
    public static final DeferredHolder<EntityType<?>, EntityType<RootmotherThornwarden>> THORNWARDEN = ENTITY_TYPES.registerEntityType("thornwarden",
            RootmotherThornwarden::new, MobCategory.MONSTER, b -> b.noLootTable().sized(0.7F, 2.2F).eyeHeight(1.9F).clientTrackingRange(8));

    public static final DeferredBlock<RootmotherWallBlock> ROOT_WALL = Mechanical.BLOCKS.registerBlock("blighted_root_wall", RootmotherWallBlock::new,
            p -> Properties.of().mapColor(MapColor.COLOR_BROWN).strength(2.0F, 6.0F).sound(SoundType.MANGROVE_ROOTS).noLootTable()
                    .lightLevel(s -> 3));
    public static final DeferredItem<SpawnEggItem> SPAWN_EGG = ITEMS.registerItem("rootmother_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(ROOTMOTHER.get()));

    public static void init(IEventBus modEventBus) {
        RootmotherTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(ROOTMOTHER.get(), Rootmother.createAttributes().build());
        event.put(THORN_SPIRIT.get(), RootmotherThornSpirit.createAttributes().build());
        event.put(THORNWARDEN.get(), RootmotherThornwarden.createAttributes().build());
    }

    private RootmotherSetup() {}
}
