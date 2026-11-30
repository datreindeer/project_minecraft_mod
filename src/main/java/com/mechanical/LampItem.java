package com.mechanical;

import com.mechanical.wildlife.coast.CoastFauna;
import com.mechanical.wildlife.coast.OilLampBlock;

import net.minecraft.core.component.DataComponents;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BlockItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.component.BlockItemStateProperties;
import net.minecraft.world.level.Level;

/**
 * An Oil Lamp, Alabaster Lamp or Bronze Lantern carried in the hand. It keeps its fuel and flame in the block-state
 * component (the loot table copies them when it is picked up, placing puts them back), shows the fuel as a bar, and lights
 * the way while held (client.DynamicLights). Use it in the air with lamp fuel in the other hand to fill it, or a Fire
 * Drill, Flint and Steel or Torch there to light it; held, it burns a fill in ~7 minutes and chokes in air it can't
 * take (Air).
 */
public class LampItem extends BlockItem {
    public LampItem(OilLampBlock block, Properties properties) {
        super(block, properties);
    }

    public OilLampBlock lamp() {
        return (OilLampBlock) getBlock();
    }

    private static BlockItemStateProperties props(ItemStack stack) {
        return stack.getOrDefault(DataComponents.BLOCK_STATE, BlockItemStateProperties.EMPTY);
    }

    public static int fuel(ItemStack stack) {
        Integer fuel = props(stack).get(OilLampBlock.FUEL);
        return fuel == null ? 0 : fuel;
    }

    public static boolean lit(ItemStack stack) {
        return Boolean.TRUE.equals(props(stack).get(OilLampBlock.LIT)) && fuel(stack) > 0;
    }

    public static void set(ItemStack stack, int fuel, boolean lit) {
        stack.set(DataComponents.BLOCK_STATE, props(stack).with(OilLampBlock.FUEL, fuel).with(OilLampBlock.LIT, lit && fuel > 0));
    }

    /** Light it gives in the hand (0 when out). */
    public static int light(ItemStack stack) {
        return stack.getItem() instanceof LampItem lamp && lit(stack)
                ? lamp.getBlock().defaultBlockState().setValue(OilLampBlock.FUEL, 1).setValue(OilLampBlock.LIT, true).getLightEmission() : 0;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        ItemStack lamp = player.getItemInHand(hand), other = player.getItemInHand(hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
        int fuel = fuel(lamp);
        if (other.is(CoastFauna.LAMP_FUEL) && fuel < OilLampBlock.MAX_FUEL) {
            if (!level.isClientSide()) {
                other.consume(1, player);
                set(lamp, fuel + 1, lit(lamp));
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.HONEY_BLOCK_PLACE, SoundSource.PLAYERS, 0.6F, 0.8F);
            }
            return InteractionResult.SUCCESS;
        }
        if (UnlitTorchBlock.lights(other) && !lit(lamp) && fuel > 0) {
            if (!lamp().copesWith().allows(Air.quality(level, player.blockPosition().above()))) {
                player.sendOverlayMessage(Component.translatable("message.mechanical.air.lamp_out"));
                return InteractionResult.FAIL;
            }
            if (!level.isClientSide()) {
                set(lamp, fuel, true);
                level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.5F, 1.6F);
                if (other.isDamageableItem()) other.hurtAndBreak(1, player, hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND);
            }
            return InteractionResult.SUCCESS;
        }
        return super.use(level, player, hand);
    }

    @Override
    public boolean isBarVisible(ItemStack stack) {
        return true;
    }

    @Override
    public int getBarWidth(ItemStack stack) {
        return Math.round(13.0F * fuel(stack) / OilLampBlock.MAX_FUEL);
    }

    @Override
    public int getBarColor(ItemStack stack) {
        return lit(stack) ? 0xFFB040 : 0xA08050;
    }
}
