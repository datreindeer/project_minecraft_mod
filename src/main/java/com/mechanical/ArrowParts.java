package com.mechanical;

import java.util.List;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.wildlife.cold.ColdFauna;
import com.mechanical.wildlife.desert.DesertFauna;
import com.mechanical.wildlife.forestbirds.ForestBirdsFauna;
import com.mechanical.wildlife.savanna.SavannaFauna;
import com.mechanical.wildlife.temperate.TemperateFauna;
import com.mechanical.wildlife.warm.WarmFauna;
import com.mechanical.wildlife.waterfowl.WaterfowlFauna;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.BowItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.CustomModelData;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.living.LivingEntityUseItemEvent;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Dynamic arrows and bolts: the tip is the item, shaft and fletching are the {@link Build} component (absent on the item's
 * own default parts, so those stack with every arrow made before). Weight bends the flight and slows the launch; each part
 * adds speed, damage, breaking and extras. The look follows custom_model_data (scripts/gen_arrow_parts.py).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class ArrowParts {
    public record Build(Item shaft, Item fletching) {
        public static final Codec<Build> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("shaft").forGetter(Build::shaft),
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("fletching").forGetter(Build::fletching)).apply(i, Build::new));
        public static final StreamCodec<RegistryFriendlyByteBuf, Build> STREAM_CODEC = StreamCodec.composite(
                ByteBufCodecs.registry(Registries.ITEM), Build::shaft, ByteBufCodecs.registry(Registries.ITEM), Build::fletching, Build::new);
    }

    /** damage: base damage (vanilla 2); speed: launch speed factor; weight: 10 flies like vanilla; breaks: chance after a hit. */
    public record Stats(double damage, float weight, float speed, float breaks, boolean silent) {
        public float gravity() {
            return weight / BASE_WEIGHT;
        }

        /** Blocks the arrow has sunk after {@code distance} blocks of a level full-draw shot (vanilla: speed 3, gravity 0.05, drag 0.99). */
        public double drop(double distance) {
            double x = 0, y = 0, vx = 3.0 * speed, vy = 0;
            while (x < distance && vx > 0.05) {
                if (x + vx >= distance) return -(y + vy * (distance - x) / vx);
                x += vx;
                y += vy;
                vx *= 0.99;
                vy = vy * 0.99 - 0.05 * gravity();
            }
            return -y;
        }

        /** What a full draw of a plain bow deals (before armour and crits). */
        public double hit() {
            return 3.0 * speed * damage;
        }
    }

    private record Shaft(float weight, float speed, double damage, float breaks) {}

    /** A fletching item: the kind it counts as (what the arrow keeps) and how many arrows one makes from a one-piece tip. */
    private record Vane(Supplier<Item> kind, int yield) {}

    public static final float BASE_WEIGHT = 10.0F;

    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Build>> BUILD = Casting.COMPONENTS.registerComponentType(
            "arrow_parts", b -> b.persistent(Build.CODEC).networkSynchronized(Build.STREAM_CODEC));
    /** On an arrow in flight (or stuck in a block): the stack it was shot as, for its weight and its look. */
    public static final Supplier<AttachmentType<ItemStack>> SHOT = Mechanical.ATTACHMENTS.register("shot_arrow", () -> AttachmentType
            .builder(() -> ItemStack.EMPTY)
            .serialize(ItemStack.OPTIONAL_CODEC.fieldOf("arrow"))
            .sync(ItemStack.OPTIONAL_STREAM_CODEC)
            .build());
    /** On a bow's user: the arrow on the string, for the pulling frames others see. */
    public static final Supplier<AttachmentType<ItemStack>> NOCKED = Mechanical.ATTACHMENTS.register("nocked_arrow", () -> AttachmentType
            .builder(() -> ItemStack.EMPTY)
            .sync(ItemStack.OPTIONAL_STREAM_CODEC)
            .build());

    public static void init() {}

    /** The shafts, the default first. */
    public static List<Item> shafts() {
        return List.of(Items.STICK, EarthBlocks.DRIED_REED.get(), Items.BAMBOO, Mechanical.TOOL_ROD.get(), Smithing.BONE_TOOL_ROD.get(),
                Smithing.COPPER_TOOL_ROD.get(), Smithing.BRONZE_TOOL_ROD.get(), Smithing.IRON_TOOL_ROD.get(), Smithing.STEEL_TOOL_ROD.get());
    }

    /** The fletchings, the default first. */
    public static List<Item> fletchings() {
        return List.of(Items.FEATHER, ForestBirdsFauna.CAPERCAILLIE_TAIL_FEATHER.get(), ColdFauna.BLACK_GROUSE_TAIL_FEATHER.get(),
                ForestBirdsFauna.EAGLE_FEATHER.get(), ColdFauna.LAMMERGEIER_FEATHER.get(), DesertFauna.CONDOR_FEATHER.get(),
                ForestBirdsFauna.OWL_FEATHER.get(), ColdFauna.SNOWY_OWL_FEATHER.get(), SavannaFauna.OSTRICH_FEATHER.get(),
                WarmFauna.PEACOCK_FEATHER.get(), ForestBirdsFauna.RAVEN_FEATHER.get(), TemperateFauna.WOODPECKER_FEATHER.get(),
                WaterfowlFauna.HERON_PLUME.get());
    }

    private static @Nullable Shaft shaft(Item item) {
        if (item == Items.STICK) return new Shaft(5, 1.0F, 0, 1.0F);
        if (item == EarthBlocks.DRIED_REED.get()) return new Shaft(3, 1.05F, -0.25, 1.5F);
        if (item == Items.BAMBOO) return new Shaft(4, 1.03F, 0, 1.2F);
        if (item == Mechanical.TOOL_ROD.get()) return new Shaft(7, 0.97F, 0.5, 0.6F);
        if (item == Smithing.BONE_TOOL_ROD.get()) return new Shaft(4.5F, 1.02F, 0, 0.9F);
        // metal rods: heavier than wood, hit harder and rarely break
        if (item == Smithing.COPPER_TOOL_ROD.get()) return new Shaft(9, 0.95F, 0.5, 0.5F);
        if (item == Smithing.BRONZE_TOOL_ROD.get()) return new Shaft(9, 0.96F, 0.75, 0.4F);
        if (item == Smithing.IRON_TOOL_ROD.get()) return new Shaft(10, 0.95F, 1.0, 0.3F);
        if (item == Smithing.STEEL_TOOL_ROD.get()) return new Shaft(9, 0.97F, 1.25, 0.2F);
        return null;
    }

    private static @Nullable Vane vane(Item item) {
        if (item == Items.FEATHER) return new Vane(() -> Items.FEATHER, 4);
        // broad tail feathers cut into more vanes
        if (item == ForestBirdsFauna.CAPERCAILLIE_TAIL_FEATHER.get() || item == ColdFauna.BLACK_GROUSE_TAIL_FEATHER.get()) return new Vane(() -> Items.FEATHER, 6);
        if (item == ForestBirdsFauna.EAGLE_FEATHER.get() || item == ColdFauna.LAMMERGEIER_FEATHER.get()) return new Vane(ForestBirdsFauna.EAGLE_FEATHER::get, 4);
        if (item == DesertFauna.CONDOR_FEATHER.get()) return new Vane(ForestBirdsFauna.EAGLE_FEATHER::get, 6);
        if (item == ForestBirdsFauna.OWL_FEATHER.get() || item == ColdFauna.SNOWY_OWL_FEATHER.get()) return new Vane(ForestBirdsFauna.OWL_FEATHER::get, 4);
        if (item == SavannaFauna.OSTRICH_FEATHER.get() || item == WarmFauna.PEACOCK_FEATHER.get()) return new Vane(() -> Items.FEATHER, 6);
        if (item == ForestBirdsFauna.RAVEN_FEATHER.get() || item == TemperateFauna.WOODPECKER_FEATHER.get()
                || item == WaterfowlFauna.HERON_PLUME.get()) return new Vane(() -> Items.FEATHER, 4);
        return null;
    }

    public static boolean isShaft(Item item) {
        return shaft(item) != null;
    }

    public static boolean isFletching(Item item) {
        return vane(item) != null;
    }

    public static int yield(Item fletching) {
        return vane(fletching).yield();
    }

    /** The fletching the arrow keeps when made with this one (feathers of a kind stack together). */
    public static Item kind(Item fletching) {
        return vane(fletching).kind().get();
    }

    private static @Nullable String tipOf(Item item) {
        if (item == Items.ARROW || item == ForestBirdsFauna.EAGLE_FLETCHED_ARROW.get() || item == ForestBirdsFauna.SILENT_ARROW.get()) return "flint";
        if (item == Mechanical.BONE_ARROW.get()) return "bone";
        if (item == Mechanical.BARBED_ARROW.get()) return "barbed";
        if (item == Mechanical.FIRE_ARROW.get()) return "fire";
        if (item == Bronze.BRONZE_ARROW.get()) return "bronze";
        if (item == com.mechanical.village.GuildGoods.BODKIN_ARROW.get()) return "bodkin";
        if (item == Smithing.BRONZE_BOLT.get()) return "bronze_bolt";
        if (item == Smithing.IRON_BOLT.get()) return "iron_bolt";
        if (item == Smithing.STEEL_BOLT.get()) return "steel_bolt";
        return null;
    }

    public static boolean isArrow(ItemStack stack) {
        return tipOf(stack.getItem()) != null;
    }

    private static Item defaultFletching(Item arrow) {
        return arrow == ForestBirdsFauna.EAGLE_FLETCHED_ARROW.get() ? ForestBirdsFauna.EAGLE_FEATHER.get()
                : arrow == ForestBirdsFauna.SILENT_ARROW.get() ? ForestBirdsFauna.OWL_FEATHER.get() : Items.FEATHER;
    }

    public static Build build(ItemStack stack) {
        Build build = stack.get(BUILD.get());
        return build != null ? build : new Build(Items.STICK, defaultFletching(stack.getItem()));
    }

    /** Puts the parts on an arrow stack; the item's own default parts leave it plain. */
    public static ItemStack apply(ItemStack stack, Item shaft, Item fletching) {
        Build build = new Build(shaft, kind(fletching));
        if (build.equals(new Build(Items.STICK, defaultFletching(stack.getItem())))) {
            stack.remove(BUILD.get());
            stack.remove(DataComponents.CUSTOM_MODEL_DATA);
        } else {
            stack.set(BUILD.get(), build);
            stack.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(List.of(), List.of(), List.of(path(build.shaft()), path(build.fletching())), List.of()));
        }
        return stack;
    }

    private static String path(Item item) {
        return BuiltInRegistries.ITEM.getKey(item).getPath();
    }

    /** The texture / model names of an arrow: tip, shaft, fletching; null for what is no arrow of ours (spectral, tipped, rockets). */
    public static String @Nullable [] look(ItemStack stack) {
        String tip = tipOf(stack.getItem());
        if (tip == null) return null;
        Build build = build(stack);
        return new String[] {tip, path(build.shaft()), path(build.fletching())};
    }

    public static Stats stats(ItemStack stack) {
        Item item = stack.getItem();
        String tip = tipOf(item);
        if (tip == null) return new Stats(2.0, BASE_WEIGHT, 1, 0.3F, false);
        float tipWeight = switch (tip) {
            case "bone" -> 3;
            case "fire" -> 4.5F;
            case "bronze", "bronze_bolt" -> 6;
            case "bodkin" -> 5; // a narrow point: less iron than a bolt's head
            case "iron_bolt" -> 6.5F;
            case "steel_bolt" -> 7;
            default -> 4;
        };
        float tipBreaks = switch (tip) {
            case "bone" -> 0.5F;
            case "fire" -> 0.7F;
            case "barbed" -> 0.15F;
            case "flint" -> 0.3F;
            default -> 0.1F; // a metal head: the shaft goes before it does
        };
        double damage = !tip.equals("flint") && item instanceof SpecialArrowItem arrow ? arrow.damage() : 2.0;
        if (Bronze.isPoor(stack)) damage -= Bronze.POOR_ARROW_DAMAGE;
        Build build = build(stack);
        Shaft shaft = shaft(build.shaft());
        if (shaft == null) shaft = shaft(Items.STICK);
        float speed = shaft.speed();
        boolean silent = false;
        if (build.fletching() == ForestBirdsFauna.EAGLE_FEATHER.get()) {
            damage += 0.75;
            speed *= 1.04F;
        } else if (build.fletching() == ForestBirdsFauna.OWL_FEATHER.get()) {
            silent = true;
        }
        float weight = tipWeight + shaft.weight() + 1;
        speed *= (float) Math.pow(BASE_WEIGHT / weight, 0.15);
        return new Stats(damage + shaft.damage(), weight, speed, Math.min(0.95F, tipBreaks * shaft.breaks()), silent);
    }

    /** Every arrow leaving any bow, crossbow or hand: remember what it is, and launch it as fast as its parts allow. */
    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (event.getLevel().isClientSide() || event.loadedFromDisk() || !(event.getEntity() instanceof AbstractArrow arrow) || arrow.hasData(SHOT)) return;
        ItemStack stack = arrow.getPickupItemStackOrigin();
        // a plain flint arrow flies and looks like vanilla's
        if (!isArrow(stack) || stack.is(Items.ARROW) && !stack.has(BUILD.get())) return;
        arrow.setData(SHOT, stack.copyWithCount(1));
        arrow.setDeltaMovement(arrow.getDeltaMovement().scale(stats(stack).speed()));
    }

    @SubscribeEvent
    static void onDraw(LivingEntityUseItemEvent.Start event) {
        LivingEntity user = event.getEntity();
        if (!user.level().isClientSide() && event.getItem().getItem() instanceof BowItem) user.setData(NOCKED, user.getProjectile(event.getItem()).copyWithCount(1));
    }

    private ArrowParts() {}
}
