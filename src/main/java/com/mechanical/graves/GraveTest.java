package com.mechanical.graves;

import static com.mechanical.Mechanical.MODID;

import java.util.ArrayList;
import java.util.List;
import java.util.UUID;
import java.util.function.Consumer;

import com.mechanical.TestArea;
import com.mechanical.clan.Downed;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.Equipment;
import com.mechanical.rift.Rift;
import com.mojang.authlib.GameProfile;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.gametest.framework.FunctionGameTestInstance;
import net.minecraft.gametest.framework.GameTestHelper;
import net.minecraft.gametest.framework.TestEnvironmentDefinition;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ClientInformation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.EquipmentSlot;
import net.minecraft.world.entity.ExperienceOrb;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.gamerules.GameRules;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.IEventBus;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.NeoForge;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.RegisterGameTestsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.registries.DeferredRegister;

/**
 * Graves: a death fills a grave with every drop and the XP and leaves nothing on the ground; the grave can't be broken,
 * another player gets nothing, the owner gets it all back (armour on) and the grave is gone. The ghost: no fall damage,
 * a trail, ended by a hurt, by a right-clicked block, by claiming, and when no grave is left. No grave with keepInventory,
 * in creative or in the Rift.
 */
@EventBusSubscriber(modid = MODID)
public final class GraveTest {
    private static final DeferredRegister<Consumer<GameTestHelper>> TEST_FUNCTIONS = DeferredRegister.create(Registries.TEST_FUNCTION, MODID);
    private static final String[] TESTS = {"grave_death", "grave_ghost", "grave_none"};

    static {
        TEST_FUNCTIONS.register("grave_death", () -> GraveTest::death);
        TEST_FUNCTIONS.register("grave_ghost", () -> GraveTest::ghost);
        TEST_FUNCTIONS.register("grave_none", () -> GraveTest::none);
    }

    public static void init(IEventBus modEventBus) {
        TEST_FUNCTIONS.register(modEventBus);
    }

    @SubscribeEvent
    static void registerTests(RegisterGameTestsEvent event) {
        var env = event.registerEnvironment(Identifier.fromNamespaceAndPath(MODID, "graves"), new TestEnvironmentDefinition.AllOf(List.of()));
        for (String t : TESTS)
            event.registerTest(Identifier.fromNamespaceAndPath(MODID, t), new FunctionGameTestInstance(
                    ResourceKey.create(Registries.TEST_FUNCTION, Identifier.fromNamespaceAndPath(MODID, t)), TestArea.of(env, 40, true)));
    }

    /** A survival ServerPlayer outside the player list whose packets go nowhere, and who can be hurt (as DownedTest's). */
    static ServerPlayer player(GameTestHelper h, UUID id, double x, double z) {
        ServerLevel level = h.getLevel();
        ServerPlayer p = new ServerPlayer(level.getServer(), level, new GameProfile(id, "grave-test"), ClientInformation.createDefault()) {
            @Override
            public boolean isInvulnerableTo(ServerLevel l, DamageSource source) {
                return false; // no client ever loads: vanilla would make it invulnerable
            }
        };
        p.connection = FakePlayerFactory.get(level, new GameProfile(UUID.randomUUID(), "grave-test-net")).connection;
        p.setGameMode(GameType.SURVIVAL);
        p.setPos(h.absoluteVec(new Vec3(x, 1, z)));
        return p;
    }

    private static void floor(GameTestHelper h) {
        for (int x = 0; x <= 16; x++)
            for (int z = 0; z <= 16; z++) {
                h.setBlock(x, 0, z, Blocks.STONE);
                for (int y = 1; y <= 3; y++) h.setBlock(x, y, z, Blocks.AIR);
            }
    }

    private static void forget(ServerPlayer... players) {
        for (ServerPlayer p : players) {
            Graves.FRESH.remove(p.getUUID());
            Downed.GHOSTS.remove(p.getUUID());
        }
    }

    private static int count(List<ItemStack> items, net.minecraft.world.item.Item item) {
        return items.stream().filter(s -> s.is(item)).mapToInt(ItemStack::getCount).sum();
    }

