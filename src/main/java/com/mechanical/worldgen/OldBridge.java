package com.mechanical.worldgen;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.WorldGenLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.VineBlock;
import net.minecraft.world.level.block.WallBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;

/**
 * The Old Bridge (docs/warded-wood-ruins-plan.md §4): where a fixed road inside The Old Ward crosses water, its straight
 * stone bridge (StoneBridge, `stone-bridges`) stands as the Ward's own, centuries old: the stone mossy and cracked, the
 * parapet broken through in long gaps, one or two bites out of the deck's edge with their stones down in the river,
 * vines hanging off the cornice. The walking lanes inside the parapets are left whole, so the road stays a road.
 * Every block follows from the bridge's plan and its own position, so it weathers chunk by chunk like the bridge is built.
 */
final class OldBridge {
    /** How far inside the wall's line a bridge must stand to be the Ward's. */
    static final int INSIDE = 24;

    /** Whether this bridge of road r is one of the Ward's: a main road's, inside the wall. */
    static boolean old(WardLine line, RoadNetwork.Road r, StoneBridge.Plan p) {
        if (line == null || !r.main()) return false;
        BlockPos mid = p.at(p.length() / 2, 0, 0);
        return line.distance(mid.getX(), mid.getZ()) < -INSIDE;
    }

    /** Trails.draw's hook: weathers the part of bridge p inside clip if it is one of the Ward's. */
    static void weather(WorldGenLevel level, RoadNetwork.Road r, StoneBridge.Plan p, BoundingBox clip) {
        if (r.main() && old(WardLine.of(level), r, p)) ruin(level, p, clip);
    }

    private static long key(StoneBridge.Plan p) {
        return Trails.mix(p.x0() * 341873128712L + p.z0() * 132897987541L + p.length());
    }

    /** 0..1 from the bridge and a position. */
    private static double hash(long key, int u, int v, int salt) {
        return (Trails.mix(key + u * 0x9E3779B97F4A7C15L + v * 0xC2B2AE3D27D4EB4FL + salt * 0x165667B19E3779F9L) >>> 11) * 0x1.0p-53;
    }

    /** The stretches (u from, u to, side) where the parapet and the deck's edge broke away: one or two, never at the ends. */
    static List<int[]> breaches(StoneBridge.Plan p) {
        long k = key(p);
        List<int[]> out = new ArrayList<>();
        int n = p.length();
        if (n < 14) return out;
        int count = n >= 30 ? 2 : 1;
        for (int i = 0; i < count; i++) {
            int len = 3 + (int) (hash(k, i, 0, 1) * 4);
            int from = 4 + (int) (hash(k, i, 0, 2) * (n - 8 - len));
            int side = hash(k, i, 0, 3) < 0.5 ? -1 : 1;
            out.add(new int[] {from, from + len - 1, side});
        }
        return out;
    }

    static boolean inBreach(List<int[]> breaches, int u, int v) {
        for (int[] b : breaches) if (u >= b[0] && u <= b[1] && Integer.signum(v) == b[2]) return true;
        return false;
    }

