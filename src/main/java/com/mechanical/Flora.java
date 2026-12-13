package com.mechanical;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;

import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.DustParticleOptions;
import net.minecraft.core.particles.ParticleOptions;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.food.FoodProperties;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.component.Consumable;
import net.minecraft.world.item.component.Consumables;
import net.minecraft.world.item.consume_effects.ApplyStatusEffectsConsumeEffect;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.DoorBlock;
import net.minecraft.world.level.block.TrapDoorBlock;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * Flora phase 1 (docs/flora-and-food-plan.md): wild flowers for the sparse biomes, two magic ones, and thorny berry
 * bushes that grow into thickets. Blocks in {@link WildFlowerBlock}, {@link TallWildFlowerBlock} and
 * {@link ThicketBushBlock}; data and worldgen (climate windows) in scripts/gen_flora.py, textures in
 * scripts/gen_flora_textures.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Flora {
    static final int SPRING = 1, SUMMER = 2, AUTUMN = 4, WINTER = 8;

    /** A flower kind: bloom seasons (mask), grows on sand/dry ground too, height in px (tall = two blocks). */
    record Flower(String name, int seasons, boolean dry, int height, boolean tall) {}

    static final List<Flower> FLOWERS = List.of(
            new Flower("pasque_flower", SPRING, false, 8, false),
            new Flower("harebell", SUMMER | AUTUMN, false, 11, false),
            new Flower("lady_slipper", SPRING | SUMMER, false, 10, false),
            new Flower("sea_thrift", SPRING | SUMMER, true, 8, false),
            new Flower("mountain_avens", SUMMER, false, 5, false),
            new Flower("edelweiss", SUMMER, false, 7, false),
            new Flower("sand_verbena", SPRING | SUMMER, true, 7, false),
            new Flower("desert_marigold", SPRING | SUMMER | AUTUMN, true, 9, false),
            new Flower("great_mullein", SUMMER, true, 16, true),
            new Flower("desert_candle", SPRING | SUMMER, true, 16, true),
            // phase 2
            new Flower("foxglove", SUMMER, false, 16, true),
            new Flower("yellow_adonis", SPRING, false, 8, false),
            new Flower("bog_asphodel", SUMMER, false, 10, false),
            new Flower("marsh_marigold", SPRING, false, 8, false),
            new Flower("wood_anemone", SPRING, false, 7, false),
            new Flower("bluebells", SPRING, false, 10, false),
            new Flower("purple_saxifrage", SPRING | SUMMER, false, 4, false),
            new Flower("purple_loosestrife", SUMMER | AUTUMN, false, 16, true),
            new Flower("spiny_thrift", SPRING | SUMMER, true, 6, false),
            new Flower("cats_foot", SUMMER, false, 6, false));

    public static final Map<String, DeferredBlock<? extends Block>> FLOWER_BLOCKS = new LinkedHashMap<>();

    private static BlockBehaviour.Properties flower(BlockBehaviour.Properties p) {
        return p.mapColor(MapColor.PLANT).noCollision().instabreak().sound(SoundType.GRASS).offsetType(BlockBehaviour.OffsetType.XZ)
                .pushReaction(PushReaction.POPPED);
    }

    static {
        for (Flower f : FLOWERS) {
            var bloom = new WildFlowerBlock.Bloom(f.seasons(), false);
            FLOWER_BLOCKS.put(f.name(), f.tall()
                    ? BLOCKS.registerBlock(f.name(), p -> new TallWildFlowerBlock(bloom, f.dry(), p), Flora::flower)
                    : BLOCKS.registerBlock(f.name(), p -> new WildFlowerBlock(bloom, f.dry(), f.height(), null, p), Flora::flower));
        }
    }

    /** Fern Flower: a fern that blooms only on summer nights, glowing gold; picked in bloom it brings luck (folklore). */
    public static final DeferredBlock<WildFlowerBlock> FERN_FLOWER = BLOCKS.registerBlock("fern_flower",
            p -> new WildFlowerBlock(new WildFlowerBlock.Bloom(SUMMER, true), false, 12, new DustParticleOptions(0xFFD45A, 0.5F), p) {
                @Override
                public BlockState playerWillDestroy(Level level, BlockPos pos, BlockState state, Player player) {
                    if (!level.isClientSide() && state.getValue(BLOOMING)) player.addEffect(new MobEffectInstance(MobEffects.LUCK, LUCK_TICKS));
                    return super.playerWillDestroy(level, pos, state, player);
                }
            }, p -> flower(p).lightLevel(s -> s.getValue(WildFlowerBlock.BLOOMING) ? 9 : 0));
    /** Frost Lily: pale, icy, blooms only in winter in the snow of cold highlands, with a faint glow. */
    public static final DeferredBlock<WildFlowerBlock> FROST_LILY = BLOCKS.registerBlock("frost_lily",
            p -> new WildFlowerBlock(new WildFlowerBlock.Bloom(WINTER, false), false, 9, new DustParticleOptions(0xD8F2FF, 0.45F), p),
            p -> flower(p).lightLevel(s -> s.getValue(WildFlowerBlock.BLOOMING) ? 6 : 0));
    /** Will-o'-Wisp Lily: a ghostly lily of the Peat Bog that opens and glows only at night (phase 3). */
    public static final DeferredBlock<WildFlowerBlock> WILL_O_WISP_LILY = BLOCKS.registerBlock("will_o_wisp_lily",
            p -> new WildFlowerBlock(new WildFlowerBlock.Bloom(SPRING | SUMMER | AUTUMN, true), false, 12, new DustParticleOptions(0x9CF0D8, 0.55F), p),
            p -> flower(p).lightLevel(s -> s.getValue(WildFlowerBlock.BLOOMING) ? 7 : 0));
    /** Moonwort: the folklore key-herb of the Limestone Karst; its spike shines silver only on full-moon nights (phase 3). */
    public static final DeferredBlock<WildFlowerBlock> MOONWORT = BLOCKS.registerBlock("moonwort",
            p -> new WildFlowerBlock(new WildFlowerBlock.Bloom(SPRING | SUMMER | AUTUMN, true, true), false, 8, new DustParticleOptions(0xE8EEFF, 0.4F), p),
            p -> flower(p).lightLevel(s -> s.getValue(WildFlowerBlock.BLOOMING) ? 5 : 0));
    /** 10 minutes of Luck for picking a blooming Fern Flower. */
    static final int LUCK_TICKS = 12000;

    // ---- uses of the magic flowers (flora3; folklore tone: small gifts, never a big advantage). Frost Lily Tea: Kitchen ----
    /** Fern Flower Charm (Charm slot): a Fern Flower bound with twine; +1 Luck while worn (vanilla Luck: a little better loot and catches). */
    public static final DeferredItem<Item> FERN_FLOWER_CHARM = ITEMS.registerSimpleItem("fern_flower_charm", p -> p.stacksTo(1)
            .rarity(net.minecraft.world.item.Rarity.UNCOMMON).attributes(net.minecraft.world.item.component.ItemAttributeModifiers.builder()
                    .add(net.minecraft.world.entity.ai.attributes.Attributes.LUCK, new net.minecraft.world.entity.ai.attributes.AttributeModifier(
                            net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "fern_flower_charm"), 1.0,
                            net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE), net.minecraft.world.entity.EquipmentSlotGroup.ARMOR)
                    .build()));

    /**
     * Moonwort, the folk "key-herb" that springs locks: held against an Iron Door or Iron Trapdoor it opens (or shuts)
     * without redstone, and the herb is spent.
     */
    @SubscribeEvent
    static void moonwortOpens(PlayerInteractEvent.RightClickBlock event) {
        ItemStack held = event.getItemStack();
        if (!held.is(MOONWORT.get().asItem())) return;
        Level level = event.getLevel();
        BlockPos pos = event.getPos();
        BlockState state = level.getBlockState(pos);
        if (!springLock(level, pos, state, event.getEntity())) return;
        if (!level.isClientSide()) {
            held.consume(1, event.getEntity());
            if (event.getEntity() instanceof net.minecraft.server.level.ServerPlayer sp)
                Kettle.award(sp, net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "folklore/moonwort_lock"));
        }
        event.setCancellationResult(net.minecraft.world.InteractionResult.SUCCESS);
        event.setCanceled(true);
    }

    /** Opens or shuts the iron door or trapdoor at pos as a key would; false if it is neither. */
    static boolean springLock(Level level, BlockPos pos, BlockState state, @org.jspecify.annotations.Nullable Player player) {
        if (state.is(Blocks.IRON_DOOR)) {
            if (!level.isClientSide()) ((DoorBlock) state.getBlock()).setOpen(player, level, state, pos, !state.getValue(DoorBlock.OPEN));
        } else if (state.is(Blocks.IRON_TRAPDOOR)) {
            if (!level.isClientSide()) {
                boolean open = !state.getValue(TrapDoorBlock.OPEN);
                level.setBlock(pos, state.setValue(TrapDoorBlock.OPEN, open), Block.UPDATE_ALL);
                level.playSound(null, pos, open ? SoundEvents.IRON_TRAPDOOR_OPEN : SoundEvents.IRON_TRAPDOOR_CLOSE, SoundSource.BLOCKS, 1.0F, 1.0F);
            }
        } else {
            return false;
        }
        if (level instanceof net.minecraft.server.level.ServerLevel server) {
            server.playSound(null, pos, SoundEvents.AMETHYST_BLOCK_CHIME, SoundSource.BLOCKS, 0.8F, 1.6F);
            server.sendParticles(new DustParticleOptions(0xE8EEFF, 0.6F), pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 12, 0.3, 0.4, 0.3, 0);
        }
        return true;
    }

    /** A thicket kind: berries, stage wanted per season (spring..winter), biome base temperature window, grows on sand too,
     *  thorny, a low mat/mound, keeps its leaves in winter (see {@link ThicketBushBlock}). */
    record Thicket(String name, String berries, int[] target, float minTemp, float maxTemp, boolean sand, FoodProperties food,
                   boolean thorns, boolean low, boolean evergreen, Consumable poison) {
        Thicket(String name, String berries, int[] target, float minTemp, float maxTemp, boolean sand, FoodProperties food,
                boolean thorns, boolean low, boolean evergreen) {
            this(name, berries, target, minTemp, maxTemp, sand, food, thorns, low, evergreen, null);
        }

        Thicket(String name, String berries, int[] target, float minTemp, float maxTemp, boolean sand, FoodProperties food) {
            this(name, berries, target, minTemp, maxTemp, sand, food, true, false, false);
        }
    }

    private static FoodProperties berry(int nutrition, float saturation) {
        return new FoodProperties.Builder().nutrition(nutrition).saturationModifier(saturation).build();
    }

    static final List<Thicket> THICKET_KINDS = List.of(
            new Thicket("blackthorn", "sloes", new int[] {1, 2, 3, 3}, 0.5F, 0.9F, false,
                    new FoodProperties.Builder().nutrition(1).saturationModifier(0.1F).build()),
            new Thicket("sea_buckthorn", "sea_buckthorn_berries", new int[] {0, 2, 3, 3}, 0.0F, 0.5F, true,
                    new FoodProperties.Builder().nutrition(1).saturationModifier(0.4F).build()),
            new Thicket("jujube", "jujubes", new int[] {0, 2, 3, 0}, 1.0F, 2.0F, true,
                    new FoodProperties.Builder().nutrition(2).saturationModifier(0.4F).build()),
            // phase 2 (stages: 0 leaves, 1 flowers, 2 unripe, 3 ripe; caper: 3 = buds ready to pick)
            new Thicket("rosehip", "rosehips", new int[] {0, 1, 3, 3}, 0.4F, 0.8F, false, berry(1, 0.3F), true, false, false),
            new Thicket("crowberry", "crowberries", new int[] {1, 2, 3, 3}, -0.5F, 0.4F, false, berry(1, 0.2F), false, true, true),
            new Thicket("bearberry", "bearberries", new int[] {1, 2, 3, 3}, 0.15F, 0.45F, true, berry(1, 0.1F), false, true, true),
            new Thicket("barberry", "barberries", new int[] {1, 2, 3, 3}, 0.6F, 1.3F, false, berry(1, 0.2F), true, false, false),
            new Thicket("caper", "capers", new int[] {0, 3, 2, 0}, 1.0F, 1.6F, true, berry(1, 0.2F), false, true, false),
            new Thicket("red_currant", "red_currants", new int[] {1, 2, 3, 0}, 0.6F, 0.8F, false, berry(1, 0.3F), false, false, false),
            new Thicket("black_currant", "black_currants", new int[] {1, 2, 3, 0}, 0.25F, 0.6F, false, berry(1, 0.3F), false, false, false),
            // flora 4 (berries): pale see-through currants, the thorny gooseberry, and the bog's evergreen cranberry mat (ripe autumn, kept into winter)
            new Thicket("white_currant", "white_currants", new int[] {1, 2, 3, 0}, 0.5F, 0.75F, false, berry(1, 0.3F), false, false, false),
            new Thicket("gooseberry", "gooseberries", new int[] {1, 2, 3, 0}, 0.4F, 0.8F, false, berry(2, 0.3F), true, false, false),
            new Thicket("cranberry", "cranberries", new int[] {1, 2, 3, 3}, 0.0F, 0.45F, false, berry(1, 0.2F), false, true, true),
            // the second round (scripts/flora_berries.py)
            new Thicket("hawthorn", "haws", new int[] {1, 2, 3, 3}, 0.5F, 0.8F, false, berry(1, 0.2F), true, false, false),
            new Thicket("saskatoon", "saskatoon_berries", new int[] {1, 3, 0, 0}, 0.25F, 0.6F, false, berry(2, 0.4F), false, false, false),
            new Thicket("aronia", "aronia_berries", new int[] {1, 2, 3, 3}, 0.25F, 0.65F, false, berry(1, 0.2F), false, false, false),
            new Thicket("honeyberry", "honeyberries", new int[] {1, 3, 0, 0}, 0.0F, 0.35F, false, berry(1, 0.4F), false, false, false),
            new Thicket("salmonberry", "salmonberries", new int[] {1, 3, 0, 0}, 0.2F, 0.5F, false, berry(2, 0.3F), true, false, false),
            new Thicket("dewberry", "dewberries", new int[] {1, 3, 0, 0}, 0.25F, 0.8F, true, berry(1, 0.3F), false, true, false),
            new Thicket("goji", "goji_berries", new int[] {0, 1, 3, 0}, 1.0F, 2.0F, true, berry(2, 0.5F), true, false, false),
            new Thicket("mahonia", "mahonia_berries", new int[] {1, 3, 3, 0}, 0.2F, 0.6F, false, berry(1, 0.2F), true, false, true),
            new Thicket("prickly_pear", "prickly_pears", new int[] {1, 2, 3, 3}, 1.0F, 2.0F, true, berry(2, 0.5F), true, false, true),
            new Thicket("deadly_nightshade", "nightshade_berries", new int[] {0, 1, 3, 0}, 0.55F, 0.75F, false, berry(1, 0.1F),
                    false, false, false, poison(MobEffects.POISON, 200, 1, 300, 160)),
            new Thicket("snowberry", "snowberries", new int[] {0, 1, 3, 3}, 0.4F, 0.65F, false, berry(1, 0.1F),
                    false, false, false, poison(MobEffects.POISON, 100, 0, 200, 0)));

    /** Deadly Nightshade and Snowberry: eating them never pays off (nothing cooks the poison out). */
    public static final net.minecraft.tags.TagKey<Block> POISONOUS_BUSHES = net.minecraft.tags.TagKey.create(
            net.minecraft.core.registries.Registries.BLOCK, net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "poisonous_bushes"));

    /** Poison and nausea, and darkness (the eyes fail) when darkTicks is above 0. */
    private static Consumable poison(net.minecraft.core.Holder<net.minecraft.world.effect.MobEffect> effect, int ticks, int level,
            int nauseaTicks, int darkTicks) {
        List<MobEffectInstance> effects = new java.util.ArrayList<>(List.of(new MobEffectInstance(effect, ticks, level),
                new MobEffectInstance(MobEffects.NAUSEA, nauseaTicks, 0)));
        if (darkTicks > 0) effects.add(new MobEffectInstance(MobEffects.DARKNESS, darkTicks, 0));
        return Consumables.defaultFood().onConsume(new ApplyStatusEffectsConsumeEffect(effects)).build();
    }

    public static final Map<String, DeferredBlock<ThicketBushBlock>> THICKETS = new LinkedHashMap<>();
    public static final Map<String, DeferredItem<Item>> THICKET_BERRIES = new LinkedHashMap<>();

    static {
        for (Thicket t : THICKET_KINDS) {
            DeferredItem<Item> berries = ITEMS.registerSimpleItem(t.berries(),
                    p -> t.poison() == null ? p.food(t.food()) : p.food(t.food(), t.poison()));
            THICKET_BERRIES.put(t.name(), berries);
            THICKETS.put(t.name(), BLOCKS.registerBlock(t.name(), p -> new ThicketBushBlock(berries, t.target(), t.minTemp(), t.maxTemp(), t.sand(), t.thorns(), t.low(), t.evergreen(), p),
                    p -> p.mapColor(MapColor.PLANT).noCollision().randomTicks().strength(0.4F).sound(SoundType.SWEET_BERRY_BUSH)
                            .pushReaction(PushReaction.POPPED).noOcclusion()));
        }
    }

    /** Raw elderberries make you sick (as real ones do); cooked or dried they are safe. */
    public static Consumable rawElderberries() {
        return Consumables.defaultFood().onConsume(new ApplyStatusEffectsConsumeEffect(List.of(new MobEffectInstance(MobEffects.POISON, 80, 0),
                new MobEffectInstance(MobEffects.NAUSEA, 200, 0)))).build();
    }

    /** Raw rowan berries are bitter and upset the stomach; cooked or dried they are fine (phase 2). */
    public static Consumable rawRowanBerries() {
        return Consumables.defaultFood().onConsume(new ApplyStatusEffectsConsumeEffect(List.of(new MobEffectInstance(MobEffects.POISON, 60, 0),
                new MobEffectInstance(MobEffects.NAUSEA, 160, 0)))).build();
    }

    public static final DeferredItem<Item> COOKED_ROWAN_BERRIES = ITEMS.registerSimpleItem("cooked_rowan_berries",
            p -> p.food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.5F).build()));

    public static final DeferredItem<Item> COOKED_ELDERBERRIES = ITEMS.registerSimpleItem("cooked_elderberries",
            p -> p.food(new FoodProperties.Builder().nutrition(2).saturationModifier(0.4F).build()));

    /** Sand, terracotta, gravel and shingle: where the desert and coast kinds also take root. */
    public static boolean dryGround(BlockState state) {
        return state.is(net.minecraft.tags.BlockTags.SAND) || state.is(net.minecraft.tags.BlockTags.SUPPORTS_DRY_VEGETATION)
                || state.is(net.minecraft.world.level.block.Blocks.GRAVEL) || state.is(EarthBlocks.BEACH_PEBBLES.get());
    }

    public static void init() {}

    private Flora() {}
}
