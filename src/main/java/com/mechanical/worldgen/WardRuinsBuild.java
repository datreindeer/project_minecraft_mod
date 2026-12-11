package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Set;

import com.mechanical.Mechanical;
import com.mechanical.RockBlock;
import com.mechanical.SootBlock;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LanternBlock;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.Mirror;
import net.minecraft.world.level.block.MultifaceBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.Rotation;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.SnowLayerBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * Builds the Wardens' sites ({@link WardRuins}) on generated ground. Each is drawn in local coordinates: u across (east in
 * the drawing), v from front (north, negative) to back, y 0 the floor one stands on; the drawing is turned to face the
 * site's front and mirrored by its seed. The ground under the ruin is made level and eased back into the land round it
 * (no banks), trees on the site are felled whole, walls stand on footings, and everything that fell lies on the ground it
 * fell on: walls broken down unevenly, one run of each tumbled outward in a line, heaps at their feet, the wood growing back.
 */
public final class WardRuinsBuild {
    /** What was built: the middle (at the floor) and the Ashford Chests. */
    public record Built(BlockPos centre, List<BlockPos> chests) {}

    static Built build(ServerLevel level, WardRuins.Site s) {
        Draw d = new Draw(level, s);
        switch (s.kind()) {
            case BARRACKS -> d.barracks();
            case LODGE -> d.lodge();
            case GRAVEYARD -> d.graveyard();
        }
        d.settle();
        d.easeMargin();
        return new Built(d.origin, d.chests);
    }

    /** Masonry for one block of wall. */
    private interface Mason {
        BlockState at(int u, int y, int v);
    }

    /** A rectangular room: walls on its edge u0..u1, v0..v1, {@code wall} high when whole; the height each wall cell kept. */
    private static final class Room {
        final int u0, v0, u1, v1, wall;
        final int[][] h;

        Room(int u0, int v0, int u1, int v1, int wall) {
            this.u0 = u0;
            this.v0 = v0;
            this.u1 = u1;
            this.v1 = v1;
            this.wall = wall;
            h = new int[u1 - u0 + 1][v1 - v0 + 1];
        }

        boolean edge(int u, int v) {
            return u >= u0 && u <= u1 && v >= v0 && v <= v1 && (u == u0 || u == u1 || v == v0 || v == v1);
        }

        boolean corner(int u, int v) {
            return (u == u0 || u == u1) && (v == v0 || v == v1);
        }

        boolean in(int u, int v) {
            return u > u0 && u < u1 && v > v0 && v < v1;
        }

        /** 0 north, 1 east, 2 south, 3 west (a corner counts as its north or south side). */
        int side(int u, int v) {
            return v == v0 ? 0 : v == v1 ? 2 : u == u1 ? 1 : 3;
        }

        int height(int u, int v) {
            return edge(u, v) ? h[u - u0][v - v0] : 0;
        }
    }

    private static final int[] DU = {0, 1, 0, -1}, DV = {-1, 0, 1, 0};
    private static final Direction[] OUT = {Direction.NORTH, Direction.EAST, Direction.SOUTH, Direction.WEST};

    private static final class Draw {
        final ServerLevel level;
        final WardRuins.Site site;
        final BlockPos origin;
        final Rotation turn;
        final boolean flip;
        final long seed;
        final RandomSource r;
        final List<BlockPos> chests = new ArrayList<>();
        /** Cells (u, v) with something standing on the floor, which plants keep off. */
        final Set<Long> taken = new HashSet<>();
        final int reach;
        /** The levelled floor u0, v0, u1, v1 and its eased margin (ground), for easeMargin. */
        int[] pad;

        Draw(ServerLevel level, WardRuins.Site site) {
            this.level = level;
            this.site = site;
            seed = site.seed();
            r = RandomSource.create(seed);
            flip = (seed >>> 17 & 1) == 1;
            turn = AshfordHouse.turn(site.front());
            reach = site.kind().r;
            // the floor at the median ground of the site (trees do not count)
            List<Integer> hs = new ArrayList<>();
            for (int dx = -reach + 3; dx <= reach - 3; dx += 3)
                for (int dz = -reach + 3; dz <= reach - 3; dz += 3) hs.add(Waystones.ground(level, site.x() + dx, site.z() + dz).getY());
            Collections.sort(hs);
            origin = new BlockPos(site.x(), hs.get(hs.size() / 2), site.z());
            Lindholt.fellTrees(level, origin, reach + 2, 6, 40, RandomSource.create(seed ^ 0x7EE5L), reach - 2);
        }

        // ---------------------------------------------------------------- placing

        BlockPos at(int u, int y, int v) {
            return origin.offset(new BlockPos(flip ? -u : u, y, v).rotate(turn));
        }

        BlockState orient(BlockState s) {
            return (flip ? s.mirror(Mirror.FRONT_BACK) : s).rotate(turn);
        }

        void set(int u, int y, int v, BlockState s) {
            level.setBlock(at(u, y, v), orient(s), Block.UPDATE_CLIENTS);
        }

        void set(int u, int y, int v, Block b) {
            set(u, y, v, b.defaultBlockState());
        }

        BlockState get(int u, int y, int v) {
            return level.getBlockState(at(u, y, v));
        }

        boolean air(int u, int y, int v) {
            return get(u, y, v).isAir();
        }

        boolean open(int u, int y, int v) {
            BlockState s = get(u, y, v);
            return s.isAir() || s.canBeReplaced() && s.getFluidState().isEmpty();
        }

        boolean sturdy(int u, int y, int v) {
            BlockPos p = at(u, y, v);
            return level.getBlockState(p).isFaceSturdy(level, p, Direction.UP);
        }

        boolean full(int u, int y, int v) {
            BlockPos p = at(u, y, v);
            return level.getBlockState(p).isCollisionShapeFullBlock(level, p);
        }

