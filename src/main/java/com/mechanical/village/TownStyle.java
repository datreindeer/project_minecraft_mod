package com.mechanical.village;

import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.Map;
import java.util.concurrent.ConcurrentHashMap;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.Identifier;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Property;

/**
 * The block swaps that turn the temperate town's blocks into a hot climate's (docs/town-lands-plan.md, phase 11): the
 * desert's sandstone, red sandstone roofs and sand, the savanna's acacia, mud brick, daub and reed thatch. Every block a
 * town plan, its wall or its ground lays goes through {@link #apply}; the block keeps every property the new one has.
 */
final class TownStyle {
    private TownStyle() {}

    private static final Map<Medieval.Style, Map<String, String>> IDS = new java.util.EnumMap<>(Medieval.Style.class);

    static {
        Map<String, String> d = new HashMap<>();
        d.putAll(Map.of("stone_bricks", "cut_sandstone", "stone_brick_stairs", "sandstone_stairs", "stone_brick_slab", "cut_sandstone_slab",
                "stone_brick_wall", "sandstone_wall", "cobblestone_stairs", "smooth_sandstone_stairs", "cobblestone_wall", "sandstone_wall",
                "cobblestone", "sandstone", "chiseled_stone_bricks", "chiseled_sandstone", "polished_andesite", "smooth_sandstone", "andesite", "smooth_sandstone"));
        d.putAll(Map.of("calcite", "smooth_sandstone", "grass_block", "sand", "dirt", "sandstone", "pumpkin", "decorated_pot"));
        // the town lands' own: the wall's ashlar and coping, the castle's and the towers' roofs, the paving, the turf's plants
        d.putAll(Map.of("mossy_cobblestone", "sandstone", "mossy_cobblestone_wall", "sandstone_wall", "cracked_stone_bricks", "sandstone",
                "mossy_stone_bricks", "sandstone", "cobblestone_slab", "sandstone_slab", "mossy_cobblestone_stairs", "sandstone_stairs", "mossy_stone_brick_stairs", "sandstone_stairs"));
        d.putAll(Map.of("mechanical:rampart_ashlar", "cut_sandstone", "mechanical:rampart_ashlar_weathered", "sandstone", "mechanical:rampart_ashlar_mossy", "smooth_sandstone",
                "mechanical:rampart_coping", "smooth_sandstone", "mechanical:rampart_coping_slab", "smooth_sandstone_slab", "mechanical:rampart_coping_stairs", "smooth_sandstone_stairs",
                "mechanical:rampart_corbel", "cut_sandstone", "mechanical:noble_ashlar", "cut_sandstone", "mechanical:noble_dressed", "smooth_sandstone",
                "mechanical:noble_dressed_stairs", "smooth_sandstone_stairs"));
        d.putAll(Map.of("mechanical:noble_dressed_slab", "smooth_sandstone_slab", "deepslate_tiles", "mechanical:capital_roof_tiles_red",
                "deepslate_tile_stairs", "mechanical:capital_roof_tiles_red_stairs", "deepslate_tile_slab", "mechanical:capital_roof_tiles_red_slab",
                "deepslate_tile_wall", "red_sandstone_wall", "cobbled_deepslate_stairs", "mechanical:capital_roof_tiles_red_stairs",
                "polished_deepslate_stairs", "mechanical:capital_roof_tiles_red_stairs", "cobbled_deepslate", "red_sandstone", "polished_deepslate", "smooth_red_sandstone"));
        for (String roof : new String[] {"royal_slate", "capital_roof_tiles_umber", "capital_roof_tiles_green"})
            for (String part : new String[] {"", "_slab", "_stairs"}) d.put("mechanical:" + roof + part, "mechanical:capital_roof_tiles_red" + part);
        // streets of sun-dried brick and rubble worn to packed mud: sandstone's top is the sand's own colour, and they vanished in it
        paving(d, new String[] {"mechanical:adobe_bricks", "mechanical:mudstone", "packed_mud"}, new String[] {"smooth_sandstone", "cut_sandstone", "sandstone"},
                new String[] {"mechanical:adobe_bricks", "mechanical:mudstone", "packed_mud"}, new String[] {"mechanical:adobe_brick_slab", "mud_brick_slab", "mud_brick_slab"});
        // no grey gravel or speckled coarse dirt blotches in the sand: ground packed by feet
        d.putAll(Map.of("gravel", "mechanical:packed_sand", "coarse_dirt", "mechanical:packed_sand"));
        // the fighters' guild and its yard wall, the library: grey and green stone in a sandstone town otherwise
        for (String dressed : new String[] {"mechanical:martial_dressed", "mechanical:library_dressed"}) {
            d.putAll(Map.of(dressed, "smooth_sandstone", dressed + "_slab", "smooth_sandstone_slab", dressed + "_stairs", "smooth_sandstone_stairs", dressed + "_wall", "sandstone_wall"));
        }
        d.putAll(Map.of("mechanical:martial_rubble", "sandstone", "mechanical:martial_banded", "cut_sandstone", "mechanical:limestone_bricks", "cut_sandstone",
                "mechanical:limestone_brick_slab", "cut_sandstone_slab", "mechanical:limestone_brick_stairs", "sandstone_stairs", "mechanical:limestone_brick_wall", "sandstone_wall"));
        for (String part : new String[] {"", "_slab", "_stairs"}) {
            d.put("mechanical:martial_tile" + part, "mechanical:capital_roof_tiles_red" + part);
            d.put("mechanical:library_slate" + part, "mechanical:capital_roof_tiles_red" + part);
        }
        d.putAll(Map.of("short_grass", "short_dry_grass", "fern", "dead_bush", "bush", "short_dry_grass", "poppy", "dead_bush", "dandelion", "mechanical:sand_verbena",
                "oxeye_daisy", "short_dry_grass", "cornflower", "cactus_flower", "azure_bluet", "short_dry_grass", "allium", "mechanical:sand_verbena"));
        d.putAll(Map.of("lily_of_the_valley", "dead_bush", "sweet_berry_bush", "dead_bush", "podzol", "coarse_dirt", "moss_block", "sand", "rooted_dirt", "coarse_dirt",
                "oak_leaves", "mechanical:date_palm_leaves", "mechanical:trodden_earth", "mechanical:packed_sand", "spruce_fence", "jungle_fence"));
        // the desert's timber is palm: its planks, beams, fences and shutters
        for (String wood : new String[] {"spruce", "dark_oak", "oak"}) {
            for (String part : new String[] {"_planks", "_stairs", "_slab", "_fence", "_trapdoor", "_pressure_plate", "_log", "_wood", "_fence_gate"})
                d.put(wood + part, "mechanical:date_palm" + part);
            d.put("stripped_" + wood + "_log", "mechanical:stripped_date_palm_log");
        }
        // no shingles or thatch under the desert sun: red tiles, low (the barn's pitch is its own); boards are mud brick
        for (String part : new String[] {"", "_slab", "_stairs"}) {
            d.put("mechanical:market_shingle" + part, "mechanical:capital_roof_tiles_red" + part);
            d.put("mechanical:reed_thatch" + part, "mechanical:capital_roof_tiles_red" + part);
        }
        d.putAll(Map.of("mechanical:slum_boards", "mud_bricks", "mechanical:dry_stone_wall", "sandstone_wall", "mechanical:fieldstone", "sandstone"));
        // no timber frames, ivy or grey merlons in the desert
        for (String tint : new String[] {"", "_grimy", "_ochre", "_patched", "_rose", "_sage"}) d.put("mechanical:capital_timber_frame" + tint, "smooth_sandstone");
        d.putAll(Map.of("mechanical:capital_beam", "mechanical:stripped_date_palm_log", "mechanical:pine_log", "mechanical:date_palm_log", "vine", "air",
                "mechanical:rampart_merlon", "cut_sandstone", "mechanical:market_plaster", "smooth_sandstone"));
        IDS.put(Medieval.Style.DESERT, d);

        Map<String, String> s = new HashMap<>();
        // acacia for the light wood and the frames; dark oak stays for doors, hoods and brackets, so not all of it is orange
        for (String part : new String[] {"_planks", "_stairs", "_slab", "_fence", "_trapdoor", "_door", "_wall_hanging_sign", "_pressure_plate", "_log"})
            s.put("spruce" + part, "acacia" + part);
        for (String wood : new String[] {"spruce", "dark_oak"}) s.put("stripped_" + wood + "_log", "stripped_acacia_log");
        s.put("dark_oak_log", "acacia_log");
        s.putAll(Map.of("stone_bricks", "mud_bricks", "stone_brick_stairs", "mud_brick_stairs", "stone_brick_slab", "mud_brick_slab",
                "stone_brick_wall", "mud_brick_wall", "chiseled_stone_bricks", "mechanical:adobe_bricks", "polished_andesite", "packed_mud",
                "andesite", "granite", "calcite", "mechanical:wattle_and_daub", "oak_log", "acacia_log"));
        s.putAll(Map.of("deepslate_tile_stairs", "mechanical:reed_thatch_stairs", "deepslate_tiles", "mechanical:reed_thatch",
                "cobbled_deepslate_stairs", "mechanical:reed_thatch_stairs", "polished_deepslate_stairs", "mechanical:reed_thatch_stairs",
                "bricks", "mud_bricks", "brick_stairs", "mud_brick_stairs", "brick_wall", "mud_brick_wall", "deepslate_tile_slab", "mechanical:reed_thatch_slab"));
        s.putAll(Map.of("cracked_stone_bricks", "packed_mud", "mossy_stone_bricks", "mud_bricks", "cobblestone", "packed_mud", "mossy_cobblestone", "coarse_dirt",
                "cobblestone_wall", "mud_brick_wall", "mossy_cobblestone_wall", "mud_brick_wall", "cobblestone_stairs", "mud_brick_stairs", "cobblestone_slab", "mud_brick_slab"));
        s.putAll(Map.of("mechanical:rampart_ashlar", "mud_bricks", "mechanical:rampart_ashlar_weathered", "packed_mud", "mechanical:rampart_ashlar_mossy", "mechanical:adobe_bricks",
                "mechanical:rampart_coping", "polished_granite", "mechanical:rampart_coping_slab", "polished_granite_slab", "mechanical:rampart_coping_stairs", "polished_granite_stairs",
                "mechanical:rampart_corbel", "stripped_acacia_wood", "mechanical:noble_ashlar", "mud_bricks", "mechanical:noble_dressed", "packed_mud"));
        s.putAll(Map.of("mechanical:noble_dressed_slab", "mud_brick_slab", "mechanical:noble_dressed_stairs", "mud_brick_stairs", "cobbled_deepslate", "mechanical:reed_thatch",
                "polished_deepslate", "mechanical:reed_thatch", "mechanical:trodden_earth", "mechanical:trodden_earth"));
        for (String roof : new String[] {"royal_slate", "capital_roof_tiles_umber", "capital_roof_tiles_green", "capital_roof_tiles_red"})
            for (String part : new String[] {"", "_slab", "_stairs"}) s.put("mechanical:" + roof + part, "mechanical:reed_thatch" + part);
        paving(s, new String[] {"mud_bricks", "packed_mud", "mechanical:trodden_earth"}, new String[] {"packed_mud", "mud_bricks", "mechanical:trodden_earth"},
                new String[] {"mud_bricks", "packed_mud", "terracotta"}, new String[] {"mud_brick_slab", "mud_brick_slab", "mechanical:trodden_earth_slab"});
        for (String part : new String[] {"", "_slab", "_stairs"}) s.put("mechanical:market_shingle" + part, "mechanical:reed_thatch" + part);
        s.putAll(Map.of("mechanical:rampart_merlon", "mud_bricks", "mechanical:pine_log", "acacia_log", "mechanical:market_plaster", "mechanical:wattle_and_daub"));
        IDS.put(Medieval.Style.SAVANNA, s);
    }

