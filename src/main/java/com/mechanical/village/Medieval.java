package com.mechanical.village;

import java.util.LinkedHashMap;
import java.util.Map;

import com.mechanical.capital.CapitalFurniture;
import com.mechanical.capital.CapitalKit;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.state.BlockState;

/**
 * The medieval look of the plains towns (docs/villages-plan.md): houses, town wall, round towers and the gatehouse, as
 * block plans. Everything is drawn in local coordinates (y 0 = the first block above the ground, front/outside toward -z)
 * and turned into place by {@link #at}.
 */
public final class Medieval {
    /**
     * The climate a town is built for: the temperate timber town, the desert's sandstone and mud brick with flat roofs, or
     * the savanna's acacia frames, daub and thatch. The same streets, wall and people.
     */
    public enum Style { TEMPERATE, DESERT, SAVANNA }

    /** The blocks drawn so far, in the order they are placed. */
    public final Map<BlockPos, BlockState> blocks = new LinkedHashMap<>();
    public final Style style;

    /**
     * A spot where one of the townsfolk works or sleeps: {@code job} names the work ("miller", "guard", "bed_soldier"), {@code at} is where
     * they stand (a bed: its head block), {@code facing} what they look at from there.
     */
    public record Post(String job, BlockPos at, Direction facing) {}

    public final java.util.List<Post> posts = new java.util.ArrayList<>();

    /** Marks x, y, z (before the plot's turn) as a {@link Post}. */
    public Medieval post(int x, int y, int z, String job, Direction facing) {
        posts.add(new Post(job, world(x, y, z), rotation.rotate(facing)));
        return this;
    }

    private BlockPos origin = BlockPos.ZERO;
    private Rotation rotation = Rotation.NONE;

    public Medieval() {
        this(Style.TEMPERATE);
    }

    public Medieval(Style style) {
        this.style = style;
    }

    /** Everything drawn after this is placed with local 0,0,0 on {@code o}, turned by {@code r} (CW90: front faces east). */
    public Medieval at(BlockPos o, Rotation r) {
        origin = o;
        rotation = r;
        kit = null;
        stair = null;
        return this;
    }

    void put(int x, int y, int z, String spec) {
        BlockState state;
        try {
            state = BlockStateParser.parseForBlock(BuiltInRegistries.BLOCK, spec, false).blockState();
        } catch (CommandSyntaxException e) {
            throw new IllegalArgumentException(spec, e);
        }
        BlockPos p = origin.offset(new BlockPos(x, y, z).rotate(rotation));
        state = TownStyle.apply(style, state).rotate(rotation); // the climate's blocks in place of the temperate ones the plans name
        if (state.getBlock() instanceof com.mechanical.capital.CapitalBlocks.AshlarBlock) state = com.mechanical.capital.CapitalBlocks.AshlarBlock.at(state, p);
        blocks.remove(p); // re-inserted, so the later block is also placed later
        blocks.put(p, state);
    }

    private void box(int x0, int y0, int z0, int x1, int y1, int z1, String spec) {
        for (int y = y0; y <= y1; y++)
            for (int x = x0; x <= x1; x++) for (int z = z0; z <= z1; z++) put(x, y, z, spec);
    }

    private static int noise(int x, int y, int z) {
        int h = x * 73428767 ^ y * 5237 ^ z * 912931;
        return ((h ^ (h >>> 13)) * 1274126177 >>> 8) % 100;
    }

    /** Weathered masonry: darker, mossier and rougher near the ground. */
    void stone(int x, int y, int z) {
        int n = noise(x + origin.getX(), y, z + origin.getZ());
        String s;
        if (style == Style.DESERT) s = y <= 1 ? n < 60 ? "sandstone" : n < 82 ? "cut_sandstone" : "smooth_sandstone"
                : n < 64 ? "cut_sandstone" : n < 84 ? "sandstone" : "smooth_sandstone";
        else if (style == Style.SAVANNA) s = y <= 1 ? n < 45 ? "cobblestone" : n < 70 ? "granite" : n < 85 ? "mossy_cobblestone" : "packed_mud" // a stone foot
                : n < 62 ? "mud_bricks" : n < 78 ? "packed_mud" : n < 92 ? "mechanical:adobe_bricks" : "granite";
        else if (y <= 1) s = n < 40 ? "cobblestone" : n < 58 ? "mossy_cobblestone" : n < 78 ? "stone_bricks" : n < 88 ? "mossy_stone_bricks" : "andesite";
        else s = n < 74 ? "stone_bricks" : n < 82 ? "cracked_stone_bricks" : n < 90 ? "andesite" : n < 95 ? "cobblestone" : "mossy_stone_bricks";
        put(x, y, z, s);
    }

    // ---- houses ----

    private static final String PLASTER = "calcite";
    /** The timber of the house being drawn: dark oak, or spruce for a lighter frame. */
    private String BEAM = "dark_oak_log", POST = "stripped_dark_oak_log";

    /** A beam lying along x or z. */
    private String beam(char axis) {
        return BEAM + "[axis=" + axis + "]";
    }

    /** A window in a side face (x). */
    private void sideWindow(int x, int y, int z) {
        put(x, y, z, "glass_pane[north=true,south=true]");
    }

    /** Weathered patches in a masonry roof: here and there an odd tile. */
    private String mixed(String kind, int x, int y, int z) {
        int n = noise(x + origin.getX() * 3, y + origin.getY(), z + origin.getZ() * 3);
        return switch (kind) {
            case "deepslate_tile" -> n < 10 ? "cobbled_deepslate" : n < 18 ? "polished_deepslate" : kind;
            case "brick" -> n < 14 ? "mud_brick" : kind;
            default -> kind;
        };
    }

    /** The wood a roof is edged with, so its outline reads against the next roof. */
    private static String trim(String roofKind) {
        return roofKind.equals("dark_oak") ? "spruce" : roofKind.equals(THATCH) ? THATCH : "dark_oak";
    }

    /** The ridge of a wooden roof is capped in its trim wood, so seen from above the roofs part along a line. */
    private static String ridgeCap(String roofKind, String here) {
        return roofKind.endsWith("_tile") || roofKind.equals("brick") || roofKind.equals(THATCH) ? here : trim(roofKind);
    }

    /** The savanna's roofs: reed thatch, edged in acacia (the trim's dark oak, swapped). */
    static final String THATCH = "mechanical:reed_thatch";

    private static String solid(String roofKind) {
        return switch (roofKind) {
            case THATCH -> THATCH;
            case "deepslate_tile" -> "deepslate_tiles";
            case "brick" -> "bricks";
            case "mud_brick" -> "mud_bricks";
            case "cobbled_deepslate", "polished_deepslate" -> roofKind;
            default -> roofKind + "_planks";
        };
    }

    /**
     * A gable roof with its ridge along z over x = 0..w-1 and z = z0..z1, its eaves one row above {@code top}. {@code rise} 2 is
     * the steep town roof. It never leaves the walls sideways, so houses can stand wall to wall.
     */
    private void gableRoof(int w, int z0, int z1, int top, int rise, String kind) {
        int mid = w / 2;
        for (int z = z0; z <= z1; z++) {
            String k = z == z0 || z == z1 ? trim(kind) : kind;
            for (int i = 0; i < mid; i++) {
                int y = top + 1 + rise * i;
                for (int x : new int[] {i, w - 1 - i}) {
                    String tile = i == 0 ? trim(kind) : k.equals(kind) ? mixed(kind, x, y, z) : k;
                    put(x, y, z, tile + "_stairs[facing=" + (x == i ? "east" : "west") + "]");
                    if (rise == 2 && i > 0) put(x, y - 1, z, solid(k));
                }
            }
            int ridge = top + 1 + rise * mid;
            String cap = ridgeCap(kind, k);
            for (int y = ridge - rise + 1; y <= ridge; y++) put(mid, y, z, solid(y == ridge ? cap : k));
            put(mid, ridge + 1, z, cap + "_slab");
        }
        int ridge = top + 1 + rise * mid; // a carved post on the front gable's tip
        put(mid, ridge + 1, z0, solid(trim(kind)));
        put(mid, ridge + 2, z0, (kind.equals(THATCH) ? "dark_oak" : trim(kind)) + "_fence");
    }

    /** Plaster and timber in the two gable triangles under {@link #gableRoof}, in the faces z = front and back. */
    private void gables(int w, int front, int back, int top, int rise, String plaster) {
        for (int x = 1; x < w - 1; x++) {
            int i = Math.min(x, w - 1 - x);
            int under = top + rise * i - (rise == 2 && x != w / 2 ? 1 : 0) - (x == w / 2 && rise == 2 ? 2 : 0);
            for (int y = top + 1; y <= under; y++)
                for (int z : new int[] {front, back}) put(x, y, z, y == top + 3 ? beam('x') : x == w / 2 ? POST : plaster);
        }
        if (rise * (w / 2) >= 4) put(w / 2, top + 2, front, "glass_pane[east=true,west=true]");
    }

    /** A 45 degree roof with its ridge along x, parallel to the street, eaves over z = z0..z1; gables in the side faces. */
    private void sideRoof(int w, int d, int front, int z0, int z1, int top, String kind, String plaster) {
        for (int z = z0; z <= z1; z++) {
            int i = Math.min(z - z0, z1 - z), y = top + 1 + i;
            boolean ridge = z - z0 == z1 - z;
            for (int x = 0; x < w; x++) {
                if (ridge) {
                    put(x, y, z, solid(ridgeCap(kind, kind)));
                    put(x, y + 1, z, ridgeCap(kind, kind) + "_slab");
                } else put(x, y, z, (z == z0 ? trim(kind) : mixed(kind, x, y, z)) + "_stairs[facing=" + (z - z0 < z1 - z ? "south" : "north") + "]");
            }
            if (z >= front && z < d)
                for (int x : new int[] {0, w - 1})
                    for (int g = top + 1; g < y; g++) put(x, g, z, z == (z0 + z1) / 2 ? POST : plaster);
        }
    }

    /** What makes one town house differ from the next. {@code ground}: 0 stone, 1 brick, 2 timbered. */
    public record House(int w, int d, int storeys, int ground, boolean shop, boolean steep, boolean sideRidge, String roof, String plaster) {}

    /**
     * One house of a terrace: front at z = 0 toward the street, nothing outside x = 0..w-1 so it stands wall to wall with its
     * neighbours. With {@code jetty} (the street is clear in front) the upper floors and roof lean out over it.
     */
    public Medieval house(House h, boolean jetty, int seed, int doorX, boolean[] flush) {
        if (style == Style.DESERT) return desertHouse(h, jetty, seed, doorX, flush);
        int w = h.w(), d = h.d(), top = 3 + 4 * h.storeys(), front = jetty ? -1 : 0;
        boolean spruce = noise(seed, 9, 0) < 45;
        BEAM = spruce ? "spruce_log" : "dark_oak_log";
        POST = spruce ? "stripped_spruce_log" : "stripped_dark_oak_log";
        box(0, -1, 0, w - 1, -1, d - 1, "spruce_planks");
        String glass = "glass_pane[east=true,west=true]";
        String[] shutterWoods = {"dark_oak", "mangrove", "crimson", "mangrove"};
        String shutter = noise(seed, 13, 0) < 45 ? shutterWoods[noise(seed, 14, 0) % shutterWoods.length] + "_trapdoor[open=true,facing=north,half=bottom]" : null;
        // ground floor: a stone, brick or timbered shell
        for (int y = 0; y <= 3; y++)
            for (int x = 0; x < w; x++)
                for (int z = 0; z < d; z++) {
                    if (x > 0 && x < w - 1 && z > 0 && z < d - 1) continue;
                    boolean corner = (x == 0 || x == w - 1) && (z == 0 || z == d - 1);
                    if (h.ground() == 0) stone(x, y, z);
                    else if (h.ground() == 1) put(x, y, z, corner && y < 3 ? (noise(x, y, seed) < 50 ? "stone_bricks" : "andesite") // stone quoins
                            : noise(x + seed, y, z) < 88 ? "bricks" : "granite");
                    else put(x, y, z, y == 0 ? (noise(x + seed, 0, z) < 60 ? "cobblestone" : "stone_bricks") : corner ? BEAM
                            : y == 3 ? beam(x == 0 || x == w - 1 ? 'z' : 'x') : h.plaster());
                }
        // windows in the wall under a timber lintel; a shop has one in every bay
        for (int x = 1; x < w - 1; x++) {
            boolean window = h.shop() ? Math.abs(x - doorX) > 1 : Math.abs(x - doorX) > 1 && (x - doorX) % 2 == 0;
            if (!window) continue;
            put(x, 1, 0, glass);
            put(x, 2, 0, glass);
            if (h.ground() < 2) put(x, 3, 0, beam('x'));
            if (!h.shop() && shutter != null)
                for (int s : new int[] {x - 1, x + 1})
                    if (s > 0 && s < w - 1 && s != doorX) for (int y = 1; y <= 2; y++) put(s, y, -1, shutter);
        }
        // the door, set back a block in a timber frame
        if (w >= 7) for (int x : new int[] {doorX - 1, doorX + 1}) for (int y = 0; y <= 2; y++) put(x, y, 0, POST);
        houseDoor(doorX, noise(seed, 3, 0) < 50 ? "dark_oak" : "spruce");
        put(doorX, 2, 0, beam('x'));
        if (h.ground() < 2) for (int x = 0; x < w; x++) if (x != doorX && flush[x]) put(x, 0, -1, (h.ground() == 0 ? "cobblestone" : "brick") + "_stairs[facing=south]");
        // ivy creeping up the stone and brick fronts of the older houses
        if (h.ground() < 2 && noise(seed, 11, 0) < 30)
            for (int x = 0; x < w; x++) {
                int up = noise(seed, 12, x) % 5 - 1;
                if (Math.abs(x - doorX) > 1 && up > 0) for (int y = 1; y <= up; y++) put(x, y, -1, "vine[south=true]"); // above the plinth
            }
        // a shop hangs its sign out over the lane, on the far side from the door
        // a shop, and now and then another house of a trade, hangs out a sign saying what is made there, away from the door
        int job = job(h, seed);
        if (job >= 0 && (h.shop() || noise(seed, 10, 1) < 35))
            sign(doorX > w / 2 ? 0 : w - 1, 2, -1, noise(seed, 10, 0) < 50 ? "spruce" : "dark_oak", TRADES[job]);
        if (!jetty) {
            for (int x = Math.max(0, doorX - 1); x <= Math.min(w - 1, doorX + 1); x++) put(x, 2, -1, "dark_oak_slab[type=top]");
            put(doorX, 3, -1, "dark_oak_stairs[facing=south,half=top]");
        }
        // the upper storeys: plaster between a few strong timbers, curved braces over the windows, painted shutters
        // a post on the party wall at x = 0 (the next house's post closes the other side) and one mid way on a broad front
        java.util.function.IntPredicate post = x -> x <= 0 || x >= w || w >= 7 && x == w / 2;
        if (jetty) {
            for (int x = 0; x < w; x++) if (post.test(x)) put(x, 3, -1, "dark_oak_stairs[facing=south,half=top]");
            if (h.shop()) for (int x = 1; x < w - 1; x++) if (Math.abs(x - doorX) > 1 && !post.test(x)) put(x, 3, -1, "spruce_slab[type=top]");
            if (noise(seed, 4, 0) < 40) put(1, 3, -1, "lantern[hanging=true]");
        }
        String brace = BEAM.replace("_log", "") + "_stairs[half=top,facing=";
        String[] flowers = {"potted_poppy", "potted_cornflower", "potted_azure_bluet", "potted_red_tulip", "potted_allium", "potted_fern"};
        for (int storey = 0; storey < h.storeys(); storey++) {
            int floor = 4 + 4 * storey;
            for (int x = 0; x < w; x++)
                for (int z = front; z < d; z++)
                    put(x, floor, z, z == front || z == d - 1 ? beam('x') : x == 0 || x == w - 1 ? beam('z') : "spruce_planks");
            for (int y = floor + 1; y <= floor + 3; y++) {
                int j = y - floor;
                for (int z = front + 1; z < d - 1; z++)
                    for (int x : new int[] {0, w - 1}) put(x, y, z, (z - front) % 3 == 0 ? POST : h.plaster());
                for (int x = 0; x < w; x++) {
                    if (post.test(x)) {
                        for (int z : new int[] {front, d - 1}) put(x, y, z, x == 0 ? BEAM : POST);
                        continue;
                    }
                    int a = x, b = x; // the bay x is in, between two posts
                    while (!post.test(a - 1)) a--;
                    while (!post.test(b + 1)) b++;
                    boolean braced = b - a >= 2, edge = braced && (x == a || x == b);
                    if (edge) {
                        put(x, y, front, j == 3 ? brace + (x == a ? "west" : "east") + "]" : h.plaster());
                        if (j == 3) put(x, y, front + 1, h.plaster()); // behind the brace's open corner
                        put(x, y, d - 1, h.plaster());
                    } else {
                        put(x, y, front, j <= 2 ? glass : h.plaster());
                        put(x, y, d - 1, j <= 2 ? "glass_pane[east=true,west=true]" : h.plaster());
                    }
                    if (shutter != null && j <= 2 && !braced && x == a) // a narrow window's shutters, folded back either side of it
                        for (int s : new int[] {a - 1, b + 1}) if (s >= 0 && s < w) put(s, y, front - 1, shutter);
                }
            }
            for (int x = 1; x < w - 1; x++) { // flower boxes under some windows
                if (post.test(x) || noise(seed + storey, 5, x) >= 30) continue;
                int a = x, b = x;
                while (!post.test(a - 1)) a--;
                while (!post.test(b + 1)) b++;
                if (b - a >= 2 && (x == a || x == b)) continue;
                put(x, floor, front - 1, "spruce_trapdoor[open=false,half=top,facing=south]");
                put(x, floor + 1, front - 1, flowers[noise(seed, 7, x + storey) % flowers.length]);
            }
        }
        int chimneyX = noise(seed, 6, 0) < 50 ? 0 : w - 1, chimneyZ = d - 3, chimneyTop;
        if (h.sideRidge() || w % 2 == 0) {
            int z0 = jetty ? front - 1 : front;
            sideRoof(w, d, front, z0, d - 1, top, h.roof(), h.plaster());
            chimneyTop = top + 1 + Math.min(chimneyZ - z0, d - 1 - chimneyZ) + 3;
            if (w >= 7 && d >= 7) { // a dormer on the slope over the street
                int m = w / 2, fz = z0 + 1;
                String t = trim(h.roof());
                for (int y = top + 1; y <= top + 2; y++) {
                    put(m - 1, y, fz, POST);
                    put(m + 1, y, fz, POST);
                    put(m, y, fz, "glass_pane[east=true,west=true]");
                }
                for (int z = fz; z <= fz + 1; z++) {
                    put(m - 1, top + 3, z, t + "_stairs[facing=east]");
                    put(m + 1, top + 3, z, t + "_stairs[facing=west]");
                    put(m, top + 3, z, solid(t));
                    put(m, top + 4, z, t + "_slab");
                }
            }
        } else {
            int rise = h.steep() && w <= 7 ? 2 : 1;
            gableRoof(w, jetty ? front - 1 : front, d - 1, top, rise, h.roof());
            gables(w, front, d - 1, top, rise, h.plaster());
            chimneyTop = top + 4;
            if (jetty) for (int x : new int[] {0, w - 1}) put(x, top, front - 1, trim(h.roof()) + "_stairs[half=top,facing=south]"); // brackets under the eaves
        }
        for (int y = 0; y < chimneyTop; y++) put(chimneyX, y, chimneyZ, noise(chimneyX + seed, y, 3) < 80 ? "bricks" : "cobblestone");
        put(chimneyX, chimneyTop, chimneyZ, noise(seed, 8, 0) < 20 ? "campfire[lit=true]" : "brick_wall[up=true]");
        put(w / 2, 3, d / 2, "lantern[hanging=true]");
        put(w / 2, 7, d / 2, "lantern[hanging=true]");
        furnish(h, front, doorX, seed);
        BEAM = "dark_oak_log";
        POST = "stripped_dark_oak_log";
        return this;
    }

