package com.mechanical.client;

import java.io.Reader;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.IdentityHashMap;
import java.util.List;
import java.util.Map;

import org.joml.Vector3fc;
import org.jspecify.annotations.Nullable;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mechanical.ClientConfig;
import com.mechanical.Mechanical;

import net.minecraft.client.Minecraft;
import net.minecraft.client.color.block.BlockTintSource;
import net.minecraft.client.model.geom.builders.UVPair;
import net.minecraft.client.renderer.block.BlockAndTintGetter;
import net.minecraft.client.renderer.block.dispatch.BlockStateModel;
import net.minecraft.client.renderer.block.dispatch.BlockStateModelPart;
import net.minecraft.client.renderer.chunk.ChunkSectionLayer;
import net.minecraft.client.renderer.texture.TextureAtlasSprite;
import net.minecraft.client.resources.model.geometry.BakedQuad;
import net.minecraft.client.resources.model.sprite.Material;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.Identifier;
import net.minecraft.util.RandomSource;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.block.state.properties.BlockStateProperties;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.fml.event.lifecycle.FMLClientSetupEvent;
import net.neoforged.neoforge.client.gui.ConfigurationScreen;
import net.neoforged.neoforge.client.gui.IConfigScreenFactory;
import net.neoforged.neoforge.client.event.ModelEvent;
import net.neoforged.neoforge.client.model.DelegateBlockStateModel;
import net.neoforged.neoforge.client.model.quad.BakedColors;

