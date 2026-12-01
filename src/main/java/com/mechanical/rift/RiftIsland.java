package com.mechanical.rift;

import java.io.DataInputStream;
import java.io.IOException;
import java.io.UncheckedIOException;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.zip.GZIPInputStream;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mechanical.Mechanical;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import it.unimi.dsi.fastutil.longs.LongOpenHashSet;
import it.unimi.dsi.fastutil.longs.LongSet;

import net.minecraft.commands.arguments.blocks.BlockStateParser;
import net.minecraft.core.BlockPos;
import net.minecraft.core.HolderLookup;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.Identifier;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * The island itself (data/mechanical/rift/island.bin, composed and checked for walkability by
 * scripts/gen_rift_island.py). Every tribe's is the same, set down round its own middle: the ground at the arrival at
 * once, the rest a few thousand blocks a tick, nearest first. How far each island has come is saved
 * ({@link RiftData#built}), so a restart carries on where it stopped.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class RiftIsland {
    /** Blocks laid before anyone arrives (the arrival and all round it), and then in each tick. */
    public static final int FIRST = 24000, PER_TICK = 4000;
    /** The island's reach from its middle (blocks), north being negative z: beyond it the island takes you back. */
    public static final int WEST = -135, EAST = 135, NORTH = -640, SOUTH = 30;

    /**
     * @param blocks four values to a block: x and z from the island's middle, y from the world's floor, state
     * @param traps feet cells one can drop to with no way back (as BlockPos longs, x and z from the island's middle)
     */
    public record Plan(BlockState[] palette, short[] blocks, LongSet traps, Features features) {
        public int size() {
            return blocks.length / 4;
        }
    }

    /** Where a creature stands guard. */
    public record Post(RiftMonster.Kind kind, BlockPos pos) {}

    /** A gate: the block that bars it and the cells it fills. */
    public record Gate(BlockState bars, List<BlockPos> cells) {}

    /** A reliquary: how far in it is (1 to 5), and whether it holds a quest thing ("seal", "sigil") besides ("loot"). */
    public record Reliquary(BlockPos pos, int zone, String kind) {}

    /** The island's places that matter to the game. All positions: x and z from the island's middle, y from the world's floor. */
    public record Features(List<Post> posts, BlockPos keeper, Map<String, Gate> gates, List<BlockPos> beacons,
            List<Reliquary> reliquaries) {}

    private static BlockPos at(JsonArray a, int from) {
        return new BlockPos(a.get(from).getAsInt(), a.get(from + 1).getAsInt(), a.get(from + 2).getAsInt());
    }

    private static Features features(JsonObject json, HolderLookup<Block> lookup) throws CommandSyntaxException {
        List<Post> posts = new ArrayList<>();
        for (var e : json.getAsJsonArray("spawns"))
            posts.add(new Post(RiftMonster.Kind.valueOf(e.getAsJsonObject().get("kind").getAsString().toUpperCase(Locale.ROOT)),
                    at(e.getAsJsonObject().getAsJsonArray("pos"), 0)));
        Map<String, Gate> gates = new HashMap<>();
        for (var e : json.getAsJsonObject("gates").entrySet()) {
            JsonObject gate = e.getValue().getAsJsonObject();
            JsonArray flat = gate.getAsJsonArray("cells");
            List<BlockPos> cells = new ArrayList<>();
            for (int i = 0; i < flat.size(); i += 3) cells.add(at(flat, i));
            gates.put(e.getKey(), new Gate(BlockStateParser.parseForBlock(lookup, gate.get("state").getAsString(), false).blockState(), cells));
        }
        List<BlockPos> beacons = new ArrayList<>();
        for (var e : json.getAsJsonArray("beacons")) beacons.add(at(e.getAsJsonArray(), 0));
        List<Reliquary> reliquaries = new ArrayList<>();
        for (var e : json.getAsJsonArray("reliquaries")) {
            JsonObject r = e.getAsJsonObject();
            reliquaries.add(new Reliquary(at(r.getAsJsonArray("pos"), 0), r.get("zone").getAsInt(), r.get("kind").getAsString()));
        }
        return new Features(posts, at(json.getAsJsonArray("keeper"), 0), gates, beacons, reliquaries);
    }

    private static Plan plan;

    public static Plan plan(MinecraftServer server) {
        if (plan != null) return plan;
        var id = Identifier.fromNamespaceAndPath(Mechanical.MODID, "rift/island.bin");
        try (var in = new DataInputStream(new GZIPInputStream(server.getResourceManager().getResourceOrThrow(id).open()))) {
            byte[] head = new byte[in.readInt()];
            in.readFully(head);
            var json = JsonParser.parseString(new String(head, StandardCharsets.UTF_8)).getAsJsonObject();
            var states = json.getAsJsonArray("palette");
            var lost = json.getAsJsonArray("traps");
            LongSet traps = new LongOpenHashSet(lost.size() / 3);
            for (int i = 0; i < lost.size(); i += 3)
                traps.add(BlockPos.asLong(lost.get(i).getAsInt(), lost.get(i + 1).getAsInt(), lost.get(i + 2).getAsInt()));
            var lookup = server.registryAccess().lookupOrThrow(Registries.BLOCK);
            BlockState[] palette = new BlockState[states.size()];
            for (int i = 0; i < palette.length; i++) {
                try {
                    palette[i] = BlockStateParser.parseForBlock(lookup, states.get(i).getAsString(), false).blockState();
                } catch (CommandSyntaxException e) {
                    throw new IllegalStateException("island.bin names a block state there is none of: " + states.get(i), e);
                }
            }
            Features features;
            try {
                features = features(json, lookup);
            } catch (CommandSyntaxException e) {
                throw new IllegalStateException("island.bin's gates name no block", e);
            }
            short[] blocks = new short[in.readInt() * 4];
            for (int i = 0; i < blocks.length; i++) blocks[i] = in.readShort();
            return plan = new Plan(palette, blocks, traps, features);
        } catch (IOException e) {
            throw new UncheckedIOException("The Rift's island is missing: " + id, e);
        }
    }

    /** The island's size once it has been read; until then any begun island counts as unfinished. */
    static int size() {
        return plan == null ? Integer.MAX_VALUE : plan.size();
    }

    /** Whether feet at {@code feet} on island {@code n} stand somewhere there is no walking home from. */
    static boolean trapped(MinecraftServer server, int n, BlockPos feet) {
        BlockPos middle = Rift.centre(n);
        return plan(server).traps().contains(BlockPos.asLong(feet.getX() - middle.getX(), feet.getY(), feet.getZ() - middle.getZ()));
    }

    /** Whether a place this far from an island's middle is still the island's. */
    public static boolean holds(double dx, double dz) {
        return dx >= WEST && dx <= EAST && dz >= NORTH && dz <= SOUTH;
    }

    /** Sees to it that island {@code n} is begun: its first blocks stand when this returns. */
    static void begin(ServerLevel level, int n) {
        RiftData data = RiftData.get(level.getServer());
        if (data.built(n) < 0) lay(level, data, n, FIRST);
    }

    /** Lays up to {@code count} more blocks of island {@code n}; true once it is whole. */
    static boolean lay(ServerLevel level, RiftData data, int n, int count) {
        Plan p = plan(level.getServer());
        int from = Math.max(0, data.built(n)), to = Math.min(p.size(), from + count);
        BlockPos middle = Rift.centre(n);
        BlockPos.MutableBlockPos pos = new BlockPos.MutableBlockPos();
        short[] b = p.blocks();
        for (int i = from; i < to; i++) {
            pos.set(middle.getX() + b[i * 4], b[i * 4 + 1], middle.getZ() + b[i * 4 + 2]);
            level.setBlock(pos, p.palette()[b[i * 4 + 3]], Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
        }
        data.built(n, to);
        return to == p.size();
    }

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel rift = server.getLevel(Rift.dimension);
        if (rift == null) return;
        RiftData data = RiftData.get(server);
        int unfinished = data.unfinished();
        if (unfinished >= 0) lay(rift, data, unfinished, PER_TICK);
        if (server.getTickCount() % 100 == 0) RiftCreatures.emptied(rift);
    }

    @SubscribeEvent
    static void onStopped(ServerStoppedEvent event) {
        plan = null; // the next world reads its own data packs
        RiftCreatures.forgetAll();
    }

    private RiftIsland() {}
}
