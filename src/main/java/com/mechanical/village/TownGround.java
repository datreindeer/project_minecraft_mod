package com.mechanical.village;

import com.mechanical.capital.CapitalBlocks;
import com.mechanical.capital.CapitalBlocks.Paving;
import com.mechanical.capital.CapitalFurniture;

import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CrossCollisionBlock;
import net.minecraft.world.level.block.state.BlockState;

/** What covers each column of a town land: turf and flowers, the paved roads, fields, gardens, graves, the brook and its bridges. */
final class TownGround {
    interface Put {
        void at(int y, BlockState s);
    }

    private static final java.util.Map<String, BlockState> STATES = new java.util.concurrent.ConcurrentHashMap<>();
    private static final BlockState GRASS = Blocks.GRASS_BLOCK.defaultBlockState();
    private static final String[] FLOWERS = {"poppy", "dandelion", "oxeye_daisy", "cornflower", "azure_bluet", "allium", "lily_of_the_valley"};

    private final TownLand t;

    TownGround(TownLand t) {
        this.t = t;
    }

    private java.util.List<int[]> palms;

    private java.util.List<int[]> palms() {
        if (palms == null) palms = TownBuildings.squarePalms(t);
        return palms;
    }

    static BlockState state(String spec) {
        return STATES.computeIfAbsent(spec, k -> {
            try {
                return BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, k, false).blockState();
            } catch (com.mojang.brigadier.exceptions.CommandSyntaxException e) {
                throw new IllegalArgumentException(k, e);
            }
        });
    }

    /** An octagon's "radius" at dx, dz: as far as the farther axis, or the diagonal a third in. */
    private static double octagon(double dx, double dz) {
        return Math.max(Math.max(Math.abs(dx), Math.abs(dz)), (Math.abs(dx) + Math.abs(dz)) / 1.4);
    }

    private static boolean way(byte k) {
        return k == TownLand.ROAD || k == TownLand.LANE || k == TownLand.SQUARE || k == TownLand.BRIDGE || k == TownLand.PATH || k == TownLand.COURT;
    }

    private boolean edge(int x, int z, byte k) {
        for (Direction d : Direction.Plane.HORIZONTAL) if (t.kind(x + d.getStepX(), z + d.getStepZ()) != k && !way(t.kind(x + d.getStepX(), z + d.getStepZ()))) return true;
        return false;
    }

    /** Whether a neighbouring cell is of another kind, or another field or garden. */
    private boolean border(int x, int z) {
        for (int dx = -1; dx <= 1; dx++)
            for (int dz = -1; dz <= 1; dz++) if (t.kind(x + dx, z + dz) != t.kind(x, z) || t.which(x + dx, z + dz) != t.which(x, z)) return true;
        return false;
    }

    /** The blocks of column x, z (local) from its top block s up; {@code put} takes the world's y. */
    void cover(int x, int z, int s, Put out) {
        // a hot land's blocks in place of the temperate ones (TownStyle): sand for turf, sandstone or mud brick for paving
        Put put = t.style == Medieval.Style.TEMPERATE ? out : (y, st) -> out.at(y, TownStyle.apply(t.style, st));
        boolean desert = t.style == Medieval.Style.DESERT;
        byte k = t.kind(x, z);
        BlockPos at = new BlockPos(t.cx + x, s, t.cz + z);
        double n = t.hash(x, z, 51), m = t.hash(x, z, 52);
        boolean half = (t.half(x, z) & 1) == 1;
        switch (k) {
            case TownLand.ROAD, TownLand.LANE -> {
                double past = Math.hypot(x, z) < t.inner() ? -20 : t.past(x, z);
                boolean edge = edge(x, z, k);
                if (t.village || past > 8 + 4 * t.noise(x, z, 4, 53)) { // outside the gates the road is trodden earth, and all a village's ways
                    put.at(s, edge && n < 0.35 ? GRASS : state(n < 0.75 ? "mechanical:trodden_earth" : "coarse_dirt"));
                    return;
                }
                boolean lane = k == TownLand.LANE;
                double wild = t.noise(x, z, 9, 54);
                if (edge && n < (lane ? 0.45 : 0.16) + 0.3 * wild - 0.1) {
                    put.at(s, m < 0.4 ? GRASS : state(m < 0.75 ? "mechanical:trodden_earth" : "coarse_dirt"));
                    return;
                }
                int wear = t.noise(x, z, 12, 55) + n * 0.25 > (lane ? 0.78 : 0.92) || edge && n < 0.5 ? 2 : t.noise(x, z, 7, 56) + m * 0.3 > (lane ? 0.5 : 0.66) ? 1 : 0;
                put.at(s, CapitalBlocks.paving(Paving.COBBLE, wear, at));
                if (half) put.at(s + 1, CapitalBlocks.pavingSlab(Paving.COBBLE, wear, at));
            }
            case TownLand.PATH -> put.at(s, desert ? state(n < 0.45 ? "packed_mud" : n < 0.85 ? "mechanical:packed_sand" : "mechanical:mudstone") : n < 0.4 && !t.village ? CapitalBlocks.paving(Paving.FLAG, m < 0.5 ? 1 : 2, at) : n < 0.8 ? state("mechanical:trodden_earth") : state(t.village ? "coarse_dirt" : "gravel"));
            case TownLand.GREEN -> { // the village green: worn bare where folk cross it, daisies at its edges
                double worn = t.noise(x, z, 6, 65);
                put.at(s, worn > 0.72 && n < 0.6 ? state(n < 0.3 ? "mechanical:trodden_earth" : "coarse_dirt") : GRASS);
                if (worn <= 0.72 && n < 0.18) put.at(s + 1, state(m < 0.5 ? "short_grass" : m < 0.8 ? "oxeye_daisy" : "dandelion"));
            }
            case TownLand.SQUARE -> {
                double[] c = t.square();
                double ring = Math.hypot(x - c[0], z - c[1]);
                int wear = t.noise(x, z, 9, 57) + n * 0.2 > 0.9 ? 2 : t.noise(x, z, 6, 58) + m * 0.2 > 0.65 ? 1 : 0;
                boolean border = false;
                for (Direction d : Direction.Plane.HORIZONTAL) border |= !way(t.kind(x + d.getStepX(), z + d.getStepZ()));
                if (desert) { // a kerb of mud brick, a ring of mosaic round the fountain, a field of adobe in a wide lattice of darker mud brick, a planter round each palm
                    boolean band = Math.floorMod(x - (int) c[0], 9) == 0 || Math.floorMod(z - (int) c[1], 9) == 0;
                    int planter = 9;
                    for (int[] p : palms()) planter = Math.min(planter, Math.max(Math.abs(p[0] - x), Math.abs(p[1] - z)));
                    if (planter <= 1) { // the bed: packed sand, a little rooted earth, a fallen frond
                        put.at(s, state(n < 0.3 ? "rooted_dirt" : "mechanical:packed_sand"));
                        if (m < 0.15 && planter == 1) put.at(s + 1, state("mechanical:date_palm_leaf_litter"));
                        return;
                    }
                    if (planter == 2) { // its kerb: a low wall of sandstone slabs, a seat in the palm's shade
                        put.at(s, state("cut_sandstone"));
                        put.at(s + 1, state("smooth_sandstone_slab"));
                        return;
                    }
                    // the mosaic an octagon round the fountain, edged by one clean line of mud brick: straight sides and even corners
                    double ox = x - c[0], oz = z - c[1];
                    boolean mosaic = octagon(ox, oz) <= 7, kerb = mosaic && (octagon(ox + 1, oz) > 7 || octagon(ox - 1, oz) > 7 || octagon(ox, oz + 1) > 7 || octagon(ox, oz - 1) > 7);
                    put.at(s, border || kerb ? state("mud_bricks") : mosaic ? state("mechanical:warm_mosaic_tiles")
                            : band ? state(n < 0.15 ? "packed_mud" : "mud_bricks") : CapitalBlocks.paving(Paving.FAN, wear, at));
                    return;
                }
                put.at(s, border || ring > 6.5 && ring < 7.6 ? CapitalBlocks.COPING.get().defaultBlockState() : CapitalBlocks.paving(ring <= 6.5 ? Paving.FLAG : Paving.FAN, wear, at));
            }
            case TownLand.COURT -> put.at(s, CapitalBlocks.paving(desert ? Paving.COBBLE : Paving.FLAG, n < 0.2 ? 2 : m < 0.4 ? 1 : 0, at));
            case TownLand.WATER -> {
                int w = t.water(x, z), shore = 3;
                for (int dx = -2; dx <= 2; dx++) for (int dz = -2; dz <= 2; dz++) if (t.kind(x + dx, z + dz) != TownLand.WATER) shore = Math.min(shore, Math.max(Math.abs(dx), Math.abs(dz)));
                int bed = shore < 3 ? Math.max(s, w - 1 - shore) : s; // the bed shelves up to the banks, a block deep at the edge: no sheer wall under the water
                BlockState floor = state(n < 0.6 ? "gravel" : n < 0.8 ? "clay" : "sand");
                for (int y = s; y <= bed; y++) put.at(y, floor);
                for (int y = bed + 1; y < w; y++) put.at(y, Blocks.WATER.defaultBlockState());
                boolean bank = edge(x, z, k);
                if (bank && t.noise(x, z, 5, 59) > 0.62) {
                    put.at(w - 1, state("gravel")); // a shoal with reeds on it
                    put.at(w - 2, state("gravel"));
                    put.at(w, state("sugar_cane"));
                    if (n < 0.6) put.at(w + 1, state("sugar_cane"));
                } else if (t.noise(x, z, 4, 60) > 0.75 && n < 0.5) put.at(w, state("lily_pad"));
            }
            case TownLand.BRIDGE -> bridge(x, z, s, at, n, put);
            case TownLand.FIELD -> field(x, z, s, n, m, put);
            case TownLand.GARDEN -> {
                if (border(x, z)) {
                    put.at(s, GRASS);
                    if (n > 0.07) put.at(s + 1, desert ? state("mud_brick_wall") : fence(x, z, s)); // the desert's: a low wall of mud brick against the sand
                } else if (Math.floorMod(x + t.which(x, z), 3) == 0) put.at(s, state(n < 0.5 ? "mechanical:trodden_earth" : "coarse_dirt"));
                else if (t.which(x, z) % 4 == 3) {
                    put.at(s, GRASS);
                    put.at(s + 1, n < 0.5 ? state(FLOWERS[(int) (m * FLOWERS.length)]) : n < 0.7 ? t.crops.bush(t.which(x, z)) : state("short_grass"));
                } else {
                    put.at(s, state("farmland[moisture=7]"));
                    if (n < 0.9) put.at(s + 1, t.crops.bed(z / 2 + t.which(x, z) * 3, 0.55 + 0.45 * m));
                }
            }
            case TownLand.GRAVES -> {
                put.at(s, GRASS);
                if (border(x, z)) {
                    boolean gap = nearWay(x, z, 3);
                    if (!gap) put.at(s + 1, state(n < 0.5 ? "mossy_cobblestone_wall" : "cobblestone_wall"));
                } else if (Math.floorMod(x, 4) == 0 && Math.floorMod(z, 4) == 0 && n < 0.8)
                    put.at(s + 1, CapitalFurniture.of(m < 0.6 ? "cathedral_grave_marker" : m < 0.9 ? "cathedral_grave_cross" : "cathedral_grave_lantern", Direction.SOUTH, 0));
                else if (n < 0.25) put.at(s + 1, state(m < 0.7 ? "short_grass" : m < 0.85 ? "fern" : "oxeye_daisy"));
            }
            case TownLand.PASTURE -> {
                put.at(s, n < 0.06 ? state("coarse_dirt") : GRASS);
                if (border(x, z) && t.style == Medieval.Style.SAVANNA && !nearWay(x, z, 2)) { // a kraal: thorn brush piled between stakes
                    put.at(s + 1, Math.floorMod(x + z, 4) == 0 ? state("acacia_fence") : state(n < 0.5 ? "acacia_leaves[persistent=true]" : "mechanical:date_palm_leaf_litter"));
                    if (n < 0.3) put.at(s + 2, state("acacia_leaves[persistent=true]"));
                } else if (border(x, z)) put.at(s + 1, fence(x, z, s));
                else if (n > 0.8) put.at(s + 1, state("short_grass"));
            }
            case TownLand.VINES -> {
                int row = Math.floorMod(z, 4);
                put.at(s, row == 0 ? state("coarse_dirt") : GRASS);
                if (row == 0 && !border(x, z)) {
                    if (Math.floorMod(x, 4) == 0) for (int y = 1; y <= 2; y++) put.at(s + y, state("spruce_fence"));
                    else for (int y = 1; y <= 2; y++) if (y == 1 || n < 0.7) put.at(s + y, state("mechanical:grape_vine"));
                }
            }
            case TownLand.ORCHARD -> {
                put.at(s, GRASS);
                if (border(x, z)) put.at(s + 1, fence(x, z, s));
                else if (n < 0.3) put.at(s + 1, state(m < 0.85 ? "short_grass" : "dandelion"));
            }
            case TownLand.RING -> {
                double p = t.past(x, z);
                boolean beat = Math.abs(p + 8.5 + 1.5 * (t.noise(x, z, 14, 61) - 0.5)) < 1.1; // the guards' round
                put.at(s, beat && n < 0.8 ? state(n < 0.55 ? "mechanical:trodden_earth" : "coarse_dirt") : GRASS);
                if (!beat && m < (desert ? 0.03 : 0.16)) put.at(s + 1, state("short_grass"));
            }
            case TownLand.WILD -> wild(x, z, s, true, out);
            case TownLand.PLOT -> {
                put.at(s, t.which(x, z) == 1 ? n < 0.25 ? state("coarse_dirt") : GRASS : state("dirt"));
                if (desert && t.which(x, z) == 1 && !half && t.noise(x, z, 5, 68) > 0.45 && n < 0.75) { // sand drifted against a house's wall
                    boolean wall = false;
                    for (Direction d : Direction.Plane.HORIZONTAL)
                        wall |= t.kind(x + d.getStepX(), z + d.getStepZ()) == TownLand.PLOT && t.which(x + d.getStepX(), z + d.getStepZ()) == 0;
                    if (wall) put.at(s + 1, state("mechanical:sand_slab"));
                }
            }
            default -> {
                if (desert) { // sand drifted in ripples, a dry tuft or a dead bush, now and then a cactus
                    double drift = t.noise(x, z, 6, 66);
                    put.at(s, state(drift > 0.78 && n < 0.5 ? "mechanical:packed_sand" : drift < 0.14 && n < 0.35 || n < 0.006 ? "coarse_dirt" : "sand"));
                    // low dunes on the open sand, in half steps from the ground all round them (the plan's own half steps too), clear of the ways
                    int dune = dune(x, z);
                    if (dune > 0) {
                        int e = (t.half(x, z) & 1) + dune; // half blocks over the full block s
                        for (int y = 1; y <= e / 2; y++) put.at(s + y, state("sand"));
                        if ((e & 1) == 1) put.at(s + e / 2 + 1, state("mechanical:sand_slab"));
                        return;
                    }
                    if (n > 0.97) put.at(s + 1, state(m < 0.5 ? "short_dry_grass" : m < 0.8 ? "dead_bush" : "tall_dry_grass"));
                    else if (n < 0.004 && t.past(x, z) < -6) for (int y = 1; y <= 1 + (int) (m * 2.5); y++) put.at(s + y, state("cactus"));
                    return;
                }
                put.at(s, GRASS);
                double patch = t.noise(x, z, 8, 62);
                if (patch > 0.72 && n < 0.35) put.at(s + 1, state(FLOWERS[(int) (t.noise(x, z, 30, 63) * 0.999 * FLOWERS.length)]));
                else if (n < 0.22) put.at(s + 1, state(m < 0.9 ? "short_grass" : m < 0.97 ? "fern" : "bush"));
            }
        }
    }

    /**
     * The cleared ground outside a wall (a village's edge), at local x, z over its top block s: kept open for the watch to see far, but
     * grazed and left to itself, not mown: tufts and tall grass, flowers in drifts, a bush, a stone, a stump of a tree felled for the
     * view; more of it the farther out. {@code soil}: lay the top block too. The desert's is dry grass, dead bushes and stones in the sand,
     * the savanna's tufts in dry grass, bare red earth and now and then a termite mound.
     */
    void wild(int x, int z, int s, boolean soil, Put out) {
        double p = t.past(x, z), far = smooth(t.village ? 2 : 5, t.village ? 30 : 40, p);
        double n = t.hash(x, z, 81), m = t.hash(x, z, 82), tuft = t.noise(x, z, 9, 83), drift = t.noise(x, z, 17, 84);
        boolean thick = tuft > 0.6; // the grass grows in thicker patches here and there
        String top;
        String on = null, tall = null;
        if (t.style == Medieval.Style.DESERT) {
            top = drift > 0.8 && n < 0.5 || drift < 0.12 && n < 0.2 ? "mechanical:packed_sand" : "sand"; // no grey or speckled blotches
            if (n < 0.008 + 0.03 * far * (thick ? 1.5 : 0.3)) on = m < 0.6 ? "short_dry_grass" : m < 0.8 ? "dead_bush" : null;
            if (on == null && n < 0.006 + 0.02 * far * (thick ? 1.5 : 0.3) && m >= 0.8) tall = "tall_dry_grass";
            else if (n > 0.993 - 0.006 * far) on = m < 0.6 ? "mechanical:loose_stone[size=" + (1 + (int) (m * 5)) + "]" : m < 0.85 ? "mechanical:loose_limestone[size=1]" : "dead_bush";
        } else {
            boolean savanna = t.style == Medieval.Style.SAVANNA;
            top = drift > (savanna ? 0.8 : 0.88) && n < 0.3 || n < (savanna ? 0.03 : 0.006) ? "coarse_dirt" : "grass_block";
            double grass = (savanna ? 0.22 : 0.18) + 0.3 * far + (thick ? 0.22 : -0.08);
            if (n < grass) {
                if (m < 0.1 + 0.25 * far * (thick ? 1 : 0.4)) tall = savanna && m < 0.06 ? "tall_dry_grass" : "tall_grass";
                else if (savanna) on = m < 0.6 ? "short_grass" : "short_dry_grass";
                else if (drift > 0.66 && m < 0.75) on = FLOWERS[(int) (t.noise(x, z, 31, 85) * 0.999 * FLOWERS.length)];
                else on = m < 0.88 ? "short_grass" : "fern";
            } else if (n > 0.994 - 0.01 * far) { // the odd thing a scythe went round
                double r = t.hash(x, z, 86);
                on = r < 0.35 ? "mechanical:loose_stone[size=" + (1 + (int) (m * 2.99)) + "]" : r < 0.6 && p > 10 ? (savanna ? "mechanical:acacia_stump" : m < 0.5 ? "mechanical:oak_stump" : "mechanical:spruce_stump")
                        : r < 0.8 ? savanna ? "dead_bush" : "bush" : savanna && p > 12 ? "mechanical:termite_mound[tip=false]" : "mossy_cobblestone";
            }
        }
        if (soil || !top.equals("grass_block") && !top.equals("sand")) out.at(s, state(top));
        if (top.equals("coarse_dirt") || top.equals("gravel")) {
            if (on != null && !on.contains("stone") && !on.contains("stump") && !on.contains("termite")) on = null; // nothing grows on the bare patches
            tall = null;
        }
        if (tall != null) {
            out.at(s + 1, state(tall.startsWith("tall_dry") ? tall : tall + "[half=lower]"));
            if (!tall.startsWith("tall_dry")) out.at(s + 2, state(tall + "[half=upper]"));
        } else if (on != null) {
            if (on.equals("mossy_cobblestone")) { // a boulder sunk in the turf
                out.at(s, state(m < 0.5 ? "mossy_cobblestone" : "cobblestone"));
                out.at(s + 1, state(m < 0.3 ? "mechanical:loose_stone[size=3]" : "moss_carpet"));
            } else if (on.startsWith("mechanical:termite_mound")) {
                out.at(s + 1, state(on));
                out.at(s + 2, state("mechanical:termite_mound[tip=" + (m < 0.5) + "]"));
                if (m >= 0.5) out.at(s + 3, state("mechanical:termite_mound[tip=true]"));
            } else out.at(s + 1, state(on));
        }
    }

    private static double smooth(double a, double b, double v) {
        double k = Math.clamp((v - a) / (b - a), 0, 1);
        return k * k * (3 - 2 * k);
    }

    /**
     * How high a dune may want to rise at x, z in half blocks (0 to 3), on open sand only, clear of ways, trees and things set down:
     * single low mounds here and there (one to a cell 11 across, some cells bare), each of its own size, drawn out a little
     * along the wind, its outline ragged; a slab round its rim, a block of sand inside, a slab crest on the bigger ones. Where the
     * ground's own half step runs by, sand lies against its foot here and there, so no step runs on long and straight.
     */
    private int duneWish(int x, int z) {
        if (!t.holds(x, z) || t.kind(x, z) != TownLand.GRASS || nearWay(x, z, 1) || t.busy(x, z)) return 0;
        int w = 0, cx = Math.floorDiv(x, 11), cz = Math.floorDiv(z, 11);
        for (int i = cx - 1; i <= cx + 1; i++)
            for (int j = cz - 1; j <= cz + 1; j++) {
                if (t.hash(i, j, 70) < 0.35) continue; // a bare cell
                double mx = i * 11 + 1.5 + t.hash(i, j, 71) * 8, mz = j * 11 + 1.5 + t.hash(i, j, 72) * 8, r = 2.2 + t.hash(i, j, 73) * 3.6;
                double d = Math.hypot((x - mx) * 0.78, z - mz) / (r * (0.72 + 0.56 * t.noise(x, z, 3.5, 74)));
                if (d >= 1) continue;
                w = Math.max(w, d > 0.72 ? 1 : r > 4.2 && d < 0.32 ? 3 : 2);
            }
        if (w == 0 && t.noise(x, z, 5, 75) > 0.5) // against the foot of the ground's own half step
            for (Direction s : Direction.Plane.HORIZONTAL)
                if (t.kind(x + s.getStepX(), z + s.getStepZ()) == TownLand.GRASS && t.half(x + s.getStepX(), z + s.getStepZ()) > t.half(x, z)) w = 1;
        return w;
    }

    /**
     * The dune at x, z in half blocks over the plan's ground: as high as it wants, but never more than a half block over any column
     * near it (dune and ground together), so it runs out in half steps on every side, never a block-high ledge where the open sand
     * meets a way, a field or a yard.
     */
    private int dune(int x, int z) {
        int wish = duneWish(x, z);
        if (wish == 0) return 0;
        int here = t.half(x, z), top = here + wish;
        for (int dx = -4; dx <= 4; dx++)
            for (int dz = -4; dz <= 4; dz++) {
                int d = Math.max(Math.abs(dx), Math.abs(dz));
                if (d == 0 || !t.holds(x + dx, z + dz) || t.half(x + dx, z + dz) == Short.MIN_VALUE) continue;
                byte k = t.kind(x + dx, z + dz);
                // ground without a half slab of its own counts at its full block
                int floor = k == TownLand.SQUARE || k == TownLand.COURT || k == TownLand.BRIDGE || k == TownLand.WATER || k == TownLand.PLOT ? t.half(x + dx, z + dz) & ~1 : t.half(x + dx, z + dz);
                top = Math.min(top, floor + duneWish(x + dx, z + dz) + d);
            }
        return Math.max(0, top - here);
    }

    private boolean nearWay(int x, int z, int r) {
        for (int dx = -r; dx <= r; dx++) for (int dz = -r; dz <= r; dz++) if (way(t.kind(x + dx, z + dz))) return true;
        return false;
    }

    /** A fence joined to the fences beside it that stand at its height: the neighbour may lie in a chunk not made yet. */
    private BlockState fence(int x, int z, int s) {
        BlockState f = Blocks.SPRUCE_FENCE.defaultBlockState();
        for (Direction d : Direction.Plane.HORIZONTAL) {
            int nx = x + d.getStepX(), nz = z + d.getStepZ();
            if (t.kind(nx, nz) == t.kind(x, z) && t.which(nx, nz) == t.which(x, z) && border(nx, nz) && !t.fieldGate(nx, nz) && t.ground(nx, nz) - 1 == s)
                f = f.setValue(CrossCollisionBlock.PROPERTY_BY_DIRECTION.get(d), true);
        }
        return f;
    }

    private void field(int x, int z, int s, double n, double m, Put put) {
        int w = t.which(x, z);
        if (border(x, z)) { // a fence round it, open where a road is near
            put.at(s, GRASS);
            if (!nearWay(x, z, 3) && !t.fieldGate(x, z)) put.at(s + 1, n < 0.12 ? state("oak_leaves[persistent=true]") : fence(x, z, s));
            return;
        }
        boolean level = true;
        for (Direction d : Direction.Plane.HORIZONTAL) level &= t.ground(x + d.getStepX(), z + d.getStepZ()) - 1 == s && t.kind(x + d.getStepX(), z + d.getStepZ()) == TownLand.FIELD;
        if (t.dry(w)) { // a date grove as an oasis garden: rows of palms on a strip of sand, and between them crops sown either side of a channel
            int row = t.groveRow(w, x);
            if (row == 0) {
                put.at(s, state(n < 0.15 ? "coarse_dirt" : n < 0.3 ? "mechanical:packed_sand" : "sand"));
                if (m < 0.12) put.at(s + 1, state("mechanical:date_palm_leaf_litter"));
                else if (m > 0.93) put.at(s + 1, state("short_dry_grass"));
                return;
            }
            if (row == 3 && level) { // the channel from the grove's cistern, in a bed of sandstone
                put.at(s - 1, state("smooth_sandstone"));
                put.at(s, Blocks.WATER.defaultBlockState());
                return;
            }
            int age = 3 + (int) (t.noise(x, z, 12, 64) * 3.99 + m);
            t.crops.field(Math.floorDiv(x - t.groveRow(w, x), 6) + (row < 3 ? 0 : 1) + w, Math.min(7, age) / 7.0, n, s, put);
            return;
        }
        boolean along = (w & 1) == 0;
        int u = along ? x : z, v = along ? z : x, row = Math.floorMod(v, 9);
        if (row == 0) { // a balk of turf between the strips
            put.at(s, n < 0.5 ? GRASS : state("mechanical:trodden_earth"));
            if (n < 0.012) put.at(s + 1, state("hay_block"));
            return;
        }
        if (row == 4 && (t.style == Medieval.Style.DESERT || Math.floorMod(u, 8) == 4) && level) {
            put.at(s, Blocks.WATER.defaultBlockState());
            return;
        }
        if (w % 7 == 6) { // lying fallow this year
            put.at(s, n < 0.6 ? state("coarse_dirt") : GRASS);
            if (n > 0.8) put.at(s + 1, state("short_grass"));
            return;
        }
        int age = 3 + (int) (t.noise(x, z, 12, 64) * 3.99 + m);
        t.crops.field(Math.floorDiv(v, 9) + w, Math.min(7, age) / 7.0, n, s, put);
    }

    /** The bridge: cobbles over a low arch, a parapet of coped ashlar each side, solid where it runs out on the bank. */
    private void bridge(int x, int z, int s, BlockPos at, double n, Put put) {
        boolean parapet = t.which(x, z) == 1;
        int w = t.water(x, z);
        BlockState stone = CapitalBlocks.AshlarBlock.at(CapitalBlocks.ASHLAR.get().defaultBlockState(), at);
        if (w != TownLand.NONE) {
            put.at(w - 4, state("gravel"));
            for (int y = w - 3; y < w; y++) put.at(y, Blocks.WATER.defaultBlockState());
            for (int y = w; y < s; y++) put.at(y, Blocks.AIR.defaultBlockState());
        }
        put.at(s, parapet ? stone : CapitalBlocks.paving(Paving.COBBLE, n < 0.2 ? 2 : n < 0.5 ? 1 : 0, at));
        if (parapet) put.at(s + 1, CapitalBlocks.AshlarBlock.at(CapitalBlocks.ASHLAR.get().defaultBlockState(), at.above()));
        if (parapet) put.at(s + 2, CapitalBlocks.COPING_SLAB.get().defaultBlockState());
    }
}
