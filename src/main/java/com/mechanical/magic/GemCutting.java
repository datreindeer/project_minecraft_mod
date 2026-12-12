package com.mechanical.magic;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.people.MagicGoods;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;

/**
 * What the Gem Cutter's benches do (docs/staff-crafting-plan.md, "Gem Cutter's Bench"). Pure: a gem, a dust, the bench and the
 * MAGIC level give a {@link Job}, or nothing. Cut -> Flawless is a chance (the dust is spent either way, the gem only on success);
 * the Arcane bench's magic chisel turns a rough magic gem into a cut one for certain, from MAGIC 25, and a rune there gives a
 * cut gem the rune's element ({@link #attune}).
 */
public final class GemCutting {
    public enum Kind { FLAWLESS, MAGIC_CUT, ATTUNE }

    /** What the bench would do: the item it gives, the chance in percent and the MAGIC level it asks for (0: none). */
    public record Job(Kind kind, Item out, double chance, int needs) {}

    /** Chance (%) of a flawless cut by tier 1-4. */
    private static final double[] BASE = {50, 35, 20, 10};
    public static final int MAX_CHANCE = 90, MAGIC_CUT_LEVEL = 25, ATTUNE_LEVEL = 25, NOVICE_MAX_TIER = 2;
    public static final int XP_FLAWLESS = 40, XP_FAIL = 10, XP_MAGIC_CUT = 60, XP_ATTUNE = 30;
    private static final String[] RIFT = {"bleedstone", "duskglass", "grave_onyx", "eyestone"};

    /** Tier chance x dust; the Novice bench halves it and ignores MAGIC, the Arcane one adds level/4 points, at most 90. */
    public static double chance(int tier, double dust, boolean arcane, int level) {
        double base = BASE[tier - 1] * dust;
        return arcane ? Math.min(MAX_CHANCE, base + level / 4.0) : base / 2;
    }

    /** The cut gem a rough (or uncut) magic gem becomes at the magic chisel, or null. */
    public static @Nullable Item magicCut(Item rough) {
        if (rough == MagicGoods.UNCUT_SEERS_EYE.get()) return MagicGoods.SEERS_EYE.get();
        Identifier id = BuiltInRegistries.ITEM.getKey(rough);
        if (!id.getNamespace().equals(Mechanical.MODID) || !id.getPath().startsWith("rough_")) return null;
        String name = id.getPath().substring("rough_".length());
        for (String rift : RIFT)
            if (rift.equals(name)) return BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, name));
        return null;
    }

    /** The job for these inputs, or null when the bench can do nothing with them. */
    public static @Nullable Job job(boolean arcane, Item gem, Item dust, int level) {
        double d = StaffStats.dust(dust);
        if (d <= 0) return null;
        Item cut = arcane ? magicCut(gem) : null;
        if (cut != null) return new Job(Kind.MAGIC_CUT, cut, 100, MAGIC_CUT_LEVEL);
        StaffStats.Gem row = StaffStats.row(gem);
        Item flawless = StaffStats.flawlessOf(gem);
        if (row == null || flawless == null || !arcane && (row.magic() || row.tier() > NOVICE_MAX_TIER)) return null;
        return new Job(Kind.FLAWLESS, flawless, chance(row.tier(), d, arcane, level), 0);
    }

    /**
     * A cut or flawless gem of tier 1-4 and a rune: the gem's primary element becomes that of the rune's spell, for certain. Null for
     * anything else, for a gem that has that element already, for magic gems and Wizard stones (theirs is rarer than a rune's), and for a Rune of Mind (Mind staffs need an Eyestone).
     */
    public static @Nullable Job attune(ItemStack gem, Item rune) {
        StaffStats.Gem row = StaffStats.gem(gem.getItem());
        Runes.Rune r = Runes.of(rune);
        if (row == null || r == null || r.spell().element() == Element.MIND || r.spell().element() == gem.getOrDefault(Staffs.GEM_ATTUNEMENT.get(), row.element())) return null;
        return new Job(Kind.ATTUNE, gem.getItem(), 100, ATTUNE_LEVEL);
    }

    private GemCutting() {}
}
