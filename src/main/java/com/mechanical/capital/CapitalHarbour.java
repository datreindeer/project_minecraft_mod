package com.mechanical.capital;

import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.minecraft.world.level.block.state.properties.Half;
import net.minecraft.world.level.block.state.properties.SlabType;

/**
 * The Capital's working waterfront (docs/capital-plan.md): its wooden piers, and on its quays bollards along the edge,
 * timber jib cranes over the water with a load on the hook, and stacks of cargo with walks between. Found once from the
 * plan, each chunk writes its own blocks ({@link #shape}), like the houses.
 * <p>
 * A pier runs along its own axis (from its cells' spread): a plank deck level with the quays, edge beams along it, a post
 * every 4 blocks down each edge to the bed, standing a block over the deck as a bollard, a cross beam under the deck at each
 * pair of posts, lanterns on the posts at its head, a crane on a long pier's head and some cargo on its deck.
 */
final class CapitalHarbour {
    private static final CapitalPlan PLAN = CapitalPlan.PLAN;
    private static final int WATER = PLAN.kinds.indexOf("water"), PIER = PLAN.kinds.indexOf("pier"), BRIDGE = PLAN.kinds.indexOf("bridge");

    /** A pier: its axis (ux, uz) from origin (ox, oz), its cells' reach along it (t0..t1) and across (half), its head's end (+1 at t1, -1 at t0). */
    record Pier(double ox, double oz, double ux, double uz, double t0, double t1, double half, int head) {
        double t(int x, int z) {
            return (x - ox) * ux + (z - oz) * uz;
        }

        double c(int x, int z) {
            return -(x - ox) * uz + (z - oz) * ux;
        }

        Direction.Axis axis() {
            return Math.abs(ux) > Math.abs(uz) ? Direction.Axis.X : Direction.Axis.Z;
        }
    }

    /** A crane standing at plan (x, z) with its jib out towards dir, at level y (plan level; the deck of a pier: -1). */
    record Crane(int x, int z, Direction dir, int height, boolean onPier) {}

    /** A stack of cargo on plan blocks x0..x1, z0..z1. */
    record Cargo(int x0, int z0, int x1, int z1, long seed) {}

    private final List<Pier> piers = new ArrayList<>();
    private final Map<Long, Integer> pierAt = new HashMap<>();
    final List<Crane> cranes = new ArrayList<>();
    private final List<Cargo> cargo = new ArrayList<>();
    private final java.util.Set<Long> bollards = new java.util.HashSet<>();
    /** Each pier's posts (one block each, every 4 steps down both edges) and the blocks of the cross beams under its deck. */
    private final java.util.Set<Long> pierPosts = new java.util.HashSet<>(), pierBeams = new java.util.HashSet<>();
    /** The ships moored at the piers: their blocks by plan position (x, z) and height over the river's surface. */
    final List<Ship> ships = new ArrayList<>();

    /** A ship's blocks: plan x, z, height over base, state; and its plan box. */
    record Ship(List<int[]> pos, List<BlockState> states, int x0, int z0, int x1, int z1) {}

    private static long key(int x, int z) {
        return (long) x << 32 ^ (z & 0xffffffffL);
    }

    private static boolean wet(int x, int z) {
        int k = PLAN.kind(x, z);
        return k == WATER || k == PIER || k == BRIDGE;
    }

    private static boolean water(int x, int z) {
        return PLAN.kind(x, z) == WATER;
    }