    // ---- the desert house ----

    /** A desert house's walls: the main block, its weathered patches, the dressed trim, the plinth and the window lintels. */
    private record Clay(String wall, String alt, String trim, String trimSlab, String stairs, String plinth, String plinthStairs, String lintel) {}

    private static Clay clay(String kind) {
        return switch (kind) {
            case "sandstone" -> new Clay(kind, "smooth_sandstone", "cut_sandstone", "cut_sandstone_slab", "sandstone_stairs", "cut_sandstone",
                    "sandstone_stairs", "cut_sandstone");
            case "mechanical:adobe_bricks" -> new Clay(kind, "mechanical:mudstone", "smooth_sandstone", "smooth_sandstone_slab", "smooth_sandstone_stairs",
                    "sandstone", "sandstone_stairs", "stripped_spruce_log[axis=x]");
            case "mud_bricks" -> new Clay(kind, "packed_mud", "smooth_sandstone", "smooth_sandstone_slab", "smooth_sandstone_stairs", "sandstone",
                    "sandstone_stairs", "stripped_spruce_log[axis=x]");
            case "white_terracotta" -> new Clay(kind, "smooth_sandstone", "cut_sandstone", "cut_sandstone_slab", "smooth_sandstone_stairs", "terracotta",
                    "smooth_sandstone_stairs", "stripped_dark_oak_log[axis=x]");
            // sandstone dressed with red sandstone: a whole house of red sandstone stood out as an orange block
            case "smooth_red_sandstone" -> new Clay("smooth_sandstone", "sandstone", "cut_red_sandstone", "cut_red_sandstone_slab", "smooth_red_sandstone_stairs",
                    "red_sandstone", "red_sandstone_stairs", "cut_red_sandstone");
            default -> new Clay("smooth_sandstone", "sandstone", "cut_sandstone", "cut_sandstone_slab", "smooth_sandstone_stairs", "sandstone",
                    "sandstone_stairs", "stripped_dark_oak_log[axis=x]");
        };
    }

    private static final String[] DESERT_SHUTTERS = {"warped", "crimson", "dark_oak", "mangrove", "warped", "acacia"};
    private static final String[] DESERT_DOORS = {"dark_oak", "jungle", "acacia", "warped", "spruce", "dark_oak"};
    private static final String[] CLOTHS = {"red", "orange", "yellow", "blue", "cyan", "light_blue", "magenta", "red"};
    private static final String[] DESERT_POTS = {"potted_cactus", "potted_dead_bush", "potted_orange_tulip", "potted_red_tulip", "potted_azure_bluet",
            "potted_cactus", "potted_oxeye_daisy", "potted_acacia_sapling"};

    /** A window of the desert house in column x, rows y0..y1, set in the front wall: 0 grille, 1 lattice screen, 2 glass and shutters. */
    private void desertWindow(int x, int y0, int y1, int kind, String shutter, Clay c, int w, int doorX) {
        for (int y = y0; y <= y1; y++)
            switch (kind) {
                case 0 -> put(x, y, 0, "iron_bars[east=true,west=true]");
                case 1 -> put(x, y, 0, "jungle_trapdoor[open=true,facing=north,half=bottom]"); // the screen sits at the back of the opening
                default -> {
                    put(x, y, 0, "glass_pane[east=true,west=true]");
                    for (int s : new int[] {x - 1, x + 1}) if (s >= 0 && s < w && s != doorX) put(s, y, -1, shutter);
                }
            }
        put(x, y1 + 1, 0, c.lintel());
    }

    /**
     * A desert house on the same plot as {@link #house}: thick walls of sandstone or mud brick, small deep-set windows behind
     * grilles, lattice screens or painted shutters, a flat roof behind a parapet with the roof beams poking through, and on
     * top a terrace, a loggia ({@code sideRidge}) or a wind tower ({@code steep}). Shops open over a counter under a striped
     * awning; with {@code jetty} (open lane before the whole front) the upper room may jut out as a latticed oriel.
     */
    private Medieval desertHouse(House h, boolean jetty, int seed, int doorX, boolean[] flush) {
        int w = h.w(), d = h.d(), top = 3 + 4 * h.storeys(), deck = top + 1;
        Clay c = clay(h.plaster());
        int win = noise(seed, 13, 0) % 3;
        String shutter = DESERT_SHUTTERS[noise(seed, 14, 0) % DESERT_SHUTTERS.length] + "_trapdoor[open=true,facing=north,half=bottom]";
        String cloth = CLOTHS[noise(seed, 15, 0) % CLOTHS.length];
        boolean vigas = c.lintel().contains("log") || noise(seed, 22, 0) < 40;
        box(0, -1, 0, w - 1, -1, d - 1, "smooth_sandstone");
        // the shell: a plinth, weathered walls, a dressed band at each floor across front and back, quoins on stone houses
        for (int y = 0; y <= deck; y++)
            for (int x = 0; x < w; x++)
                for (int z = 0; z < d; z++) {
                    boolean rim = x == 0 || x == w - 1 || z == 0 || z == d - 1, face = z == 0 || z == d - 1;
                    if (!rim) {
                        if (y == deck) put(x, y, z, c.alt());
                        else if (y % 4 == 0 && y > 0) put(x, y, z, "spruce_planks");
                        continue;
                    }
                    String s;
                    if (y == 0 && h.ground() < 2) s = c.plinth();
                    else if (y % 4 == 0 && y > 0 && face && y < deck) s = c.trim();
                    else if (h.ground() == 0 && face && (x == 0 || x == w - 1) && y % 2 == 1) s = c.trim();
                    else s = noise(x + seed, y, z + origin.getZ()) < (y <= 1 ? 28 : 12) ? c.alt() : c.wall();
                    put(x, y, z, s);
                }
        // the ground floor: a counter under an awning in a shop's openings, else small high windows
        for (int x = 1; x < w - 1; x++) {
            boolean window = h.shop() ? Math.abs(x - doorX) > 1 : Math.abs(x - doorX) > 1 && (x - doorX) % 2 == 0;
            if (!window) continue;
            if (h.shop()) {
                put(x, 0, 0, c.trimSlab() + "[type=top]");
                put(x, 1, 0, "air");
                put(x, 2, 0, "air");
                put(x, 3, 0, c.lintel());
                put(x, 0, 1, noise(seed, 24, x) < 50 ? "mechanical:storage_barrel[facing=up]" : "decorated_pot");
                if (flush[x]) put(x, 3, -1, (x % 2 == 0 ? cloth : "white") + "_wool"); // a striped awning
            } else desertWindow(x, 2, 2, win, shutter, c, w, doorX);
        }
        put(w / 2, 2, d - 1, "glass_pane[east=true,west=true]");
        // the door, deep in the wall under a keystone or a timber lintel, dressed jambs on a broad front
        if (w >= 7) for (int x : new int[] {doorX - 1, doorX + 1}) for (int y = 0; y <= 2; y++) put(x, y, 0, c.trim());
        houseDoor(doorX, DESERT_DOORS[noise(seed, 3, 0) % DESERT_DOORS.length]);
        put(doorX, 2, 0, c.lintel().contains("log") ? c.lintel() : c.trim().contains("red") ? "chiseled_red_sandstone" : "chiseled_sandstone");
        if (h.shop() || noise(seed, 25, 0) < 60) // a cloth over the door
            for (int x = Math.max(0, doorX - 1); x <= Math.min(w - 1, doorX + 1); x++) {
                if (h.shop()) {
                    put(x, 3, -1, (x % 2 == 0 ? cloth : "white") + "_wool");
                    continue;
                }
                put(x, 3, -1, "spruce_slab[type=top]");
                put(x, 4, -1, cloth + "_carpet");
            }
        if (noise(seed, 4, 0) < 40) put(doorX, 2, -1, "lantern[hanging=true]");
        for (int x = 0; x < w; x++) // a bench of the plinth along the lane, or a potted plant
            if (x != doorX && flush[x] && h.ground() < 2 && !h.shop()) put(x, 0, -1, noise(seed, 30, x) < 18 ? DESERT_POTS[noise(seed, 31, x) % DESERT_POTS.length]
                    : c.plinthStairs() + "[facing=south]");
        // the upper storeys: windows over one another, sills with plants; a latticed oriel over the lane
        java.util.function.IntPredicate upper = x -> x > 0 && x < w - 1 && (w == 3 ? x == 1 : Math.floorMod(x - w / 2, 2) == 1);
        boolean oriel = jetty && !h.shop() && w >= 5 && noise(seed, 26, 0) < 50;
        int oa = w / 2 - 1, ob = w / 2 + 1;
        for (int s = 0; s < h.storeys(); s++) {
            int floor = 4 + 4 * s;
            boolean here = oriel && s == 0;
            for (int x = 1; x < w - 1; x++) {
                if (upper.test(x)) {
                    put(x, floor + 1, d - 1, "glass_pane[east=true,west=true]");
                    put(x, floor + 2, d - 1, "glass_pane[east=true,west=true]");
                }
                if (here && x >= oa && x <= ob || !upper.test(x)) continue;
                desertWindow(x, floor + 1, floor + 2, win, shutter, c, w, doorX);
                if (noise(seed + s, 5, x) < 40) {
                    put(x, floor, -1, c.trimSlab() + "[type=top]");
                    put(x, floor + 1, -1, DESERT_POTS[noise(seed, 7, x + s) % DESERT_POTS.length]);
                }
            }
            if (here)
                for (int x = oa; x <= ob; x++) {
                    boolean post = x == oa || x == ob;
                    put(x, floor, -1, "spruce_stairs[facing=south,half=top]");
                    for (int y = floor + 1; y <= floor + 2; y++) {
                        put(x, y, -1, post ? "stripped_spruce_log" : "jungle_trapdoor[open=true,facing=south,half=bottom]");
                        if (!post) put(x, y, 0, "air");
                    }
                    put(x, floor + 3, -1, "spruce_stairs[facing=south]");
                }
        }
        // the roof's edge: beam ends poking out of the wall, or a moulded cornice
        for (int x = 0; x < w; x++) {
            if (!jetty && !flush[x]) continue;
            if (!vigas) put(x, deck, -1, c.stairs() + "[facing=south,half=top]");
            else if (x % 2 == 1 && x < w - 1) put(x, deck, -1, "spruce_slab[type=top]"); // a beam's end, half a block deep
        }
        if (w >= 5 && (!oriel || h.storeys() > 1) && noise(seed, 27, 0) < 30) put(w / 2, top, -1, cloth + "_wall_banner[facing=north]"); // a rug hung out
        // up top: a loggia at the back, or a wind tower, or the open terrace; a parapet round what is open
        boolean loggia = h.sideRidge() && d >= 6;
        int zf = loggia ? d - (d >= 9 ? 4 : 3) : d;
        String kind = h.roof();
        for (int x = 0; x < w; x++)
            for (int z = 0; z < zf; z++) {
                if (x > 0 && x < w - 1 && z > 0 && z < d - 1) continue;
                put(x, deck + 1, z, c.wall());
                if (kind.equals("crenel")) {
                    if ((x + z) % 2 == 0) put(x, deck + 2, z, c.trim());
                } else if (kind.equals("stepped") && z == 0 && Math.abs(x - w / 2) <= 1 && w >= 5) {
                    put(x, deck + 2, z, c.wall());
                    put(x, deck + 3, z, x == w / 2 ? c.trim() : c.trimSlab());
                    if (x == w / 2) put(x, deck + 4, z, c.trimSlab());
                } else put(x, deck + 2, z, c.trimSlab());
            }
        int towerX = -1;
        if (loggia) {
            boolean[] posts = new boolean[w + 2]; // indexed x + 1, so -1 and w count as posts too
            for (int p : new int[] {-1, 0, w - 1, w, w >= 9 ? w / 2 : 0}) posts[p + 1] = true;
            for (int y = deck + 1; y <= deck + 4; y++)
                for (int x = 0; x < w; x++)
                    for (int z = zf; z < d; z++) {
                        boolean rim = x == 0 || x == w - 1 || z == d - 1;
                        if (y == deck + 4) put(x, y, z, z == zf ? c.trim() : c.wall());
                        else if (z == zf) {
                            boolean post = posts[x + 1];
                            int a = x, b = x; // the bay x is in
                            while (!posts[a]) a--;
                            while (!posts[b + 2]) b++;
                            if (post) put(x, y, z, c.trim());
                            else if (y == deck + 3 && b - a >= 2 && (x == a || x == b)) put(x, y, z, c.stairs() + "[half=top,facing=" + (x == a ? "west" : "east") + "]");
                        } else if (rim) put(x, y, z, c.wall());
                    }
            for (int x = 0; x < w; x++) for (int z = zf; z < d; z++) if (x == 0 || x == w - 1 || z == zf || z == d - 1) put(x, deck + 5, z, c.trimSlab());
            for (int x = 1; x < w - 1; x++) for (int z = zf + 1; z < d - 1; z++) put(x, deck + 1, z, cloth + "_carpet");
            put(w / 2, deck + 3, d - 2, "lantern[hanging=true]");
            put(1, deck + 1, d - 2, DESERT_POTS[noise(seed, 32, 0) % DESERT_POTS.length]);
        } else if (h.steep() && w >= 5 && d >= 5 && noise(seed, 23, 0) < 55) {
            // a wind tower over the back corner: hollow, open on all four sides at the top to catch the breeze
            towerX = doorX <= w / 2 ? w - 3 : 0;
            for (int y = deck + 1; y <= deck + 7; y++)
                for (int x = towerX; x <= towerX + 2; x++)
                    for (int z = d - 3; z < d; z++) {
                        boolean middle = x == towerX + 1 && z == d - 2, slot = (x == towerX + 1) != (z == d - 2);
                        if (y == deck + 6) put(x, y, z, c.trim());
                        else if (y == deck + 7) {
                            if (!slot && !middle) put(x, y, z, c.trimSlab());
                        } else if (middle || slot && y >= deck + 4) put(x, y, z, "air");
                        else put(x, y, z, y == deck + 3 ? c.trim() : c.wall());
                    }
        }
        // the terrace: plants along the parapet, a rug, a barrel or two
        boolean rug = noise(seed, 29, 0) < 55;
        for (int x = 1; x < w - 1; x++)
            for (int z = 1; z < zf - 1; z++) {
                if (towerX >= 0 && x >= towerX && x <= towerX + 2 && z >= d - 3) continue;
                int n = noise(seed + x, 28, z);
                if (z == 1 && n < 30) put(x, deck + 1, z, DESERT_POTS[n % DESERT_POTS.length]);
                else if (n > 93) put(x, deck + 1, z, "mechanical:storage_barrel[facing=up]");
                else if (rug && z >= 2 && z <= 3 && Math.abs(x - w / 2) <= 1) put(x, deck + 1, z, cloth + "_carpet");
            }
        // an open roof gets the hut over the stair up to it in a back corner, and over its front a shade of palm slats and cloth on posts
        if (!loggia && towerX < 0 && w >= 6 && d >= 6) {
            int kx = doorX <= w / 2 ? w - 4 : 0, kz = d - 4;
            for (int y = deck + 1; y <= deck + 3; y++)
                for (int x = kx; x <= kx + 3; x++)
                    for (int z = kz; z < d; z++) {
                        boolean rim = x == kx || x == kx + 3 || z == kz || z == d - 1, way = z == kz && (x == kx + 1 || x == kx + 2) && y <= deck + 2;
                        put(x, y, z, !rim || way ? "air" : y == deck + 3 ? c.trim() : c.wall());
                    }
            for (int x = kx; x <= kx + 3; x++) for (int z = kz; z < d; z++) put(x, deck + 4, z, x == kx || x == kx + 3 || z == kz || z == d - 1 ? c.trimSlab() : c.alt());
            put(kx == 0 ? kx + 4 : kx - 1, deck + 1, kz, "lantern");
            if (d >= 8 && noise(seed, 34, 0) < 75) {
                int zp = Math.min(3, kz - 2);
                for (int x : new int[] {1, w - 2}) for (int y = deck + 1; y <= deck + 2; y++) put(x, y, zp, "spruce_fence");
                for (int x = 1; x <= w - 2; x++) for (int z = 1; z <= zp; z++) {
                    put(x, deck + 3, z, "spruce_slab[type=top]");
                    if (x % 2 == 1) put(x, deck + 4, z, (z % 2 == 0 ? cloth : "white") + "_carpet");
                }
            }
        }
        if (!h.shop() && noise(seed, 33, 0) < 50) for (int z = 2; z <= d - 3; z++) put(w / 2, 0, z, cloth + "_carpet"); // a runner on the floor
        int job = job(h, seed);
        if (job >= 0 && (h.shop() || noise(seed, 10, 1) < 35))
            sign(doorX > w / 2 ? 0 : w - 1, 2, -1, noise(seed, 10, 0) < 50 ? "spruce" : "jungle", TRADES[job]);
        put(w / 2, 3, d / 2, "lantern[hanging=true]");
        if (h.storeys() > 0) put(w / 2, 7, d / 2, "lantern[hanging=true]");
        furnish(h, 0, doorX, seed);
        return this;
    }

    /**
     * The work blocks a villager can take a trade from, each as often as it should turn up in a town: the vanilla trades,
     * and the town's own (TownProfessions) by rarity: common ones a little more often than a vanilla trade, uncommon ones
     * half as often, rare ones a quarter. TRADES holds what each house calls its trade on its sign (short enough for a
     * hanging sign).
     */
    private static final String[] JOBS, TRADES;