        double h(int u, int v, int salt) {
            long x = seed * 0x9E3779B97F4A7C15L + u * 0xBF58476D1CE4E5B9L + v * 0x94D049BB133111EBL + salt * 0x2545F4914F6CDD1DL;
            return (Trails.mix(x) >>> 11) * 0x1.0p-53;
        }

        void take(int u, int v) {
            taken.add((long) u << 32 | (v & 0xFFFFFFFFL));
        }

        boolean taken(int u, int v) {
            return taken.contains((long) u << 32 | (v & 0xFFFFFFFFL));
        }

        /** The first free block over the ground at u, v, relative to the floor (ground as Waystones sees it). */
        int ground(int u, int v) {
            return Waystones.ground(level, at(u, 0, v).getX(), at(u, 0, v).getZ()).getY() - origin.getY();
        }

        /** Where something lying on the ground at u, v goes: its first open block over a sturdy top within 3 of the floor; MIN_VALUE if none. */
        int top(int u, int v) {
            for (int y = 4; y >= -3; y--)
                if (open(u, y, v) && !open(u, y - 1, v)) return sturdy(u, y - 1, v) && get(u, y, v).getFluidState().isEmpty() ? y : Integer.MIN_VALUE;
            return Integer.MIN_VALUE;
        }

        /** Lays s on the ground at u, v. */
        boolean lay(int u, int v, BlockState s) {
            int y = top(u, v);
            if (y == Integer.MIN_VALUE) return false;
            set(u, y, v, s);
            return true;
        }

        BlockState slab(Block b) {
            return b.defaultBlockState().setValue(SlabBlock.TYPE, SlabType.BOTTOM);
        }

        BlockState stair(Block b, Direction facing, boolean top) {
            return b.defaultBlockState().setValue(StairBlock.FACING, facing).setValue(StairBlock.HALF, top ? Half.TOP : Half.BOTTOM);
        }

        BlockState log(Block b, Direction.Axis axis) {
            return b.defaultBlockState().setValue(RotatedPillarBlock.AXIS, axis);
        }

        void rock(int u, int v) {
            Block loose = h(u, v, 78) < 0.7 ? Mechanical.LOOSE_STONE.get() : looseAndesite();
            lay(u, v, loose.defaultBlockState().setValue(RockBlock.SIZE, 1 + (int) (h(u, v, 79) * 3)));
        }

        static Block looseAndesite() {
            return net.minecraft.core.registries.BuiltInRegistries.BLOCK.getValue(net.minecraft.resources.Identifier.fromNamespaceAndPath(Mechanical.MODID, "loose_andesite"));
        }

        /** A face block (vine, soot, lichen) in the open block u, y, v stuck to the side towards {@code to} (drawing directions). */
        void face(int u, int y, int v, Block block, Direction to) {
            if (!air(u, y, v) || !full(u + to.getStepX(), y, v + to.getStepZ())) return;
            BlockState s = block.defaultBlockState();
            s = block instanceof VineBlock ? s.setValue(VineBlock.getPropertyForFace(to), true) : s.setValue(MultifaceBlock.getFaceProperty(to), true);
            if (block instanceof SootBlock) s = s.setValue(SootBlock.STAGE, 2 + r.nextInt(2));
            set(u, y, v, s);
        }

        // ---------------------------------------------------------------- the ground

        /**
         * The floor at y 0 over u0..u1, v0..v1, and over m blocks round it the land eased back: each ring out may differ
         * from the floor by one more block, cut or filled to grass, so the site sits in the land without banks or steps.
         * The margin widens (up to 16) until its outer ring meets the land as it is, so no bank is left at its rim on a slope.
         */
        void ground(int u0, int v0, int u1, int v1, int m) {
            while (m < 16 && !meets(u0, v0, u1, v1, m)) m++;
            pad = new int[] {u0, v0, u1, v1, m};
            for (int u = u0 - m; u <= u1 + m; u++)
                for (int v = v0 - m; v <= v1 + m; v++) {
                    int out = Math.max(Math.max(u0 - u, u - u1), Math.max(v0 - v, v - v1));
                    int hi = Math.max(0, out), lo = -Math.max(0, out);
                    int g = ground(u, v);
                    if (g > hi) {
                        for (int y = hi; y < g + 2; y++) if (!air(u, y, v)) set(u, y, v, Blocks.AIR);
                        BlockState under = get(u, hi - 1, v);
                        if (under.is(BlockTags.DIRT) || under.is(BlockTags.BASE_STONE_OVERWORLD)) set(u, hi - 1, v, Blocks.GRASS_BLOCK);
                    } else if (g < lo) {
                        for (int y = g - 1; y < lo - 1; y++) set(u, y, v, Blocks.DIRT);
                        set(u, lo - 1, v, Blocks.GRASS_BLOCK);
                        for (int y = lo; y < lo + 3; y++) if (!air(u, y, v) && get(u, y, v).canBeReplaced()) set(u, y, v, Blocks.AIR);
                    }
                    if (out <= 0) for (int y = 0; y < 12; y++) if (!air(u, y, v)) set(u, y, v, Blocks.AIR);
                }
        }

        /** Whether the land on ring m round the floor lies within m of it (the ring is left as it is). */
        boolean meets(int u0, int v0, int u1, int v1, int m) {
            for (int u = u0 - m; u <= u1 + m; u++)
                for (int v = v0 - m; v <= v1 + m; v++)
                    if ((u == u0 - m || u == u1 + m || v == v0 - m || v == v1 + m) && Math.abs(ground(u, v)) > m) return false;
            return true;
        }