    private CapitalHarbour() {
        CapitalHouses houses = CapitalHouses.HOUSES;
        findPiers();
        // the quay's edge, in scan order: bollards every 7 or so, cranes in the harbour every 40 or so
        List<int[]> edge = new ArrayList<>();
        for (int z = PLAN.z0; z < PLAN.z0 + PLAN.height; z++)
            for (int x = PLAN.x0; x < PLAN.x0 + PLAN.width; x++) {
                if (!houses.anyQuay(x, z)) continue;
                for (Direction d : Direction.Plane.HORIZONTAL)
                    if (water(x + d.getStepX(), z + d.getStepZ())) {
                        edge.add(new int[] {x, z, d.get2DDataValue()});
                        break;
                    }
            }
        List<int[]> posts = new ArrayList<>(), craneAt = new ArrayList<>();
        for (int[] e : edge) {
            if (posts.stream().noneMatch(q -> Math.abs(q[0] - e[0]) + Math.abs(q[1] - e[1]) < 7) && !nearPier(e[0], e[1], 2)) {
                posts.add(e);
                bollards.add(key(e[0], e[1]));
            }
            if (houses.harbourQuay(e[0], e[1]) && craneAt.stream().noneMatch(q -> Math.abs(q[0] - e[0]) + Math.abs(q[1] - e[1]) < 40) && !nearPier(e[0], e[1], 6)) {
                Direction d = Direction.from2DDataValue(e[2]);
                // the mast a block in from the edge, on quay, the jib over open water
                int mx = e[0] - d.getStepX(), mz = e[1] - d.getStepZ();
                if (!houses.anyQuay(mx, mz) || !water(e[0] + d.getStepX() * 4, e[1] + d.getStepZ() * 4)) continue;
                craneAt.add(e);
                cranes.add(new Crane(mx, mz, d, 9 + (int) (CapitalRelief.hash(mx, mz) * 3), false));
                bollards.remove(key(e[0], e[1]));
            }
        }
        // cargo on the quays, clear of the edge (2), of the houses' fronts (2) and of the cranes
        for (int z = PLAN.z0; z < PLAN.z0 + PLAN.height; z += 5)
            for (int x = PLAN.x0; x < PLAN.x0 + PLAN.width; x += 5) {
                double h = CapitalRelief.hash(x * 3 + 11, z * 5 - 7);
                boolean harbour = houses.harbourQuay(x, z);
                if (h > (harbour ? 0.55 : 0.18)) continue;
                int ox = x + (int) (h * 7) % 3, oz = z + (int) (h * 13) % 3, w = 2 + (int) (h * 10) % 2, d = 2 + (int) (h * 17) % 2;
                if (clearForCargo(houses, ox, oz, ox + w - 1, oz + d - 1)) cargo.add(new Cargo(ox, oz, ox + w - 1, oz + d - 1, (long) (h * 1e9)));
            }
        // a crane on the head of each long pier, its jib out over the water past the end
        for (Pier p : piers) {
            if (p.t1() - p.t0() < 20) continue;
            double t = p.head() > 0 ? p.t1() - 2 : p.t0() + 2;
            int x = (int) Math.round(p.ox() + p.ux() * t), z = (int) Math.round(p.oz() + p.uz() * t);
            if (PLAN.kind(x, z) != PIER) continue;
            double dx = p.ux() * p.head(), dz = p.uz() * p.head();
            Direction d = Math.abs(dx) > Math.abs(dz) ? (dx > 0 ? Direction.EAST : Direction.WEST) : dz > 0 ? Direction.SOUTH : Direction.NORTH;
            cranes.add(new Crane(x, z, d, 8, true));
        }
        for (Pier p : piers) if (p.t1() - p.t0() >= 14) moor(p);
        com.mechanical.Mechanical.LOGGER.info("The Capital's harbour: {} piers, {} ships, {} cranes, {} cargo stacks, {} bollards", piers.size(), ships.size(),
                cranes.size(), cargo.size(), bollards.size());
    }

    /**
     * A ship moored along pier p, on the side with open water: a cog of 20 to 26 blocks, its keel along the pier's main
     * axis, a gangplank to the deck. Left out where its hull would not lie in open water.
     */
    private void moor(Pier p) {
        Direction.Axis ax = p.axis();
        int len = 20 + (int) (CapitalRelief.hash((int) p.ox(), (int) p.oz()) * 7), beam = 7;
        double tm = (p.t0() + p.t1()) / 2 + (p.head() > 0 ? 2 : -2);
        int cx = (int) Math.round(p.ox() + p.ux() * tm), cz = (int) Math.round(p.oz() + p.uz() * tm);
        for (int side : new int[] {1, -1}) {
            // the ship's middle line: off the pier's edge by its half beam and a block of water
            int off = (int) Math.ceil(p.half()) + beam / 2 + 2;
            int sx = ax == Direction.Axis.X ? cx : cx + side * off, sz = ax == Direction.Axis.X ? cz + side * off : cz;
            Ship sh = ship(sx, sz, ax, len, beam, side, (long) (p.ox() * 31 + p.oz()));
            if (sh != null) {
                ships.add(sh);
                return;
            }
        }
    }

