package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import org.joml.Quaternionf;
import org.joml.Vector3f;

import com.mechanical.TestArea;
import com.mechanical.worldgen.Signposts.Dest;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.ProblemReporter;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.storage.TagValueInput;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * signpost_math: an arm turned by {@link Signposts#yaw} points along (dx, dz) in all directions, the compass words are right,
 * the choice of places is varied, nearest on top and always gives the spawn an arm. signpost_post: both halves stand, break
 * together, drop one post, keep their arms through save and send, and right-click lists them. signpost_search: a post
 * searches for its places by itself, on the background thread, and ends with at most three. signpost_structures: the
 * waystone, the spawn monument, the tribe village, the oak and the town each have one post.
 */
@EventBusSubscriber(modid = MODID)
public final class SignpostTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] NAMES = {"signpost_math", "signpost_post", "signpost_search", "signpost_structures"};
    private static final int[] TICKS = {20, 100, 1800, 2400};

    static {
        TEST_FUNCTIONS.register(NAMES[0], () -> SignpostTest::math);
        TEST_FUNCTIONS.register(NAMES[1], () -> SignpostTest::post);
        TEST_FUNCTIONS.register(NAMES[2], () -> SignpostTest::search);
        TEST_FUNCTIONS.register(NAMES[3], () -> SignpostTest::structures);
    }

    static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "signposts"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (int i = 0; i < NAMES.length; i++) {
            ResourceKey<Consumer<GameTestHelper>> key = ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, NAMES[i]));
            event.registerTest(key.identifier(), new FunctionGameTestInstance(key, TestArea.of(env, TICKS[i], true)));
        }
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 16; x++) for (int z = 0; z <= 16; z++) h.setBlock(x, 0, z, Blocks.STONE);
    }

    // ------------------------------------------------------------------ the maths and the choice

    private static void math(GameTestHelper h) {
        // an arm drawn along +x, turned by the yaw the renderer applies (Axis.YP), lies along the bearing
        for (int deg = 0; deg < 360; deg += 15) {
            double dx = Math.cos(Math.toRadians(deg)) * 700, dz = Math.sin(Math.toRadians(deg)) * 700;
            Vector3f arm = new Quaternionf().rotationY((float) Math.toRadians(Signposts.yaw(dx, dz))).transform(new Vector3f(1, 0, 0));
            h.assertTrue(Math.abs(arm.x - dx / 700) < 1.0E-4 && Math.abs(arm.z - dz / 700) < 1.0E-4 && Math.abs(arm.y) < 1.0E-6,
                    "the arm at " + deg + " degrees points at (" + dx + ", " + dz + ") but along " + arm);
        }
        Vector3f north = new Quaternionf().rotationY((float) Math.toRadians(Signposts.yaw(0, -500))).transform(new Vector3f(1, 0, 0));
        h.assertTrue(north.z < -0.999F, "north is -z: " + north);
        Vector3f east = new Quaternionf().rotationY((float) Math.toRadians(Signposts.yaw(500, 0))).transform(new Vector3f(1, 0, 0));
        h.assertTrue(east.x > 0.999F, "east is +x: " + east);
        int[][] ways = {{0, -1, 0}, {1, -1, 1}, {1, 0, 2}, {1, 1, 3}, {0, 1, 4}, {-1, 1, 5}, {-1, 0, 6}, {-1, -1, 7}};
        for (int[] w : ways) h.assertTrue(Signposts.compass(w[0] * 100, w[1] * 100) == w[2], "compass point of " + w[0] + "," + w[1]);

        // choice: the nearest of each kind, the spawn kept
        List<Dest> all = List.of(new Dest("town", "Ashford", 500, 0), new Dest("town", "Barrowby", 0, 300), new Dest("village", "Elmley", 0, -800),
                new Dest("tribe", "", 900, 0), new Dest("oak", "", 0, 1200), new Dest("waystone", "", -1500, 0), new Dest("spawn", "", 3900, 0));
        List<Dest> pick = Signposts.choose(all, 0, 0, 3);
        h.assertTrue(pick.size() == 3, "three arms: " + pick);
        h.assertTrue(pick.get(0).name().equals("Barrowby") && pick.get(1).name().equals("Elmley") && pick.get(2).kind().equals("spawn"),
                "nearest town, nearest village, the spawn in place of the farthest, nearest on top: " + pick);
        List<Dest> towns = Signposts.choose(List.of(new Dest("town", "A", 100, 0), new Dest("town", "B", 200, 0), new Dest("town", "C", 300, 0),
                new Dest("town", "D", 400, 0)), 0, 0, 3);
        h.assertTrue(towns.stream().map(Dest::name).toList().equals(List.of("A", "B", "C")), "only towns known: the three nearest " + towns);
        List<Dest> far = Signposts.choose(List.of(new Dest("town", "A", 100, 0), new Dest("spawn", "", 5000, 0)), 0, 0, 3);
        h.assertTrue(far.size() == 2, "a far spawn shows when there is room: " + far);
        List<Dest> lost = Signposts.choose(List.of(new Dest("town", "A", 100, 0), new Dest("village", "B", 200, 0), new Dest("tribe", "", 300, 0),
                new Dest("spawn", "", 5000, 0)), 0, 0, 3);
        h.assertTrue(lost.stream().noneMatch(d -> d.kind().equals("spawn")), "a spawn over " + Signposts.HOME_REACH + " away gets no arm of its own: " + lost);
        h.assertTrue(Signposts.choose(List.of(), 0, 0, 3).isEmpty(), "nothing known: no arms");
        h.succeed();
    }

    // ------------------------------------------------------------------ the post

    private static void post(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        BlockPos at = h.absolutePos(new BlockPos(8, 1, 8));
        level.setBlock(at, Signposts.lower(), 3);
        level.setBlock(at.above(), Signposts.upper(), 3);
        h.assertTrue(level.getBlockEntity(at) instanceof Signposts.SignpostBlockEntity, "the lower half has the arms");
        h.assertTrue(level.getBlockEntity(at.above()) == null, "the upper half has none");
        var be = (Signposts.SignpostBlockEntity) level.getBlockEntity(at);
        List<Dest> arms = List.of(new Dest("town", "Ashford", at.getX() + 412, at.getZ()), new Dest("waystone", "", at.getX(), at.getZ() - 900));
        be.set(arms, level.getGameTime());
        // saved and sent: the arms come back
        var back = new Signposts.SignpostBlockEntity(at, level.getBlockState(at));
        back.loadCustomOnly(TagValueInput.create(ProblemReporter.DISCARDING, level.registryAccess(), be.saveCustomOnly(level.registryAccess())));
        h.assertTrue(back.dests().equals(arms) && back.searched(), "arms survive save and send: " + back.dests());
        h.assertTrue(level.getBlockState(at).getCollisionShape(level, at).bounds().maxY > 0.99, "a post to walk into");

        ServerPlayer player = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "signpost-test"));
        player.snapTo(at.getX() + 0.5, at.getY(), at.getZ() + 2.5, 180, 0);
        var used = level.getBlockState(at.above()).useWithoutItem(level, player, new BlockHitResult(Vec3.atCenterOf(at.above()), Direction.NORTH, at.above(), false));
        h.assertTrue(used.consumesAction(), "right-click on either half is taken");

        // breaking one half takes the other and gives exactly one post
        level.destroyBlock(at.above(), true);
        h.assertTrue(level.getBlockState(at).isAir() && level.getBlockState(at.above()).isAir(), "both halves go");
        List<ItemEntity> drops = level.getEntitiesOfClass(ItemEntity.class, new AABB(at).inflate(3));
        h.assertTrue(drops.stream().mapToInt(d -> d.getItem().is(Signposts.SIGNPOST.get().asItem()) ? d.getItem().getCount() : 0).sum() == 1,
                "one post dropped: " + drops);
        drops.forEach(ItemEntity::discard);
        h.succeed();
    }

    // ------------------------------------------------------------------ the search

    private static void search(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        floor(h);
        BlockPos at = h.absolutePos(new BlockPos(8, 1, 8));
        level.setBlock(at, Signposts.lower(), 3);
        level.setBlock(at.above(), Signposts.upper(), 3);
        var post = (Signposts.SignpostBlockEntity) level.getBlockEntity(at);
        h.assertTrue(!post.searched(), "a new post has not searched");
        h.succeedWhen(() -> {
            h.assertTrue(post.searched(), "the post searches for its places by itself");
            List<Dest> d = post.dests();
            h.assertTrue(d.size() <= Signposts.MAX_ARMS, "at most three arms: " + d);
            for (int i = 0; i < d.size(); i++) {
                h.assertTrue(d.get(i).distance(at.getX(), at.getZ()) >= 24, "no arm points at the post's own spot: " + d.get(i));
                h.assertTrue(i == 0 || d.get(i - 1).distance(at.getX(), at.getZ()) <= d.get(i).distance(at.getX(), at.getZ()), "nearest on top: " + d);
                h.assertTrue(d.get(i).kind().equals("spawn") || d.get(i).distance(at.getX(), at.getZ()) <= Signposts.REACH, "within reach: " + d.get(i));
            }
            com.mechanical.Mechanical.LOGGER.info("signpost_search: {} arms {}", d.size(), d);
        });
    }

    // ------------------------------------------------------------------ the structures

    /** The lower half of a post within {@code r} blocks (columns) of c, or null. */
    private static BlockPos postNear(ServerLevel level, BlockPos c, int r) {
        for (int dx = -r; dx <= r; dx++)
            for (int dz = -r; dz <= r; dz++) {
                int x = c.getX() + dx, z = c.getZ() + dz;
                if (!level.hasChunk(x >> 4, z >> 4)) continue;
                int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z);
                for (int y = top; y > top - 14; y--) {
                    var s = level.getBlockState(new BlockPos(x, y, z));
                    if (s.is(Signposts.SIGNPOST.get()) && s.getValue(Signposts.PART) == Signposts.Part.LOWER) return new BlockPos(x, y, z);
                }
            }
        return null;
    }

    /** Places the structure at the first of a few spots where the ground takes it; null when none did. */
    private static BlockPos placed(ServerLevel level, String kind, int x, int z, String[] why) {
        for (int i = 0; i < 6; i++) {
            String r = PlaceStructure.place(level, kind, x + i * 701, z - i * 509);
            if (r == null) return new BlockPos(x + i * 701, 0, z - i * 509);
            why[0] = r;
        }
        return null;
    }

    private static void structures(GameTestHelper h) {
        ServerLevel level = h.getLevel();
        BlockPos from = h.absolutePos(BlockPos.ZERO);
        int bx = (from.getX() >> 4 << 4) + 8, bz = (from.getZ() >> 4 << 4) + 8;

        // a waystone on a flat floor, out in the corner of the padded area
        for (int x = -16; x <= -4; x++) for (int z = -16; z <= -4; z++) {
            h.setBlock(x, 0, z, Blocks.STONE);
            h.setBlock(x, 1, z, Blocks.AIR);
        }
        BlockPos column = h.absolutePos(new BlockPos(-10, 1, -10));
        Waystones.build(level, column.getX(), column.getZ(), Direction.SOUTH, level.getRandom());
        BlockPos found = postNear(level, column, 6);
        h.assertTrue(found != null && Math.max(Math.abs(found.getX() - column.getX()), Math.abs(found.getZ() - column.getZ())) > Waystones.PLATFORM,
                "a waystone has its post just outside the steps: " + found);

        // the spawn monument (Highwatch, its arch south, a short tongue north-west to stay in the area) on its own flat
        // ground, the post beside the arch, outside the tower and clear of the 5 x 5 landing
        for (int x = -12; x <= 28; x++) for (int z = -12; z <= 28; z++) {
            h.setBlock(x, 0, z, Blocks.STONE);
            h.setBlock(x, 1, z, Blocks.GRASS_BLOCK);
        }
        BlockPos spawnColumn = h.absolutePos(new BlockPos(8, 2, 8));
        BlockPos c = SpawnMonument.build(level, spawnColumn.getX(), spawnColumn.getZ(), Direction.SOUTH, new double[] {135, 280, 18}, java.util.Set.of());
        BlockPos spawnPost = postNear(level, c, 12);
        h.assertTrue(spawnPost != null, "the spawn monument has a post");
        h.assertTrue(spawnPost.getZ() > c.getZ() + SpawnMonument.SPAWN_RADIUS && Math.abs(spawnPost.getX() - c.getX()) > SpawnMonument.SPAWN_RADIUS
                && Math.hypot(spawnPost.getX() - c.getX(), spawnPost.getZ() - c.getZ()) > Highwatch.PLINTH, "beside the arch, outside the tower: " + spawnPost.subtract(c));

        // the three structures, far from every other test
        String[] why = {""};
        BlockPos village = placed(level, "tribe_village", bx + 5200, bz - 5200, why);
        h.assertTrue(village != null, "no village could be placed: " + why[0]);
        BlockPos villagePost = postNear(level, village, 34);
        h.assertTrue(villagePost != null, "the tribe village has a post");
        h.assertTrue(Math.hypot(villagePost.getX() - village.getX(), villagePost.getZ() - village.getZ()) > TribeVillageStructure.WALL_R, "outside the palisade: " + villagePost.subtract(village));

        BlockPos oak = placed(level, "ancient_oak", bx + 6100, bz - 5200, why);
        h.assertTrue(oak != null, "no oak could be placed: " + why[0]);
        h.assertTrue(postNear(level, oak, 32) != null, "the ancient oak has a post");

        BlockPos town = placed(level, "medieval_town", bx - 5200, bz - 6300, why);
        h.assertTrue(town != null, "no town could be placed: " + why[0]);
        h.assertTrue(postNear(level, town, 110) != null, "the town has a post");
        h.succeed();
    }
}
