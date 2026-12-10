package com.mechanical.people;

import com.mechanical.worldgen.TribeVillageStructure;
import com.mechanical.Calendar;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.mechanical.CampAge;
import com.mechanical.DryingRackBlock;
import com.mechanical.HangingRackBlock;
import com.mechanical.KilnBlock;
import com.mechanical.WorldAge;
import com.mechanical.Mechanical;
import com.mechanical.RockBlock;
import com.mechanical.TrampledPathBlock;
import com.mechanical.people.Neighbours.CampInfo;
import com.mechanical.people.Neighbours.Placement;
import com.mechanical.people.Neighbours.Settlement;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BiomeTags;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.item.component.SwingAnimation;
import net.minecraft.world.level.block.BannerBlock;
import net.minecraft.world.level.block.BarrelBlock;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.CampfireBlock;
import net.minecraft.world.level.block.RotatedPillarBlock;
import net.minecraft.world.level.block.entity.BannerBlockEntity;
import net.minecraft.world.level.block.entity.BarrelBlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.DoubleBlockHalf;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.AABB;

/**
 * Tribes that settle near a player camp: after a good night by the fire (TribeVisits) a band may pick a fairly flat,
 * untouched spot {@link #MIN_DIST}-{@link #MAX_DIST} blocks away and build a camp there, block by block, in three stages:
 * <ol>
 * <li>a fire with a ring of stones, two hide tents, a hanging rack, the banner on a pole and a log to sit on (the band
 * carries what this takes);</li>
 * <li>two more tents, drying racks, a barrel of stores and a woodpile;</li>
 * <li>a palisade of sharpened logs (radius {@link #PALISADE_R}) with a gate toward the player camp.</li>
 * </ol>
 * The climate at the site ({@link ClimateZone}) picks the materials: spruce in the cold, oak or spruce in temperate lands,
 * acacia and hide shades where it is warm, jungle wood, bamboo palisades and leaf lean-tos in the jungle.
 * Each stage starts once the stockpile (wood, stone, hides) covers all its blocks; one member at a time builds
 * (BuildCampGoal), paying for each block as it goes down. Woodcutters bring wood (felling trees only with mobGriefing),
 * gatherers stone (FetchStoneGoal), hunters hides (ButcherCarcassGoal; kills hung on the camp's rack first). On top of
 * that a coarse income ({@link #INCOME_TICKS}) stands in for work done while nobody is near: stockpiles grow even when
 * unloaded, but blocks only go down while the camp is loaded. Up to {@link #MAX_NEAR} camps settle by one player camp,
 * one at a time. Members walk to the player camp to trade and to the other camps (ErrandGoal), wearing paths between them.
 */
public final class Settlements {
    public static final int MAX_NEAR = 3, AREA = 150, MIN_DIST = 50, MAX_DIST = 150, CAMP_GAP = 45, SETTLEMENT_GAP = 60, PALISADE_R = 10;
    public static final int WOOD_PER_TRIP = 4, HIDES_PER_KILL = 2, NEWCOMERS = 2, HIDE_WANT = 60;
    static final long SETTLE_GAP = 2L * CampAge.DAY, ABANDON = 3L * CampAge.DAY, ERRAND_MIN = 8000, ERRAND_SPREAD = 8000;
    static final int INCOME_TICKS = 1000;
    /** Phase 8: the stage-4 village goes up over this many game days, as the stores allow; wood and stone to begin with. */
    static final int BIG_DAYS = 40, BIG_WOOD = 20, BIG_STONE = 10;

    /** How much the stores hold of a kind: twice as much once the storehouse of stage 4 stands. */
    static int cap(Settlement s, int kind) {
        return CAP[kind] * (s.ware != null && s.stage >= 4 ? 2 : 1);
    }

    /** How far the camp's own land reaches: its palisade, from stage 4 its outer wall (a Tribe Village's are wider). */
    public static int radius(Settlement s) {
        if (isVillage(s)) return s.stage >= 4 ? StageFour.VILLAGE_R : TribeVillageStructure.WALL_R;
        return s.stage >= 4 ? StageFour.WALL_R : PALISADE_R;
    }

    /** A worldgen Tribe Village that joined the system. */
    public static boolean isVillage(Settlement s) {
        return s.ware != null && s.ware.village;
    }

    /** Founded from worldgen (phase 9): no player camp to walk to or to count against. */
    static boolean wild(Settlement s) {
        return s.anchor.equals(s.centre);
    }

    /**
     * Growing tribes phase 9: the folk of a village or camp generated since then bring it into the system the first time one
     * of them is loaded ({@link Tribesperson#founding}). A Tribe Village joins as a camp whose palisade stands (stage 3), a
     * Tribe Camp as one at stage 1. False while its ground is not all loaded yet (try again later).
     */
    static boolean join(Tribesperson t, List<BlockPos> tents) {
        ServerLevel level = (ServerLevel) t.level();
        BlockPos c = t.home();
        if (c == null || t.group() == null) return true;
        Neighbours data = Neighbours.get(level);
        if (data.settlement(t.group()) != null) return true;
        int r = TribeVillageStructure.HALF;
        if (!level.hasChunksAt(c.offset(-r, 0, -r), c.offset(r, 0, r))) return false;
        TribeVillageStructure.Piece village = TribeVillageStructure.villageAt(level, c);
        if (village != null && village.centre().equals(c)) {
            double a = TribeVillageStructure.gateAngle(village.seed());
            join(level, data, t.group(), c, Direction.getApproximateNearest(Math.cos(a), 0, Math.sin(a)), village.homes(), true);
        } else if (level.getBlockState(c).is(Blocks.CAMPFIRE)) {
            join(level, data, t.group(), c, Direction.from2DDataValue(Math.floorMod(t.group().hashCode(), 4)), tents, false);
        }
        return true;
    }

    static Settlement join(ServerLevel level, Neighbours data, UUID tribe, BlockPos centre, Direction gate, List<BlockPos> homes, boolean village) {
        Warehouse ware = Warehouse.fresh(ClimateZone.of(level.getBiome(centre)).log(level.getBiome(centre).is(BiomeTags.IS_TAIGA)).getBlock().asItem());
        ware.village = village;
        ware.homes.addAll(homes);
        ware.lastMeal = Families.day(level);
        long now = level.getGameTime();
        Settlement s = new Settlement(tribe, centre, centre, gate, village ? 3 : 1, 0, false, List.of(), List.of(), now, now + ERRAND_MIN, List.of(),
                Optional.empty(), WorldAge.npcAge(level.getServer(), tribe), List.of(), Optional.of(ware));
        data.settlements.add(s);
        // the fire and the loose stones round it are the camp's own (stage 4 puts its Fire Pit there)
        for (BlockPos p : BlockPos.betweenClosed(centre.offset(-2, 0, -2), centre.offset(2, 0, 2)))
            if (p.equals(centre) || level.getBlockState(p).getBlock() instanceof RockBlock) s.built.add(p.asLong());
        for (int[] spot : CHEST_SPOTS) { // it stands built already, so its chest does too
            BlockPos at = ground(level, at(s, spot[0], spot[1]));
            if (!level.getBlockState(at).canBeReplaced() || !level.getFluidState(at).isEmpty() || !level.getBlockState(at.below()).isSolid()) continue;
            level.setBlock(at, storeChest(s), Block.UPDATE_ALL);
            s.built.add(at.asLong());
            ware.chest = Optional.of(at.immutable());
            break;
        }
        int people = village ? 12 : 5;
        for (int k = 0; k < 3; k++) ware.add(level, s, ware.item(k, JOIN_STOCK[k]));
        ware.add(level, s, new ItemStack(com.mechanical.wildlife.Wildlife.COOKED_VENISON_SCRAPS.get(), Math.min(64, 2 * FOOD_DAYS * people)));
        ware.people = people;
        if (!village) s.plan = plan(level, s, 2);
        data.setDirty();
        return s;
    }

    /** Where a joining village or camp stands its stores' chest (camp-local; the first free one), and the stores it starts with. */
    private static final int[][] CHEST_SPOTS = {{-4, -2}, {-4, 2}, {4, -3}, {4, 3}, {-5, 0}, {-3, -4}, {3, 4}, {5, -1}, {-6, -3}, {6, 3}};
    private static final int[] JOIN_STOCK = {40, 20, 10};

    /** Whether the stage-4 village is going up. */
    static boolean building(Settlement s) {
        return s.ware != null && s.stage == 3 && s.ware.bigStart > 0;
    }

    /** The stage-4 village has had its share of blocks up to today: the rest waits for tomorrow. */
    private static boolean paced(ServerLevel level, Settlement s) {
        if (!building(s)) return false;
        long days = Families.day(level) - (s.ware.bigStart - 1) + 1;
        return s.step >= days * Math.ceilDiv(s.plan.size(), BIG_DAYS);
    }

