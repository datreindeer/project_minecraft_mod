package com.mechanical.worldgen;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.entity.EntityTypes;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.structure.BoundingBox;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Every kind of StoneBridge over a made-up valley: a cow walks from end to end, both ends are flush with the ground, the
 * parapets hold, the piers reach the ground, and building it chunk by chunk in reverse gives the same blocks.
 */
@EventBusSubscriber(modid = MODID)
public final class StoneBridgeTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);

    static {
        for (StoneBridge.Type type : StoneBridge.Type.values()) TEST_FUNCTIONS.register(name(type), () -> h -> walk(h, type));
    }

    private static String name(StoneBridge.Type type) {
        return "stone_bridge_" + type.name().toLowerCase(java.util.Locale.ROOT);
    }

    static void init(IEventBus bus) {
        TEST_FUNCTIONS.register(bus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "stone_bridges"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (StoneBridge.Type type : StoneBridge.Type.values()) {
            Identifier id = Identifier.fromNamespaceAndPath(MODID, name(type));
            event.registerTest(id, new FunctionGameTestInstance(ResourceKey.create(Registries.TEST_FUNCTION, id),
                    com.mechanical.TestArea.of(env, 40, true)));
        }
    }

    private static void walk(GameTestHelper h, StoneBridge.Type type) {
        // length, ground at the banks and at the bottom of the valley, top water block (0: dry); all relative to the test
        int[] s = switch (type) {
            case STREAM -> new int[] {25, 6, 2, 4};
            case RIVER -> new int[] {43, 8, 1, 4};
            case VIADUCT -> new int[] {43, 24, 2, 0};
            case GATE -> new int[] {45, 16, 2, 4};
        };
        int length = s[0], bank = s[1], bed = s[2], water = s[3], x0 = -14, edge = type == StoneBridge.Type.STREAM ? 8 : 9;
        int[] floor = new int[length];
        for (int u = 0; u < length; u++) {
            int in = Math.min(u - edge, length - 1 - edge - u); // columns into the valley
            floor[u] = in < 0 ? bank : Math.max(bed, bank - (in + 1) * (type == StoneBridge.Type.STREAM ? 2 : 4));
        }
        ServerLevel level = h.getLevel();
        BlockPos origin = h.absolutePos(new BlockPos(x0, 0, 8));
        int[] ground = new int[length];
        for (int u = 0; u < length; u++) ground[u] = origin.getY() + floor[u];
        StoneBridge.Plan plan = StoneBridge.plan(type, Direction.Axis.X, origin.getX(), origin.getZ(), ground,
                water == 0 ? StoneBridge.DRY : origin.getY() + water, StoneBridge.Palette.STONE);
        BoundingBox box = new BoundingBox(plan.bounds().minX(), origin.getY() + 1, plan.bounds().minZ(), plan.bounds().maxX(),
                origin.getY() + bank + 20, plan.bounds().maxZ());

        terrain(level, box, origin, floor, water);
        StoneBridge.build(level, plan, box);
        List<BlockState> whole = snapshot(level, box);

        terrain(level, box, origin, floor, water);
        for (int cx = box.maxX() >> 4; cx >= box.minX() >> 4; cx--)
            for (int cz = box.maxZ() >> 4; cz >= box.minZ() >> 4; cz--)
                StoneBridge.build(level, plan, new BoundingBox(cx << 4, box.minY(), cz << 4, (cx << 4) + 15, box.maxY(), (cz << 4) + 15));
        h.assertTrue(whole.equals(snapshot(level, box)), "built chunk by chunk it differs");
        h.assertTrue(whole.stream().noneMatch(b -> b.is(Blocks.LANTERN)), "no lanterns on bridges");

        for (int u : new int[] {0, length - 1})
            h.assertValueEqual(plan.surface(u), ground[u] + 1.0, "end " + u + " flush with the ground");
        boolean arched = false;
        for (int u = 0; u < length; u++) {
            arched |= plan.arches()[u] != null;
            if (u > 0) h.assertTrue(Math.abs(plan.h()[u] - plan.h()[u - 1]) <= 1, "a step over half a block at " + u);
            if (plan.towerAt(u) < 0) // the parapet is there and too high to walk off
                for (int v : new int[] {-plan.half(), plan.half()}) {
                    BlockPos p = plan.at(u, (int) Math.floor(plan.surface(u) + 0.5), v);
                    h.assertTrue(!level.getBlockState(p).getCollisionShape(level, p).isEmpty(), "gap in the parapet at " + u + "," + v);
                }
            if (plan.piers()[u] != null) // solid from the deck down into the ground
                for (int y = plan.h()[u] / 2 - 1; y >= ground[u]; y--) {
                    BlockPos p = plan.at(u, y, 0);
                    h.assertTrue(StoneBridge.ground(level.getBlockState(p)), "a pier with a gap at " + u + " y " + (y - origin.getY()));
                }
        }
        h.assertTrue(arched, "no arch");
        h.assertValueEqual(plan.towers().length, type == StoneBridge.Type.GATE ? 2 : 0, "gate towers");

        var cow = h.spawn(EntityTypes.COW, new BlockPos(1, 1, 1));
        cow.setNoAi(true);
        for (int lane : new int[] {0, plan.half() - 1, -(plan.half() - 1)}) {
            // a 0.9 wide cow keeps its side off the parapet
            double z = origin.getZ() + 0.5 + Math.signum(lane) * Math.max(0, Math.abs(lane) - 0.05);
            cow.snapTo(origin.getX() + 0.5, ground[0] + 1.01, z, -90, 0);
            for (int i = 0; i < length * 8 && cow.getX() < origin.getX() + length - 0.7; i++) {
                cow.move(MoverType.SELF, new Vec3(0.2, -0.6, 0));
                int u = Math.clamp((int) Math.floor(cow.getX()) - origin.getX(), 0, length - 1);
                h.assertTrue(cow.getY() > plan.surface(u) - 0.75, "fell through the deck at " + u + " lane " + lane);
            }
            h.assertTrue(cow.getX() >= origin.getX() + length - 0.7,
                    "stuck at u " + (cow.getX() - origin.getX()) + " y " + (cow.getY() - origin.getY()) + " lane " + lane);
        }
        cow.discard();
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
            level.setBlock(p, Blocks.AIR.defaultBlockState(), 2 | 16);
        h.succeed();
    }

    private static void terrain(ServerLevel level, BoundingBox box, BlockPos origin, int[] floor, int water) {
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ())) {
            int u = Math.clamp(p.getX() - origin.getX(), 0, floor.length - 1), y = p.getY() - origin.getY();
            level.setBlock(p, (y <= floor[u] ? Blocks.STONE : y <= water ? Blocks.WATER : Blocks.AIR).defaultBlockState(), 2 | 16);
        }
    }

    private static List<BlockState> snapshot(ServerLevel level, BoundingBox box) {
        List<BlockState> out = new ArrayList<>();
        for (BlockPos p : BlockPos.betweenClosed(box.minX(), box.minY(), box.minZ(), box.maxX(), box.maxY(), box.maxZ()))
            out.add(level.getBlockState(p));
        return out;
    }

    private StoneBridgeTest() {}
}
