package com.mechanical;

import net.minecraft.core.Direction;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.StandingAndWallBlockItem;
import net.minecraft.world.item.context.UseOnContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * A torch that burnt out in the hand (Air) or was picked up unlit. It places as the Unlit Torch block. Relight the whole
 * stack by using it on a fire (campfire, fire pit, torch, fire, lava), or in the air with a Fire Drill, Flint and Steel or
 * a lit Torch in the other hand.
 */
public class UnlitTorchItem extends StandingAndWallBlockItem {
    public UnlitTorchItem(Properties properties) {
        super(Mechanical.UNLIT_TORCH.get(), Mechanical.UNLIT_WALL_TORCH.get(), Direction.DOWN, properties);
    }

    static boolean burning(BlockState state) {
        return state.is(BlockTags.FIRE) || state.is(Blocks.LAVA) || Air.unlit(state) != null
                || state.hasProperty(BlockStateProperties.LIT) && state.getValue(BlockStateProperties.LIT);
    }

    private static void relight(Level level, Player player, InteractionHand hand) {
        if (level.isClientSide()) return;
        player.setItemInHand(hand, new ItemStack(Items.TORCH, player.getItemInHand(hand).getCount()));
        level.playSound(null, player.getX(), player.getY(), player.getZ(), SoundEvents.FIRECHARGE_USE, SoundSource.PLAYERS, 0.5F, 1.4F);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (context.getPlayer() == null || !burning(context.getLevel().getBlockState(context.getClickedPos()))) return super.useOn(context);
        relight(context.getLevel(), context.getPlayer(), context.getHand());
        return InteractionResult.SUCCESS;
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        InteractionHand otherHand = hand == InteractionHand.MAIN_HAND ? InteractionHand.OFF_HAND : InteractionHand.MAIN_HAND;
        ItemStack other = player.getItemInHand(otherHand);
        if (!UnlitTorchBlock.lights(other)) return super.use(level, player, hand);
        if (!level.isClientSide() && other.isDamageableItem()) other.hurtAndBreak(1, player, otherHand);
        relight(level, player, hand);
        return InteractionResult.SUCCESS;
    }
}