/**
 * Edge blending: where two related blocks meet on their top faces (stones also on their wall faces), the stronger one frays a few pixels over the weaker
 * one instead of a straight seam (grass over dirt, sand over gravel, bricks toothed into cobblestone, oak boards running
 * on into spruce). Render only, at chunk meshing. The table (strength, groups, mask style) lives in
 * scripts/gen_blend_edges.py, which also draws each fraying block's sheet of overlay tiles (its top texture cut out by
 * an edge mask) and writes blend/edges.json. Blocks are matched by the sprite of their top face, so slabs and every
 * random rotation of a block come along. At bake time every block state whose model has one full-size top face in the
 * table is wrapped; when a chunk is meshed the wrapper looks at the 8 neighbours on the same level and adds, for each
 * stronger neighbour in a shared group with its top face level with ours (or up to 1/16 higher, a path next to grass), one
 * cutout quad on our top face: the neighbour's tile for that edge or corner. The quads copy the top face's corners, so
 * they lie exactly on it (no z-fighting) and are culled with it. A tinted neighbour (grass, seasonal) lends its colour as
 * computed at its own position. Toggle: blendEdges in mechanical-client.toml.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class EdgeBlend {
    private static final Identifier TABLE = Identifier.fromNamespaceAndPath(Mechanical.MODID, "blend/edges.json");
    private static final int[] DX = {0, 1, 0, -1}, DZ = {-1, 0, 1, 0}; // N E S W, in the face's own frame: x right (u), z down (v)
    private static final int[] CX = {1, 1, -1, -1}, CZ = {-1, 1, 1, -1}; // NE SE SW NW
    private static final int GROUND = 1, STONE = 2; // table group of stones: the only blocks that also blend on their side faces
    /** A face's frame in the world: the way u (right) and v (down) run on it. Top: east and south; sides: right-hand along the wall and down. */
    private record Frame(int rx, int ry, int rz, int vx, int vy, int vz) {}
    private static final Frame[] FRAMES = new Frame[6];
    static {
        FRAMES[Direction.UP.get3DDataValue()] = new Frame(1, 0, 0, 0, 0, 1);
        FRAMES[Direction.NORTH.get3DDataValue()] = new Frame(-1, 0, 0, 0, -1, 0);
        FRAMES[Direction.SOUTH.get3DDataValue()] = new Frame(1, 0, 0, 0, -1, 0);
        FRAMES[Direction.EAST.get3DDataValue()] = new Frame(0, 0, -1, 0, -1, 0);
        FRAMES[Direction.WEST.get3DDataValue()] = new Frame(0, 0, 1, 0, -1, 0);
    }
    private static final float STEP = 1 / 16F + 1E-4F, UV_INSET = 1 / 128F;

    /** One row of the table. {@code sheet} null: takes overlays but never frays over anything. */
    record Entry(int strength, int groups, @Nullable TextureAtlasSprite sheet, int cols, int rows, int k, int m, boolean corners, boolean parity, boolean join) {}

    /** A wrapped block state: its row, its top face (the overlays copy its corners) and whether that face is culled. */
    record Top(Entry entry, BakedQuad face, boolean culled, boolean snowy, Direction dir) {
        /** How far out along the face's normal the face lies. */
        float depth() {
            Vector3fc p = face.position0();
            return p.x() * dir.getStepX() + p.y() * dir.getStepY() + p.z() * dir.getStepZ();
        }
    }

    private static Map<BlockState, Top[]> tops = Map.of();
    /** Dev measurement (people.BlendShots bench): time spent in the neighbour lookups and overlay quads, when {@link #profile}. */
    public static final java.util.concurrent.atomic.LongAdder NANOS = new java.util.concurrent.atomic.LongAdder(),
            COMPILE_NANOS = new java.util.concurrent.atomic.LongAdder(), COMPILES = new java.util.concurrent.atomic.LongAdder();
    public static volatile boolean profile;

    private EdgeBlend() {}

    @SubscribeEvent
    static void setup(FMLClientSetupEvent event) {
        ClientConfig.onChange = () -> Minecraft.getInstance().execute(() -> {
            if (Minecraft.getInstance().level != null) Minecraft.getInstance().levelExtractor.allChanged();
        });
        ModList.get().getModContainerById(Mechanical.MODID).ifPresent(c -> c.registerExtensionPoint(IConfigScreenFactory.class, ConfigurationScreen::new));
    }

    private static Map<Identifier, JsonObject> table() {
        Map<Identifier, JsonObject> out = new HashMap<>();
        var res = Minecraft.getInstance().getResourceManager().getResource(TABLE);
        if (res.isEmpty()) return out;
        try (Reader r = res.get().openAsReader()) {
            for (JsonElement el : JsonParser.parseReader(r).getAsJsonObject().getAsJsonArray("blocks")) {
                JsonObject o = el.getAsJsonObject();
                for (JsonElement k : o.getAsJsonArray("keys")) out.putIfAbsent(Identifier.parse(k.getAsString()), o);
            }
        } catch (Exception e) {
            Mechanical.LOGGER.error("edge blending: could not read {}", TABLE, e);
        }
        return out;
    }

    @SubscribeEvent
    static void wrap(ModelEvent.ModifyBakingResult event) {
        Map<Identifier, JsonObject> table = table();
        Map<JsonObject, Entry> entries = new IdentityHashMap<>();
        Map<BlockState, Top[]> found = new IdentityHashMap<>();
        var atlas = event.getBlockAtlasPreparations();
        RandomSource random = RandomSource.create(0);
        List<BlockStateModelPart> parts = new ArrayList<>();
        event.getBakingResult().blockStateModels().replaceAll((state, model) -> {
            parts.clear();
            model.collectParts(random, parts);
            Top[] faces = null;
            for (Direction dir : Direction.values()) {
                if (dir == Direction.DOWN) continue;
                BakedQuad face = null;
                boolean culled = false;
                for (BlockStateModelPart part : parts) {
                    for (BakedQuad q : part.getQuads(dir)) if (full(q, dir)) { face = q; culled = true; }
                    for (BakedQuad q : part.getQuads(null)) if (full(q, dir)) { face = q; culled = false; }
                }
                if (face == null) continue;
                JsonObject row = table.get(face.materialInfo().sprite().contents().name());
                if (row == null || dir != Direction.UP && (row.get("groups").getAsInt() & STONE) == 0) continue;
                Entry entry = entries.computeIfAbsent(row, o -> {
                    TextureAtlasSprite sheet = o.has("sheet") ? atlas.getSprite(Identifier.parse(o.get("sheet").getAsString())) : null;
                    return sheet == null ? new Entry(o.get("strength").getAsInt(), o.get("groups").getAsInt(), null, 1, 1, 1, 1, false, false, false)
                            : new Entry(o.get("strength").getAsInt(), o.get("groups").getAsInt(), sheet, o.get("cols").getAsInt(), o.get("rows").getAsInt(),
                                    o.get("k").getAsInt(), o.get("m").getAsInt(), o.get("corners").getAsBoolean(), o.get("select").getAsString().equals("parity"),
                                    o.has("join") && o.get("join").getAsBoolean());
                });
                if (faces == null) faces = new Top[6];
                faces[dir.get3DDataValue()] = new Top(entry, face, culled, dir == Direction.UP && state.hasProperty(BlockStateProperties.SNOWY) && state.getValue(BlockStateProperties.SNOWY), dir);
            }
            if (faces == null) return model;
            found.put(state, faces);
            return new Blended(model, faces);
        });
        tops = found;
        Mechanical.LOGGER.info("edge blending: {} block states, {} table rows", found.size(), entries.size());
    }

    private static float comp(Vector3fc p, int axis) {
        return axis == 0 ? p.x() : axis == 1 ? p.y() : p.z();
    }

    /** A quad facing {@code dir} that covers the whole block face (flat, 0..1 in the two other axes). */
    private static boolean full(BakedQuad q, Direction dir) {
        if (q.direction() != dir) return false;
        int axis = dir.getAxis().ordinal();
        float d = comp(q.position0(), axis);
        float[] min = {1, 1, 1}, max = {0, 0, 0};
        for (int i = 0; i < 4; i++) {
            Vector3fc p = q.position(i);
            if (Math.abs(comp(p, axis) - d) > 1E-4F) return false;
            for (int a = 0; a < 3; a++) {
                min[a] = Math.min(min[a], comp(p, a));
                max[a] = Math.max(max[a], comp(p, a));
            }
        }
        for (int a = 0; a < 3; a++) if (a != axis && (min[a] > 1E-4F || max[a] < 1 - 1E-4F)) return false;
        return true;
    }

    /** Lattice coordinate of a cell along a frame vector: the cell's low corner, so neighbouring blocks agree on shared corners. */
    private static int lat(int vx, int vy, int vz, int x, int y, int z) {
        return vx * x + vy * y + vz * z + (vx + vy + vz < 0 ? -1 : 0);
    }

    /** Same as hash3 in gen_blend_edges.py. */
    static int hash(int x, int z, int salt) {
        int h = x * 0x27D4EB2D ^ z * 0x165667B1 ^ salt * 0x61C88647;
        h ^= h >>> 15;
        h *= 0x2C1B3C6D;
        h ^= h >>> 12;
        h *= 0x297A2D39;
        h ^= h >>> 15;
        return h & 0x7FFFFFFF;
    }

    /** Class of a lattice corner: picks the edge depth there, so both edges meeting at it agree. */
    private static int corner(int x, int z, int k) {
        return k == 1 ? 0 : hash(x, z, 1) % k;
    }

    /** Can {@code over} fray over {@code base}: stronger, shares a group, its top level with ours or a step (1/16) higher; ground up to half a block higher. */
    private static boolean frays(@Nullable Top over, Top base) {
        return frays(over, base, 0);
    }

    /** {@code lift}: how many blocks above ours the neighbour stands (1: a slab of ground one up, the town's half steps). */
    private static boolean frays(@Nullable Top over, Top base, int lift) {
        if (over == null || over.snowy || over.entry.sheet == null || over.entry.strength <= base.entry.strength
                || (over.entry.groups & base.entry.groups) == 0) return false;
        float dy = lift + over.depth() - base.depth();
        // ground also spills down onto a slab half a block lower (sand over a road's slab), stones and planks keep the step clean
        return dy > -1E-4F && (dy < STEP || (over.entry.groups & base.entry.groups & GROUND) != 0 && dy < 0.5F + 1E-4F);
    }

    /** Whether a slab or block sits on the block at p: its top is hidden, so it frays over nothing (sand under a road slab). */
    private static boolean covered(BlockAndTintGetter level, BlockPos p, Direction dir) {
        BlockPos front = p.relative(dir);
        return level.getBlockState(front).isFaceSturdy(level, front, dir.getOpposite());
    }

    /** The ground slab one block up from the neighbour at n that frays down over our top across a half step, or null. */
    private static @Nullable Top raised(BlockAndTintGetter level, BlockPos n, Map<BlockState, Top[]> map, Top self) {
        BlockPos up = n.above();
        Top[] ts = map.get(level.getBlockState(up));
        Top t = ts == null || covered(level, up, Direction.UP) ? null : ts[Direction.UP.get3DDataValue()];
        return t != null && (t.entry.groups & self.entry.groups & GROUND) != 0 && frays(t, self, 1) ? t : null;
    }

    private record Overlay(Top over, int tile, BlockState state, BlockPos pos) {}

    static final class Blended extends DelegateBlockStateModel {
        private final Top[] selves;

        Blended(BlockStateModel model, Top[] selves) {
            super(model);
            this.selves = selves;
        }

        @Override
        public void collectParts(BlockAndTintGetter level, BlockPos pos, BlockState state, RandomSource random, List<BlockStateModelPart> parts) {
            int before = parts.size();
            delegate.collectParts(level, pos, state, random, parts);
            if (!ClientConfig.blendEdges || parts.size() == before) return;
            if (!profile) {
                overlays(level, pos, parts, before);
                return;
            }
            long t = System.nanoTime();
            overlays(level, pos, parts, before);
            NANOS.add(System.nanoTime() - t);
        }

        private void overlays(BlockAndTintGetter level, BlockPos pos, List<BlockStateModelPart> parts, int before) {
            BlockStateModelPart base = parts.get(before);
            for (Top self : selves) if (self != null && !self.snowy) overlay(level, pos, parts, base, self);
        }

        private void overlay(BlockAndTintGetter level, BlockPos pos, List<BlockStateModelPart> parts, BlockStateModelPart base, Top self) {
            Direction face = self.dir;
            if (self.culled && level.getBlockState(pos.relative(face)).isSolidRender()) return; // face hidden: underground, inside walls
            int fi = face.get3DDataValue();
            Frame f = FRAMES[fi];
            Map<BlockState, Top[]> map = tops;
            int x = pos.getX(), y = pos.getY(), z = pos.getZ();
            int ux = lat(f.rx, f.ry, f.rz, x, y, z), uz = lat(f.vx, f.vy, f.vz, x, y, z); // this cell on the face's lattice
            BlockPos.MutableBlockPos n = new BlockPos.MutableBlockPos();
            Top[] edge = new Top[4];
            BlockState[] edgeState = new BlockState[4];
            BlockPos[] edgePos = new BlockPos[4];
            for (int d = 0; d < 4; d++) {
                n.set(x + DX[d] * f.rx + DZ[d] * f.vx, y + DX[d] * f.ry + DZ[d] * f.vy, z + DX[d] * f.rz + DZ[d] * f.vz);
                BlockState ns = level.getBlockState(n);
                Top[] ts = map.get(ns);
                Top t = ts == null || covered(level, n, face) ? null : ts[fi];
                if (frays(t, self)) {
                    edge[d] = t;
                    edgeState[d] = ns;
                    edgePos[d] = n.immutable();
                } else if (face == Direction.UP && (t = raised(level, n, map, self)) != null) {
                    edge[d] = t;
                    edgeState[d] = level.getBlockState(n.above());
                    edgePos[d] = n.above();
                }
            }
            List<Overlay> found = null;
            for (int d = 0; d < 4; d++) {
                Top t = edge[d];
                if (t == null) continue;
                Entry e = t.entry;
                int a, b;
                switch (d) {
                    case 0 -> { a = corner(ux, uz, e.k); b = corner(ux + 1, uz, e.k); }
                    case 1 -> { a = corner(ux + 1, uz, e.k); b = corner(ux + 1, uz + 1, e.k); }
                    case 2 -> { a = corner(ux, uz + 1, e.k); b = corner(ux + 1, uz + 1, e.k); }
                    default -> { a = corner(ux, uz, e.k); b = corner(ux, uz + 1, e.k); }
                }
                if (e.join && d % 2 == 0) { // planks: a board running along the edge carries on into the same wood beside us
                    if (edge[3] != null && edge[3].entry == e) a = 1;
                    if (edge[1] != null && edge[1].entry == e) b = 1;
                }
                int v = e.parity ? Math.floorMod(d % 2 == 0 ? ux : uz, e.m) : hash(ux, uz, 2 + d) % e.m; // bricks: position along the edge
                if (found == null) found = new ArrayList<>(4);
                found.add(new Overlay(t, d * e.k * e.k * e.m + (a * e.k + b) * e.m + v, edgeState[d], edgePos[d]));
            }
            for (int c = 0; c < 4; c++) {
                n.set(x + CX[c] * f.rx + CZ[c] * f.vx, y + CX[c] * f.ry + CZ[c] * f.vy, z + CX[c] * f.rz + CZ[c] * f.vz);
                BlockState ns = level.getBlockState(n);
                Top[] ts = map.get(ns);
                Top t = ts == null || covered(level, n, face) ? null : ts[fi];
                if (!frays(t, self)) {
                    t = face == Direction.UP ? raised(level, n, map, self) : null;
                    if (t == null) continue;
                    n.move(Direction.UP);
                    ns = level.getBlockState(n);
                }
                // the two edges beside this corner already cover it when either is the same block
                if (!t.entry.corners || edge[c] != null && edge[c].entry == t.entry || edge[(c + 1) % 4] != null && edge[(c + 1) % 4].entry == t.entry) continue;
                Entry e = t.entry;
                int px = ux + (CX[c] > 0 ? 1 : 0), pz = uz + (CZ[c] > 0 ? 1 : 0);
                if (found == null) found = new ArrayList<>(4);
                found.add(new Overlay(t, 4 * e.k * e.k * e.m + c * e.k + corner(px, pz, e.k), ns, n.immutable()));
            }
            if (found == null) return;
            found.sort((o1, o2) -> Integer.compare(o1.over.entry.strength, o2.over.entry.strength)); // the strongest drawn last, on top
            List<BakedQuad> quads = new ArrayList<>(found.size());
            for (Overlay o : found) quads.add(quad(self.face, o, level, f));
            parts.add(new Part(quads, self.culled, face, base));
        }
    }

    /** The overlay tile laid on our top face: same corners, the neighbour's sheet, its tint baked in. */
    private static BakedQuad quad(BakedQuad face, Overlay o, BlockAndTintGetter level, Frame f) {
        Entry e = o.over.entry;
        TextureAtlasSprite s = e.sheet;
        int col = o.tile % e.cols, row = o.tile / e.cols;
        long[] uv = new long[4];
        for (int i = 0; i < 4; i++) {
            Vector3fc p = face.position(i);
            // tile coordinates in the face's frame: u runs along the frame's right, v along its down
            float u = f.rx * p.x() + f.ry * p.y() + f.rz * p.z(), v = f.vx * p.x() + f.vy * p.y() + f.vz * p.z();
            if (f.rx + f.ry + f.rz < 0) u += 1;
            if (f.vx + f.vy + f.vz < 0) v += 1;
            uv[i] = UVPair.pack(s.getU((col + inset(u)) / e.cols), s.getV((row + inset(v)) / e.rows));
        }
        BakedQuad.MaterialInfo m = face.materialInfo();
        int tintIndex = o.over.face.materialInfo().tintIndex();
        int color = -1;
        if (tintIndex >= 0) {
            List<BlockTintSource> sources = Minecraft.getInstance().getBlockColors().getTintSources(o.state);
            if (tintIndex < sources.size() && sources.get(tintIndex) != null) color = 0xFF000000 | sources.get(tintIndex).colorInWorld(o.state, level, o.pos);
        }
        return new BakedQuad(face.position0(), face.position1(), face.position2(), face.position3(), uv[0], uv[1], uv[2], uv[3], face.direction(),
                new BakedQuad.MaterialInfo(s, ChunkSectionLayer.CUTOUT, m.itemRenderType(), m.itemGlintRenderType(), m.itemGlintSpecialRenderType(), -1,
                        m.shadeDirectionOverride(), m.lightEmission(), m.ambientOcclusion()),
                face.bakedNormals(), BakedColors.of(color));
    }

    /** A corner 1/8 texel inside the tile, so the next tile on the sheet never bleeds in along the block's edge. */
    private static float inset(float f) {
        return UV_INSET + f * (1 - 2 * UV_INSET);
    }

    /** The overlay quads, culled with the top face they lie on. */
    private record Part(List<BakedQuad> quads, boolean culled, Direction face, BlockStateModelPart base) implements BlockStateModelPart {
        @Override
        public List<BakedQuad> getQuads(@Nullable Direction direction) {
            return (culled ? direction == face : direction == null) ? quads : List.of();
        }

        @Override
        @SuppressWarnings("deprecation")
        public boolean useAmbientOcclusion() {
            return base.useAmbientOcclusion();
        }

        @Override
        public net.minecraft.util.TriState ambientOcclusion() {
            return base.ambientOcclusion();
        }

        @Override
        public Material.Baked particleMaterial() {
            return base.particleMaterial();
        }

        @Override
        public int materialFlags() {
            return 0;
        }
    }
}
