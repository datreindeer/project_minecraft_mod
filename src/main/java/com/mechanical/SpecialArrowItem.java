package com.mechanical;

import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.projectile.arrow.AbstractArrow;
import net.minecraft.world.item.ArrowItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;

/**
 * Arrows from the fletching table: a normal arrow with a different base damage (vanilla 2.0), optionally burning
 * (sets what it hits on fire). The arrow remembers its item, so picking it up gives this arrow back.
 */
public class SpecialArrowItem extends ArrowItem {
    private final double damage;
    private final boolean fire;

    public SpecialArrowItem(Properties properties, double damage, boolean fire) {
        super(properties);
        this.damage = damage;
        this.fire = fire;
    }

    public double damage() {
        return damage;
    }

    public boolean fire() {
        return fire;
    }

    /** The base damage an arrow stack gives its arrow: its tip's and parts' ({@link ArrowParts}), less for Poor Bronze. */
    public static double baseDamage(ItemStack stack) {
        return ArrowParts.stats(stack).damage();
    }

    @Override
    public AbstractArrow createArrow(Level level, ItemStack stack, LivingEntity owner, ItemStack weapon) {
        AbstractArrow arrow = super.createArrow(level, stack, owner, weapon);
        arrow.setBaseDamage(baseDamage(stack));
        if (fire) arrow.igniteForSeconds(100);
        return arrow;
    }
}
