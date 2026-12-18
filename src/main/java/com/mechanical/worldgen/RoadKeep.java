package com.mechanical.worldgen;

import java.util.Set;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Holder;
import net.minecraft.server.level.WorldGenRegion;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.level.levelgen.structure.Structure;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.levelgen.structure.StructureStart;

/**
 * The roads are worked out from the seed (RoadNetwork) and drawn late, so everything else that worldgen puts down is
 * placed knowing where they will lie: one question ({@link Trails#onRoad}), asked where each kind of thing is decided.
 * <ul>
 * <li>Features: {@link #keepsOff} at every single position a decoration is placed at (plants, trees, rocks, camps),
 * so a flower patch stops at the road's edge and a camp is not built across it.</li>
 * <li>Structure starts: {@link #clearOfRoads}, so no structure's pieces stand on a road (the roads themselves go round
 * the structures they lead to, RoadNetwork.blockers).</li>
 * <li>Features that choose their own site, away from the position they are given: {@link #siteOnRoad}.</li>
 * </ul>
 */
public final class RoadKeep {
    /** How far from a road's edge a plant or tree may not be rooted, a structure's piece may not stand, and a built feature's middle may not be. */
    static final double PLANT = 1.5, STRUCTURE = 4, BUILT = 10;

    /**
     * Features that do not ask by position: they lay the road itself or work on the whole chunk (the position is its corner or
     * middle, not a place), choose their own site (siteOnRoad), stand beside the road on purpose, or are not on the surface.
     * By class or the class it sits in.
     */
    private static final Set<String> EXEMPT = Set.of("Trails", "SmoothGround", "RiverWater", "OldWard", "WardRoadside", "WardensClearingFeature",
            "TownLandFeature", "CapitalFeature", "BurntForest", "RockySlopes", "Waystones", "CorruptWaystones", "SurtLair", "DwarfHall",
            "HuntingBand", "CaveClutter", "CaveFinds", "CaveLandmarks", "CaveTraces");

    /** Features that build something about 12 blocks across round the position. */
    private static final Set<String> BUILT_UP = Set.of("AbandonedCampsite", "AnimalCarving", "BalancedRock", "BearDen", "BogOakLogs", "Boulder",
            "BurialMound", "Cairn", "FishingCamp", "FlintQuarry", "HermitsHut", "HuntersLeanTo", "MammothBoneHut", "MinerCamp", "StandingStones",
            "TribeCamp", "RuneStone", "ShrineStatue", "StoneHead", "ForestDecor", "OpenDecor", "MountainDecor", "DryColdDecor", "WaterDecor");

    private RoadKeep() {}

    /** The margin a feature keeps off the roads, or NaN if it is not asked (EXEMPT). */
    static double margin(Feature feature) {
        for (Class<?> c = feature.getClass(); c != null; c = c.getEnclosingClass()) {
            String name = c.getSimpleName();
            if (EXEMPT.contains(name)) return Double.NaN;
            if (BUILT_UP.contains(name)) return BUILT;
        }
        return PLANT;
    }

    /**
     * Whether {@code feature} may not be placed at {@code pos}: it would stand on a road (or, built up, across one). Only for
     * the world being generated (not a command or a test) and only on the surface: ores, caves and what lies buried go on.
     */
    public static boolean keepsOff(WorldGenLevel level, ChunkGenerator generator, Feature feature, BlockPos pos) {
        if (!(level instanceof WorldGenRegion)) return false;
        double margin = margin(feature);
        if (Double.isNaN(margin)) return false;
        RoadNetwork net = Trails.network(level, generator);
        if (net == null || pos.getY() < level.getHeight(Heightmap.Types.WORLD_SURFACE_WG, pos.getX(), pos.getZ()) - 4) return false;
        return Trails.onRoad(net, pos.getX(), pos.getZ(), margin);
    }

    /** Whether a feature that picks its own site (a chunk's middle, say) would stand on a road there: it gives that site up. */
    static boolean siteOnRoad(WorldGenLevel level, ChunkGenerator generator, int x, int z) {
        RoadNetwork net = level instanceof WorldGenRegion ? Trails.network(level, generator) : null;
        return net != null && Trails.onRoad(net, x, z, BUILT);
    }

    /**
     * Whether a structure start (every structure, the mod's and vanilla's, is started in Structure.generate) stands clear of the
     * roads: none of its pieces on a road. Not the ones the roads lead to (they are planned round them) nor those under the ground.
     */
    static boolean clearOfRoads(RoadNetwork net, Holder<Structure> selected, StructureStart start) {
        if (selected.is(Trails.CONNECTED)) return true;
        GenerationStep.Decoration step = start.getStructure().step();
        if (step == GenerationStep.Decoration.UNDERGROUND_STRUCTURES || step == GenerationStep.Decoration.STRONGHOLDS) return true;
        return !anyOnRoad(net, start.getPieces().stream().map(StructurePiece::getBoundingBox).toList());
    }

    /** Whether any column of the boxes lies on a road (within {@link #STRUCTURE}). */
    static boolean anyOnRoad(RoadNetwork net, Iterable<BoundingBox> boxes) {
        for (BoundingBox b : boxes) {
            for (int x = b.minX(); x <= b.maxX(); x += 2)
                for (int z = b.minZ(); z <= b.maxZ(); z += 2)
                    if (Trails.onRoad(net, x, z, STRUCTURE)) return true;
            // the far edges too, as the stride may step over them
            for (int x = b.minX(); x <= b.maxX(); x++) if (Trails.onRoad(net, x, b.maxZ(), STRUCTURE)) return true;
            for (int z = b.minZ(); z <= b.maxZ(); z++) if (Trails.onRoad(net, b.maxX(), z, STRUCTURE)) return true;
        }
        return false;
    }
}
