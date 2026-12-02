package com.mechanical;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_MULTIPLIED_BASE;
import static net.minecraft.world.entity.ai.attributes.AttributeModifier.Operation.ADD_VALUE;

import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.List;
import java.util.function.Predicate;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;
import com.mechanical.tools.ToolParts;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.Container;
import net.minecraft.world.MenuProvider;
import net.minecraft.world.SimpleContainer;
import net.minecraft.world.SimpleMenuProvider;
import net.minecraft.world.entity.EquipmentSlotGroup;
import net.minecraft.world.entity.ai.attributes.Attribute;
import net.minecraft.world.entity.ai.attributes.AttributeModifier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Inventory;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.flag.FeatureFlags;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.ContainerLevelAccess;
import net.minecraft.world.inventory.MenuType;
import net.minecraft.world.inventory.ResultContainer;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.CustomModelData;
import net.minecraft.world.item.component.ItemAttributeModifiers;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import com.mechanical.skills.SkillPerks;
import net.minecraft.ChatFormatting;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.MutableComponent;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.item.component.Tool;
import net.minecraft.world.level.block.Block;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.BlockDropsEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Gem Bench: a Flawless gem is chiselled into a tool (tag {@code mechanical:gem_tools}, every Tool Station tool), one gem per
 * tool, for good. Every gem fits every tool and gives what {@link #EFFECTS} says while the tool is in the main hand: stats as
 * attribute modifiers, more durability, or an effect handled by the events at the end (docs/gem-tools-plan.md; rarer gems give
 * more). Magic gems ({@code mechanical:magic_gems}) go in the pocket but need a magic chisel, which does not exist yet. The gem
 * shows on the tool: custom_model_data flag 0 + colour 0, read by the overlay layers of scripts/gen_tool_parts.py. The chisel must
 * be as good as the tool: Bronze up to tier 2, Iron for tier 3, Steel above. Data, model and textures: scripts/gen_gembench.py.
 */
@EventBusSubscriber(modid = MODID)
public final class GemBench {
    public static final DeferredBlock<GemBenchBlock> GEM_BENCH = BLOCKS.registerBlock("gem_bench", GemBenchBlock::new, p -> p
            .mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion().ignitedByLava());
    public static final DeferredItem<BlockItem> GEM_BENCH_ITEM = ITEMS.registerSimpleBlockItem("gem_bench", GEM_BENCH);
    public static final Supplier<MenuType<Menu>> MENU = Mechanical.MENUS.register("gem_bench", () -> new MenuType<>(Menu::new, FeatureFlags.VANILLA_SET));

    public static final TagKey<Item> TOOLS = tag("gem_tools"), GEMS = tag("flawless_gems"), CHISELS = tag("chisels"), MAGIC = tag("magic_gems");

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, path));
    }

    public static void init() {}

    /** One stat a gem adds to a tool in the main hand. */
    public record Stat(Holder<Attribute> attribute, AttributeModifier.Operation op, double amount) {
        /** "+4", "+0.5" or "+20%" (a multiplier). */
        public String plus() {
            return GemBench.plus(amount, op == ADD_MULTIPLIED_BASE);
        }
    }

    /**
     * What a gem gives a tool (docs/gem-tools-plan.md): rarity tier 1-4, stats, extra durability (a share), and whether it has an
     * effect beyond its stats (lang gui.mechanical.gem_bench.effect.GEM, handled by the events below).
     */
    public record Effect(int tier, List<Stat> stats, double durability, boolean unique) {}

    public static final Map<String, Effect> EFFECTS = new LinkedHashMap<>();

    static {
        // tier 1, common: one small stat or a small effect
        e("garnet", 1, 0, true);
        e("agate", 1, 0.15, false);
        e("clear_quartz", 1, 0, false, s(Attributes.BLOCK_INTERACTION_RANGE, ADD_VALUE, 0.5));
        e("amber", 1, 0, true);
        e("jasper", 1, 0, false, s(Attributes.ATTACK_DAMAGE, ADD_VALUE, 0.5));
        e("carnelian", 1, 0, false, s(Attributes.MOVEMENT_SPEED, ADD_MULTIPLIED_BASE, 0.05));
        e("chalcedony", 1, 0, false, s(Attributes.BLOCK_BREAK_SPEED, ADD_MULTIPLIED_BASE, 0.10));
        // tier 2, uncommon: a bigger stat
        e("topaz", 2, 0, false, s(Attributes.BLOCK_BREAK_SPEED, ADD_MULTIPLIED_BASE, 0.25));
        e("jade", 2, 0.30, false);
        e("opal", 2, 0, false, s(Attributes.BLOCK_INTERACTION_RANGE, ADD_VALUE, 1), s(Attributes.ENTITY_INTERACTION_RANGE, ADD_VALUE, 1));
        e("turquoise", 2, 0, true);
        e("rose_quartz", 2, 0, true);
        e("citrine", 2, 0, true);
        e("smoky_quartz", 2, 0, false, s(Attributes.BURNING_TIME, ADD_MULTIPLIED_BASE, -0.5));
        e("aquamarine", 2, 0, false, s(Attributes.SUBMERGED_MINING_SPEED, ADD_VALUE, 0.8));
        e("celestine", 2, 0, false, s(Attributes.ATTACK_SPEED, ADD_VALUE, 0.4));
        e("amethyst", 2, 0, false, s(Attributes.ATTACK_DAMAGE, ADD_VALUE, 1), s(Attributes.BLOCK_BREAK_SPEED, ADD_MULTIPLIED_BASE, 0.10));
        // tier 3, rare: a clear effect, or two stats
        e("sapphire", 3, 0, true);
        e("peridot", 3, 0, true);
        e("fluorite", 3, 0, true);
        e("tourmaline", 3, 0, false, s(Attributes.ATTACK_SPEED, ADD_VALUE, 0.6), s(Attributes.ATTACK_DAMAGE, ADD_VALUE, 1));
        e("bloodstone", 3, 0, true);
        e("emerald", 3, 0, true);
        // tier 4, very rare: a strong effect
        e("ruby", 4, 0, true);
        e("diamond", 4, 0.5, true);
        e("moonstone", 4, 0, true);
    }

    private static Stat s(Holder<Attribute> attribute, AttributeModifier.Operation op, double amount) {
        return new Stat(attribute, op, amount);
    }

    private static void e(String gem, int tier, double durability, boolean unique, Stat... stats) {
        EFFECTS.put(gem, new Effect(tier, List.of(stats), durability, unique));
    }

    /** Chisel tier a tool needs: Bronze (2) for stone, copper and bronze, then its own tier up to Steel (4). */
    static int chiselTier(ItemStack tool) {
        return Math.clamp(ToolParts.tier(tool.getItem()), 2, 4);
    }

    public static boolean hasAttack(ItemStack tool) {
        return tool.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers().stream()
                .anyMatch(e -> e.matches(Attributes.ATTACK_DAMAGE, Item.BASE_ATTACK_DAMAGE_ID));
    }

    /** The gem's name in {@link #EFFECTS}, or null for anything that is not a Flawless gem with an effect (magic gems included). */
    static @Nullable String gemName(ItemStack gem) {
        Jewelry.Jewel jewel = gem.is(MAGIC) ? null : Jewelry.gemOf(gem);
        return jewel != null && jewel.flawless() && EFFECTS.containsKey(jewel.gem()) ? jewel.gem() : null;
    }

    /** What this gem gives set in a tool, or null (not a Flawless gem, or a magic one). */
    public static @Nullable Effect effectOf(ItemStack gem) {
        String name = gemName(gem);
        return name == null ? null : EFFECTS.get(name);
    }

    /** The effect line under the stats, or null when the gem has only stats. */
    public static @Nullable Component uniqueLine(ItemStack gem) {
        Effect effect = effectOf(gem);
        return effect == null || !effect.unique() ? null : Component.translatable("gui.mechanical.gem_bench.effect." + gemName(gem));
    }

    /** "+4", "+0.5" or "+20%". */
    public static String plus(double a, boolean share) {
        String value = share ? Math.round(a * 100) + "%" : a == Math.rint(a) ? String.valueOf((int) a) : String.valueOf(a);
        return (a > 0 ? "+" : "") + value;
    }

    /** A gem's tooltip line: everything it gives set in a tool at the Gem Bench, or that it needs the magic chisel. */
    public static Component toolTip(ItemStack gem) {
        if (gem.is(MAGIC)) return Component.translatable("tooltip.mechanical.tool_gem.magic").withStyle(ChatFormatting.DARK_PURPLE);
        Effect effect = effectOf(gem);
        if (effect == null) return Component.empty();
        List<Component> all = new ArrayList<>();
        for (Stat s : effect.stats()) all.add(Component.literal(s.plus() + " ").append(Component.translatable(s.attribute().value().getDescriptionId())));
        if (effect.durability() > 0) all.add(Component.literal(plus(effect.durability(), true) + " ").append(Component.translatable("gui.mechanical.gem_bench.durability")));
        Component unique = uniqueLine(gem);
        if (unique != null) all.add(unique);
        MutableComponent parts = Component.empty();
        for (int i = 0; i < all.size(); i++) parts.append(i == 0 ? Component.empty() : Component.literal(", ")).append(all.get(i));
        return Component.translatable("tooltip.mechanical.tool_gem", parts).withStyle(ChatFormatting.GOLD);
    }

    static boolean ready(ItemStack tool) {
        return tool.is(TOOLS) && !tool.has(Jewelry.JEWEL.get());
    }

    /** Why the three pieces make nothing (null when they do, or when one is still missing). */
    public static @Nullable Component problem(ItemStack tool, ItemStack gem, ItemStack chisel) {
        if (tool.isEmpty() || gem.isEmpty()) return null;
        if (tool.has(Jewelry.JEWEL.get())) return Component.translatable("gui.mechanical.gem_bench.set_already");
        // shortcut: no chisel can work magic yet, so magic gems always stop here; let that chisel through once it exists
        if (effectOf(gem) == null) return Component.translatable("gui.mechanical.gem_bench.magic");
        int need = chiselTier(tool);
        if (chisel.isEmpty() || !chisel.is(CHISELS) || ToolParts.tier(chisel.getItem()) < need)
            return Component.translatable("gui.mechanical.gem_bench.chisel", Component.translatable("gui.mechanical.gem_bench.chisel." + need));
        return null;
    }

    /** The tool with the gem set in, or empty when {@link #problem} or a missing piece stops it. */
    public static ItemStack set(ItemStack tool, ItemStack gem, ItemStack chisel) {
        if (!ready(tool) || gem.isEmpty() || chisel.isEmpty() || problem(tool, gem, chisel) != null) return ItemStack.EMPTY;
        Jewelry.Jewel jewel = Jewelry.gemOf(gem);
        Effect effect = EFFECTS.get(jewel.gem());
        int colour = Jewelry.BONUSES.get(jewel.gem()).colour();
        ItemStack out = tool.copyWithCount(1);
        out.set(Jewelry.JEWEL.get(), jewel);
        ItemAttributeModifiers mods = out.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY);
        for (int i = 0; i < effect.stats().size(); i++) {
            Stat s = effect.stats().get(i);
            mods = mods.withModifierAdded(s.attribute(), new AttributeModifier(Identifier.fromNamespaceAndPath(MODID, "tool_gem/" + jewel.gem() + "/" + i), s.amount(), s.op()),
                    EquipmentSlotGroup.MAINHAND);
        }
        out.set(DataComponents.ATTRIBUTE_MODIFIERS, mods);
        if (effect.durability() > 0 && out.isDamageableItem()) out.set(DataComponents.MAX_DAMAGE, (int) Math.round(out.getMaxDamage() * (1 + effect.durability())));
        if (jewel.gem().equals("diamond")) tierUp(out);
        CustomModelData old = out.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY);
        out.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(old.floats(), List.of(true), old.strings(), List.of(colour)));
        List<Component> lore = new ArrayList<>(List.of(Component.translatable("item.mechanical.tool_gem", Jewelry.gemItem(jewel).getName(new ItemStack(Jewelry.gemItem(jewel))))
                .withColor(colour)));
        Component unique = uniqueLine(gem);
        if (unique != null) lore.add(unique.copy().withStyle(ChatFormatting.GOLD));
        out.set(DataComponents.LORE, new ItemLore(lore));
        if (out.getRarity().ordinal() < Rarity.RARE.ordinal()) out.set(DataComponents.RARITY, Rarity.RARE);
        return out;
    }

    /** Harvest levels in order: each "incorrect for" tag a tool's deny rule names, weakest first. */
    private static final List<TagKey<Block>> HARVEST = List.of(BlockTags.INCORRECT_FOR_WOODEN_TOOL, BlockTags.INCORRECT_FOR_STONE_TOOL,
            BlockTags.INCORRECT_FOR_COPPER_TOOL, Bronze.INCORRECT_FOR_BRONZE_TOOL, BlockTags.INCORRECT_FOR_IRON_TOOL, BlockTags.INCORRECT_FOR_DIAMOND_TOOL,
            BlockTags.INCORRECT_FOR_NETHERITE_TOOL);

    /** Diamond: the tool's deny rule moves one harvest level up, so it mines what the next tier mines (the top tier stays). */
    static void tierUp(ItemStack tool) {
        Tool t = tool.get(DataComponents.TOOL);
        if (t == null) return;
        List<Tool.Rule> rules = new ArrayList<>();
        for (Tool.Rule r : t.rules()) {
            int at = r.blocks().unwrapKey().map(k -> k.equals(BlockTags.INCORRECT_FOR_GOLD_TOOL) ? 0 : HARVEST.indexOf(k)).orElse(-1);
            boolean deny = r.correctForDrops().isPresent() && !r.correctForDrops().get();
            rules.add(deny && at >= 0 && at + 1 < HARVEST.size() ? new Tool.Rule(BuiltInRegistries.BLOCK.getOrThrow(HARVEST.get(at + 1)), r.speed(), r.correctForDrops()) : r);
        }
        tool.set(DataComponents.TOOL, new Tool(rules, t.defaultMiningSpeed(), t.damagePerBlock(), t.canDestroyBlocksInCreative()));
    }

    // ---------------------------------------------------------------- effects of a set gem, held in the main hand

    /** The gem set in this tool, or null. */
    public static @Nullable String setGem(ItemStack tool) {
        Jewelry.Jewel jewel = tool.is(TOOLS) ? tool.get(Jewelry.JEWEL.get()) : null;
        return jewel == null ? null : jewel.gem();
    }

    static boolean holds(@Nullable Entity entity, String gem) {
        return entity instanceof LivingEntity living && gem.equals(setGem(living.getMainHandItem()));
    }

    /** Garnet and Citrine: cold insulation of the held tool (Temperature adds it to what is worn). */
    public static float warmth(ItemStack held) {
        String gem = setGem(held);
        return "garnet".equals(gem) ? 0.10F : "citrine".equals(gem) ? 0.20F : 0;
    }

    /** Amber: skill XP while held, a tenth more (Skills#addXp). */
    public static int xp(Player player, int amount) {
        return holds(player, "amber") ? Math.round(amount * 1.1F) : amount;
    }

    /** Sapphire: a use that would cost durability costs none, 30% of the time (EnchantmentHelperMixin). */
    public static boolean spares(ServerLevel level, ItemStack tool) {
        return "sapphire".equals(setGem(tool)) && level.getRandom().nextFloat() < 0.3F;
    }

    /** Moonstone: the light the held tool gives (client DynamicLights). */
    public static int light(ItemStack tool) {
        return "moonstone".equals(setGem(tool)) ? 10 : 0;
    }

    /** Ore for Emerald and Fluorite: what pays Mining XP as ore (SkillHooks). */
    private static final TagKey<Block> ORES = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(MODID, "mining_xp_ores"));

    /** Turquoise, Peridot and Emerald: a chance of one more of what the block drops. */
    @SubscribeEvent
    static void onDrops(BlockDropsEvent event) {
        String gem = setGem(event.getTool());
        if (gem == null || event.getDrops().isEmpty()) return;
        BlockState state = event.getState();
        float chance = switch (gem) {
            case "turquoise" -> 0.10F;
            case "peridot" -> state.is(BlockTags.CROPS) || state.is(BlockTags.LEAVES) ? 0.25F : 0;
            case "emerald" -> state.is(ORES) ? 0.20F : 0;
            default -> 0;
        };
        if (chance > 0 && event.getLevel().getRandom().nextFloat() < chance) SkillPerks.addExtra(event);
    }

    /** Rose Quartz heals half a heart one hit in ten; Ruby heals 15% of the damage dealt. */
    @SubscribeEvent
    static void onHit(LivingDamageEvent.Post event) {
        if (!(event.getSource().getDirectEntity() instanceof Player player) || player.level().isClientSide() || event.getHealthDamage() <= 0) return;
        if (holds(player, "ruby")) player.heal(event.getHealthDamage() * 0.15F);
        else if (holds(player, "rose_quartz") && player.getRandom().nextFloat() < 0.1F) player.heal(1);
    }

    /** Bloodstone: a kill heals a heart. */
    @SubscribeEvent
    static void onKill(LivingDeathEvent event) {
        if (event.getSource().getEntity() instanceof Player player && !player.level().isClientSide() && holds(player, "bloodstone")) player.heal(2);
    }

    /** Fluorite: every two seconds the ore within 6 blocks glimmers, for the holder only. */
    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 40 != 0 || !holds(player, "fluorite")) return;
        ServerLevel level = player.level();
        int shown = 0;
        for (BlockPos pos : BlockPos.betweenClosed(player.blockPosition().offset(-6, -6, -6), player.blockPosition().offset(6, 6, 6))) {
            if (!level.getBlockState(pos).is(ORES)) continue;
            level.sendParticles(player, ParticleTypes.WAX_ON, true, false, pos.getX() + 0.5, pos.getY() + 0.5, pos.getZ() + 0.5, 4, 0.35, 0.35, 0.35, 0);
            if (++shown >= 12) return;
        }
    }

    /** The bench: legs, a top with a leather gem pad, a vise and a lens (MoldBenchBlock's facing and outline). */
    public static class GemBenchBlock extends MoldBenchBlock {
        private static final Component TITLE = Component.translatable("container.mechanical.gem_bench");

        public GemBenchBlock(Properties properties) {
            super(properties);
        }

        @Override
        protected MenuProvider getMenuProvider(BlockState state, Level level, BlockPos pos) {
            return new SimpleMenuProvider((id, inventory, player) -> new Menu(id, inventory, ContainerLevelAccess.create(level, pos)), TITLE);
        }
    }

    /** Slot 0 the tool, 1 the Flawless gem, 2 the chisel (loses 1 durability), 3 the result; then the inventory. */
    public static class Menu extends AbstractContainerMenu {
        public static final int TOOL = 0, GEM = 1, CHISEL = 2, RESULT = 3, INV = 4;
        /** Where the screen draws the pockets (GemBenchScreen): the three inputs in a row, the result after the arrow. */
        public static final int INPUT_X = 52, INPUT_Y = 30, INPUT_STEP = 24, RESULT_X = 168, RESULT_Y = 30, INVENTORY_X = 40, INVENTORY_Y = 220;

        private final ContainerLevelAccess access;
        private final ResultContainer result = new ResultContainer();
        private final SimpleContainer inputs = new SimpleContainer(3) {
            @Override
            public void setChanged() {
                super.setChanged();
                Menu.this.slotsChanged(this);
            }
        };

        public Menu(int containerId, Inventory inventory) {
            this(containerId, inventory, ContainerLevelAccess.NULL);
        }

        public Menu(int containerId, Inventory inventory, ContainerLevelAccess access) {
            super(MENU.get(), containerId);
            this.access = access;
            input(TOOL, GemBench::ready);
            input(GEM, s -> s.is(GEMS) || s.is(MAGIC));
            input(CHISEL, s -> s.is(CHISELS));
            addSlot(new Slot(result, 0, RESULT_X, RESULT_Y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return false;
                }

                @Override
                public void onTake(Player player, ItemStack carried) {
                    ItemStack chisel = inputs.getItem(CHISEL);
                    if (player.level() instanceof ServerLevel level) chisel.hurtAndBreak(1, level, player instanceof ServerPlayer sp ? sp : null, item -> {});
                    inputs.setItem(CHISEL, chisel); // the worn (or broken) chisel shows at once
                    if (player instanceof ServerPlayer sp) crafted(sp, carried);
                    inputs.removeItem(GEM, 1);
                    inputs.removeItem(TOOL, 1);
                    super.onTake(player, carried);
                }
            });
            addStandardInventorySlots(inventory, INVENTORY_X, INVENTORY_Y);
        }

        private void input(int index, Predicate<ItemStack> takes) {
            addSlot(new Slot(inputs, index, INPUT_X + index * INPUT_STEP, INPUT_Y) {
                @Override
                public boolean mayPlace(ItemStack stack) {
                    return takes.test(stack);
                }

                @Override
                public int getMaxStackSize() {
                    return index == GEM ? 64 : 1;
                }
            });
        }

        @Override
        public void slotsChanged(Container container) {
            result.setItem(0, set(inputs.getItem(TOOL), inputs.getItem(GEM), inputs.getItem(CHISEL)));
            broadcastChanges();
        }

        @Override
        public ItemStack quickMoveStack(Player player, int index) {
            Slot slot = slots.get(index);
            if (!slot.hasItem()) return ItemStack.EMPTY;
            ItemStack stack = slot.getItem(), copy = stack.copy();
            if (index == RESULT) {
                if (!moveItemStackTo(stack, INV, INV + 36, true)) return ItemStack.EMPTY;
                slot.onQuickCraft(stack, copy);
            } else if (index < INV) {
                if (!moveItemStackTo(stack, INV, INV + 36, false)) return ItemStack.EMPTY;
            } else {
                int to = ready(stack) ? TOOL : stack.is(GEMS) ? GEM : stack.is(CHISELS) ? CHISEL : -1;
                if (to < 0 || !moveItemStackTo(stack, to, to + 1, false)) return ItemStack.EMPTY;
            }
            if (stack.isEmpty()) slot.setByPlayer(ItemStack.EMPTY);
            else slot.setChanged();
            if (stack.getCount() == copy.getCount()) return ItemStack.EMPTY;
            slot.onTake(player, stack);
            return copy;
        }

        @Override
        public boolean canTakeItemForPickAll(ItemStack carried, Slot target) {
            return target.container != result && super.canTakeItemForPickAll(carried, target);
        }

        @Override
        public boolean stillValid(Player player) {
            return stillValid(access, player, GEM_BENCH.get());
        }

        @Override
        public void removed(Player player) {
            super.removed(player);
            access.execute((level, pos) -> clearContainer(player, inputs));
        }
    }

    /** Called when a socketed tool is taken: Smithing and Gold Smithing XP (more for better tools) and the advancement. */
    static void crafted(ServerPlayer player, ItemStack tool) {
        Skills.addXp(player, Skill.SMITHING, 40 + 20 * chiselTier(tool));
        Skills.addXp(player, Skill.GOLD_SMITHING, 60 + 30 * chiselTier(tool));
        Skills.award(player, "bronze_age/gem_set");
    }

    private GemBench() {}
}