    /** Weathers the columns of the bridge inside clip. */
    static void ruin(WorldGenLevel level, StoneBridge.Plan p, BoundingBox clip) {
        long k = key(p);
        List<int[]> breaches = breaches(p);
        int half = p.half(), side = half + 2;
        for (int u = 0; u < p.length(); u++)
            for (int v = -side; v <= side; v++) {
                BlockPos c = p.at(u, 0, v);
                if (c.getX() < clip.minX() || c.getX() > clip.maxX() || c.getZ() < clip.minZ() || c.getZ() > clip.maxZ()) continue;
                int deck = p.h()[u] / 2 - 1, av = Math.abs(v);
                boolean end = u < 2 || u > p.length() - 3;
                // moss and cracks on every stone of the column
                int bottom = Math.max(p.floor()[u], deck - 40);
                for (int y = deck + 3; y >= bottom; y--) weatherBlock(level, p.at(u, y, v), hash(k, u, v, 100 + y));
                if (end) continue;
                boolean breach = inBreach(breaches, u, v);
                if (av == half) {
                    int wy = (p.h()[u] + 1) / 2;
                    if (breach && p.towerAt(u) < 0) { // the parapet and the deck's edge are gone, down to the arch's ring
                        for (int y = wy + 1; y >= deck - 1; y--) set(level, p.at(u, y, v), Blocks.AIR.defaultBlockState());
                        rubbleBelow(level, p, clip, u, v + Integer.signum(v) * (1 + (int) (hash(k, u, v, 7) * 3)), hash(k, u, v, 8));
                    } else if (hash(k, u, v, 4) < 0.22) { // a stone knocked out of the parapet
                        set(level, p.at(u, wy, v), Blocks.AIR.defaultBlockState());
                        set(level, p.at(u, wy + 1, v), Blocks.AIR.defaultBlockState());
                    } else if (hash(k, u, v, 5) < 0.3) { // a post lost its cap
                        BlockState cap = level.getBlockState(p.at(u, wy + 1, v));
                        if (cap.getBlock() instanceof SlabBlock) set(level, p.at(u, wy + 1, v), Blocks.AIR.defaultBlockState());
                    }
                    // a broken coping stone lies on the deck beside the gap
                    if (!breach && (inBreach(breaches, u - 1, v) || inBreach(breaches, u + 1, v)) && hash(k, u, v, 9) < 0.7) {
                        BlockPos on = p.at(u, deck + 1, v - Integer.signum(v));
                        if (level.getBlockState(on).isAir())
                            set(level, on, Blocks.MOSSY_STONE_BRICK_SLAB.defaultBlockState());
                    }
                } else if (av == half + 1 && (breach || inBreach(breaches, u, v - Integer.signum(v)))) { // the cornice went with the edge
                    set(level, p.at(u, deck, v), Blocks.AIR.defaultBlockState());
                } else if (av == half + 1 && hash(k, u, v, 6) < 0.3) { // vines off the cornice
                    int len = 2 + (int) (hash(k, u, v, 10) * 6);
                    Direction toward = p.across(v > 0 ? -1 : 1);
                    for (int i = 1; i <= len; i++) {
                        BlockPos q = p.at(u, deck - i, v);
                        if (!level.getBlockState(q).isAir()) break;
                        BlockPos wall = q.relative(toward);
                        boolean side2 = level.getBlockState(wall).isFaceSturdy(level, wall, toward.getOpposite());
                        BlockState vine = Blocks.VINE.defaultBlockState().setValue(VineBlock.UP, i == 1);
                        if (side2) vine = vine.setValue(VineBlock.getPropertyForFace(toward), true);
                        else if (i > 1) break;
                        set(level, q, vine);
                    }
                }
            }
    }

    /** Mossy and cracked stone, by chance: whatever shape the block has is kept. */
    private static void weatherBlock(WorldGenLevel level, BlockPos at, double roll) {
        BlockState s = level.getBlockState(at);
        Block to = null;
        if (s.is(Blocks.STONE_BRICKS)) to = roll < 0.3 ? Blocks.MOSSY_STONE_BRICKS : roll < 0.48 ? Blocks.CRACKED_STONE_BRICKS : null;
        else if (s.is(Blocks.COBBLESTONE)) to = roll < 0.4 ? Blocks.MOSSY_COBBLESTONE : null;
        else if (s.is(Blocks.STONE_BRICK_STAIRS)) to = roll < 0.35 ? Blocks.MOSSY_STONE_BRICK_STAIRS : null;
        else if (s.is(Blocks.STONE_BRICK_SLAB)) to = roll < 0.35 ? Blocks.MOSSY_STONE_BRICK_SLAB : null;
        else if (s.is(Blocks.COBBLESTONE_STAIRS)) to = roll < 0.4 ? Blocks.MOSSY_COBBLESTONE_STAIRS : null;
        else if (s.is(Blocks.COBBLESTONE_SLAB)) to = roll < 0.4 ? Blocks.MOSSY_COBBLESTONE_SLAB : null;
        else if (s.is(Blocks.STONE_BRICK_WALL)) to = roll < 0.45 ? Blocks.MOSSY_STONE_BRICK_WALL : null;
        else if (s.is(Blocks.CHISELED_STONE_BRICKS)) to = roll < 0.3 ? Blocks.MOSSY_STONE_BRICKS : null;
        if (to != null) set(level, at, to.withPropertiesOf(s));
    }

