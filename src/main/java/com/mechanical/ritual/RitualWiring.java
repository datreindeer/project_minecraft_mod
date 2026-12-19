package com.mechanical.ritual;

import com.mechanical.ritual.boss.BarrowKing;
import com.mechanical.ritual.boss.Hoarwight;
import com.mechanical.ritual.items.RitualItems;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.RandomSource;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.registries.DeferredItem;

import java.util.List;

/** Ties the real bosses and the boss loot (uniques, materials, curios, trophies) into the ritual. */
public final class RitualWiring {
    /** Chance per survivor of one unique, Level I-V. */
    static final float[] UNIQUE_CHANCE = {0.10F, 0.15F, 0.25F, 0.35F, 0.50F};

    static final String DAMAGE_TAKEN = "mechanical_ritual_damage_taken";

    public static void init() {
        RitualBosses.register("cold", Hoarwight::spawnForRitual);
        RitualBosses.register("plains", BarrowKing::spawnForRitual);
        RitualBosses.register("mountain", com.mechanical.ritual.boss.Stonehewn::spawnForRitual);
        RitualBosses.register("sand", com.mechanical.ritual.boss.SunScouredKing::spawnForRitual);
        RitualBosses.register("forest", com.mechanical.ritual.boss.Rootmother::spawnForRitual);
        RitualBosses.register("swamp", com.mechanical.ritual.boss.DrownedMother::spawnForRitual);
        RitualRewards.extraRolls.add(RitualWiring::bossLoot);
        NeoForge.EVENT_BUS.addListener((LivingIncomingDamageEvent e) -> {
            float f = e.getEntity().getPersistentData().getFloatOr(DAMAGE_TAKEN, 1F);
            if (f < 1F) e.setAmount(e.getAmount() * f);
        });
    }

    /** Plan "Boss details": uniques by level (I-II first, III-IV first two, V all three), materials 40-60 %, curios 25-35 %, trophy 10 %. */
    static void bossLoot(ServerLevel world, ServerPlayer player, int level, Ritual.Group ritualGroup, RandomSource random, List<ItemStack> into) {
        RitualItems.Group group = RitualItems.Group.valueOf(ritualGroup.name()); // the drop maps are keyed by the items' own enum
        int lvl = Math.clamp(level, 1, 5);
        if (random.nextFloat() < UNIQUE_CHANCE[lvl - 1]) {
            int allowed = lvl <= 2 ? 1 : lvl <= 4 ? 2 : 3;
            DeferredItem<?> unique = RitualItems.UNIQUES.get(group.ordinal() * 3 + random.nextInt(allowed));
            into.add(RitualItems.makeUnique(unique.get(), lvl));
        }
        for (DeferredItem<?> m : RitualItems.MATERIALS.get(group))
            if (random.nextFloat() < 0.35F + 0.05F * lvl) into.add(new ItemStack(m.get(), 1 + random.nextInt(lvl)));
        for (DeferredItem<?> c : RitualItems.CURIOS.get(group))
            if (random.nextFloat() < 0.225F + 0.025F * lvl) into.add(new ItemStack(c.get()));
        if (random.nextFloat() < 0.10F) into.add(new ItemStack(RitualItems.TROPHIES.get(group).get()));
    }

    private RitualWiring() {}
}