    private static void death(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        UUID id = UUID.randomUUID();
        ServerPlayer p = player(h, id, 8.5, 8.5), other = player(h, UUID.randomUUID(), 6.5, 6.5);
        try {
            p.getInventory().add(new ItemStack(Items.STICK, 5));
            p.getInventory().add(new ItemStack(Items.COBBLESTONE, 64));
            p.setItemSlot(EquipmentSlot.HEAD, new ItemStack(Items.IRON_HELMET));
            p.setItemSlot(EquipmentSlot.FEET, new ItemStack(Items.IRON_BOOTS));
            Equipment.of(p).setItem(Accessory.RING_1.ordinal(), new ItemStack(Items.STICK));
            p.giveExperienceLevels(5);
            p.die(level.damageSources().generic());

            BlockPos at = h.absolutePos(new BlockPos(8, 1, 8));
            h.assertTrue(level.getBlockState(at).is(Graves.GRAVESTONE.get()), "a grave where he died");
            var index = Graves.Index.get(level.getServer()).of(id);
            h.assertTrue(index.size() == 1 && index.get(0).pos().equals(at), "the grave is in the index: " + index);
            h.assertTrue(Graves.FRESH.contains(id), "he will wake a ghost");
            Gravestone.Entity g = (Gravestone.Entity) level.getBlockEntity(at);
            List<ItemStack> in = g.items();
            // (players also drop a little junk from their loot table: entities/player.json, sticks among it)
            h.assertTrue(count(in, Items.STICK) >= 6 && count(in, Items.COBBLESTONE) == 64 && count(in, Items.IRON_HELMET) == 1
                    && count(in, Items.IRON_BOOTS) == 1, "everything he carried and wore is in the grave: " + in);
            int sticks = count(in, Items.STICK);
            h.assertTrue(g.xp() == 35, "the XP vanilla would drop (5 levels: 35): " + g.xp());
            AABB box = new AABB(at).inflate(16);
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, box).isEmpty(), "nothing lies on the ground");
            h.assertTrue(level.getEntitiesOfClass(ExperienceOrb.class, box).isEmpty(), "no XP orbs");
            h.assertTrue(level.getBlockState(at).getDestroySpeed(level, at) < 0
                    && Graves.GRAVESTONE.get().getExplosionResistance() > 1000, "the grave can't be broken or blown up");
            var saved = g.saveWithoutMetadata(level.registryAccess());
            h.assertTrue(saved.contains("items") && saved.contains("owner") && saved.getIntOr("xp", 0) == 35, "the grave saves its contents");

            h.assertFalse(Graves.claim(level, at, other), "another player can't open it");
            h.assertTrue(other.getInventory().isEmpty() && g.items().size() == in.size(), "and gets nothing");

            ServerPlayer back = player(h, id, 8.5, 6.5); // the owner, respawned
            h.assertTrue(Graves.claim(level, at, back), "the owner opens it");
            h.assertTrue(back.getItemBySlot(EquipmentSlot.HEAD).is(Items.IRON_HELMET) && back.getItemBySlot(EquipmentSlot.FEET).is(Items.IRON_BOOTS),
                    "his armour is back on");
            h.assertTrue(back.getInventory().countItem(Items.STICK) == sticks && back.getInventory().countItem(Items.COBBLESTONE) == 64, "the rest in his pack");
            h.assertTrue(back.totalExperience == 35, "his XP back: " + back.totalExperience);
            h.assertTrue(level.getBlockState(at).isAir(), "the grave is gone");
            h.assertTrue(Graves.Index.get(level.getServer()).of(id).isEmpty(), "and off the index");
            h.assertTrue(level.getEntitiesOfClass(ItemEntity.class, box).isEmpty(), "nothing fell out");