    /** The palisade stands and the stores allow: the camp plans its bigger village (stage 4). */
    static void startBig(ServerLevel level, Neighbours data, Settlement s) {
        s.plan = isVillage(s) ? StageFour.aroundVillage(level, s.centre, s.gate, s.tribeInfo().baseColour())
                : StageFour.village(level, s.centre, s.gate, s.tribeInfo().baseColour());
        s.step = 0;
        s.started = true;
        s.ware.bigStart = Families.day(level) + 1;
        for (ServerPlayer p : playersAround(level, s))
            p.sendSystemMessage(Component.translatable("message.mechanical.settlement.stage4_start", s.tribeInfo().name()).withStyle(ChatFormatting.GOLD));
        data.setDirty();
    }

    /** A burnt-out torch of the camp's own, to be lit again, or null. */
    private static Placement relight(ServerLevel level, Settlement s) {
        if (s.stage < 4) return null;
        for (long key : s.built) {
            BlockPos p = BlockPos.of(key);
            if (!level.isLoaded(p)) continue;
            BlockState st = level.getBlockState(p);
            if (st.is(Mechanical.UNLIT_TORCH.get())) return new Placement(p, Blocks.TORCH.defaultBlockState());
            if (st.is(Mechanical.UNLIT_WALL_TORCH.get())) return new Placement(p, Blocks.WALL_TORCH.defaultBlockState()
                    .setValue(net.minecraft.world.level.block.WallTorchBlock.FACING, st.getValue(net.minecraft.world.level.block.WallTorchBlock.FACING)));
        }
        return null;
    }

    private static boolean unlitTorch(BlockState st) {
        return st.is(Mechanical.UNLIT_TORCH.get()) || st.is(Mechanical.UNLIT_WALL_TORCH.get());
    }

