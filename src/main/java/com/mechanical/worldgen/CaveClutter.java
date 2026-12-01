package com.mechanical.worldgen;

import java.util.Map;

import com.mechanical.Caves;
import com.mechanical.RockBlock;
import com.mechanical.SpeleothemBlock;
import com.mechanical.StoneFamilies;
import com.mojang.serialization.MapCodec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.SpeleothemThickness;
import net.minecraft.world.level.chunk.ChunkGenerator;
import net.minecraft.world.level.levelgen.Heightmap;

/**
 * Small cave clutter (docs/caves-upgrade-plan.md phase 3), each kind one feature that looks for its own cave surface near
 * the origin (out of the sky): {@link Kind#SPELEOTHEMS} a cluster of stalactites of the ceiling's stone, some with a
 * stalagmite under them and some dripping into a puddle in the floor; {@link Kind#RUBBLE} a heap of fallen rock under the
 * ceiling; {@link Kind#FOSSILS} a few Fossil blocks in a limestone or shale wall; {@link Kind#MUSHROOMS} a patch of one
 * cave mushroom (which kind by depth); {@link Kind#ROOTS} tree roots through the ceiling where the surface is close.
 * Placement: scripts/gen_cave_content.py.
 */
final class CaveClutter extends StoneAgeFeature {
    enum Kind { SPELEOTHEMS, RUBBLE, FOSSILS, MUSHROOMS, ROOTS }

    static final CaveClutter SPELEOTHEMS = new CaveClutter(Kind.SPELEOTHEMS), RUBBLE = new CaveClutter(Kind.RUBBLE),
            FOSSILS = new CaveClutter(Kind.FOSSILS), MUSHROOMS = new CaveClutter(Kind.MUSHROOMS), ROOTS = new CaveClutter(Kind.ROOTS);
    /** Cave rock (block id path) -> the stone its stalactites are made of. */
    static final Map<String, String> SPELEOTHEM_OF = Map.ofEntries(Map.entry("limestone", "limestone"), Map.entry("travertine", "limestone"),
            Map.entry("rock_salt", "rock_salt"), Map.entry("gypsum", "rock_salt"), Map.entry("chalk_block", "chalk"),
            Map.entry("red_ochre_block", "chalk"), Map.entry("yellow_ochre_block", "chalk"), Map.entry("soapstone", "soapstone"),
            Map.entry("shale", "shale"), Map.entry("alum_shale", "shale"), Map.entry("coastal_basalt", "basalt"), Map.entry("scoria", "basalt"));
    /** Ceiling roots: no deeper than this below the surface. */
    static final int ROOT_DEPTH = 14;
    /** A stalactite over open floor drips into a puddle one time in this many (at most one per cluster). */
    static final int PUDDLE_ONE_IN = 10;

    private final Kind kind;
    private final MapCodec<CaveClutter> codec;

    private CaveClutter(Kind kind) {
        this.kind = kind;
        this.codec = MapCodec.unit(this);
    }

    @Override
    public MapCodec<CaveClutter> codec() {
        return codec;
    }

    @Override
    public boolean place(WorldGenLevel level, ChunkGenerator generator, RandomSource random, BlockPos origin) {
        return switch (kind) {
            case SPELEOTHEMS -> speleothems(level, random, origin);
            case RUBBLE -> rubble(level, random, origin);
            case FOSSILS -> fossils(level, random, origin);
            case MUSHROOMS -> mushrooms(level, random, origin);
            case ROOTS -> roots(level, random, origin);
        };
    }

    // ---------------------------------------------------------------- stalactites, stalagmites, drip puddles
    private static boolean speleothems(WorldGenLevel level, RandomSource random, BlockPos origin) {
        BlockPos c = ceiling(level, origin, 12);
        if (c == null) return false;
        int placed = 0;
        boolean puddled = false; // a drip puddle is a rare single spot, never a field of them
        for (int i = 0; i < 5 + random.nextInt(6); i++) {
            BlockPos at = ceiling(level, c.offset(random.nextInt(9) - 4, random.nextInt(5) - 2, random.nextInt(9) - 4), 4);
            if (at == null) continue;
            var block = speleothemFor(level.getBlockState(at.above()));
            if (block == null) continue;
            int room = 0;
            while (room < 24 && level.getBlockState(at.below(room)).isAir()) room++;
            if (room < 3) continue;
            boolean floor = level.getBlockState(at.below(room)).isFaceSturdy(level, at.below(room), Direction.UP);
            int down = Math.min(1 + random.nextInt(random.nextInt(4) == 0 ? 5 : 3), room / 2);
            column(level, block, at, down, Direction.DOWN);
            placed++;
            if (!floor) continue;
            BlockPos ground = at.below(room - 1);
            if (random.nextInt(5) < 2) column(level, block, ground, Math.min(1 + random.nextInt(3), room - down - 1), Direction.UP);
            else if (!puddled && random.nextInt(PUDDLE_ONE_IN) == 0) puddled = puddle(level, ground.below());
        }
        return placed > 0;
    }