    /**
     * Builds a cog centred on plan (x, z) along axis ax, its gangplank side towards -side across: a dark oak hull rounding
     * in to a pointed bow and a square stern, a waterline strake, a planked deck with a rail, a forecastle and a stern castle
     * with a cabin, a mast with a yard and a square sail (a red stripe down it), a crow's nest, a bowsprit, a rudder, cargo on
     * deck, a gangplank. Null if any of it would stand on anything but open water.
     */
    private Ship ship(int x, int z, Direction.Axis ax, int len, int beam, int side, long seed) {
        ShipBuilder b = new ShipBuilder(x, z, ax, len, beam, side, seed);
        b.build();
        for (int[] q : b.pos)
            if (q[2] <= 1 && !water(q[0], q[1]) && !(q[3] == 1)) return null;
        for (int[] q : b.pos) if (pierAt.containsKey(key(q[0], q[1])) && q[3] != 1) return null;
        int x0 = Integer.MAX_VALUE, z0 = Integer.MAX_VALUE, x1 = Integer.MIN_VALUE, z1 = Integer.MIN_VALUE;
        List<int[]> pos = new ArrayList<>();
        for (int[] q : b.pos) {
            pos.add(new int[] {q[0], q[1], q[2]});
            x0 = Math.min(x0, q[0]);
            z0 = Math.min(z0, q[1]);
            x1 = Math.max(x1, q[0]);
            z1 = Math.max(z1, q[1]);
        }
        return new Ship(pos, b.states, x0, z0, x1, z1);
    }

