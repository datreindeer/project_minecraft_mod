package com.mechanical.village;

import java.util.List;
import java.util.UUID;

import net.minecraft.core.HolderGetter;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.ResourceKey;
import net.minecraft.world.item.DyeColor;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.block.entity.BannerPattern;
import net.minecraft.world.level.block.entity.BannerPatternLayers;
import net.minecraft.world.level.block.entity.BannerPatterns;

/**
 * A town's arms (docs/villages-plan.md): a field of one colour and a charge of one metal, as heraldry has it (colour on
 * metal, never colour on colour), fixed by the town's id. The guards wear them on their tabards, the mayor on his cape, the
 * towers and the gate fly them as banners, and the town's people (Tribe, temperament TOWN) take its colours.
 */
public record Heraldry(DyeColor field, DyeColor metal, int charge) {
    /** Colours (gules, azure, vert, sable, purpure, tenné) and metals (or, argent). */
    static final DyeColor[] FIELDS = {DyeColor.RED, DyeColor.BLUE, DyeColor.GREEN, DyeColor.BLACK, DyeColor.PURPLE, DyeColor.ORANGE};
    static final DyeColor[] METALS = {DyeColor.YELLOW, DyeColor.WHITE};
    /** The charges and the banner pattern that draws each: cross, saltire, fleur-de-lis, roundel, lozenge, chevron, bend, pale. */
    public static final String[] CHARGES = {"cross", "saltire", "fleur", "roundel", "lozenge", "chevron", "bend", "pale"};
    static final List<ResourceKey<BannerPattern>> PATTERNS = List.of(BannerPatterns.STRAIGHT_CROSS, BannerPatterns.CROSS, BannerPatterns.FLOWER,
            BannerPatterns.CIRCLE_MIDDLE, BannerPatterns.RHOMBUS_MIDDLE, BannerPatterns.TRIANGLE_BOTTOM, BannerPatterns.STRIPE_DOWNRIGHT,
            BannerPatterns.STRIPE_CENTER);
    /** Arms for places that are not a town (the sample command before it has an id): red, a gold cross. */
    public static final Heraldry DEFAULT = new Heraldry(DyeColor.RED, DyeColor.YELLOW, 0);

    private static final String[] FIELD_NAMES = {"Gules", "Azure", "Vert", "Sable", "Purpure", "Tenné"};
    private static final String[] CHARGE_NAMES = {"a cross", "a saltire", "a fleur-de-lis", "a roundel", "a lozenge", "a chevron", "a bend", "a pale"};

    /** The arms in the herald's words, e.g. "Azure, a fleur-de-lis Or". */
    public String blazon() {
        int f = java.util.Arrays.asList(FIELDS).indexOf(field);
        return FIELD_NAMES[Math.max(0, f)] + ", " + CHARGE_NAMES[charge] + " " + (metal == DyeColor.YELLOW ? "Or" : "Argent");
    }

    public static Heraldry of(UUID town) {
        java.util.SplittableRandom r = new java.util.SplittableRandom(town.getLeastSignificantBits() * 0x9E3779B97F4A7C15L ^ town.getMostSignificantBits());
        return new Heraldry(FIELDS[r.nextInt(FIELDS.length)], METALS[r.nextInt(METALS.length)], r.nextInt(CHARGES.length));
    }

    /** Packed for an entity's synced data (and back): -1 is "not known yet". */
    public int pack() {
        return field.getId() | metal.getId() << 4 | charge << 8;
    }

    public static Heraldry unpack(int packed) {
        return packed < 0 ? null : new Heraldry(DyeColor.byId(packed & 15), DyeColor.byId(packed >> 4 & 15), packed >> 8 & 15);
    }

    public int fieldRgb() {
        return field.getTextureDiffuseColor();
    }

    public int metalRgb() {
        return metal == DyeColor.YELLOW ? 0xFFE0B44A : 0xFFEDEDE6; // gold, silver: brighter than the dyes
    }

    public ResourceKey<BannerPattern> pattern() {
        return PATTERNS.get(charge);
    }

    /** The town's banner: the field, the charge in the metal, a narrow border in the metal. */
    public BannerPatternLayers layers(HolderLookup.Provider registries) {
        HolderGetter<BannerPattern> patterns = registries.lookupOrThrow(Registries.BANNER_PATTERN);
        BannerPatternLayers.Builder b = new BannerPatternLayers.Builder();
        b.addIfRegistered(patterns, pattern(), metal);
        b.addIfRegistered(patterns, BannerPatterns.BORDER, metal);
        return b.build();
    }

    public ItemStack banner(HolderLookup.Provider registries, Component name) {
        ItemStack stack = new ItemStack(Items.BANNER.pick(field));
        stack.set(DataComponents.BANNER_PATTERNS, layers(registries));
        if (name != null) stack.set(DataComponents.ITEM_NAME, name);
        return stack;
    }
}
