package com.mechanical.equipment;

import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.level.Level;

/**
 * Rune Pouch: 4 slots for runes (16 each), worn in a Hip slot (see {@link RunePouch}). Kept like a {@link QuiverItem}'s arrows:
 * on the item itself. Right-click in hand to open it; worn, press B.
 */
public class RunePouchItem extends Item {
    public RunePouchItem(Properties properties) {
        super(properties);
    }

    @Override
    public InteractionResult use(Level level, Player player, InteractionHand hand) {
        if (!level.isClientSide()) PackMenu.openHeld(player, hand);
        return InteractionResult.SUCCESS;
    }
}