    private boolean nearPier(int x, int z, int r) {
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) if (PLAN.kind(x + dx, z + dz) == PIER) return true;
        return false;
    }

    private boolean clearForCargo(CapitalHouses houses, int x0, int z0, int x1, int z1) {
        for (int x = x0 - 2; x <= x1 + 2; x++)
            for (int z = z0 - 2; z <= z1 + 2; z++) {
                boolean in = x >= x0 && x <= x1 && z >= z0 && z <= z1;
                if (in && !houses.anyQuay(x, z)) return false;
                if (wet(x, z) || houses.built(x, z) && !houses.anyQuay(x, z) && (in || Math.abs(x - Math.clamp(x, x0, x1)) + Math.abs(z - Math.clamp(z, z0, z1)) <= 2))
                    return false;
            }
        for (Crane c : cranes) if (Math.abs(c.x() - (x0 + x1) / 2) < 5 && Math.abs(c.z() - (z0 + z1) / 2) < 5) return false;
        for (Cargo o : cargo) if (x0 <= o.x1() + 2 && x1 >= o.x0() - 2 && z0 <= o.z1() + 2 && z1 >= o.z0() - 2) return false;
        return true;
    }

    /** Each connected run of pier blocks: its axis from the spread of its blocks, its reach, which end stands out in the water. */
    private void findPiers() {
        java.util.Set<Long> seen = new java.util.HashSet<>();
        for (int z = PLAN.z0; z < PLAN.z0 + PLAN.height; z++)
            for (int x = PLAN.x0; x < PLAN.x0 + PLAN.width; x++) {
                if (PLAN.kind(x, z) != PIER || !seen.add(key(x, z))) continue;
                List<int[]> cells = new ArrayList<>();
                java.util.ArrayDeque<int[]> q = new java.util.ArrayDeque<>();
                q.add(new int[] {x, z});
                while (!q.isEmpty()) {
                    int[] c = q.poll();
                    cells.add(c);
                    for (Direction d : Direction.Plane.HORIZONTAL) {
                        int nx = c[0] + d.getStepX(), nz = c[1] + d.getStepZ();
                        if (PLAN.kind(nx, nz) == PIER && seen.add(key(nx, nz))) q.add(new int[] {nx, nz});
                    }
                }
                double mx = 0, mz = 0;
                for (int[] c : cells) {
                    mx += c[0];
                    mz += c[1];
                }
                mx /= cells.size();
                mz /= cells.size();
                double sxx = 0, szz = 0, sxz = 0;
                for (int[] c : cells) {
                    sxx += (c[0] - mx) * (c[0] - mx);
                    szz += (c[1] - mz) * (c[1] - mz);
                    sxz += (c[0] - mx) * (c[1] - mz);
                }
                double ang = 0.5 * Math.atan2(2 * sxz, sxx - szz), ux = Math.cos(ang), uz = Math.sin(ang);
                double t0 = Double.MAX_VALUE, t1 = -Double.MAX_VALUE, half = 0;
                for (int[] c : cells) {
                    double t = (c[0] - mx) * ux + (c[1] - mz) * uz, cc = -(c[0] - mx) * uz + (c[1] - mz) * ux;
                    t0 = Math.min(t0, t);
                    t1 = Math.max(t1, t);
                    half = Math.max(half, Math.abs(cc));
                }
                // the head is the end with water beyond it
                int ex = (int) Math.round(mx + ux * (t1 + 3)), ez = (int) Math.round(mz + uz * (t1 + 3));
                int head = water(ex, ez) ? 1 : -1;
                // built straight along the nearer of x and z (a slanting deck is a staircase of blocks), 5 wide, from its shore end
                boolean alongX = Math.abs(ux) > Math.abs(uz);
                int sx = alongX ? (int) Math.signum(ux * head) : 0, sz = alongX ? 0 : (int) Math.signum(uz * head);
                double rt = head > 0 ? t0 : t1;
                int rx = (int) Math.round(mx + ux * rt), rz = (int) Math.round(mz + uz * rt), length = (int) Math.round(t1 - t0), hw = 2;
                int id = piers.size();
                Pier pr = new Pier(rx, rz, sx, sz, -3, length, hw, 1);
                piers.add(pr);
                for (int t = -3; t <= length; t++)
                    for (int c = -hw; c <= hw; c++) {
                        int px = rx + sx * t - sz * c, pz = rz + sz * t + sx * c;
                        if (!wet(px, pz) || PLAN.kind(px, pz) == BRIDGE) continue;
                        pierAt.put(key(px, pz), id);
                        boolean post = Math.floorMod(t, 4) == 0;
                        if (post && Math.abs(c) == hw) pierPosts.add(key(px, pz));
                        else if (post) pierBeams.add(key(px, pz));
                    }
            }
    }

    static final CapitalHarbour HARBOUR = new CapitalHarbour();

    /** Writes chunk c's share: pier columns, bollards, cargo and cranes. The city's middle at centre, its river's surface at base. */
    void shape(WorldGenLevel level, ChunkPos c, BlockPos centre, int base) {
        int px0 = c.getMinBlockX() - centre.getX(), pz0 = c.getMinBlockZ() - centre.getZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = px0; x < px0 + 16; x++)
            for (int z = pz0; z < pz0 + 16; z++) {
                Integer id = pierAt.get(key(x, z));
                if (id != null) pier(level, piers.get(id), x, z, centre, base, p);
                if (bollards.contains(key(x, z)))
                    set(level, p.set(centre.getX() + x, base + PLAN.level(x, z) + 1, centre.getZ() + z), s(Blocks.POLISHED_DEEPSLATE_WALL));
            }
        for (Cargo k : cargo) {
            if (k.x1() < px0 || k.x0() > px0 + 15 || k.z1() < pz0 || k.z0() > pz0 + 15) continue;
            for (int x = Math.max(px0, k.x0()); x <= Math.min(px0 + 15, k.x1()); x++)
                for (int z = Math.max(pz0, k.z0()); z <= Math.min(pz0 + 15, k.z1()); z++) {
                    int y = base + PLAN.level(x, z) + 1;
                    double r = CapitalRelief.hash(x * 7 + (int) k.seed(), z * 3);
                    int tall = 1 + (int) (r * 3); // 1 to 3
                    for (int t = 0; t < tall; t++) {
                        double q = CapitalRelief.hash(x + t * 101, z - (int) (k.seed() >> 8));
                        BlockState b = q < 0.4 ? s(Blocks.BARREL).setValue(BlockStateProperties.FACING, q < 0.2 ? Direction.UP : Direction.EAST)
                                : q < 0.6 ? s(Blocks.HAY_BLOCK) : q < 0.85 ? s(Blocks.SPRUCE_PLANKS) : s(Blocks.STRIPPED_OAK_WOOD);
                        set(level, p.set(centre.getX() + x, y + t, centre.getZ() + z), b);
                    }
                    if (r > 0.55) // a tarp over the tallest stacks
                        set(level, p.set(centre.getX() + x, y + tall, centre.getZ() + z), s(Blocks.CARPET.pick(k.seed() % 2 == 0 ? net.minecraft.world.item.DyeColor.BROWN : net.minecraft.world.item.DyeColor.GREEN)));
                }
        }
        for (Ship sh : ships) {
            if (sh.x1() < px0 || sh.x0() > px0 + 15 || sh.z1() < pz0 || sh.z0() > pz0 + 15) continue;
            for (int i = 0; i < sh.pos().size(); i++) {
                int[] q = sh.pos().get(i);
                if (q[0] < px0 || q[0] > px0 + 15 || q[1] < pz0 || q[1] > pz0 + 15) continue;
                set(level, p.set(centre.getX() + q[0], base + q[2], centre.getZ() + q[1]), sh.states().get(i));
            }
        }
        for (Crane k : cranes) {
            if (k.x() + 6 < px0 || k.x() - 6 > px0 + 15 || k.z() + 6 < pz0 || k.z() - 6 > pz0 + 15) continue;
            crane(level, k, c, centre, base, p);
        }
    }

    private static BlockState s(Block b) {
        return b.defaultBlockState();
    }

    private static void set(WorldGenLevel level, BlockPos p, BlockState s) {
        level.setBlock(p, s, Block.UPDATE_CLIENTS);
    }

    /**
     * A pier's column at plan (x, z): the deck over the water, an edge beam along it, a post at every fourth step down each
     * edge to the bed and a block over the deck (a lantern on the head's posts), a cross beam under the deck between them.
     */
    private void pier(WorldGenLevel level, Pier pr, int x, int z, BlockPos centre, int base, BlockPos.MutableBlockPos p) {
        int X = centre.getX() + x, Z = centre.getZ() + z;
        boolean edge = false;
        for (Direction d : Direction.Plane.HORIZONTAL) edge |= !pierAt.containsKey(key(x + d.getStepX(), z + d.getStepZ()));
        double t = pr.t(x, z);
        boolean post = pierPosts.contains(key(x, z)), beamRow = pierBeams.contains(key(x, z));
        Direction.Axis along = pr.axis(), across = along == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
        int bed = base - CapitalGround.BED;
        if (post) {
            for (int y = bed + 1; y <= base + 1; y++) set(level, p.set(X, y, Z), s(Blocks.SPRUCE_LOG));
            boolean head = pr.head() > 0 ? t > pr.t1() - 5 : t < pr.t0() + 5;
            if (head) set(level, p.set(X, base + 2, Z), s(Blocks.LANTERN));
            return;
        }
        if (beamRow) set(level, p.set(X, base - 1, Z), s(Blocks.STRIPPED_SPRUCE_LOG).setValue(BlockStateProperties.AXIS, across));
        set(level, p.set(X, base, Z), edge ? s(Blocks.STRIPPED_SPRUCE_LOG).setValue(BlockStateProperties.AXIS, along) : s(Blocks.SPRUCE_PLANKS));
        // now and then a coil of rope, a barrel or a crate on the deck by its edge
        double r = CapitalRelief.hash(x * 13 + 5, z * 7 - 3);
        if (edge && r < 0.08) set(level, p.set(X, base + 1, Z), r < 0.04 ? s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.UP) : s(Blocks.SPRUCE_PLANKS));
    }

    /**
     * A jib crane: a stone footing, a mast of dark oak under a little roof, the jib out over the water with a brace under it
     * and a counterweight behind, a drum by the foot, a chain from the jib's end with a hook and a barrel slung on it.
     */
    private void crane(WorldGenLevel level, Crane k, ChunkPos c, BlockPos centre, int base, BlockPos.MutableBlockPos p) {
        int y0 = k.onPier() ? base : base + PLAN.level(k.x(), k.z()); // the block it stands on
        Direction d = k.dir();
        List<Object[]> blocks = new ArrayList<>();
        if (!k.onPier())
            for (int dx = -1; dx <= 1; dx++)
                for (int dz = -1; dz <= 1; dz++) blocks.add(new Object[] {dx, dz, 1, Math.abs(dx) + Math.abs(dz) == 2 ? s(Blocks.STONE_BRICK_SLAB) : s(Blocks.STONE_BRICKS)});
        int foot = k.onPier() ? 1 : 2;
        for (int y = foot; y < k.height(); y++) blocks.add(new Object[] {0, 0, y, s(Blocks.DARK_OAK_LOG)});
        blocks.add(new Object[] {0, 0, k.height(), s(Blocks.DARK_OAK_PLANKS)});
        blocks.add(new Object[] {0, 0, k.height() + 1, s(Blocks.DARK_OAK_SLAB)});
        int reach = 5;
        Direction.Axis ax = d.getAxis();
        for (int t = 1; t <= reach; t++) blocks.add(new Object[] {d.getStepX() * t, d.getStepZ() * t, k.height(), s(Blocks.DARK_OAK_LOG).setValue(BlockStateProperties.AXIS, ax)});
        for (int t = 1; t <= 2; t++) blocks.add(new Object[] {-d.getStepX() * t, -d.getStepZ() * t, k.height(), s(Blocks.DARK_OAK_LOG).setValue(BlockStateProperties.AXIS, ax)});
        blocks.add(new Object[] {-d.getStepX() * 2, -d.getStepZ() * 2, k.height() - 1, s(Blocks.COBBLESTONE)}); // the counterweight
        blocks.add(new Object[] {d.getStepX(), d.getStepZ(), k.height() - 1, s(Blocks.DARK_OAK_STAIRS)
                .setValue(BlockStateProperties.HORIZONTAL_FACING, d.getOpposite()).setValue(BlockStateProperties.HALF, Half.TOP)});
        blocks.add(new Object[] {d.getStepX() * 2, d.getStepZ() * 2, k.height() - 1, s(Blocks.DARK_OAK_SLAB).setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP)});
        for (int t = 1; t <= 4; t++) blocks.add(new Object[] {d.getStepX() * reach, d.getStepZ() * reach, k.height() - t, s(Blocks.IRON_CHAIN)});
        blocks.add(new Object[] {d.getStepX() * reach, d.getStepZ() * reach, k.height() - 5, s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.UP)});
        Direction side = d.getClockWise();
        blocks.add(new Object[] {side.getStepX(), side.getStepZ(), foot, s(Blocks.STRIPPED_SPRUCE_LOG).setValue(BlockStateProperties.AXIS, side.getAxis())}); // the drum
        for (Object[] b : blocks) {
            int X = centre.getX() + k.x() + (int) b[0], Z = centre.getZ() + k.z() + (int) b[1];
            if (X < c.getMinBlockX() || X > c.getMaxBlockX() || Z < c.getMinBlockZ() || Z > c.getMaxBlockZ()) continue;
            set(level, p.set(X, y0 + (int) b[2], Z), (BlockState) b[3]);
        }
    }

    /** Lays out a cog's blocks in plan space: x, z, height over base (the river's surface is at -1), and whether it is the gangplank. */
    private static final class ShipBuilder {
        final int x, z, len, beam, side;
        final Direction.Axis ax;
        final java.util.Random r;
        final List<int[]> pos = new ArrayList<>();
        final List<BlockState> states = new ArrayList<>();
        private final Map<Long, Integer> at = new HashMap<>();

        ShipBuilder(int x, int z, Direction.Axis ax, int len, int beam, int side, long seed) {
            this.x = x;
            this.z = z;
            this.ax = ax;
            this.len = len;
            this.beam = beam;
            this.side = side;
            r = new java.util.Random(seed);
        }

        /** The direction along the keel towards the bow, and across towards the pier. */
        Direction fore() {
            return ax == Direction.Axis.X ? Direction.EAST : Direction.SOUTH;
        }

        Direction toPier() {
            return ax == Direction.Axis.X ? (side > 0 ? Direction.NORTH : Direction.SOUTH) : side > 0 ? Direction.WEST : Direction.EAST;
        }

        /** Puts s at t along (0 the stern, len-1 the bow), c across (+ towards the pier), y over base; gang marks the gangplank. */
        void put(int t, int c, int y, BlockState s, boolean gang) {
            int tt = t - len / 2;
            Direction f = fore(), p = toPier();
            int px = x + f.getStepX() * tt + p.getStepX() * c, pz = z + f.getStepZ() * tt + p.getStepZ() * c;
            long k = ((long) px << 40) ^ ((long) (pz & 0xfffff) << 16) ^ (y & 0xffff);
            Integer i = at.get(k);
            if (i != null) {
                states.set(i, s);
                return;
            }
            at.put(k, pos.size());
            pos.add(new int[] {px, pz, y, gang ? 1 : 0});
            states.add(s);
        }

        void put(int t, int c, int y, BlockState s) {
            put(t, c, y, s, false);
        }

        /** The hull's half width at t: full amidships, drawn in to a point at the bow, a little at the stern. */
        int half(int t) {
            int h = beam / 2;
            int fromBow = len - 1 - t;
            if (fromBow < 5) return Math.max(0, h - (5 - fromBow) * h / 5 - (fromBow == 0 ? 1 : 0));
            if (t < 2) return h - 1;
            return h;
        }

        void build() {
            BlockState hull = s(Blocks.DARK_OAK_PLANKS), strake = s(Blocks.STRIPPED_DARK_OAK_LOG).setValue(BlockStateProperties.AXIS, ax);
            BlockState deck = s(Blocks.SPRUCE_PLANKS), air = s(Blocks.AIR);
            int keel = -4, deckY = 1, stern = 5, fore = 4;
            for (int t = 0; t < len; t++) {
                int h = half(t);
                boolean sternCastle = t < stern, foreCastle = t >= len - fore;
                int top = deckY + (sternCastle ? 3 : foreCastle ? 2 : 0);
                for (int c = -h; c <= h; c++) {
                    int bottom = keel + Math.max(0, Math.abs(c) - 1); // the hull rounds up from the keel
                    boolean shell = Math.abs(c) == h;
                    for (int y = bottom; y <= top; y++) {
                        boolean outer = shell || y == bottom || t == 0 || t == len - 1;
                        if (y == deckY && !outer) put(t, c, y, deck);
                        else if (y == top && (sternCastle || foreCastle) && !outer) put(t, c, y, deck);
                        else if (outer) put(t, c, y, y == -1 ? strake : hull);
                        else put(t, c, y, air); // dry inside the hull
                    }
                    // the rail round the deck and the castles
                    if (shell || t == 0 || t == len - 1) put(t, c, top + 1, s(Blocks.DARK_OAK_FENCE));
                }
            }
            // the stern castle's cabin: walls, a door forward, windows aft
            int h = beam / 2 - 1;
            for (int t = 0; t < stern; t++)
                for (int c = -h; c <= h; c++)
                    for (int y = deckY + 1; y <= deckY + 2; y++) {
                        boolean wall = t == 0 || t == stern - 1 || Math.abs(c) == h;
                        if (!wall) continue;
                        boolean door = t == stern - 1 && c == 0;
                        boolean window = t == 0 && Math.abs(c) <= 1 && y == deckY + 2;
                        put(t, c, y, door ? (y == deckY + 1 ? s(Blocks.SPRUCE_DOOR).setValue(BlockStateProperties.HORIZONTAL_FACING, fore().getOpposite())
                                : s(Blocks.SPRUCE_DOOR).setValue(BlockStateProperties.HORIZONTAL_FACING, fore().getOpposite())
                                        .setValue(BlockStateProperties.DOUBLE_BLOCK_HALF, net.minecraft.world.level.block.state.properties.DoubleBlockHalf.UPPER))
                                : window ? s(Blocks.GLASS_PANE) : s(Blocks.SPRUCE_PLANKS));
                    }
            put(stern - 1, 0, deckY + 3, s(Blocks.LANTERN));
            // the mast amidships, a yard and a square sail, a crow's nest
            int mt = len / 2, mastTop = deckY + 15;
            for (int y = deckY + 1; y <= mastTop; y++) put(mt, 0, y, s(Blocks.SPRUCE_LOG));
            int yard = mastTop - 2, sw = beam / 2 + 1;
            Direction.Axis across = ax == Direction.Axis.X ? Direction.Axis.Z : Direction.Axis.X;
            for (int c = -sw; c <= sw; c++) if (c != 0) put(mt, c, yard, s(Blocks.SPRUCE_LOG).setValue(BlockStateProperties.AXIS, across));
            boolean furled = r.nextInt(3) == 0;
            for (int y = yard - 1; y >= (furled ? yard - 1 : yard - 8); y--)
                for (int c = -sw; c <= sw; c++) {
                    if (c == 0 && !furled) {
                        put(mt + 1, c, y, s(Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE)));
                        continue;
                    }
                    put(mt + 1, c, y, Math.abs(c) <= 1 && !furled ? s(Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.RED)) : s(Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.WHITE)));
                }
            for (Direction d : Direction.Plane.HORIZONTAL) {
                int dt = d == fore() ? 1 : d == fore().getOpposite() ? -1 : 0, dc = d == toPier() ? 1 : d == toPier().getOpposite() ? -1 : 0;
                put(mt + dt, dc, mastTop - 5, s(Blocks.SPRUCE_TRAPDOOR).setValue(BlockStateProperties.HORIZONTAL_FACING, d).setValue(BlockStateProperties.OPEN, true));
            }
            // the bowsprit and the rudder
            for (int t = 1; t <= 4; t++) put(len - 1 + t, 0, deckY + 2 + t / 2, s(Blocks.SPRUCE_LOG).setValue(BlockStateProperties.AXIS, ax));
            for (int y = keel + 1; y <= deckY; y++) put(-1, 0, y, s(Blocks.DARK_OAK_PLANKS));
            // cargo on deck, a hatch, a gangplank to the pier
            for (int t = stern + 1; t < len - fore - 1; t++)
                for (int c = -h + 1; c <= h - 1; c++) {
                    if (t == mt || r.nextInt(4) > 0) continue;
                    put(t, c, deckY + 1, r.nextBoolean() ? s(Blocks.BARREL).setValue(BlockStateProperties.FACING, Direction.UP) : s(Blocks.SPRUCE_PLANKS));
                }
            put(mt - 3, 0, deckY, s(Blocks.SPRUCE_TRAPDOOR).setValue(BlockStateProperties.HALF, Half.TOP));
            put(mt - 3, 1, deckY, s(Blocks.SPRUCE_TRAPDOOR).setValue(BlockStateProperties.HALF, Half.TOP));
            for (int c = beam / 2 + 1; c <= beam / 2 + 2; c++)
                put(mt + 3, c, deckY, s(Blocks.SPRUCE_SLAB).setValue(BlockStateProperties.SLAB_TYPE, SlabType.TOP), true);
            put(mt + 3, beam / 2, deckY + 1, air);
        }
    }
}
