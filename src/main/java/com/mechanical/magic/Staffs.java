package com.mechanical.magic;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import java.util.Optional;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.Casting;
import com.mechanical.Mechanical;
import com.mechanical.MoldBenchBlock;
import com.mechanical.RoughLogItem;
import com.mechanical.people.Wizards;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredHolder;
import net.neoforged.neoforge.registries.DeferredItem;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Dynamic magic staffs (docs/staff-crafting-plan.md, phase 1): the {@code staff_parts} component, the Staff item, the Novice
 * Staff Maker's Bench, dust repair and the Wizard Order lock on the castle's Arcane benches. Stats: {@link StaffStats}.
 * Data, model and textures: scripts/gen_staff_bench.py.
 */
public final class Staffs {
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<StaffStats.Parts>> STAFF_PARTS = Casting.COMPONENTS.registerComponentType(
            "staff_parts", b -> b.persistent(partsCodec()).networkSynchronized(StreamCodec.composite(
                    ByteBufCodecs.registry(Registries.ITEM), StaffStats.Parts::log1, ByteBufCodecs.registry(Registries.ITEM), StaffStats.Parts::log2,
                    ByteBufCodecs.registry(Registries.ITEM), StaffStats.Parts::gem, ByteBufCodecs.registry(Registries.ITEM), StaffStats.Parts::dust,
                    ByteBufCodecs.STRING_UTF8, StaffStats.Parts::bench, ByteBufCodecs.VAR_INT, StaffStats.Parts::crafterLevel,
                    ByteBufCodecs.INT, StaffStats.Parts::seed, ByteBufCodecs.optional(Element.STREAM), p -> Optional.ofNullable(p.attunement()),
                    (log1, log2, gem, dust, bench, level, seed, attuned) -> new StaffStats.Parts(log1, log2, gem, dust, bench, level, seed, attuned.orElse(null)))));
    /** On a cut gem: the element a rune turned it to at the Castle Arcane Gem Bench (GemCutting). A staff takes it along in its parts. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<Element>> GEM_ATTUNEMENT = Casting.COMPONENTS.registerComponentType(
            "gem_attunement", b -> b.persistent(Element.CODEC).networkSynchronized(Element.STREAM));

    private static Codec<StaffStats.Parts> partsCodec() {
        return RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("log1").forGetter(StaffStats.Parts::log1),
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("log2").forGetter(StaffStats.Parts::log2),
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("gem").forGetter(StaffStats.Parts::gem),
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("dust").forGetter(StaffStats.Parts::dust),
                Codec.STRING.fieldOf("bench").forGetter(StaffStats.Parts::bench),
                Codec.INT.fieldOf("crafter_level").forGetter(StaffStats.Parts::crafterLevel),
                Codec.INT.optionalFieldOf("seed", 0).forGetter(StaffStats.Parts::seed),
                Element.CODEC.optionalFieldOf("attunement").forGetter(p -> Optional.ofNullable(p.attunement())))
                .apply(i, (log1, log2, gem, dust, bench, level, seed, attuned) -> new StaffStats.Parts(log1, log2, gem, dust, bench, level, seed, attuned.orElse(null))));
    }

    /** "Staff"; named by wood and element ("Moonwood Fire Staff"). Its durability is set when made (StaffStats). */
    public static final DeferredItem<StaffItem> MAGE_STAFF = ITEMS.registerItem("mage_staff", StaffItem::new,
            p -> p.durability(100).setNoCombineRepair());

    public static final DeferredBlock<NoviceStaffBenchBlock> NOVICE_STAFF_BENCH = BLOCKS.registerBlock("novice_staff_bench", NoviceStaffBenchBlock::new,
            p -> p.mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion().ignitedByLava());
    public static final DeferredItem<BlockItem> NOVICE_STAFF_BENCH_ITEM = ITEMS.registerSimpleBlockItem("novice_staff_bench", NOVICE_STAFF_BENCH);
    public static final Supplier<MenuType<StaffBenchMenu>> MENU = Mechanical.MENUS.register("staff_bench",
            () -> new MenuType<>(StaffBenchMenu::new, FeatureFlags.VANILLA_SET));

    public static final DeferredBlock<NoviceGemBenchBlock> NOVICE_GEM_BENCH = BLOCKS.registerBlock("novice_gem_bench", NoviceGemBenchBlock::new,
            p -> p.mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion().ignitedByLava());
    public static final DeferredItem<BlockItem> NOVICE_GEM_BENCH_ITEM = ITEMS.registerSimpleBlockItem("novice_gem_bench", NOVICE_GEM_BENCH);
    public static final Supplier<MenuType<GemCutterMenu>> GEM_MENU = Mechanical.MENUS.register("gem_cutter",
            () -> new MenuType<>(GemCutterMenu::new, FeatureFlags.VANILLA_SET));

