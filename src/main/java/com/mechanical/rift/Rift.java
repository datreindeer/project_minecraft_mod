package com.mechanical.rift;

import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.clan.Clans;
import com.mechanical.people.CorruptWatcher;
import com.mechanical.worldgen.CorruptWaystones;
import com.mojang.brigadier.context.CommandContext;
import com.mojang.brigadier.exceptions.CommandSyntaxException;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.BucketItem;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.level.material.PushReaction;
import net.minecraft.world.level.portal.TeleportTransition;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityMobGriefingEvent;
import net.neoforged.neoforge.event.entity.EntityTravelToDimensionEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.event.level.PistonEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * The Rift, the dimension behind the Large Corrupt Waystones (docs/corrupt-dimension-plan.md). One dimension; every tribe
 * (or lone player, Clans#sharerOf) has an island of its own in it, {@link #SPACING} blocks from the next. Inside, nothing
 * can be broken or placed, nobody can wander off the island, and no way leads out but death (or, later, the boss): what
 * the dead carried waits in a grave by the stone they went in through. Operators: {@code /rift leave <player>}.
 * Data (dimension, biome, grave block, lang): scripts/gen_rift.py.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Rift {
    public static final ResourceKey<Level> LEVEL = ResourceKey.create(Registries.DIMENSION, Identifier.fromNamespaceAndPath(Mechanical.MODID, "rift"));
    /** The dimension the rules are about: {@link #LEVEL}, but for the game test, whose server has no datapack dimensions. */
    public static ResourceKey<Level> dimension = LEVEL;
    public static final int SPACING = 4096, PER_ROW = 64;
    /** How far under the Ichor's surface before the island takes you back. */
    public static final double DEPTH = 3;
    /** The arrival ring, from the island's middle (scripts/gen_rift_island.py): north is negative z. */
    private static final int ARRIVAL_UP = 6, ARRIVAL_NORTH = 14;
    /** Where each one last stood firmly, to be set back there: the way is long, the arrival far behind. */
    private static final Map<UUID, Vec3> FOOTING = new HashMap<>();
    /** How far north of the island's middle the Chain Bridges and the Keep Gate lie. */
    private static final int BRIDGES_NORTH = 118, KEEP_GATE_NORTH = 386, THRONE_UP = 180;
    public static final float PULL_DAMAGE = 4.0F;
    /** A second touch this soon (in ticks) after the first takes you through. */
    private static final int CONFIRM_MIN = 10, CONFIRM_MAX = 200;

    public static final DeferredBlock<GraveBlock> GRAVE = Mechanical.BLOCKS.registerBlock("rift_grave", GraveBlock::new,
            p -> p.mapColor(MapColor.COLOR_BLACK).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE)
                    .sound(SoundType.DEEPSLATE_BRICKS).lightLevel(s -> 9).noOcclusion());

    /** The sea round the islands. Its surface lies {@link #SEA} blocks up (the flat generator's layers, gen_rift.py). */
    public static final DeferredBlock<IchorBlock> ICHOR = Mechanical.BLOCKS.registerBlock("ichor", IchorBlock::new,
            p -> p.mapColor(MapColor.COLOR_RED).strength(-1.0F, 3600000.0F).noLootTable().pushReaction(PushReaction.IMMOVEABLE)
                    .sound(SoundType.HONEY_BLOCK).lightLevel(s -> 7).noCollision().isValidSpawn((s, l, pos, e) -> false));
    public static final int SEA = 32;

    /** Players the mod itself is taking out right now: everything else is held in. */
    private static final Set<UUID> LEAVING = new HashSet<>();
    private static final Map<UUID, Long> TOUCHED = new HashMap<>();

    public static void init() {} // loads the class, so the grave block is registered in time

    // ------------------------------------------------------------------ islands

    /** The middle of island {@code n}, at the Ichor's surface: the southern end of its map. */
    public static BlockPos centre(int n) {
        return new BlockPos((n % PER_ROW) * SPACING, SEA, (n / PER_ROW) * SPACING);
    }

    public static Vec3 arrival(int n) {
        return Vec3.atBottomCenterOf(centre(n).offset(0, ARRIVAL_UP, -ARRIVAL_NORTH));
    }

    // ------------------------------------------------------------------ in and out

    /** A hand on the stone from someone it may let through: the first warns, the second goes. */
    public static void touch(ServerPlayer player, BlockPos stone) {
        long now = player.level().getGameTime();
        long since = now - TOUCHED.getOrDefault(player.getUUID(), -1000L);
        if (since >= CONFIRM_MIN && since <= CONFIRM_MAX) {
            TOUCHED.remove(player.getUUID());
            enter(player, stone);
        } else if (since > CONFIRM_MAX) {
            TOUCHED.put(player.getUUID(), now);
            player.sendSystemMessage(Component.translatable("message.mechanical.rift.confirm"));
            player.level().playSound(null, player.blockPosition(), SoundEvents.PORTAL_AMBIENT, SoundSource.BLOCKS, 1.0F, 0.4F);
        }
    }

    /** Takes the player through the stone onto his tribe's island. False if this world has no Rift. */
    public static boolean enter(ServerPlayer player, BlockPos stone) {
        MinecraftServer server = player.level().getServer();
        ServerLevel rift = server.getLevel(dimension);
        if (rift == null) {
            Mechanical.LOGGER.error("The Rift dimension is missing");
            return false;
        }
        if (!RiftStones.open(server, stone)) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.rift.closed"));
            return false;
        }
        RiftData data = RiftData.get(server);
        UUID sharer = Clans.sharerOf(player);
        int island = data.island(sharer);
        RiftIsland.begin(rift, island);
        FOOTING.remove(player.getUUID());
        player.stopRiding();
        if (player.teleport(new TeleportTransition(rift, arrival(island), Vec3.ZERO, 180, 0, TeleportTransition.DO_NOTHING)) == null) return false;
        data.enter(player.getUUID(), new RiftData.Visit(stone.immutable(), sharer));
        if (player.connection.hasChannel(ArrivalPayload.TYPE)) net.neoforged.neoforge.network.PacketDistributor.sendToPlayer(player, new ArrivalPayload());
        player.sendSystemMessage(Component.translatable("message.mechanical.rift.entered"));
        rift.playSound(null, player.blockPosition(), SoundEvents.END_PORTAL_SPAWN, SoundSource.PLAYERS, 0.5F, 0.6F);
        FirePit.award(player, "wilderness/rift_enter");
        return true;
    }

    /** In front of the stone, beyond its Warden. */
    private static Vec3 outside(BlockPos stone, double further) {
        Direction face = CorruptWaystones.face(stone);
        return CorruptWatcher.home(stone, CorruptWatcher.LEADER).add(face.getStepX() * further, 0, face.getStepZ() * further);
    }

    public static BlockPos gravePos(BlockPos stone) {
        return BlockPos.containing(outside(stone, 5)).atY(stone.getY()); // clear of the half-block steps round the Warden
    }

    /** The mod's own way out: back to the stone he came in by (no visit on record: world spawn). */
    public static void leave(ServerPlayer player) {
        MinecraftServer server = player.level().getServer();
        RiftData data = RiftData.get(server);
        RiftData.Visit visit = data.visit(player.getUUID());
        data.left(player.getUUID());
        restoreHands(player);
        if (player.level().dimension() != dimension) return;
        ServerLevel overworld = server.overworld();
        Vec3 to = visit != null ? outside(visit.stone(), 7).add(0, 0.5, 0)
                : Vec3.atBottomCenterOf(overworld.getRespawnData().pos());
        overworld.getChunk(BlockPos.containing(to));
        LEAVING.add(player.getUUID());
        try {
            player.stopRiding();
            player.teleport(new TeleportTransition(overworld, to, Vec3.ZERO, player.getYRot(), 0, TeleportTransition.DO_NOTHING));
        } finally {
            LEAVING.remove(player.getUUID());
        }
    }

    /** Free to build, break and come and go: an operator's modes. */
    private static boolean free(Player player) {
        return player.isCreative() || player.isSpectator();
    }

    /** Inside the Rift: the tribe cannot be left, joined or thinned out. */
    public static boolean locked(MinecraftServer server, UUID player) {
        return RiftData.get(server).visit(player) != null;
    }

    @SubscribeEvent(priority = EventPriority.HIGH)
    static void onTravel(EntityTravelToDimensionEvent event) {
        if (event.getEntity().level().dimension() != dimension || event.getDimension() == dimension) return;
        if (event.getEntity() instanceof Player p && (free(p) || LEAVING.contains(p.getUUID()))) return;
        event.setCanceled(true);
        if (event.getEntity() instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.mechanical.rift.held"));
    }

    /** Holds everyone on their own island, and keeps their hands from building. */
    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().dimension() != dimension || free(player) || !player.isAlive()) return;
        if (player.getAbilities().mayBuild) {
            player.getAbilities().mayBuild = false;
            player.onUpdateAbilities();
        }
        RiftData.Visit visit = RiftData.get(player.level().getServer()).visit(player.getUUID());
        if (visit == null) { // brought here some other way: there is no island of his to hold him to
            leave(player);
            return;
        }
        int island = RiftData.get(player.level().getServer()).island(visit.sharer());
        BlockPos c = centre(island);
        ServerLevel level = (ServerLevel) player.level();
        boolean under = level.getBlockState(BlockPos.containing(player.getEyePosition())).is(ICHOR.get());
        boolean trapped = player.onGround() && RiftIsland.trapped(level.getServer(), island, player.blockPosition());
        if (!under && !trapped && player.getY() >= c.getY() - DEPTH && RiftIsland.holds(player.getX() - c.getX(), player.getZ() - c.getZ())) {
            if (player.tickCount % 20 == 0) {
                RiftQuests.gates(level, island, com.mechanical.people.OakQuests.of(com.mechanical.people.OakQuests.Line.WATCHERS, player).stage());
                RiftCreatures.keeper(level, island);
                RiftLift.keep(level, island);
                RiftCreatures.wake(level, player, island);
            }
            if (player.onGround() && player.tickCount % 20 == 0 && !level.getBlockState(player.getOnPos()).is(ICHOR.get()))
            {
                FOOTING.put(player.getUUID(), player.position());
                if (c.getZ() - player.getZ() > BRIDGES_NORTH) FirePit.award(player, "wilderness/rift_bridges");
                if (c.getZ() - player.getZ() > KEEP_GATE_NORTH) FirePit.award(player, "wilderness/rift_keep");
                if (player.getY() - c.getY() >= THRONE_UP) FirePit.award(player, "wilderness/rift_throne");
            }
            return;
        }
        Vec3 back = FOOTING.getOrDefault(player.getUUID(), arrival(island));
        player.stopRiding();
        player.teleportTo(level, back.x, back.y, back.z, Set.of(), player.getYRot(), player.getXRot(), true);
        player.setDeltaMovement(Vec3.ZERO);
        player.fallDistance = 0;
        player.sendOverlayMessage(Component.translatable("message.mechanical.rift.pulled"));
        level.playSound(null, player.blockPosition(), SoundEvents.WARDEN_SONIC_BOOM, SoundSource.HOSTILE, 0.7F, 0.6F);
        player.hurtServer(level, level.damageSources().magic(), PULL_DAMAGE);
    }

    private static void restoreHands(ServerPlayer player) {
        player.gameMode.getGameModeForPlayer().updatePlayerAbilities(player.getAbilities());
        player.onUpdateAbilities();
    }

    // ------------------------------------------------------------------ death and the grave

    /** Death inside: everything he carried and wore goes to the grave by his stone, not onto the island. */
    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDrops(LivingDropsEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().dimension() != dimension) return;
        MinecraftServer server = player.level().getServer();
        RiftData data = RiftData.get(server);
        RiftData.Visit visit = data.visit(player.getUUID());
        if (visit == null) return;
        List<ItemStack> items = event.getDrops().stream().map(ItemEntity::getItem).filter(s -> !s.isEmpty()).map(ItemStack::copy).toList();
        if (items.isEmpty()) return;
        data.bury(player.getUUID(), visit.stone(), items);
        event.setCanceled(true);
        ServerLevel overworld = server.overworld();
        overworld.getChunk(gravePos(visit.stone()));
        tendGrave(overworld, visit.stone());
        BlockPos g = gravePos(visit.stone());
        player.sendSystemMessage(Component.translatable("message.mechanical.rift.buried", g.getX(), g.getY(), g.getZ()));
    }

    /** Waking again after a death inside: out of the Rift's hold. (A death with nothing to bury ends the visit here too.) */
    @SubscribeEvent
    static void onRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (!event.isEndConquered() && event.getEntity() instanceof ServerPlayer player && player.level().dimension() != dimension)
            RiftData.get(player.level().getServer()).left(player.getUUID());
    }

    /** Keeps the grave standing by a stone while anything waits in it (asked by the stone too, should the block be lost). */
    public static void tendGrave(ServerLevel overworld, BlockPos stone) {
        if (overworld.dimension() != Level.OVERWORLD || !RiftData.get(overworld.getServer()).anyGrave(stone)) return;
        BlockPos at = gravePos(stone);
        if (!overworld.getBlockState(at).is(GRAVE.get())) overworld.setBlock(at, GRAVE.get().defaultBlockState(), Block.UPDATE_ALL);
    }

    public static final class GraveBlock extends Block {
        public GraveBlock(Properties p) {
            super(p);
        }

        @Override
        protected InteractionResult useWithoutItem(BlockState state, Level level, BlockPos pos, Player player, BlockHitResult hit) {
            if (!(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
            claim(sp, pos);
            return InteractionResult.SUCCESS;
        }
    }

    /** Right-click on a grave: your own things back; the grave goes when it holds nobody's. */
    static void claim(ServerPlayer player, BlockPos grave) {
        ServerLevel level = (ServerLevel) player.level();
        RiftData data = RiftData.get(level.getServer());
        // the stone is what its graves are filed under; it stands a fixed way from this block
        BlockPos stone = data.stoneOfGrave(grave);
        if (stone == null) {
            level.removeBlock(grave, false);
            return;
        }
        List<ItemStack> mine = data.claim(player.getUUID(), stone);
        if (mine.isEmpty()) {
            player.sendOverlayMessage(Component.translatable("message.mechanical.rift.not_yours"));
            return;
        }
        for (ItemStack s : mine) player.getInventory().placeItemBackInInventory(s, net.minecraft.util.Prediction.SERVER_ONLY);
        level.playSound(null, grave, SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.BLOCKS, 1.0F, 0.7F);
        if (!data.anyGrave(stone)) level.removeBlock(grave, false);
    }

    // ------------------------------------------------------------------ nothing changes in here

    public static boolean inRift(Object level) {
        return level instanceof Level l && l.dimension() == dimension;
    }

    private static void stay(@Nullable Player player) {
        if (player instanceof ServerPlayer sp) sp.sendOverlayMessage(Component.translatable("message.mechanical.rift.will"));
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onBreak(BreakBlockEvent event) {
        if (!inRift(event.getLevel()) || free(event.getPlayer())) return;
        event.setCanceled(true);
        stay(event.getPlayer());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (!inRift(event.getLevel()) || event.getEntity() instanceof Player p && free(p)) return;
        event.setCanceled(true);
        if (event.getEntity() instanceof Player p) stay(p);
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onLeftClick(PlayerInteractEvent.LeftClickBlock event) {
        if (!inRift(event.getLevel()) || free(event.getEntity())) return;
        event.setCanceled(true);
        stay(event.getEntity());
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onBucket(PlayerInteractEvent.RightClickItem event) {
        if (!inRift(event.getLevel()) || free(event.getEntity()) || !(event.getItemStack().getItem() instanceof BucketItem)) return;
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.FAIL);
        stay(event.getEntity());
    }

    @SubscribeEvent
    static void onExplosion(ExplosionEvent.Detonate event) {
        if (inRift(event.getLevel())) event.getAffectedBlocks().clear();
    }

    @SubscribeEvent
    static void onPiston(PistonEvent.Pre event) {
        if (inRift(event.getLevel())) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onGriefing(EntityMobGriefingEvent event) {
        if (inRift(event.getEntity().level())) event.setCanGrief(false);
    }

    // ------------------------------------------------------------------ the emergency door

    @SubscribeEvent
    static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("rift").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("leave").then(Commands.argument("player", EntityArgument.player()).executes(Rift::leaveCommand)))
                // for trying the Rift out: the first five trials counted as passed, for the player's whole tribe
                .then(Commands.literal("ready").executes(Rift::readyCommand))
                // a look at the sky without going through a stone (creative or spectator only)
                .then(Commands.literal("sky").executes(Rift::sky).then(Commands.literal("back").executes(Rift::skyBack))));
    }

    private static int sky(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        ServerLevel level = ctx.getSource().getServer().getLevel(LEVEL);
        if (level == null || !free(player)) {
            ctx.getSource().sendFailure(Component.literal(level == null ? "This world has no Rift" : "Creative or spectator only"));
            return 0;
        }
        RiftIsland.begin(level, 0);
        Vec3 at = arrival(0);
        player.teleport(new TeleportTransition(level, at, Vec3.ZERO, 180, -20, TeleportTransition.DO_NOTHING));
        ctx.getSource().sendSuccess(() -> Component.literal("Looking at the Rift's sky. /rift sky back returns you"), false);
        return 1;
    }

    /** Back to the world spawn from a look at the sky. */
    private static int skyBack(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (!free(player)) {
            ctx.getSource().sendFailure(Component.literal("Creative or spectator only"));
            return 0;
        }
        ServerLevel overworld = ctx.getSource().getServer().overworld();
        BlockPos spawn = overworld.getRespawnData().pos();
        overworld.getChunk(spawn);
        player.teleport(new TeleportTransition(overworld, Vec3.atBottomCenterOf(spawn), Vec3.ZERO, 0, 0, TeleportTransition.DO_NOTHING));
        return 1;
    }

    private static int readyCommand(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = ctx.getSource().getPlayerOrException();
        if (!com.mechanical.people.OakQuests.skipToRift(player)) {
            ctx.getSource().sendFailure(Component.literal("Your tribe has already passed the first five trials"));
            return 0;
        }
        ctx.getSource().sendSuccess(() -> Component.literal(
                "Trials 1 to 5 count as passed. Touch a Corrupt Waystone twice, in survival, to go in"), true);
        return 1;
    }

    private static int leaveCommand(CommandContext<CommandSourceStack> ctx) throws CommandSyntaxException {
        ServerPlayer player = EntityArgument.getPlayer(ctx, "player");
        if (player.level().dimension() != dimension) {
            ctx.getSource().sendFailure(Component.literal(player.getGameProfile().name() + " is not in the Rift"));
            return 0;
        }
        leave(player);
        ctx.getSource().sendSuccess(() -> Component.literal("Took " + player.getGameProfile().name() + " out of the Rift"), true);
        return 1;
    }

    private Rift() {}
}
