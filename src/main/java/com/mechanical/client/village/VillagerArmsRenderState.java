package com.mechanical.client.village;

import org.jspecify.annotations.Nullable;

import net.minecraft.client.renderer.entity.state.HumanoidRenderState;
import net.minecraft.client.renderer.entity.state.VillagerDataHolderRenderState;
import net.minecraft.world.entity.npc.villager.VillagerData;

/** What VillagerArmsModel draws: a humanoid's arm and item state plus the villager's head shake and data (null for non-villagers). */
public class VillagerArmsRenderState extends HumanoidRenderState implements VillagerDataHolderRenderState {
    public boolean isUnhappy;
    public @Nullable VillagerData villagerData;

    @Override
    public @Nullable VillagerData getVillagerData() {
        return villagerData;
    }
}