        /** The eased margin's one-block steps get Grass Stairs and Slabs (Highwatch.easeSteps), once all is built. */
        void easeMargin() {
            if (pad == null) return;
            int u0 = pad[0], v0 = pad[1], u1 = pad[2], v1 = pad[3], m = pad[4];
            BlockPos a = at(u0 - m, 0, v0 - m), b = at(u1 + m, 0, v1 + m);
            Highwatch.easeSteps(level, Math.min(a.getX(), b.getX()), Math.min(a.getZ(), b.getZ()), Math.max(a.getX(), b.getX()), Math.max(a.getZ(), b.getZ()),
                    (x, z) -> {
                        // back into the drawing's u, v (at() turns and mirrors about the origin)
                        BlockPos l = new BlockPos(x - origin.getX(), 0, z - origin.getZ()).rotate(turn.getRotated(turn).getRotated(turn));
                        int u = flip ? -l.getX() : l.getX(), v = l.getZ();
                        int out = Math.max(Math.max(u0 - u, u - u1), Math.max(v0 - v, v - v1));
                        return out <= 0 || taken(u, v);
                    });
        }

        // ---------------------------------------------------------------- walls

        /** Fieldstone (the barracks): mossy low and on the north, cobble, andesite and stone, dressed quoins. */
        BlockState field(int u, int y, int v, boolean quoin) {
            double n = h(u, v, 31 + y);
            if (quoin) return (y % 2 == 0 ? Blocks.STONE_BRICKS : n < 0.5 ? Blocks.CRACKED_STONE_BRICKS : Blocks.MOSSY_STONE_BRICKS).defaultBlockState();
            double moss = y <= 0 ? 0.42 : y == 1 ? 0.24 : 0.1;
            if (n < moss) return Blocks.MOSSY_COBBLESTONE.defaultBlockState();
            double k = (n - moss) / (1 - moss);
            return (k < 0.5 ? Blocks.COBBLESTONE : k < 0.72 ? Blocks.ANDESITE : k < 0.9 ? Blocks.STONE : Blocks.TUFF).defaultBlockState();
        }

        /** Dressed stone (the lodge, as the wall itself): stone bricks, cracked and mossy, a patch of cobble mending. */
        BlockState ashlar(int u, int y, int v) {
            double n = h(u, v, 231 + y), m = h(u / 3, v / 3, 232);
            double moss = y <= 0 ? 0.36 : y <= 2 ? 0.2 : 0.08;
            if (n < moss) return Blocks.MOSSY_STONE_BRICKS.defaultBlockState();
            if (m < 0.12) return (n < 0.6 ? Blocks.COBBLESTONE : Blocks.MOSSY_COBBLESTONE).defaultBlockState();
            return (n < moss + 0.24 ? Blocks.CRACKED_STONE_BRICKS : Blocks.STONE_BRICKS).defaultBlockState();
        }

        /**
         * The walls of a room, broken: each cell keeps a ragged height ({@code keep} scales how much stands), corners the most;
         * on side {@code fall} a run tumbled outward and lies in a line on the ground; doors are gaps between jambs. What came
         * down lies at the wall's foot.
         */
        void walls(Room rm, Mason mason, double keep, int fall, int door, int doorAt, int doorW) {
            int len = fall % 2 == 0 ? rm.u1 - rm.u0 + 1 : rm.v1 - rm.v0 + 1;
            int fl = Math.min(len - 3, 4 + r.nextInt(3)), f0 = 1 + r.nextInt(Math.max(1, len - 2 - fl));
            for (int u = rm.u0; u <= rm.u1; u++)
                for (int v = rm.v0; v <= rm.v1; v++) {
                    if (!rm.edge(u, v)) continue;
                    int sd = rm.side(u, v), along = sd % 2 == 0 ? u - rm.u0 : v - rm.v0;
                    double n = h(u / 2, v / 2, 7) * 0.55 + h(u, v, 8) * 0.45;
                    int t = n < 0.12 ? 0 : 1 + (int) Math.round(n * n * (rm.wall - 1) * 1.6 * keep);
                    if (rm.corner(u, v)) t = Math.max(t, rm.wall - (h(u, v, 9) < 0.5 ? 1 : 0) - (keep < 0.6 ? 1 : 0));
                    t = Math.min(t, rm.wall);
                    boolean fallen = fall >= 0 && sd == fall && !rm.corner(u, v) && along >= f0 && along < f0 + fl;
                    if (fallen) t = h(u, v, 10) < 0.5 ? 0 : 1;
                    int dAlong = door == 1 || door == 3 ? v : u;
                    boolean isDoor = door >= 0 && rm.side(u, v) == door && !rm.corner(u, v) && dAlong >= doorAt && dAlong < doorAt + doorW;
                    boolean jamb = door >= 0 && rm.side(u, v) == door && (dAlong == doorAt - 1 || dAlong == doorAt + doorW);
                    if (isDoor) t = 0;
                    if (jamb) t = Math.max(t, Math.min(rm.wall, 2));
                    rm.h[u - rm.u0][v - rm.v0] = t;
                    set(u, -1, v, isDoor ? Blocks.COARSE_DIRT.defaultBlockState() : Blocks.COBBLESTONE.defaultBlockState());
                    for (int y = 0; y < t; y++) set(u, y, v, mason.at(u, y, v));
                    if (t > 0 && t < rm.wall && !jamb && h(u, v, 11) < 0.35) {
                        boolean dressed = get(u, t - 1, v).is(BlockTags.STONE_BRICKS);
                        set(u, t, v, slab(h(u, v, 12) < 0.5 ? dressed ? Blocks.STONE_BRICK_SLAB : Blocks.COBBLESTONE_SLAB
                                : dressed ? Blocks.MOSSY_STONE_BRICK_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB));
                    }
                    int lost = rm.wall - t;
                    if (!rm.corner(u, v) && !isDoor && lost >= 2) spill(u, v, sd, lost, fallen, mason);
                }
        }

