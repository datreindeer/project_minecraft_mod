package com.mechanical;

import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Set;
import java.util.function.Predicate;
import java.util.function.Supplier;

import com.mojang.serialization.Codec;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.tags.BlockTags;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.chunk.LevelChunk;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.BlockGrowFeatureEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;

/**
 * Where logs were put by hand (a player or another entity placing one, a piston moving one, an NPC building): such a log is
 * never part of a tree ({@link TreeFelling#find}). Kept with the chunk, saved with it and sent to clients, so their mining
 * prediction agrees. Logs from before this, and from worldgen structures, are told from trees by their shape alone.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class PlacedLogs {
    static final Supplier<AttachmentType<Set<Long>>> PLACED = Mechanical.ATTACHMENTS.register("placed_logs", () -> AttachmentType
            .<Set<Long>>builder(() -> Set.of())
            .serialize(Codec.LONG.listOf().<Set<Long>>xmap(Set::copyOf, List::copyOf).fieldOf("positions"), set -> !set.isEmpty())
            .sync(ByteBufCodecs.VAR_LONG.apply(ByteBufCodecs.list()).<Set<Long>>map(Set::copyOf, List::copyOf).cast())
            .build());

    /** How far round a growing sapling records of logs that are no longer there are dropped, and how far up. */
    private static final int GROW_REACH = 8, GROW_HEIGHT = 40;

    public static void init() {} // loads the class, so the attachment is registered

    static boolean has(Level level, BlockPos pos) {
        Set<Long> set = level.getChunkAt(pos).getExistingDataOrNull(PLACED.get());
        return set != null && set.contains(pos.asLong());
    }

    /** A log was built here: it is no tree's. */
    public static void add(Level level, BlockPos pos) {
        if (!has(level, pos)) change(level.getChunkAt(pos), set -> set.add(pos.asLong()));
    }

    private static void forget(Level level, BlockPos pos) {
        if (has(level, pos)) change(level.getChunkAt(pos), set -> set.remove(pos.asLong()));
    }

    private static void change(LevelChunk chunk, Predicate<Set<Long>> edit) {
        Set<Long> old = chunk.getExistingDataOrNull(PLACED.get());
        Set<Long> set = old == null ? new HashSet<>() : new HashSet<>(old);
        if (!edit.test(set)) return;
        chunk.setData(PLACED.get(), Set.copyOf(set)); // a new set each time, so a save or sync under way isn't changed under it
        chunk.markUnsaved();
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        if (event.getPlacedBlock().is(BlockTags.LOGS)) add(level, event.getPos());
        else forget(level, event.getPos());
    }

    @SubscribeEvent(priority = EventPriority.LOWEST) // a cancelled break never gets here
    static void onBreak(BreakBlockEvent event) {
        if (event.getLevel() instanceof ServerLevel level && event.getState().is(BlockTags.LOGS)) forget(level, event.getPos());
    }

    /** A piston only ever moves logs somebody set up to be moved: where they end up they are built. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onPiston(PistonEvent.Pre event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        var resolver = event.getStructureHelper();
        if (resolver == null || !resolver.resolve()) return;
        Direction way = resolver.getPushDirection();
        List<BlockPos> moved = new ArrayList<>();
        for (BlockPos p : resolver.getToPush()) if (level.getBlockState(p).is(BlockTags.LOGS)) moved.add(p);
        moved.forEach(p -> forget(level, p));
        moved.forEach(p -> add(level, p.relative(way)));
    }

    /** Records left behind where a log went some other way (an explosion, fire) go before a tree can grow into the spot. */
    @SubscribeEvent
    static void onGrow(BlockGrowFeatureEvent event) {
        if (!(event.getLevel() instanceof ServerLevel level)) return;
        BlockPos at = event.getPos();
        for (int cx = at.getX() - GROW_REACH >> 4; cx <= at.getX() + GROW_REACH >> 4; cx++)
            for (int cz = at.getZ() - GROW_REACH >> 4; cz <= at.getZ() + GROW_REACH >> 4; cz++) {
                LevelChunk chunk = level.getChunk(cx, cz);
                if (chunk.getExistingDataOrNull(PLACED.get()) == null) continue;
                change(chunk, set -> set.removeIf(l -> {
                    BlockPos p = BlockPos.of(l);
                    return Math.abs(p.getX() - at.getX()) <= GROW_REACH && Math.abs(p.getZ() - at.getZ()) <= GROW_REACH
                            && p.getY() >= at.getY() - 1 && p.getY() <= at.getY() + GROW_HEIGHT && !level.getBlockState(p).is(BlockTags.LOGS);
                }));
            }
    }

    private PlacedLogs() {}
}
