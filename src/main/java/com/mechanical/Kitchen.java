package com.mechanical;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.tags.TagKey;
import net.minecraft.world.effect.MobEffect;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.entity.BlockEntityType;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredRegister;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Dishes and cookware per age (docs/flora-and-food-plan.md, section 6). Each age's cookware opens its dishes:
 * Stone Age the Clay Cooking Pot ({@link ClayPotBlock}, in the embers of a campfire) and the campfire; Bronze Age the
 * Bronze Kettle (Kettle), the Bronze Griddle and the Bronze Ladle; Iron Age the Iron Cauldron (hung in the tripod over a
 * Fire Pit), the Iron Skillet, the Fermenting Barrel and the Cheese Press ({@link CookwareBlock}), and sea salt from a
 * {@link SaltPanBlock}; Steel Age (phase 6) the Steel Pan, the Mortar and Pestle and the Sieve (worked by hand: each
 * empty-hand click grinds or shakes, {@link CookwareBlock.Kind#clicks}) and the Steel Knife Set. The Eastern Caravan's
 * spices (pepper, cinnamon, ginger, saffron) are ground into blends that the steel dishes want. A dish is a fixed set of ingredients in one kind of cookware ({@link #DISHES}); twice the set
 * makes twice the dish. A pot dish needs at least its tier of pot (clay 0, bronze 1, iron 2), so the kettle and the
 * cauldron also cook the clay pot's dishes. Data: scripts/gen_herbs.py, models scripts/herbs_cookware.py, textures
 * scripts/gen_cookware_textures.py.
 */
@EventBusSubscriber(modid = MODID)
public final class Kitchen {
    /** Which cookware a dish is made in. */
    public enum Tool { POT, PAN, BARREL, PRESS, MORTAR, SIEVE }

    /** Cook times in ticks: pans on a lit campfire, the barrel and press with no fire at all. */
    public static final int PAN_TIME = 600, PAN_BURN = 1200, BARREL_TIME = 12000, PRESS_TIME = 9600;

    // ---- cookware ----
    public static final DeferredBlock<ClayPotBlock> CLAY_COOKING_POT = BLOCKS.registerBlock("clay_cooking_pot", ClayPotBlock::new, p -> p
            .mapColor(MapColor.TERRACOTTA_ORANGE).strength(0.8F).sound(SoundType.DECORATED_POT).noOcclusion().pushReaction(PushReaction.POPPED));
    public static final DeferredItem<BlockItem> CLAY_COOKING_POT_ITEM = ITEMS.registerSimpleBlockItem("clay_cooking_pot", CLAY_COOKING_POT);
    public static final DeferredItem<Item> UNFIRED_CLAY_COOKING_POT = ITEMS.registerSimpleItem("unfired_clay_cooking_pot");
    public static final DeferredItem<Item> IRON_CAULDRON = ITEMS.registerSimpleItem("iron_cauldron", p -> p.stacksTo(1));
    public static final DeferredItem<Item> BRONZE_LADLE = ITEMS.registerSimpleItem("bronze_ladle", p -> p.durability(250));

    public static final DeferredBlock<CookwareBlock> BRONZE_GRIDDLE = cookware("bronze_griddle", CookwareBlock.Kind.GRIDDLE, MapColor.COLOR_ORANGE, SoundType.COPPER);
    public static final DeferredBlock<CookwareBlock> IRON_SKILLET = cookware("iron_skillet", CookwareBlock.Kind.SKILLET, MapColor.COLOR_BLACK, SoundType.IRON);
    public static final DeferredBlock<CookwareBlock> FERMENTING_BARREL = cookware("fermenting_barrel", CookwareBlock.Kind.BARREL, MapColor.WOOD, SoundType.WOOD);
    public static final DeferredBlock<CookwareBlock> CHEESE_PRESS = cookware("cheese_press", CookwareBlock.Kind.PRESS, MapColor.WOOD, SoundType.WOOD);
    public static final DeferredBlock<CookwareBlock> STEEL_PAN = cookware("steel_pan", CookwareBlock.Kind.STEEL_PAN, MapColor.METAL, SoundType.IRON);
    public static final DeferredBlock<CookwareBlock> MORTAR_AND_PESTLE = cookware("mortar_and_pestle", CookwareBlock.Kind.MORTAR, MapColor.QUARTZ, SoundType.STONE);
    public static final DeferredBlock<CookwareBlock> SIEVE = cookware("sieve", CookwareBlock.Kind.SIEVE, MapColor.WOOD, SoundType.WOOD);
    public static final Supplier<BlockEntityType<CookwareBlockEntity>> COOKWARE_ENTITY = Mechanical.BLOCK_ENTITIES.register("cookware",
            () -> new BlockEntityType<>(CookwareBlockEntity::new, BRONZE_GRIDDLE.get(), IRON_SKILLET.get(), FERMENTING_BARREL.get(), CHEESE_PRESS.get(),
                    STEEL_PAN.get(), MORTAR_AND_PESTLE.get(), SIEVE.get()));
    /** Steel Age butchering: a roll of fine knives that gets more out of every carcass than a single steel knife. */
    public static final DeferredItem<KnifeItem> STEEL_KNIFE_SET = ITEMS.registerItem("steel_knife_set", p -> new KnifeItem(p, 2.8F, 2.0F, KnifeItem.IRON),
            p -> p.sword(Smithing.STEEL, 1.5F, -2.0F));

    public static final DeferredBlock<SaltPanBlock> SALT_PAN = BLOCKS.registerBlock("salt_pan", SaltPanBlock::new, p -> p
            .mapColor(MapColor.TERRACOTTA_ORANGE).strength(1.0F).sound(SoundType.DECORATED_POT).noOcclusion().randomTicks());
    public static final DeferredItem<BlockItem> SALT_PAN_ITEM = ITEMS.registerSimpleBlockItem("salt_pan", SALT_PAN);

    private static DeferredBlock<CookwareBlock> cookware(String name, CookwareBlock.Kind kind, MapColor colour, SoundType sound) {
        DeferredBlock<CookwareBlock> block = BLOCKS.registerBlock(name, p -> CookwareBlock.create(kind, p),
                p -> p.mapColor(colour).strength(kind.fire ? 1.5F : 2.0F).sound(sound).noOcclusion());
        ITEMS.registerSimpleBlockItem(name, block);
        return block;
    }

    // ---- dishes ----
    private static DeferredItem<Item> bowl(String name, int nutrition) {
        return ITEMS.registerSimpleItem(name, p -> p.stacksTo(1).food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(0.6F).build())
                .usingConvertsTo(Items.BOWL));
    }

    private static DeferredItem<Item> dish(String name, int nutrition) {
        return ITEMS.registerSimpleItem(name, p -> p.food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(0.6F).build()));
    }

    /** Drunk, not eaten (cider, ale, juice); the effects, if any, when it is finished. */
    private static DeferredItem<Item> drink(String name, int nutrition, MobEffectInstance... effects) {
        return ITEMS.registerSimpleItem(name, p -> {
            var use = Consumables.defaultDrink();
            if (effects.length > 0) use.onConsume(new ApplyStatusEffectsConsumeEffect(List.of(effects)));
            return p.stacksTo(16).food(new FoodProperties.Builder().nutrition(nutrition).saturationModifier(0.3F).build(), use.build());
        });
    }

    // Stone Age (Clay Cooking Pot, campfire)
    public static final DeferredItem<Item> NETTLE_SOUP = bowl("nettle_soup", 4);
    public static final DeferredItem<Item> ROOT_POTTAGE = bowl("root_pottage", 5);
    public static final DeferredItem<Item> BERRY_MASH = bowl("berry_mash", 4);
    public static final DeferredItem<Item> HERBAL_TEA = bowl("herbal_tea", 1);
    public static final DeferredItem<Item> HERB_STUFFED_FISH = ITEMS.registerSimpleItem("herb_stuffed_fish");
    public static final DeferredItem<Item> HERB_ROASTED_FISH = dish("herb_roasted_fish", 7);
    // Bronze Age (Bronze Kettle, Bronze Griddle)
    public static final DeferredItem<Item> PEA_SOUP = bowl("pea_soup", 6);
    public static final DeferredItem<Item> ONION_GARLIC_STEW = bowl("onion_garlic_stew", 8);
    public static final DeferredItem<Item> SPICED_PORRIDGE = bowl("spiced_porridge", 7);
    public static final DeferredItem<Item> TEA = bowl("tea", 1);
    public static final DeferredItem<Item> ELDERBERRY_SYRUP = dish("elderberry_syrup", 3);
    public static final DeferredItem<Item> SLOE_JAM = dish("sloe_jam", 3);
    public static final DeferredItem<Item> FLATBREAD = dish("flatbread", 4);
    /** Oats baked flat on the griddle with a little honey: the old oatcake of the cool wet lands. */
    public static final DeferredItem<Item> OATCAKES = dish("oatcakes", 4);
    public static final DeferredItem<Item> RAW_HONEY_CAKE = ITEMS.registerSimpleItem("raw_honey_cake");
    public static final DeferredItem<Item> HONEY_CAKE = dish("honey_cake", 5);
    // Iron Age (Iron Cauldron, Iron Skillet, Fermenting Barrel, Cheese Press)
    public static final DeferredItem<Item> CABBAGE_SOUP = bowl("cabbage_soup", 9);
    public static final DeferredItem<Item> VEGETABLE_POTTAGE = bowl("vegetable_pottage", 8);
    public static final DeferredItem<Item> FRIED_EGGS_AND_ONION = dish("fried_eggs_and_onion", 8);
    public static final DeferredItem<Item> RAW_SAUSAGE = ITEMS.registerSimpleItem("raw_sausage");
    public static final DeferredItem<Item> SAUSAGE = dish("sausage", 6);
    public static final DeferredItem<Item> SAUERKRAUT = dish("sauerkraut", 3);
    public static final DeferredItem<Item> CHEESE = dish("cheese", 4);
    public static final DeferredItem<Item> ROAST_WITH_HERBS = dish("roast_with_herbs", 10);
    public static final DeferredItem<Item> CIDER = drink("cider", 3);
    public static final DeferredItem<Item> ALE = drink("ale", 4);
    /** Pies: raw (crafted) and baked in the Clay Kiln (KilnBlockEntity.RECIPES), one per fruit of the fruit trees. */
    public static final List<String> PIE_FRUITS = List.of("apple", "plum", "rowan", "bird_cherry", "pear", "peach");
    public static final Map<String, DeferredItem<Item>> RAW_PIES = new LinkedHashMap<>(), PIES = new LinkedHashMap<>();
    static {
        for (String f : PIE_FRUITS) {
            RAW_PIES.put(f, ITEMS.registerSimpleItem("raw_" + f + "_pie"));
            PIES.put(f, dish(f + "_pie", 8));
        }
    }
    // Steel Age (Mortar and Pestle, Sieve, Steel Pan): the caravan's spices ground into blends
    public static final DeferredItem<Item> KITCHEN_PEPPER = ITEMS.registerSimpleItem("kitchen_pepper");
    public static final DeferredItem<Item> SWEET_SPICE = ITEMS.registerSimpleItem("sweet_spice");
    public static final DeferredItem<Item> GOLDEN_SPICE = ITEMS.registerSimpleItem("golden_spice");
    public static final DeferredItem<Item> PICKLING_SPICE = ITEMS.registerSimpleItem("pickling_spice");
    public static final DeferredItem<Item> HERB_SALT = ITEMS.registerSimpleItem("herb_salt");
    public static final DeferredItem<Item> FINE_FLOUR = ITEMS.registerSimpleItem("fine_flour");
    public static final DeferredItem<Item> SEA_BUCKTHORN_JUICE = drink("sea_buckthorn_juice", 2, new MobEffectInstance(MobEffects.REGENERATION, 100, 0));
    public static final DeferredItem<Item> SAFFRON_RICE = dish("saffron_rice", 10);
    public static final DeferredItem<Item> PEPPERED_STEAK = dish("peppered_steak", 10);
    public static final DeferredItem<Item> SPICED_PILAF = bowl("spiced_pilaf", 11);
    public static final DeferredItem<Item> PICKLED_VEGETABLES = dish("pickled_vegetables", 4);
    public static final DeferredItem<Item> RAW_GINGERBREAD = ITEMS.registerSimpleItem("raw_gingerbread");
    public static final DeferredItem<Item> GINGERBREAD = dish("gingerbread", 6);
    // flora leftovers (flora3): oils from the Cheese Press, frying with them (or lard), bitter orange marmalade, pickled olives
    public static final DeferredItem<Item> OLIVE_OIL = ITEMS.registerSimpleItem("olive_oil");
    public static final DeferredItem<Item> RAPESEED_OIL = ITEMS.registerSimpleItem("rapeseed_oil");
    public static final DeferredItem<Item> FRIED_FISH = dish("fried_fish", 7);
    public static final DeferredItem<Item> FRIED_ROOTS = dish("fried_roots", 7);
    public static final DeferredItem<Item> PICKLED_OLIVES = dish("pickled_olives", 3);
    public static final DeferredItem<Item> BITTER_ORANGE_MARMALADE = dish("bitter_orange_marmalade", 4);
    // the orchard: nut oils from the Cheese Press, preserves in the kettle and the barrel
    public static final DeferredItem<Item> WALNUT_OIL = ITEMS.registerSimpleItem("walnut_oil");
    public static final DeferredItem<Item> ALMOND_OIL = ITEMS.registerSimpleItem("almond_oil");
    public static final DeferredItem<Item> QUINCE_PASTE = dish("quince_paste", 5);
    public static final DeferredItem<Item> CHERRY_JAM = dish("cherry_jam", 4);
    public static final DeferredItem<Item> PICKLED_LEMONS = dish("pickled_lemons", 2);

    // uses for the far orchard, the newer berries and the tropics (docs/fruit-visuals-plan.md, phase 4)
    public static final DeferredItem<Item> PEMMICAN = dish("pemmican", 6);
    public static final DeferredItem<Item> FRUIT_SALAD = bowl("fruit_salad", 9);
    public static final DeferredItem<Item> HEDGEROW_JAM = dish("hedgerow_jam", 4);
    public static final DeferredItem<Item> CAROB_CAKE = dish("carob_cake", 5);
    public static final DeferredItem<Item> FIG_BREAD = dish("fig_bread", 6);
    public static final DeferredItem<Item> FRUIT_PUDDING = bowl("fruit_pudding", 8);
    public static final DeferredItem<Item> COCONUT_RICE = bowl("coconut_rice", 9);
    public static final DeferredItem<Item> FRUIT_WINE = drink("fruit_wine", 3);
    public static final DeferredItem<Item> AVOCADO_FLATBREAD = dish("avocado_flatbread", 8);

    // ---- effects: Tipsy (ale and cider) and Frost Ward (Frost Lily Tea) ----
    static final DeferredRegister<MobEffect> MOB_EFFECTS = DeferredRegister.create(Registries.MOB_EFFECT, MODID);
    /** A drink or two: a warm belly (Temperature, {@link #TIPSY_WARMTH}); from the third in a row the view sways a little (client TipsyClient). */
    public static final DeferredHolder<MobEffect, MobEffect> TIPSY = MOB_EFFECTS.register("tipsy", () -> new MobEffect(MobEffectCategory.NEUTRAL, 0xE0A040) {});
    /** Frost Lily Tea: the cold bites far less ({@link #FROST_WARD_WARMTH} of insulation) while it lasts. */
    public static final DeferredHolder<MobEffect, MobEffect> FROST_WARD = MOB_EFFECTS.register("frost_ward",
            () -> new MobEffect(MobEffectCategory.BENEFICIAL, 0xB8E8FF) {});
    public static final int TIPSY_TICKS = 2400, TIPSY_MAX = 3, TIPSY_SWAY_FROM = 2, FROST_WARD_TICKS = 12000;
    public static final float TIPSY_WARMTH = 0.1F, FROST_WARD_WARMTH = 0.5F;
    public static final DeferredItem<Item> FROST_LILY_TEA = ITEMS.registerSimpleItem("frost_lily_tea", p -> p.stacksTo(1).usingConvertsTo(Items.BOWL)
            .food(new FoodProperties.Builder().nutrition(1).saturationModifier(0.6F).alwaysEdible().build(), Consumables.defaultDrink()
                    .onConsume(new ApplyStatusEffectsConsumeEffect(new MobEffectInstance(FROST_WARD, FROST_WARD_TICKS, 0))).build()));

    /** A drink of ale or cider: Tipsy, one step stronger for every drink while it lasts (at most IV), the time starting over. */
    public static void drinkAlcohol(LivingEntity drinker) {
        MobEffectInstance now = drinker.getEffect(TIPSY);
        drinker.addEffect(new MobEffectInstance(TIPSY, TIPSY_TICKS, now == null ? 0 : Math.min(TIPSY_MAX, now.getAmplifier() + 1)));
    }

    @SubscribeEvent
    static void onDrink(LivingEntityUseItemEvent.Finish event) {
        if (!event.getEntity().level().isClientSide() && (event.getItem().is(CIDER.get()) || event.getItem().is(ALE.get()) || event.getItem().is(Vineyard.WINE.get()) || event.getItem().is(FRUIT_WINE.get()))) drinkAlcohol(event.getEntity());
    }

    // ---- recipes ----

    /** One ingredient slot: any of these item ids or #tags. */
    public record Ing(List<String> ids) {
        public boolean test(ItemStack s) {
            String id = BuiltInRegistries.ITEM.getKey(s.getItem()).toString();
            for (String i : ids) {
                if (i.startsWith("#") ? s.is(TagKey.create(Registries.ITEM, Identifier.parse(i.substring(1)))) : i.equals(id)) return true;
            }
            return false;
        }
    }

    private static Ing of(String... ids) {
        return new Ing(List.of(ids));
    }

    /** A dish: made in this cookware of at least this tier, from exactly these ingredients, giving count of result. */
    public record Dish(String name, Tool tool, int tier, List<Ing> ings, Supplier<Item> result, int count) {
        public boolean bowl() {
            return new ItemStack(result.get()).has(net.minecraft.core.component.DataComponents.USE_REMAINDER);
        }
    }

    private static final Ing ALLIUM = of("mechanical:wild_onion", "mechanical:onion", "mechanical:wild_garlic", "mechanical:garlic",
            "mechanical:wild_leek", "mechanical:leek");
    private static final Ing ROOT = of("mechanical:wild_carrot", "minecraft:carrot", "mechanical:wild_parsnip", "mechanical:parsnip",
            "mechanical:wild_turnip", "mechanical:turnip", "minecraft:beetroot");
    private static final Ing MEAT = of("#mechanical:smokable_meat");
    private static final Ing APPLE = of("mechanical:crab_apple", "minecraft:apple");
    private static final Ing HONEY = of("mechanical:wild_honey", "minecraft:honey_bottle");
    private static final Ing CHERRY = of("mechanical:sweet_cherries", "mechanical:sour_cherries");
    private static final Ing EGG = of("#mechanical:eggs");
    private static final Ing MILK = of("minecraft:milk_bucket", "mechanical:bronze_milk_bucket");
    private static final Ing HERB = of("#mechanical:culinary_herbs");
    /** Frying fat: the pressed oils, or lard as before. */
    private static final Ing FAT = of("mechanical:olive_oil", "mechanical:rapeseed_oil", "mechanical:walnut_oil", "mechanical:almond_oil", "mechanical:lard");
    private static final Ing PICKLING_VEG = of("mechanical:onion", "mechanical:wild_onion", "mechanical:turnip", "mechanical:parsnip", "minecraft:carrot",
            "minecraft:beetroot", "mechanical:cabbage", "mechanical:celery");

    /** The hedge and bush berries of a mixed jam. Never the poisonous ones (nightshade, snowberry). */
    private static final Ing HEDGE_FRUIT = of("mechanical:haws", "mechanical:saskatoon_berries", "mechanical:aronia_berries",
            "mechanical:honeyberries", "mechanical:salmonberries", "mechanical:dewberries", "mechanical:goji_berries",
            "mechanical:mahonia_berries", "mechanical:prickly_pears", "mechanical:cornelian_cherries");
    private static final Ing WINE_FRUIT = of("mechanical:damsons", "mechanical:sour_cherries", "mechanical:cornelian_cherries",
            "mechanical:saskatoon_berries", "mechanical:pineapple", "mechanical:passion_fruit");
    private static final Ing FIG = of("mechanical:figs", "mechanical:dried_figs");
    private static final Ing NUT = of("mechanical:pistachios", "mechanical:almonds", "mechanical:walnuts", "mechanical:hazelnuts");
    private static final Ing CAROB = of("mechanical:carobs");
    private static final Ing RICE = of("mechanical:rice");
    private static final Ing PUDDING_FRUIT = of("mechanical:persimmons", "mechanical:pawpaws", "mechanical:bananas");
    private static final Ing RICE_FRUIT = of("mechanical:mangoes", "mechanical:papaya", "mechanical:pineapple");

    public static final List<Dish> DISHES = List.of(
            // Stone Age: the clay pot
            new Dish("nettle_soup", Tool.POT, 0, List.of(of("mechanical:nettle_stalks"), of("mechanical:nettle_stalks"), ALLIUM), NETTLE_SOUP, 3),
            new Dish("root_pottage", Tool.POT, 0, List.of(ROOT, ROOT, ALLIUM), ROOT_POTTAGE, 3),
            new Dish("berry_mash", Tool.POT, 0, List.of(of("#mechanical:dryable_berries"), of("#mechanical:dryable_berries"),
                    of("mechanical:hazelnuts", "mechanical:beechnuts", "mechanical:walnuts", "mechanical:almonds", "mechanical:chestnuts",
                    "mechanical:pistachios")), BERRY_MASH, 2),
            new Dish("herbal_tea", Tool.POT, 0, List.of(of("mechanical:chamomile_flowers", "mechanical:mint_leaves", "mechanical:yarrow_leaves",
                    "mechanical:meadowsweet_flowers", "mechanical:haws", "mechanical:goji_berries")), HERBAL_TEA, 2),
            new Dish("frost_lily_tea", Tool.POT, 0, List.of(of("mechanical:frost_lily")), FROST_LILY_TEA, 2),
            // Bronze Age: the kettle and the griddle
            new Dish("pea_soup", Tool.POT, 1, List.of(of("mechanical:peas"), of("mechanical:peas"), of("mechanical:peas"), ALLIUM), PEA_SOUP, 4),
            new Dish("onion_garlic_stew", Tool.POT, 1, List.of(of("mechanical:onion"), of("mechanical:onion"), of("mechanical:garlic"), MEAT), ONION_GARLIC_STEW, 4),
            new Dish("spiced_porridge", Tool.POT, 1, List.of(of("#mechanical:grains"), of("#mechanical:grains"), of("mechanical:cinnamon_bark"), HONEY),
                    SPICED_PORRIDGE, 3),
            new Dish("tea", Tool.POT, 1, List.of(of("mechanical:tea_leaves")), TEA, 3),
            new Dish("elderberry_syrup", Tool.POT, 1, List.of(of("mechanical:elderberries"), of("mechanical:elderberries"), of("mechanical:elderberries"), HONEY),
                    ELDERBERRY_SYRUP, 2),
            new Dish("bitter_orange_marmalade", Tool.POT, 1, List.of(of("mechanical:bitter_oranges"), of("mechanical:bitter_oranges"),
                    of("mechanical:bitter_oranges"), HONEY), BITTER_ORANGE_MARMALADE, 2),
            new Dish("quince_paste", Tool.POT, 1, List.of(of("mechanical:quinces"), of("mechanical:quinces"), of("mechanical:quinces"), HONEY),
                    QUINCE_PASTE, 2),
            new Dish("cherry_jam", Tool.POT, 1, List.of(CHERRY, CHERRY, CHERRY, HONEY), CHERRY_JAM, 2),
            new Dish("sloe_jam", Tool.POT, 1, List.of(of("mechanical:sloes"), of("mechanical:sloes"), of("mechanical:sloes"), HONEY), SLOE_JAM, 2),
            new Dish("flatbread", Tool.PAN, 1, List.of(of("mechanical:dough")), FLATBREAD, 2),
            new Dish("oatcakes", Tool.PAN, 1, List.of(of("mechanical:oat_grain"), of("mechanical:oat_grain"), HONEY), OATCAKES, 3),
            new Dish("honey_cake", Tool.PAN, 1, List.of(of("mechanical:raw_honey_cake")), HONEY_CAKE, 1),
            new Dish("hedgerow_jam", Tool.POT, 1, List.of(HEDGE_FRUIT, HEDGE_FRUIT, HEDGE_FRUIT, HONEY), HEDGEROW_JAM, 2),
            new Dish("carob_cake", Tool.PAN, 1, List.of(of("mechanical:flour"), CAROB, CAROB, HONEY), CAROB_CAKE, 2),
            new Dish("fig_bread", Tool.PAN, 1, List.of(of("mechanical:dough"), FIG, FIG, NUT), FIG_BREAD, 2),
            // Iron Age: the cauldron, the skillet, the barrel and the press
            new Dish("cabbage_soup", Tool.POT, 2, List.of(of("mechanical:cabbage"), of("mechanical:leek"), of("mechanical:celery"), MEAT), CABBAGE_SOUP, 6),
            new Dish("vegetable_pottage", Tool.POT, 2, List.of(of("mechanical:turnip"), of("mechanical:parsnip"), of("mechanical:onion"), of("mechanical:celery")),
                    VEGETABLE_POTTAGE, 6),
            new Dish("fried_eggs_and_onion", Tool.PAN, 2, List.of(EGG, EGG, of("mechanical:onion", "mechanical:wild_onion")), FRIED_EGGS_AND_ONION, 1),
            new Dish("sausage", Tool.PAN, 2, List.of(of("mechanical:raw_sausage")), SAUSAGE, 1),
            new Dish("sauerkraut", Tool.BARREL, 2, List.of(of("mechanical:cabbage"), of("mechanical:cabbage"), of("mechanical:salt")), SAUERKRAUT, 3),
            new Dish("cheese", Tool.PRESS, 2, List.of(MILK, MILK, of("mechanical:salt")), CHEESE, 4),
            // oil: the press squeezes olives or rapeseed; fried in the skillet with oil or lard
            new Dish("olive_oil", Tool.PRESS, 2, List.of(of("mechanical:olives"), of("mechanical:olives"), of("mechanical:olives"), of("mechanical:olives")),
                    OLIVE_OIL, 1),
            new Dish("rapeseed_oil", Tool.PRESS, 2, List.of(of("mechanical:rapeseed"), of("mechanical:rapeseed"), of("mechanical:rapeseed"),
                    of("mechanical:rapeseed")), RAPESEED_OIL, 1),
            new Dish("fried_fish", Tool.PAN, 2, List.of(of("#mechanical:smokable_fish"), of("#mechanical:smokable_fish"), FAT), FRIED_FISH, 2),
            new Dish("fried_roots", Tool.PAN, 2, List.of(of("minecraft:potato", "mechanical:turnip", "mechanical:parsnip"),
                    of("minecraft:potato", "mechanical:turnip", "mechanical:parsnip"), FAT, ALLIUM), FRIED_ROOTS, 2),
            new Dish("pickled_olives", Tool.BARREL, 2, List.of(of("mechanical:olives"), of("mechanical:olives"), of("mechanical:olives"), of("mechanical:salt")),
                    PICKLED_OLIVES, 3),
            new Dish("walnut_oil", Tool.PRESS, 2, List.of(of("mechanical:walnuts"), of("mechanical:walnuts"), of("mechanical:walnuts"),
                    of("mechanical:walnuts")), WALNUT_OIL, 1),
            new Dish("almond_oil", Tool.PRESS, 2, List.of(of("mechanical:almonds"), of("mechanical:almonds"), of("mechanical:almonds"),
                    of("mechanical:almonds")), ALMOND_OIL, 1),
            new Dish("pickled_lemons", Tool.BARREL, 2, List.of(of("mechanical:lemons"), of("mechanical:lemons"), of("mechanical:lemons"), of("mechanical:salt")),
                    PICKLED_LEMONS, 3),
            new Dish("roast_with_herbs", Tool.PAN, 2, List.of(MEAT, MEAT, HERB, HERB), ROAST_WITH_HERBS, 2),
            new Dish("cider", Tool.BARREL, 2, List.of(APPLE, APPLE, APPLE, APPLE), CIDER, 3),
            // wine: wild grapes (flora 4, Vineyard)
            new Dish("wine", Tool.BARREL, 2, List.of(of("mechanical:grapes"), of("mechanical:grapes"), of("mechanical:grapes"), of("mechanical:grapes")),
                    Vineyard.WINE, 2),
            // ale: barley bittered with hops, or with bog myrtle as the old gale ale was
            new Dish("ale", Tool.BARREL, 2, List.of(of("mechanical:barley_grain"), of("mechanical:barley_grain"), of("mechanical:barley_grain"),
                    of("mechanical:hop_cones", "mechanical:bog_myrtle_leaves")), ALE, 3),
            new Dish("fruit_pudding", Tool.POT, 2, List.of(PUDDING_FRUIT, PUDDING_FRUIT, of("mechanical:flour"), EGG), FRUIT_PUDDING, 4),
            new Dish("coconut_rice", Tool.POT, 2, List.of(RICE, RICE, of("mechanical:coconut"), RICE_FRUIT), COCONUT_RICE, 3),
            new Dish("fruit_wine", Tool.BARREL, 2, List.of(WINE_FRUIT, WINE_FRUIT, WINE_FRUIT, WINE_FRUIT), FRUIT_WINE, 2),
            new Dish("avocado_flatbread", Tool.MORTAR, 3, List.of(of("mechanical:flatbread"), of("mechanical:avocados"), of("mechanical:avocados"),
                    of("mechanical:limes", "mechanical:lemons")), AVOCADO_FLATBREAD, 2),
            // Steel Age: blends in the mortar (the caravan's spices; Herb Salt from what grows here)
            new Dish("kitchen_pepper", Tool.MORTAR, 3, List.of(of("mechanical:black_pepper"), of("mechanical:ginger_root"), of("mechanical:cinnamon_bark")),
                    KITCHEN_PEPPER, 3),
            new Dish("sweet_spice", Tool.MORTAR, 3, List.of(of("mechanical:cinnamon_bark"), of("mechanical:cinnamon_bark"), of("mechanical:ginger_root")),
                    SWEET_SPICE, 3),
            new Dish("golden_spice", Tool.MORTAR, 3, List.of(of("mechanical:saffron"), of("mechanical:black_pepper"), of("mechanical:mustard_seeds")),
                    GOLDEN_SPICE, 3),
            new Dish("pickling_spice", Tool.MORTAR, 3, List.of(of("mechanical:mustard_seeds"), of("mechanical:dill_seeds", "mechanical:dill"),
                    of("mechanical:black_pepper")), PICKLING_SPICE, 3),
            new Dish("herb_salt", Tool.MORTAR, 3, List.of(of("mechanical:salt"), HERB, HERB), HERB_SALT, 2),
            // the sieve
            new Dish("fine_flour", Tool.SIEVE, 3, List.of(of("mechanical:flour")), FINE_FLOUR, 1),
            new Dish("sea_buckthorn_juice", Tool.SIEVE, 3, List.of(of("mechanical:sea_buckthorn_berries"), of("mechanical:sea_buckthorn_berries"),
                    of("mechanical:sea_buckthorn_berries"), HONEY), SEA_BUCKTHORN_JUICE, 2),
            // the steel pan, and the iron cauldron cooking with the blends
            new Dish("saffron_rice", Tool.PAN, 3, List.of(of("mechanical:rice"), of("mechanical:rice"), of("mechanical:golden_spice"), ALLIUM), SAFFRON_RICE, 2),
            new Dish("peppered_steak", Tool.PAN, 3, List.of(MEAT, MEAT, of("mechanical:kitchen_pepper")), PEPPERED_STEAK, 2),
            new Dish("spiced_pilaf", Tool.POT, 2, List.of(of("mechanical:rice"), of("mechanical:rice"), of("mechanical:kitchen_pepper"), MEAT, ALLIUM),
                    SPICED_PILAF, 5),
            new Dish("pickled_vegetables", Tool.BARREL, 2, List.of(PICKLING_VEG, PICKLING_VEG, PICKLING_VEG, of("mechanical:pickling_spice"),
                    of("mechanical:salt")), PICKLED_VEGETABLES, 5));

    /** A dish found in a pot or pan: {@code times} sets of its ingredients. */
    public record Match(Dish dish, int times) {
        public int count() {
            return dish.count() * times;
        }
    }

    /** The dish these contents make in this cookware of this tier, or null. Every item must belong to the dish. */
    public static @Nullable Match match(Tool tool, int tier, List<ItemStack> contents) {
        if (contents.isEmpty()) return null;
        for (Dish d : DISHES) {
            if (d.tool() != tool || d.tier() > tier || contents.size() % d.ings().size() != 0) continue;
            int times = contents.size() / d.ings().size();
            if (assign(d.ings(), contents, 0, new int[d.ings().size()], times)) return new Match(d, times);
        }
        return null;
    }

    /** Backtracking: can contents[i..] each take a slot that still has room (each slot takes {@code times} items)? */
    private static boolean assign(List<Ing> ings, List<ItemStack> contents, int i, int[] used, int times) {
        if (i == contents.size()) return true;
        for (int k = 0; k < ings.size(); k++) {
            if (used[k] < times && ings.get(k).test(contents.get(i))) {
                used[k]++;
                if (assign(ings, contents, i + 1, used, times)) return true;
                used[k]--;
            }
        }
        return false;
    }

    /** Could this item be part of any dish of this cookware and tier (so it may go in)? */
    public static boolean isIngredient(Tool tool, int tier, ItemStack s) {
        for (Dish d : DISHES) {
            if (d.tool() == tool && d.tier() <= tier) for (Ing i : d.ings()) if (i.test(s)) return true;
        }
        return false;
    }

    /** Pot tier of a vessel hung in a tripod or sitting in the embers: clay 0, bronze 1, iron 2. */
    public static int potTier(ItemStack vessel) {
        if (vessel.is(CLAY_COOKING_POT_ITEM.get())) return 0;
        if (vessel.is(IRON_CAULDRON.get())) return 2;
        return 1;
    }

    /** The results of a match, in stacks. */
    public static List<ItemStack> results(Match m) {
        List<ItemStack> out = new ArrayList<>();
        Item item = m.dish().result().get();
        for (int n = m.count(); n > 0; ) {
            int k = Math.min(n, item.getDefaultMaxStackSize());
            out.add(new ItemStack(item, k));
            n -= k;
        }
        return out;
    }

    public static void init(net.neoforged.bus.api.IEventBus modEventBus) {
        MOB_EFFECTS.register(modEventBus);
    }

    private Kitchen() {}
}
