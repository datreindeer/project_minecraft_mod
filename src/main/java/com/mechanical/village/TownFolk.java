package com.mechanical.village;

import static com.mechanical.Mechanical.ENTITY_TYPES;
import static com.mechanical.Mechanical.ITEMS;

import com.mechanical.Mechanical;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MobCategory;
import net.minecraft.world.entity.animal.golem.IronGolem;
import net.minecraft.world.item.SpawnEggItem;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.EntityAttributeCreationEvent;
import net.neoforged.neoforge.event.entity.living.FinalizeSpawnEvent;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;

/** The town's own folk (docs/villages-plan.md): guards now, the mayor and the workers to come. Towns keep no iron golems. */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class TownFolk {
    public static final DeferredHolder<EntityType<?>, EntityType<TownGuard>> GUARD = ENTITY_TYPES.registerEntityType(
            "town_guard", TownGuard::new, MobCategory.MISC, b -> b.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10));
    public static final DeferredItem<SpawnEggItem> GUARD_SPAWN_EGG = ITEMS.registerItem("town_guard_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(GUARD.get()));

    public static final DeferredHolder<EntityType<?>, EntityType<TownMayor>> MAYOR = ENTITY_TYPES.registerEntityType(
            "town_mayor", TownMayor::new, MobCategory.MISC, b -> b.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10));
    public static final DeferredItem<SpawnEggItem> MAYOR_SPAWN_EGG = ITEMS.registerItem("town_mayor_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(MAYOR.get()));

    public static final DeferredHolder<EntityType<?>, EntityType<TownWorker>> WORKER = ENTITY_TYPES.registerEntityType(
            "town_worker", TownWorker::new, MobCategory.MISC, b -> b.sized(0.6F, 1.95F).eyeHeight(1.62F).clientTrackingRange(10));
    public static final DeferredItem<SpawnEggItem> WORKER_SPAWN_EGG = ITEMS.registerItem("town_worker_spawn_egg", SpawnEggItem::new,
            p -> p.spawnEgg(WORKER.get()));

    public static void init() {
        MayorQuests.QUESTS.size(); // registers the reward items with the rest
        Households.init();
    }

    @SubscribeEvent
    static void attributes(EntityAttributeCreationEvent event) {
        event.put(GUARD.get(), TownGuard.createAttributes().build());
        event.put(MAYOR.get(), TownMayor.createAttributes().build());
        event.put(WORKER.get(), TownWorker.createAttributes().build());
    }

    /** Villagers no longer call up iron golems inside a town: its guards keep it. Golems players build still come. */
    @SubscribeEvent
    static void onSpawn(FinalizeSpawnEvent event) {
        if (!(event.getEntity() instanceof IronGolem) || event.getSpawnType() != EntitySpawnReason.MOB_SUMMONED) return;
        if (event.getLevel().getLevel() instanceof ServerLevel level && Towns.townAt(level, BlockPos.containing(event.getX(), event.getY(), event.getZ())) != null)
            event.setSpawnCancelled(true);
    }

    /** Empty mayors' seats are filled now and then. */
    @SubscribeEvent
    static void onLevelTick(net.neoforged.neoforge.event.tick.LevelTickEvent.Post event) {
        if (event.getLevel() instanceof ServerLevel level && level.dimension() == net.minecraft.world.level.Level.OVERWORLD && level.getGameTime() % 400 == 0) {
            TownMayor.Seat.get(level).fill(level);
            com.mechanical.people.Wizards.fillSeats(level);
        }
    }

    static boolean wears(net.minecraft.world.entity.player.Player player, net.minecraft.world.item.Item item, com.mechanical.equipment.Accessory... slots) {
        for (var slot : slots) if (com.mechanical.equipment.Equipment.get(player, slot).is(item)) return true;
        return false;
    }

    /** The Town Tabard: guards near its wearer set on whatever hurts him, and on the monsters he fights. */
    @SubscribeEvent
    static void onHurt(net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent event) {
        if (!(event.getEntity().level() instanceof ServerLevel level)) return;
        net.minecraft.world.entity.LivingEntity foe = null, friend = null;
        if (event.getEntity() instanceof net.minecraft.world.entity.player.Player p && event.getSource().getEntity() instanceof net.minecraft.world.entity.Mob m
                && !(m instanceof TownGuard) && !(m instanceof com.mechanical.capital.CapitalFighter f && f.sparring == p)) { // a trial bout is no fight
            friend = p;
            foe = m;
        } else if (event.getSource().getEntity() instanceof net.minecraft.world.entity.player.Player p && event.getEntity() instanceof net.minecraft.world.entity.monster.Enemy
                && event.getEntity() instanceof net.minecraft.world.entity.Mob) {
            friend = p;
            foe = event.getEntity();
        }
        if (friend == null || !wears((net.minecraft.world.entity.player.Player) friend, MayorQuests.TOWN_TABARD.get(), com.mechanical.equipment.Accessory.CLOAK)
                && !TownDefence.ofTheWatch((net.minecraft.world.entity.player.Player) friend)) return; // the tabard, or the Watch Badge
        net.minecraft.world.entity.LivingEntity target = foe;
        for (TownGuard g : level.getEntitiesOfClass(TownGuard.class, friend.getBoundingBox().inflate(24)))
            if (g.getTarget() == null || !g.getTarget().isAlive()) g.setTarget(target);
    }

    /** The Town Signet: in any town its bearer gets the town's friendly prices, renewed while there. */
    @SubscribeEvent
    static void onPlayerTick(net.neoforged.neoforge.event.tick.PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof net.minecraft.server.level.ServerPlayer player) || player.tickCount % 100 != 0) return;
        if (wears(player, MayorQuests.TOWN_TABARD.get(), com.mechanical.equipment.Accessory.CLOAK)) Towns.award(player, "town_tabard");
        if (!wears(player, MayorQuests.TOWN_SIGNET.get(), com.mechanical.equipment.Accessory.RING_1, com.mechanical.equipment.Accessory.RING_2)) return;
        Towns.award(player, "town_signet");
        if (Towns.townAt((ServerLevel) player.level(), player.blockPosition()) == null) return;
        player.addEffect(new net.minecraft.world.effect.MobEffectInstance(net.minecraft.world.effect.MobEffects.HERO_OF_THE_VILLAGE, 140, 0, true, false, true));
    }

    private TownFolk() {}
}