    static {
        String[] jobs = {"composter", "barrel[facing=up]", "smoker[facing=north]", "blast_furnace[facing=north]",
                "cartography_table", "brewing_stand", "fletching_table", "cauldron", "lectern[facing=north]", "stonecutter[facing=north]",
                "loom[facing=north]", "smithing_table", "grindstone[face=floor,facing=north]"};
        String[] trades = {"Farmer", "Fishmonger", "Butcher", "Armourer", "Mapmaker", "Apothecary", "Fletcher",
                "Tanner", "Scribe", "Mason", "Weaver", "Toolsmith", "Swordsmith"};
        java.util.List<String> j = new java.util.ArrayList<>(), t = new java.util.ArrayList<>();
        for (int i = 0; i < jobs.length; i++)
            for (int n = 0; n < (i == 0 ? 1 : 4); n++) { // the farmer's composter rarer: farms are few
                j.add(jobs[i]);
                t.add(trades[i]);
            }
        Map<String, String> signs = Map.of("baker", "Baker", "innkeeper", "Alehouse", "herbalist", "Herbalist", "beekeeper", "Honey",
                "moneychanger", "Exchange", "goldsmith", "Goldsmith", "minstrel", "Minstrel");
        for (TownProfessions.Job job : TownProfessions.JOBS) {
            int weight = switch (job.rarity()) {
                case COMMON -> 5;
                case UNCOMMON -> 2;
                case RARE -> 1;
            };
            for (int n = 0; n < weight; n++) {
                j.add(job.blockState(net.minecraft.core.Direction.NORTH));
                t.add(signs.getOrDefault(job.id(), "Goods"));
            }
        }
        JOBS = j.toArray(String[]::new);
        TRADES = t.toArray(String[]::new);
    }
    private static final String[] INNS = {"The|Crown", "The Red|Lion", "The|Golden Goose", "The White|Hart", "The|Black Bull",
            "The Rose|& Thistle", "The Old|Bell", "The|Green Man"};
    /** The town's arms: its banners fly them, in the field's colour with the charge laid on once they stand ({@link #dressBanners}). */
    public Heraldry arms = Heraldry.DEFAULT;
    /** Where the town's banners stand. */
    public final java.util.List<BlockPos> banners = new java.util.ArrayList<>();

    /** A banner of the town's arms ({@code suffix}: "_banner[...]" or "_wall_banner[...]"). */
    void flag(int x, int y, int z, String suffix) {
        put(x, y, z, arms.field().getSerializedName() + suffix);
        banners.add(origin.offset(new BlockPos(x, y, z).rotate(rotation)));
    }

    /** Lays the town's charge on every banner standing where {@code here} allows. */
    public void dressBanners(net.minecraft.world.level.LevelAccessor level, java.util.function.Predicate<BlockPos> here) {
        dress(level, arms, banners, here);
    }

    static void dress(net.minecraft.world.level.LevelAccessor level, Heraldry arms, java.util.List<BlockPos> banners, java.util.function.Predicate<BlockPos> here) {
        for (BlockPos p : banners)
            if (here.test(p) && level.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.BannerBlockEntity banner) {
                banner.applyComponentsFromItemStack(arms.banner(level.registryAccess(), null));
                banner.setChanged();
            }
    }

    /** Signs drawn so far and their words (lines split by |), to be written once the blocks stand. */
    public final Map<BlockPos, String> signs = new LinkedHashMap<>();

    /** The work block a house gets, as an index into JOBS, or -1: every shop, most houses wide enough for one. */
    private static int job(House h, int seed) {
        return h.w() >= 4 && (h.shop() || noise(seed, 17, 0) < 70) ? noise(seed, 18, 0) % JOBS.length : -1;
    }

    /** A hanging sign on the wall behind it (+z), its words written later by {@link #writeSigns}. */
    private void sign(int x, int y, int z, String wood, String words) {
        put(x, y, z, wood + "_wall_hanging_sign[facing=east]");
        signs.put(origin.offset(new BlockPos(x, y, z).rotate(rotation)), words);
    }

    /** Writes the words on every sign that stands where {@code here} allows, both faces. */
    public void writeSigns(net.minecraft.world.level.LevelAccessor level, java.util.function.Predicate<BlockPos> here) {
        signs.forEach((p, words) -> {
            if (!here.test(p) || !(level.getBlockEntity(p) instanceof net.minecraft.world.level.block.entity.SignBlockEntity sign)) return;
            String[] lines = words.split("\\|");
            java.util.List<net.minecraft.network.chat.Component> m = new java.util.ArrayList<>(java.util.Collections.nCopies(4, net.minecraft.network.chat.CommonComponents.EMPTY));
            for (int i = 0; i < lines.length && i < 3; i++) m.set(1 + i, net.minecraft.network.chat.Component.literal(lines[i])); // from the second line
            var text = new net.minecraft.world.level.block.entity.SignText(m, m, net.minecraft.world.item.DyeColor.BLACK, false);
            // loaded as if saved, not set: setText sends a block update, and a sign placed by worldgen has no level yet
            var ops = level.registryAccess().createSerializationContext(net.minecraft.nbt.NbtOps.INSTANCE);
            var encoded = net.minecraft.world.level.block.entity.SignText.CODEC.encodeStart(ops, text).getOrThrow();
            var tag = new net.minecraft.nbt.CompoundTag();
            tag.put("front_text", encoded);
            tag.put("back_text", encoded.copy());
            sign.loadCustomOnly(net.minecraft.world.level.storage.TagValueInput.create(net.minecraft.util.ProblemReporter.DISCARDING, level.registryAccess(), tag));
            sign.setChanged();
        });
    }

    private static final String[] BEDS = {"red", "white", "brown", "blue", "green", "gray", "light_gray", "cyan"};
    /** Beds and work blocks placed so far: each bed is a home for one villager. */
    public int beds, jobs;

    private void bed(int x, int y, int z, String colour) { // head against the back wall (+z), foot toward the street
        bed(x, y, z, colour, Direction.SOUTH);
    }

    /** A bed with its head at x,y,z, the sleeper's head toward {@code facing}. */
    private void bed(int x, int y, int z, String colour, Direction facing) {
        put(x, y, z, colour + "_bed[part=head,facing=" + facing.getName() + "]");
        put(x - facing.getStepX(), y, z - facing.getStepZ(), colour + "_bed[part=foot,facing=" + facing.getName() + "]");
        beds++;
        home().beds().add(origin.offset(new BlockPos(x, y, z).rotate(rotation)));
    }

    /**
     * A house's household: the heads of its beds, and its work blocks, the head of the house's first. The town gives each
     * bed its own villager, and each grown-up of the house in turn a work block while there are any (most work, not all).
     */
    public record Home(java.util.List<BlockPos> beds, java.util.List<BlockPos> work) {}

    /** The households drawn so far, by the building they live in. */
    public final Map<BlockPos, Home> homes = new LinkedHashMap<>();

    private Home home() {
        return homes.computeIfAbsent(origin, o -> new Home(new java.util.ArrayList<>(), new java.util.ArrayList<>()));
    }

    /**
     * A house's insides: a work block and a chest below; a stair along a side wall up to the beds on the first floor, or the
     * bed below where the house is too small for a stair (villagers cannot climb ladders). Kept off the front row, where the
     * windows sit, and clear of the door.
     */
    private void furnish(House h, int front, int doorX, int seed) {
        int w = h.w(), d = h.d(), side = doorX == 1 ? w - 2 : 1, other = side == 1 ? w - 2 : 1;
        String colour = BEDS[noise(seed, 16, 0) % BEDS.length];
        if (job(h, seed) >= 0) {
            put(other, 0, d - 2, JOBS[job(h, seed)]);
            home().work().add(origin.offset(new BlockPos(other, 0, d - 2).rotate(rotation)));
            jobs++;
        }
        if (w >= 5 && d >= 6) put(other, 0, d - 3, noise(seed, 19, 0) < 50 ? "chest[facing=" + (other == 1 ? "east" : "west") + "]" : "mechanical:storage_barrel[facing=up]");
        if (w >= 7) { // a table under the lamp, a stool either side
            put(w / 2, 0, d / 2, "spruce_fence");
            put(w / 2, 1, d / 2, "spruce_pressure_plate");
            put(w / 2 - 1, 0, d / 2, "spruce_stairs[facing=west]");
            put(w / 2 + 1, 0, d / 2, "spruce_stairs[facing=east]");
            if (other != doorX) put(other, 0, 2, "crafting_table");
        }
        if (w >= 5 && d - 7 > front) {
            // five steps from the ground floor (top at 0) up to the first floor (top at 5), rising toward the street
            for (int k = 0; k <= 4; k++) {
                put(side, k, d - 2 - k, "spruce_stairs[facing=north]");
                for (int y = k + 1; y <= k + 3; y++) put(side, y, d - 2 - k, "air"); // head room, through the floor above
            }
            int n = 0, most = w <= 5 ? 2 : 3;
            for (int x = 1; x < w - 1 && n < most; x++) // beds along the back wall upstairs, clear of the stair
                if (x != side && (n == 0 || noise(seed, 20, x) >= 35)) {
                    bed(x, 5, d - 2, colour);
                    n++;
                }
            put(other, 5, front + 2, "chest[facing=" + (other == 1 ? "east" : "west") + "]");
            if (h.storeys() > 1) { // the attic floor is for storage
                put(other, 9, d - 2, "mechanical:storage_barrel[facing=up]");
                put(other, 9, d - 3, "mechanical:storage_barrel[facing=up]");
            }
        } else if (d >= 5) bed(side, 0, d - 2, colour);
    }

    private void door(int x, int y, int z, String kind) {
        put(x, y, z, kind + "_door[facing=south,half=lower,hinge=left]");
        put(x, y + 1, z, kind + "_door[facing=south,half=upper,hinge=left]");
    }

    /**
     * A house's door in column x of the front wall, its leaf at the back of the opening so it sits deep. It must be in the
     * wall: a leaf standing free inside swings across the way of whoever comes at it from the side, and pins him there.
     */
    private void houseDoor(int x, String kind) {
        put(x, 0, 0, kind + "_door[facing=north,half=lower,hinge=left]");
        put(x, 1, 0, kind + "_door[facing=north,half=upper,hinge=left]");
    }

    /**
     * Takes down the hood over a door where the way out is a step up: villagers only plan a step, even half of one, with
     * three blocks of room over where they stand, so under the hood they never left the house again. Run once all is drawn.
     */
    void openDoorsteps() {
        var hoods = new java.util.ArrayList<BlockPos>();
        blocks.forEach((p, s) -> {
            if (!(s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock)
                    || s.getValue(net.minecraft.world.level.block.DoorBlock.HALF) != net.minecraft.world.level.block.state.properties.DoubleBlockHalf.LOWER) return;
            var facing = s.getValue(net.minecraft.world.level.block.DoorBlock.FACING);
            for (var out : new net.minecraft.core.Direction[] {facing, facing.getOpposite()}) { // either way: the doorstep, then the lane
                BlockState step = blocks.get(p.relative(out, 2));
                if (step == null || !(step.getBlock() instanceof net.minecraft.world.level.block.SlabBlock
                        || step.getBlock() instanceof net.minecraft.world.level.block.StairBlock)) continue;
                for (int side = -1; side <= 1; side++) hoods.add(p.relative(out).relative(out.getClockWise(), side).above(2));
            }
        });
        for (BlockPos p : hoods) {
            BlockState s = blocks.get(p);
            if (s != null && s.getBlock() instanceof net.minecraft.world.level.block.SlabBlock) blocks.remove(p);
        }
    }

    /** A chimney against a wall, from the ground past the roof, smoking. */
    private void chimney(int x, int z, int height) {
        for (int y = 0; y < height; y++) stone(x, y, z);
        put(x, height, z, "campfire[lit=true]");
    }

    // ---- the open ground of a town ----

    /** One paving block at local 0,-1,0: {@code square} is the dressed stone of the market. */
    /** One block, for the town's earthworks. */
    public Medieval block(int x, int y, int z, String spec) {
        put(x, y, z, spec);
        return this;
    }

    /** One block of weathered masonry (foundations, retaining walls). */
    public Medieval masonry(int x, int y, int z) {
        stone(x, y, z);
        return this;
    }

    /** {@link #paving} with a slab on top: the half step of a sloping lane. */
    public Medieval halfPaving(boolean square) {
        paving(square);
        int n = noise(origin.getX(), 9, origin.getZ());
        if (style == Style.DESERT) put(0, 0, 0, square ? "smooth_sandstone_slab" : n < 55 ? "mechanical:packed_sand_slab" : n < 80 ? "sandstone_slab" : "smooth_sandstone_slab");
        else if (style == Style.SAVANNA) put(0, 0, 0, square ? "mud_brick_slab" : n < 50 ? "mechanical:coarse_dirt_slab" : n < 80 ? "cobblestone_slab" : "mud_brick_slab");
        else put(0, 0, 0, square ? "stone_brick_slab" : n < 50 ? "cobblestone_slab" : n < 80 ? "andesite_slab" : "mossy_cobblestone_slab");
        return this;
    }

    public Medieval paving(boolean square) {
        return paving(square, false);
    }

    /** With {@code edge} (its side shows over a lower step) the worn earth and gravel patches give way to cobbles. */
    public Medieval paving(boolean square, boolean edge) {
        int n = noise(origin.getX(), 7, origin.getZ());
        if (style == Style.DESERT) {
            int x = origin.getX(), z = origin.getZ();
            if (square) // dressed stone laid in a lattice of red bands
                put(0, -1, 0, Math.floorMod(x + z, 7) == 0 || Math.floorMod(x - z, 7) == 0 ? "cut_red_sandstone" : n < 60 ? "smooth_sandstone" : n < 85 ? "cut_sandstone" : "sandstone");
            else put(0, -1, 0, edge ? n < 60 ? "sandstone" : "smooth_sandstone"
                    : n < 50 ? "mechanical:packed_sand" : n < 66 ? "smooth_sandstone" : n < 80 ? "sandstone" : n < 94 ? "sand" : "coarse_dirt");
        } else if (style == Style.SAVANNA) {
            if (square) put(0, -1, 0, n < 45 ? "mud_bricks" : n < 65 ? "packed_mud" : n < 82 ? "mechanical:adobe_bricks" : n < 92 ? "cobblestone" : "terracotta");
            else put(0, -1, 0, edge ? n < 60 ? "cobblestone" : "mud_bricks"
                    : n < 40 ? "coarse_dirt" : n < 60 ? "packed_mud" : n < 77 ? "cobblestone" : n < 88 ? "gravel" : n < 97 ? "rooted_dirt" : "granite");
        } else if (square) put(0, -1, 0, n < 45 ? "stone_bricks" : n < 65 ? "andesite" : n < 80 ? "cobblestone" : n < 90 ? "cracked_stone_bricks" : "polished_andesite");
        else if (edge && (n >= 89 || n >= 42 && n < 60)) put(0, -1, 0, "cobblestone");
        else put(0, -1, 0, n < 42 ? "cobblestone" : n < 60 ? "gravel" : n < 75 ? "andesite" : n < 83 ? "mossy_cobblestone" : n < 89 ? "stone" : n < 96 ? "coarse_dirt" : "packed_mud");
        return this;
    }

    /** Clutter in a back yard, one cell. */
    public Medieval yardThing(int kind) {
        switch (kind) {
            case 0 -> put(0, 0, 0, "mechanical:storage_barrel[facing=up]");
            case 1 -> { put(0, 0, 0, "mechanical:storage_barrel[facing=up]"); put(0, 1, 0, "mechanical:storage_barrel[facing=north]"); }
            case 2 -> put(0, 0, 0, "hay_block");
            case 3 -> { put(0, 0, 0, "hay_block"); put(0, 1, 0, "hay_block"); } // never a composter: any villager takes it as a Farmer job site
            case 4 -> put(0, 0, 0, style == Style.DESERT ? "decorated_pot" : "oak_log[axis=x]");
            default -> put(0, 0, 0, "water_cauldron[level=3]");
        }
        return this;
    }

    /** The town well, 3 x 3 round local 0,0, under a little roof. */
    public Medieval well() {
        for (int x = -1; x <= 1; x++) for (int z = -1; z <= 1; z++) if (x != 0 || z != 0) stone(x, 0, z);
        put(0, -1, 0, "water");
        for (int x : new int[] {-1, 1}) for (int z : new int[] {-1, 1}) for (int y = 1; y <= 2; y++) put(x, y, z, "dark_oak_fence");
        for (int x = -1; x <= 1; x++) { // a small gable over the shaft, the winch beam under its ridge
            for (int z : new int[] {-1, 1}) put(x, 3, z, "dark_oak_stairs[facing=" + (z < 0 ? "south" : "north") + "]");
            put(x, 3, 0, "dark_oak_planks");
            put(x, 4, 0, "dark_oak_slab");
        }
        put(0, 2, 0, "iron_chain");
        return this;
    }

    /**
     * A desert village's well: a broad cistern sunk in a kerb of stone, under a shade of palm slats and striped cloth on four
     * posts, the bucket on its chain, water jars and a trough round it. 7 x 7 about its middle.
     */
    public Medieval cistern() {
        for (int x = -2; x <= 2; x++)
            for (int z = -2; z <= 2; z++) {
                boolean rim = Math.max(Math.abs(x), Math.abs(z)) == 2, corner = Math.abs(x) == 2 && Math.abs(z) == 2;
                put(x, -1, z, rim ? "smooth_sandstone" : "water");
                if (!rim) {
                    put(x, -2, z, "water");
                    put(x, -3, z, "sandstone");
                }
                put(x, 0, z, corner ? "chiseled_sandstone" : rim ? "cut_sandstone" : "air");
                if (rim && !corner) put(x, 1, z, "cut_sandstone_slab");
                if (corner) for (int y = 1; y <= 2; y++) put(x, y, z, "spruce_fence");
                put(x, 3, z, "spruce_slab[type=top]"); // slats, a striped cloth laid over them
                if (Math.abs(x) == 1) put(x, 4, z, (z & 1) == 0 ? "orange_carpet" : "white_carpet");
            }
        put(0, 2, 0, "iron_chain");
        put(0, 1, 0, "iron_chain");
        for (int[] p : new int[][] {{3, -1}, {3, 1}, {-3, -2}}) put(p[0], 0, p[1], "decorated_pot");
        put(-3, 0, 1, "water_cauldron[level=3]");
        put(-3, 0, 0, "mud_brick_slab");
        return this;
    }

    /** A market stall, 4 x 3, with a striped cloth roof of {@code colour} and white. */
    public Medieval stall(String colour, int goods) {
        for (int x : new int[] {0, 3}) for (int z : new int[] {0, 2}) for (int y = 0; y <= 2; y++) put(x, y, z, "spruce_fence");
        for (int x = 0; x <= 3; x++) {
            String stripe = x % 2 == 0 ? colour : "white";
            for (int z = 0; z <= 2; z++) put(x, 3, z, stripe + "_wool");
        }
        put(1, 0, 0, "mechanical:storage_barrel[facing=up]");
        put(2, 0, 0, "spruce_slab[type=top]");
        put(1, 0, 2, goods % 2 == 0 ? "hay_block" : "pumpkin");
        put(2, 0, 2, goods % 2 == 0 ? "melon" : "mechanical:storage_barrel[facing=north]");
        return this;
    }

