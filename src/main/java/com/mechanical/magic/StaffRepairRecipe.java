package com.mechanical.magic;

import org.jspecify.annotations.Nullable;

import com.mechanical.people.MagicGoods;
import com.mojang.serialization.MapCodec;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.crafting.CraftingInput;
import net.minecraft.world.item.crafting.CustomRecipe;
import net.minecraft.world.item.crafting.RecipeSerializer;
import net.minecraft.world.level.Level;

/**
 * A damaged staff and 1-4 dust in a crafting grid: each Arcane Dust gives back 25% of its durability, each Superior Arcane Dust
 * 50%. Its staff_parts stay as they were (docs/staff-crafting-plan.md, "Reparera staffs").
 */
public class StaffRepairRecipe extends CustomRecipe {
    public static final StaffRepairRecipe INSTANCE = new StaffRepairRecipe();
    public static final RecipeSerializer<StaffRepairRecipe> SERIALIZER = new RecipeSerializer<>(MapCodec.unit(INSTANCE),
            StreamCodec.<RegistryFriendlyByteBuf, StaffRepairRecipe>unit(INSTANCE));

    /** Share of max durability one dust gives back, 0 if it isn't a repair dust. */
    public static double share(ItemStack dust) {
        return dust.is(MagicGoods.ARCANE_DUST.get()) ? 0.25 : dust.is(MagicGoods.SUPERIOR_ARCANE_DUST.get()) ? 0.5 : 0;
    }

    /** The repaired staff, or null when the grid isn't one damaged staff and 1-4 dust. */
    public static @Nullable ItemStack repaired(CraftingInput input) {
        ItemStack staff = null;
        int dusts = 0;
        double share = 0;
        for (int i = 0; i < input.size(); i++) {
            ItemStack stack = input.getItem(i);
            if (stack.isEmpty()) continue;
            if (stack.is(Staffs.MAGE_STAFF.get())) {
                if (staff != null) return null;
                staff = stack;
            } else if (share(stack) > 0) {
                dusts++;
                share += share(stack);
            } else return null;
        }
        if (staff == null || !staff.isDamaged() || dusts < 1 || dusts > 4) return null;
        ItemStack out = staff.copyWithCount(1);
        out.setDamageValue(Math.max(0, staff.getDamageValue() - (int) Math.round(staff.getMaxDamage() * share)));
        return out;
    }

    @Override
    public boolean matches(CraftingInput input, Level level) {
        return repaired(input) != null;
    }

    @Override
    public ItemStack assemble(CraftingInput input) {
        ItemStack out = repaired(input);
        return out == null ? ItemStack.EMPTY : out;
    }

    @Override
    public RecipeSerializer<StaffRepairRecipe> getSerializer() {
        return SERIALIZER;
    }
}
