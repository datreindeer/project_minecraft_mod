package com.mechanical.people;

import static com.mechanical.Mechanical.ITEMS;

import java.util.List;

import net.minecraft.world.item.Item;
import net.minecraft.world.item.Rarity;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The magic goods (docs/caplings-and-wizards-plan.md phase 5, docs/wizard-quest-plan.md): raw dusts and shards, four gems,
 * four runes and the Runed Core. Plain items
 * for now, sold by the Wizards (Wizard.sells) and kept for the magic to come. Art, models and lang: scripts/gen_magic_goods.py.
 */
public final class MagicGoods {
    /** Butchered from Endermen (Butchery); the Superior kind comes from the Ember Enderman (docs/wizard-quest-plan.md, phase 3). */
    public static final DeferredItem<Item> ARCANE_DUST = ITEMS.registerSimpleItem("arcane_dust", p -> p.rarity(Rarity.UNCOMMON));
    public static final DeferredItem<Item> SUPERIOR_ARCANE_DUST = ITEMS.registerSimpleItem("superior_arcane_dust", p -> p.rarity(Rarity.RARE));
    public static final DeferredItem<Item> STARFALL_SHARD = ITEMS.registerSimpleItem("starfall_shard", p -> p.rarity(Rarity.UNCOMMON));

    /** Butchered from the Ember Enderman (folklore.EmberEnderman); cut on the Lapidary Wheel, with no grit, into the Seer's Eye. */
    public static final DeferredItem<Item> UNCUT_SEERS_EYE = gem("uncut_seers_eye");
    public static final DeferredItem<Item> SEERS_EYE = gem("seers_eye");
    public static final DeferredItem<Item> EMBERHEART = gem("emberheart");
    public static final DeferredItem<Item> DAWNSTONE = gem("dawnstone");
    public static final DeferredItem<Item> NIGHTGLASS = gem("nightglass");

    public static final DeferredItem<Item> RUNE_OF_FLAME = rune("rune_of_flame");
    public static final DeferredItem<Item> RUNE_OF_FROST = rune("rune_of_frost");
    public static final DeferredItem<Item> RUNE_OF_LIGHT = rune("rune_of_light");
    public static final DeferredItem<Item> RUNE_OF_WARD = rune("rune_of_ward");

    /** A Runed Shard bound with both dusts (crafting table): the Order's fourth task, and later magic. */
    public static final DeferredItem<Item> RUNED_CORE = ITEMS.registerSimpleItem("runed_core", p -> p.rarity(Rarity.EPIC));

    public static final List<DeferredItem<Item>> GEMS = List.of(SEERS_EYE, EMBERHEART, DAWNSTONE, NIGHTGLASS);
    public static final List<DeferredItem<Item>> RUNES = List.of(RUNE_OF_FLAME, RUNE_OF_FROST, RUNE_OF_LIGHT, RUNE_OF_WARD);

    private static DeferredItem<Item> gem(String name) {
        return ITEMS.registerSimpleItem(name, p -> p.rarity(Rarity.RARE));
    }

    private static DeferredItem<Item> rune(String name) {
        return ITEMS.registerSimpleItem(name, p -> p.stacksTo(16).rarity(Rarity.RARE));
    }

    static void init() {}

    private MagicGoods() {}
}
