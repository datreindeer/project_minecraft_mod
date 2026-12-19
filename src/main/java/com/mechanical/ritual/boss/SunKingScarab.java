package com.mechanical.ritual.boss;

import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.goal.FloatGoal;
import net.minecraft.world.entity.ai.goal.MeleeAttackGoal;
import net.minecraft.world.entity.ai.goal.target.NearestAttackableTargetGoal;
import net.minecraft.world.entity.monster.Silverfish;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * A scarab of the Sun-Scoured King's swarm: a silverfish's body under a beetle's shell (its own skin), small, quick and weak.
 * It never hides in stone and never wakes others: it only runs at the nearest player.
 */
public class SunKingScarab extends Silverfish {
    public SunKingScarab(EntityType<? extends SunKingScarab> type, Level level) {
        super(type, level);
    }

    @Override
    protected void registerGoals() {
        goalSelector.addGoal(1, new FloatGoal(this));
        goalSelector.addGoal(4, new MeleeAttackGoal(this, 1.0, false));
        targetSelector.addGoal(2, new NearestAttackableTargetGoal<>(this, Player.class, false));
    }

    @Override
    public boolean removeWhenFarAway(double distSqr) {
        return false;
    }
}