    /** The Capital's paving (plain, worn, mossy of cobbles, flags and fans) and its cobble and fan slabs. */
    private static void paving(Map<String, String> to, String[] cobble, String[] flag, String[] fan, String[] slab) {
        String[] wear = {"", "_worn", "_mossy"};
        for (int i = 0; i < 3; i++) {
            to.put("mechanical:capital_paving_cobble" + wear[i], cobble[i]);
            to.put("mechanical:capital_paving_flag" + wear[i], flag[i]);
            to.put("mechanical:capital_paving_fan" + wear[i], fan[i]);
            to.put("mechanical:capital_paving_cobble" + wear[i] + "_slab", slab[i]);
            to.put("mechanical:capital_paving_fan" + wear[i] + "_slab", slab[i]);
        }
    }

    /** The id swaps of a style, as the string plans name blocks ("stone_bricks", "mechanical:reed_thatch"). */
    static Map<String, String> ids(Medieval.Style style) {
        return IDS.getOrDefault(style, Map.of());
    }

    private static final Map<Medieval.Style, Map<Block, Block>> BLOCKS = new ConcurrentHashMap<>();
    private static final Map<Medieval.Style, Map<BlockState, BlockState>> STATES = new ConcurrentHashMap<>();

    private static Map<Block, Block> blocks(Medieval.Style style) {
        return BLOCKS.computeIfAbsent(style, st -> {
            Map<Block, Block> out = new IdentityHashMap<>();
            ids(st).forEach((from, to) -> {
                Block a = BuiltInRegistries.BLOCK.getValue(Identifier.parse(from)), b = BuiltInRegistries.BLOCK.getValue(Identifier.parse(to));
                if (!BuiltInRegistries.BLOCK.getKey(b).toString().equals(Identifier.parse(to).toString()))
                    throw new IllegalStateException("town style " + st + ": no block " + to);
                out.put(a, b);
            });
            return out;
        });
    }

