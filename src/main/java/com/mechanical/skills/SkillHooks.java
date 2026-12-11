package com.mechanical.skills;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;

import com.mechanical.Butchery;
import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.npc.villager.Villager;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.ProjectileWeaponItem;
import net.minecraft.world.level.storage.loot.BuiltInLootTables;
import net.minecraft.world.level.storage.loot.LootParams;
import net.minecraft.world.level.storage.loot.parameters.LootContextParamSets;
import net.minecraft.world.level.storage.loot.parameters.LootContextParams;
import net.neoforged.neoforge.event.entity.living.AnimalTameEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingShieldBlockEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.TradeWithVillagerEvent;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.BlockTags;
import net.minecraft.tags.TagKey;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.CropBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.ItemFishedEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.level.BlockEvent;

/** XP from the vanilla-style events; the mod's own crafts call {@link Skills#addXp} where they happen. */
@EventBusSubscriber(modid = MODID)
public final class SkillHooks {
    private static final TagKey<Block> ORES = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(com.mechanical.Mechanical.MODID, "mining_xp_ores"));

    public static final int TRADE_XP = 10;

    private SkillHooks() {}

    /** Player-placed ore and stone positions per level, so placing and re-breaking them pays nothing, also after a restart. */
    static final class Placed extends SavedData {
        static final int MAX = 20_000;
        static final Codec<Placed> CODEC = Codec.LONG.listOf().xmap(Placed::new, d -> new ArrayList<>(d.set));
        static final SavedDataType<Placed> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(MODID, "placed_blocks"), () -> new Placed(List.of()), CODEC);
        private final LinkedHashSet<Long> set;

        Placed(List<Long> positions) {
            set = new LinkedHashSet<>(positions);
        }

        static Placed get(ServerLevel level) {
            return level.getDataStorage().computeIfAbsent(TYPE);
        }

        void add(BlockPos pos) {
            set.add(pos.asLong());
            if (set.size() > MAX) {
                var it = set.iterator();
                it.next();
                it.remove();
            }
            setDirty();
        }

        boolean remove(BlockPos pos) {
            boolean had = set.remove(pos.asLong());
            if (had) setDirty();
            return had;
        }

        boolean has(BlockPos pos) {
            return set.contains(pos.asLong());
        }
    }

    static boolean paysMining(BlockState state) {
        return state.is(ORES) || state.is(BlockTags.BASE_STONE_OVERWORLD);
    }

    /** Ores 10, other natural stone (the mod's stones are in base_stone_overworld) 1; blocks a player placed pay nothing. */
    @SubscribeEvent
    static void onDrops(BlockDropsEvent event) {
        if (!(event.getBreaker() instanceof ServerPlayer p) || !paysMining(event.getState())) return;
        if (Placed.get(event.getLevel()).remove(event.getPos())) return;
        boolean ore = event.getState().is(ORES);
        // silk touch gives the ore block back, which can be placed and mined again: no XP, no extra
        if (ore && event.getDrops().stream().anyMatch(d -> d.getItem().getItem() == event.getState().getBlock().asItem())) return;
        Skills.addXp(p, Skill.MINING, ore ? 10 : 1);
        if (ore && SkillPerks.MINING_ORE.roll(p)) SkillPerks.addExtra(event);
        if (ore && SkillPerks.MINING_LODE.roll(p)) {
            SkillPerks.addExtra(event);
            SkillPerks.addExtra(event);
        }
    }

    /** Stone and cobble made by lava meeting water pay nothing either. */
    @SubscribeEvent
    static void onFluidPlace(BlockEvent.FluidPlaceBlockEvent event) {
        if (event.getLevel() instanceof Level level) remember(level, event.getPos());
    }

    @SubscribeEvent
    static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !(event.getLevel() instanceof Level level)) return;
        BlockState state = event.getPlacedBlock();
        if (state.getBlock() instanceof CropBlock crop) {
            if (!crop.isMaxAge(state) && SkillPerks.FARM_GROW.roll(p)) level.setBlock(event.getPos(), crop.getStateForAge(crop.getAge(state) + 1), Block.UPDATE_ALL);
        }
        if (!paysMining(state)) return;
        remember(level, event.getPos());
    }

    static void remember(Level level, BlockPos pos) {
        if (level instanceof ServerLevel sl) Placed.get(sl).add(pos);
    }

    @SubscribeEvent
    static void onFished(ItemFishedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        Skills.addXp(p, Skill.FISHING, 15);
        // the event's drop list is a copy, so the extra fish goes straight to the player
        if (SkillPerks.FISH_EXTRA.roll(p)) SkillPerks.give(p, SkillPerks.extra(event.getDrops()));
        if (SkillPerks.FISH_DOUBLE.roll(p)) SkillPerks.give(p, SkillPerks.extra(event.getDrops()));
        if (SkillPerks.FISH_TREASURE.roll(p) && p.level() instanceof ServerLevel level) {
            LootParams params = new LootParams.Builder(level).withParameter(LootContextParams.ORIGIN, p.position())
                    .withParameter(LootContextParams.TOOL, p.getMainHandItem()).withParameter(LootContextParams.THIS_ENTITY, p).create(LootContextParamSets.FISHING);
            level.getServer().reloadableRegistries().getLootTable(BuiltInLootTables.FISHING_TREASURE).getRandomItems(params).forEach(s -> SkillPerks.give(p, s));
        }
    }

    /** An arrow or bolt out of a bow or crossbow (thrown spears are not). */
    static boolean isBowShot(DamageSource source) {
        ItemStack weapon = source.getWeaponItem();
        return source.getDirectEntity() instanceof AbstractArrow && weapon != null && weapon.getItem() instanceof ProjectileWeaponItem;
    }

    /** A blow struck with something in hand; fists and bows used as clubs don't count. */
    static boolean isMelee(DamageSource source) {
        ItemStack weapon = source.getWeaponItem();
        return source.getEntity() != null && source.getDirectEntity() == source.getEntity() && weapon != null && !weapon.isEmpty()
                && !(weapon.getItem() instanceof ProjectileWeaponItem) && !com.mechanical.magic.Spells.isSpell(source); // spells pay Magic
    }

    /** XP for a kill: the victim's max health, so tougher foes pay more. */
    static int killXp(LivingEntity victim) {
        return Math.clamp(Math.round(victim.getMaxHealth()), 1, 500);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDeath(LivingDeathEvent event) {
        LivingEntity victim = event.getEntity();
        if (!(event.getSource().getEntity() instanceof ServerPlayer p) || victim instanceof Player) return;
        if (Butchery.leavesCarcass(victim)) {
            Skills.addXp(p, Skill.HUNTING, 25);
            var outer = Butchery.yieldFor(victim.getType()).outer();
            if (!outer.isEmpty() && SkillPerks.HUNT_SPOILS.roll(p)) SkillPerks.give(p, new ItemStack(outer.getFirst().item().get()));
        }
        if (victim instanceof Enemy && !com.mechanical.magic.Spells.isSpell(event.getSource())) Skills.addXp(p, Skill.MONSTER_HUNTING, (int) Math.round(killXp(victim) * (1 + SkillPerks.MONSTER_XP.value(p))));
        if (isMelee(event.getSource())) SkillPerks.armCombo(p);
        if (isBowShot(event.getSource())) Skills.addXp(p, Skill.ARCHERY, killXp(victim));
        if (isMelee(event.getSource())) Skills.addXp(p, Skill.MELEE, killXp(victim));
    }

    /** Defense: 2 XP per point of damage; only from mobs, so friends can't train each other. */
    private static void defended(ServerPlayer p, float damage) {
        if (damage > 0) Skills.addXp(p, Skill.DEFENSE, Math.clamp(Math.round(damage * 2), 1, 50));
    }

    @SubscribeEvent
    static void onArmorHit(LivingDamageEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer p && event.getSource().getEntity() instanceof Mob && p.getArmorValue() > 0
                && event.getInflictedDamage() > 0) defended(p, event.getOriginalDamage());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onShieldBlock(LivingShieldBlockEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !event.getBlocked() || !(event.getDamageSource().getEntity() instanceof Mob)) return;
        defended(p, event.getBlockedDamage());
        if (SkillPerks.DEFENSE_SHIELD.roll(p)) event.setShieldDamage(0);
    }

    @SubscribeEvent
    static void onVillagerTrade(TradeWithVillagerEvent event) {
        // tribesfolk pay theirs through CaravanTrade.traded
        if (event.getEntity() instanceof ServerPlayer p && event.getAbstractVillager() instanceof Villager) Skills.addXp(p, Skill.TRADING, TRADE_XP);
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onTame(AnimalTameEvent event) {
        if (!event.isCanceled() && event.getTamer() instanceof ServerPlayer p) Skills.addXp(p, Skill.HUSBANDRY, 40);
    }

    /** Salves, poultices and potions mixed by hand train Herblore. */
    @SubscribeEvent
    static void onCrafted(PlayerEvent.ItemCraftedEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !isRemedy(event.getCrafting())) return;
        Skills.addXp(p, Skill.HERBLORE, 20);
        if (SkillPerks.HERB_REMEDY.roll(p)) SkillPerks.give(p, SkillPerks.extra(List.of(event.getCrafting())));
        if (SkillPerks.HERB_STRONG.roll(p)) SkillPerks.give(p, SkillPerks.extra(List.of(event.getCrafting()))); // Herblore L100: a strong brew, two more
    }

    private static String path(ItemStack s) {
        return BuiltInRegistries.ITEM.getKey(s.getItem()).getPath();
    }

    static boolean isRemedy(ItemStack s) {
        // the only craftable potion is the Vittra Eye one: brewing stands are locked
        return !s.isEmpty() && (path(s).endsWith("_salve") || path(s).endsWith("_poultice") || s.is(Items.POTION));
    }

    static boolean isTea(ItemStack s) {
        return path(s).endsWith("_tea");
    }
}