        /** The stones a wall cell lost, lying out from it: a heap at its foot, or the run that fell laid flat further out. */
        void spill(int u, int v, int sd, int lost, boolean flat, Mason mason) {
            int reach = flat ? Math.min(lost, 5) : 1 + Math.min(lost / 3, 2);
            for (int k = 1; k <= reach; k++) {
                int ou = u + DU[sd] * k, ov = v + DV[sd] * k;
                double n = h(ou, ov, 310 + k);
                if (n > (flat ? 0.88 : 0.75 - k * 0.15)) continue;
                if (flat || n < 0.35) {
                    BlockState b = n < 0.12 ? Blocks.MOSSY_COBBLESTONE.defaultBlockState() : mason.at(u, k, v);
                    if (lay(ou, ov, b) && h(ou, ov, 315) < 0.25) lay(ou, ov, Blocks.MOSS_CARPET.defaultBlockState());
                } else if (n < 0.55) lay(ou, ov, slab(n < 0.45 ? Blocks.COBBLESTONE_SLAB : Blocks.MOSSY_COBBLESTONE_SLAB));
                else rock(ou, ov);
            }
        }

        // ---------------------------------------------------------------- floors, furniture, the wood coming back

        /** A floor of trodden earth, grass and moss in the room's inside (barracks, huts). */
        void earthFloor(Room rm, double grass) {
            for (int u = rm.u0 + 1; u < rm.u1; u++)
                for (int v = rm.v0 + 1; v < rm.v1; v++) {
                    double n = h(u / 2, v / 2, 80) * 0.5 + h(u, v, 81) * 0.5;
                    Block b = n < grass ? Blocks.GRASS_BLOCK : n < grass + 0.12 ? Blocks.MOSS_BLOCK : n < grass + 0.32 ? Blocks.ROOTED_DIRT : Blocks.COARSE_DIRT;
                    set(u, -1, v, b);
                }
        }

        /** Old flagstones: dressed stone, cracked and mossy, grass come up in the joints. */
        void flagFloor(Room rm) {
            for (int u = rm.u0 + 1; u < rm.u1; u++)
                for (int v = rm.v0 + 1; v < rm.v1; v++) {
                    double n = h(u, v, 82), m = h(u / 2, v / 3, 83);
                    Block b = m < 0.22 || n < 0.14 ? Blocks.GRASS_BLOCK : n < 0.45 ? Blocks.STONE_BRICKS : n < 0.62 ? Blocks.CRACKED_STONE_BRICKS
                            : n < 0.76 ? Blocks.MOSSY_STONE_BRICKS : n < 0.88 ? Blocks.POLISHED_ANDESITE : Blocks.COBBLESTONE;
                    set(u, -1, v, b);
                }
        }

        /** A cot of two Rotted Bed Frame ends, its head at u, v pointing {@code head} (drawing). */
        void bed(int u, int v, Direction head, boolean foot) {
            if (!open(u, 0, v)) return;
            set(u, 0, v, WardRuins.BED_FRAME.get().defaultBlockState().setValue(WardRuins.Frame.FACING, head).setValue(WardRuins.Frame.HEAD, true));
            take(u, v);
            int fu = u - head.getStepX(), fv = v - head.getStepZ();
            if (foot && open(fu, 0, fv)) {
                set(fu, 0, fv, WardRuins.BED_FRAME.get().defaultBlockState().setValue(WardRuins.Frame.FACING, head).setValue(WardRuins.Frame.HEAD, false));
                take(fu, fv);
            }
        }

        /** A personal Ashford Chest facing {@code face}. Its first look per player also rolls a Weathered Letter / insignia (AshfordChest.Entity#contents, WardMemories.stock). */
        void chest(int u, int v, Direction face) {
            set(u, 0, v, Ashford.ASHFORD_CHEST.get().defaultBlockState().setValue(AshfordChest.FACING, face));
            take(u, v);
            chests.add(at(u, 0, v));
        }

        void lantern(int u, int v) {
            if (open(u, 0, v) && sturdy(u, -1, v)) {
                set(u, 0, v, WardensFinds.RUSTED_LANTERN.get().defaultBlockState().setValue(LanternBlock.HANGING, false));
                take(u, v);
            }
        }

        /** A beam of the fallen roof lying across the floor from u0, v0, {@code len} long along {@code dir}, moss on it here and there. */
        void beam(int u0, int v0, Direction dir, int len) {
            for (int k = 0; k < len; k++) {
                int u = u0 + dir.getStepX() * k, v = v0 + dir.getStepZ() * k;
                if (taken(u, v) || !open(u, 0, v)) break;
                set(u, 0, v, log(Blocks.STRIPPED_SPRUCE_LOG, dir.getAxis()));
                take(u, v);
                if (h(u, v, 88) < 0.3) set(u, 1, v, Blocks.MOSS_CARPET);
            }
        }

        /** Plants on the open ground of u0..u1, v0..v1 (grass, ferns, a bush, flowers now and then), where nothing stands. */
        void plants(int u0, int v0, int u1, int v1, double thick) {
            for (int u = u0; u <= u1; u++)
                for (int v = v0; v <= v1; v++) {
                    if (taken(u, v)) continue;
                    int y = top(u, v);
                    if (y == Integer.MIN_VALUE || !air(u, y, v)) continue;
                    BlockState under = get(u, y - 1, v);
                    double n = h(u, v, 91);
                    if (n > thick) continue;
                    if (under.is(Blocks.GRASS_BLOCK) || under.is(Blocks.MOSS_BLOCK)) {
                        double k = n / thick;
                        Block p = k < 0.5 ? Blocks.SHORT_GRASS : k < 0.7 ? Blocks.FERN : k < 0.8 ? Blocks.BUSH : k < 0.86 ? Blocks.MOSS_CARPET
                                : k < 0.9 ? Blocks.LILY_OF_THE_VALLEY : k < 0.95 ? Blocks.BROWN_MUSHROOM : Blocks.SHORT_GRASS;
                        set(u, y, v, p);
                    } else if (full(u, y - 1, v) && n < thick * 0.3) set(u, y, v, Blocks.MOSS_CARPET);
                }
        }