    private static final DeferredRegister<RecipeSerializer<?>> SERIALIZERS = DeferredRegister.create(Registries.RECIPE_SERIALIZER, MODID);
    public static final Supplier<RecipeSerializer<StaffRepairRecipe>> REPAIR = SERIALIZERS.register("staff_repair", () -> StaffRepairRecipe.SERIALIZER);

    public static final String STAFF_BENCH = "castle_arcane_staff_bench", GEM_BENCH = "castle_arcane_gem_bench";

    public static void init(IEventBus modEventBus) {
        SERIALIZERS.register(modEventBus);
        Runes.init();
        RuneSpells.init();
        SpellZone.init();
        StaffTest.init(modEventBus);
        RunesTest.init(modEventBus);
        GemCutterTest.init(modEventBus);
        // a held staff adds its Max Mana and Regen to the wielder's pool (the orb follows)
        Mana.MAX_SOURCES.add(p -> { StaffStats.Stats s = StaffStats.held(p); return s == null ? 0 : s.maxMana(); });
        Mana.REGEN_SOURCES.add(p -> { StaffStats.Stats s = StaffStats.held(p); return s == null ? 0 : s.regen(); });
        // a Moonstone staff regenerates twice as fast at night
        Mana.REGEN_SOURCES.add(p -> {
            ItemStack staff = StaffStats.heldStaff(p);
            if (staff == null || !"moonstone".equals(StaffStats.gemName(staff.get(STAFF_PARTS.get()).gem())) || BaseSpells.moonLight(p.level(), p.blockPosition()) == BaseSpells.MOON_DAY) return 0; // day: no bonus
            StaffStats.Stats s = StaffStats.held(p);
            return s == null ? 0 : s.regen();
        });
    }

