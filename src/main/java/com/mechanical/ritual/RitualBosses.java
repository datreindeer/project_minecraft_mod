package com.mechanical.ritual;

import java.util.HashMap;
import java.util.Map;

import org.jspecify.annotations.Nullable;

import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.phys.Vec3;

/**
 * Each biome group's boss, the last wave of its rituals (docs/ritual-circles-plan.md "Bosses"). A real boss registers
 * itself by group key, e.g. in its class's init:
 * <pre>{@code RitualBosses.register("cold", Hoarwight::spawnForRitual);}</pre>
 * where {@code spawnForRitual(ServerLevel level, Vec3 pos, int ritualLevel, int participants)} makes the boss for that
 * level (its move set), puts it in the level at {@code pos} and returns it (or null if it could not). The altar then
 * gives it the health {@link Ritual#bossHealth}, the {@link Ritual#BOSS_TAG} and {@link Ritual#MOB_TAG} (no drops, no
 * XP: rewards come from the Ritual Cache), the boss bar (titled with its name) and its target; anything it spawns
 * inside the arena is taken in as one of the ritual's monsters. A group with no boss registered gets a
 * {@link #placeholder}: a big, named, vanilla stand-in in the group's theme, so every circle is playable now.
 */
public final class RitualBosses {
    @FunctionalInterface
    public interface BossFactory {
        @Nullable LivingEntity spawn(ServerLevel level, Vec3 pos, int ritualLevel, int participants);
    }

    private static final Map<String, BossFactory> BOSSES = new HashMap<>();

    /** The boss of the group with this key (Ritual.Group#key: cold, sand, forest, swamp, mountain, plains). */
    public static void register(String group, BossFactory factory) {
        BOSSES.put(Ritual.Group.of(group).key(), factory);
    }

    /** True if the group has its real boss (not the placeholder). */
    public static boolean registered(Ritual.Group group) {
        return BOSSES.containsKey(group.key());
    }

    static @Nullable LivingEntity spawn(ServerLevel level, Ritual.Group group, Vec3 pos, int ritualLevel, int participants) {
        BossFactory f = BOSSES.get(group.key());
        return f != null ? f.spawn(level, pos, ritualLevel, participants) : placeholder(level, group, pos);
    }

    /** shortcut: stand-in bosses, a scaled vanilla mob per group; each real boss (phase 7) replaces its group's. */
    static @Nullable LivingEntity placeholder(ServerLevel level, Ritual.Group group, Vec3 pos) {
        EntityType<? extends Mob> type = switch (group) {
            case COLD -> EntityTypes.STRAY;
            case SAND -> EntityTypes.HUSK;
            case FOREST -> EntityTypes.SPIDER;
            case SWAMP -> EntityTypes.BOGGED;
            case MOUNTAIN -> EntityTypes.VINDICATOR;
            case PLAINS -> EntityTypes.ZOMBIE;
        };
        Mob m = RitualWaves.make(level, type, pos, 1, false);
        if (m == null) return null;
        m.setItemSlot(EquipmentSlot.HEAD, new ItemStack(switch (group) {
            case COLD -> Items.CHAINMAIL_HELMET;
            case SAND, PLAINS -> Items.GOLDEN_HELMET;
            case MOUNTAIN -> Items.IRON_HELMET;
            default -> Items.LEATHER_HELMET;
        }));
        m.setCustomName(Component.translatable("gui.mechanical.ritual.placeholder." + group.key()));
        m.setCustomNameVisible(true);
        m.getAttribute(Attributes.SCALE).setBaseValue(1.6);
        return level.addFreshEntity(m) ? m : null;
    }

    private RitualBosses() {}
}