    /** The smithy: a stone back room and an open, lean-to forge in front of it. 9 x 9. */
    public Medieval smithy() {
        int w = 9, d = 9;
        for (int x = 0; x < w; x++) for (int z = 0; z < d; z++) put(x, -1, z, noise(x, 0, z) < 55 ? "cobblestone" : "andesite");
        for (int y = 0; y <= 3; y++) {
            for (int x = 0; x < w; x++) for (int z : new int[] {4, d - 1}) stone(x, y, z);
            for (int z = 5; z < d - 1; z++) for (int x : new int[] {0, w - 1}) stone(x, y, z);
        }
        door(6, 0, 4, "dark_oak");
        put(2, 1, 4, "glass_pane[east=true,west=true]");
        sideWindow(0, 1, 6);
        sideWindow(w - 1, 1, 6);
        if (style == Style.DESERT) // a flat roof behind a crenellated parapet
            for (int x = 0; x < w; x++)
                for (int z = 4; z < d; z++) {
                    boolean rim = x == 0 || x == w - 1 || z == 4 || z == d - 1;
                    if (!rim) put(x, 4, z, "smooth_sandstone");
                    else {
                        stone(x, 4, z);
                        put(x, 5, z, (x + z) % 2 == 0 ? "cut_sandstone" : "cut_sandstone_slab");
                    }
                }
        else {
            for (int x = 0; x < w; x++) { put(x, 4, 4, beam('x')); put(x, 4, d - 1, beam('x')); }
            gableRoof(w, 3, d - 1, 3, 1, "deepslate_tile");
            gables(w, 4, d - 1, 3, 1, PLASTER);
        }
        // the forge: posts, a beam and a roof falling toward the street
        for (int x : new int[] {0, w - 1}) {
            stone(x, 0, 0);
            for (int y = 1; y <= 2; y++) put(x, y, 0, POST);
            for (int z = 1; z < 4; z++) stone(x, 0, z);
        }
        for (int x = 0; x < w; x++) put(x, 3, 0, beam('x'));
        for (int x = 0; x < w; x++) {
            for (int z = -1; z <= 0; z++) put(x, 4, z, "spruce_slab");
            for (int z = 1; z <= 2; z++) put(x, 4, z, "spruce_slab[type=top]");
        }
        put(2, 0, 2, "anvil[facing=east]");
        put(1, 0, 3, "blast_furnace[facing=north]");
        put(2, 0, 3, "furnace[facing=north]");
        put(3, 0, 3, "smithing_table");
        put(w - 2, 0, 1, "grindstone[face=floor,facing=north]");
        put(w - 2, 0, 3, "water_cauldron[level=3]");
        put(4, 0, 3, "mechanical:storage_barrel[facing=up]");
        put(4, 2, 0, "lantern[hanging=true]");
        chimney(1, d - 2, 10);
        bed(3, 0, d - 2, "brown"); // the smith sleeps in the back room
        sign(0, 2, -1, "dark_oak", "Smithy");
        return this;
    }

    /**
     * The town's storehouse, 9 x 9, double doors at x = 4 and 5 in the front wall: chests and barrels either side just inside
     * (all within 3 blocks of local 4,0,1, where the workers stand), sacks and hay further back, a loft door in the front with a
     * hoist beam and its chain over the lane. A stone and timber warehouse under a gable; in the desert all sandstone under a
     * flat roof; on the savanna a mud and acacia granary under thatch.
     */
    public Medieval storehouse() {
        int w = 9, d = 9;
        boolean desert = style == Style.DESERT;
        int wallTop = desert ? 8 : 3;
        box(0, -1, 0, w - 1, -1, d - 1, desert ? "smooth_sandstone" : "spruce_planks");
        for (int y = 0; y <= (desert ? 8 : 7); y++)
            for (int x = 0; x < w; x++)
                for (int z = 0; z < d; z++) {
                    if (x > 0 && x < w - 1 && z > 0 && z < d - 1) continue;
                    if (y <= wallTop) stone(x, y, z);
                    else if (y == 4) put(x, y, z, beam(z == 0 || z == d - 1 ? 'x' : 'z'));
                    else put(x, y, z, x % 4 == 0 && (z == 0 || z == d - 1) || z % 4 == 0 && (x == 0 || x == w - 1) ? POST : PLASTER);
                }
        for (int x = 1; x < w - 1; x++) for (int z = 1; z < d - 1; z++) put(x, 4, z, "spruce_planks"); // the loft floor
        for (int x : new int[] {1, 7}) put(x, 2, 0, "glass_pane[east=true,west=true]");
        for (int z : new int[] {3, 6}) for (int x : new int[] {0, w - 1}) sideWindow(x, desert ? 6 : 2, z);
        // double doors under a lintel
        put(4, 0, 0, "spruce_door[facing=south,half=lower,hinge=left]");
        put(4, 1, 0, "spruce_door[facing=south,half=upper,hinge=left]");
        put(5, 0, 0, "spruce_door[facing=south,half=lower,hinge=right]");
        put(5, 1, 0, "spruce_door[facing=south,half=upper,hinge=right]");
        for (int x = 3; x <= 6; x++) put(x, 2, 0, desert ? "cut_sandstone" : beam('x'));
        for (int y = 0; y <= 2; y++) for (int x : new int[] {3, 6}) put(x, y, 0, desert ? "cut_sandstone" : POST);
        // the stores, either side of the doors
        for (int x : new int[] {1, 7}) {
            String f = x == 1 ? "east" : "west";
            put(x, 0, 1, "chest[facing=" + f + "]");
            put(x, 0, 2, "chest[facing=" + f + "]");
            put(x, 0, 3, "mechanical:storage_barrel[facing=up]");
            put(x, 1, 3, "mechanical:storage_barrel[facing=up]");
            put(x, 0, 6, "hay_block");
            put(x, 0, 7, "mechanical:storage_barrel[facing=north]");
        }
        for (int x = 2; x <= 6; x++) if (x != 4) put(x, 0, 7, x % 2 == 0 ? "hay_block" : "mechanical:storage_barrel[facing=up]");
        put(4, 3, 4, "lantern[hanging=true]");
        // the loft door and the hoist over it
        int loft = desert ? 6 : 5;
        put(4, loft, 0, "spruce_trapdoor[open=true,facing=north,half=bottom]");
        put(4, loft + 1, 0, "spruce_trapdoor[open=true,facing=north,half=bottom]");
        int hoist = desert ? 8 : 10;
        for (int z = -2; z <= 0; z++) put(4, hoist, z, desert ? "stripped_spruce_log[axis=z]" : beam('z'));
        for (int y = hoist - 1; y >= hoist - 3; y--) put(4, y, -2, "iron_chain");
        sign(0, 2, -1, desert ? "jungle" : "spruce", "Storehouse");
        if (desert) {
            for (int x = 0; x < w; x++)
                for (int z = 0; z < d; z++) {
                    boolean rim = x == 0 || x == w - 1 || z == 0 || z == d - 1;
                    put(x, 9, z, rim ? "cut_sandstone" : "smooth_sandstone");
                    if (rim) put(x, 10, z, (x + z) % 2 == 0 ? "cut_sandstone" : "cut_sandstone_slab");
                }
            for (int x = 1; x < w - 1; x += 2) if (x != 4) put(x, 8, -1, "stripped_spruce_log[axis=z]");
        } else {
            String roof = style == Style.SAVANNA ? THATCH : "spruce";
            gableRoof(w, 0, d - 1, 7, 1, roof);
            gables(w, 0, d - 1, 7, 1, PLASTER);
            put(4, 8, 0, "spruce_trapdoor[open=true,facing=north,half=bottom]"); // a hatch high in the gable
        }
        return this;
    }

    /** The inn: a broad timbered house on the square, leaning out over benches, its signs and a lantern over the door. */
    public Medieval inn() {
        boolean[] flush = new boolean[9];
        java.util.Arrays.fill(flush, true);
        house(new House(9, 9, 2, 2, false, false, true, "spruce", "calcite"), true, 4242, 4, flush);
        String name = INNS[noise(origin.getX(), 21, origin.getZ()) % INNS.length];
        sign(1, 2, -1, "spruce", name);
        sign(7, 2, -1, "spruce", name);
        put(4, 2, -1, "lantern[hanging=true]");
        for (int x : new int[] {1, 6}) { // a table with a bench either side
            put(x, 0, -3, "spruce_stairs[facing=south]");
            put(x + 1, 0, -3, "spruce_fence");
            put(x + 1, 1, -3, "spruce_pressure_plate");
            put(x + 2, 0, -3, "spruce_stairs[facing=north]");
        }
        put(8, 0, -1, "mechanical:storage_barrel[facing=up]");
        put(8, 1, -1, "mechanical:storage_barrel[facing=north]");
        put(0, 0, -1, "mechanical:storage_barrel[facing=up]");
        return this;
    }

    /** The mayor's house: stone below, a slate roof with a dormer, banners either side of the door, lamps before it. */
    public Medieval mayorHouse(int w, int d) {
        boolean[] flush = new boolean[w];
        java.util.Arrays.fill(flush, true);
        house(new House(w, d, 2, 0, false, false, true, "deepslate_tile", "calcite"), false, 777, w / 2, flush);
        for (int x : new int[] {w / 2 - 2, w / 2 + 2}) flag(x, 3, -1, "_wall_banner[facing=north]");
        sign(1, 2, -1, "dark_oak", "Town|Hall");
        for (int x : new int[] {0, w - 1}) {
            put(x, 0, -2, "cobblestone_wall[up=true]");
            put(x, 1, -2, "dark_oak_fence");
            put(x, 2, -2, "lantern");
        }
        return this;
    }

    /**
     * The parish church, 13 x 19: a stone tower at the front with a belfry, battlements and a tall slate spire over the town's
     * roofs, and behind it the nave with buttresses, tall stained glass windows, pews and an altar.
     */
    public Medieval church() {
        for (int x = 0; x <= 12; x++) for (int z = 0; z <= 18; z++) put(x, -1, z, noise(x, 1, z) < 70 ? "stone_bricks" : "polished_andesite");
        // nave
        for (int y = 0; y <= 7; y++)
            for (int x = 1; x <= 11; x++)
                for (int z = 4; z <= 18; z++) if (x == 1 || x == 11 || z == 4 || z == 18) stone(x, y, z);
        String[] glass = style == Style.DESERT ? new String[] {"orange", "light_blue", "yellow", "light_blue", "white"} : new String[] {"purple", "blue", "red", "blue", "yellow"};
        for (int z = 5; z <= 18; z++) {
            put(0, 0, z, "stone_brick_stairs[facing=east]");
            put(12, 0, z, "stone_brick_stairs[facing=west]");
            put(0, 7, z, "stone_brick_stairs[facing=east,half=top]");
            put(12, 7, z, "stone_brick_stairs[facing=west,half=top]");
        }
        for (int z : new int[] {6, 10, 14})
            for (int y = 1; y <= 5; y++)
                for (int x : new int[] {1, 11}) put(x, y, z, glass[(z / 4 + y) % glass.length] + "_stained_glass_pane[north=true,south=true]");
        for (int z : new int[] {8, 12, 16, 18}) // buttresses between the windows
            for (int x : new int[] {0, 12}) {
                for (int y = 0; y <= 4; y++) stone(x, y, z);
                put(x, 5, z, "stone_brick_stairs[facing=" + (x == 0 ? "east" : "west") + "]");
            }
        for (int x = 5; x <= 7; x++) for (int y = 1; y <= 5; y++) put(x, y, 18, (x == 6 ? "red" : "blue") + "_stained_glass_pane[east=true,west=true]");
        for (int x : new int[] {2, 10}) for (int y = 2; y <= 4; y++) put(x, y, 4, "glass_pane[east=true,west=true]");
        // the roof, with stone gable ends and a round window high in the east end
        BlockPos o = origin;
        Rotation turn = rotation;
        if (style == Style.DESERT) {
            // a flat roof behind a crenellated parapet, and over the middle of the nave a dome on a windowed drum
            for (int x = 1; x <= 11; x++)
                for (int z = 4; z <= 18; z++) {
                    boolean rim = x == 1 || x == 11 || z == 4 || z == 18;
                    double r = Math.hypot(x - 6, z - 11);
                    if (rim) {
                        stone(x, 8, z);
                        put(x, 9, z, (x + z) % 2 == 0 ? "cut_sandstone" : "cut_sandstone_slab");
                    } else put(x, 8, z, r < 4.2 ? "air" : "smooth_sandstone");
                }
            at(o.offset(new BlockPos(6, 0, 11).rotate(turn)), turn);
            for (int y = 8; y <= 10; y++) {
                int level = y;
                ring(4.5, 1.2, (x, z) -> put(x, level, z, level == 9 && (x == 0 || z == 0) ? "orange_stained_glass_pane[" + (x == 0 ? "east=true,west=true" : "north=true,south=true") + "]"
                        : level == 10 ? "cut_sandstone" : "smooth_sandstone"));
            }
            ring(5.5, 1.0, (x, z) -> put(x, 10, z, "smooth_sandstone_stairs[half=top,facing=" + inward(x, z) + "]"));
            dome(4.5, 11, "smooth_sandstone_stairs", "smooth_sandstone");
            for (int y = 10; y <= 14; y++) put(0, y, 0, "iron_chain");
            put(0, 9, 0, "lantern[hanging=true]");
            at(o, turn);
        } else {
            at(o.offset(new BlockPos(1, 0, 0).rotate(turn)), turn).gableRoof(11, 4, 18, 7, 1, "deepslate_tile");
            at(o, turn);
            for (int x = 2; x <= 10; x++) {
                int i = Math.min(x - 1, 11 - x);
                for (int y = 8; y <= 7 + i; y++) for (int z : new int[] {4, 18}) stone(x, y, z);
            }
            for (int y = 9; y <= 10; y++) for (int x = 5; x <= 7; x++) put(x, y, 18, "white_stained_glass_pane[east=true,west=true]");
        }
        // inside: pews facing the altar, a lectern, the altar with candles, lamps hung from the roof
        for (int z = 7; z <= 13; z += 2)
            for (int x : new int[] {3, 4, 8, 9}) put(x, 0, z, "spruce_stairs[facing=north]");
        put(6, 0, 14, "lectern[facing=north]");
        for (int x = 4; x <= 8; x++) put(x, 0, 16, "stone_brick_slab");
        for (int x = 4; x <= 8; x++) put(x, 0, 17, "stone_bricks");
        put(6, 1, 17, "chiseled_stone_bricks");
        put(5, 1, 17, "candle[candles=3,lit=true]");
        put(7, 1, 17, "candle[candles=3,lit=true]");
        put(6, 2, 17, "candle[candles=1,lit=true]");
        put(4, 1, 17, "brewing_stand"); // the priest's work
        if (style != Style.DESERT)
            for (int z : new int[] {8, 13}) {
                for (int y = 9; y <= 12; y++) put(6, y, z, "iron_chain");
                put(6, 8, z, "lantern[hanging=true]");
            }
        // the tower
        for (int y = 0; y <= 21; y++)
            for (int x = 4; x <= 8; x++)
                for (int z = 0; z <= 4; z++) if (x == 4 || x == 8 || z == 0 || z == 4) stone(x, y, z);
        for (int y = 0; y <= 3; y++) for (int x = 5; x <= 7; x++) put(x, y, 4, "air"); // into the nave
        put(6, 4, 4, "air");
        door(6, 0, 0, "dark_oak");
        put(6, 2, 0, "chiseled_stone_bricks");
        put(5, 2, 0, "stone_brick_stairs[facing=east,half=top]");
        put(7, 2, 0, "stone_brick_stairs[facing=west,half=top]");
        for (int y : new int[] {6, 7, 10, 11}) put(6, y, 0, "air"); // slits
        for (int x = 5; x <= 7; x++) for (int z = 1; z <= 3; z++) put(x, 14, z, "spruce_planks");
        for (int y = 15; y <= 17; y++) // belfry openings on all four sides
            for (int[] s : new int[][] {{6, 0}, {6, 4}, {4, 2}, {8, 2}}) put(s[0], y, s[1], "air");
        put(6, 17, 2, "dark_oak_planks");
        put(6, 16, 2, "bell[attachment=ceiling,facing=north]");
        for (int x = 3; x <= 9; x++)
            for (int z = -1; z <= 5; z++) {
                boolean rim = x == 3 || x == 9 || z == -1 || z == 5;
                if (!rim) continue;
                String f = x == 3 ? "east" : x == 9 ? "west" : z == -1 ? "south" : "north";
                put(x, 21, z, "stone_brick_stairs[half=top,facing=" + f + "]");
                put(x, 22, z, "stone_bricks");
                if ((x + z) % 2 == 0) put(x, 23, z, "stone_brick_slab");
            }
        for (int[] c : new int[][] {{3, -1}, {9, -1}, {3, 5}, {9, 5}}) { // pinnacles
            put(c[0], 23, c[1], "stone_bricks");
            put(c[0], 24, c[1], "stone_brick_wall[up=true]");
        }
        for (int x = 4; x <= 8; x++) for (int z = 0; z <= 4; z++) put(x, 22, z, "stone_bricks");
        // the spire, slate, eight sided, tapering to a vane
        at(o.offset(new BlockPos(6, 0, 2).rotate(turn)), turn);
        if (style == Style.DESERT) { // the belfry crowned with a little dome
            dome(2.6, 23, "smooth_sandstone_stairs", "smooth_sandstone");
            put(0, 26, 0, "chiseled_sandstone");
            put(0, 27, 0, "lightning_rod");
            return at(o, turn);
        }
        int y = 23;
        for (double rr = 3.0; rr > 0.5; rr -= style == Style.SAVANNA ? 0.3 : 0.15, y++) {
            int level = y;
            double radius = rr;
            ring(radius, 1.2, (x, z) -> put(x, level, z, "deepslate_tile_stairs[facing=" + inward(x, z) + "]"));
            ring(radius - 1.0, 1.0, (x, z) -> put(x, level, z, "deepslate_tiles"));
        }
        put(0, y, 0, "deepslate_tiles");
        put(0, y + 1, 0, "dark_oak_fence");
        put(0, y + 2, 0, "lightning_rod");
        return at(o, turn);
    }

    // ---- fortifications ----