    /** Fallen stones on the river bed (or the ground) under where the edge broke away. */
    private static void rubbleBelow(WorldGenLevel level, StoneBridge.Plan p, BoundingBox clip, int u, int v, double roll) {
        BlockPos top = p.at(u, p.h()[u] / 2 - 2, v);
        if (top.getX() < clip.minX() || top.getX() > clip.maxX() || top.getZ() < clip.minZ() || top.getZ() > clip.maxZ()) return;
        BlockPos q = top;
        for (int i = 0; i < 60 && (level.getBlockState(q).isAir() || !level.getFluidState(q).isEmpty()); i++) q = q.below();
        if (q.getY() >= top.getY() || !level.getBlockState(q).isSolid()) return;
        BlockPos at = q.above();
        set(level, at, (roll < 0.4 ? Blocks.MOSSY_STONE_BRICKS : roll < 0.7 ? Blocks.MOSSY_COBBLESTONE : Blocks.CRACKED_STONE_BRICKS).defaultBlockState());
        if (roll > 0.6 && (level.getBlockState(at.above()).isAir() || !level.getFluidState(at.above()).isEmpty()) && at.above().getY() < top.getY())
            set(level, at.above(), Blocks.MOSSY_STONE_BRICK_STAIRS.defaultBlockState().setValue(StairBlock.FACING, roll > 0.8 ? p.along(1) : p.along(-1))
                    .setValue(StairBlock.WATERLOGGED, !level.getFluidState(at.above()).isEmpty()));
    }

    private static void set(WorldGenLevel level, BlockPos p, BlockState s) {
        level.setBlock(p, s, Block.UPDATE_CLIENTS);
    }

    // ------------------------------------------------------------------ the op command

    /** The planned bridges of the fixed roads inside the wall (where the roads cross water). */
    static List<StoneBridge.Plan> plans(RoadNetwork net) {
        WardLine line = net.ward();
        List<StoneBridge.Plan> out = new ArrayList<>();
        net.inner().ifPresent(in -> in.roads().forEach(r -> r.bridges().stream().filter(b -> old(line, r, b))
                .filter(b -> out.stream().noneMatch(o -> o.bounds().intersects(b.bounds()))).forEach(out::add)));
        return out;
    }

    /** /structure old_bridge [x z]: the Ward's bridge nearest you (or x z), built and weathered again. */
    static LiteralArgumentBuilder<CommandSourceStack> command() {
        return Commands.literal("old_bridge")
                .executes(ctx -> run(ctx.getSource(), BlockPos.containing(ctx.getSource().getPosition())))
                .then(Commands.argument("x", IntegerArgumentType.integer(-29999000, 29999000))
                        .then(Commands.argument("z", IntegerArgumentType.integer(-29999000, 29999000))
                                .executes(ctx -> run(ctx.getSource(), new BlockPos(IntegerArgumentType.getInteger(ctx, "x"), 0, IntegerArgumentType.getInteger(ctx, "z"))))));
    }

    private static int run(CommandSourceStack source, BlockPos at) {
        ServerLevel level = source.getLevel();
        RoadNetwork net = Trails.network(level, level.getChunkSource().getGenerator());
        var plan = net == null ? null : plans(net).stream().min(Comparator.comparingDouble(p -> p.at(p.length() / 2, 0, 0).distSqr(at.atY(0)))).orElse(null);
        if (plan == null) {
            source.sendFailure(Component.literal("No fixed road crosses water inside The Old Ward in this world"));
            return 0;
        }
        BoundingBox b = plan.bounds();
        for (int cx = b.minX() >> 4; cx <= b.maxX() >> 4; cx++)
            for (int cz = b.minZ() >> 4; cz <= b.maxZ() >> 4; cz++) level.getChunk(cx, cz);
        StoneBridge.build(level, plan, b);
        ruin(level, plan, b);
        BlockPos mid = plan.at(plan.length() / 2, plan.h()[plan.length() / 2] / 2, 0);
        source.sendSuccess(() -> Component.literal("Weathered The Old Bridge at " + mid.toShortString() + " (" + plan.type() + ", " + plan.length() + " long)"), true);
        return 1;
    }

    private OldBridge() {}
}
