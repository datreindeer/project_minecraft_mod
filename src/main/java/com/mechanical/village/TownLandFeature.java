package com.mechanical.village;

import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.capital.GateWinchBlockEntity;
import com.mechanical.worldgen.SmoothGround;
import com.mechanical.worldgen.region.TownSites;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.chunk.LevelChunk;
import net.minecraft.world.level.levelgen.GenerationStep;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.levelgen.feature.Feature;
import net.minecraft.world.level.levelgen.placement.PlacedFeature;

/**
 * The walled town lands made with the world (docs/town-lands-plan.md): once per overworld chunk, in the last decoration
 * step, that chunk's share of a {@link TownLand}: its ground shaped (holes and ravines filled, hills kept), then what
 * covers it, its buildings, trees and wall. Placed by neoforge/biome_modifier/town_land.json.
 */
public final class TownLandFeature implements Feature {
    public static final MapCodec<TownLandFeature> CODEC = MapCodec.unit(TownLandFeature::new);
    private static final int FLAGS = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
    /** Nothing grows by itself within this of the wall. */
    private static final int CLEARED = 40;

    @Override
    public MapCodec<TownLandFeature> codec() {
        return CODEC;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        ChunkPos c = ChunkPos.containing(origin);
        TownSites.Site site = TownLands.site(level, c.getMiddleBlockX(), c.getMiddleBlockZ(), 12);
        if (site == null) return false;
        try {
            build(level, TownLands.plan(level, site), c);
            return true;
        } catch (RuntimeException e) { // a broken house is no reason to stop the world
            Mechanical.LOGGER.error("The town land at {} {} failed in chunk {}", site.x(), site.z(), c, e);
            return false;
        }
    }

    private static volatile @Nullable Set<PlacedFeature> surface;

    /** Whether a decoration may not be placed at origin: nothing of the wild's grows or stands on a town's land. */
    public static boolean keepsOut(WorldGenLevel level, PlacedFeature placed, BlockPos origin) {
        ChunkPos c = ChunkPos.containing(origin);
        int x = c.getMiddleBlockX(), z = c.getMiddleBlockZ();
        TownSites.Site site = TownLands.site(level, x, z, 12);
        if (site == null) return false;
        TownLand t = TownLands.plan(level, site);
        if (site.distance(x, z) > t.inner() && t.past(x - site.x(), z - site.z()) > (site.village() ? CLEARED / 2 : CLEARED) + 22) return false; // a tree whose chunk middle is nearer has its trunk on ground the land reshapes
        Set<PlacedFeature> s = surface;
        if (s == null) surface = s = onLand(level);
        return s.contains(placed);
    }

    private static Set<PlacedFeature> onLand(WorldGenLevel level) {
        Set<PlacedFeature> out = java.util.Collections.newSetFromMap(new java.util.IdentityHashMap<>());
        Set<GenerationStep.Decoration> steps = java.util.EnumSet.of(GenerationStep.Decoration.LAKES, GenerationStep.Decoration.LOCAL_MODIFICATIONS,
                GenerationStep.Decoration.SURFACE_STRUCTURES, GenerationStep.Decoration.FLUID_SPRINGS, GenerationStep.Decoration.VEGETAL_DECORATION,
                GenerationStep.Decoration.TOP_LAYER_MODIFICATION);
        for (var biome : level.getLevel().getChunkSource().getGenerator().getBiomeSource().possibleBiomes()) {
            var by = biome.value().getGenerationSettings().features();
            for (var step : steps) if (step.ordinal() < by.size()) by.get(step.ordinal()).forEach(f -> {
                Feature type = f.value().feature().value();
                if (!(type instanceof TownLandFeature) && !com.mechanical.worldgen.CapitalSite.runsInCapital(type)) out.add(f.value());
            });
        }
        return out;
    }

