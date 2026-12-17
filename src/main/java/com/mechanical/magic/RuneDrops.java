package com.mechanical.magic;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.function.Supplier;

import com.mechanical.people.MagicGoods;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.gamerules.GameRules;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;

/**
 * The runes that creatures of their kind carry: a small chance when a player kills one. The rune falls beside the body, like
 * worn gear: monsters leave a carcass, not loot (Butchery), so a loot table would never be rolled for them.
 */
@EventBusSubscriber(modid = MODID)
public final class RuneDrops {
    record Drop(Supplier<Item> rune, String mob, float chance) {}

    private static Drop drop(Supplier<Item> rune, String mob, double percent) {
        return new Drop(rune, mob, (float) (percent / 100));
    }

    // ---- CHANCES: edit here (entity id, percent) ----
    static final List<Drop> DROPS = List.of(
            drop(MagicGoods.RUNE_OF_STORM, "minecraft:creeper", 1), drop(MagicGoods.RUNE_OF_STORM, "minecraft:drowned", 1), drop(MagicGoods.RUNE_OF_STORM, "mechanical:frost_giant", 15),
            drop(MagicGoods.RUNE_OF_GALE, "minecraft:phantom", 4), drop(MagicGoods.RUNE_OF_GALE, "minecraft:breeze", 10), drop(MagicGoods.RUNE_OF_GALE, "mechanical:dune_wraith", 5), drop(MagicGoods.RUNE_OF_GALE, "mechanical:gast", 10), drop(MagicGoods.RUNE_OF_GALE, "mechanical:mother_phantom", 15),
            drop(MagicGoods.RUNE_OF_STONE, "minecraft:silverfish", 1), drop(MagicGoods.RUNE_OF_STONE, "minecraft:cave_spider", 1), drop(MagicGoods.RUNE_OF_STONE, "mechanical:troll", 10), drop(MagicGoods.RUNE_OF_STONE, "mechanical:runic_draugr", 5),
            drop(MagicGoods.RUNE_OF_GROWTH, "minecraft:spider", 1), drop(MagicGoods.RUNE_OF_GROWTH, "minecraft:bogged", 3), drop(MagicGoods.RUNE_OF_GROWTH, "mechanical:jungle_spirit_mask", 10),
            drop(MagicGoods.RUNE_OF_SHADE, "minecraft:enderman", 2), drop(MagicGoods.RUNE_OF_SHADE, "mechanical:chain_wraith", 5), drop(MagicGoods.RUNE_OF_SHADE, "mechanical:mara", 6),
            drop(MagicGoods.RUNE_OF_GRAVE, "minecraft:skeleton", 1), drop(MagicGoods.RUNE_OF_GRAVE, "minecraft:wither_skeleton", 3), drop(MagicGoods.RUNE_OF_GRAVE, "mechanical:bog_body", 10), drop(MagicGoods.RUNE_OF_GRAVE, "mechanical:necromancer", 15),
            drop(MagicGoods.RUNE_OF_BLOOD, "minecraft:vindicator", 4), drop(MagicGoods.RUNE_OF_BLOOD, "minecraft:ravager", 10), drop(MagicGoods.RUNE_OF_BLOOD, "mechanical:bloodbound_knight", 8), drop(MagicGoods.RUNE_OF_BLOOD, "mechanical:runic_draugr", 5),
            drop(MagicGoods.RUNE_OF_MIND, "minecraft:witch", 3), drop(MagicGoods.RUNE_OF_MIND, "minecraft:evoker", 15), drop(MagicGoods.RUNE_OF_MIND, "mechanical:eye_acolyte", 5), drop(MagicGoods.RUNE_OF_MIND, "mechanical:mara", 8));

    @SubscribeEvent(priority = EventPriority.LOWEST) // what is saved from death drops nothing
    static void onDeath(LivingDeathEvent event) {
        LivingEntity dead = event.getEntity();
        if (dead instanceof Player || dead.isBaby() || !(dead.level() instanceof ServerLevel level) || !level.getGameRules().get(GameRules.MOB_DROPS)
                || !(event.getSource().getEntity() instanceof Player) && dead.getLastHurtByPlayer() == null) return;
        String id = BuiltInRegistries.ENTITY_TYPE.getKey(dead.getType()).toString();
        for (Drop d : DROPS) if (d.mob().equals(id) && level.getRandom().nextFloat() < d.chance()) dead.spawnAtLocation(level, new ItemStack(d.rune().get()));
    }

    private RuneDrops() {}
}
