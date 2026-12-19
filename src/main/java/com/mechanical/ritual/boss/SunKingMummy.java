package com.mechanical.ritual.boss;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.monster.zombie.Husk;
import net.minecraft.world.level.Level;

/** A Mummy, the Sun-Scoured King's elite from Level IV: a husk wound in old linen (its own skin), tougher and harder-hitting. */
public class SunKingMummy extends Husk {
    public SunKingMummy(EntityType<? extends SunKingMummy> type, Level level) {
        super(type, level);
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }

    /** Never a drowned or a zombie: the linen stays dry. */
    @Override
    protected boolean convertsInWater() {
        return false;
    }
}