    /** The Novice Staff Maker's Bench: the Mold Bench's facing and outline, the staff menu. */
    public static class NoviceStaffBenchBlock extends MoldBenchBlock {
        public NoviceStaffBenchBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
            return menu(level, pos, StaffStats.NOVICE_BENCH, this);
        }
    }

    /** The Novice Gem Cutter's Bench: the same bench frame, the gem cutting menu (Cut to Flawless, tier 1-2, half the chance). */
    public static class NoviceGemBenchBlock extends MoldBenchBlock {
        public NoviceGemBenchBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
            return gemMenu(level, pos, false, this);
        }
    }

    private static MenuProvider gemMenu(Level level, BlockPos pos, boolean arcane, Block block) {
        return new SimpleMenuProvider((id, inventory, player) -> new GemCutterMenu(id, inventory, ContainerLevelAccess.create(level, pos), arcane, block),
                Component.translatable("block.mechanical." + (arcane ? GEM_BENCH : "novice_gem_bench")));
    }

    private static MenuProvider menu(Level level, BlockPos pos, String bench, Block block) {
        return new SimpleMenuProvider((id, inventory, player) -> new StaffBenchMenu(id, inventory, ContainerLevelAccess.create(level, pos), bench, block),
                Component.translatable(StaffStats.ARCANE_BENCH.equals(bench) ? "block.mechanical." + STAFF_BENCH : "block.mechanical.novice_staff_bench"));
    }

    /**
     * Right-click on a castle furniture piece: the Arcane Staff and Gem benches answer, every other piece passes (null).
     * Only sworn members of the Wizard Order may work them.
     */
    public static @Nullable InteractionResult castleUse(String name, BlockState state, Level level, BlockPos pos, Player player) {
        if (!name.equals(STAFF_BENCH) && !name.equals(GEM_BENCH)) return null;
        if (!level.isClientSide()) {
            MenuProvider menu = castleMenu(name, state, level, pos, player);
            if (menu != null) player.openMenu(menu);
            else player.sendOverlayMessage(Component.translatable("message.mechanical.order_only"));
        }
        return InteractionResult.SUCCESS;
    }

    /** The menu a castle bench opens for this player: the Arcane staff menu or gem menu for members, else none. */
    public static @Nullable MenuProvider castleMenu(String name, BlockState state, Level level, BlockPos pos, Player player) {
        if (!Wizards.guildMember(player)) return null;
        return name.equals(STAFF_BENCH) ? menu(level, pos, StaffStats.ARCANE_BENCH, state.getBlock()) : gemMenu(level, pos, true, state.getBlock());
    }

    /** A staff of these parts, its durability set from them. */
    public static ItemStack make(StaffStats.Parts parts) {
        ItemStack staff = new ItemStack(MAGE_STAFF.get());
        staff.set(STAFF_PARTS.get(), parts);
        staff.set(net.minecraft.core.component.DataComponents.MAX_DAMAGE, Math.max(1, StaffStats.of(parts, 0).durability()));
        staff.set(net.minecraft.core.component.DataComponents.RARITY, rarity(parts));
        return staff;
    }

    /** Quality points: Moonwood 1, a flawless gem 1, the Arcane bench 2. 0 Common, 1 Uncommon, 2-3 Rare, 4 Epic. */
    public static Rarity rarity(StaffStats.Parts parts) {
        Item moonwood = Mechanical.ROUGH_LOGS.get("moonwood").get();
        int points = (parts.log1() == moonwood || parts.log2() == moonwood ? 1 : 0) + (StaffStats.flawless(parts.gem()) ? 1 : 0) + (parts.arcane() ? 2 : 0);
        return points >= 4 ? Rarity.EPIC : points >= 2 ? Rarity.RARE : points == 1 ? Rarity.UNCOMMON : Rarity.COMMON;
    }

    /** "Moonwood", "Dark Oak": a rough log's wood as a name. */
    static String woodTitle(Item log) {
        String wood = log instanceof RoughLogItem r ? r.wood() : "?";
        StringBuilder out = new StringBuilder();
        for (String w : wood.split("_")) out.append(out.isEmpty() ? "" : " ").append(w.substring(0, 1).toUpperCase(Locale.ROOT)).append(w.substring(1));
        return out.toString();
    }

    /**
     * One part's look, the value of the item model property mechanical:staff_part (client/StaffLook; the models it picks:
     * scripts/gen_staff_look.py): log1, log2 (a wood), element, gem (StaffStats.stoneKey), dust (its id path), bench.
     */
    public static String look(StaffStats.Parts parts, String part) {
        return switch (part) {
            case "log1" -> parts.log1() instanceof RoughLogItem r ? r.wood() : "none";
            case "log2" -> parts.log2() instanceof RoughLogItem r ? r.wood() : "none";
            case "element" -> StaffStats.element(parts).key();
            case "gem" -> StaffStats.stoneKey(parts.gem(), parts.seed());
            case "dust" -> BuiltInRegistries.ITEM.getKey(parts.dust()).getPath();
            case "bench" -> parts.bench();
            default -> "none";
        };
    }

    /** The staff's lines for a wielder of this MAGIC level: stats, the elements that count, those that don't yet in grey, the parts. */
    public static List<Component> lines(ItemStack staff, int wielderLevel) {
        StaffStats.Parts parts = staff.get(STAFF_PARTS.get());
        List<Component> out = new ArrayList<>();
        if (parts == null) return out;
        StaffStats.Stats s = StaffStats.of(parts, wielderLevel);
        out.add(stat("magic_power", String.format(Locale.ROOT, "%.1f", s.power())));
        out.add(stat("max_mana", String.format(Locale.ROOT, "+%.0f", s.maxMana())));
        out.add(stat("mana_regen", String.format(Locale.ROOT, "%.2f/s", s.regen())));
        if (s.cooldown() > 0) out.add(stat("cooldown", String.format(Locale.ROOT, "-%.0f%%", s.cooldown())));
        out.add(stat("durability", (staff.getMaxDamage() - staff.getDamageValue()) + " / " + staff.getMaxDamage()));
        Spell spell = Spells.base(StaffStats.element(parts));
        out.add(spell == null ? Component.translatable("tooltip.mechanical.staff.no_spell").withStyle(ChatFormatting.DARK_GRAY)
                : Component.translatable(spell.type() == Spell.Type.CHANNEL ? "tooltip.mechanical.staff.spell_channel"
                        : Spells.costsHealth(spell) ? "tooltip.mechanical.staff.spell_health" : "tooltip.mechanical.staff.spell_cast",
                        Component.translatable("spell.mechanical." + spell.id()).withColor(spell.element().colour()), String.format(Locale.ROOT, "%.0f", spell.mana()),
                        String.format(Locale.ROOT, "%.1f", Spells.cooldownTicks(spell, s) / 20F)).withStyle(ChatFormatting.GRAY));
        Runes.Inscription on = Runes.on(staff);
        Runes.Rune rune = on == null ? null : Runes.of(on.rune());
        if (rune != null) {
            out.add(runeLine(staff, on, rune, s).withStyle(ChatFormatting.GRAY));
            MutableComponent how = Component.translatable(on.permanent() ? "tooltip.mechanical.staff.rune_permanent" : "tooltip.mechanical.staff.rune_ammo");
            if (Runes.fits(staff, rune)) how.append(Component.translatable("tooltip.mechanical.staff.rune_fits"));
            out.add(how.withStyle(ChatFormatting.GRAY));
        }
        if (Runes.canSwitch(staff)) {
            Runes.Inscription other = Runes.runes(staff).get(1 - Runes.active(staff));
            Runes.Rune resting = Runes.of(other.rune());
            if (resting != null) out.add(Component.translatable("tooltip.mechanical.staff.rune_other", runeLine(staff, other, resting, s)).withStyle(ChatFormatting.DARK_GRAY));
            out.add(Component.translatable("tooltip.mechanical.staff.rune_switch", Component.keybind("key.mechanical.switch_rune")).withStyle(ChatFormatting.DARK_GRAY));
        } else if (Runes.twoSlots(staff)) {
            out.add(Component.translatable(rune == null ? "tooltip.mechanical.staff.rune_slots" : "tooltip.mechanical.staff.rune_slot").withStyle(ChatFormatting.DARK_GRAY));
        }
        s.affinities().forEach((e, v) -> out.add(Component.translatable("tooltip.mechanical.staff.affinity", e.title(),
                String.format(Locale.ROOT, "+%.0f%%", v))));
        s.locked().forEach((e, lvl) -> out.add(Component.translatable("tooltip.mechanical.staff.locked",
                Component.translatable("element.mechanical." + e.key()), lvl).withStyle(ChatFormatting.DARK_GRAY)));
        if (s.flawlessNeeds() > 0)
            out.add(Component.translatable("tooltip.mechanical.staff.flawless_locked", s.flawlessNeeds()).withStyle(ChatFormatting.DARK_GRAY));
        out.add(Component.translatable("tooltip.mechanical.staff.parts", woodTitle(parts.log1()), woodTitle(parts.log2()),
                parts.gem().getDefaultInstance().getHoverName(), parts.dust().getDefaultInstance().getHoverName()).withStyle(ChatFormatting.GRAY));
        if (parts.attunement() != null) out.add(Component.translatable("tooltip.mechanical.staff.attuned", parts.attunement().title()).withStyle(ChatFormatting.GRAY));
        out.add(Component.translatable(parts.arcane() ? "tooltip.mechanical.staff.crafted_arcane" : "tooltip.mechanical.staff.crafted_novice",
                parts.crafterLevel()).withStyle(ChatFormatting.GRAY));
        return out;
    }

    /** "Rune of Flame: Flame Burst (9 mana, 6.0 s cooldown)". */
    private static MutableComponent runeLine(ItemStack staff, Runes.Inscription on, Runes.Rune rune, StaffStats.Stats s) {
        int colour = rune.spell().element().colour();
        return Component.translatable(Spells.costsHealth(rune.spell()) ? "tooltip.mechanical.staff.rune_health" : "tooltip.mechanical.staff.rune", on.rune().getDefaultInstance().getHoverName().copy().withColor(colour),
                Component.translatable("spell.mechanical." + rune.spell().id()).withColor(colour), StaffTooltips.num(Runes.mana(staff, rune)),
                String.format(Locale.ROOT, "%.1f", Spells.cooldownTicks(rune.spell(), s) / 20F));
    }

    private static MutableComponent stat(String key, String value) {
        return Component.translatable("tooltip.mechanical.staff." + key, Component.literal(value).withStyle(ChatFormatting.WHITE)).withStyle(ChatFormatting.BLUE);
    }

    /** The staff: named by its first log's wood and its gem's element. */
    public static class StaffItem extends Item {
        public StaffItem(Properties properties) {
            super(properties);
        }

        @Override
        public Component getName(ItemStack stack) {
            StaffStats.Parts parts = stack.get(STAFF_PARTS.get());
            if (parts == null) return super.getName(stack);
            return Component.translatable("item.mechanical.mage_staff.named", woodTitle(parts.log1()),
                    Component.translatable("element.mechanical." + StaffStats.element(parts).key()));
        }

        // casting: Spells
        @Override
        public InteractionResult use(Level level, Player player, net.minecraft.world.InteractionHand hand) {
            return Spells.use(level, player, hand);
        }

        @Override
        public void onUseTick(Level level, net.minecraft.world.entity.LivingEntity entity, ItemStack stack, int remaining) {
            Spells.useTick(level, entity, stack, remaining);
        }

        @Override
        public boolean releaseUsing(ItemStack stack, Level level, net.minecraft.world.entity.LivingEntity entity, int remaining) {
            Spells.release(entity);
            return true;
        }

        @Override
        public int getUseDuration(ItemStack stack, net.minecraft.world.entity.LivingEntity user) {
            return 72000;
        }
    }

    private Staffs() {}
}