    static SpeleothemBlock speleothemFor(BlockState rock) {
        String stone = SPELEOTHEM_OF.get(BuiltInRegistries.BLOCK.getKey(rock.getBlock()).getPath());
        return stone == null ? null : Caves.SPELEOTHEMS.get(stone).get();
    }

    /** n pieces from start toward tip: base, middle..., frustum, tip (n 1: tip; 2: frustum, tip). */
    static void column(WorldGenLevel level, SpeleothemBlock block, BlockPos start, int n, Direction tip) {
        for (int i = 0; i < n; i++) {
            BlockPos p = start.relative(tip, i);
            if (!level.getBlockState(p).isAir()) return;
            int fromTip = n - 1 - i;
            SpeleothemThickness t = fromTip == 0 ? SpeleothemThickness.TIP : fromTip == 1 ? SpeleothemThickness.FRUSTUM
                    : i == 0 ? SpeleothemThickness.BASE : SpeleothemThickness.MIDDLE;
            set(level, p, block.defaultBlockState().setValue(SpeleothemBlock.TIP_DIRECTION, tip).setValue(SpeleothemBlock.THICKNESS, t));
        }
    }

    /** A drip puddle: one water source sunk into the floor, only where rock holds it on all sides and below. */
    static boolean puddle(WorldGenLevel level, BlockPos floor) {
        if (!level.getBlockState(floor).isSolidRender() || !level.getBlockState(floor.above()).isAir()) return false;
        for (Direction d : new Direction[] {Direction.DOWN, Direction.NORTH, Direction.SOUTH, Direction.EAST, Direction.WEST})
            if (!level.getBlockState(floor.relative(d)).isSolidRender()) return false;
        set(level, floor, Blocks.WATER.defaultBlockState());
        return true;
    }

    // ---------------------------------------------------------------- rubble
    /** A heap of rock that came down from the ceiling: the rock's cobble in the middle, gravel and loose rocks round it. */
    private static boolean rubble(WorldGenLevel level, RandomSource random, BlockPos origin) {
        BlockPos c = floor(level, origin, 12);
        if (c == null || !roomy(level, c, 2)) return false;
        BlockState rock = level.getBlockState(c.below());
        Block loose = loose(rock);
        BlockState core = cobble(rock);
        set(level, c, core);
        if (random.nextBoolean() && level.getBlockState(c.above()).isAir() && level.getBlockState(c.above(2)).isAir()) set(level, c.above(), loose.defaultBlockState().setValue(RockBlock.SIZE, 3));
        for (int i = 0; i < 3 + random.nextInt(3); i++) {
            BlockPos p = floor(level, c.offset(random.nextInt(3) - 1, 1, random.nextInt(3) - 1), 3);
            if (p != null && random.nextInt(3) > 0) set(level, p, random.nextBoolean() ? core : Blocks.GRAVEL.defaultBlockState());
        }
        for (int i = 0; i < 6 + random.nextInt(6); i++) {
            BlockPos p = floor(level, c.offset(random.nextInt(7) - 3, 2, random.nextInt(7) - 3), 4);
            if (p != null) rock(level, random, p, loose);
        }
        return true;
    }

    static Block loose(BlockState rock) {
        String path = BuiltInRegistries.BLOCK.getKey(rock.getBlock()).getPath();
        var stone = StoneFamilies.LOOSE_ROCKS.get(path);
        return stone != null ? stone.get() : Decor.looseFor(rock);
    }

    private static BlockState cobble(BlockState rock) {
        var id = BuiltInRegistries.BLOCK.getKey(rock.getBlock());
        var cobbled = BuiltInRegistries.BLOCK.getOptional(id.withPath("cobbled_" + id.getPath()));
        if (cobbled.isPresent()) return cobbled.get().defaultBlockState();
        return rock.is(Blocks.DEEPSLATE) ? Blocks.COBBLED_DEEPSLATE.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState();
    }

    // ---------------------------------------------------------------- fossils
    private static boolean fossils(WorldGenLevel level, RandomSource random, BlockPos origin) {
        int placed = 0;
        for (int i = 0; i < 40 && placed < 1 + random.nextInt(3); i++) {
            BlockPos p = origin.offset(random.nextInt(9) - 4, random.nextInt(9) - 4, random.nextInt(9) - 4);
            BlockState s = level.getBlockState(p);
            Block fossil = s.is(StoneFamilies.block("limestone")) ? Caves.LIMESTONE_FOSSIL.get() : s.is(StoneFamilies.block("shale")) ? Caves.SHALE_FOSSIL.get() : null;
            if (fossil == null || !exposed(level, p)) continue;
            set(level, p, fossil.defaultBlockState());
            placed++;
        }
        return placed > 0;
    }

    private static boolean exposed(WorldGenLevel level, BlockPos p) {
        for (Direction d : Direction.values()) if (level.getBlockState(p.relative(d)).isAir() && !level.canSeeSky(p.relative(d))) return true;
        return false;
    }

