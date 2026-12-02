package com.mechanical;

import static com.mechanical.Mechanical.BLOCKS;
import static com.mechanical.Mechanical.ITEMS;
import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.Set;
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
import net.neoforged.neoforge.registries.DeferredBlock;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * The Gem Bench: a Flawless gem is chiselled into a tool, which then carries the gem's {@link Jewelry#BONUSES bonus} in the main
 * hand (and shows it: custom_model_data flag 0 + colour 0, read by the overlay layers of scripts/gen_tool_parts.py). Only tools of the
 * tag {@code mechanical:gem_tools} (every Tool Station tool) and only gems whose bonus helps that tool: mining bonuses need a tool with
 * mining rules, attack bonuses one with attack damage. A tool takes one gem, for good. The chisel must be as good as the tool:
 * Bronze up to tier 2, Iron for tier 3, Steel above. Three typed inputs and the result ({@link Menu}); the screen shows the tool's
 * stats with what the gem adds before it is taken. Data, model and textures: scripts/gen_gembench.py.
 */
public final class GemBench {
    public static final DeferredBlock<GemBenchBlock> GEM_BENCH = BLOCKS.registerBlock("gem_bench", GemBenchBlock::new, p -> p
            .mapColor(MapColor.WOOD).strength(2.5F).sound(SoundType.WOOD).noOcclusion().ignitedByLava());
    public static final DeferredItem<BlockItem> GEM_BENCH_ITEM = ITEMS.registerSimpleBlockItem("gem_bench", GEM_BENCH);
    public static final Supplier<MenuType<Menu>> MENU = Mechanical.MENUS.register("gem_bench", () -> new MenuType<>(Menu::new, FeatureFlags.VANILLA_SET));

    public static final TagKey<Item> TOOLS = tag("gem_tools"), GEMS = tag("flawless_gems"), CHISELS = tag("chisels");
    public static final Set<Holder<Attribute>> MINING = Set.of(Attributes.MINING_EFFICIENCY, Attributes.BLOCK_BREAK_SPEED,
            Attributes.SUBMERGED_MINING_SPEED, Attributes.BLOCK_INTERACTION_RANGE);
    public static final Set<Holder<Attribute>> COMBAT = Set.of(Attributes.ATTACK_DAMAGE, Attributes.ATTACK_SPEED, Attributes.ENTITY_INTERACTION_RANGE);

