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
 * A pier runs straight along the nearer of x and z from its cells' spread, built by {@link CapitalPier} from its first
 * wet block out (its stair up to a raised quay at the root), a crane on a long pier's head.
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
    /** Each pier's blocks (CapitalPier) by plan column: height over the river's surface, state. */
    private final Map<Long, List<Object[]>> pierBlocks = new HashMap<>();
    final List<Crane> cranes = new ArrayList<>();
    private final List<Cargo> cargo = new ArrayList<>();
    private final java.util.Set<Long> bollards = new java.util.HashSet<>();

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
        com.mechanical.Mechanical.LOGGER.info("The Capital's harbour: {} piers, {} cranes, {} cargo stacks, {} bollards", piers.size(),
                cranes.size(), cargo.size(), bollards.size());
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
                piers.add(new Pier(rx, rz, sx, sz, -3, length, hw, 1));
                for (int t = -3; t <= length; t++)
                    for (int c = -hw; c <= hw; c++) {
                        int px = rx + sx * t - sz * c, pz = rz + sz * t + sx * c;
                        if (wet(px, pz) && PLAN.kind(px, pz) != BRIDGE) pierAt.put(key(px, pz), id);
                    }
                // a CapitalPier from the first wet block out to the head, its stair up to the quay behind it
                int tw = -3;
                while (tw < length && !wet(rx + sx * tw, rz + sz * tw)) tw++;
                int quay = wet(rx + sx * (tw - 1), rz + sz * (tw - 1)) ? 0 : PLAN.level(rx + sx * (tw - 1), rz + sz * (tw - 1));
                if (quay > CapitalPier.DECK) stairs.add(new int[] {rx + sx * tw, rz + sz * tw, sx, sz});
                Direction fore = sx > 0 ? Direction.EAST : sx < 0 ? Direction.WEST : sz > 0 ? Direction.SOUTH : Direction.NORTH, across = fore.getClockWise();
                net.minecraft.world.level.block.Rotation rot = switch (fore) {
                    case SOUTH -> net.minecraft.world.level.block.Rotation.CLOCKWISE_90;
                    case WEST -> net.minecraft.world.level.block.Rotation.CLOCKWISE_180;
                    case NORTH -> net.minecraft.world.level.block.Rotation.COUNTERCLOCKWISE_90;
                    default -> net.minecraft.world.level.block.Rotation.NONE;
                };
                int ox = rx + sx * tw, oz = rz + sz * tw;
                CapitalPier.build(new CapitalPier.Spec(length - tw + 1, Math.max(quay, CapitalPier.DECK), (long) rx * 31 + rz), (t, c, y, st, g) -> {
                    int px = ox + fore.getStepX() * t + across.getStepX() * c, pz = oz + fore.getStepZ() * t + across.getStepZ() * c;
                    if (!wet(px, pz) || PLAN.kind(px, pz) == BRIDGE) return;
                    pierBlocks.computeIfAbsent(key(px, pz), kk -> new ArrayList<>()).add(new Object[] {y, st.rotate(rot)});
                });
            }
    }

    /** Each pier stair's top step (plan x, z) and the pier's way out (sx, sz). */
    final List<int[]> stairs = new ArrayList<>();

    static final CapitalHarbour HARBOUR = new CapitalHarbour();

    /** Writes chunk c's share: pier columns, bollards, cargo and cranes. The city's middle at centre, its river's surface at base. */
    void shape(WorldGenLevel level, ChunkPos c, BlockPos centre, int base) {
        int px0 = c.getMinBlockX() - centre.getX(), pz0 = c.getMinBlockZ() - centre.getZ();
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos();
        for (int x = px0; x < px0 + 16; x++)
            for (int z = pz0; z < pz0 + 16; z++) {
                List<Object[]> col = pierBlocks.get(key(x, z));
                if (col != null) for (Object[] b : col) set(level, p.set(centre.getX() + x, base + (int) b[0], centre.getZ() + z), (BlockState) b[1]);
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
                        BlockState b = q < 0.4 ? s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, q < 0.2 ? Direction.UP : Direction.EAST)
                                : q < 0.6 ? s(Blocks.HAY_BLOCK) : q < 0.85 ? s(Blocks.SPRUCE_PLANKS) : s(Blocks.STRIPPED_OAK_WOOD);
                        set(level, p.set(centre.getX() + x, y + t, centre.getZ() + z), b);
                    }
                    if (r > 0.55) // a tarp over the tallest stacks
                        set(level, p.set(centre.getX() + x, y + tall, centre.getZ() + z), s(Blocks.CARPET.pick(k.seed() % 2 == 0 ? net.minecraft.world.item.DyeColor.BROWN : net.minecraft.world.item.DyeColor.GREEN)));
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
     * A jib crane: a stone footing, a mast of dark oak under a little roof, the jib out over the water with a brace under it
     * and a counterweight behind, a drum by the foot, a chain from the jib's end with a hook and a barrel slung on it.
     */
    private void crane(WorldGenLevel level, Crane k, ChunkPos c, BlockPos centre, int base, BlockPos.MutableBlockPos p) {
        int y0 = k.onPier() ? base + CapitalPier.DECK : base + PLAN.level(k.x(), k.z()); // the block it stands on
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
        blocks.add(new Object[] {d.getStepX() * reach, d.getStepZ() * reach, k.height() - 5, s(com.mechanical.village.StorageBarrel.BLOCK.get()).setValue(BlockStateProperties.FACING, Direction.UP)});
        Direction side = d.getClockWise();
        blocks.add(new Object[] {side.getStepX(), side.getStepZ(), foot, s(Blocks.STRIPPED_SPRUCE_LOG).setValue(BlockStateProperties.AXIS, side.getAxis())}); // the drum
        for (Object[] b : blocks) {
            int X = centre.getX() + k.x() + (int) b[0], Z = centre.getZ() + k.z() + (int) b[1];
            if (X < c.getMinBlockX() || X > c.getMaxBlockX() || Z < c.getMinBlockZ() || Z > c.getMaxBlockZ()) continue;
            set(level, p.set(X, y0 + (int) b[2], Z), (BlockState) b[3]);
        }
    }
}