    /**
     * A stretch of town wall along x = 0..length-1, outside toward -z: three thick, seven high with a battered foot,
     * buttresses and arrow slits, a walk on top behind a parapet that juts out on corbels.
     */
    public Medieval wall(int length) {
        for (int x = 0; x < length; x++) {
            for (int y = -1; y <= 6; y++) for (int z = -1; z <= 1; z++) stone(x, y, z);
            boolean buttress = x % 8 == 3 || x % 8 == 4;
            if (buttress) {
                for (int y = 0; y <= 3; y++) stone(x, y, -2);
                put(x, 4, -2, "stone_brick_stairs[facing=south]");
                put(x, 0, -3, "cobblestone_stairs[facing=south]");
            } else put(x, 0, -2, "cobblestone_stairs[facing=south]");
            if (x % 8 == 7) for (int y = 2; y <= 4; y++) put(x, y, -1, "air"); // arrow slit, a deep dark niche
            put(x, 5, -2, "stone_brick_stairs[facing=south,half=top]");
            put(x, 6, -2, "stone_bricks");
            stone(x, 7, -2);
            if (style == Style.SAVANNA) { // a palisade of acacia stakes, every other one taller with a sharpened tip
                put(x, 8, -2, "acacia_log");
                if (x % 2 == 0) {
                    put(x, 9, -2, "acacia_log");
                    put(x, 10, -2, "acacia_fence"); // alone at its height, so it stays a bare point
                }
            } else if (x % 3 != 2) {
                stone(x, 8, -2);
                put(x, 9, -2, "stone_brick_slab");
            }
            put(x, 7, 1, "stone_brick_wall[east=low,west=low,up=" + (x % 4 == 0) + "]");
            if (x % 8 == 0) {
                put(x, 8, 1, "dark_oak_fence");
                put(x, 9, 1, "lantern");
            }
        }
        return this;
    }

    /** The cells of a disc of radius r round x=0,z=0 whose distance is over r - thick. */
    private interface Cell {
        void accept(int x, int z);
    }

    private static void ring(double r, double thick, Cell cell) {
        int n = (int) Math.ceil(r);
        for (int x = -n; x <= n; x++)
            for (int z = -n; z <= n; z++) {
                double dist = Math.sqrt(x * x + z * z);
                if (dist <= r && dist > r - thick) cell.accept(x, z);
            }
    }

    /** The facing of a stair on a round roof or corbel at x,z: toward the middle. */
    private static String inward(int x, int z) {
        return Math.abs(x) >= Math.abs(z) ? x > 0 ? "west" : "east" : z > 0 ? "north" : "south";
    }

    /**
     * A dome of radius r standing on local 0,y0,0: a shell one thick, solid where its sides stand steep, stepped with stairs
     * where it flattens, closed over the top.
     */
    private void dome(double r, int y0, String stairs, String solid) {
        int n = (int) Math.ceil(r);
        for (int dy = 0; dy <= n; dy++) {
            double rr = Math.sqrt(Math.max(0, r * r - dy * dy)), next = Math.sqrt(Math.max(0, r * r - (dy + 1) * (dy + 1)));
            int level = y0 + dy;
            if (rr < 0.7) {
                put(0, level, 0, solid);
                continue;
            }
            boolean flat = rr - next > 0.6;
            ring(rr, 1.2, (x, z) -> put(x, level, z, flat ? stairs + "[facing=" + inward(x, z) + "]" : solid));
            ring(rr - 1.0, dy >= n - 1 ? rr : 1.0, (x, z) -> put(x, level, z, solid));
        }
    }

    /**
     * A round tower round local 0,0: a shaft of radius r up to {@code height}, an overhanging fighting floor three high,
     * and a tall pointed slate roof with a banner on its tip.
     */
    public Medieval tower(double r, int height, String banner) {
        ring(r, r + 1, (x, z) -> put(x, -1, z, "cobblestone"));
        for (int y = 0; y < height; y++) {
            int level = y;
            ring(r, 1.35, (x, z) -> stone(x, level, z));
        }
        ring(r + 0.8, 1.1, (x, z) -> put(x, 0, z, "cobblestone_stairs[facing=" + inward(x, z) + "]"));
        int shaft = (int) r;
        for (int[] side : new int[][] {{0, -1}, {1, 0}, {0, 1}, {-1, 0}}) // slits, two storeys
            for (int y : new int[] {3, 4, height - 5, height - 4}) put(side[0] * shaft, y, side[1] * shaft, "air");
        ring(r + 1, 1.2, (x, z) -> put(x, height - 1, z, "stone_brick_stairs[half=top,facing=" + inward(x, z) + "]"));
        ring(r + 1, r + 2, (x, z) -> put(x, height, z, "spruce_planks"));
        ring(r + 1, 1.3, (x, z) -> put(x, height, z, "stone_bricks"));
        for (int y = height + 1; y <= height + 3; y++) {
            int level = y;
            ring(r + 1, 1.3, (x, z) -> stone(x, level, z));
        }
        int up = (int) (r + 1);
        for (int[] side : new int[][] {{0, -1}, {1, 0}, {0, 1}, {-1, 0}})
            for (int y = height + 1; y <= height + 2; y++) {
                put(side[0] * up, y, side[1] * up, "air");
                // two more openings either side of the middle one
                for (int s : new int[] {-2, 2}) put(side[0] * (up - 0) + side[1] * s, y, side[1] * (up - 0) + side[0] * s, "air");
            }
        put(0, height + 3, 0, "lantern[hanging=true]");
        if (style == Style.DESERT) { // a flat roof over the gallery, crenels round it and a little domed lookout
            ring(r + 1, r + 2, (x, z) -> put(x, height + 4, z, "smooth_sandstone"));
            ring(r + 1.9, 0.9, (x, z) -> put(x, height + 4, z, "smooth_sandstone_stairs[half=top,facing=" + inward(x, z) + "]"));
            ring(r + 1.9, 0.9, (x, z) -> put(x, height + 5, z, (x + z) % 2 == 0 ? "cut_sandstone" : "cut_sandstone_slab"));
            dome(1.9, height + 5, "smooth_sandstone_stairs", "smooth_sandstone");
            put(0, height + 7, 0, "chiseled_sandstone");
            put(0, height + 8, 0, "spruce_fence");
            flag(0, height + 9, 0, "_banner[rotation=4]");
            return this;
        }
        int y = height + 4;
        put(0, y - 1, 0, "dark_oak_planks");
        for (double rr = r + 1.9; rr > 0.4; rr -= 0.55, y++) {
            int level = y;
            double radius = rr;
            ring(radius, 1.25, (x, z) -> put(x, level, z, "deepslate_tile_stairs[facing=" + inward(x, z) + "]"));
            ring(radius - 1.0, 1.0, (x, z) -> put(x, level, z, "deepslate_tiles"));
        }
        put(0, y, 0, "deepslate_tiles");
        put(0, y + 1, 0, "dark_oak_fence");
        put(0, y + 2, 0, "dark_oak_fence");
        flag(0, y + 3, 0, "_banner[rotation=4]");
        return this;
    }

    /** The gatehouse round local 0,0 in a wall along x: two towers, an arched way five wide, a raised portcullis. */
    public Medieval gatehouse(String banner) {
        for (int x = -4; x <= 4; x++)
            for (int z = -2; z <= 2; z++) {
                for (int y = -1; y <= 10; y++) {
                    boolean open = y >= 0 && (Math.abs(x) <= 2 && y <= 4 || Math.abs(x) <= 1 && y == 5);
                    if (open) put(x, y, z, "air");
                    else if (y <= 7 || Math.abs(z) == 2 || Math.abs(x) == 4) stone(x, y, z);
                }
            }
        for (int z = -2; z <= 2; z++) { // the vault's shoulders
            put(-2, 4, z, "stone_brick_stairs[facing=west,half=top]");
            put(2, 4, z, "stone_brick_stairs[facing=east,half=top]");
        }
        for (int x = -2; x <= 2; x++) // portcullis, hauled half way up into the arch
            for (int y = 4; y <= (Math.abs(x) <= 1 ? 5 : 4); y++) put(x, y, -1, "iron_bars[east=" + (x < 2) + ",west=" + (x > -2) + "]");
        put(0, 5, 1, "lantern[hanging=true]");
        for (int x = -4; x <= 4; x++) {
            put(x, 7, -3, "stone_brick_stairs[facing=south,half=top]");
            put(x, 7, 3, "stone_brick_stairs[facing=north,half=top]");
            for (int z : new int[] {-3, 3}) {
                if (style == Style.DESERT) { // a stone guard room with narrow windows, crenels on its flat roof
                    stone(x, 8, z);
                    if (x % 2 == 0) stone(x, 9, z);
                    else put(x, 9, z, "iron_bars[east=true,west=true]");
                    stone(x, 10, z);
                    continue;
                }
                put(x, 8, z, x % 2 == 0 ? POST : PLASTER);
                put(x, 9, z, x % 2 == 0 ? POST : "glass_pane[east=true,west=true]");
                put(x, 10, z, x % 2 == 0 ? POST : PLASTER);
                put(x, 11, z, beam('x'));
            }
        }
        if (style == Style.DESERT)
            for (int x = -5; x <= 5; x++)
                for (int z = -4; z <= 4; z++) {
                    int ax = Math.abs(x), az = Math.abs(z);
                    if (ax <= 4 && az <= 3) {
                        boolean rim = ax == 4 || az == 3;
                        put(x, 11, z, rim ? "cut_sandstone" : "smooth_sandstone");
                        if (rim) put(x, 12, z, (x + z) % 2 == 0 ? "cut_sandstone" : "cut_sandstone_slab");
                    } else if (ax <= 4 || az <= 3) // a moulding round the roof's edge
                        put(x, 11, z, "smooth_sandstone_stairs[half=top,facing=" + (az == 4 ? z < 0 ? "south" : "north" : x < 0 ? "east" : "west") + "]");
                }
        else {
            String rk = style == Style.SAVANNA ? THATCH : "dark_oak", rs = style == Style.SAVANNA ? THATCH : "dark_oak_planks";
            for (int x = -5; x <= 5; x++) // roof, ridge along the wall
                for (int i = 0; i < 4; i++) {
                    put(x, 12 + i, -4 + i, rk + "_stairs[facing=south]");
                    put(x, 12 + i, 4 - i, rk + "_stairs[facing=north]");
                    if (i > 0) { put(x, 11 + i, -4 + i, rs); put(x, 11 + i, 4 - i, rs); }
                    if (i == 3) { put(x, 15, 0, rs); put(x, 16, 0, rk + "_slab"); }
                }
        }
        for (int x : new int[] {-3, 3}) {
            flag(x, 5, -3, "_wall_banner[facing=north]");
            flag(x, 5, 3, "_wall_banner[facing=south]");
            put(x, 2, -3, "wall_torch[facing=north]");
            put(x, 2, 3, "wall_torch[facing=south]");
        }
        BlockPos o = origin;
        Rotation turn = rotation;
        for (int x : new int[] {-7, 7}) at(o.offset(new BlockPos(x, 0, 0).rotate(turn)), turn).tower(3.4, 12, banner);
        return at(o, turn);
    }

    /** A cobbled street along z, x = -2..2. */
    public Medieval street(int length) {
        for (int z = 0; z < length; z++)
            for (int x = -2; x <= 2; x++) {
                int n = noise(x, 7, z);
                if (Math.abs(x) == 2 && n < 35) put(x, -1, z, "coarse_dirt");
                else put(x, -1, z, n < 40 ? "cobblestone" : n < 62 ? "gravel" : n < 80 ? "andesite" : n < 90 ? "mossy_cobblestone" : "stone");
            }
        return this;
    }

    /** The market bell on its own little gabled frame: the townsfolk's meeting point (the church's hangs out of reach). */
    public Medieval bellPost() {
        for (int x : new int[] {-1, 1}) {
            put(x, 0, 0, "cobblestone_wall[up=true]");
            put(x, 1, 0, "dark_oak_fence");
            put(x, 2, 0, "dark_oak_fence");
        }
        for (int x = -1; x <= 1; x++) {
            put(x, 3, -1, "dark_oak_stairs[facing=south]");
            put(x, 3, 0, "dark_oak_log[axis=x]");
            put(x, 3, 1, "dark_oak_stairs[facing=north]");
            put(x, 4, 0, "dark_oak_slab");
        }
        put(0, 2, 0, "bell[attachment=ceiling,facing=north]");
        return this;
    }

    public Medieval lampPost() {
        put(0, 0, 0, "cobblestone_wall[up=true]");
        put(0, 1, 0, "dark_oak_fence");
        put(0, 2, 0, "dark_oak_fence");
        put(0, 3, 0, "lantern");
        return this;
    }

    // ---- the planned town (docs/villages-plan.md, "Planstaden"): the Capital's house kit and its furniture ----

    BlockPos world(int x, int y, int z) {
        return origin.offset(new BlockPos(x, y, z).rotate(rotation));
    }

    void set(int x, int y, int z, BlockState s) {
        BlockPos p = world(x, y, z);
        BlockState st = TownStyle.apply(style, s).rotate(rotation);
        if (st.getBlock() instanceof com.mechanical.capital.CapitalBlocks.AshlarBlock) st = com.mechanical.capital.CapitalBlocks.AshlarBlock.at(st, p);
        blocks.remove(p);
        blocks.put(p, st);
    }

    boolean clear(int x, int y, int z) {
        BlockPos p = world(x, y, z);
        BlockState s = blocks.get(p);
        return (s == null || s.isAir()) && !kept.contains(p);
    }

    /** The kit building drawn at this origin and its stair (null: none). */
    private CapitalKit.Spec kit;
    private CapitalKit.Stair stair;
    /** Cells no furniture may take: the way in at a door, the stairs' wells, landings and the way round them. */
    private final java.util.Set<BlockPos> kept = new java.util.HashSet<>();
    /** The head of every kit building's stair, on its top floor: a villager must be able to walk there. */
    public final java.util.List<BlockPos> landings = new java.util.ArrayList<>();

    /** A building of the Capital's house kit on a stone footing: its front at z 0, x 0..w-1, as the kit draws it. */
    public Medieval kit(com.mechanical.capital.CapitalKit.Spec k) {
        for (int x = 0; x < k.w(); x++) for (int z = 0; z < k.d(); z++) stone(x, -1, z);
        CapitalKit.Canvas canvas = new CapitalKit.Canvas() {
            @Override
            public void put(int x, int y, int z, BlockState s) {
                set(x, y, z, s);
            }

            @Override
            public BlockState get(int x, int y, int z) {
                return blocks.get(world(x, y, z));
            }
        };
        CapitalKit.build(k, canvas);
        kit = k;
        stair = CapitalKit.stairs(k, canvas);
        kept.add(world(CapitalKit.doorX(k), 0, 1));
        if (stair == null) return this;
        int sx = stair.x(), in = stair.in(), top = stair.top(), ty = stair.y(k.storeys());
        Direction into = sx < in ? Direction.EAST : Direction.WEST;
        for (int y = 0; y <= 1; y++) set(in, y, stair.z(), net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()); // the way onto the lowest step
        piece(sx, 0, top, "crate", into).piece(sx, 0, top - 1, "sacks", into); // what a house keeps under its stair
        for (int f = 0; f <= k.storeys(); f++)
            for (int z = stair.z(); z <= top; z++)
                for (int x : new int[] {sx, in}) if (stair.takes(f, x, z)) kept.add(world(x, stair.y(f), z));
        // a rail round the well on the top floor, open at the stair's head
        for (int z = top - 3; z < top; z++) part(in, ty, z, "rail", Direction.EAST, 2);
        part(in, ty, top - 4, "rail_corner", sx < in ? Direction.NORTH : Direction.WEST, 0);
        part(sx, ty, top - 4, "rail", Direction.NORTH, 2);
        landings.add(world(sx, ty, top));
        return this;
    }

    /** A piece of the Capital's furniture on a clear spot, its front looking {@code facing} (before the plot's turn), in one of its looks picked by where it stands. */
    public Medieval piece(int x, int y, int z, String name, net.minecraft.core.Direction facing) {
        BlockPos at = world(x, y, z);
        if (clear(x, y, z)) set(x, y, z, com.mechanical.capital.CapitalFurniture.of(name, facing, noise(at.getX(), at.getY() + 17, at.getZ()) % LOOKS.getOrDefault(name, 1)));
        return this;
    }

    /** Goods and furniture along the back wall and up both side walls of a kit building, two in three spots taken. */
    public Medieval stock(int w, int d, int seed, String... names) {
        for (int x = 1; x < w - 1; x++)
            if (noise(seed, 31, x) < 66) piece(x, 0, d - 2, names[noise(seed, 32, x) % names.length], net.minecraft.core.Direction.NORTH);
        for (int z = 4; z < d - 2; z++) {
            if (noise(seed, 33, z) < 66) piece(1, 0, z, names[noise(seed, 34, z) % names.length], net.minecraft.core.Direction.EAST);
            if (noise(seed, 35, z) < 66) piece(w - 2, 0, z, names[noise(seed, 36, z) % names.length], net.minecraft.core.Direction.WEST);
        }
        return this;
    }

    // ---- furnishing a kit building: columns counted from the stair's side wall (the stair in column 1, the far wall
    // ---- in w - 2), floors from the ground (0); nothing is put on a cell that is taken or kept free

    /** Pieces that come in several looks, one picked by where the piece stands. */
    private static final Map<String, Integer> LOOKS = Map.ofEntries(Map.entry("keg", 4), Map.entry("hay", 4), Map.entry("street_crates", 4),
            Map.entry("street_barrels", 4), Map.entry("street_sacks", 3), Map.entry("side_table", 4), Map.entry("eldrin_shelf", 4),
            Map.entry("eldrin_books", 4), Map.entry("worktable", 4), Map.entry("tapestry", 4), Map.entry("weapon_rack", 2), Map.entry("street_stall_counter", 4),
            Map.entry("village_dresser", 2), Map.entry("village_shelf", 2), Map.entry("village_records", 2), Map.entry("village_peg_rail", 2),
            Map.entry("village_bedside", 2), Map.entry("village_firewood", 2));
    /** Pieces that would wall up a window behind them. */
    private static final java.util.Set<String> SOLID = java.util.Set.of("cabinet", "eldrin_shelf", "larder", "wine_rack", "crate", "armour", "weapon_stand",
            "village_dresser", "village_shelf", "village_records");
    private static final Direction N = Direction.NORTH, S = Direction.SOUTH, E = Direction.EAST, WE = Direction.WEST;

    private boolean flipped() {
        return stair != null && stair.x() != 1;
    }

    private int fx(int x) {
        return flipped() ? kit.w() - 1 - x : x;
    }

    private Direction fd(Direction d) {
        return flipped() && d.getAxis() == Direction.Axis.X ? d.getOpposite() : d;
    }

    private int fy(int f) {
        return f == 0 ? 0 : kit.ground() + CapitalKit.STOREY * (f - 1) + 1;
    }

    /** The first row inside the front wall of floor f: a jettied storey reaches further out. */
    private int front(int f) {
        return f == 0 ? 1 : 1 - Math.min(f, kit.jetty());
    }

    /** The floors over the ground that can be walked to. */
    private int ups() {
        return stair == null ? 0 : kit.storeys();
    }

    /** The row the stair starts in (past the back wall where there is none). */
    private int stairZ() {
        return stair == null ? kit.d() : stair.z();
    }

    private boolean open(int x, int f, int z) {
        return x >= 1 && x <= kit.w() - 2 && z >= front(f) && z <= kit.d() - 2 && clear(fx(x), fy(f), z);
    }