        /** Vines down the outside of a room's walls, moss on the wall heads, lichen here and there. */
        void overgrow(Room rm) {
            for (int u = rm.u0; u <= rm.u1; u++)
                for (int v = rm.v0; v <= rm.v1; v++) {
                    if (!rm.edge(u, v)) continue;
                    int t = rm.height(u, v);
                    for (int sd = 0; sd < 4; sd++) {
                        int ou = u + DU[sd], ov = v + DV[sd];
                        if (rm.edge(ou, ov) || rm.in(ou, ov) || t < 2 || h(u * 4 + sd, v, 93) > 0.4) continue;
                        int hang = 1 + (int) (h(u, v, 94 + sd) * (t - 1));
                        for (int y = t - 1; y >= t - hang && y >= 1; y--) face(ou, y, ov, Blocks.VINE, OUT[sd].getOpposite());
                    }
                    int y = 0;
                    while (y < rm.wall + 8 && !air(u, y, v)) y++;
                    double n = h(u, v, 95);
                    if (y > 0 && n < 0.45 && sturdy(u, y - 1, v)) set(u, y, v, Blocks.MOSS_CARPET);
                    else if (n > 0.9 && t > 1)
                        for (int sd = 0; sd < 4; sd++) {
                            int ou = u + DU[sd], ov = v + DV[sd];
                            if (!rm.edge(ou, ov) && !rm.in(ou, ov)) {
                                face(ou, t - 1, ov, WardensFinds.LICHEN.get(), OUT[sd].getOpposite());
                                break;
                            }
                        }
                }
        }

        /** A tree grown up since the wardens left: trunk from the floor, a round crown over the walls. */
        void tree(int u, int v, boolean birch, int tall) {
            if (taken(u, v) || !open(u, 0, v) || !open(u, 1, v)) return;
            BlockState log = (birch ? Blocks.BIRCH_LOG : Blocks.OAK_LOG).defaultBlockState();
            BlockState leaves = (birch ? Blocks.BIRCH_LEAVES : Blocks.OAK_LEAVES).defaultBlockState().setValue(LeavesBlock.PERSISTENT, true);
            set(u, -1, v, Blocks.DIRT);
            int top = tall;
            for (int y = 0; y < tall; y++) {
                if (y > 0 && !open(u, y, v)) {
                    top = y;
                    break;
                }
                set(u, y, v, log);
            }
            int rad = tall >= 8 ? 3 : 2;
            for (int y = top - 3; y <= top + 1; y++) {
                int rr = y == top + 1 ? 1 : y == top - 3 ? rad - 1 : rad;
                for (int du = -rr; du <= rr; du++)
                    for (int dv = -rr; dv <= rr; dv++) {
                        if (du == 0 && dv == 0 && y < top) continue;
                        if (du * du + dv * dv > rr * rr + 1 || du * du + dv * dv > rr * rr - 1 && h(u + du, v + dv, 96 + y) < 0.4) continue;
                        if (air(u + du, y, v + dv)) set(u + du, y, v + dv, leaves);
                    }
            }
            take(u, v);
        }

        /** Shapes that join neighbours (walls, stairs, vines) worked out now everything stands; plants with nothing under them go. */
        void settle() {
            int R = reach + 4;
            BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
            for (int u = -R; u <= R; u++)
                for (int v = -R; v <= R; v++)
                    for (int y = -2; y < 16; y++) {
                        p.set(at(u, y, v));
                        BlockState s = level.getBlockState(p);
                        if (s.isAir()) continue;
                        BlockState n = Block.updateFromNeighbourShapes(s, level, p);
                        if (n != s) level.setBlock(p, n, Block.UPDATE_CLIENTS);
                    }
        }

        // ================================================================ Wardens' Barracks

