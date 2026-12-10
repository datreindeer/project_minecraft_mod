package com.mechanical.capital;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;

/**
 * Trees and shrubs on the town's open turf (docs/capital-plan.md): the banks between terraces and the strips behind the
 * houses were bare grass. One place to each {@link #CELL}-block cell, by position alone so every chunk agrees: a tree
 * of the parade's kind without its bed where the turf is wide enough and no house or wall is in its crown's way, else a
 * shrub or two. Not in the parks (their own planting), the castle, the Mage Guild's hill, the Archery Guild's range or the Melee Guild's yard.
 */
final class CapitalGroves {
    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int GROUND = PLAN.kinds.indexOf("ground");
    private static final java.util.Set<String> NOT = java.util.Set.of("castle", "magic", "outside");
    private static final int CELL = 9, CROWN = 5;

    private CapitalGroves() {}

    /** Whether plan (x, z) is the town's open turf: wild ground no city block, lane or hand-built place covers. */
    private static boolean turf(int x, int z) {
        if (PLAN.kind(x, z) != GROUND || !CapitalRelief.RELIEF_MAP.wild(x, z) || PLAN.plotDistrict(x, z) >= 0 || NOT.contains(PLAN.districtName(x, z))) return false;
        if (CapitalHouses.HOUSES.built(x, z) || CapitalHouses.HOUSES.lane(x, z) || CapitalHouses.HOUSES.harbourQuay(x, z)) return false;
        if (CapitalMeleeGuild.plot(x - 6, z - 6) || CapitalMeleeGuild.plot(x + 6, z - 6) || CapitalMeleeGuild.plot(x - 6, z + 6) || CapitalMeleeGuild.plot(x + 6, z + 6)) return false; // no crown over the Melee Guild's yard
        if (CapitalCathedral.plot(x - 6, z - 6) || CapitalCathedral.plot(x + 6, z - 6) || CapitalCathedral.plot(x - 6, z + 6) || CapitalCathedral.plot(x + 6, z + 6)) return false; // nor over the Cathedral's
        if (CapitalLibrary.plot(x - 6, z - 6) || CapitalLibrary.plot(x + 6, z - 6) || CapitalLibrary.plot(x - 6, z + 6) || CapitalLibrary.plot(x + 6, z + 6)) return false; // nor over the Library's
        if (CapitalMarket.plot(x - 6, z - 6) || CapitalMarket.plot(x + 6, z - 6) || CapitalMarket.plot(x - 6, z + 6) || CapitalMarket.plot(x + 6, z + 6)) return false; // nor over the Market Hall's
        if (CapitalCrafts.plot(x - 6, z - 6) || CapitalCrafts.plot(x + 6, z - 6) || CapitalCrafts.plot(x - 6, z + 6) || CapitalCrafts.plot(x + 6, z + 6)) return false; // nor the Craft Streets'
        if (CapitalEastMarket.plot(x - 6, z - 6) || CapitalEastMarket.plot(x + 6, z - 6) || CapitalEastMarket.plot(x - 6, z + 6) || CapitalEastMarket.plot(x + 6, z + 6)) return false; // nor the East Craft Market's
        if (CapitalInns.plot(x - 6, z - 6) || CapitalInns.plot(x + 6, z - 6) || CapitalInns.plot(x - 6, z + 6) || CapitalInns.plot(x + 6, z + 6)) return false; // nor the inns'
        if (CapitalBarracks.plot(x - 6, z - 6) || CapitalBarracks.plot(x + 6, z - 6) || CapitalBarracks.plot(x - 6, z + 6) || CapitalBarracks.plot(x + 6, z + 6)) return false; // nor the barracks'
        if (CapitalPrison.plot(x - 6, z - 6) || CapitalPrison.plot(x + 6, z - 6) || CapitalPrison.plot(x - 6, z + 6) || CapitalPrison.plot(x + 6, z + 6)) return false; // nor the gaol's
        if (CapitalStables.plot(x - 6, z - 6) || CapitalStables.plot(x + 6, z - 6) || CapitalStables.plot(x - 6, z + 6) || CapitalStables.plot(x + 6, z + 6)) return false; // nor the stables'
        if (CapitalNobles.plot(x - 6, z - 6) || CapitalNobles.plot(x + 6, z - 6) || CapitalNobles.plot(x - 6, z + 6) || CapitalNobles.plot(x + 6, z + 6)) return false; // nor the noble quarter's
        if (CapitalSlum.plot(x - 6, z - 6) || CapitalSlum.plot(x + 6, z - 6) || CapitalSlum.plot(x - 6, z + 6) || CapitalSlum.plot(x + 6, z + 6)) return false; // nor the slum's
        if (CapitalForecourt.plot(x - 6, z - 6) || CapitalForecourt.plot(x + 6, z - 6) || CapitalForecourt.plot(x - 6, z + 6) || CapitalForecourt.plot(x + 6, z + 6)) return false; // nor the forecourt's
        if (CapitalBank.plot(x - 6, z - 6) || CapitalBank.plot(x + 6, z - 6) || CapitalBank.plot(x - 6, z + 6) || CapitalBank.plot(x + 6, z + 6)) return false; // nor the Bank's
        if (CapitalOrders.plot(x - 6, z - 6) || CapitalOrders.plot(x + 6, z - 6) || CapitalOrders.plot(x - 6, z + 6) || CapitalOrders.plot(x + 6, z + 6)) return false; // nor the Order Hall's
        if (CapitalArena.plot(x - 6, z - 6) || CapitalArena.plot(x + 6, z - 6) || CapitalArena.plot(x - 6, z + 6) || CapitalArena.plot(x + 6, z + 6)) return false; // nor the Arena's
        return x < CapitalArcheryGuild.X0 - 20 || x > CapitalArcheryGuild.X1 + 20 || z < -46 || z > CapitalArcheryGuild.Z1 + 10;
    }

