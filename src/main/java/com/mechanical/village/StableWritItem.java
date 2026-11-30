package com.mechanical.village;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.animal.equine.Horse;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.DyedItemColor;
import net.minecraft.world.item.context.UseOnContext;

/**
 * Writ of the Mayor's Stable (a mayor's quest reward): used on the ground it brings the mayor's best horse, yours: tame,
 * saddled, in a blanket of the town's red, named after the town, faster, stronger and a better jumper than a wild one.
 */
public class StableWritItem extends Item implements MayorQuests.TownReward {
    public StableWritItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult useOn(UseOnContext context) {
        if (!(context.getLevel() instanceof ServerLevel level) || context.getPlayer() == null) return InteractionResult.SUCCESS;
        BlockPos at = context.getClickedPos().relative(context.getClickedFace());
        Horse horse = net.minecraft.world.entity.EntityTypes.HORSE.create(level, EntitySpawnReason.TRIGGERED);
        if (horse == null) return InteractionResult.FAIL;
        horse.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 0.5, context.getPlayer().getYRot(), 0);
        horse.finalizeSpawn(level, level.getCurrentDifficultyAt(at), EntitySpawnReason.TRIGGERED, null);
        horse.tameWithName(context.getPlayer());
        horse.getAttribute(Attributes.MAX_HEALTH).setBaseValue(30);
        horse.setHealth(30);
        horse.getAttribute(Attributes.MOVEMENT_SPEED).setBaseValue(0.3375);
        horse.getAttribute(Attributes.JUMP_STRENGTH).setBaseValue(1.0);
        horse.setItemSlot(EquipmentSlot.SADDLE, new ItemStack(Items.SADDLE));
        ItemStack blanket = new ItemStack(Items.LEATHER_HORSE_ARMOR);
        blanket.set(net.minecraft.core.component.DataComponents.DYED_COLOR, new DyedItemColor(0x9E2A2B));
        horse.setItemSlot(EquipmentSlot.BODY, blanket);
        horse.setPersistenceRequired();
        ItemStack writ = context.getItemInHand();
        var lore = writ.get(net.minecraft.core.component.DataComponents.LORE);
        horse.setCustomName(lore != null && !lore.lines().isEmpty() && lore.lines().getFirst().getContents() instanceof net.minecraft.network.chat.contents.TranslatableContents t
                && t.getArgs().length > 0 && t.getArgs()[0] instanceof Component town
                ? Component.translatable("entity.mechanical.mayors_horse.named", town) : Component.translatable("entity.mechanical.mayors_horse"));
        level.addFreshEntity(horse);
        level.playSound(null, at, SoundEvents.HORSE_AMBIENT, SoundSource.NEUTRAL, 1.0F, 1.0F);
        writ.shrink(1);
        if (context.getPlayer() instanceof net.minecraft.server.level.ServerPlayer sp) Towns.award(sp, "mayors_horse");
        return InteractionResult.SUCCESS;
    }
}