            // dying in water: the grave goes to the nearest dry spot on solid ground
            for (int y = 1; y <= 3; y++) h.setBlock(4, y, 4, Blocks.WATER);
            BlockPos spot = Graves.spot(level, h.absolutePos(new BlockPos(4, 2, 4)));
            h.assertTrue(level.getBlockState(spot).getFluidState().isEmpty() && level.getBlockState(spot.below()).is(Blocks.STONE)
                    && spot.distSqr(h.absolutePos(new BlockPos(4, 1, 4))) <= 2, "out of the water, next to it: " + h.relativePos(spot));
        } finally {
            forget(p, other);
        }
        h.succeed();
    }

    private static void ghost(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        ServerPlayer q = player(h, UUID.randomUUID(), 8.5, 2.5);
        try {
            BlockPos grave = h.absolutePos(new BlockPos(8, 1, 14));
            Graves.bury(level, grave, Direction.NORTH, q, new ArrayList<>(List.of(new ItemStack(Items.STICK))), 0);
            // woken a ghost, as Downed.onRespawn does after a death that left a grave
            Downed.GHOSTS.add(q.getUUID());
            Downed.startWake(q, null, true);
            for (int i = 0; i < Downed.WAKE_TICKS; i++) Downed.tick(q);
            h.assertTrue(Downed.isGhost(q) && Downed.kind(q) == Downed.NONE, "up and a ghost");
            h.assertTrue(q.hasEffect(MobEffects.SLOW_FALLING) && !q.getEffect(MobEffects.SLOW_FALLING).isVisible(), "hovering (a hidden Slow Falling)");
            h.assertTrue(Graves.trail(q, 0) > 3, "a trail of lights to the grave");
            float health = q.getHealth();
            q.causeFallDamage(20, 1.0F, level.damageSources().fall());
            h.assertTrue(q.getHealth() == health && Downed.isGhost(q), "no fall damage, still a ghost");

            q.hurtServer(level, level.damageSources().generic(), 1.0F);
            h.assertFalse(Downed.isGhost(q), "a hurt ends the ghost form");
            h.assertFalse(q.hasEffect(MobEffects.SLOW_FALLING), "and the hovering");

            Downed.GHOSTS.add(q.getUUID());
            Downed.startWake(q, null, true);
            for (int i = 0; i < Downed.WAKE_TICKS; i++) Downed.tick(q);
            BlockPos block = h.absolutePos(new BlockPos(8, 0, 4));
            NeoForge.EVENT_BUS.post(new PlayerInteractEvent.RightClickBlock(q, InteractionHand.MAIN_HAND, block,
                    new BlockHitResult(Vec3.atCenterOf(block), Direction.UP, block, false)));
            h.assertFalse(Downed.isGhost(q), "right-clicking a block ends the ghost form");

            Downed.GHOSTS.add(q.getUUID());
            Downed.startWake(q, null, true);
            h.assertTrue(Graves.claim(level, grave, q) && !Downed.isGhost(q), "claiming the grave ends it");

            Downed.GHOSTS.add(q.getUUID());
            Downed.startWake(q, null, true);
            Graves.ghostTick(q, 20);
            h.assertFalse(Downed.isGhost(q), "no grave left: no ghost");
        } finally {
            forget(q);
        }
        h.succeed();
    }

    private static void none(GameTestHelper h) {
        floor(h);
        ServerLevel level = h.getLevel();
        var rules = level.getGameRules();
        boolean keep = rules.get(GameRules.KEEP_INVENTORY);
        var rift = Rift.dimension;
        ServerPlayer kept = player(h, UUID.randomUUID(), 4.5, 4.5), creative = player(h, UUID.randomUUID(), 8.5, 8.5),
                rifted = player(h, UUID.randomUUID(), 12.5, 12.5);
        try {
            rules.set(GameRules.KEEP_INVENTORY, true, level.getServer());
            kept.getInventory().add(new ItemStack(Items.STICK, 3));
            kept.die(level.damageSources().generic());
            h.assertTrue(kept.getInventory().countItem(Items.STICK) == 3, "keepInventory: kept");
            rules.set(GameRules.KEEP_INVENTORY, keep, level.getServer());

            creative.setGameMode(GameType.CREATIVE);
            creative.getInventory().add(new ItemStack(Items.STICK, 3));
            creative.die(level.damageSources().generic());

            Rift.dimension = level.dimension(); // as RiftTest does: this level stands in for the Rift
            rifted.getInventory().add(new ItemStack(Items.STICK, 3));
            rifted.die(level.damageSources().generic());
            Rift.dimension = rift;

            for (ServerPlayer p : List.of(kept, creative, rifted))
                h.assertTrue(Graves.Index.get(level.getServer()).of(p.getUUID()).isEmpty() && !Graves.FRESH.contains(p.getUUID()),
                        "no grave with keepInventory, in creative or in the Rift");
            for (int x = 0; x <= 16; x++)
                for (int z = 0; z <= 16; z++)
                    h.assertFalse(h.getBlockState(new BlockPos(x, 1, z)).is(Graves.GRAVESTONE.get()), "no gravestone anywhere");
        } finally {
            rules.set(GameRules.KEEP_INVENTORY, keep, level.getServer());
            Rift.dimension = rift;
            forget(kept, creative, rifted);
        }
        h.succeed();
    }

    private GraveTest() {}
}