    // ---------------------------------------------------------------- mushrooms
    /** Cave Oyster in the upper caves, Pale Inkcap at middle depth, Ghost Cap deep down: 3-7 in a patch. */
    private static boolean mushrooms(WorldGenLevel level, RandomSource random, BlockPos origin) {
        BlockPos c = floor(level, origin, 12);
        if (c == null) return false;
        String name = c.getY() > 20 ? "cave_oyster" : c.getY() > -15 ? (random.nextInt(3) == 0 ? "cave_oyster" : "pale_inkcap")
                : random.nextInt(3) == 0 ? "pale_inkcap" : "ghost_cap";
        BlockState m = Caves.MUSHROOM_BLOCKS.get(name).get().defaultBlockState();
        int placed = 0;
        if (name.equals("cave_oyster")) { // brackets on the walls round the spot, a few in a group, low down
            for (int i = 0; i < 24 && placed < 2 + random.nextInt(4); i++) {
                BlockPos p = c.offset(random.nextInt(7) - 3, random.nextInt(3), random.nextInt(7) - 3);
                if (!level.getBlockState(p).isAir()) continue;
                for (Direction d : Direction.Plane.HORIZONTAL) {
                    BlockState s = m.setValue(Caves.OysterBlock.FACING, d.getOpposite());
                    if (s.canSurvive(level, p)) {
                        set(level, p, s);
                        placed++;
                        break;
                    }
                }
            }
            return placed > 0;
        }
        for (int i = 0; i < 12 && placed < 3 + random.nextInt(5); i++) {
            BlockPos p = floor(level, c.offset(random.nextInt(5) - 2, 1, random.nextInt(5) - 2), 3);
            if (p == null || !m.canSurvive(level, p)) continue;
            set(level, p, m);
            placed++;
        }
        return placed > 0;
    }

    // ---------------------------------------------------------------- roots
    /** Rooted Dirt worked into a shallow cave's ceiling with Hanging Roots under it, where trees grow above. */
    private static boolean roots(WorldGenLevel level, RandomSource random, BlockPos origin) {
        BlockPos c = ceiling(level, origin, 10);
        if (c == null || top(level, c) - c.getY() > ROOT_DEPTH) return false;
        int placed = 0;
        for (int dx = -3; dx <= 3; dx++) {
            for (int dz = -3; dz <= 3; dz++) {
                if (dx * dx + dz * dz > 10 || random.nextInt(4) == 0) continue;
                BlockPos at = ceiling(level, c.offset(dx, 0, dz), 2);
                if (at == null) continue;
                BlockState roof = level.getBlockState(at.above());
                if (roof.is(net.minecraft.tags.BlockTags.BASE_STONE_OVERWORLD) || roof.is(net.minecraft.tags.BlockTags.DIRT)) set(level, at.above(), Blocks.ROOTED_DIRT.defaultBlockState());
                if (random.nextInt(3) > 0) {
                    set(level, at, Blocks.HANGING_ROOTS.defaultBlockState());
                    placed++;
                }
            }
        }
        return placed > 0;
    }

    // ---------------------------------------------------------------- finding cave surfaces
    /** The world surface over p: the _WG heightmap while generating, the live one in a loaded chunk (a command, Retrogen). */
    static int top(WorldGenLevel level, BlockPos p) {
        var type = level.getChunk(p.getX() >> 4, p.getZ() >> 4) instanceof net.minecraft.world.level.chunk.LevelChunk
                ? Heightmap.Types.WORLD_SURFACE : Heightmap.Types.WORLD_SURFACE_WG;
        return level.getHeight(type, p.getX(), p.getZ());
    }

    /** Air over a sturdy floor, out of the sky, within range blocks above or below origin. */
    static BlockPos floor(WorldGenLevel level, BlockPos origin, int range) {
        for (int i = 0; i < range * 2; i++) {
            BlockPos p = origin.above(i % 2 == 0 ? i / 2 : -(i / 2 + 1));
            if (level.getBlockState(p).isAir() && level.getBlockState(p.below()).isFaceSturdy(level, p.below(), Direction.UP) && !level.canSeeSky(p))
                return p;
        }
        return null;
    }

    /** Air under a sturdy ceiling, out of the sky, within range blocks above or below origin. */
    static BlockPos ceiling(WorldGenLevel level, BlockPos origin, int range) {
        for (int i = 0; i < range * 2; i++) {
            BlockPos p = origin.above(i % 2 == 0 ? i / 2 : -(i / 2 + 1));
            if (level.getBlockState(p).isAir() && level.getBlockState(p.above()).isFaceSturdy(level, p.above(), Direction.DOWN) && !level.canSeeSky(p))
                return p;
        }
        return null;
    }

    /** Floor within r of c all level and open (1 block of tolerance). */
    static boolean roomy(WorldGenLevel level, BlockPos c, int r) {
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                BlockPos p = c.offset(dx, 0, dz);
                if (!level.getBlockState(p).isAir() && !level.getBlockState(p.above()).isAir()) return false;
                if (level.getBlockState(p).isAir() && level.getBlockState(p.below()).isAir() && level.getBlockState(p.below(2)).isAir()) return false;
            }
        return true;
    }
}
