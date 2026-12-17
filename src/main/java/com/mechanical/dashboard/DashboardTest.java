package com.mechanical.dashboard;

import static com.mechanical.Mechanical.MODID;

import java.net.InetAddress;
import java.net.ServerSocket;
import java.nio.file.Files;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import java.util.UUID;
import java.util.function.Consumer;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mechanical.clan.Clans;

import net.minecraft.core.BlockPos;
import net.minecraft.core.GlobalPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.material.MapColor;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/** Game test for the admin dashboard's JSON (every status key, a tribe's chunks and colour), that an occupied port is a warning, not a crash, and the map tiles' colours, queue cap and tile names. */
@EventBusSubscriber(modid = MODID)
public final class DashboardTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final ResourceKey<Consumer<GameTestHelper>> TEST = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, "dashboard"));

    static {
        TEST_FUNCTIONS.register("dashboard", () -> DashboardTest::test);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "dashboard"), new TestEnvironmentDefinition.AllOf(List.of()));
        event.registerTest(Identifier.fromNamespaceAndPath(MODID, "dashboard"),
                new FunctionGameTestInstance(TEST, com.mechanical.TestArea.of(env, 20, true)));
    }

    private static void check(GameTestHelper h, boolean ok, String what) {
        if (!ok) throw h.assertionException("dashboard: " + what);
    }

    private static void test(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        try {
            Dashboard.guard("test", () -> { throw new IllegalStateException("expected by the test"); });
        } catch (RuntimeException e) {
            throw h.assertionException("dashboard: guard let an exception through");
        }

        landmarks(h);
        JsonObject status = JsonParser.parseString(Snapshot.status(server)).getAsJsonObject();
        for (String k : List.of("name", "version", "uptimeSec", "tps", "mspt", "online", "max", "memUsedMb", "memMaxMb", "loadedChunks", "entities",
                "day", "time", "season", "month", "dayOfMonth", "year", "worldAge"))
            check(h, status.has(k), "status has " + k);

        Runnable remove = Clans.testTribeAt(server, GlobalPos.of(Level.OVERWORLD, h.absolutePos(new BlockPos(1, 1, 1))), UUID.randomUUID());
        try {
            faces(h);
            JsonArray tribes = JsonParser.parseString(Snapshot.tribes(server)).getAsJsonArray();
            JsonObject t = tribes.get(tribes.size() - 1).getAsJsonObject();
            check(h, t.get("chunks").getAsInt() == 25, "a tribe holds 5x5 chunks");
            check(h, t.get("colour").getAsString().matches("^#[0-9a-f]{6}$"), "colour is #rrggbb");
            JsonObject m = JsonParser.parseString(Snapshot.map(server)).getAsJsonObject();
            JsonArray mt = m.getAsJsonArray("tribes");
            JsonObject mine = mt.get(mt.size() - 1).getAsJsonObject();
            check(h, mine.getAsJsonArray("rings").size() == 1 && mine.getAsJsonArray("rings").get(0).getAsJsonArray().size() == 8, "a 5x5 tribe is one ring of 4 corners");
            JsonArray loaded = mine.getAsJsonArray("loaded");
            check(h, loaded.size() == 1 && loaded.get(0).getAsJsonArray().size() == 8, "the pit's kept-loaded chunks are one ring of 4 corners");
            JsonArray lr = loaded.get(0).getAsJsonArray();
            int minX = Integer.MAX_VALUE, maxX = Integer.MIN_VALUE, minZ = Integer.MAX_VALUE, maxZ = Integer.MIN_VALUE;
            for (int i = 0; i < 8; i += 2) {
                minX = Math.min(minX, lr.get(i).getAsInt()); maxX = Math.max(maxX, lr.get(i).getAsInt());
                minZ = Math.min(minZ, lr.get(i + 1).getAsInt()); maxZ = Math.max(maxZ, lr.get(i + 1).getAsInt());
            }
            check(h, maxX - minX == 80 && maxZ - minZ == 80, "the kept-loaded ring spans 5x5 chunks (80x80 blocks)");
            int lx = mine.getAsJsonObject("label").get("x").getAsInt() >> 4, lz = mine.getAsJsonObject("label").get("z").getAsInt() >> 4;
            check(h, Clans.get(server).all().stream().anyMatch(c -> c.territory().contains(ChunkPos.pack(lx, lz))), "the label is inside a tribe's land");
            check(h, m.getAsJsonArray("fires").size() >= 1 && m.has("players"), "the map lists the tribe's pit");
            npcTribes(h);
        } finally {
            remove.run();
        }

        try (ServerSocket busy = new ServerSocket(0, 1, InetAddress.getByAddress(new byte[] {127, 0, 0, 1}))) {
            Dashboard.bind(busy.getLocalPort()); // must only warn
            check(h, !Dashboard.isRunning(), "an occupied port leaves the dashboard off");
        } catch (java.io.IOException e) {
            throw h.assertionException("dashboard: " + e);
        } finally {
            Dashboard.stop();
        }
        check(h, Dashboard.allowedHost("127.0.0.1:8100", 8100) && Dashboard.allowedHost("localhost:8100", 8100) && Dashboard.allowedHost("[::1]:8100", 8100), "loopback hosts pass");
        check(h, Dashboard.allowedHost("192.168.86.142:8100", 8100) && !Dashboard.allowedHost("62.63.225.229:8100", 8100) && !Dashboard.allowedHost("192.168.evil.example:8100", 8100), "only private IPs pass");
        try {
            check(h, Dashboard.allowedPeer(InetAddress.getByName("192.168.86.190")) && !Dashboard.allowedPeer(InetAddress.getByName("62.63.225.229")), "only LAN peers");
        } catch (java.net.UnknownHostException e) {
            throw h.assertionException("dashboard: " + e);
        }
        check(h, !Dashboard.allowedHost("evil.example:8100", 8100) && !Dashboard.allowedHost(null, 8100) && !Dashboard.allowedHost("127.0.0.1:9999", 8100), "other hosts are refused");
        Set<Long> queue = new LinkedHashSet<>();
        for (int i = 0; i < 100; i++) queue.add((long) i);
        queue.add(0L);
        check(h, queue.size() == 100, "a chunk queued twice is in the queue once");
        check(h, MapTiles.drain(queue, MapTiles.PER_TICK).size() == MapTiles.PER_TICK && queue.size() == 100 - MapTiles.PER_TICK, "one tick reads only PER_TICK chunks");
        check(h, Dashboard.TILE.matcher("/tiles/-3.12.png").matches() && !Dashboard.TILE.matcher("/tiles/../x.png").matches()
                && !Dashboard.TILE.matcher("/tiles/1.2.png/x").matches() && !Dashboard.TILE.matcher("/tiles/1e3.2.png").matches(), "tile names are two signed integers only");
        Set<Long> loaded = new LinkedHashSet<>();
        MapTiles.queueLoaded(h.getLevel(), loaded);
        BlockPos here = h.absolutePos(BlockPos.ZERO);
        check(h, loaded.contains(ChunkPos.pack(here.getX() >> 4, here.getZ() >> 4)), "the map's start queues chunks that are already loaded");
        // the non-ticking border round force-loaded chunks counts too, or it stays a blank ring on the map
        for (int dx = -6; dx <= 6; dx++)
            for (int dz = -6; dz <= 6; dz++) {
                int cx = (here.getX() >> 4) + dx, cz = (here.getZ() >> 4) + dz;
                if (h.getLevel().getChunkSource().getChunkNow(cx, cz) != null)
                    check(h, loaded.contains(ChunkPos.pack(cx, cz)), "loaded chunk " + cx + "," + cz + " is queued at start");
            }
        profiles(h);
        check(h, JsonParser.parseString(Dashboard.state()).getAsJsonObject().get("state").getAsString().equals("online"), "a running server is online");
        outlines(h);
        villages(h);
        mapColours(h);
        failingWritesStayBounded(h);
        h.succeed();
    }

    /** A player who is away is listed and told of in full from their files, a broken file still gives a card, and a live player reads the same way. */
    private static void profiles(GameTestHelper h) {
        MinecraftServer server = h.getLevel().getServer();
        UUID id = UUID.nameUUIDFromBytes("dashboard test".getBytes()), broken = UUID.nameUUIDFromBytes("dashboard broken".getBytes()); // not version 4: Mojang is never asked
        java.nio.file.Path dir = server.getWorldPath(net.minecraft.world.level.storage.LevelResource.PLAYER_DATA_DIR);
        java.nio.file.Path file = dir.resolve(id + ".dat"), bad = dir.resolve(broken + ".dat");
        var player = net.neoforged.neoforge.common.util.FakePlayerFactory.get(h.getLevel(), new com.mojang.authlib.GameProfile(UUID.randomUUID(), "dashboard"));
        try {
            player.setData(com.mechanical.skills.Skills.XP.get(), java.util.Map.of("mining", com.mechanical.skills.Skills.xpForLevel(10)));
            player.setData(com.mechanical.people.Tribe.REPUTATION, java.util.Map.of(com.mechanical.people.Tribe.OAK.toString(), 40));
            player.setItemInHand(net.minecraft.world.InteractionHand.MAIN_HAND, new net.minecraft.world.item.ItemStack(net.minecraft.world.item.Items.STICK));
            var saved = net.minecraft.world.level.storage.TagValueOutput.createWithContext(net.minecraft.util.ProblemReporter.DISCARDING, server.registryAccess());
            player.saveWithoutId(saved);
            Files.createDirectories(dir);
            net.minecraft.nbt.NbtIo.writeCompressed(net.minecraft.nbt.NbtUtils.addCurrentDataVersion(saved.buildResult()), file);
            Files.writeString(bad, "not a player");

            int total = com.mechanical.skills.Skill.values().length + 9; // level 1 in all, 10 in mining
            JsonObject card = null, badCard = null;
            for (var e : JsonParser.parseString(Snapshot.players(server)).getAsJsonArray()) {
                if (e.getAsJsonObject().get("uuid").getAsString().equals(id.toString())) card = e.getAsJsonObject();
                if (e.getAsJsonObject().get("uuid").getAsString().equals(broken.toString())) badCard = e.getAsJsonObject();
            }
            check(h, card != null && !card.get("online").getAsBoolean() && card.has("lastSeen"), "a player who is away is listed");
            check(h, card.get("totalLevel").getAsInt() == total && card.get("bestSkill").getAsString().equals("Mining"), "with their levels: " + card);
            check(h, badCard != null && !badCard.has("totalLevel"), "a file that cannot be read still gives a bare card");
            check(h, Profiles.detail(server, UUID.nameUUIDFromBytes("nobody".getBytes())) == null, "nobody has no page");
            for (String json : List.of(Profiles.detail(server, id), Profiles.detail(server, player.getUUID(), player))) {
                JsonObject d = JsonParser.parseString(json).getAsJsonObject();
                check(h, d.get("totalLevel").getAsInt() == total && d.getAsJsonArray("skills").size() == com.mechanical.skills.Skill.values().length, "the page has every skill");
                JsonObject oak = d.getAsJsonArray("standings").get(0).getAsJsonObject();
                check(h, oak.get("name").getAsString().equals("Children of the Oak") && oak.get("value").getAsInt() == 40, "and the standings, named in English: " + oak);
                check(h, d.getAsJsonObject("worn").get("hand").getAsString().equals("minecraft:stick"), "and what is in hand");
                check(h, d.getAsJsonObject("advancements").has("stone_age") && d.getAsJsonObject("stats").has("custom"), "and the advancements and stats");
            }
        } catch (java.io.IOException e) {
            throw h.assertionException("dashboard: " + e);
        } finally {
            try {
                Files.deleteIfExists(file);
                Files.deleteIfExists(bad);
            } catch (java.io.IOException e) {
                // a test world: thrown away anyway
            }
        }
    }

    /** A tribe village with one hunter living in it shows in /api/npc-tribes: loaded, counted by role, with the test tribe's standing. */
    private static void npcTribes(GameTestHelper h) {
        var level = h.getLevel();
        BlockPos centre = h.absolutePos(new BlockPos(10, 1, 10));
        var village = new com.mechanical.people.AgeRebuild.Village(centre, 12345L, 0, 0, List.of());
        var villages = com.mechanical.people.AgeRebuild.Villages.get(level).villages;
        villages.add(village);
        var p = com.mechanical.people.People.TRIBESPERSON.get().create(level, net.minecraft.world.entity.EntitySpawnReason.COMMAND);
        try {
            p.setup(com.mechanical.people.TribeRole.HUNTER, centre, village.tribe, false);
            p.setPos(centre.getX() + .5, centre.getY(), centre.getZ() + .5);
            level.addFreshEntity(p);
            JsonObject t = null;
            for (var e : JsonParser.parseString(Snapshot.npcTribes(level.getServer())).getAsJsonArray())
                if (e.getAsJsonObject().get("mapId").getAsString().equals("npc:" + centre.asLong())) t = e.getAsJsonObject();
            check(h, t != null, "npc-tribes lists the village");
            check(h, t.get("kind").getAsString().equals("village") && t.get("stage").isJsonNull() && t.get("stock").isJsonNull(), "a tribe village has no stage or stock");
            check(h, t.get("loaded").getAsBoolean() && t.getAsJsonObject("people").get("total").getAsInt() == 1
                    && t.getAsJsonObject("people").getAsJsonObject("roles").get("hunter").getAsInt() == 1, "its hunter is counted");
            check(h, t.getAsJsonObject("standing").size() == Clans.get(level.getServer()).all().size(), "every player tribe's standing is listed");
        } finally {
            p.discard();
            villages.remove(village);
        }
    }

    private static Set<Long> chunks(int... xz) {
        Set<Long> s = new java.util.HashSet<>();
        for (int i = 0; i < xz.length; i += 2) s.add(ChunkPos.pack(xz[i], xz[i + 1]));
        return s;
    }

    /** One chunk is a square; a ring of 8 has a hole; an L has 6 corners; chunks touching only at a corner stay two rings. */
    private static void outlines(GameTestHelper h) {
        List<int[]> sq = Outline.of(chunks(0, 0));
        check(h, sq.size() == 1 && sq.get(0).length == 8, "one chunk is one ring of 4 corners");
        check(h, Outline.of(chunks(0, 0, 1, 0, 2, 0, 0, 1, 2, 1, 0, 2, 1, 2, 2, 2)).size() == 2, "a 3x3 with the middle missing has an outer ring and a hole");
        List<int[]> l = Outline.of(chunks(0, 0, 0, 1, 1, 1));
        check(h, l.size() == 1 && l.get(0).length == 12, "an L has 6 corners");
        List<int[]> diag = Outline.of(chunks(0, 0, 1, 1));
        check(h, diag.size() == 2 && diag.stream().allMatch(r -> r.length == 8), "chunks touching at a corner are two rings");
    }

    /** Village names are the same for the same seed and chunk and mostly differ between chunks; a record covers its pieces' chunks; the map lists it. */
    private static void villages(GameTestHelper h) {
        check(h, Villages.name(42, new ChunkPos(3, -7), "desert").equals(Villages.name(42, new ChunkPos(3, -7), "desert")), "a village name is deterministic");
        Set<String> names = new java.util.HashSet<>();
        for (int i = 0; i < 20; i++) names.add(Villages.name(42, new ChunkPos(i * 37, -i * 11), Villages.KINDS[i % 5]));
        check(h, names.size() >= 15, "village names mostly differ, " + names.size() + " of 20");
        check(h, Villages.kind("village_snowy").equals("snowy") && Villages.kind("my_village").equals("plains"), "the kind comes from the structure id");
        ChunkPos start = new ChunkPos(100_000, 100_000); // far off, no real village there
        int bx = start.getMinBlockX(), bz = start.getMinBlockZ();
        Villages.Village v = Villages.of(42, start, "taiga", List.of(new net.minecraft.world.level.levelgen.structure.BoundingBox(bx, 60, bz - 5, bx + 20, 70, bz + 10),
                new net.minecraft.world.level.levelgen.structure.BoundingBox(bx + 100, 60, bz, bx + 110, 62, bz)));
        check(h, v.chunks().equals(chunks(100_000, 99_999, 100_000, 100_000, 100_001, 99_999, 100_001, 100_000, 100_006, 100_000)), "a village covers the chunks of its pieces' boxes: " + v.chunks());
        Villages data = Villages.get(h.getLevel());
        check(h, data.add(v) && !data.add(v), "a village is recorded once");
        try {
            JsonArray list = JsonParser.parseString(Snapshot.map(h.getLevel().getServer())).getAsJsonObject().getAsJsonArray("villages");
            check(h, list.asList().stream().map(j -> j.getAsJsonObject()).anyMatch(j -> j.get("name").getAsString().equals(v.name()) && j.get("kind").getAsString().equals("taiga")
                    && j.getAsJsonArray("rings").size() == 2 && j.has("label")), "the map lists the village with its two rings");
        } finally {
            data.remove(v.start());
        }
    }

    /** A flat grass patch draws grass at normal brightness; water 3 deep draws darker than water 1 deep. */
    private static void mapColours(GameTestHelper h) {
        for (int x = 2; x <= 6; x++) for (int z = 2; z <= 6; z++) h.setBlock(x, 1, z, Blocks.GRASS_BLOCK);
        h.setBlock(10, 0, 4, Blocks.STONE);
        for (int y = 1; y <= 3; y++) h.setBlock(10, y, 4, Blocks.WATER);
        h.setBlock(12, 2, 4, Blocks.STONE);
        h.setBlock(12, 3, 4, Blocks.WATER);
        BlockPos grass = h.absolutePos(new BlockPos(4, 1, 4)), deep = h.absolutePos(new BlockPos(10, 3, 4)), shallow = h.absolutePos(new BlockPos(12, 3, 4));
        check(h, colourAt(h, grass) == shade(MapTiles.Tint.GRASS, h, grass, MapColor.Brightness.NORMAL), "flat grass is its biome's grass colour");
        check(h, colourAt(h, deep) == shade(MapTiles.Tint.WATER, h, deep, MapColor.Brightness.NORMAL), "water 3 deep is the normal water colour");
        check(h, colourAt(h, shallow) == shade(MapTiles.Tint.WATER, h, shallow, MapColor.Brightness.HIGH), "water 1 deep is the bright water colour");
        // the game's own colours per biome, from the bundled colormaps (a server has none of the game's)
        var biomes = h.getLevel().registryAccess().lookupOrThrow(Registries.BIOME);
        var plains = biomes.getValueOrThrow(net.minecraft.world.level.biome.Biomes.PLAINS);
        var savanna = biomes.getValueOrThrow(net.minecraft.world.level.biome.Biomes.SAVANNA);
        var swamp = biomes.getValueOrThrow(net.minecraft.world.level.biome.Biomes.SWAMP);
        int p = MapTiles.Tint.GRASS.colour(plains, 0, 0) & 0xFFFFFF, s = MapTiles.Tint.GRASS.colour(savanna, 0, 0) & 0xFFFFFF;
        check(h, p == 0x91BD59 && s == 0xBFB755, "plains and savanna grass as in game: " + Integer.toHexString(p) + " " + Integer.toHexString(s));
        check(h, MapTiles.Tint.FOLIAGE.colour(plains, 0, 0) != MapTiles.Tint.FOLIAGE.colour(savanna, 0, 0), "leaves differ between biomes");
        check(h, MapTiles.Tint.WATER.colour(plains, 0, 0) != MapTiles.Tint.WATER.colour(swamp, 0, 0), "water differs between biomes");
    }

    private static void landmarks(GameTestHelper h) {
        Landmarks.add(h.getLevel(), "waystone", 12345678, 8);
        Landmarks.add(h.getLevel(), "waystone", 12345678, 8);
        var list = JsonParser.parseString(Snapshot.map(h.getLevel().getServer())).getAsJsonObject().getAsJsonArray("landmarks");
        long n = list.asList().stream().map(e -> e.getAsJsonObject()).filter(m -> m.get("x").getAsInt() == 12345678
                && m.get("z").getAsInt() == 8 && m.get("kind").getAsString().equals("waystone")).count();
        check(h, n == 1, "a landmark added twice is in the map once, not " + n);
        moonwood(h);
    }

    /** A moonwood bole of five logs on dirt is found by its foot; a stack of four is not (a player's logs, not a tree). */
    private static void moonwood(GameTestHelper h) {
        var log = com.mechanical.Trees.WOODS.get("moonwood").log().get().defaultBlockState();
        BlockPos foot = new BlockPos(3, 2, 3), short_ = new BlockPos(8, 2, 3);
        h.setBlock(foot.below(), net.minecraft.world.level.block.Blocks.DIRT);
        h.setBlock(short_.below(), net.minecraft.world.level.block.Blocks.DIRT);
        for (int y = 0; y < 5; y++) h.setBlock(foot.above(y), log);
        for (int y = 0; y < 4; y++) h.setBlock(short_.above(y), log);
        BlockPos at = h.absolutePos(foot), not = h.absolutePos(short_);
        var feet = new java.util.ArrayList<BlockPos>();
        for (var c : new java.util.HashSet<>(List.of(h.getLevel().getChunkAt(at), h.getLevel().getChunkAt(not)))) feet.addAll(Landmarks.moonwoods(c).feet());
        check(h, feet.contains(at), "the moonwood foot is found");
        check(h, !feet.contains(not), "a four-log stack is no moonwood");
    }

    private static int shade(MapTiles.Tint tint, GameTestHelper h, BlockPos pos, MapColor.Brightness b) {
        int rgb = tint.colour(h.getLevel().getChunkAt(pos).getNoiseBiome(net.minecraft.core.QuartPos.fromBlock(pos.getX()), net.minecraft.core.QuartPos.fromBlock(pos.getY()), net.minecraft.core.QuartPos.fromBlock(pos.getZ())).value(), pos.getX(), pos.getZ());
        return net.minecraft.util.ARGB.scaleRGB(net.minecraft.util.ARGB.opaque(rgb), b.modifier);
    }

    /** With every PNG write failing (full disk), exploring many regions keeps at most OPEN_REGIONS + KEPT_FAILED open. The map is off in game tests, so the worker never touches these. */
    private static void failingWritesStayBounded(GameTestHelper h) {
        try {
            MapTiles.folder = Files.createTempDirectory("mechanical_map_test");
            MapTiles.failWrites = true;
            for (int i = 0; i < 40; i++) MapTiles.draw(i * 32, 0, new int[256]);
            check(h, MapTiles.OPEN.size() <= MapTiles.OPEN_REGIONS + MapTiles.KEPT_FAILED, "failed writes keep at most " + (MapTiles.OPEN_REGIONS + MapTiles.KEPT_FAILED)
                    + " regions open, not " + MapTiles.OPEN.size());
        } catch (java.io.IOException e) {
            throw h.assertionException("dashboard: " + e);
        } finally {
            MapTiles.OPEN.clear();
            MapTiles.failWrites = false;
            try {
                if (MapTiles.folder != null) Files.deleteIfExists(MapTiles.folder);
            } catch (java.io.IOException ignored) {
                // temp dir, empty since every write failed
            }
            MapTiles.folder = null;
        }
    }

    private static int colourAt(GameTestHelper h, BlockPos pos) {
        return MapTiles.colours(h.getLevel().getChunkAt(pos))[(pos.getZ() & 15) * 16 + (pos.getX() & 15)];
    }

    private static void faces(GameTestHelper h) {
        check(h, Faces.skinUri("http://textures.minecraft.net/texture/abc").toString().equals("https://textures.minecraft.net/texture/abc"), "a skin is fetched over https");
        check(h, Faces.skinUri("http://textures.minecraft.net.evil.test/texture/abc") == null && Faces.skinUri("http://127.0.0.1/texture/abc") == null
                && Faces.skinUri("file:///texture/abc") == null && Faces.skinUri("not a url") == null, "nothing but Mojang's skin server is fetched");
        try {
            var skin = new java.awt.image.BufferedImage(64, 64, java.awt.image.BufferedImage.TYPE_INT_ARGB);
            skin.setRGB(8, 8, 0xFFFF0000); // face
            skin.setRGB(9, 8, 0xFFFF0000);
            skin.setRGB(41, 8, 0xFF0000FF); // hat over the second pixel
            var bytes = new java.io.ByteArrayOutputStream();
            javax.imageio.ImageIO.write(skin, "png", bytes);
            var face = javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(Faces.cut(bytes.toByteArray())));
            check(h, face.getWidth() == 8 && face.getRGB(0, 0) == 0xFFFF0000 && face.getRGB(1, 0) == 0xFF0000FF, "the face with the hat over it");
            var old = new java.awt.image.BufferedImage(64, 32, java.awt.image.BufferedImage.TYPE_INT_RGB); // no see-through pixels: its black hat is none
            old.setRGB(8, 8, 0xFFFF0000);
            bytes.reset();
            javax.imageio.ImageIO.write(old, "png", bytes);
            check(h, javax.imageio.ImageIO.read(new java.io.ByteArrayInputStream(Faces.cut(bytes.toByteArray()))).getRGB(0, 0) == 0xFFFF0000, "an old skin's face is not hidden by its solid hat");
            check(h, Faces.cut(new byte[] {1, 2, 3}) == null, "junk is no face");
        } catch (java.io.IOException e) {
            throw new java.io.UncheckedIOException(e);
        }
    }
}
