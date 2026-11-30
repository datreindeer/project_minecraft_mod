package com.mechanical.village;

import net.minecraft.world.item.Item;

/**
 * The Town Signet (the mayor's last reward): a gold seal ring for a Ring slot. In any town its bearer counts as the town's
 * friend at the market (the Hero of the Village price cut, renewed while worn there) and the guards greet him (TownFolk).
 */
public class TownSignetItem extends Item implements MayorQuests.TownReward {
    public TownSignetItem(Properties properties) {
        super(properties);
    }
}