    /** The turf's top block at plan (x, z), over the river. */
    private static int top(int x, int z) {
        return PLAN.level(x, z) + CapitalRelief.RELIEF_MAP.lift(x, z);
    }

    /** Whether a tree may stand at (x, z): turf two blocks round it within two steps of its foot, the wall well off, no house in its crown. */
    private static boolean roomy(int x, int z) {
        int t = top(x, z);
        for (int dx = -2; dx <= 2; dx++)
            for (int dz = -2; dz <= 2; dz++) if (!turf(x + dx, z + dz) || Math.abs(top(x + dx, z + dz) - t) > 2) return false;
        if (PLAN.radiusAt(Math.atan2(z, x)) - Math.hypot(x, z) < 12) return false;
        for (int dx = -CROWN; dx <= CROWN; dx++)
            for (int dz = -CROWN; dz <= CROWN; dz++) if (!CapitalHouses.HOUSES.empty(x + dx, z + dz, t + 1, t + 16)) return false;
        return true;
    }

    static void shape(WorldGenLevel level, ChunkPos c, BlockPos centre, int base) {
        int px0 = c.getMinBlockX() - centre.getX(), pz0 = c.getMinBlockZ() - centre.getZ();
        CapitalParade.Put put = (x, y, z, s) -> {
            if (x < px0 || x > px0 + 15 || z < pz0 || z > pz0 + 15) return;
            BlockPos at = new BlockPos(centre.getX() + x, y, centre.getZ() + z);
            // leaves give way to what stands there already (a house's eave, a lamp); wood and soil do not
            if (!s.is(net.minecraft.tags.BlockTags.LEAVES) || level.getBlockState(at).canBeReplaced()) level.setBlock(at, s, Block.UPDATE_CLIENTS);
        };
        BlockState leaf = Blocks.OAK_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true);
        BlockState azalea = Blocks.AZALEA_LEAVES.defaultBlockState().setValue(BlockStateProperties.PERSISTENT, true);
        for (int cx = Math.floorDiv(px0 - CROWN, CELL); cx <= Math.floorDiv(px0 + 15 + CROWN, CELL); cx++)
            for (int cz = Math.floorDiv(pz0 - CROWN, CELL); cz <= Math.floorDiv(pz0 + 15 + CROWN, CELL); cz++) {
                double h = CapitalRelief.hash(cx * 7 + 13, cz * 11 - 5);
                int x = cx * CELL + (int) (CapitalRelief.hash(cx, cz) * CELL), z = cz * CELL + (int) (CapitalRelief.hash(cz + 911, cx - 77) * CELL);
                if (h < 0.2 || !turf(x, z)) continue; // a cell in five left open
                if (roomy(x, z)) {
                    CapitalParade.tree(put, x, base + top(x, z), z, x * 31L + z, false);
                    continue;
                }
                // no room for a tree: a shrub here and one beside it, a block or two of leaves on the turf
                for (int[] d : new int[][] {{0, 0}, {h < 0.6 ? 1 : 0, h < 0.6 ? 0 : 1}}) {
                    int sx = x + d[0], sz = z + d[1];
                    if (!turf(sx, sz) || !CapitalHouses.HOUSES.empty(sx, sz, top(sx, sz) + 1, top(sx, sz) + 2)) continue;
                    BlockState s = h > 0.85 ? azalea : leaf;
                    put.at(sx, base + top(sx, sz) + 1, sz, s);
                    if (d[0] + d[1] == 0 && h > 0.5) put.at(sx, base + top(sx, sz) + 2, sz, s);
                }
            }
    }
}