        /**
         * Two guard huts by a yard, a little inside the wall's tower: a long bunkhouse (cots down one wall, a weapon rack by
         * the door, the hearth at the far end full of ash under the stump of its chimney, a chest, a roof beam across the
         * floor; one long wall fallen out flat) and a small hut razed to its footings with a birch grown in it. A broken
         * yard wall joins them. The door faces the way in from the wall.
         */
        void barracks() {
            Room bunk = new Room(-3, -6, 3, 5, 3), hut = new Room(6, -3, 10, 1, 2);
            ground(-3, -6, 10, 5, 5);
            earthFloor(bunk, 0.3);
            earthFloor(hut, 0.62);
            for (int u = 4; u <= 5; u++) for (int v = -3; v <= 4; v++) set(u, -1, v, h(u, v, 84) < 0.5 ? Blocks.COARSE_DIRT : Blocks.GRASS_BLOCK); // the yard
            Mason fieldstone = (u, y, v) -> field(u, y, v, bunk.corner(u, v) || hut.corner(u, v));
            walls(bunk, fieldstone, 1.0, 1, 0, 0, 1);
            walls(hut, fieldstone, 0.5, 2, 3, -1, 1);
            // the hearth at the far end: cheeks, a lintel, the chimney stump over it, ash in it, soot up its back
            for (int u = -1; u <= 1; u++) {
                int stack = u == 0 ? 5 : u < 0 ? 4 : 3;
                for (int y = 0; y < stack; y++) set(u, y, 5, (h(u, 5, 140 + y) < 0.5 ? Blocks.COBBLESTONE : Blocks.STONE_BRICKS).defaultBlockState());
                bunk.h[u + 3][11] = stack;
            }
            set(-1, 0, 4, Blocks.COBBLESTONE);
            set(1, 0, 4, Blocks.MOSSY_COBBLESTONE);
            set(-1, 1, 4, slab(Blocks.STONE_BRICK_SLAB));
            set(1, 1, 4, Blocks.COBBLESTONE_WALL);
            set(0, -1, 4, ScorchedBarrens.WOOD_ASH.get());
            set(0, 0, 4, log(ScorchedBarrens.CHARRED_LOG.get(), Direction.Axis.X));
            set(0, 1, 4, Ashford.ASH_LAYER.get().defaultBlockState().setValue(SnowLayerBlock.LAYERS, 2));
            set(0, -1, 3, Blocks.COARSE_DIRT);
            set(0, 0, 3, Ashford.ASH_LAYER.get().defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3));
            for (int u : new int[] {-1, 1})
                if (h(u, 3, 141) < 0.6) set(u, 0, 3, Ashford.ASH_LAYER.get().defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1));
            for (int y = 2; y < 4; y++) face(0, y, 4, Mechanical.SOOT.get(), Direction.SOUTH);
            for (int u = -1; u <= 1; u++) for (int v = 3; v <= 4; v++) take(u, v);
            // cots down the west wall, one lone head end by the fallen east wall
            for (int v : new int[] {-4, -1, 2}) if (h(0, v, 142) < 0.85) bed(-2, v, Direction.WEST, h(1, v, 143) < 0.8);
            bed(2, -2, Direction.EAST, false);
            // the weapon rack by the door with its last spearhead, a broken spear beside it
            set(2, 0, -5, WardRuins.WEAPON_RACK.get().defaultBlockState().setValue(WardRuins.Rack.FACING, Direction.SOUTH).setValue(WardRuins.Rack.SPEAR, true));
            take(2, -5);
            if (open(1, 0, -5) && sturdy(1, -1, -5)) {
                set(1, 0, -5, WardensFinds.BROKEN_SPEAR.get().defaultBlockState().setValue(WardensFinds.BrokenSpearBlock.FACING, Direction.WEST));
                take(1, -5);
            }
            chest(2, 3, Direction.WEST);
            beam(-1, 0, Direction.EAST, 3 + r.nextInt(2));
            // the hut: a lone cot end, a rusted lantern, a birch come up inside
            bed(9, 0, Direction.EAST, false);
            lantern(7, -2);
            tree(8, -1, true, 6 + r.nextInt(2));
            // the yard wall between the huts, broken
            for (int u = 4; u <= 5; u++)
                for (int v : new int[] {-3, 4}) {
                    if (h(u, v, 144) < 0.3) rock(u, v);
                    else lay(u, v, (h(u, v, 145) < 0.5 ? Blocks.MOSSY_COBBLESTONE_WALL : Blocks.COBBLESTONE_WALL).defaultBlockState());
                }
            for (int i = 0; i < 6; i++) rock(-6 + r.nextInt(18), -8 + r.nextInt(16));
            plants(-8, -10, 15, 9, 0.55);
            overgrow(bunk);
            overgrow(hut);
        }

        // ================================================================ Ward-Keeper's Lodge

        /**
         * The wall wardens' seat: a long hall of dressed stone, roofless, its front gable standing high over a round-arched
         * door, buttress stumps down the long walls (one of which has fallen out flat), roof posts broken to their stumps
         * and two roof beams across the flagstones; a hearth in the west wall under its chimney; on the dais at the far end
         * the keeper's seat and the broken map table that still shows the wall whole. A round stair tower stood at the front
         * corner: it stands high on the side by the hall, and its top lies in a tongue of stones out the other way. The keeper's chamber off the west wall, razed low, has his cot, an empty
         * rack and the chest.
         */
        void lodge() {
            Room hall = new Room(-5, -8, 5, 8, 6), room = new Room(-10, 1, -6, 7, 3);
            ground(-10, -12, 9, 8, 5);
            flagFloor(hall);
            earthFloor(room, 0.5);
            Mason ashlar = this::ashlar;
            walls(room, ashlar, 0.45, 2, 1, 4, 1); // its door; the hall's wall gets the same gap below
            walls(hall, ashlar, 1.0, 1, 0, -1, 3);
            // the gable over the door: rising to its peak, one shoulder broken off, the round arch, a slit window
            int broken = h(0, 0, 200) < 0.5 ? -1 : 1;
            for (int u = -4; u <= 4; u++) {
                int peak = 10 - Math.abs(u);
                if (u * broken > 0) peak -= 2 + (int) (h(u, -8, 201) * 3);
                int from = Math.abs(u) <= 1 ? 3 : 0;
                for (int y = from; y < peak; y++) {
                    if (u == 0 && (y == 6 || y == 7)) continue;
                    set(u, y, -8, ashlar(u, y, -8));
                }
                hall.h[u + 5][0] = peak;
                if (h(u, -8, 202) < 0.4 && u * broken > 0) set(u, peak, -8, slab(Blocks.STONE_BRICK_SLAB));
            }
            set(-1, 3, -8, stair(Blocks.STONE_BRICK_STAIRS, Direction.EAST, true));
            set(0, 3, -8, Blocks.CHISELED_STONE_BRICKS);
            set(1, 3, -8, stair(Blocks.STONE_BRICK_STAIRS, Direction.WEST, true));
            for (int u = -1; u <= 1; u++) lay(u, -9, slab(Blocks.STONE_BRICK_SLAB)); // the step
            // the doorway from the hall into the keeper's chamber
            for (int y = 0; y < 3; y++) set(-5, y, 4, Blocks.AIR);
            set(-5, -1, 4, Blocks.STONE_BRICKS);
            hall.h[0][12] = 0;
            // buttress stumps down the long walls (not where the east wall fell)
            for (int v : new int[] {-5, 0, 5})
                for (int s : new int[] {-1, 1}) {
                    int u = s * 6;
                    if (s > 0 && hall.height(5, v) <= 1 || s < 0 && v > 0) continue;
                    int t = 1 + (int) (h(u, v, 203) * 2.5);
                    for (int y = 0; y < t; y++) set(u, y, v, ashlar(u, y, v));
                    set(u, -1, v, Blocks.COBBLESTONE);
                    set(u, t, v, stair(Blocks.STONE_BRICK_STAIRS, s > 0 ? Direction.WEST : Direction.EAST, false));
                }
            // the hearth in the west wall: chimney stack, cheeks, a hood of upturned stairs, ash and a log end
            for (int v = -4; v <= -2; v++) {
                int stack = v == -3 ? 9 : 7;
                for (int y = 0; y < stack; y++) set(-5, y, v, ashlar(-5, y, v));
                hall.h[0][v + 8] = stack;
            }
            set(-4, 0, -4, Blocks.STONE_BRICKS);
            set(-4, 0, -2, Blocks.CRACKED_STONE_BRICKS);
            set(-4, 1, -4, Blocks.STONE_BRICKS);
            set(-4, 1, -2, Blocks.MOSSY_STONE_BRICKS);
            for (int v = -4; v <= -2; v++) set(-4, 2, v, stair(Blocks.STONE_BRICK_STAIRS, Direction.EAST, true));
            set(-4, -1, -3, ScorchedBarrens.WOOD_ASH.get());
            set(-4, 0, -3, Ashford.ASH_LAYER.get().defaultBlockState().setValue(SnowLayerBlock.LAYERS, 3));
            set(-3, 0, -3, Ashford.ASH_LAYER.get().defaultBlockState().setValue(SnowLayerBlock.LAYERS, 1));
            for (int y = 1; y < 2; y++) face(-4, y, -3, Mechanical.SOOT.get(), Direction.WEST);
            for (int v = -4; v <= -2; v++) take(-4, v);
            take(-3, -3);
            // the dais, its step broken here and there; the seat; the map table
            for (int u = -4; u <= 4; u++)
                for (int v = 5; v <= 7; v++) {
                    if (h(u, v, 204) < 0.12) continue;
                    set(u, 0, v, v == 5 ? stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, false)
                            : (h(u, v, 205) < 0.25 ? Blocks.MOSSY_STONE_BRICKS : Blocks.POLISHED_ANDESITE).defaultBlockState());
                    take(u, v);
                }
            set(0, 0, 6, Blocks.POLISHED_ANDESITE);
            set(0, 1, 6, WardRuins.MAP_TABLE.get().defaultBlockState().setValue(WardRuins.MapTable.FACING, Direction.NORTH));
            set(0, 0, 7, Blocks.STONE_BRICKS);
            set(0, 1, 7, stair(Blocks.STONE_BRICK_STAIRS, Direction.SOUTH, false));
            // roof posts broken to stumps, a stone of each lying by it; two roof beams fallen across
            for (int v : new int[] {-5, -1, 3})
                for (int u : new int[] {-2, 2}) {
                    int t = (int) (h(u, v, 206) * 3.4);
                    for (int y = 0; y < t; y++) set(u, y, v, Blocks.STONE_BRICK_WALL);
                    take(u, v);
                    if (t < 3) lay(u + (h(u, v, 207) < 0.5 ? 1 : -1), v, h(u, v, 208) < 0.5 ? Blocks.STONE_BRICKS.defaultBlockState() : slab(Blocks.STONE_BRICK_SLAB));
                }
            beam(-3, -2, Direction.EAST, 4);
            beam(-1, 1, Direction.EAST, 4);
            // the stair tower at the front corner: a ring standing high on the side away from the hall, fallen low on its other
            int tu = 7, tv = -10;
            double a0 = Math.atan2(1, -1) + (h(0, 0, 209) - 0.5); // the high side, towards the hall
            for (int u = tu - 3; u <= tu + 3; u++)
                for (int v = tv - 3; v <= tv + 3; v++) {
                    double d = Math.hypot(u - tu, v - tv);
                    if (d > 2.7) continue;
                    if (d < 1.6) {
                        set(u, -1, v, h(u, v, 210) < 0.6 ? Blocks.GRASS_BLOCK : Blocks.COBBLESTONE);
                        for (int y = 0; y < 12; y++) set(u, y, v, Blocks.AIR);
                        continue;
                    }
                    double a = Math.atan2(v - tv, u - tu);
                    int t = 2 + (int) Math.round(8 * (1 + Math.cos(a - a0)) / 2 + h(u, v, 211) * 2 - 1);
                    if (u == tu - 2 && v == tv + 1) t = 0; // its door, towards the hall's front
                    set(u, -1, v, Blocks.COBBLESTONE);
                    for (int y = 0; y < t; y++) set(u, y, v, ashlar(u, y, v));
                    for (int y = t; y < 14; y++) if (!air(u, y, v)) set(u, y, v, Blocks.AIR);
                }
            // its fallen top: a long tongue of stones out from the low side, away from the hall
            for (int k = 3; k <= 9; k++) {
                int u = tu - (int) Math.round(Math.cos(a0) * k), v = tv - (int) Math.round(Math.sin(a0) * k);
                if (hall.edge(u, v) || hall.in(u, v)) continue;
                for (int w = -1; w <= 1; w++) {
                    int wu = u + (int) Math.round(-Math.sin(a0) * w), wv = v + (int) Math.round(Math.cos(a0) * w);
                    double n = h(wu, wv, 212);
                    if (n < 0.45) lay(wu, wv, ashlar(wu, 1, wv));
                    else if (n < 0.6) lay(wu, wv, slab(Blocks.STONE_BRICK_SLAB));
                    else if (n < 0.75) rock(wu, wv);
                }
            }
            // the keeper's chamber
            bed(-9, 3, Direction.WEST, true);
            set(-9, 0, 6, WardRuins.WEAPON_RACK.get().defaultBlockState().setValue(WardRuins.Rack.FACING, Direction.EAST).setValue(WardRuins.Rack.SPEAR, false));
            take(-9, 6);
            chest(-7, 6, Direction.WEST);
            lantern(-7, 2);
            if (h(0, 0, 213) < 0.6) tree(3, -5, false, 8 + r.nextInt(2));
            for (int i = 0; i < 8; i++) rock(-12 + r.nextInt(24), -12 + r.nextInt(24));
            plants(-13, -14, 12, 11, 0.5);
            overgrow(hall);
            overgrow(room);
        }

        // ================================================================ Wardens' Graveyard

        /**
         * Rows of the wardens' cairns inside a low dry-stone wall, each with its rusted helm (some fallen off, some gone),
         * a head stone here and there; the captain's long cairn at the end of the path from the gate, whose posts still
         * stand though the lintel has fallen; an old oak in a corner.
         */
        void graveyard() {
            ground(-9, -7, 9, 7, 5);
            for (int u = -8; u <= 8; u++)
                for (int v = -6; v <= 6; v++) {
                    boolean path = Math.abs(u) <= 1 && v <= 4;
                    double n = h(u, v, 220);
                    set(u, -1, v, path && n < 0.55 ? Blocks.COARSE_DIRT.defaultBlockState()
                            : n < 0.08 ? Blocks.MOSS_BLOCK.defaultBlockState() : Blocks.GRASS_BLOCK.defaultBlockState());
                }
            // the wall round it, a course high, broken; the gate posts
            for (int u = -9; u <= 9; u++)
                for (int v = -7; v <= 7; v++) {
                    if (Math.abs(u) != 9 && Math.abs(v) != 7) continue;
                    if (v == -7 && Math.abs(u) <= 1) continue;
                    boolean post = v == -7 && Math.abs(u) == 2 || Math.abs(u) == 9 && Math.abs(v) == 7;
                    double n = h(u, v, 221);
                    if (post) {
                        int t = Math.abs(u) == 2 ? 2 + (n < 0.5 ? 1 : 0) : 2;
                        set(u, -1, v, Blocks.COBBLESTONE);
                        for (int y = 0; y < t; y++) set(u, y, v, (y == 0 || n < 0.6 ? Blocks.MOSSY_STONE_BRICK_WALL : Blocks.STONE_BRICK_WALL).defaultBlockState());
                        continue;
                    }
                    if (n < 0.2) {
                        if (n < 0.1) rock(u, v);
                        continue;
                    }
                    set(u, -1, v, Blocks.COBBLESTONE);
                    set(u, 0, v, (n < 0.6 ? Blocks.MOSSY_COBBLESTONE_WALL : Blocks.COBBLESTONE_WALL).defaultBlockState());
                    take(u, v);
                }
            lay(0, -8, slab(Blocks.MOSSY_STONE_BRICK_SLAB)); // the gate's fallen lintel
            lay(1, -9, slab(Blocks.STONE_BRICK_SLAB));
            lay(-1, -8, Blocks.STONE_BRICKS.defaultBlockState());
            // the rows
            for (int v : new int[] {-4, 0, 4})
                for (int u : new int[] {-7, -5, -3, 3, 5, 7}) cairn(u, v);
            // the captain's long cairn at the path's end, a broken spear stuck by it
            for (int u = -1; u <= 1; u++) {
                set(u, 0, 5, WardRuins.CAIRN.get().defaultBlockState().setValue(Highwatch.Piece.TILT, u != 0));
                set(u, 0, 6, WardRuins.CAIRN.get().defaultBlockState().setValue(Highwatch.Piece.TILT, true));
                take(u, 5);
                take(u, 6);
            }
            set(0, 1, 5, WardRuins.HELM.get().defaultBlockState().setValue(Highwatch.Piece.FACING, Direction.NORTH));
            if (open(2, 0, 4) && sturdy(2, -1, 4)) {
                set(2, 0, 4, WardensFinds.BROKEN_SPEAR.get().defaultBlockState().setValue(WardensFinds.BrokenSpearBlock.FACING, Direction.NORTH));
                take(2, 4);
            }
            lantern(-2, 4);
            // an old oak in a back corner
            tree(h(0, 0, 222) < 0.5 ? -7 : 7, 6, false, 9);
            for (int i = 0; i < 5; i++) rock(-11 + r.nextInt(23), -10 + r.nextInt(21));
            plants(-12, -11, 12, 10, 0.5);
            for (int u = -8; u <= 8; u++)
                for (int v = -6; v <= 6; v++)
                    if (get(u, 0, v).is(WardRuins.CAIRN.get()))
                        for (Direction to : Direction.Plane.HORIZONTAL)
                            if (h(u * 4 + to.get2DDataValue(), v, 223) < 0.08) face(u - to.getStepX(), 0, v - to.getStepZ(), WardensFinds.LICHEN.get(), to);
        }

        /** One warden's grave: a cairn over the head end, a low one over the foot, the helm on top (or fallen, or gone), now and then a head stone. */
        void cairn(int u, int v) {
            double n = h(u, v, 230);
            BlockState cairn = WardRuins.CAIRN.get().defaultBlockState().setValue(Highwatch.Piece.FACING, Direction.from2DDataValue((int) (h(u, v, 231) * 4)));
            if (n < 0.15) { // sunk: only a low heap left
                set(u, 0, v, cairn.setValue(Highwatch.Piece.TILT, true));
                take(u, v);
                return;
            }
            set(u, 0, v, cairn);
            set(u, 0, v + 1, cairn.setValue(Highwatch.Piece.TILT, true));
            take(u, v);
            take(u, v + 1);
            double m = h(u, v, 232);
            BlockState helm = WardRuins.HELM.get().defaultBlockState().setValue(Highwatch.Piece.FACING, Direction.NORTH);
            if (m < 0.72) set(u, 1, v, helm);
            else if (m < 0.9) {
                int side = h(u, v, 233) < 0.5 ? -1 : 1;
                if (open(u + side, 0, v) && sturdy(u + side, -1, v)) {
                    set(u + side, 0, v, helm.setValue(Highwatch.Piece.TILT, true).setValue(Highwatch.Piece.FACING, side < 0 ? Direction.WEST : Direction.EAST));
                    take(u + side, v);
                }
            }
            if (h(u, v, 234) < 0.35 && open(u, 0, v - 1)) {
                set(u, 0, v - 1, (h(u, v, 235) < 0.5 ? Blocks.MOSSY_STONE_BRICK_WALL : Blocks.COBBLESTONE_WALL).defaultBlockState());
                take(u, v - 1);
            }
        }
    }

    private WardRuinsBuild() {}
}