    /** The cleared ground outside the wall over the bare turf or sand at local x, z, top block s (TownGround.wild); not on a road or under anything. */
    private static void dress(WorldGenLevel level, TownLand t, TownGround ground, int x, int z, int s, BlockPos.MutableBlockPos p) {
        int X = t.cx + x, Z = t.cz + z;
        BlockState top = level.getBlockState(p.set(X, s, Z));
        if (!(top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.SAND) || top.is(Blocks.RED_SAND)) || !level.getBlockState(p.set(X, s + 1, Z)).isAir() || !level.getBlockState(p.set(X, s + 2, Z)).isAir()
                || !level.getBlockState(p.set(X, s + 3, Z)).isAir()) return;
        ground.wild(x, z, s, false, (y, state) -> level.setBlock(p.set(X, y, Z), state, FLAGS));
    }

    /**
     * The plan's ground runs in half blocks: where a column stands half a block over its full block, a slab of its own ground
     * (grass, trodden earth, sand ...) on top, the grass under it turned to dirt, so slopes rise in half steps, not in terraces.
     * Called only where it stands so. Never on paving, under water or where anything but a small plant stands.
     */
    private static void halfStep(WorldGenLevel level, TownLand t, int x, int z, int s, BlockPos.MutableBlockPos p) {
        byte k = t.kind(x, z);
        if (k == TownLand.SQUARE || k == TownLand.COURT || k == TownLand.BRIDGE || k == TownLand.WATER || k == TownLand.PLOT) return;
        int X = t.cx + x, Z = t.cz + z;
        BlockState top = level.getBlockState(p.set(X, s, Z));
        Block slab = SmoothGround.slab(top.getBlock());
        if (slab == Blocks.AIR || !(SmoothGround.ground(top) || top.is(com.mechanical.EarthBlocks.TRODDEN_EARTH.get()))) return;
        BlockState on = level.getBlockState(p.set(X, s + 1, Z));
        if (!on.isAir() && (on.hasBlockEntity() || !on.getFluidState().isEmpty() || !(on.canBeReplaced() || on.is(net.minecraft.tags.BlockTags.FLOWERS)))) return;
        if (on.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) level.setBlock(p.set(X, s + 2, Z), Blocks.AIR.defaultBlockState(), FLAGS);
        level.setBlock(p.set(X, s + 1, Z), slab.defaultBlockState(), FLAGS);
        if (top.is(Blocks.GRASS_BLOCK) || top.is(Blocks.PODZOL)) level.setBlock(p.set(X, s, Z), Blocks.DIRT.defaultBlockState(), FLAGS);
    }

    /** The top natural ground block at or under y in world column X, Z: down through trunks, stumps, mounds and plants. */
    private static double smooth(double a, double b, double v) {
        double k = Math.clamp((v - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    private static int groundTop(WorldGenLevel level, int X, int y, int Z, BlockPos.MutableBlockPos p) {
        for (int g = y; g > y - 16; g--) {
            BlockState s = level.getBlockState(p.set(X, g, Z));
            if (SmoothGround.ground(s) || s.is(net.minecraft.tags.BlockTags.DIRT) || s.is(com.mechanical.EarthBlocks.TRODDEN_EARTH.get())) return g;
        }
        return y;
    }

    /** Within this of a gate's port the town's road keeps the plan's height for the land's road to take on (TownLand.yields). */
    private static final int TAKEN = 40;

    /** How far round a column {@link #realGround} reads the real ground. */
    private static final int RM = 3, RW = 16 + 2 * RM;

    /** The real ground's mean height over the 7 x 7 columns round each column of the chunk at world X0, Z0 (and RM beyond). */
    private static double[] realGround(WorldGenLevel level, Heightmap.Types floorMap, int X0, int Z0, BlockPos.MutableBlockPos p) {
        int n = 16 + 4 * RM;
        int[] g = new int[n * n];
        for (int i = 0; i < g.length; i++) {
            int X = X0 - 2 * RM + i % n, Z = Z0 - 2 * RM + i / n;
            g[i] = groundTop(level, X, level.getHeight(floorMap, X, Z) - 1, Z, p);
        }
        double[] out = new double[RW * RW];
        for (int a = 0; a < RW; a++)
            for (int b = 0; b < RW; b++) {
                double sum = 0;
                for (int i = 0; i <= 2 * RM; i++) for (int j = 0; j <= 2 * RM; j++) sum += g[(a + i) + (b + j) * n];
                out[a + b * RW] = sum / ((2 * RM + 1) * (2 * RM + 1));
            }
        return out;
    }

    /** How far out from a road a bank runs down to the land (columns): a half step each. */
    private static final int BANK = 12;

    /**
     * The least a column by a road may lie where the ground hands over to the land's own (half blocks, as
     * hh in build): a verge level with the road, then half a block lower for each column out, so the road never runs on as a
     * causeway over a hollow of the land with a cliff of its terraces beside it (outside the land Trails' banks do the same).
     * MIN_VALUE where no such road is near.
     */
    private static int bank(TownLand t, int x, int z) {
        int best = Integer.MIN_VALUE;
        for (int i = -BANK; i <= BANK; i++)
            for (int j = -BANK; j <= BANK; j++) {
                byte n = t.kind(x + i, z + j);
                if (n != TownLand.ROAD && n != TownLand.BRIDGE || t.half(x + i, z + j) == Short.MIN_VALUE) continue;
                double d = Math.sqrt(i * i + j * j);
                if (d <= BANK) best = Math.max(best, t.half(x + i, z + j) - 2 - (int) Math.ceil(d) + 1);
            }
        return best;
    }

    /** Writes the town's share of chunk c, into a chunk being generated or one already loaded. */
    static void build(WorldGenLevel level, TownLand t, ChunkPos c) {
        build(level, t, c, (x, z) -> false);
    }

    /** The same, leaving alone the columns {@code keep} names (world x, z): a lord's own house on /town rebuild (TownTitles). */
    static void build(WorldGenLevel level, TownLand t, ChunkPos c, java.util.function.BiPredicate<Integer, Integer> keep) {
        int x0 = c.getMinBlockX() - t.cx, z0 = c.getMinBlockZ() - t.cz;
        boolean live = level.getChunk(c.x(), c.z()) instanceof LevelChunk;
        Heightmap.Types floorMap = live ? Heightmap.Types.OCEAN_FLOOR : Heightmap.Types.OCEAN_FLOOR_WG, skyMap = live ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        TownGround ground = new TownGround(t);
        List<BlockPos> set = new ArrayList<>();
        double[] real = null;
        // the ports of the gates a road of the land's network leaves by: a road ending anywhere else goes back into the land
        List<int[]> taken = new ArrayList<>();
        for (int[] g : t.gates()) if (com.mechanical.worldgen.Trails.leavesBy(level, t.site, g[0], g[1])) taken.add(new int[] {g[0] - t.cx, g[1] - t.cz});
        for (int x = x0; x < x0 + 16; x++)
            for (int z = z0; z < z0 + 16; z++) {
                if (!t.holds(x, z) || keep.test(t.cx + x, t.cz + z)) continue;
                int X = t.cx + x, Z = t.cz + z;
                boolean wild = t.kind(x, z) == TownLand.WILD;
                if (t.half(x, z) == Short.MIN_VALUE) { // the land's own ground: only dressed where nothing of the wild was let grow
                    if (wild && t.past(x, z) < (t.village ? CLEARED / 2 : CLEARED) + 34) dress(level, t, ground, x, z, level.getHeight(floorMap, X, Z) - 1, p);
                    continue;
                }
                int wet = t.water(x, z), s0 = (wet == TownLand.NONE || t.kind(x, z) != TownLand.WATER ? t.ground(x, z) : wet - 3) - 1;
                int top = level.getHeight(floorMap, X, Z) - 1, sky = level.getHeight(skyMap, X, Z) - 1;
                int cx = x, cz = z;
                boolean free = taken.stream().noneMatch(g -> Math.hypot(cx - g[0], cz - g[1]) < TAKEN);
                double yields = wet == TownLand.NONE ? t.yields(x, z, free) : 0;
                if (yields > 0 || wild) top = groundTop(level, X, top, Z, p); // not the top of a trunk, a stump or a mound
                if (yields > 0 && real == null) real = realGround(level, floorMap, t.cx + x0, t.cz + z0, p);
                // a road going back into the land takes its height from its middle line, so each half step runs straight across
                // it (stepped across the way, the side faces of the steps would show as dark slits along it)
                int hx = x, hz = z;
                byte k = t.kind(x, z);
                int[] mid = yields > 0 && (k == TownLand.ROAD || k == TownLand.LANE) ? t.middle(x, z) : null;
                if (mid != null && t.kind(mid[0], mid[1]) == k) {
                    hx = Math.clamp(mid[0], x0 - RM, x0 + 15 + RM);
                    hz = Math.clamp(mid[1], z0 - RM, z0 + 15 + RM);
                    s0 = t.ground(hx, hz) - 1;
                    yields = t.yields(hx, hz, free);
                }
                // in half blocks, so that where the plan hands over to the real ground it still rises in half steps; to the real
                // ground's mean round the column, so its 1-block terraces come out as an even slope, not copied step for step
                double under = yields > 0 ? real[(hx - x0 + RM) + (hz - z0 + RM) * RW] : top;
                int hh = 2 * s0 + (t.half(hx, hz) & 1) + (int) Math.round(2 * Math.clamp(under - s0, -8, 8) * yields);
                if (yields > 0 && (k == TownLand.WILD || k == TownLand.PATH)) hh = Math.max(hh, bank(t, x, z));
                int s = hh >> 1;
                boolean odd = (hh & 1) == 1;
                // a desert town on badlands: its cleared ground laid anew, pale sand by the wall reddening out toward the land's
                // terracotta, so neither a strip of terracotta at the wall's foot nor a hard pale-to-red seam at the land's edge
                BlockState land = wild && t.style == Medieval.Style.DESERT ? level.getBlockState(p.set(X, top, Z)) : null;
                boolean badland = land != null && (land.is(net.minecraft.tags.BlockTags.TERRACOTTA) || land.is(Blocks.RED_SAND));
                boolean redden = badland && t.hash(x, z, 88) < smooth(t.blend() - 34, t.blend() + 2, t.past(x, z));
                if (wild && top == s && sky <= s + 2 && !badland) {
                    dress(level, t, ground, x, z, s, p);
                    if (odd) halfStep(level, t, x, z, s, p);
                    continue;
                }
                BlockState soil = wild && !badland ? level.getBlockState(p.set(X, top, Z)) : null;
                for (int y = sky; y > s; y--) if (!level.getBlockState(p.set(X, y, Z)).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), FLAGS);
                // up from the old ground, or three under a cut, so that no hole opens beneath it
                for (int y = Math.min(top + 1, s - 3); y < s; y++) level.setBlock(p.set(X, y, Z), TownStyle.apply(t.style, (y < s - 5 ? Blocks.STONE : Blocks.DIRT).defaultBlockState()), FLAGS);
                if (soil != null && !soil.is(Blocks.DIRT) && (soil.is(net.minecraft.tags.BlockTags.DIRT) || soil.is(Blocks.GRASS_BLOCK) || soil.is(Blocks.PODZOL) || soil.is(net.minecraft.tags.BlockTags.SAND))) {
                    level.setBlock(p.set(X, s, Z), soil, FLAGS);
                    dress(level, t, ground, x, z, s, p);
                    if (odd) halfStep(level, t, x, z, s, p);
                    continue;
                }
                ground.cover(x, z, s, (y, state) -> {
                    if (redden) state = state.is(Blocks.SAND) ? Blocks.RED_SAND.defaultBlockState()
                            : state.is(com.mechanical.EarthBlocks.PACKED_SAND.get()) ? com.mechanical.EarthBlocks.PACKED_RED_SAND.get().defaultBlockState() : state;
                    level.setBlock(p.set(X, y, Z), state, FLAGS);
                    if (y >= s) set.add(p.immutable());
                });
                if (odd) halfStep(level, t, x, z, s, p);
            }
        List<TownLand.Building> here = t.touching(x0, z0, x0 + 15, z0 + 15);
        List<TownLand.Drawn> drawn = new ArrayList<>();
        for (TownLand.Building b : here) {
            TownLand.Drawn d = t.drawn(b);
            List<Map.Entry<BlockPos, BlockState>> mine = d.byChunk().get(c.pack());
            drawn.add(d);
            if (mine == null) continue;
            for (var e : mine) {
                if (keep.test(e.getKey().getX(), e.getKey().getZ())) continue;
                level.setBlock(e.getKey(), e.getValue(), FLAGS);
                set.add(e.getKey());
            }
        }
        TownWall wall = t.village ? null : t.wall(); // a poor village has none
        if (wall != null) wall.emit(c.getMinBlockX(), c.getMinBlockZ(), c.getMaxBlockX(), c.getMaxBlockZ(), (at, s) -> level.setBlock(at, s, FLAGS));
        for (int[] tree : t.trees) {
            if (tree[0] < x0 - 9 || tree[0] > x0 + 24 || tree[1] < z0 - 9 || tree[1] > z0 + 24) continue;
            t.tree(tree, (x, y, z, s) -> {
                if (x >> 4 != c.x() || z >> 4 != c.z() || keep.test(x, z)) return;
                BlockState old = level.getBlockState(p.set(x, y, z));
                if (s.getBlock() instanceof LeavesBlock ? old.isAir() : old.isAir() || old.canBeReplaced() || old.getBlock() instanceof LeavesBlock || y <= t.ground(tree[0], tree[1])) level.setBlock(p, s, FLAGS);
            });
        }
        // stair corners and the joints of panes, fences and walls, once everything stands
        for (BlockPos at : set) {
            BlockState old = level.getBlockState(at), shaped = Block.updateFromNeighbourShapes(old, level, at);
            if (shaped != old && !shaped.isAir()) level.setBlock(at, shaped, FLAGS);
        }
        java.util.function.Predicate<BlockPos> inChunk = at -> at.getX() >> 4 == c.x() && at.getZ() >> 4 == c.z() && !keep.test(at.getX(), at.getZ());
        if (wall != null) for (TownWall.Gate g : wall.gates())
            if (inChunk.test(g.winch()) && level.getBlockEntity(g.winch()) instanceof GateWinchBlockEntity winch) winch.configure(g.foot(), g.along(), g.width(), g.height(), g.height());
        if (wall != null) Medieval.dress(level, t.arms, wall.banners(), inChunk);
        for (TownLand.Building b : here) if (b.name.equals("castle")) { // its portcullis on its windlass, drawn raised
            BlockPos o = new BlockPos(t.cx + b.ax, b.floor, t.cz + b.az), winch = o.offset(TownCastle.GRILLE_WINCH.rotate(b.turn));
            if (inChunk.test(winch) && level.getBlockEntity(winch) instanceof GateWinchBlockEntity w)
                w.configure(o.offset(TownCastle.GRILLE_FOOT.rotate(b.turn)), b.turn.rotate(Direction.EAST), TownCastle.GRILLE_W, TownCastle.GRILLE_H, TownCastle.GRILLE_H);
        }
        for (TownLand.Drawn d : drawn) {
            d.plan().writeSigns(level, inChunk);
            d.plan().dressBanners(level, inChunk);
        }
        // the land's own half steps, kept off the town's land (keepsOut), out here too: the cleared ground and where it hands
        // over to the real land rise in half steps, not in raw blocks. Only well clear of the wall and its gates; farther out it runs by itself
        double out = t.past(x0 + 8, z0 + 8);
        if (!t.village && out > 34 && out <= CLEARED + 22) SmoothGround.smooth(level, c.getMinBlockX(), c.getMinBlockZ(), 16);
        if (t.style == Medieval.Style.DESERT) drift(level, t, x0, z0, floorMap, p);
    }

    /**
     * Where a desert land hands over to badlands: the small pits of its gullies filled with red sand, a block at a time, and sand
     * blown up against the foot of each block-high shelf of terracotta (and of the sand by it), a slab of red sand, so the cleared
     * ground and the land's own terraces meet in half steps, not in a cliff or a pit; never on a road, lane or path. Only round the land's edge, from a
     * little inside where the ground yields to the land, out past it.
     */
    private static void drift(WorldGenLevel level, TownLand t, int x0, int z0, Heightmap.Types floorMap, BlockPos.MutableBlockPos p) {
        int edge = t.blend();
        for (int pass = 0; pass < 4; pass++)
            for (int x = x0; x < x0 + 16; x++)
                for (int z = z0; z < z0 + 16; z++) {
                    double past = t.past(x, z);
                    byte k = t.kind(x, z);
                    if (past < edge - 18 || past > edge + 24 || !t.holds(x, z) || k != TownLand.WILD && k != TownLand.RING && k != TownLand.GRASS) continue; // never onto a way
                    int X = t.cx + x, Z = t.cz + z, s = groundTop(level, X, level.getHeight(floorMap, X, Z) - 1, Z, p);
                    BlockState top = level.getBlockState(p.set(X, s, Z)), on = level.getBlockState(p.set(X, s + 1, Z));
                    if (!sandy(top) || !on.isAir() && !(on.canBeReplaced() && on.getFluidState().isEmpty())) continue; // a tuft or a dead bush goes under the sand
                    BlockState high = null;
                    int higher = 0;
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        int nx = X + d.getStepX(), nz = Z + d.getStepZ(), ns = groundTop(level, nx, level.getHeight(floorMap, nx, nz) - 1, nz, p);
                        BlockState n = level.getBlockState(p.set(nx, ns, nz));
                        if (ns > s) higher++;
                        if (ns == s + 1 && sandy(n) && !(level.getBlockState(p.set(nx, ns + 1, nz)).getBlock() instanceof net.minecraft.world.level.block.SlabBlock)) high = n;
                    }
                    if (pass < 3) { // a pit: higher ground on three sides or all four
                        if (higher < 3) continue;
                        if (on.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) level.setBlock(p.set(X, s + 2, Z), Blocks.AIR.defaultBlockState(), FLAGS);
                        level.setBlock(p.set(X, s + 1, Z), Blocks.RED_SAND.defaultBlockState(), FLAGS);
                        continue;
                    }
                    if (high == null) continue;
                    Block slab = high.is(Blocks.SAND) || top.is(Blocks.SAND) ? SmoothGround.slab(Blocks.SAND) : SmoothGround.slab(Blocks.RED_SAND);
                    if (slab == Blocks.AIR) continue;
                    if (on.hasProperty(BlockStateProperties.DOUBLE_BLOCK_HALF)) level.setBlock(p.set(X, s + 2, Z), Blocks.AIR.defaultBlockState(), FLAGS);
                    level.setBlock(p.set(X, s + 1, Z), slab.defaultBlockState(), FLAGS);
                }
    }

    private static boolean sandy(BlockState s) {
        return s.is(net.minecraft.tags.BlockTags.TERRACOTTA) || s.is(Blocks.RED_SAND) || s.is(Blocks.SAND) || s.is(com.mechanical.EarthBlocks.PACKED_SAND.get())
                || s.is(com.mechanical.EarthBlocks.PACKED_RED_SAND.get());
    }
}
