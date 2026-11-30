package com.mechanical.people;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;

/**
 * Growing tribes, phase 3 (docs/growing-tribes-plan.md, part B): NPCs of a camp with a {@link Warehouse} break blocks as a
 * player does. As long as a player with the same tool would take, the cracks showing; the block drops what it drops for a
 * player; they pick up what fell into their {@link Tribesperson#pack}.
 */
final class NpcBreaking {
    /** Dropped items younger than this (ticks) count as just fallen: NPCs never take what lay there before. */
    static final int FRESH = 60;

    private NpcBreaking() {}

    /** Ticks a player holding {@code tool} on the ground takes to break {@code st} (no effects or enchantments); -1 if it can't be broken. */
    static int ticks(BlockState st, BlockGetter level, BlockPos pos, ItemStack tool) {
        float hardness = st.getDestroySpeed(level, pos);
        if (hardness < 0) return -1;
        if (hardness == 0) return 1;
        boolean harvests = !st.requiresCorrectToolForDrops() || tool.isCorrectToolForDrops(st);
        float perTick = tool.getDestroySpeed(st) / hardness / (harvests ? 30F : 100F);
        return Math.max(1, (int) Math.ceil(1 / perTick));
    }

    /** Shows {@code by}'s crack on {@code pos}: {@code done} of {@code total} ticks. */
    static void crack(ServerLevel level, Tribesperson by, BlockPos pos, int done, int total) {
        level.destroyBlockProgress(by.getId(), pos, Math.min(9, done * 10 / Math.max(1, total)));
    }

    /** Breaks the block: the drops a player with {@code tool} gets, the break sound and particles. */
    static void breakBlock(ServerLevel level, Tribesperson by, BlockPos pos, ItemStack tool) {
        BlockState st = level.getBlockState(pos);
        level.destroyBlockProgress(by.getId(), pos, -1);
        Block.dropResources(st, level, pos, level.getBlockEntity(pos), by, tool);
        level.destroyBlock(pos, false, by);
    }

    /** Takes what just fell within {@code r} of {@code pos} into {@code mob}'s pack (the pickup shows); what doesn't fit stays on the ground. */
    static void collect(Tribesperson mob, BlockPos pos, double r) {
        ServerLevel level = (ServerLevel) mob.level();
        for (ItemEntity e : level.getEntitiesOfClass(ItemEntity.class, new AABB(pos).inflate(r), e -> e.isAlive() && e.getAge() < FRESH && !e.getItem().isEmpty())) {
            ItemStack st = e.getItem();
            ItemStack rest = mob.pack.addItem(st.copy());
            int took = st.getCount() - rest.getCount();
            if (took <= 0) continue;
            mob.take(e, took);
            if (rest.isEmpty()) e.discard();
            else e.setItem(rest);
        }
    }
}
