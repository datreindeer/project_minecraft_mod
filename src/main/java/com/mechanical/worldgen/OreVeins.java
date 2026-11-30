package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import com.mechanical.FirePit;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.levelgen.densityfunction.DensityFunction;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

/**
 * The big ore veins (scripts/gen_ore_veins.py, docs/caves-upgrade-plan.md fas 2). They are material rules, placed with the
 * terrain; this class only reads them back: the density function {@code mechanical:ore_vein/<metal>} is above 0 inside a
 * vein, and it can be sampled anywhere from the world seed, loaded or not. Used by the Miner's Ore Vein Map and by
 * {@link OreIndicators}. Breaking a Raw Block grants Mother Lode.
 */
@EventBusSubscriber(modid = MODID)
public final class OreVeins {
    /** A vein metal, its depth band (same as gen_ore_veins.py VEINS) and the age tier the Miner sells its map at. */
    public enum Metal {
        TIN(8, 56, 1), COPPER(-8, 48, 1), GALENA(-32, 16, 2), IRON(-48, -8, 2), GOLD(-62, -36, 2);

        public final int lo, hi, tier;
        public final ResourceKey<DensityFunction> key;

        Metal(int lo, int hi, int tier) {
            this.lo = lo;
            this.hi = hi;
            this.tier = tier;
            this.key = ResourceKey.create(Registries.DENSITY_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "ore_vein/" + id()));
        }

        public String id() {
            return name().toLowerCase(java.util.Locale.ROOT);
        }
    }

    public static final TagKey<Block> RAW_ORE_BLOCKS = TagKey.create(Registries.BLOCK, Identifier.fromNamespaceAndPath(MODID, "raw_ore_blocks"));

    /** Above 0 inside a vein of this metal (the vein's own fill share), else negative; -1 if the data is missing. */
    public static float density(ServerLevel level, Metal metal, int x, int y, int z) {
        DensityFunction f = level.registryAccess().lookupOrThrow(Registries.DENSITY_FUNCTION).getValue(metal.key);
        return f == null ? -1 : level.getChunkSource().randomState().sampleBlockValueUncached(f, x, y, z);
    }

    /** The nearest of {@code tries} random points {@code min}-{@code max} blocks off (any depth in the band) inside a vein, or null. */
    public static BlockPos find(ServerLevel level, Metal metal, BlockPos at, int min, int max, int tries, RandomSource r) {
        BlockPos best = null;
        for (int i = 0; i < tries; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = min + r.nextDouble() * (max - min);
            int x = at.getX() + (int) (Math.cos(a) * d), z = at.getZ() + (int) (Math.sin(a) * d);
            if (best != null && best.distSqr(at) <= d * d) continue;
            for (int y = metal.lo + 2; y <= metal.hi - 2; y += 3) { // veins are 3+ blocks thick
                if (density(level, metal, x, y, z) > 0) {
                    best = new BlockPos(x, y, z);
                    break;
                }
            }
        }
        return best;
    }

    @SubscribeEvent
    static void onBreak(BreakBlockEvent event) {
        if (event.getPlayer() instanceof ServerPlayer player && event.getState().is(RAW_ORE_BLOCKS)) FirePit.award(player, "bronze_age/mother_lode");
    }

    private OreVeins() {}
}