    private boolean pane(int x, int y, int z) {
        BlockState s = blocks.get(world(x, y, z));
        return s != null && (s.is(com.mechanical.capital.CapitalBlocks.CASEMENT.get()) || s.is(com.mechanical.capital.CapitalBlocks.CASEMENT_LIT.get()));
    }

    private boolean seat(int x, int f, int z, String name, Direction facing, int look) {
        if (!open(x, f, z)) return false;
        set(fx(x), fy(f), z, CapitalFurniture.of(name, fd(facing), look >= 0 ? look : noise(x + origin.getX(), f + 11, z + origin.getZ()) % LOOKS.getOrDefault(name, 1)));
        return true;
    }

    private boolean seat(int x, int f, int z, String name, Direction facing) {
        return seat(x, f, z, name, facing, -1);
    }

    /**
     * A piece with its back to a wall. A bookcase or wardrobe stands two blocks high; it, or any piece that would wall up
     * a window behind it, gives way to a coffer under the window.
     */
    private boolean lean(int x, int f, int z, String name, Direction facing) {
        boolean two = name.equals("bookcase") || name.equals("wardrobe");
        Direction back = fd(facing).getOpposite();
        for (int up = 0; up < (two ? 2 : SOLID.contains(name) ? 1 : 0); up++)
            if (pane(fx(x) + back.getStepX(), fy(f) + up, z + back.getStepZ())) return seat(x, f, z, "village_chest", facing);
        if (!two) return seat(x, f, z, name, facing);
        if (!open(x, f, z) || !clear(fx(x), fy(f) + 1, z)) return false;
        for (int up = 0; up <= 1; up++) set(fx(x), fy(f) + up, z, CapitalFurniture.of(name, fd(facing), up));
        return true;
    }

    /** A piece hung {@code up} blocks over the floor (a rack or hanging on the wall behind it, a thing from the ceiling), never over a window. */
    private void hang(int x, int f, int z, int up, String name, Direction facing) {
        Direction back = fd(facing).getOpposite();
        if (x < 1 || x > kit.w() - 2 || z < front(f) || z > kit.d() - 2 || !clear(fx(x), fy(f) + up, z) || pane(fx(x) + back.getStepX(), fy(f) + up, z + back.getStepZ())) return;
        if (name.equals("tapestry") && !clear(fx(x), fy(f) + up - 1, z)) return; // it hangs down past its own block
        set(fx(x), fy(f) + up, z, CapitalFurniture.of(name, fd(facing), noise(x + origin.getX(), f + 13, z + origin.getZ()) % LOOKS.getOrDefault(name, 1)));
    }

    /** A jointed piece (table, bench) of n cells from x,z stepping dx,dz: each unbroken stretch of free floor gets its ends and middles. */
    private void line(int x, int f, int z, int dx, int dz, int n, String name, Direction facing) {
        if (n < 1) return;
        Direction right = fd(facing).getClockWise();
        boolean leftFirst = right.getStepX() == fx(x + dx) - fx(x) && right.getStepZ() == dz;
        boolean[] ok = new boolean[n];
        for (int i = 0; i < n; i++) ok[i] = open(x + i * dx, f, z + i * dz);
        for (int i = 0; i < n; i++) {
            if (!ok[i]) continue;
            boolean first = i == 0 || !ok[i - 1], last = i == n - 1 || !ok[i + 1];
            set(fx(x + i * dx), fy(f), z + i * dz, CapitalFurniture.of(name, fd(facing), first && last ? 0 : first ? (leftFirst ? 1 : 3) : last ? (leftFirst ? 3 : 1) : 2));
        }
    }

    /** A trestle table along x from x0 to x1 in row z (its bowls, cups and jug are part of it), benches (or a chair or stool a place) either side. */
    private void board(int f, int x0, int x1, int z, String seats) {
        line(x0, f, z, 1, 0, x1 - x0 + 1, "village_table", N);
        for (int side = -1; side <= 1; side += 2)
            if (seats.equals("bench")) line(x0, f, z + side, 1, 0, x1 - x0 + 1, "village_bench", N);
            else for (int x = x0; x <= x1; x++) seat(x, f, z + side, seats, side < 0 ? S : N);
    }

    /** The row of the chimney's breast in the far side wall of the ground floor, or -1. */
    private int breast() {
        for (int z = 1; z <= kit.d() - 2; z++) {
            BlockState s = blocks.get(world(fx(kit.w() - 2), 0, z));
            if (s != null && s.is(Blocks.BRICKS)) return z;
        }
        return -1;
    }

    /**
     * A fireplace in the far side wall of the ground floor: opened in the foot of the chimney's breast where there is one,
     * else mid wall; jambs either side where there is room, the mantel over them. Returns its row.
     */
    private int fireplace() {
        int b = breast(), x = kit.w() - 2, z = b < 0 ? kit.d() / 2 : b;
        Direction out = fd(WE);
        if (b < 0 && !open(x, 0, z)) return z;
        for (int k = -1; k <= 1; k++) {
            if (k != 0 && !(open(x, 0, z + k) && clear(fx(x), 1, z + k))) continue;
            set(fx(x), 0, z + k, CapitalFurniture.of("village_hearth", out, k == 0 ? 1 : out.getCounterClockWise().getStepZ() == k ? 0 : 2));
            set(fx(x), 1, z + k, CapitalFurniture.of("village_hearth", out, 3));
        }
        return z;
    }

    /** Up to n beds on floor f, their heads to the far side wall with a side table between, then along the back wall: how many stand. */
    private int sleep(int f, int n, String colour) {
        int W = kit.w() - 2, D = kit.d() - 2, done = 0;
        for (int z = D; z >= front(f) && done < n; z -= 2) {
            if (!open(W, f, z) || !open(W - 1, f, z)) {
                z++; // the next row down instead
                continue;
            }
            bed(fx(W), fy(f), z, colour, fd(E));
            seat(W, f, z - 1, "village_bedside", WE);
            done++;
        }
        for (int x = W - 3; x >= 5 && done < n; x -= 2) { // the stair's head and the way from it stay free
            if (!open(x, f, D) || !open(x, f, D - 1)) {
                x++;
                continue;
            }
            bed(fx(x), fy(f), D, colour);
            done++;
        }
        return done;
    }

    /** A plank chest at the foot of every bed along the far side wall of floor f. */
    private void feet(int f) {
        for (int z = front(f); z <= kit.d() - 2; z++) {
            BlockState s = blocks.get(world(fx(kit.w() - 3), fy(f), z));
            if (s != null && s.getBlock() instanceof net.minecraft.world.level.block.BedBlock) seat(kit.w() - 4, f, z, "village_chest", WE);
        }
    }

    /**
     * A floor given over to stores: along the far side wall, the back wall past the stair's head, the front wall and the
     * wall before the stair, two spots in three taken, and a row down the middle of a broad floor.
     */
    private void store(int f, int seed, String... names) {
        int W = kit.w() - 2, D = kit.d() - 2, zf = front(f), n = 0;
        for (int z = zf; z <= D; z++) if (noise(seed + f, 41, z) < 70) lean(W, f, z, names[n++ % names.length], WE);
        for (int x = 5; x < W; x++) if (noise(seed + f, 42, x) < 70) lean(x, f, D, names[n++ % names.length], N);
        for (int x = 3; x < W; x++) if (noise(seed + f, 43, x) < 50) lean(x, f, zf, names[n++ % names.length], S);
        for (int z = zf; z < stairZ(); z++) lean(1, f, z, names[n++ % names.length], E);
        if (W >= 9) for (int z = zf + 2; z <= D - 2; z++) if (noise(seed + f, 44, z) < 70) lean(W - 3, f, z, names[n++ % names.length], WE);
    }

    /**
     * The household of a kit house. With a stair: the beds upstairs, their heads to the wall across from it, a wardrobe,
     * a coffer and a rug; below, the hearth in the chimney's foot with its pot and firewood, a table and chairs, a
     * cabinet, the work block in the back corner; a second storey holds the stores. Without one, all on the ground
     * floor: beds against the back wall, a work block by a side wall, a table with two chairs and a cabinet.
     */
    public Medieval household(int w, int d, int beds, int seed, boolean work, int doorX) {
        String colour = BEDS[noise(seed, 16, 0) % BEDS.length];
        int n = stair == null ? 0 : sleep(1, beds, colour);
        for (int x = 1; x < w - 1 && n < beds; x += 2)
            if (clear(x, 0, d - 2) && clear(x, 0, d - 3)) {
                bed(x, 0, d - 2, colour);
                n++;
            }
        if (stair != null) {
            int W = w - 2, D = d - 2, tx = w >= 9 ? 4 : 3, zf = front(1);
            int want = work ? workers(n, seed) : 0;
            workshops(Math.min(want, 1), seed, doorX, new int[][] {{W, D}}); // the head's, in the back corner
            int b = breast();
            if (b >= 0) {
                fireplace();
                seat(W - 1, 0, b, "cooking_pot", WE);
                if (!seat(W, 0, b + 2, "village_firewood", WE)) seat(W, 0, b - 2, "village_firewood", WE);
            } else for (int x = 2; x <= W - 1; x++) { // a chimney standing free before the back wall: the pot before it
                BlockState s = blocks.get(world(fx(x), 0, d - 3));
                if (s != null && s.is(Blocks.BRICKS)) seat(x, 0, d - 4, "cooking_pot", N);
            }
            board(0, tx, tx + (w >= 10 ? 1 : 0), d / 2, noise(seed, 17, 0) % 3 == 0 ? "village_stool" : "village_chair");
            lean(3, 0, D, "village_dresser", N);
            if (w >= 9) lean(4, 0, D, "village_shelf", N);
            seat(1, 0, 1, "street_barrels", E);
            if (seat(3, 1, zf, "village_chest", S)) hang(3, 1, zf, 1, "village_peg_rail", S); // the clothes on pegs over the chest
            seat(4, 1, zf, "village_chest", S);
            seat(1, 1, zf, "village_washtub", E);
            java.util.List<int[]> walls = new java.util.ArrayList<>(); // the others' along the back wall, the far side wall, the front
            for (int x = W - 1; x >= 5; x--) walls.add(new int[] {x, D});
            for (int z = D - 1; z >= 2; z--) walls.add(new int[] {W, z});
            for (int x = W; x >= 3; x--) walls.add(new int[] {x, 1});
            workshops(want, seed, doorX, walls.toArray(int[][]::new));
            for (int f = 2; f <= ups(); f++) store(f, seed, "crate", "sacks", "village_chest", "street_crates", "keg");
            return this;
        }
        int side = doorX < w / 2 ? w - 2 : 1, z = Math.max(3, d / 2 - 1);
        workshops(work ? workers(n, seed) : 0, seed, doorX, new int[][] {{side, z}, {side, z - 1}, {side, z + 1}, {side, z - 2}, {side, z + 2}});
        int tx = Math.max(2, Math.min(w - 3, w / 2));
        piece(tx, 0, z, "village_table", net.minecraft.core.Direction.NORTH);
        piece(tx - 1, 0, z, "village_stool", net.minecraft.core.Direction.EAST);
        piece(tx + 1, 0, z, "village_chair", net.minecraft.core.Direction.WEST);
        piece(side == 1 ? w - 2 : 1, 0, z, "village_dresser", side == 1 ? net.minecraft.core.Direction.WEST : net.minecraft.core.Direction.EAST);
        return this;
    }

    // ---- the planned town's public buildings, each called on its kit building (at(..).kit(k)) ----

    /**
     * The Town Hall: the council's table down the hall, the mayor's desk at the back wall between candle stands, shelves
     * and coffers, the town's banners by the door, a bench for those who wait; upstairs the clerks' desks, a map table
     * and the shelves of the archive. The cell inside the door (door column, row 2) stays free: the mayor stands there.
     */
    public Medieval townHall(CapitalKit.Spec k, int seed) {
        int W = k.w() - 2, D = k.d() - 2, m = (W + 2) / 2;
        kept.add(world(CapitalKit.doorX(k), 0, 2));
        board(0, 4, W - 2, k.d() / 2, "village_chair");
        seat(m, 0, D, "desk", N); // the mayor's: the one finer piece in the hall
        seat(m, 0, D - 1, "village_chair", S);
        for (int x = 3; x <= W; x++)
            if (Math.abs(x - m) == 1) seat(x, 0, D, "village_candle_stand", N);
            else if (x != m) lean(x, 0, D, (x - m) % 2 == 0 ? "village_records" : "village_chest", N);
        for (int z = 3; z < D; z++) if (z % 2 == 1) lean(W, 0, z, z % 4 == 3 ? "coffer" : "village_chest", WE); // the town's coffer, iron bound
        line(1, 0, 2, 0, 1, stairZ() - 2, "village_bench", E);
        if (ups() < 1) return this;
        int zf = front(1);
        for (int z = D - 1; z > zf; z -= 2) { // a clerk's table and stool, record shelves between
            seat(W, 1, z, "village_bedside", WE, 0);
            seat(W - 1, 1, z, "village_stool", E);
            lean(W, 1, z - 1, "village_records", WE);
        }
        seat(W, 1, D, "village_candle_stand", WE);
        for (int x = 5; x < W; x++) lean(x, 1, D, "village_records", N);
        for (int z = zf; z < stairZ(); z++) lean(1, 1, z, "village_records", E);
        for (int x = 3; x < W; x += 2) seat(x, 1, zf, "village_chest", S);
        line(5, 1, zf + 2, 1, 0, Math.min(3, W - 7), "village_table", N);
        for (int f = 2; f <= ups(); f++) store(f, seed, "village_records", "village_chest", "crate", "village_records", "sacks");
        return this;
    }

    /**
     * The guildhall: the long table and its benches before the fire, the clerk's counter by the door with the guild's
     * chest behind it, cabinets and coffers along the walls under hangings; upstairs the masters' meeting room.
     */
    public Medieval guildHall(CapitalKit.Spec k, int seed) {
        int W = k.w() - 2, D = k.d() - 2, fire = fireplace();
        if (!seat(W, 0, fire + 2, "village_firewood", WE)) seat(W, 0, fire - 2, "village_firewood", WE);
        board(0, 4, W - 3, k.d() / 2, "bench");
        for (int z = 1; z <= stairZ() - 2; z++) { // the counter, its front to the hall
            seat(2, 0, z, "street_stall_counter", E);
            seat(1, 0, z, z == 1 ? "village_stool" : z == 2 ? "coffer" : "village_chest", E); // the guild's coffer behind it
        }
        for (int x = 3; x < W; x++) lean(x, 0, D, new String[] {"cabinet", "village_chest", "village_records", "village_chest", "village_candle_stand"}[x % 5], N);
        for (int z = 2; z < D; z++) if (Math.abs(z - fire) > 2) lean(W, 0, z, z % 2 == 0 ? "village_dresser" : "village_chest", WE);
        if (ups() < 1) return this;
        int zf = front(1), zm = (zf + D) / 2;
        board(1, 5, W - 2, zm, "village_chair");
        seat(W - 1, 1, zm, "village_chair", WE); // the master's, at the table's head
        for (int x = 5; x < W; x++) lean(x, 1, D, x % 2 == 1 ? "village_records" : "village_shelf", N);
        for (int x = 3; x < W; x += 2) seat(x, 1, zf, "village_chest", S);
        for (int z = zf; z < stairZ(); z++) lean(1, 1, z, "village_records", E);
        seat(W, 1, zf, "village_candle_stand", N);
        seat(W, 1, D, "village_candle_stand", N);
        for (int f = 2; f <= ups(); f++) store(f, seed, "crate", "village_chest", "street_crates", "sacks", "keg");
        return this;
    }

    /**
     * The inn: the taproom, its bar before the kegs and tuns along the back wall with stools at it, a long table and
     * benches, the fire with the dog's bed before it, a settle by the door; upstairs four guest beds (homes, like any
     * bed) with a coffer at each foot, a wardrobe and a washstand; the stores above.
     */
    public Medieval inn(CapitalKit.Spec k, int seed) {
        int W = k.w() - 2, D = k.d() - 2, fire = fireplace();
        seat(W - 1, 0, fire, "village_dog_basket", WE);
        if (!seat(W, 0, fire - 2, "village_firewood", WE)) seat(W, 0, fire + 2, "village_firewood", WE);
        for (int x = 4; x <= W - 3; x++) {
            seat(x, 0, D - 1, "street_stall_counter", N);
            if (x % 2 == 0) seat(x, 0, D - 2, "village_stool", S);
            if (x % 3 == 2) hang(x, 0, D - 1, k.ground() - 1, "hanging_food", N);
        }
        for (int x = 3; x <= W - 2; x++) lean(x, 0, D, new String[] {"keg", "village_shelf", "keg", "street_barrels"}[x % 4], N);
        for (int z = D - 4; z >= 3; z -= 3) board(0, 4, W - 4, z, "bench");
        line(1, 0, 1, 0, 1, stairZ() - 1, "village_bench", E);
        seat(W, 0, 1, "keg", WE);
        for (int x : new int[] {W - 2, 3}) // the innkeeper at the end of the bar, at the kegs
            if (open(x, 0, D - 1)) {
                post(fx(x), fy(0), D - 1, "innkeeper", S);
                break;
            }
        if (ups() < 1) return this;
        int zf = front(1);
        sleep(1, 4, BEDS[noise(seed, 16, 0) % BEDS.length]);
        feet(1);
        if (seat(3, 1, zf, "village_chest", S)) hang(3, 1, zf, 1, "village_peg_rail", S);
        seat(5, 1, zf, "village_washtub", S);
        seat(1, 1, zf, "village_washtub", E);
        for (int f = 2; f <= ups(); f++) store(f, seed, "keg", "crate", "sacks", "village_shelf", "village_chest");
        return this;
    }

