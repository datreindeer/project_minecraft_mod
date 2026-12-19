package com.mechanical.dashboard;

import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.concurrent.ConcurrentLinkedQueue;

import com.mechanical.Mechanical;
import com.mechanical.worldgen.AncientOakStructure;
import com.mechanical.worldgen.CorruptWaystones;
import com.mechanical.worldgen.TribeVillageStructure;
import com.mechanical.worldgen.Waystones;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.structure.StructurePiece;
import net.minecraft.world.level.saveddata.SavedData;
import net.minecraft.world.level.saveddata.SavedDataType;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.tick.LevelTickEvent;

/**
 * The Ancient Oaks, waystones and tribe villages the dashboard map marks. Like {@link Villages} they are found as chunks load
 * (so only explored land shows), and recorded whether or not the dashboard runs. Whatever builds one in a chunk that is
 * loaded already (/structure, /regen, travel to an old chunk) calls {@link #add} itself.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Landmarks extends SavedData {
    /** One place: kind (tribe_village, ancient_oak, waystone, town, world_spawn, capital, meteor_crater, ember_vent, dawn_stones, ritual_circle, eldrin, moonwood) and block x, z. */
    public record Mark(String kind, int x, int z, String name) {
        /** name: shown instead of the kind's own name ("Ritual Circle III (Cold)"); "" for none, then left out of the save (old marks load). */
        public static final Codec<Mark> CODEC = RecordCodecBuilder.create(i -> i.group(
                Codec.STRING.fieldOf("kind").forGetter(Mark::kind),
                Codec.INT.fieldOf("x").forGetter(Mark::x),
                Codec.INT.fieldOf("z").forGetter(Mark::z),
                Codec.STRING.optionalFieldOf("name", "").forGetter(Mark::name)).apply(i, Mark::new));

        public Mark(String kind, int x, int z) {
            this(kind, x, z, "");
        }
    }

    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};

    /** A ritual circle's map name: its level in Roman numerals and its group, "Ritual Circle III (Cold)". */
    public static String ritualName(int level, String group) {
        return "Ritual Circle " + ROMAN[Math.clamp(level, 1, 5) - 1] + " (" + Character.toUpperCase(group.charAt(0)) + group.substring(1) + ")";
    }

    private static final Codec<Landmarks> CODEC = Mark.CODEC.listOf().xmap(Landmarks::new, d -> List.copyOf(d.marks));
    private static final SavedDataType<Landmarks> TYPE = new SavedDataType<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "dashboard_landmarks"),
            () -> new Landmarks(List.of()), CODEC);
    /** Chunk loads may come off the server thread: what they find waits here for the next overworld tick. */
    private static final ConcurrentLinkedQueue<Mark> FOUND = new ConcurrentLinkedQueue<>();
    /** Loaded chunks to check for a waystone end, on the tick (the stone has to be looked for in the world). */
    private static final ConcurrentLinkedQueue<ChunkPos> CHECK = new ConcurrentLinkedQueue<>();

    private static final ConcurrentLinkedQueue<ChunkPos> CORRUPT = new ConcurrentLinkedQueue<>();

    /** A loaded chunk's moonwood feet, found as it loads: the tick swaps them for the chunk's old ones (a felled tree goes). */
    record Moonwoods(ChunkPos chunk, List<BlockPos> feet) {}
    private static final ConcurrentLinkedQueue<Moonwoods> MOONWOODS = new ConcurrentLinkedQueue<>();

    private final Set<Mark> marks;

    private Landmarks(List<Mark> list) {
        marks = new LinkedHashSet<>(list);
    }

    public static Landmarks get(ServerLevel level) {
        return level.getServer().overworld().getDataStorage().computeIfAbsent(TYPE);
    }

    public Collection<Mark> all() {
        return marks;
    }

    /** Records a place once. */
    public static void add(ServerLevel level, String kind, int x, int z) {
        Landmarks data = get(level);
        if (data.marks.add(new Mark(kind, x, z))) data.setDirty();
    }

    /** Forgets a place that is no more. */
    public static void remove(ServerLevel level, String kind, int x, int z) {
        Landmarks data = get(level);
        if (data.marks.remove(new Mark(kind, x, z))) data.setDirty();
    }

    /** Records the one place of a kind there is, dropping where it stood before. */
    public static void only(ServerLevel level, String kind, int x, int z) {
        Landmarks data = get(level);
        if (data.marks.removeIf(m -> m.kind.equals(kind) && (m.x != x || m.z != z))) data.setDirty();
        add(level, kind, x, z);
    }

    /** A Ritual Circle built by hand (/ritual place, /ritual generate): its named mark, as a generated one gets, replacing an older one there. */
    public static void ritualCircle(ServerLevel level, int x, int z, int ritualLevel, String group) {
        Landmarks data = get(level);
        Mark mark = new Mark("ritual_circle", x, z, ritualName(ritualLevel, group));
        if (data.marks.removeIf(m -> m.kind.equals("ritual_circle") && m.x == x && m.z == z && !m.equals(mark)) | data.marks.add(mark)) data.setDirty();
    }

    /** Records a place found off the server thread (worldgen), on the next overworld tick. */
    public static void found(String kind, int x, int z) {
        FOUND.add(new Mark(kind, x, z));
    }

    @SubscribeEvent
    static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        Dashboard.guard("landmarks", () -> {
            event.getChunk().getAllStarts().forEach((structure, start) -> {
                if (!start.isValid()) return;
                StructurePiece piece = start.getPieces().getFirst();
                if (piece instanceof TribeVillageStructure.Piece v) FOUND.add(new Mark("tribe_village", v.centre().getX(), v.centre().getZ()));
                if (piece instanceof com.mechanical.worldgen.MeteorCrater.Piece crater) FOUND.add(new Mark("meteor_crater", crater.centre().getX(), crater.centre().getZ()));
                if (piece instanceof com.mechanical.worldgen.EmberVent.Piece vent) FOUND.add(new Mark("ember_vent", vent.centre().getX(), vent.centre().getZ()));
                if (piece instanceof com.mechanical.worldgen.DawnStones.Piece ring) FOUND.add(new Mark("dawn_stones", ring.centre().getX(), ring.centre().getZ()));
                if (piece instanceof com.mechanical.ritual.worldgen.RitualCircleStructure.Piece circle) FOUND.add(new Mark("ritual_circle", circle.feet().getX(), circle.feet().getZ(),
                        ritualName(circle.level(), circle.group().key())));
                if (piece instanceof AncientOakStructure.Piece oak) FOUND.add(new Mark("ancient_oak", oak.foot().getX(), oak.foot().getZ()));
                if (piece instanceof com.mechanical.worldgen.MedievalTownStructure.Piece) { // a town: its sign in the middle of its outline (Villages)
                    BlockPos c = start.getBoundingBox().getCenter();
                    FOUND.add(new Mark("town", c.getX(), c.getZ()));
                }
            });
            MOONWOODS.add(moonwoods(event.getChunk()));
            CHECK.add(event.getChunk().getPos());
            CORRUPT.add(event.getChunk().getPos());
        });
    }

    /**
     * The moonwood trees standing in a chunk, by their foot: a moonwood log on solid ground (any block but air or its own log) with four more logs stacked on it (roots and
     * the thickened foot stand on wood, a log a player set down has no such bole). Only
     * sections whose palette holds a moonwood log are walked.
     */
    static Moonwoods moonwoods(net.minecraft.world.level.chunk.ChunkAccess chunk) {
        net.minecraft.world.level.block.Block log = com.mechanical.Trees.WOODS.get("moonwood").log().get();
        List<BlockPos> feet = new java.util.ArrayList<>();
        var sections = chunk.getSections();
        for (int i = 0; i < sections.length; i++) {
            var section = sections[i];
            if (section.hasOnlyAir() || !section.maybeHas(st -> st.is(log))) continue;
            int y0 = chunk.getSectionYFromSectionIndex(i) << 4;
            for (int y = 0; y < 16; y++) for (int x = 0; x < 16; x++) for (int z = 0; z < 16; z++) {
                if (!section.getBlockState(x, y, z).is(log)) continue;
                BlockPos at = chunk.getPos().getBlockAt(x, y0 + y, z);
                var below = chunk.getBlockState(at.below());
                if (below.isAir() || below.is(log)) continue;
                int up = 1;
                while (up < 5 && chunk.getBlockState(at.above(up)).is(log)) up++;
                if (up == 5) feet.add(at);
            }
        }
        // shortcut: every chunk without moonwood still reports so a felled tree's mark is dropped; the tick only filters the marks
        return new Moonwoods(chunk.getPos(), feet);
    }

    @SubscribeEvent
    static void onLevelTick(LevelTickEvent.Post event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        Dashboard.guard("landmarks", () -> {
            for (Mark m; (m = FOUND.poll()) != null;) if (get(level).marks.add(m)) get(level).setDirty();
            for (Moonwoods t; (t = MOONWOODS.poll()) != null;) {
                Landmarks data = get(level);
                ChunkPos c = t.chunk;
                if (data.marks.removeIf(m -> m.kind.equals("moonwood") && m.x >> 4 == c.x() && m.z >> 4 == c.z())) data.setDirty();
                for (BlockPos f : t.feet) add(level, "moonwood", f.getX(), f.getZ());
            }
            // shortcut: 64 chunks a tick; partner() is cached lookups, the column scan runs only in a pair's own chunks
            ChunkPos p;
            // a chunk waits in the queue until its stones are worked out in the background (Waystones.ready)
            for (int i = 0; i < 64 && (p = CHECK.peek()) != null && Waystones.ready(level, p.getMiddleBlockX(), p.getMiddleBlockZ(), Waystones.REACH); i++) {
                CHECK.poll();
                if (Waystones.partner(level, p.x(), p.z()) == null) continue;
                // the stone stands in the chunk's middle column; a chunk already gone again (pregeneration) is taken on trust
                if (level.hasChunk(p.x(), p.z()) && Waystones.findStone(level, p.getMiddleBlockX(), p.getMiddleBlockZ()) == null) continue;
                add(level, "waystone", p.getMiddleBlockX(), p.getMiddleBlockZ());
            }
            // a corrupt stone: marked when the chunk it stands in loads, like the rest (the map shows it once the place is explored)
            for (int i = 0; i < 64 && (p = CORRUPT.peek()) != null && Waystones.ready(level, p.getMiddleBlockX(), p.getMiddleBlockZ(), 0); i++) {
                CORRUPT.poll();
                for (BlockPos s : CorruptWaystones.all(level, p.getMiddleBlockX(), p.getMiddleBlockZ(), 0))
                    if (s.getX() >> 4 == p.x() && s.getZ() >> 4 == p.z()) add(level, "corrupt_waystone", s.getX(), s.getZ());
            }
        });
    }
}
