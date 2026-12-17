package com.mechanical.hostile;

import net.minecraft.util.RandomSource;
import net.minecraft.world.DifficultyInstance;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.monster.zombie.Zombie;
import net.minecraft.world.level.Level;

/** The rare Draugr who cut the runes: he throws one ({@link DraugrGoals.Throw}) where the others leap. All else as the Draugr. */
public class RunicDraugr extends Zombie {
    public static final int GLOW = 0xB06CFF;

    public RunicDraugr(EntityType<? extends RunicDraugr> type, Level level) {
        super(type, level);
        xpReward = 12;
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Zombie.createAttributes().add(Attributes.MAX_HEALTH, 34).add(Attributes.ATTACK_DAMAGE, 4).add(Attributes.ARMOR, 4);
    }

    @Override
    protected boolean convertsInWater() {
        return false;
    }

    /** He carries stone, nothing else. */
    @Override
    protected void populateDefaultEquipmentSlots(RandomSource random, DifficultyInstance difficulty) {}
}