    /**
     * The watch house: the guard's table, harness on its stands and coffers under the weapon racks along the back wall, a
     * lock-up of bars in the far back corner with its cot and shackles; upstairs the watch's cots (no homes: nobody lives
     * here) and their coffers.
     */
    public Medieval watchHouse(CapitalKit.Spec k, int seed) {
        int W = k.w() - 2, D = k.d() - 2, tz = k.d() / 2;
        // the lock-up: bars on two sides of the corner, its door toward the room
        for (int up = 0; up <= 2; up++) {
            for (int z = D - 1; z <= D; z++) if (clear(fx(W - 2), up, z)) set(fx(W - 2), up, z, CapitalFurniture.of("cell_bars", fd(WE), up == 0 ? 0 : 1));
            if (clear(fx(W), up, D - 2)) set(fx(W), up, D - 2, CapitalFurniture.of("cell_bars", N, up == 0 ? 0 : 1));
            if (clear(fx(W - 1), up, D - 2)) set(fx(W - 1), up, D - 2, up == 2 ? CapitalFurniture.of("cell_bars", N, 1) : CapitalFurniture.of("cell_door", N, up));
        }
        if (open(W, 0, D) && open(W, 0, D - 1)) {
            set(fx(W), 0, D, CapitalFurniture.of("prison_cot", S, 1));
            set(fx(W), 0, D - 1, CapitalFurniture.of("prison_cot", S, 0));
        }
        hang(W - 1, 0, D, 1, "shackles", N);
        kept.add(world(fx(W - 1), 0, D)); // the prisoner's floor
        kept.add(world(fx(W - 1), 0, D - 1));
        seat(4, 0, tz, "guard_table", N);
        seat(5, 0, tz, "village_stool", WE);
        seat(4, 0, tz + 1, "village_stool", N);
        for (int x = 3; x <= W - 3; x++)
            if (x % 2 == 0) lean(x, 0, D, "armour", N);
            else if (seat(x, 0, D, "village_chest", N)) hang(x, 0, D, 1, "weapon_rack", N);
        seat(1, 0, 1, "arrow_barrel", E);
        if (stairZ() > 2) lean(1, 0, 2, "weapon_stand", E);
        seat(W, 0, 1, "arrow_barrel", WE);
        lean(W, 0, 2, "weapon_stand", WE);
        int b = breast();
        if (b >= 0) seat(W - 1, 0, b, "cooking_pot", WE);
        if (ups() < 1) return this;
        int zf = front(1);
        for (int z = D, n = 0; z > zf && n < 3; z -= 2)
            if (open(W, 1, z) && open(W - 1, 1, z)) {
                set(fx(W), fy(1), z, CapitalFurniture.of("cot", fd(E), 1));
                set(fx(W - 1), fy(1), z, CapitalFurniture.of("cot", fd(E), 0));
                post(fx(W), fy(1), z, "bed_watch", fd(E)); // a town's watchman sleeps here (TownWatch)
                seat(W - 2, 1, z, "village_chest", WE);
                n++;
            }
        for (int x = 5; x <= W - 3; x++) lean(x, 1, D, x % 2 == 1 ? "armour" : "village_shelf", N);
        seat(3, 1, zf, "guard_table", S);
        seat(4, 1, zf, "village_stool", WE);
        seat(1, 1, zf, "village_washtub", E);
        for (int f = 2; f <= ups(); f++) store(f, seed, "crate", "village_chest", "arrow_barrel");
        return this;
    }

    /**
     * The stables: stalls along the back wall, each between its partitions with a hay rack, a trough and straw underfoot,
     * a saddle on the wall of every other; hay and sacks by the side wall, a handcart and a barrow inside the cart door,
     * the mounting block and tack before the stair; the hayloft above. No animals.
     */
    public Medieval stables(CapitalKit.Spec k, int seed) {
        int W = k.w() - 2, D = k.d() - 2;
        BlockState straw = Blocks.HAY_BLOCK.defaultBlockState();
        for (int px = W - 2, n = 0; px >= 2; px -= 3, n++) {
            for (int j = 0; j < 3; j++) if (open(px, 0, D - j)) set(fx(px), 0, D - j, CapitalFurniture.of("stall", N, j == 2 ? 1 : 0)); // its post at the aisle
            seat(px + 1, 0, D, "trough", N, 0);
            seat(px + 2, 0, D, "hay_rack", N);
            if (n % 2 == 0) hang(px + 1, 0, D, 1, "saddle_rack", N);
            for (int x = px + 1; x <= px + 2; x++)
                for (int z = D - 2; z <= D; z++) if (noise(seed + x, 45, z) < 60) set(fx(x), -1, z, straw);
        }
        for (int z = 3; z <= D - 3; z++) seat(W, 0, z, z % 2 == 1 ? "hay" : "sacks", WE);
        seat(W - 1, 0, 1, "street_handcart", N, 0);
        seat(W, 0, 1, "wheelbarrow", N);
        seat(1, 0, 1, "mounting_block", E);
        hang(1, 0, 1, 1, "saddle_rack", E);
        // town-life-plan phase 2: the stablemaster by the door hires out horses, the saddler works by the sacks
        for (int x = 2; x <= 4; x++)
            if (open(x, 0, 2)) {
                post(fx(x), fy(0), 2, "stablemaster", S);
                break;
            }
        for (int z = 3; z <= D - 3; z++)
            if (open(W - 1, 0, z)) {
                post(fx(W - 1), fy(0), z, "saddler", fd(E));
                break;
            }
        for (int f = 1; f <= ups(); f++) store(f, seed, "hay", "hay", "sacks", "street_sacks", "hay");
        return this;
    }

    /**
     * The storehouse: the workers' three chests at local 1,0,4..6 (facing east) with the floor before them free, then
     * crates (some stacked), sacks and kegs in rows either side of the cart way, a cross aisle every third row, the back
     * wall stacked full; more of the same upstairs.
     */
    public Medieval storehouse(CapitalKit.Spec k, int seed) {
        int w = k.w(), d = k.d(), ow = w >= 11 ? 5 : 3, ox = (w - ow) / 2, sz = stairZ();
        for (int z = 4; z <= 6; z++) {
            if (clear(1, 0, z)) put(1, 0, z, "chest[facing=east]");
            kept.add(world(2, 0, z));
        }
        kept.add(world(3, 0, 4));
        String[] goods = {"crate", "sacks", "keg", "street_crates", "crate", "street_barrels"};
        for (int z = 3; z <= d - 2; z++)
            for (int x = 1; x <= w - 2; x++) {
                boolean back = z >= d - 3, way = x >= ox && x < ox + ow;
                if (!back && (way || z % 3 == 0) || x <= 2 && z >= sz - 1 || x < ox && (z == sz - 1 || z == sz)) continue;
                if (fx(x) < ox && z >= 4 && z <= 6 && fx(x) > 1) continue; // the way to the chests
                String g = goods[noise(seed + x, 46, z) % goods.length];
                if (seat(x, 0, z, g, x < w / 2 ? E : WE) && g.equals("crate") && noise(seed + x, 47, z) < 50 && clear(fx(x), 1, z))
                    set(fx(x), 1, z, CapitalFurniture.of("crate", N, 0));
            }
        for (int f = 1; f <= ups(); f++) store(f, seed, "crate", "street_crates", "sacks", "keg", "crate");
        return this;
    }

    /**
     * The tithe barn: a threshing floor of beaten earth down the middle from the cart door, sheaves and a fork on it, a
     * barrow and the grindstone at its edge; hay stacked to the walls either side with sheaves and sacks before it, sacks
     * across the back; the hayloft above.
     */
    public Medieval titheBarn(CapitalKit.Spec k, int seed) {
        int w = k.w(), W = w - 2, D = k.d() - 2, ow = w >= 11 ? 5 : 3, ox = (w - ow) / 2, sz = stairZ();
        BlockState hay = Blocks.HAY_BLOCK.defaultBlockState(), earth = Blocks.PACKED_MUD.defaultBlockState();
        for (int z = 1; z <= D; z++)
            for (int x = 1; x <= W; x++) {
                if (x >= ox && x < ox + ow) {
                    if (z <= D - 2) set(fx(x), -1, z, earth);
                    else seat(x, 0, z, z == D ? "sacks" : "street_sacks", N);
                    continue;
                }
                if (z < 3 || x <= 2 && z >= sz - 1 || x < ox && z == sz - 1) continue;
                if (x == 1 || x == W) { // bales to the wall, not over its window
                    int out = fx(x == 1 ? 0 : w - 1);
                    for (int y = 0; y <= noise(seed + x, 48, z) % 3 && clear(fx(x), y, z) && !pane(out, y, z); y++) set(fx(x), y, z, hay);
                } else if (noise(seed + x, 49, z) < 75) seat(x, 0, z, noise(seed + x, 50, z) < 60 ? "hay" : "sacks", x < w / 2 ? E : WE);
            }
        seat(ox, 0, 3, "hay", N, 2); // a heap with the fork in it
        seat(ox + ow - 1, 0, D - 2, "hay", N, 3);
        seat(ox, 0, D - 2, "wheelbarrow", N);
        seat(ox + ow - 1, 0, 4, "grindstone", WE);
        for (int f = 1; f <= ups(); f++) store(f, seed, "hay", "hay", "sacks", "hay", "street_sacks");
        return this;
    }

    /**
     * The bakehouse: the shop's counter behind its window, the bread oven in the chimney's foot with firewood by it,
     * worktables down the middle under hanging provisions, flour sacks, kegs and the larder along the back wall; the flour
     * store upstairs.
     */
    public Medieval bakehouse(CapitalKit.Spec k, int seed) {
        int W = k.w() - 2, D = k.d() - 2, b = breast(), oz = b < 0 ? k.d() / 2 : b;
        for (int x = 1; x <= W; x++) { // the kit's counter of planks along the shop window, made the baker's
            BlockState s = blocks.get(world(fx(x), 0, 1));
            if (s == null || !s.is(Blocks.SPRUCE_PLANKS)) continue;
            set(fx(x), 0, 1, CapitalFurniture.of("street_stall_counter", N, noise(seed, 51, x) % 4));
            set(fx(x), 1, 1, Blocks.AIR.defaultBlockState());
        }
        if (b >= 0) set(fx(W), 0, b, CapitalFurniture.of("bread_oven", fd(WE), 0));
        else seat(W, 0, oz, "bread_oven", WE);
        if (!seat(W, 0, oz + 1, "village_firewood", WE)) seat(W, 0, oz - 1, "village_firewood", WE);
        for (int x = 4; x <= W - 3; x++) {
            seat(x, 0, D - 2, "worktable", N);
            if (x % 2 == 1) hang(x, 0, D - 2, k.ground() - 1, "hanging_food", N);
        }
        seat(W - 2, 0, D - 2, "village_stool", WE);
        for (int x = 4; x <= W - 3; x++) // the baker at a worktable
            if (open(x, 0, D - 3)) {
                post(fx(x), fy(0), D - 3, "baker", S);
                break;
            }
        for (int x = 3; x <= W; x++) {
            String name = new String[] {"sacks", "larder", "street_sacks", "larder", "keg"}[x % 5];
            if (lean(x, 0, D, name, N) && name.equals("larder") && clear(fx(x), 1, D) && !pane(fx(x), 1, D + 1)) set(fx(x), 1, D, CapitalFurniture.of("larder", N, 0));
        }
        if (stairZ() > 2) seat(1, 0, 2, "sacks", E);
        for (int f = 1; f <= ups(); f++) store(f, seed, "sacks", "street_sacks", "keg", "crate", "sacks");
        return this;
    }

    /**
     * The almshouse: a plain dormitory of four beds upstairs (homes, like any bed) with a coffer at each foot; below, the
     * fire with its pot, a long table and benches, coffers and a cabinet along the back wall, a bench by the door.
     */
    public Medieval almsHouse(CapitalKit.Spec k, int seed) {
        int W = k.w() - 2, D = k.d() - 2;
        String colour = BEDS[noise(seed, 16, 0) % BEDS.length];
        int n = stair == null ? 0 : sleep(1, 4, colour);
        for (int x = W - 1; x >= 3 && n < 4; x -= 2) // those that found no room upstairs
            if (open(x, 0, D) && open(x, 0, D - 1)) {
                bed(fx(x), 0, D, colour);
                n++;
            }
        int fire = fireplace();
        seat(W - 1, 0, fire, "cooking_pot", WE);
        if (!seat(W, 0, fire + 2, "village_firewood", WE)) seat(W, 0, fire - 2, "village_firewood", WE);
        board(0, 4, W - 3, k.d() / 2, "bench");
        for (int x = 3; x < W; x++) if (x % 4 != 2) lean(x, 0, D, x % 4 == 0 ? "village_dresser" : "village_chest", N);
        line(1, 0, 1, 0, 1, stairZ() - 1, "village_bench", E);
        if (ups() < 1) return this;
        feet(1);
        seat(1, 1, front(1), "village_washtub", E);
        seat(3, 1, front(1), "village_chest", S);
        for (int f = 2; f <= ups(); f++) store(f, seed, "village_chest", "crate", "sacks");
        return this;
    }

    /**
     * The beds and stair heads drawn so far that nobody can walk to from {@code starts}: a step of a block at most either
     * way, two blocks of room to stand in, three to step a whole block up or down. {@code ground} says whether a cell
     * nothing was drawn in is solid. Doors count as open.
     */
    public java.util.List<BlockPos> unreached(java.util.Collection<BlockPos> starts, java.util.function.Predicate<BlockPos> ground) {
        java.util.function.ToDoubleFunction<BlockPos> top = p -> {
            BlockState s = blocks.get(p);
            if (s == null) return ground.test(p) ? 1 : 0;
            if (s.getBlock() instanceof net.minecraft.world.level.block.DoorBlock) return 0;
            var shape = s.getCollisionShape(net.minecraft.world.level.EmptyBlockGetter.INSTANCE, BlockPos.ZERO);
            return shape.isEmpty() ? 0 : shape.max(Direction.Axis.Y);
        };
        java.util.function.ToDoubleFunction<BlockPos> floor = p -> { // the height a walker stands at in a cell, NaN where he cannot
            double here = top.applyAsDouble(p), below = top.applyAsDouble(p.below());
            if (here > 0.5 || top.applyAsDouble(p.above()) > 0) return Double.NaN;
            return here > 0 ? p.getY() + here : below > 0.5 && below <= 1 ? p.getY() - 1 + below : Double.NaN;
        };
        int[] box = {Integer.MAX_VALUE, Integer.MAX_VALUE, Integer.MIN_VALUE, Integer.MIN_VALUE}; // no further than what is drawn, and a step round it
        for (BlockPos p : blocks.keySet()) {
            box[0] = Math.min(box[0], p.getX() - 2);
            box[1] = Math.min(box[1], p.getZ() - 2);
            box[2] = Math.max(box[2], p.getX() + 2);
            box[3] = Math.max(box[3], p.getZ() + 2);
        }
        java.util.Set<BlockPos> seen = new java.util.HashSet<>();
        java.util.Deque<BlockPos> open = new java.util.ArrayDeque<>();
        for (BlockPos p : starts) if (!Double.isNaN(floor.applyAsDouble(p)) && seen.add(p)) open.add(p);
        while (!open.isEmpty()) {
            BlockPos a = open.poll();
            double from = floor.applyAsDouble(a);
            for (Direction d : Direction.Plane.HORIZONTAL)
                for (int dy = 1; dy >= -1; dy--) {
                    BlockPos b = a.relative(d).above(dy);
                    if (b.getX() < box[0] || b.getZ() < box[1] || b.getX() > box[2] || b.getZ() > box[3]) continue;
                    double rise = floor.applyAsDouble(b) - from;
                    if (!(Math.abs(rise) <= 1.125) || rise > 0.6 && top.applyAsDouble(a.above(2)) > 0 || rise < -0.6 && top.applyAsDouble(b.above(2)) > 0) continue;
                    if (seen.add(b)) open.add(b);
                }
        }
        java.util.List<BlockPos> lost = new java.util.ArrayList<>(landings);
        lost.removeIf(seen::contains);
        for (Home home : homes.values())
            for (BlockPos bed : home.beds()) {
                BlockPos foot = bed.relative(blocks.get(bed).getValue(net.minecraft.world.level.block.BedBlock.FACING).getOpposite());
                boolean near = false;
                for (Direction d : Direction.Plane.HORIZONTAL) near |= seen.contains(bed.relative(d)) || seen.contains(foot.relative(d));
                if (!near) lost.add(bed);
            }
        return lost;
    }

    /** A hanging sign before the front wall, as the shops have. */
    public Medieval label(int x, int y, String words) {
        sign(x, y, -1, "spruce", words);
        return this;
    }

    /** The inn's name on a sign at each end of its front, w wide. */
    public Medieval innSigns(int w) {
        String name = INNS[noise(origin.getX(), 21, origin.getZ()) % INNS.length];
        sign(1, 2, -1, "spruce", name);
        sign(w - 2, 2, -1, "spruce", name);
        return this;
    }

    /** The town's banners either side of a door in column x. */
    public Medieval banners(int x, int y) {
        for (int bx : new int[] {x - 2, x + 3}) flag(bx, y, -1, "_wall_banner[facing=north]");
        return this;
    }

    /** A piece in a given part (a jointed piece's end or middle, a tall one's upper block), whatever stands there. */
    public Medieval part(int x, int y, int z, String name, net.minecraft.core.Direction facing, int part) {
        set(x, y, z, com.mechanical.capital.CapitalFurniture.of(name, facing, part));
        return this;
    }

    /** A jointed piece n long along x from x,y,z (a bench, a row of pews, an awning), its ends and middles joined. */
    public Medieval run(int x, int y, int z, int n, String name, net.minecraft.core.Direction facing) {
        boolean leftFirst = facing.getClockWise() == net.minecraft.core.Direction.EAST;
        for (int i = 0; i < n; i++) part(x + i, y, z, name, facing, n == 1 ? 0 : i == 0 ? (leftFirst ? 1 : 3) : i == n - 1 ? (leftFirst ? 3 : 1) : 2);
        return this;
    }

    /** One block of the Capital's paving at local 0,-1,0: 0 fan setts, 1 cobbles, 2 flagstones; wear 0 plain, 1 worn, 2 mossy. */
    public Medieval capitalPaving(int kind, int wear) {
        BlockPos p = world(0, -1, 0);
        blocks.remove(p);
        blocks.put(p, com.mechanical.capital.CapitalBlocks.paving(com.mechanical.capital.CapitalBlocks.Paving.values()[kind], wear, p));
        return this;
    }

    /** A market stall of the Capital's street set, 4 long along x, its counter to -z under a striped awning, goods behind it. */
    public Medieval marketStall(int ox, int oz, int seed) {
        var n = net.minecraft.core.Direction.NORTH;
        String[] goods = {"street_barrels", "street_crates", "street_sacks"};
        int keeper = noise(seed, 53, 2) >= 66 ? 2 : 1; // the keeper's cell behind the counter: no goods there, so he stands at it, not behind a crate
        for (int k = 0; k <= 3; k++) {
            part(ox + k, 0, oz, "street_stall_counter", n, noise(seed, 51, k) % 4);
            String g = goods[noise(seed, 52, k) % 3];
            if (k != keeper && noise(seed, 53, k) < 66) part(ox + k, 0, oz + 1, g, n, noise(seed, 54, k) % 3);
        }
        post(ox + keeper, 0, oz + 1, "stallkeeper", n);
        return run(ox, 1, oz, 4, "street_stall_awning", n);
    }

    /** The square's fountain round local 0,0: a kerb of dressed stone, water in it, the carved stem and bowl in the middle. */
    public Medieval fountain() {
        for (int x = -3; x <= 3; x++)
            for (int z = -3; z <= 3; z++) {
                double d = Math.hypot(x, z);
                if (d > 3.3) continue;
                put(x, -1, z, "mechanical:rampart_coping");
                put(x, 0, z, d > 2.4 || d < 0.5 ? "mechanical:rampart_coping" : "water"); // a full kerb: over a slab the water runs out
            }
        part(0, 1, 0, "fountain", net.minecraft.core.Direction.NORTH, 0);
        return part(0, 2, 0, "fountain", net.minecraft.core.Direction.NORTH, 1);
    }