    /** {@code s} in the style's blocks, or itself where the style keeps it. */
    static BlockState apply(Medieval.Style style, BlockState s) {
        if (style == Medieval.Style.TEMPERATE) return s;
        Block to = blocks(style).get(s.getBlock());
        if (to == null) return s;
        return STATES.computeIfAbsent(style, k -> new ConcurrentHashMap<>()).computeIfAbsent(s, k -> carry(k, to.defaultBlockState()));
    }

    /**
     * A date palm standing on the ground block at y, shaped as the wild ones grow (TreeShapes' curved trunk and palm crown, as in
     * worldgen/feature/date_palm): a trunk that bends twice the same way, each bend a log set beside the one under it so the logs
     * always meet face to face, never a block hung out over the air; a crown of long fronds arching out and drooping at their tips,
     * and bunches of dates under some.
     */
    static void palm(com.mechanical.capital.CapitalParade.Put put, int x, int y, int z, long seed) {
        palm(put, x, y, z, seed, false);
    }

    /** The same palm; {@code upright} (one set by hand on a square or a street) bends at most once, high under its crown. */
    static void palm(com.mechanical.capital.CapitalParade.Put put, int x, int y, int z, long seed, boolean upright) {
        java.util.Random r = new java.util.Random(seed);
        int height = 7 + r.nextInt(4) + r.nextInt(2), radius = 4;
        int[][] sides = {{1, 0}, {-1, 0}, {0, 1}, {0, -1}};
        int[] lean = sides[r.nextInt(4)];
        int first = height / 2 + r.nextInt(2), second = r.nextInt(3) == 0 ? height : height - 2;
        if (upright) {
            first = r.nextBoolean() ? height - 2 : height;
            second = height;
        }
        BlockState log = TownGround.state("mechanical:date_palm_log[axis=y]");
        int tx = x, ty = y + 1, tz = z;
        for (int i = 0; i < height; i++, ty++) {
            put.at(tx, ty, tz, log);
            if (i == first || i == second) { // the bend: a log beside this one, and the trunk goes on up from there
                tx += lean[0];
                tz += lean[1];
                put.at(tx, ty, tz, log);
            }
        }
        BlockState leaf = TownGround.state("mechanical:date_palm_leaves[persistent=true]"), ripe = TownGround.state("mechanical:date_palm_leaves[persistent=true,age=3]");
        put.at(tx, ty, tz, leaf);
        put.at(tx, ty + 1, tz, leaf);
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) {
                if (dx == 0 && dz == 0) continue;
                boolean diagonal = dx != 0 && dz != 0;
                int length = diagonal ? radius - 1 : radius - r.nextInt(2) + 1, fy = ty;
                for (int k = 1; k <= length; k++) {
                    // a diagonal steps like a stair, a drooping tip hangs from the leaf above it
                    if (diagonal) put.at(tx + dx * k, fy, tz + dz * (k - 1), leaf);
                    boolean droop = k > 1 && k >= length - 1;
                    if (droop) put.at(tx + dx * k, fy, tz + dz * k, leaf);
                    if (droop) fy--;
                    put.at(tx + dx * k, fy, tz + dz * k, leaf);
                }
                if (!diagonal && r.nextInt(3) == 0) put.at(tx + dx, ty - 1, tz + dz, ripe); // a bunch of dates under the frond
            }
    }

    /** Whether no block of the palm {@link #palm} would grow at x, z (local, its ground block at y 0) falls in any of the boxes (local x0, z0, x1, z1). */
    static boolean palmClear(int x, int z, long seed, java.util.List<int[]> boxes) {
        boolean[] clear = {true};
        palm((bx, by, bz, s) -> {
            for (int[] b : boxes) if (bx >= b[0] && bx <= b[2] && bz >= b[1] && bz <= b[3]) clear[0] = false;
        }, x, 0, z, seed);
        return clear[0];
    }

    /**
     * An acacia of the savanna on the ground block at y: a bare trunk forking into two limbs that lean apart, each under a
     * broad flat crown, the higher one smaller.
     */
    static void acacia(com.mechanical.capital.CapitalParade.Put put, int x, int y, int z, long seed) {
        java.util.Random r = new java.util.Random(seed);
        BlockState log = TownGround.state("acacia_log[axis=y]"), wood = TownGround.state("acacia_wood"), leaf = TownGround.state("acacia_leaves[persistent=true]");
        int trunk = 3 + r.nextInt(2);
        for (int i = 1; i <= trunk; i++) put.at(x, y + i, z, log);
        int a = r.nextInt(4);
        int[][] dirs = {{1, 0}, {0, 1}, {-1, 0}, {0, -1}};
        for (int limb = 0; limb < 2; limb++) {
            int[] d = dirs[(a + 2 * limb) % 4];
            int len = 2 + r.nextInt(2) - limb, bx = x, by = y + trunk, bz = z;
            for (int k = 0; k < len; k++) {
                bx += d[0];
                bz += d[1];
                by++;
                put.at(bx, by, bz, wood);
            }
            by++;
            put.at(bx, by, bz, wood);
            int rad = limb == 0 ? 3 : 2;
            for (int dx = -rad; dx <= rad; dx++)
                for (int dz = -rad; dz <= rad; dz++) {
                    int dd = dx * dx + dz * dz;
                    if (dd > rad * rad + 1 || dd == rad * rad + 1 && r.nextBoolean()) continue;
                    put.at(bx + dx, by + 1, bz + dz, leaf);
                    if (dd <= (rad - 2) * (rad - 2) + 1) put.at(bx + dx, by + 2, bz + dz, leaf);
                }
        }
    }

    private static BlockState carry(BlockState from, BlockState to) {
        for (Property<?> p : from.getProperties()) to = carry(from, to, p);
        return to;
    }

    private static <T extends Comparable<T>> BlockState carry(BlockState from, BlockState to, Property<T> p) {
        for (Property<?> q : to.getProperties())
            if (q.getName().equals(p.getName())) {
                @SuppressWarnings("unchecked")
                Property<T> same = (Property<T>) q;
                T v = from.getValue(p);
                return same.getPossibleValues().contains(v) ? to.setValue(same, v) : to;
            }
        return to;
    }
}
