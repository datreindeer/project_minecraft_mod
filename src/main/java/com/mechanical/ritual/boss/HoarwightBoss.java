package com.mechanical.ritual.boss;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import com.mechanical.ritual.Ritual;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.context.CommandContext;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Registrations for the ritual bosses' own code (phase 7 of docs/ritual-circles-plan.md): the {@link Hoarwight}, its
 * egg (level I) and {@code /ritual boss cold <level> [participants]}, which calls one up at your feet (a node added to
 * Ritual's {@code /ritual} tree: Brigadier merges both). Art and lang: scripts/gen_hoarwight.py.
 */
@EventBusSubscriber(modid = MODID)
public final class HoarwightBoss {
    public static final DeferredHolder<EntityType<?>, EntityType<Hoarwight>> HOARWIGHT = ENTITY_TYPES.registerEntityType("hoarwight",
            Hoarwight::new, MobCategory.MONSTER, b -> b.noLootTable().sized(1.1F, 2.2F).eyeHeight(1.85F).clientTrackingRange(12));
    public static final DeferredItem<SpawnEggItem> HOARWIGHT_SPAWN_EGG = ITEMS.registerItem("hoarwight_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(HOARWIGHT.get()));

    public static void init(IEventBus modEventBus) {
        HoarwightTest.init(modEventBus);
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(HOARWIGHT.get(), Hoarwight.createAttributes().build());
    }

    @SubscribeEvent
    static void registerCommands(RegisterCommandsEvent event) {
        var level = Commands.argument("level", IntegerArgumentType.integer(1, Ritual.LEVELS)).executes(ctx -> spawn(ctx, 1))
                .then(Commands.argument("participants", IntegerArgumentType.integer(1, 16))
                        .executes(ctx -> spawn(ctx, IntegerArgumentType.getInteger(ctx, "participants"))));
        event.getDispatcher().register(Commands.literal("ritual").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("boss").then(Commands.literal("cold").then(level))));
    }

    private static int spawn(CommandContext<CommandSourceStack> ctx, int participants) {
        CommandSourceStack source = ctx.getSource();
        int lv = IntegerArgumentType.getInteger(ctx, "level");
        Hoarwight boss = Hoarwight.spawn(source.getLevel(), source.getPosition(), lv, participants, false);
        if (boss == null) {
            source.sendFailure(Component.literal("The Hoarwight could not be spawned here"));
            return 0;
        }
        source.sendSuccess(() -> Component.translatable("message.mechanical.hoarwight.spawned", lv), true);
        return 1;
    }

    private HoarwightBoss() {}
}