    private BlockState tile(com.mechanical.capital.CapitalBlocks.Tiles t, String facing) {
        return facing == null ? t.full().get().defaultBlockState() : t.stairs().get().defaultBlockState()
                .setValue(net.minecraft.world.level.block.StairBlock.FACING, net.minecraft.core.Direction.byName(facing));
    }

    /**
     * The market hall, an arcade along one side of the square, open all round: stone-footed oak posts every four blocks
     * (none in the middle bay, where the street runs through), braces under the beam, and a tiled roof along the hall.
     * w x 7, front to -z.
     */
    public Medieval marketHall(int w, int seed) {
        int d = 7, mid = w / 2;
        var tiles = com.mechanical.capital.CapitalBlocks.RED_TILES;
        var beamX = com.mechanical.capital.CapitalBlocks.BEAM.get().defaultBlockState().setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, net.minecraft.core.Direction.Axis.X);
        var beamZ = beamX.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, net.minecraft.core.Direction.Axis.Z);
        var beamY = beamX.setValue(net.minecraft.world.level.block.state.properties.BlockStateProperties.AXIS, net.minecraft.core.Direction.Axis.Y);
        for (int x = 0; x < w; x++)
            for (int z = 0; z < d; z++) {
                BlockPos under = world(x, -1, z);
                blocks.put(under, com.mechanical.capital.CapitalBlocks.paving(com.mechanical.capital.CapitalBlocks.Paving.FLAG, noise(x, 3, z) < 25 ? 1 : 0, under));
                boolean post = x % 4 == 0 && x != mid && (z == 0 || z == d - 1);
                if (post) {
                    put(x, 0, z, "mechanical:rampart_coping");
                    for (int y = 1; y <= 3; y++) set(x, y, z, beamY);
                    for (int side = -1; side <= 1; side += 2) // a brace each way along the hall
                        if (x + side >= 0 && x + side < w) put(x + side, 3, z, "spruce_stairs[half=top,facing=" + (side < 0 ? "east" : "west") + "]");
                    put(x, 3, z == 0 ? 1 : d - 2, "spruce_stairs[half=top,facing=" + (z == 0 ? "north" : "south") + "]");
                }
                if (z == 0 || z == d - 1) set(x, 4, z, beamX);
                else if (x % 4 == 0) set(x, 4, z, beamZ); // tie beams across
            }
        for (int x = -1; x <= w; x++) { // the roof, its eaves a block out all round
            for (int i = 0; i <= 3; i++) {
                set(x, 5 + i, -1 + i, tile(tiles, "south"));
                set(x, 5 + i, d - i, tile(tiles, "north"));
            }
            set(x, 8, 3, tile(tiles, null));
            set(x, 9, 3, tiles.slab().get().defaultBlockState());
        }
        for (int x : new int[] {0, w - 1}) // the gables, boarded
            for (int i = 1; i <= 3; i++) for (int z = i; z <= d - 1 - i; z++) put(x, 4 + i, z, "spruce_planks");
        for (int x = 1; x + 3 < w; x += 4) // a stall in every bay but the street's
            if (x + 3 < mid - 2 || x > mid + 2) marketStall(x, 3, seed + x);
        for (int x = 2; x < w - 1; x += 4) if (Math.abs(x - mid) > 2) put(x, 3, 3, "lantern[hanging=true]");
        put(mid, 3, 3, "lantern[hanging=true]");
        return this;
    }

    private static final String ASHLAR = "mechanical:rampart_ashlar_weathered", COPING = "mechanical:rampart_coping", SLATE = "mechanical:royal_slate";
    private static final String[] GLASS = {"light_blue", "yellow", "red", "light_blue", "white", "green"};

    void ashlar(int x, int y, int z) {
        put(x, y, z, y <= 0 ? "mechanical:rampart_ashlar_mossy" : ASHLAR);
    }

    /** Coping stairs under a head: an arch's shoulder, its full side toward {@code facing}. */
    private void shoulder(int x, int y, int z, String facing) {
        put(x, y, z, COPING + "_stairs[half=top,facing=" + facing + "]");
    }

    /** A pointed three-light window in a wall along z (in the face x), its sill at y: stained glass under coping shoulders. */
    private void lancetsZ(int x, int y, int z, int n) {
        String pane = GLASS[noise(x, y, z + n) % GLASS.length] + "_stained_glass_pane[north=true,south=true]";
        for (int dz = -1; dz <= 1; dz++) for (int dy = 0; dy < (dz == 0 ? 3 : 2); dy++) put(x, y + dy, z + dz, pane);
        shoulder(x, y + 2, z - 1, "north");
        shoulder(x, y + 2, z + 1, "south");
        put(x, y - 1, z, COPING);
        put(x, y + 3, z, COPING);
    }

    /**
     * The parish church of the planned town, 17 x 25, in the Capital's ashlar under slate: a west tower with a deep
     * arched doorway, a great window over it, string courses, a louvred belfry, battlements on corbels with pinnacles and
     * a tall spire; a nave with a clerestory over arcades, lean-to aisles with buttresses between pointed windows, and a
     * lower chancel with its east window. Inside: pews, font, lectern, the altar on its step, candles and chandeliers.
     */
    public Medieval parishChurch() {
        BlockPos o = origin;
        Rotation turn = rotation;
        int c = 8, nave0 = 7, nave1 = 19, ch1 = 24;
        var north = net.minecraft.core.Direction.NORTH;
        // floors; round the walls turf, and a paved forecourt before the door
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= ch1; z++) {
                boolean in = x >= 1 && x <= 15 && z >= 1 && (z <= 7 ? Math.abs(x - c) <= 3 : z <= nave1 || Math.abs(x - c) <= 3);
                put(x, -1, z, in ? (x + z) % 2 == 0 ? "polished_andesite" : COPING : z <= 1 || z <= 6 && Math.abs(x - c) <= 5 ? COPING : "grass_block");
            }
        // aisles: outer walls with windows, buttresses outside every pier, lean-to roofs up to the clerestory
        for (int side = -1; side <= 1; side += 2) {
            int wall = c + side * 7, but = c + side * 8;
            String in = side < 0 ? "east" : "west";
            for (int z = nave0; z <= nave1; z++) {
                for (int y = 0; y <= 4; y++) ashlar(wall, y, z);
                for (int i = 0; i <= 2; i++) { // the roof: three courses of slate rising to the nave wall
                    put(wall + -side * i, 5 + i, z, SLATE + "_stairs[facing=" + in + "]");
                    if (z == nave0 || z == nave1) for (int y = 0; y < 5 + i; y++) if (i > 0) ashlar(wall - side * i, y, z);
                }
                if ((z - nave0) % 4 == 0) { // a buttress, stepped back twice
                    for (int y = 0; y <= 3; y++) ashlar(but, y, z);
                    put(but, 4, z, COPING + "_stairs[facing=" + in + "]");
                }
            }
            for (int z = nave0 + 2; z < nave1; z += 4) lancetsZ(wall, 1, z, side);
            // the nave wall: piers and arches below, the clerestory above
            int nw = c + side * 4;
            for (int z = nave0; z <= nave1; z++) {
                boolean pier = (z - nave0) % 4 == 0;
                for (int y = 0; y <= 11; y++) {
                    if (y <= 3 && !pier) continue;
                    if (y == 4 && !pier) put(nw, y, z, COPING);
                    else ashlar(nw, y, z);
                }
                if ((z - nave0) % 4 == 1) shoulder(nw, 3, z, "north");
                if ((z - nave0) % 4 == 3) shoulder(nw, 3, z, "south");
                if ((z - nave0) % 4 == 2) for (int y = 9; y <= 10; y++) put(nw, y, z, "white_stained_glass_pane[north=true,south=true]");
            }
        }
        // the nave's roof and its east gable, the chancel arch through it
        for (int z = nave0; z <= nave1 + 1; z++) {
            for (int i = 0; i <= 4; i++) {
                if (z == nave0 && i >= 2) continue; // the tower stands there
                put(c - 5 + i, 12 + i, z, SLATE + "_stairs[facing=east]");
                put(c + 5 - i, 12 + i, z, SLATE + "_stairs[facing=west]");
            }
            if (z == nave0) continue;
            put(c, 16, z, SLATE);
            put(c, 17, z, SLATE + "_slab");
        }
        for (int x = c - 4; x <= c + 4; x++)
            for (int y = 0; y <= Math.min(15, 16 - Math.abs(x - c)); y++) if (Math.abs(x - c) > 2 || y > 4) ashlar(x, y, nave1);
        shoulder(c - 2, 4, nave1, "west");
        shoulder(c + 2, 4, nave1, "east");
        // the chancel: lower, its side windows and the great east window
        for (int z = nave1 + 1; z <= ch1; z++)
            for (int x = c - 3; x <= c + 3; x++) {
                boolean edge = Math.abs(x - c) == 3 || z == ch1;
                if (edge) for (int y = 0; y <= (z == ch1 ? Math.min(9, 10 - Math.abs(x - c)) : 6); y++) ashlar(x, y, z);
                int i = 3 - Math.abs(x - c);
                if (x == c) {
                    put(x, 10, z, SLATE);
                    put(x, 11, z, SLATE + "_slab");
                } else {
                    put(x, 8 + i, z, SLATE + "_stairs[facing=" + (x < c ? "east" : "west") + "]");
                    if (i == 0) put(x + (x < c ? -1 : 1), 7, z, SLATE + "_stairs[facing=" + (x < c ? "east" : "west") + "]");
                }
            }
        for (int side = -1; side <= 1; side += 2) lancetsZ(c + side * 3, 2, nave1 + 3, side + 5);
        for (int x = c - 1; x <= c + 1; x++) for (int y = 2; y <= (x == c ? 6 : 5); y++) put(x, y, ch1, "light_blue_stained_glass_pane[east=true,west=true]");
        shoulder(c - 1, 5, ch1, "west");
        shoulder(c + 1, 5, ch1, "east");
        for (int x = c - 1; x <= c + 1; x++) put(x, 1, ch1, COPING);
        for (int x : new int[] {c - 4, c + 4}) { // buttresses on the east corners
            for (int y = 0; y <= 3; y++) ashlar(x, y, ch1);
            put(x, 4, ch1, COPING + "_stairs[facing=" + (x < c ? "east" : "west") + "]");
        }
        // the tower, seven square
        int top = 24;
        for (int y = 0; y <= top; y++)
            for (int x = c - 3; x <= c + 3; x++)
                for (int z = 1; z <= 7; z++) {
                    boolean edge = Math.abs(x - c) == 3 || z == 1 || z == 7;
                    if (!edge) continue;
                    if (y == 6 || y == 16) put(x, y, z, COPING); // string courses
                    else ashlar(x, y, z);
                }
        for (int x : new int[] {c - 4, c + 4}) // clasping buttresses on the west corners, stepped
            for (int z : new int[] {1, 2}) {
                for (int y = 0; y <= (z == 1 ? 11 : 7); y++) ashlar(x, y, z);
                put(x, z == 1 ? 12 : 8, z, COPING + "_stairs[facing=" + (x < c ? "east" : "west") + "]");
            }
        for (int x : new int[] {c - 3, c + 3}) {
            for (int y = 0; y <= 9; y++) ashlar(x, y, 0);
            put(x, 10, 0, COPING + "_stairs[facing=south]");
        }
        for (int x = c - 1; x <= c + 1; x++) { // the west doorway, and the arch into the nave
            for (int y = 0; y <= 3; y++) {
                put(x, y, 1, "air");
                put(x, y, 7, "air");
            }
            put(x, 4, 1, COPING);
            put(x, -1, 0, COPING);
        }
        for (int z : new int[] {1, 7}) {
            shoulder(c - 1, 3, z, "west");
            shoulder(c + 1, 3, z, "east");
        }
        put(c, 4, 7, "air");
        for (int x = c - 1; x <= c + 1; x++) for (int y = 8; y <= (x == c ? 12 : 11); y++) put(x, y, 1, "yellow_stained_glass_pane[east=true,west=true]"); // the west window
        shoulder(c - 1, 11, 1, "west");
        shoulder(c + 1, 11, 1, "east");
        for (int x = c - 1; x <= c + 1; x++) put(x, 7, 1, COPING);
        for (int x = c - 2; x <= c + 2; x++) for (int z = 2; z <= 6; z++) put(x, 17, z, "spruce_planks"); // the ringing floor
        for (int y = 18; y <= 21; y++) // the belfry: louvred openings on all four sides
            for (int k = -1; k <= 1; k++) {
                boolean head = y == 21;
                for (int z : new int[] {1, 7}) put(c + k, y, z, head ? k == 0 ? "air" : COPING + "_stairs[half=top,facing=" + (k < 0 ? "west" : "east") + "]"
                        : "spruce_trapdoor[open=true,facing=" + (z == 1 ? "south" : "north") + "]");
                for (int x : new int[] {c - 3, c + 3}) put(x, y, 4 + k, head ? k == 0 ? "air" : COPING + "_stairs[half=top,facing=" + (k < 0 ? "north" : "south") + "]"
                        : "spruce_trapdoor[open=true,facing=" + (x < c ? "east" : "west") + "]");
            }
        put(c, 21, 4, "dark_oak_planks");
        put(c, 20, 4, "bell[attachment=ceiling,facing=north]");
        for (int x = c - 4; x <= c + 4; x++) // the parapet out on corbels, merlons and a pinnacle on each corner
            for (int z = 0; z <= 8; z++) {
                boolean rim = Math.abs(x - c) == 4 || z == 0 || z == 8, corner = Math.abs(x - c) == 4 && (z == 0 || z == 8);
                if (!rim) {
                    put(x, top, z, SLATE);
                    continue;
                }
                String f = x == c - 4 ? "east" : x == c + 4 ? "west" : z == 0 ? "south" : "north";
                put(x, top, z, COPING + "_stairs[half=top,facing=" + f + "]");
                put(x, top + 1, z, COPING);
                if (corner) {
                    put(x, top + 2, z, COPING);
                    put(x, top + 3, z, "stone_brick_wall[up=true]");
                    put(x, top + 4, z, "stone_brick_wall[up=true]");
                } else if ((x + z) % 2 == 0) put(x, top + 2, z, COPING + "_slab");
            }
        // inside: pews either side of the aisle, the font under the tower, the altar on its step
        for (int z = 9; z <= 17; z += 2) {
            run(c - 3, 0, z, 3, "pew", net.minecraft.core.Direction.SOUTH);
            run(c + 1, 0, z, 3, "pew", net.minecraft.core.Direction.SOUTH);
        }
        part(c - 2, 0, 3, "font", north, 0);
        for (int x = c - 2; x <= c + 2; x++) for (int z = 22; z <= 23; z++) put(x, 0, z, z == 22 ? COPING + "_slab" : COPING);
        run(c - 1, 1, 23, 3, "altar", north);
        part(c - 2, 0, 21, "lectern", north, 0);
        put(c + 2, 0, 21, "brewing_stand"); // the priest's work
        post(c - 2, 0, 20, "priest", net.minecraft.core.Direction.SOUTH); // at the lectern, facing the altar
        for (int x : new int[] {c - 2, c + 2}) part(x, 1, 23, "candelabra", north, 0);
        for (int z : new int[] {11, 16}) {
            for (int y = 12; y <= 15; y++) put(c, y, z, "iron_chain");
            part(c, 11, z, "chandelier", north, 0);
        }
        for (int side = -1; side <= 1; side += 2) for (int z = 9; z <= 17; z += 4) put(c + side * 6, 5, z, "lantern[hanging=true]");
        // the spire: slate, eight sided, tapering to its vane
        at(o.offset(new BlockPos(c, 0, 4).rotate(turn)), turn);
        int y = top + 1;
        boolean dome = style == Style.DESERT; // the desert's: a whitewashed dome, not a slate spire
        String tile = dome ? "smooth_sandstone" : SLATE;
        for (int i = 0; dome ? i < 6 : 3.2 - 0.2 * i > 0.5; i++, y++) {
            int level = y;
            double radius = dome ? 3.5 * Math.sqrt(1 - i * i / 40.0) : 3.2 - 0.2 * i;
            ring(radius, 1.2, (x, z) -> put(x, level, z, tile + "_stairs[facing=" + inward(x, z) + "]"));
            ring(radius - 1.0, 1.0, (x, z) -> put(x, level, z, tile));
        }
        put(0, y, 0, dome ? "chiseled_sandstone" : SLATE);
        put(0, y + 1, 0, "iron_bars");
        put(0, y + 2, 0, "lightning_rod");
        return at(o, turn);
    }

    /** Set while a village's household is furnished: its work block is the farmer's, whatever the draw. */
    private boolean farm;

    private String job(int seed) {
        return farm ? "composter" : JOBS[noise(seed, 18, 0) % JOBS.length];
    }

    /** A village's trades past its farmers': more hands for the fields, and the shepherd, butcher, fletcher and tanner. */
    private static final String[] RURAL = {"composter", "composter", "composter", "loom[facing=north]", "smoker[facing=north]", "fletching_table", "cauldron"};

    /** The work block of a house's i-th worker: the head's trade first, then any of the town's (a village's: mostly farming). */
    private String job(int seed, int i) {
        return i == 0 ? job(seed) : farm ? RURAL[noise(seed, 62, i) % RURAL.length] : JOBS[noise(seed, 62, i) % JOBS.length];
    }

    /** Work owed to the beds furnished so far: dealt out a whole worker at a time, so the town's share comes out even, not by luck. */
    private double owed = 0.5;

    /**
     * How many of a house's n beds have a worker. In a town the head of the house always, and two in five of the others; in
     * a village (mostly cottages of one or two) four beds in five. With the children (who have no work) that makes about
     * three grown-ups in four at work in a town, four in five in a village.
     */
    private int workers(int n, int seed) {
        int k = farm ? 0 : Math.min(n, 1);
        for (int i = farm ? 0 : 1; i < n; i++) {
            owed += farm ? 0.8 : 0.4;
            if (owed >= 1) {
                owed--;
                k++;
            }
        }
        return k;
    }

    /** Work blocks on the first free ground-floor cells (x, z) of {@code cells}, none just inside the door, till the house has {@code want}. */
    private void workshops(int want, int seed, int doorX, int[][] cells) {
        for (int[] c : cells) {
            int i = home().work().size();
            if (i >= want) return;
            if (c[1] <= 1 && Math.abs(fx(c[0]) - doorX) <= 1 || !open(c[0], 0, c[1])) continue;
            put(fx(c[0]), 0, c[1], job(seed, i));
            home().work().add(world(fx(c[0]), 0, c[1]));
            jobs++;
        }
    }

    /** The household of a kit house; {@code farm}: a village's, its head a farmer, since the village lives off its fields. */
    public Medieval household(com.mechanical.capital.CapitalKit.Spec k, int beds, int seed, boolean work, boolean farm) {
        this.farm = farm;
        household(k.w(), k.d(), beds, seed, work, com.mechanical.capital.CapitalKit.doorX(k));
        this.farm = false;
        return this;
    }
}
