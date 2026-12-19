package com.mechanical.ritual;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;

import com.mechanical.people.ExperienceScrolls;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;

/**
 * What each survivor of a won ritual finds in his Ritual Cache (docs/ritual-circles-plan.md "Materials per level"):
 * always an Experience Scroll (Greater from Level III, Superior on V), gems (rough on I-III, Flawless on IV-V, a magic
 * gem now and then on V), the level's metals and one material of the circle's biome group. Rolled here in Java, not in
 * loot tables: the tables below are the tuning knobs. Uniques and boss materials come later through {@link #extraRolls}.
 */
public final class RitualRewards {
    /** Rough gems by Mohs tier (data/mechanical/tags/item/gem_hardness), Rift gems left out; tier 4 only comes Flawless. */
    static final String[][] GEMS = {
            {"opal", "turquoise", "amber", "fluorite", "celestine", "moonstone"},
            {"jade", "peridot", "clear_quartz", "rose_quartz", "citrine", "smoky_quartz", "agate", "jasper", "carnelian", "chalcedony",
                    "bloodstone", "amethyst"},
            {"garnet", "topaz", "aquamarine", "tourmaline", "emerald"},
            {"ruby", "sapphire"}};
    static final String[] MAGIC_GEMS = {"seers_eye", "emberheart", "dawnstone", "nightglass", "starfall_shard"};

    /** A stack of {@code min}-{@code max} of an item, given as "mechanical:" path or "minecraft:..." id. */
    record Roll(String id, int min, int max) {
        ItemStack make(RandomSource random) {
            return new ItemStack(item(id), min + random.nextInt(max - min + 1));
        }
    }

    private static Roll r(String id, int min, int max) {
        return new Roll(id, min, max);
    }

    /** Metals per level (index 0 = Level I). */
    static final List<List<Roll>> METALS = List.of(
            List.of(r("tin_ingot", 1, 2), r("tin_nugget", 3, 6), r("lead_ingot", 1, 2), r("lead_nugget", 3, 6)),
            List.of(r("bronze_ingot", 1, 3), r("bronze_nugget", 3, 6), r("silver_ingot", 1, 2), r("silver_nugget", 2, 5)),
            List.of(r("silver_ingot", 1, 2), r("electrum_ingot", 1, 2), r("electrum_nugget", 2, 4), r("wrought_iron_ingot", 2, 3)),
            List.of(r("wrought_iron_ingot", 2, 4), r("steel_ingot", 1, 2)),
            List.of(r("steel_ingot", 2, 4)));

    /** Each group's theme: one of these per cache, a little more on higher levels. */
    static final Map<Ritual.Group, List<Roll>> THEME = Map.of(
            Ritual.Group.COLD, List.of(r("arctic_fox_fur", 1, 2), r("ermine_fur", 1, 2), r("polar_bear_pelt", 1, 1)),
            Ritual.Group.SAND, List.of(r("salt", 3, 6), r("fennec_pelt", 1, 2), r("fulgurite", 1, 1)),
            Ritual.Group.FOREST, List.of(r("pine_resin", 2, 4), r("oak_bark", 2, 4), r("ancient_amber", 1, 1)),
            Ritual.Group.SWAMP, List.of(r("dried_peat", 3, 6), r("raw_bog_iron", 2, 4)),
            Ritual.Group.MOUNTAIN, List.of(r("slate", 4, 8), r("minecraft:raw_iron", 2, 4)),
            Ritual.Group.PLAINS, List.of(r("chalk", 3, 6), r("minecraft:flint", 3, 6)));

    /** Later rolls (the ritual-items branch: uniques, boss materials, trophies) add their stacks to {@code into}. */
    @FunctionalInterface
    public interface ExtraRoll {
        void roll(ServerLevel level, ServerPlayer player, int ritualLevel, Ritual.Group group, RandomSource random, List<ItemStack> into);
    }

    public static final List<ExtraRoll> extraRolls = new ArrayList<>();

    static Item item(String id) {
        return BuiltInRegistries.ITEM.getValue(id.contains(":") ? Identifier.parse(id) : Identifier.fromNamespaceAndPath(MODID, id));
    }

    /** The cache of one survivor of a level {@code level} ritual of this group. */
    public static List<ItemStack> roll(ServerLevel world, ServerPlayer player, int level, Ritual.Group group, RandomSource random) {
        List<ItemStack> out = roll(level, group, random);
        for (ExtraRoll extra : extraRolls) extra.roll(world, player, level, group, random, out);
        out.removeIf(ItemStack::isEmpty);
        return out;
    }

    static List<ItemStack> roll(int level, Ritual.Group group, RandomSource random) {
        List<ItemStack> out = new ArrayList<>();
        out.add(new ItemStack(level >= 5 ? ExperienceScrolls.SUPERIOR.get() : level >= 3 ? ExperienceScrolls.GREATER.get() : ExperienceScrolls.SCROLL.get()));
        switch (level) {
            case 1 -> gems(out, random, 1, 2 + random.nextInt(2), false);
            case 2 -> {
                gems(out, random, 1, 2, false);
                gems(out, random, 2, 1 + random.nextInt(2), false);
            }
            case 3 -> {
                gems(out, random, 2, 2 + random.nextInt(2), false);
                gems(out, random, 3, 1, false);
            }
            case 4 -> {
                gems(out, random, 3, 2, true);
                if (random.nextFloat() < 0.15F) gems(out, random, 4, 1, true);
            }
            default -> {
                gems(out, random, 3, 1 + random.nextInt(2), true);
                gems(out, random, 4, 1, true);
                if (random.nextFloat() < 0.2F) out.add(new ItemStack(item(MAGIC_GEMS[random.nextInt(MAGIC_GEMS.length)])));
            }
        }
        for (Roll metal : METALS.get(level - 1)) out.add(metal.make(random));
        List<Roll> theme = THEME.get(group);
        ItemStack t = theme.get(random.nextInt(theme.size())).make(random);
        t.setCount(Math.min(t.getMaxStackSize(), t.getCount() + (level - 1) / 2));
        out.add(t);
        return out;
    }

    private static void gems(List<ItemStack> out, RandomSource random, int tier, int n, boolean flawless) {
        String[] names = GEMS[tier - 1];
        for (int i = 0; i < n; i++) {
            ItemStack gem = new ItemStack(item((flawless ? "flawless_" : "rough_") + names[random.nextInt(names.length)]));
            // two of the same gem stack together
            ItemStack same = out.stream().filter(s -> ItemStack.isSameItemSameComponents(s, gem)).findFirst().orElse(null);
            if (same != null) same.grow(1);
            else out.add(gem);
        }
    }

    /** Every id in the tables (for the gametest: none may be missing). */
    static List<String> allIds() {
        List<String> ids = new ArrayList<>();
        for (String[] tier : GEMS) for (String g : tier) {
            ids.add("flawless_" + g);
            if (tier != GEMS[3]) ids.add("rough_" + g);
        }
        ids.addAll(List.of(MAGIC_GEMS));
        METALS.forEach(l -> l.forEach(roll -> ids.add(roll.id)));
        THEME.values().forEach(l -> l.forEach(roll -> ids.add(roll.id)));
        return ids;
    }

    static boolean exists(String id) {
        return item(id) != Items.AIR;
    }

    private RitualRewards() {}
}