    private static TagKey<Item> tag(String path) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, path));
    }

    public static void init() {}

    /** Chisel tier a tool needs: Bronze (2) for stone, copper and bronze, then its own tier up to Steel (4). */
    static int chiselTier(ItemStack tool) {
        return Math.clamp(ToolParts.tier(tool.getItem()), 2, 4);
    }

    public static boolean hasAttack(ItemStack tool) {
        return tool.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).modifiers().stream()
                .anyMatch(e -> e.matches(Attributes.ATTACK_DAMAGE, Item.BASE_ATTACK_DAMAGE_ID));
    }

    /** The bonus this gem gives this tool, or null when it is not a Flawless gem or its bonus helps nothing here. */
    public static Jewelry.@Nullable Bonus bonusFor(ItemStack tool, ItemStack gem) {
        Jewelry.Jewel jewel = Jewelry.gemOf(gem);
        Jewelry.Bonus bonus = jewel == null || !jewel.flawless() ? null : Jewelry.BONUSES.get(jewel.gem());
        if (bonus == null || bonus.attribute() == null) return null;
        if (MINING.contains(bonus.attribute())) return tool.has(DataComponents.TOOL) ? bonus : null;
        return COMBAT.contains(bonus.attribute()) && hasAttack(tool) ? bonus : null;
    }

    /** "+4", "+0.4" or "+20%" (a multiplier). */
    public static String plus(Jewelry.Bonus bonus) {
        double a = bonus.flawless();
        String value = bonus.op() == AttributeModifier.Operation.ADD_MULTIPLIED_BASE ? Math.round(a * 100) + "%" : a == Math.rint(a) ? String.valueOf((int) a) : String.valueOf(a);
        return (a > 0 ? "+" : "") + value;
    }

    /** A Flawless gem's tooltip line: what it gives set in a mining tool or a weapon at the Gem Bench, or that it fits no tool. */
    public static Component toolTip(ItemStack gem) {
        Jewelry.Jewel jewel = Jewelry.gemOf(gem);
        Jewelry.Bonus bonus = jewel == null ? null : Jewelry.BONUSES.get(jewel.gem());
        if (bonus == null || bonus.attribute() == null || !MINING.contains(bonus.attribute()) && !COMBAT.contains(bonus.attribute()))
            return Component.translatable("tooltip.mechanical.tool_gem.none").withStyle(net.minecraft.ChatFormatting.DARK_GRAY);
        return Component.translatable(MINING.contains(bonus.attribute()) ? "tooltip.mechanical.tool_gem.mining" : "tooltip.mechanical.tool_gem.weapon",
                plus(bonus), Component.translatable(bonus.attribute().value().getDescriptionId())).withStyle(net.minecraft.ChatFormatting.GOLD);
    }

    static boolean ready(ItemStack tool) {
        return tool.is(TOOLS) && !tool.has(Jewelry.JEWEL.get());
    }

    /** Why the three pieces make nothing (null when they do, or when one is still missing). */
    public static @Nullable Component problem(ItemStack tool, ItemStack gem, ItemStack chisel) {
        if (tool.isEmpty() || gem.isEmpty()) return null;
        if (tool.has(Jewelry.JEWEL.get())) return Component.translatable("gui.mechanical.gem_bench.set_already");
        if (bonusFor(tool, gem) == null) return Component.translatable("gui.mechanical.gem_bench.no_use");
        int need = chiselTier(tool);
        if (chisel.isEmpty() || !chisel.is(CHISELS) || ToolParts.tier(chisel.getItem()) < need)
            return Component.translatable("gui.mechanical.gem_bench.chisel", Component.translatable("gui.mechanical.gem_bench.chisel." + need));
        return null;
    }

    /** The tool with the gem set in, or empty when {@link #problem} or a missing piece stops it. */
    public static ItemStack set(ItemStack tool, ItemStack gem, ItemStack chisel) {
        if (!ready(tool) || gem.isEmpty() || chisel.isEmpty() || problem(tool, gem, chisel) != null) return ItemStack.EMPTY;
        Jewelry.Jewel jewel = Jewelry.gemOf(gem);
        Jewelry.Bonus bonus = Jewelry.BONUSES.get(jewel.gem());
        ItemStack out = tool.copyWithCount(1);
        out.set(Jewelry.JEWEL.get(), jewel);
        out.set(DataComponents.ATTRIBUTE_MODIFIERS, out.getOrDefault(DataComponents.ATTRIBUTE_MODIFIERS, ItemAttributeModifiers.EMPTY).withModifierAdded(bonus.attribute(),
                new AttributeModifier(Identifier.fromNamespaceAndPath(MODID, "tool_gem/" + jewel.gem()), bonus.flawless(), bonus.op()), EquipmentSlotGroup.MAINHAND));
        CustomModelData old = out.getOrDefault(DataComponents.CUSTOM_MODEL_DATA, CustomModelData.EMPTY);
        out.set(DataComponents.CUSTOM_MODEL_DATA, new CustomModelData(old.floats(), List.of(true), old.strings(), List.of(bonus.colour())));
        out.set(DataComponents.LORE, new ItemLore(List.of(Component.translatable("item.mechanical.tool_gem", Jewelry.gemItem(jewel).getName(new ItemStack(Jewelry.gemItem(jewel))))
                .withColor(bonus.colour()))));
        if (out.getRarity().ordinal() < Rarity.RARE.ordinal()) out.set(DataComponents.RARITY, Rarity.RARE);
        return out;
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
        public static final int INPUT_X = 52, INPUT_Y = 30, INPUT_STEP = 24, RESULT_X = 168, RESULT_Y = 30, INVENTORY_X = 40, INVENTORY_Y = 176;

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
            input(GEM, s -> s.is(GEMS));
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