    /**
     * The Fire Pit takes the campfire's place: all four blocks at once, the loose stones round the old fire cleared away.
     * False if it can't go in: a player's block in the way, or the stores can't pay.
     */
    private static boolean placePit(ServerLevel level, Settlement s, Placement p) {
        List<BlockPos> clear = new ArrayList<>();
        for (long key : s.built) {
            BlockPos b = BlockPos.of(key);
            if (Math.abs(b.getX() - s.centre.getX()) <= 2 && Math.abs(b.getZ() - s.centre.getZ()) <= 2 && level.getBlockState(b).getBlock() instanceof RockBlock)
                clear.add(b);
        }
        if (!pitRoom(level, s, p.pos(), clear) || !s.ware.take(level, s, cost(p.state()))) return false;
        for (BlockPos b : clear) {
            level.removeBlock(b, false);
            s.built.remove(Long.valueOf(b.asLong()));
        }
        for (int part = 0; part < 4; part++) {
            BlockPos at = StageFour.pitPart(p.pos(), part);
            level.setBlock(at, p.state().setValue(com.mechanical.FirePitBlock.PART, part), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            if (!s.built.contains(at.asLong())) s.built.add(at.asLong());
        }
        return true;
    }

    private static boolean pitRoom(ServerLevel level, Settlement s, BlockPos corner, List<BlockPos> clear) {
        for (int part = 0; part < 4; part++) {
            BlockPos at = StageFour.pitPart(corner, part);
            if (!clear.contains(at) && !free(level, at) && !(at.equals(s.centre) && level.getBlockState(at).is(Blocks.CAMPFIRE))) return false;
        }
        return true;
    }
    static final int[] CAP = {400, 120, 120}, START_EXTRA = {4, 2, 2};
    /** Growing tribes phase 5: days of food for everyone a camp with a Warehouse must have in store to grow; most it stores;
     * hungry days before someone leaves; how far (blocks up or down) a new camp levels ground for a shelter. */
    public static final int FOOD_DAYS = 5, FOOD_CAP = 300, LEAVE_AFTER = 3, LEVEL_MAX = 3;
    /** Loose stones round the fire, as SetUpCampGoal lays them. */
    private static final int[][] RING = {{2, 0}, {-2, 0}, {0, 2}, {0, -2}, {2, 1}, {-1, 2}, {-2, -1}, {1, -2}};

    /** Who is building at each camp right now (tribe -> entity id, last game time), so only one does. Not saved. */
    private static final Map<UUID, long[]> BUILDER = new HashMap<>();
    private static final Map<UUID, Integer> EMPTY_CHECKS = new HashMap<>();

    public static Settlement of(Tribesperson t) {
        return t.level() instanceof ServerLevel level && t.group() != null ? Neighbours.get(level).settlement(t.group()) : null;
    }

    static boolean canSettleNear(Neighbours data, CampInfo info, long now) {
        return data.settlementsNear(info.camp, AREA).stream().filter(s -> !wild(s)).count() < MAX_NEAR && (info.lastSettled < 0 || now - info.lastSettled > SETTLE_GAP)
                && data.visits.stream().noneMatch(v -> v.state == Neighbours.Visit.SEEKING && v.camp.equals(info.camp)); // one band looking for land at a time
    }

    // ---- the site ----

    /** Ground a camp may stand on (anything else on top is someone's build, and the spot is left alone). */
    private static boolean natural(BlockState ground) {
        return ground.is(BlockTags.SUBSTRATE_OVERWORLD) || ground.is(BlockTags.SAND) || ground.is(Blocks.GRAVEL)
                || ground.is(BlockTags.BASE_STONE_OVERWORLD) || ground.getBlock() instanceof TrampledPathBlock || ground.is(Blocks.SNOW_BLOCK);
    }

    static BlockPos ground(ServerLevel level, BlockPos column) {
        return level.getHeightmapPos(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, column);
    }

    /** The flattest fit spot of 32 tries round {@code anchor}, or null. */
    static BlockPos findSite(ServerLevel level, Neighbours data, BlockPos anchor) {
        return findSite(level, data, anchor, anchor, MIN_DIST, MAX_DIST, MAX_DIST);
    }

    /** The flattest fit spot of 32 tries {@code min}-{@code max} blocks round {@code around}, {@link #MIN_DIST}-{@code maxDist} from {@code anchor}; or null. */
    static BlockPos findSite(ServerLevel level, Neighbours data, BlockPos anchor, BlockPos around, int min, int max, int maxDist) {
        RandomSource r = level.getRandom();
        BlockPos best = null;
        int bestScore = Integer.MAX_VALUE;
        for (int i = 0; i < 32; i++) {
            double a = r.nextDouble() * Math.PI * 2, d = min + r.nextDouble() * (max - min);
            int x = around.getX() + (int) (Math.cos(a) * d), z = around.getZ() + (int) (Math.sin(a) * d);
            BlockPos c = new BlockPos(x, 0, z);
            double fromAnchor = horizontal(anchor, c);
            if (fromAnchor < MIN_DIST || fromAnchor > maxDist || CampAge.get(level).camps().stream().anyMatch(cp -> horizontal(cp.centre, c) < CAMP_GAP)
                    || data.settlements.stream().anyMatch(s -> horizontal(s.centre, c) < SETTLEMENT_GAP)) continue;
            int score = siteScore(level, x, z);
            if (score >= 0 && score < bestScore) {
                bestScore = score;
                best = ground(level, c);
            }
        }
        return best;
    }

    private static double horizontal(BlockPos a, BlockPos b) {
        double dx = a.getX() - b.getX(), dz = a.getZ() - b.getZ();
        return Math.sqrt(dx * dx + dz * dz);
    }

    /** How uneven the ground is round x,z (lower is better), or -1 if it won't do: not loaded, water, builds, too steep. */
    private static int siteScore(ServerLevel level, int x, int z) {
        int r = PALISADE_R + 1;
        if (!level.isLoaded(new BlockPos(x - r, 0, z - r)) || !level.isLoaded(new BlockPos(x + r, 0, z + r))
                || !level.isLoaded(new BlockPos(x - r, 0, z + r)) || !level.isLoaded(new BlockPos(x + r, 0, z - r))) return -1;
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), score = 0, trees = 0;
        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                int d2 = dx * dx + dz * dz;
                if (d2 > r * r) continue;
                BlockPos top = ground(level, new BlockPos(x + dx, 0, z + dz));
                BlockState below = level.getBlockState(top.below());
                if (!level.getFluidState(top).isEmpty() || !level.getFluidState(top.below()).isEmpty()) return -1;
                int diff = Math.abs(top.getY() - y);
                boolean core = d2 <= 8 * 8;
                if (below.is(BlockTags.LOGS) || diff > 3) {
                    if (core || ++trees > 14) return -1; // a few trees in the outer ring are fine (the palisade goes round them)
                    continue;
                }
                if (!natural(below) || core && diff > 1) return -1;
                score += diff;
            }
        }
        return score;
    }

    /** The band of a visit becomes the settlers of a new camp at {@code site}; they walk there and build (BuildCampGoal). */
    static Settlement found(ServerLevel level, Neighbours data, Neighbours.Visit v, BlockPos site, List<Tribesperson> members, long now) {
        Direction gate = Direction.getApproximateNearest(v.camp.getX() - site.getX(), 0, v.camp.getZ() - site.getZ());
        Settlement s = new Settlement(v.tribe, v.camp, site, gate, 0, 0, true, List.of(), List.of(), now, now + CampAge.DAY, List.of(), Optional.empty(),
                WorldAge.npcAge(level.getServer(), v.tribe), List.of(), Optional.of(Warehouse.fresh(
                        ClimateZone.of(level.getBiome(site)).log(level.getBiome(site).is(BiomeTags.IS_TAIGA)).getBlock().asItem()))); // built in the tribe's age from the start
        s.plan = plan(level, s, 1);
        int[] cost = cost(s.plan, 0);
        for (int k = 0; k < 3; k++) s.ware.add(level, s, s.ware.item(k, cost[k] + START_EXTRA[k])); // what the band carries
        s.ware.people = members.size();
        s.ware.lastMeal = level.getOverworldClockTime() / Calendar.CLOCK_DAY;
        data.settlements.add(s);
        for (Tribesperson t : members) t.visit = null;
        data.setDirty();
        return s;
    }

    // ---- what each stage builds ----

    /** The world position of camp-local x (toward the player camp) and z (to the right of that). */
    private static BlockPos at(Settlement s, int x, int z) {
        return s.centre.relative(s.gate, x).relative(s.gate.getClockWise(), z);
    }

    static List<Placement> plan(ServerLevel level, Settlement s, int stage) {
        return plan(level, s, stage, ClimateZone.of(level.getBiome(s.centre)));
    }

    /** The blocks of a stage, built of {@code zone}'s materials. */
    static List<Placement> plan(ServerLevel level, Settlement s, int stage, ClimateZone zone) {
        List<Placement> out = new ArrayList<>();
        RandomSource r = RandomSource.create(s.tribe.getLeastSignificantBits() * 31 + stage);
        boolean taiga = level.getBiome(s.centre).is(BiomeTags.IS_TAIGA);
        BlockState log = zone.log(taiga);
        Direction right = s.gate.getClockWise();
        switch (stage) {
            case 1 -> {
                boolean fresh = s.clearing == null; // a rebuild (AgeRebuild) redoes only the shelters
                if (fresh) {
                    BlockState fire = Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true);
                    out.add(new Placement(s.centre, fire));
                    for (int[] o : RING) add(out, level, s, ground(level, s, at(s, o[0], o[1])),
                            Mechanical.LOOSE_STONE.get().defaultBlockState().setValue(RockBlock.SIZE, 1 + r.nextInt(3)));
                    add(out, level, s, ground(level, s, at(s, -4, 0)), com.mechanical.CarcassHauling.HANGING_RACK.get().defaultBlockState()
                            .setValue(HangingRackBlock.FACING, s.gate).setValue(HangingRackBlock.PART, HangingRackBlock.Part.LOWER));
                    if (s.ware != null) add(out, level, s, ground(level, s, at(s, Warehouse.SPOT[0], Warehouse.SPOT[1])), storeChest(s));
                }
                tent(out, level, s, SHELTERS[0][0], SHELTERS[0][1], right.getOpposite(), zone);
                tent(out, level, s, SHELTERS[1][0], SHELTERS[1][1], right, zone);
                if (fresh) {
                    BlockPos pole = ground(level, s, at(s, 3, 3));
                    BlockState stripped = zone.stripped(taiga);
                    if (add(out, level, s, pole, stripped) && add(out, level, s, pole.above(), stripped))
                        add(out, level, s, pole.above(2), Blocks.BANNER.pick(s.tribeInfo().baseColour()).defaultBlockState().setValue(BannerBlock.ROTATION, r.nextInt(16)));
                    add(out, level, s, ground(level, s, at(s, -2, 3)), log.setValue(RotatedPillarBlock.AXIS, s.gate.getAxis()));
                }
            }
            case 2 -> {
                tent(out, level, s, SHELTERS[2][0], SHELTERS[2][1], s.gate, zone);
                tent(out, level, s, SHELTERS[3][0], SHELTERS[3][1], s.gate, zone);
                if (s.clearing == null) {
                    BlockState rack = Mechanical.DRYING_RACK.get().defaultBlockState().setValue(DryingRackBlock.HIDE, DryingRackBlock.HIDE_WET);
                    add(out, level, s, ground(level, s, at(s, 3, -3)), rack.setValue(DryingRackBlock.FACING, s.gate.getClockWise()));
                    add(out, level, s, ground(level, s, at(s, 2, -4)), rack.setValue(DryingRackBlock.FACING, s.gate.getClockWise()));
                    add(out, level, s, ground(level, s, at(s, -3, -3)), Blocks.BARREL.defaultBlockState().setValue(BarrelBlock.FACING, Direction.UP));
                    BlockState pile = log.setValue(RotatedPillarBlock.AXIS, right.getAxis());
                    BlockPos a = ground(level, s, at(s, 4, 4)), b = ground(level, s, at(s, 5, 4));
                    if (add(out, level, s, a, pile) & add(out, level, s, b, pile)) add(out, level, s, a.above(), pile);
                }
                if (s.age >= WorldAge.BRONZE) {
                    // Bronze Age and later: a clay kiln and a quern by the fire
                    BlockState kiln = Mechanical.KILN.get().defaultBlockState().setValue(KilnBlock.FACING, right);
                    BlockPos k = ground(level, s, at(s, WORKSHOP[0][0], WORKSHOP[0][1]));
                    if (free(level, s, k.above()) && add(out, level, s, k, kiln.setValue(KilnBlock.HALF, DoubleBlockHalf.LOWER)))
                        out.add(new Placement(k.above().immutable(), kiln.setValue(KilnBlock.HALF, DoubleBlockHalf.UPPER)));
                    add(out, level, s, ground(level, s, at(s, WORKSHOP[1][0], WORKSHOP[1][1])), com.mechanical.Farming.QUERN.get().defaultBlockState());
                }
            }
            case 3 -> {
                if (s.clearing == null) palisade(out, level, s, zone.post(taiga), zone.stake(taiga));
            }
            default -> {}
        }
        return out;
    }

    /** Adds a block if its spot is free now (air, plants, snow; no water). */
    private static boolean add(List<Placement> out, ServerLevel level, Settlement s, BlockPos pos, BlockState state) {
        if (!level.isLoaded(pos) || !free(level, s, pos)) return false;
        out.add(new Placement(pos.immutable(), state));
        return true;
    }

    private static boolean free(ServerLevel level, BlockPos pos) {
        return level.getBlockState(pos).canBeReplaced() && level.getFluidState(pos).isEmpty();
    }

    /** Free, or one of the camp's own blocks that the rebuild being planned takes down, or (a new camp) something natural it clears first. */
    private static boolean free(ServerLevel level, Settlement s, BlockPos pos) {
        return s.clearing != null && s.clearing.contains(pos.asLong()) || free(level, pos) || obstacle(level, s, pos);
    }

    /**
     * Growing tribes phase 4: something natural a new camp (one with a Warehouse) clears from a spot before building there:
     * leaves that grew, the logs of a tree, a loose stone, plants. Anything else is someone's (a player's) and is never touched.
     */
    static boolean obstacle(ServerLevel level, Settlement s, BlockPos pos) {
        if (s.ware == null || s.built.contains(pos.asLong()) || !level.isLoaded(pos) || !level.getFluidState(pos).isEmpty()) return false;
        BlockState st = level.getBlockState(pos);
        if (st.isAir()) return false;
        if (st.getBlock() instanceof net.minecraft.world.level.block.LeavesBlock) return !st.getValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT);
        if (st.getBlock() instanceof RockBlock) return true;
        if (st.is(BlockTags.LOGS)) {
            BlockPos foot = pos;
            for (int i = 0; i < 40 && level.getBlockState(foot.below()).is(st.getBlock()); i++) foot = foot.below();
            return ChopWoodGoal.naturalTrunk(level, foot);
        }
        return st.is(BlockTags.REPLACEABLE_BY_TREES) || st.is(BlockTags.FLOWERS) || st.is(BlockTags.SAPLINGS);
    }

    /** Ground a new camp may dig away to level a building spot: natural ground or something it clears anyway, never a block of its own or a player's. */
    static boolean diggable(ServerLevel level, Settlement s, BlockPos pos) {
        if (s.ware == null || s.built.contains(pos.asLong()) || !level.isLoaded(pos) || !level.getFluidState(pos).isEmpty()) return false;
        return free(level, pos) || natural(level.getBlockState(pos)) || obstacle(level, s, pos);
    }

    /** The height most of a shelter's ground has (the lower one on a tie): a new camp digs down or fills up to it. */
    static int levelHeight(int[] heights) {
        int best = heights[0], bestN = 0;
        for (int h : heights) {
            int n = 0;
            for (int o : heights) if (o == h) n++;
            if (n > bestN || n == bestN && h < best) {
                best = h;
                bestN = n;
            }
        }
        return best;
    }

    /** The spot of {@code p} (and the two above a Hanging Rack) holding something to clear first, or null. */
    static BlockPos obstacleAt(ServerLevel level, Settlement s, Placement p) {
        if (p.state().isAir()) return !free(level, p.pos()) && diggable(level, s, p.pos()) ? p.pos() : null; // ground to dig away
        int h = p.state().getBlock() instanceof HangingRackBlock ? 3 : 1;
        for (int i = 0; i < h; i++) if (obstacle(level, s, p.pos().above(i))) return p.pos().above(i);
        return null;
    }

    /** The ground of a column, looking through the blocks a rebuild being planned takes down (and the air under them). */
    private static BlockPos ground(ServerLevel level, Settlement s, BlockPos column) {
        BlockPos g = ground(level, column);
        for (int i = 0; i < 40 && obstacle(level, s, g.below()); i++) g = g.below(); // a new camp builds under the tree it fells
        if (s.clearing == null) return g;
        boolean through = false;
        for (int i = 0; i < 8; i++) {
            BlockPos below = g.below();
            boolean ours = s.clearing.contains(below.asLong());
            if (!ours && !(through && free(level, below))) break;
            through |= ours;
            g = below;
        }
        return g;
    }

    /** Camp-local spots of the shelters (stages 1, 1, 2, 2) and of the Bronze Age kiln and quern (stage 2). */
    private static final int[][] SHELTERS = {{0, 5}, {0, -5}, {-5, 4}, {-5, -4}}, WORKSHOP = {{-1, -3}, {1, -3}};
    /** Growing tribes phase 6: where a new camp puts up a shelter for a family without a home, once its four are taken. */
    static final int[][] EXTRA_HOMES = {{-8, 0}};

    /** Homes a new camp has: the shelters of the stages it finished, and the extra ones it put up. */
    static int homeCount(Settlement s) {
        return homes(s).size() + (s.ware == null ? 0 : s.ware.extraHomes);
    }

    /**
     * The homes that are not extras, in order: those that stood when a worldgen camp or village joined, else the stage-1
     * shelters; then (not a village) the stage-2 shelters and the stage-4 houses. Camp-local spots are given as null-height
     * positions in the camp's plane.
     */
    private static List<BlockPos> homes(Settlement s) {
        List<BlockPos> out = new ArrayList<>(s.ware == null ? List.of() : s.ware.homes);
        if (isVillage(s)) return out;
        if (out.isEmpty() && s.stage >= 1) for (int i = 0; i < 2; i++) out.add(at(s, SHELTERS[i][0], SHELTERS[i][1]));
        if (s.stage >= 2) for (int i = 2; i < SHELTERS.length; i++) out.add(at(s, SHELTERS[i][0], SHELTERS[i][1]));
        if (s.stage >= 4) for (int[] h : StageFour.HOUSES) out.add(at(s, h[0], h[1]));
        return out;
    }

    /** The middle (floor) of home {@code i}: one of {@link #homes}, then the extra ones. */
    static BlockPos homePos(ServerLevel level, Settlement s, int i) {
        List<BlockPos> homes = homes(s);
        if (i < homes.size()) {
            BlockPos h = homes.get(i);
            // the houses are roofed over: their floor is the camp's own height, not what the heightmap sees
            boolean house = !isVillage(s) && s.stage >= 4 && i >= homes.size() - StageFour.HOUSES.length;
            return house || s.ware != null && i < s.ware.homes.size() ? h : ground(level, s, h);
        }
        int[] spot = EXTRA_HOMES[Math.min(i - homes.size(), EXTRA_HOMES.length - 1)];
        return ground(level, s, at(s, spot[0], spot[1]));
    }

    /** A family has no home: the camp plans another shelter (a side build, no new stage) if it has room for one. */
    static void planHome(ServerLevel level, Settlement s) {
        if (s.ware == null || !s.ware.extra.isEmpty() || s.stage < 2 || s.ware.extraHomes >= EXTRA_HOMES.length) return;
        int[] spot = EXTRA_HOMES[s.ware.extraHomes];
        List<Placement> out = new ArrayList<>();
        tent(out, level, s, spot[0], spot[1], s.gate, ClimateZone.of(level.getBiome(s.centre)));
        if (out.isEmpty()) {
            s.ware.extraHomes = EXTRA_HOMES.length; // no room there: no more homes
            return;
        }
        s.ware.extra.addAll(out);
    }

    /**
     * Plans the camp's rebuild into {@code age} (AgeRebuild): the shelters (and kiln and quern) of the stages it has finished
     * come down and go up again in that age's style, on the same spots. Its fire, racks, stores, banner and palisade stay.
     * Only blocks the camp built are taken down. Sets the camp's age; the pending stage is planned anew in the new style.
     */
    static List<Neighbours.Job> rebuild(ServerLevel level, Settlement s, int age) {
        Direction right = s.gate.getClockWise();
        s.clearing = new java.util.HashSet<>();
        for (long key : s.built) {
            BlockPos p = BlockPos.of(key);
            int dx = p.getX() - s.centre.getX(), dz = p.getZ() - s.centre.getZ();
            int x = dx * s.gate.getStepX() + dz * s.gate.getStepZ(), z = dx * right.getStepX() + dz * right.getStepZ();
            boolean restyled = false;
            for (int i = 0; i < SHELTERS.length; i++) {
                if (s.stage >= (i < 2 ? 1 : 2) && Math.abs(x - SHELTERS[i][0]) <= 1 && Math.abs(z - SHELTERS[i][1]) <= 1) restyled = true;
            }
            for (int[] w : WORKSHOP) if (s.stage >= 2 && x == w[0] && z == w[1]) restyled = true;
            if (restyled && !level.getBlockState(p).is(Blocks.DIRT)) s.clearing.add(key); // the dirt made up under a shelter stays
        }
        s.age = age;
        ClimateZone zone = ClimateZone.of(level.getBiome(s.centre));
        List<Placement> plan = new ArrayList<>();
        for (int stage = 1; stage <= Math.min(s.stage, 2); stage++) plan.addAll(plan(level, s, stage, zone));
        java.util.Set<Long> planned = new java.util.HashSet<>();
        for (Placement p : plan) planned.add(p.pos().asLong());
        List<Neighbours.Job> jobs = new ArrayList<>();
        s.clearing.stream().filter(k -> !planned.contains(k)).map(BlockPos::of).sorted(Comparator.comparingInt((BlockPos p) -> p.getY()).reversed())
                .forEach(p -> jobs.add(new Neighbours.Job(p, level.getBlockState(p), Blocks.AIR.defaultBlockState()))); // roofs first
        for (Placement p : plan) {
            BlockState now = level.getBlockState(p.pos());
            if (!now.equals(p.state())) jobs.add(new Neighbours.Job(p.pos(), s.clearing.contains(p.pos().asLong()) ? now : Blocks.AIR.defaultBlockState(), p.state()));
        }
        s.clearing = null;
        if (s.stage < 3 && !s.started) {
            s.plan = plan(level, s, s.stage + 1);
            s.step = 0;
        }
        return jobs;
    }

    /**
     * A 3x3 A-frame hide tent centred on camp-local x,z, its open end facing {@code front}: slopes along both sides, the
     * ridge on top, the back closed with a wall of hide, a hide on the floor. Where it is warm a hide shade on four poles
     * instead, in the jungle a lean-to of bamboo and leaves (see {@link ClimateZone}). Uneven ground under it is made up
     * with dirt (one block at most); a tent that doesn't fit is left out.
     */
    private static void tent(List<Placement> out, ServerLevel level, Settlement s, int x, int z, Direction front, ClimateZone zone) {
        BlockPos c = at(s, x, z);
        Direction side = front.getClockWise();
        int y = Integer.MIN_VALUE;
        int[] gs = new int[9];
        for (int a = -1, k = 0; a <= 1; a++) for (int b = -1; b <= 1; b++, k++) y = Math.max(y, gs[k] = ground(level, s, c.relative(front, a).relative(side, b)).getY());
        if (s.ware != null && s.clearing == null) y = levelHeight(gs); // a new camp levels the ground: dug down or filled up to the height most of it has
        List<Placement> fill = new ArrayList<>(), tent = new ArrayList<>();
        boolean hut = s.age >= WorldAge.BRONZE;
        boolean roofed = hut || zone == ClimateZone.WARM || zone == ClimateZone.JUNGLE; // a flat roof 2 up on posts
        for (int a = -1, k = 0; a <= 1; a++) {
            for (int b = -1; b <= 1; b++, k++) {
                BlockPos col = c.relative(front, a).relative(side, b);
                int g = gs[k];
                BlockPos p = new BlockPos(col.getX(), y, col.getZ());
                if (s.ware != null && s.clearing == null) {
                    if (Math.abs(g - y) > LEVEL_MAX || !level.isLoaded(p)) return;
                    for (int h = g - 1; h >= y; h--) { // ground above the floor: dug away, top down
                        BlockPos d = new BlockPos(col.getX(), h, col.getZ());
                        if (!diggable(level, s, d)) return;
                        fill.add(new Placement(d, Blocks.AIR.defaultBlockState()));
                    }
                    for (int h = Math.max(g, y); h <= y + (roofed ? 2 : 1); h++) if (!free(level, s, new BlockPos(col.getX(), h, col.getZ()))) return;
                    for (int h = g; h < y; h++) fill.add(new Placement(new BlockPos(col.getX(), h, col.getZ()), Blocks.COARSE_DIRT.defaultBlockState())); // holes filled up
                    continue;
                }
                if (y - g > 1 || !level.isLoaded(p) || !free(level, s, p) || !free(level, s, p.above())
                        || roofed && !free(level, s, p.above(2))) return;
                if (g < y) fill.add(new Placement(p.below(), Blocks.DIRT.defaultBlockState()));
            }
        }
        BlockPos base = new BlockPos(c.getX(), y, c.getZ());
        if (hut) {
            // Bronze Age and later: a small wattle hut, posts at the corners, daub (mud brick, bamboo) walls with a door toward
            // the fire's side, under a roof of thatch (bark in the cold, packed mud where it is warm, leaves in the jungle)
            BlockState post = zone == ClimateZone.JUNGLE ? Blocks.BAMBOO_BLOCK.defaultBlockState() : zone.stripped(false);
            BlockState wall = switch (zone) {
                case WARM -> Blocks.MUD_BRICKS.defaultBlockState();
                case JUNGLE -> Blocks.BAMBOO_BLOCK.defaultBlockState();
                default -> Blocks.PACKED_MUD.defaultBlockState();
            };
            BlockState top = switch (zone) {
                case TEMPERATE -> Blocks.HAY_BLOCK.defaultBlockState();
                case COLD -> zone.barkRoof(true).setValue(com.mechanical.BarkRoofBlock.FLAT, true);
                case WARM -> Blocks.PACKED_MUD.defaultBlockState();
                case JUNGLE -> Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
            };
            for (int a = -1; a <= 1; a++) {
                for (int b = -1; b <= 1; b++) {
                    BlockPos p = base.relative(front, a).relative(side, b);
                    boolean corner = Math.abs(a) == 1 && Math.abs(b) == 1, open = b == 0 && a >= 0; // the middle and the door
                    if (corner || !open) {
                        tent.add(new Placement(p, corner ? post : wall));
                        tent.add(new Placement(p.above(), corner ? post : wall));
                    }
                }
            }
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) tent.add(new Placement(base.relative(front, a).relative(side, b).above(2), top));
            tent.add(new Placement(base, Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.BROWN).defaultBlockState()));
            out.addAll(fill);
            out.addAll(tent);
            return;
        }
        if (roofed) {
            BlockState pole = zone.fence(false);
            for (int a = -1; a <= 1; a++) {
                for (int b = -1; b <= 1; b++) {
                    BlockPos p = base.relative(front, a).relative(side, b);
                    if (zone == ClimateZone.JUNGLE && a == -1) {
                        tent.add(new Placement(p, Blocks.BAMBOO_BLOCK.defaultBlockState()));
                        tent.add(new Placement(p.above(), Blocks.BAMBOO_BLOCK.defaultBlockState()));
                    } else if (Math.abs(a) == 1 && Math.abs(b) == 1) {
                        tent.add(new Placement(p, pole));
                        tent.add(new Placement(p.above(), pole));
                    }
                }
            }
            // the roof goes on once its posts stand: a hide stretched flat, or leaves
            BlockState top = zone == ClimateZone.WARM ? Blocks.WOOL.pick(net.minecraft.world.item.DyeColor.ORANGE).defaultBlockState()
                    : Blocks.JUNGLE_LEAVES.defaultBlockState().setValue(net.minecraft.world.level.block.LeavesBlock.PERSISTENT, true);
            for (int a = -1; a <= 1; a++) for (int b = -1; b <= 1; b++) tent.add(new Placement(base.relative(front, a).relative(side, b).above(2), top));
            tent.add(new Placement(base, Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.BROWN).defaultBlockState()));
            out.addAll(fill);
            out.addAll(tent);
            return;
        }
        tent.add(new Placement(base.relative(front, -1), People.HIDE_CANVAS.get().defaultBlockState()));
        for (int a = -1; a <= 1; a++) {
            HideTentBlock.End left = a == -1 ? HideTentBlock.End.RIGHT : HideTentBlock.End.NONE, right = a == -1 ? HideTentBlock.End.LEFT : HideTentBlock.End.NONE;
            // the slope on the left (-side) rises toward +side; its back wall is on its right, and the other way round
            tent.add(new Placement(base.relative(front, a).relative(side, -1), People.HIDE_TENT_SLOPE.get().defaultBlockState()
                    .setValue(HideTentBlock.FACING, side).setValue(HideTentBlock.END, left)));
            tent.add(new Placement(base.relative(front, a).relative(side, 1), People.HIDE_TENT_SLOPE.get().defaultBlockState()
                    .setValue(HideTentBlock.FACING, side.getOpposite()).setValue(HideTentBlock.END, right)));
        }
        for (int a = -1; a <= 1; a++) tent.add(new Placement(base.relative(front, a).above(), People.HIDE_TENT_RIDGE.get().defaultBlockState()
                .setValue(HideTentBlock.Ridge.FACING, front).setValue(HideTentBlock.Ridge.CLOSED, a == -1)));
        tent.add(new Placement(base, Blocks.CARPET.pick(net.minecraft.world.item.DyeColor.BROWN).defaultBlockState()));
        out.addAll(fill);
        out.addAll(tent);
    }

    /** A ring of logs, two high with a sharpened top, round the camp; a 3-wide gate toward the player camp with taller posts. */
    private static void palisade(List<Placement> out, ServerLevel level, Settlement s, BlockState log, BlockState sharp) {
        List<int[]> cols = new ArrayList<>();
        int r = PALISADE_R + 1;
        for (int x = -r; x <= r; x++) {
            for (int z = -r; z <= r; z++) {
                double d = Math.sqrt(x * x + z * z);
                if (d >= PALISADE_R - 0.5 && d < PALISADE_R + 0.5 && !(x > 0 && Math.abs(z) <= 1)) cols.add(new int[] {x, z});
            }
        }
        // round from the gate, so the builder walks along the wall
        cols.sort(Comparator.comparingDouble(c -> Math.floorMod((int) Math.round(Math.toDegrees(Math.atan2(c[1], c[0])) * 10), 3600)));
        if (s.ware == null) {
            for (int[] c : cols) {
                BlockPos g = ground(level, at(s, c[0], c[1]));
                if (!level.isLoaded(g) || !natural(level.getBlockState(g.below()))) continue; // a tree or a build in the way
                int h = c[0] > 0 && Math.abs(c[1]) == 2 ? 3 : 2;
                boolean ok = true;
                for (int i = 0; i < h && ok; i++) ok = add(out, level, s, g.above(i), log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y));
                if (ok) add(out, level, s, g.above(h), sharp);
            }
            return;
        }
        // a new camp: trees and plants in the ring are cleared; a column with a player's block in it is left open (a gap)
        s.ware.gaps.clear();
        for (int[] c : cols) {
            BlockPos g = ground(level, s, at(s, c[0], c[1]));
            if (!level.isLoaded(g)) continue;
            int h = c[0] > 0 && Math.abs(c[1]) == 2 ? 3 : 2;
            boolean ok = natural(level.getBlockState(g.below()));
            for (int i = 0; i <= h && ok; i++) ok = level.isLoaded(g.above(i)) && free(level, s, g.above(i));
            if (!ok) {
                s.ware.gaps.add(g.immutable());
                continue;
            }
            for (int i = 0; i < h; i++) out.add(new Placement(g.above(i).immutable(), log.setValue(RotatedPillarBlock.AXIS, Direction.Axis.Y)));
            out.add(new Placement(g.above(h).immutable(), sharp));
        }
    }

    /** The warehouse chest, its front toward the fire. */
    private static BlockState storeChest(Settlement s) {
        return Blocks.CHEST.defaultBlockState().setValue(net.minecraft.world.level.block.ChestBlock.FACING, s.gate);
    }

    /** Wood, stone and hides a block costs. */
    static int[] cost(BlockState s) {
        Block b = s.getBlock();
        if (s.is(Blocks.CHEST)) return new int[] {3, 0, 0};
        if (b instanceof com.mechanical.FirePitBlock) return new int[] {8, 8, 0};
        if (s.is(Blocks.TORCH) || s.is(Blocks.WALL_TORCH)) return new int[] {1, 0, 0};
        if (s.is(Blocks.COBBLESTONE) || s.is(Blocks.MOSSY_COBBLESTONE) || s.is(Blocks.ANDESITE) || s.is(Blocks.STONE)) return new int[] {0, 1, 0};
        if (s.is(Blocks.COARSE_DIRT)) return new int[] {0, 1, 0}; // a new camp's fill: earth and stones out of the stores
        if (b instanceof RockBlock || s.is(Blocks.PACKED_MUD) || s.is(Blocks.MUD_BRICKS) || b instanceof KilnBlock || b instanceof com.mechanical.QuernBlock) return new int[] {0, 1, 0};
        if (s.is(Blocks.HAY_BLOCK) || b instanceof com.mechanical.BarkRoofBlock) return new int[] {1, 0, 0};
        if (b == com.mechanical.EarthBlocks.REED_THATCH.get() || b == com.mechanical.EarthBlocks.REED_THATCH_SLAB.get() || b == com.mechanical.EarthBlocks.REED_THATCH_STAIRS.get()) return new int[] {1, 0, 0};
        if (b == com.mechanical.EarthBlocks.TURF_ROOF.get() || b == com.mechanical.EarthBlocks.TURF.get() || b == com.mechanical.EarthBlocks.TURF_SLAB.get() || b == com.mechanical.EarthBlocks.TURF_STAIRS.get() || b == com.mechanical.EarthBlocks.WATTLE_AND_DAUB.get()) return new int[] {0, 1, 0};
        if (s.is(Blocks.CAMPFIRE)) return new int[] {2, 0, 0};
        if (b instanceof HangingRackBlock) return new int[] {4, 0, 0};
        if (b instanceof DryingRackBlock) return new int[] {2, 0, 1};
        if (s.is(Blocks.BARREL)) return new int[] {3, 0, 0};
        if (b == People.HIDE_CANVAS.get() || b instanceof HideTentBlock || b instanceof HideTentBlock.Ridge || b instanceof HideFlapBlock || s.is(BlockTags.WOOL_CARPETS)
                || s.is(BlockTags.WOOL) || s.is(BlockTags.BANNERS)) return new int[] {0, 0, 1};
        if (s.is(BlockTags.LOGS) || s.is(BlockTags.BAMBOO_BLOCKS) || s.is(BlockTags.WOODEN_FENCES) || b instanceof SharpenedLogBlock) return new int[] {1, 0, 0};
        return new int[] {0, 0, 0};
    }

    /** What the rest of a plan (from {@code from}) costs in all. */
    static int[] cost(List<Placement> plan, int from) {
        int[] sum = new int[3];
        for (int i = from; i < plan.size(); i++) {
            int[] c = cost(plan.get(i).state());
            for (int k = 0; k < 3; k++) sum[k] += c[k];
        }
        return sum;
    }

    /** A camp with a Warehouse grows only with {@link #FOOD_DAYS} days' food for everyone in store; older camps need none. */
    static boolean fed(Settlement s) {
        return s.ware == null || s.ware.food >= FOOD_DAYS * Math.max(1, s.ware.people);
    }

    private static boolean covers(Settlement s, int[] cost) {
        return s.stock[0] >= cost[0] && s.stock[1] >= cost[1] && s.stock[2] >= cost[2];
    }

    // ---- building ----

    /** One builder at a time per camp: true if {@code mob} is (now) it. */
    static boolean claim(Settlement s, Tribesperson mob, long now) {
        return claim(s.tribe, mob, now);
    }

    /** One builder at a time per tribe (camp building and AgeRebuild): true if {@code mob} is (now) it. */
    static boolean claim(UUID tribe, Tribesperson mob, long now) {
        long[] cur = BUILDER.get(tribe);
        if (cur != null && cur[0] != mob.getId() && now - cur[1] < 200) return false;
        BUILDER.put(tribe, new long[] {mob.getId(), now});
        return true;
    }

    /** The next block to put down: the fire if it is gone, else the plan's next block once the stage has started. Null if none or not affordable. */
    static Placement nextJob(ServerLevel level, Settlement s) {
        if (s.hasFire() && level.isLoaded(s.centre) && !level.getBlockState(s.centre).is(Blocks.CAMPFIRE) && free(level, s.centre))
            return s.stock[0] >= 2 ? new Placement(s.centre, Blocks.CAMPFIRE.defaultBlockState().setValue(CampfireBlock.LIT, true)) : null;
        if (s.ware != null && s.stage >= 1 && s.ware.chest.isEmpty()) { // the warehouse chest is gone: a new one before anything else
            BlockPos at = ground(level, at(s, Warehouse.SPOT[0], Warehouse.SPOT[1]));
            if (level.isLoaded(at) && free(level, at)) return s.stock[0] >= 3 ? new Placement(at, storeChest(s)) : null;
        }
        Placement torch = relight(level, s);
        if (torch != null) return torch;
        boolean waits = paced(level, s);
        if (s.ware != null && !s.ware.extra.isEmpty() && (!s.started || s.step >= s.plan.size() || waits)) { // a side build (a new home)
            Placement p = s.ware.extra.get(0);
            return covers(s, cost(p.state())) ? p : null;
        }
        if (!s.started || s.step >= s.plan.size() || waits) return null;
        Placement p = s.plan.get(s.step);
        return covers(s, cost(p.state())) ? p : null;
    }

    /** {@code by} puts {@code p} down (or finds its spot taken and moves on). Pays for it; finishing a plan finishes the stage. */
    static void place(ServerLevel level, Settlement s, Placement p, Tribesperson by) {
        Neighbours data = Neighbours.get(level);
        boolean planStep = s.step < s.plan.size() && s.plan.get(s.step) == p;
        if (!planStep && s.ware != null && !s.ware.extra.isEmpty() && s.ware.extra.get(0) == p) {
            sideStep(level, data, s, p, by);
            return;
        }
        if (!level.isLoaded(p.pos())) return;
        BlockState state = p.state();
        BlockState now = level.getBlockState(p.pos());
        if (!planStep && unlitTorch(now)) { // lit again, no new torch needed
            level.setBlock(p.pos(), state, Block.UPDATE_ALL);
            level.playSound(null, p.pos(), net.minecraft.sounds.SoundEvents.FLINTANDSTEEL_USE, SoundSource.BLOCKS, 0.5F, 1.2F);
            if (by != null) by.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
            return;
        }
        boolean big = planStep && building(s);
        if (big && state.getBlock() instanceof com.mechanical.FirePitBlock) {
            // not paid for yet: wait. A player's block where it goes: left out
            if (placePit(level, s, p) || covers(s, cost(state))) advance(level, data, s);
            return;
        }
        // the village's floors, paths and bedded stones take the place of the turf
        boolean swap = big && now.is(net.minecraft.tags.BlockTags.SUBSTRATE_OVERWORLD) && !s.built.contains(p.pos().asLong());
        if (state.isAir()) { // ground dug away to level a spot (a new camp): BuildCampGoal breaks it first
            if (!free(level, p.pos()) && diggable(level, s, p.pos())) return;
            if (planStep) advance(level, data, s);
            return;
        }
        boolean rack = state.getBlock() instanceof HangingRackBlock;
        if (!swap && (!free(level, p.pos()) || rack && (!free(level, p.pos().above()) || !free(level, p.pos().above(2))))) {
            if (obstacleAt(level, s, p) != null) return; // a new camp clears it first (BuildCampGoal)
            if (s.ware != null && s.stage >= 2 && planStep && !big && palisadePiece(state)) gap(level, s, p.pos());
            if (planStep) advance(level, data, s); // something is in the way now: leave it out
            return;
        }
        int[] c = cost(state);
        if (s.ware != null) {
            if (!s.ware.take(level, s, c)) return;
        } else {
            if (!covers(s, c)) return;
            for (int k = 0; k < 3; k++) s.stock[k] -= c[k];
        }
        if (state.is(Blocks.CAMPFIRE) && state.hasProperty(com.mechanical.Campfires.EMBERS)) state = state.setValue(com.mechanical.Campfires.EMBERS, false);
        // the village's pieces come in their final shape: no neighbour pops off a half-built bed, rack or torch
        level.setBlock(p.pos(), state, big ? Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE : Block.UPDATE_ALL);
        if (!swap) s.built.add(p.pos().asLong()); // earth is nobody's: digging up a path is no theft
        if (state.is(net.minecraft.tags.BlockTags.LOGS)) com.mechanical.PlacedLogs.add(level, p.pos());
        if (rack) {
            level.setBlock(p.pos().above(), state.setValue(HangingRackBlock.PART, HangingRackBlock.Part.MIDDLE), Block.UPDATE_ALL);
            level.setBlock(p.pos().above(2), state.setValue(HangingRackBlock.PART, HangingRackBlock.Part.UPPER), Block.UPDATE_ALL);
            s.built.add(p.pos().above().asLong());
            s.built.add(p.pos().above(2).asLong());
            s.rack = Optional.of(p.pos().immutable());
        }
        if (s.ware != null && state.is(Blocks.CHEST)) {
            s.ware.chest = Optional.of(p.pos().immutable());
            s.ware.flush(level, s); // what waited in the buffer goes in
            for (ServerPlayer pl : playersAround(level, s)) TribeVisits.award(pl, "tribe_warehouse");
        }
        if (level.getBlockEntity(p.pos()) instanceof BannerBlockEntity banner) banner.applyComponentsFromItemStack(s.tribeInfo().banner(level.registryAccess()));
        if (level.getBlockEntity(p.pos()) instanceof BarrelBlockEntity barrel) {
            barrel.setItem(0, new ItemStack(com.mechanical.wildlife.Wildlife.COOKED_VENISON_SCRAPS.get(), 6));
            barrel.setItem(4, new ItemStack(Items.FLINT, 5));
            barrel.setItem(9, new ItemStack(Mechanical.CORDAGE.get(), 3));
            barrel.setItem(13, new ItemStack(Mechanical.SCRAPED_HIDE.get(), 2));
        }
        var sound = state.getSoundType();
        level.playSound(null, p.pos(), sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
        if (by != null) by.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        if (planStep) advance(level, data, s);
        data.setDirty();
    }

    private static void advance(ServerLevel level, Neighbours data, Settlement s) {
        boolean firstFire = s.stage == 0 && s.step == 0;
        s.step++;
        data.setDirty();
        if (firstFire) settled(level, s);
        if (s.step < s.plan.size()) return;
        if (s.stage >= 3 && !building(s)) { // closing gaps in a finished palisade: no new stage
            s.plan = new ArrayList<>();
            s.step = 0;
            s.started = false;
        } else stageDone(level, s);
    }

    /** One block of a side build: put down (or left out when someone's block took the spot); the last one finishes the home. */
    private static void sideStep(ServerLevel level, Neighbours data, Settlement s, Placement p, Tribesperson by) {
        BlockState state = p.state();
        if (!level.isLoaded(p.pos())) return;
        if (state.isAir()) {
            if (!free(level, p.pos()) && diggable(level, s, p.pos())) return; // dug first (BuildCampGoal)
        } else if (!free(level, p.pos())) {
            if (obstacleAt(level, s, p) != null) return; // cleared first
        } else {
            if (!s.ware.take(level, s, cost(state))) return;
            level.setBlock(p.pos(), state, Block.UPDATE_ALL);
            s.built.add(p.pos().asLong());
            if (state.is(net.minecraft.tags.BlockTags.LOGS)) com.mechanical.PlacedLogs.add(level, p.pos());
            var sound = state.getSoundType();
            level.playSound(null, p.pos(), sound.getPlaceSound(), SoundSource.BLOCKS, (sound.getVolume() + 1) / 2, sound.getPitch() * 0.8F);
            if (by != null) by.swing(InteractionHand.MAIN_HAND, SwingAnimation.DEFAULT);
        }
        s.ware.extra.remove(0);
        if (s.ware.extra.isEmpty()) s.ware.extraHomes++; // the new home stands
        data.setDirty();
    }

    private static boolean palisadePiece(BlockState st) {
        return st.getBlock() instanceof SharpenedLogBlock || st.is(BlockTags.BAMBOO_BLOCKS)
                || st.is(BlockTags.LOGS) && st.hasProperty(RotatedPillarBlock.AXIS) && st.getValue(RotatedPillarBlock.AXIS) == Direction.Axis.Y;
    }

    /** A player's block stands where the palisade goes: the column stays open, and the camp's Elder says so to the players about. */
    private static void gap(ServerLevel level, Settlement s, BlockPos at) {
        if (s.ware.gaps.stream().anyMatch(g -> g.getX() == at.getX() && g.getZ() == at.getZ())) return;
        s.ware.gaps.add(at.immutable());
        tellGaps(level, s, List.of(at));
    }

    private static void tellGaps(ServerLevel level, Settlement s, List<BlockPos> gaps) {
        if (gaps.isEmpty()) return;
        String where = gaps.stream().limit(3).map(g -> g.getX() + " " + g.getY() + " " + g.getZ()).collect(java.util.stream.Collectors.joining(", "));
        Component line = Component.translatable("chat.mechanical.tribesperson.palisade_gap", where);
        Tribesperson elder = level.getEntitiesOfClass(Tribesperson.class, new AABB(s.centre).inflate(64, 32, 64),
                t -> s.tribe.equals(t.group()) && t.role() == TribeRole.ELDER && t.isAlive()).stream().findFirst().orElse(null);
        for (ServerPlayer p : playersAround(level, s)) {
            if (elder != null) elder.say(p, line);
            else p.sendSystemMessage(s.tribeInfo().name().copy().append(": ").append(line).withStyle(ChatFormatting.GOLD));
        }
    }

    /** The fire burns at the new camp: everyone in the group lives here now. */
    private static void settled(ServerLevel level, Settlement s) {
        for (Tribesperson t : level.getEntitiesOfClass(Tribesperson.class, new AABB(s.centre).inflate(96, 48, 96), t -> s.tribe.equals(t.group()))) t.settleAt(s.centre);
        Component dir = TribeVisits.direction(s.anchor, s.centre);
        for (ServerPlayer p : playersAround(level, s)) {
            p.sendSystemMessage(Component.translatable("message.mechanical.settlement.founded", s.tribeInfo().name(), dir).withStyle(ChatFormatting.GOLD));
            TribeVisits.award(p, "tribe_neighbours");
        }
    }

    private static List<ServerPlayer> playersAround(ServerLevel level, Settlement s) {
        return level.players().stream().filter(p -> !p.isSpectator() && (p.blockPosition().closerThan(s.centre, 160) || p.blockPosition().closerThan(s.anchor, 160))).toList();
    }

    private static void stageDone(ServerLevel level, Settlement s) {
        s.stage++;
        s.step = 0;
        s.started = false;
        s.plan = s.stage < 3 ? plan(level, s, s.stage + 1) : new ArrayList<>();
        if (s.stage == 3 && s.ware != null) tellGaps(level, s, s.ware.gaps); // done, but open where a player's blocks stand
        if (s.stage == 4) for (ServerPlayer p : playersAround(level, s)) TribeVisits.award(p, "tribe_big_village");
        if (s.ware != null && s.stage >= 2) for (ServerPlayer p : playersAround(level, s)) TribeVisits.award(p, "tribe_fed");
        if (s.stage >= 2) {
            for (ServerPlayer p : playersAround(level, s)) {
                p.sendSystemMessage(Component.translatable("message.mechanical.settlement.stage" + s.stage, s.tribeInfo().name()).withStyle(ChatFormatting.GOLD));
                if (s.stage == 3) TribeVisits.award(p, "tribe_palisade");
            }
            // word spreads: a few more of the tribe come to live here
            if (level.isPositionEntityTicking(s.centre)) {
                RandomSource r = level.getRandom();
                for (int i = 0; i < NEWCOMERS; i++) {
                    double a = r.nextDouble() * Math.PI * 2;
                    TribeRole fav = s.tribeInfo().specialty.role;
                    TribeRole role = fav != null && r.nextBoolean() ? fav // the tribe's speciality draws more hands
                            : switch (r.nextInt(3)) { case 0 -> TribeRole.GATHERER; case 1 -> TribeRole.WOODCUTTER; default -> TribeRole.HUNTER; };
                    TribeVisits.spawn(level, s.centre.offset((int) (Math.cos(a) * 18), 0, (int) (Math.sin(a) * 18)), role, s.centre, s.tribe, false);
                }
            }
        }
    }

    // ---- the stockpile ----

    /** A member brought something in: to the stockpile, or (a camp with a Warehouse) into their own pack, the rest straight into the stores. */
    static void deliver(Tribesperson t, int kind, int amount) {
        Settlement s = of(t);
        if (s == null || t.home() == null) return;
        if (s.ware != null) {
            if (s.stock[kind] >= cap(s, kind)) return; // the stores are full of it: left where it lay
            ItemStack rest = t.pack.addItem(s.ware.item(kind, amount));
            if (!rest.isEmpty()) s.ware.add((ServerLevel) t.level(), s, rest);
        } else s.stock[kind] = Math.min(cap(s, kind), s.stock[kind] + amount);
        Neighbours.get((ServerLevel) t.level()).setDirty();
    }

    /** Hunters of a camp hunt only while it wants hides; others (camps from worldgen, bands) as before. */
    static boolean wantsGame(Tribesperson t) {
        Settlement s = of(t);
        return s == null || s.stock[Settlement.HIDES] < HIDE_WANT || s.ware != null && s.ware.food < 2 * FOOD_DAYS * Math.max(1, s.ware.people);
    }

    // ---- every few seconds (from TribeVisits) ----

    static void tick(ServerLevel level, Neighbours data, long now) {
        long dayTime = level.getOverworldClockTime() % Calendar.CLOCK_DAY;
        for (Settlement s : List.copyOf(data.settlements)) {
            if (s.hasFire() && now % INCOME_TICKS == 0) {
                // the work of a day nobody watched: a little of everything (blocks only go down while loaded)
                income(level, s, 0, 2);
                if (now % (2 * INCOME_TICKS) == 0) {
                    income(level, s, 1, 1);
                    income(level, s, 2, 1);
                    if (s.ware != null && s.ware.food < FOOD_CAP) // what the hunters, fishers and gatherers bring in, a little at a time
                        s.ware.add(level, s, new ItemStack(com.mechanical.wildlife.Wildlife.COOKED_VENISON_SCRAPS.get(), isVillage(s) ? 2 : 1));
                }
                data.setDirty();
            }
            if (!s.started && (s.stage < 3 || s.ware != null) && !s.plan.isEmpty() && covers(s, cost(s.plan, s.step)) && (s.stage >= 3 || fed(s))) {
                s.started = true;
                data.setDirty();
            }
            if (now % 600 != 0) continue;
            if (!s.hasFire() && now - s.founded > ABANDON) {
                remove(data, s); // the settlers never got there
                continue;
            }
            if (s.ware != null && s.hasFire()) meal(level, data, s);
            if (!level.isPositionEntityTicking(s.centre)) continue;
            if (s.ware != null) s.ware.flush(level, s); // also notices a chest that was broken or emptied
            if (s.ware != null && s.stage >= 3 && !s.ware.gaps.isEmpty() && s.plan.isEmpty()) { // a gap whose block is gone gets its post
                s.plan = plan(level, s, 3);
                s.step = 0;
                data.setDirty();
            }
            int out = (isVillage(s) ? StageFour.VILLAGE_R : StageFour.WALL_R) + 6;
            if (s.ware != null && s.stage == 3 && s.ware.bigStart == 0 && s.plan.isEmpty() && fed(s) && s.stock[0] >= BIG_WOOD && s.stock[1] >= BIG_STONE
                    && level.hasChunksAt(s.centre.offset(-out, 0, -out), s.centre.offset(out, 0, out)))
                startBig(level, data, s);
            List<Tribesperson> members = level.getEntitiesOfClass(Tribesperson.class, new AABB(s.centre).inflate(64, 32, 64), t -> s.tribe.equals(t.group()) && t.isAlive() && !t.role().caravan());
            if (members.isEmpty() && s.hasFire()) {
                if (EMPTY_CHECKS.merge(s.tribe, 1, Integer::sum) >= 3) remove(data, s); // all gone: the camp stands empty
                continue;
            }
            EMPTY_CHECKS.remove(s.tribe);
            if (s.ware != null) {
                s.ware.people = members.size();
                if (s.ware.hungry >= LEAVE_AFTER) leave(level, s, members);
                Families.tick(level, data, s, members);
                nameTraders(members);
                TribeCaravans.tick(level, data, s, now);
            }
            if (s.hasFire() && now >= s.nextErrand && dayTime >= 2000 && dayTime < 7000) errand(level, data, s, members, now);
        }
    }

    public static final int PEOPLE_PER_TRADER = 6, MAX_TRADERS = 3;

    /** The camp has a trader for every few people (phase 11); one more takes it up at a time, keeping their own work. */
    static void nameTraders(List<Tribesperson> members) {
        if (members.stream().filter(t -> t.campTrader).count() >= Math.min(MAX_TRADERS, members.size() / PEOPLE_PER_TRADER)) return;
        members.stream().filter(t -> !t.campTrader && !t.isBaby() && t.home() != null && t.role() != TribeRole.ELDER && t.role() != TribeRole.HUNTER)
                .findFirst().ifPresent(Tribesperson::becomeTrader);
    }

    /** Once a day everyone eats a portion out of the stores; short of it, they go hungry (and after LEAVE_AFTER days someone leaves). */
    static void meal(ServerLevel level, Neighbours data, Settlement s) {
        long day = level.getOverworldClockTime() / Calendar.CLOCK_DAY;
        if (day <= s.ware.lastMeal) return;
        s.ware.lastMeal = day;
        int want = Math.max(1, s.ware.people);
        s.ware.hungry = s.ware.eat(level, s, want) < want ? s.ware.hungry + 1 : 0;
        data.setDirty();
    }

    /** Too long hungry: one of them (never the Elder, never the last) moves away for good. */
    private static void leave(ServerLevel level, Settlement s, List<Tribesperson> members) {
        Tribesperson who = members.stream().filter(t -> t.role() != TribeRole.ELDER && !t.isBaby() && t.employer == null).findFirst().orElse(null);
        if (who == null || members.size() <= 1) return;
        Families.gone(who);
        who.discard();
        s.ware.people = members.size() - 1;
        s.ware.hungry = LEAVE_AFTER - 1; // another goes after one more hungry day
        for (ServerPlayer p : playersAround(level, s))
            p.sendSystemMessage(Component.translatable("message.mechanical.settlement.hungry", s.tribeInfo().name()).withStyle(ChatFormatting.GOLD));
    }

    private static void income(ServerLevel level, Settlement s, int kind, int amount) {
        int n = Math.min(amount, cap(s, kind) - s.stock[kind]);
        if (n <= 0) return;
        if (s.ware != null) s.ware.add(level, s, s.ware.item(kind, n));
        else s.stock[kind] += n;
    }

    private static void remove(Neighbours data, Settlement s) {
        data.settlements.remove(s);
        Relations.forget(data, s);
        BUILDER.remove(s.tribe);
        EMPTY_CHECKS.remove(s.tribe);
        data.setDirty();
    }

    /** Someone walks over: a trader to the player camp, or a visit to another camp nearby. */
    static void errand(ServerLevel level, Neighbours data, Settlement s, List<Tribesperson> members, long now) {
        RandomSource r = level.getRandom();
        s.nextErrand = now + ERRAND_MIN + r.nextInt((int) ERRAND_SPREAD);
        data.setDirty();
        Tribe tribe = s.tribeInfo();
        List<ServerPlayer> players = TribeVisits.playersNear(level, s.anchor, TribeVisits.PLAYER_RANGE);
        boolean trade = !wild(s) && !players.isEmpty() && players.stream().noneMatch(tribe::hostileTo) && players.stream().anyMatch(tribe::trades);
        List<Settlement> others = data.settlementsNear(s.centre, s.ware != null ? Relations.RANGE : 300).stream().filter(o -> o != s && o.hasFire()).toList();
        BlockPos target;
        if (trade && (others.isEmpty() || r.nextBoolean())) target = TribeVisits.campFire(level, s.anchor);
        else if (!others.isEmpty()) {
            target = others.get(r.nextInt(others.size())).centre;
            trade = false;
        } else return;
        BlockPos there = target;
        Settlement host = trade ? null : others.stream().filter(o -> o.centre.equals(there)).findFirst().orElse(null);
        if (host != null && !level.isPositionEntityTicking(target)) { // nobody can walk there out of sight: the visit just counts
            Relations.befriend(level, data, s, host, Relations.VISIT_GAIN);
            return;
        }
        boolean asTrader = trade;
        List<Tribesperson> free = members.stream().filter(t -> t.home() != null && !t.isBaby() && t.employer == null && t.errand == null && t.visit == null && t.getTarget() == null
                && (!asTrader || t.role() != TribeRole.HUNTER)).toList();
        if (free.isEmpty()) return;
        Tribesperson who = free.stream().filter(t -> asTrader && (t.campTrader || t.role() == TribeRole.ELDER))
                .min(java.util.Comparator.comparing(t -> !t.campTrader)).orElse(free.get(r.nextInt(free.size())));
        who.errand = new ErrandGoal.Errand(target.immutable(), trade, now);
    }

    static Component describe(Settlement s) {
        int[] need = cost(s.plan, s.step);
        return s.tribeInfo().name().copy().append(String.format(" camp at %s: stage %d/4, %s %d/%d, stock wood %d stone %d hides %d, needs wood %d stone %d hides %d",
                s.centre.toShortString(), s.stage, s.stage >= 4 || s.stage == 3 && !building(s) ? "complete" : s.started ? "building" : "saving for", s.step, s.plan.size(),
                s.stock[0], s.stock[1], s.stock[2], need[0], need[1], need[2]))
                .append(s.ware == null ? "" : String.format(", food %d (needs %d), %d people, hungry %d days", s.ware.food, FOOD_DAYS * Math.max(1, s.ware.people), s.ware.people, s.ware.hungry));
    }

    private Settlements() {}
}
