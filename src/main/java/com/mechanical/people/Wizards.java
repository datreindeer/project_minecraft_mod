package com.mechanical.people;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import com.mechanical.Mechanical;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.SpawnPlacementTypes;
import net.minecraft.world.item.SpawnEggItem;
import net.minecraft.world.level.levelgen.Heightmap;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.RegisterSpawnPlacementsEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Wizard Order's Wizards (TODO BIG #3, docs/caplings-and-wizards-plan.md): registrations. A creature spawn (chunk
 * generation only, weight 1, one at a time) on open ground in every land but the desert (data/.../add_wizard.json).
 * The entity: {@link Wizard}. Art, spawn egg and lang: scripts/gen_wizards.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Wizards {
    public static final DeferredHolder<EntityType<?>, EntityType<Wizard>> WIZARD = ENTITY_TYPES.registerEntityType(
            "wizard", Wizard::new, MobCategory.CREATURE, b -> b.sized(0.6F, 1.95F).eyeHeight(1.7F).clientTrackingRange(10));
    public static final DeferredItem<SpawnEggItem> WIZARD_SPAWN_EGG = ITEMS.registerItem("wizard_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(WIZARD.get()));

    /** Game time at which this player may be taken home by a Wizard again. */
    public static final java.util.function.Supplier<net.neoforged.neoforge.attachment.AttachmentType<Long>> HOME_READY = Mechanical.ATTACHMENTS.register(
            "wizard_home_ready", () -> net.neoforged.neoforge.attachment.AttachmentType.<Long>builder(() -> 0L)
                    .serialize(com.mojang.serialization.Codec.LONG.fieldOf("t")).build());

    public static void init(IEventBus modEventBus) {
        MagicGoods.init();
        WizardTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(WIZARD.get(), Wizard.createAttributes().build());
    }

    @SubscribeEvent
    static void spawnRules(RegisterSpawnPlacementsEvent event) {
        event.register(WIZARD.get(), SpawnPlacementTypes.ON_GROUND, Heightmap.Types.MOTION_BLOCKING_NO_LEAVES,
                (t, l, r, pos, rnd) -> l.canSeeSky(pos) && l.getRawBrightness(pos, 0) > 8, RegisterSpawnPlacementsEvent.Operation.REPLACE);
    }

    private Wizards() {}
}
