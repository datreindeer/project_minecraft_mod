package com.mechanical.rift;

import com.mechanical.EarthBlocks;
import com.mechanical.people.RoadBuilding;
import com.mechanical.worldgen.OldBonesBlock;
import net.minecraft.world.level.block.SlabBlock;
import net.minecraft.world.level.block.StairBlock;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.core.registries.BuiltInRegistries;
import java.util.ArrayDeque;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import com.mechanical.Mechanical;
import com.mechanical.clan.Clans;
import com.mechanical.clan.Lands;
import com.mechanical.people.CorruptWatcher;
import com.mechanical.people.StoneWatchers;
import com.mechanical.worldgen.CorruptWaystones;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.RandomSource;
import net.minecraft.world.entity.EntitySpawnReason;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.LeavesBlock;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.level.material.MapColor;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.registries.DeferredBlock;

/**
 * What becomes of a Large Corrupt Waystone. Every death inside the Rift by those who went in through it makes it one
 * level more corrupt, and the land round it rots outward, ring by ring, to {@link #FULL_REACH} blocks at level
 * {@link #LEVELS}; then the Watch cannot hold it: everyone is brought out, the Warden sends away whoever stands by, and
 * the stone bursts, leaving a crater of Ichor where the Rift's creatures keep crawling out. Made stable instead, its land
 * slowly heals. Only natural ground, plants and trees change: nothing anyone built, and no tribe's land.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class RiftStones {
    public static final int LEVELS = 10, FIRST_REACH = 22, FULL_REACH = 120;
    /** What a stone is: still held by the Watch, made stable, being lost, or gone. */
    public static final int HELD = 0, STABLE = 1, FALLING = 2, FALLEN = 3;
    /** The ticks of the fall: the Watch gives up, the Warden sends people off, the stone shakes, and bursts. */
    public static final int CRY = 20, SEND = 140, SHAKE = 200, BURST = 380;
    private static final int CRATER = 16, DEPTH = 9, SEND_AWAY = 70;
    /** Ticks between rings as the rot spreads, and as it heals (some three days for the whole of it). */
    private static final int SPREAD_EVERY = 10, HEAL_EVERY = 700;

    public static final DeferredBlock<Block> EARTH = Mechanical.BLOCKS.registerBlock("corrupted_earth", Block::new,
            p -> p.mapColor(MapColor.COLOR_BLACK).strength(0.6F).sound(SoundType.SOUL_SOIL));
    public static final DeferredBlock<SlabBlock> EARTH_SLAB = Mechanical.BLOCKS.registerBlock("corrupted_earth_slab", SlabBlock::new,
            () -> BlockBehaviour.Properties.ofLegacyCopy(EARTH.get()));
    public static final DeferredBlock<StairBlock> EARTH_STAIRS = Mechanical.BLOCKS.registerBlock("corrupted_earth_stairs",
            p -> new StairBlock(EARTH.get().defaultBlockState(), p), () -> BlockBehaviour.Properties.ofLegacyCopy(EARTH.get()));
    /** The mod's things lying on the ground, which the rot takes with the plants. */
    private static final java.util.regex.Pattern CLUTTER = java.util.regex.Pattern.compile(
            "loose_(?!shell).*|.*twigs?|.*_branch|.*litter|.*skull|anthill|termite_mound|molehill|bone_pile|mammoth_tusk|shelf_fungus|.*thicket");
    public static final DeferredBlock<Block> STONE = Mechanical.BLOCKS.registerBlock("corrupted_stone", Block::new,
            p -> p.mapColor(MapColor.COLOR_BLACK).strength(1.6F, 6.0F).sound(SoundType.BASALT).requiresCorrectToolForDrops());

    /** Chunks loaded since the rot reached past them, waiting their turn. */
    private static final Set<Long> LATE = new LinkedHashSet<>();

    public static void init() {}

    /** How far the rot reaches at a level. */
    public static int reach(int level) {
        return level <= 0 ? 0 : FIRST_REACH + (FULL_REACH - FIRST_REACH) * Math.min(level, LEVELS) / LEVELS;
    }

    private static BlockPos middle(BlockPos anchor) {
        return BlockPos.containing(CorruptWatcher.centre(anchor));
    }

    // ------------------------------------------------------------------ what happens to it

    /** Whether anyone may still step through the stone with this anchor. */
    public static boolean open(MinecraftServer server, BlockPos anchor) {
        return RiftData.get(server).fate(anchor).state() == HELD;
    }

    /** Made stable by the victory: true the first time. A stone already being lost stays lost. */
    static boolean stabilise(MinecraftServer server, BlockPos anchor) {
        RiftData data = RiftData.get(server);
        var fate = data.fate(anchor);
        if (fate.state() != HELD) return false;
        data.fate(anchor, fate.withState(STABLE));
        paint(server.overworld(), anchor);
        return true;
    }

    /** The stone's cells in the Watch's own pale light. */
    private static void paint(ServerLevel level, BlockPos anchor) {
        for (int dy = 0; dy < CorruptWaystones.HEIGHT; dy++)
            for (int dx = 0; dx < CorruptWaystones.WIDTH; dx++)
                for (int dz = 0; dz < CorruptWaystones.WIDTH; dz++) {
                    BlockPos p = anchor.offset(dx, dy, dz);
                    BlockState s = level.getBlockState(p);
                    if (s.is(CorruptWaystones.STONE.get()))
                        level.setBlock(p, s.setValue(CorruptWaystones.StoneBlock.STABLE, true), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
                }
    }

    /** One more has fallen to the Eye behind this stone. Returns the level it now stands at. */
    static int feed(MinecraftServer server, BlockPos anchor) {
        RiftData data = RiftData.get(server);
        var fate = data.fate(anchor);
        if (fate.state() != HELD) return fate.level();
        int level = Math.min(LEVELS, fate.level() + 1);
        data.fate(anchor, level >= LEVELS ? new RiftData.Fate(level, FALLING, 0, fate.reach()) : new RiftData.Fate(level, HELD, 0, fate.reach()));
        Component word = Component.translatable("message.mechanical.rift.fed", level, LEVELS);
        server.getPlayerList().getPlayers().forEach(p -> {
            var visit = data.visit(p.getUUID());
            if (visit != null && visit.stone().equals(anchor) || p.level().dimension() == Level.OVERWORLD
                    && p.blockPosition().closerThan(middle(anchor), FULL_REACH + 40)) p.sendSystemMessage(word);
        });
        return level;
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.level().dimension() != Rift.dimension) return;
        var visit = RiftData.get(player.level().getServer()).visit(player.getUUID());
        if (visit != null) feed(player.level().getServer(), visit.stone());
    }

    // ------------------------------------------------------------------ the rot

    @SubscribeEvent
    static void tick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        ServerLevel level = server.overworld();
        RiftData data = RiftData.get(server);
        long now = server.getTickCount();
        for (var entry : List.copyOf(data.fates().entrySet())) {
            BlockPos anchor = BlockPos.of(Long.parseLong(entry.getKey()));
            var fate = entry.getValue();
            if (fate.state() == FALLING) {
                fall(level, data, anchor, fate);
                continue;
            }
            if (fate.state() == STABLE) {
                if (fate.reach() > 0 && now % HEAL_EVERY == 0) {
                    ring(level, middle(anchor), fate.reach() - 1, fate.reach(), false);
                    data.fate(anchor, fate.withReach(fate.reach() - 1));
                }
                continue;
            }
            if (fate.reach() < reach(fate.level()) && now % SPREAD_EVERY == 0) {
                ring(level, middle(anchor), fate.reach(), fate.reach() + 1, true);
                data.fate(anchor, fate.withReach(fate.reach() + 1));
            }
            if (fate.state() == FALLEN && now % 200 == 0) crawl(level, middle(anchor));
        }
        if (!LATE.isEmpty() && now % 4 == 0) {
            long packed = LATE.iterator().next();
            LATE.remove(packed);
            late(level, data, ChunkPos.unpack(packed));
        }
    }

    /** A chunk loads inside a rot that has already passed: it is caught up a little later. */
    @SubscribeEvent
    static void onChunkLoad(ChunkEvent.Load event) {
        if (!(event.getLevel() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        ChunkPos c = event.getChunk().getPos();
        for (var entry : RiftData.get(level.getServer()).fates().entrySet()) {
            BlockPos m = middle(BlockPos.of(Long.parseLong(entry.getKey())));
            if (entry.getValue().state() != STABLE && Math.hypot(c.getMiddleBlockX() - m.getX(), c.getMiddleBlockZ() - m.getZ()) < entry.getValue().reach() + 12) {
                LATE.add(c.pack());
                return;
            }
        }
    }

    private static void late(ServerLevel level, RiftData data, ChunkPos c) {
        if (!level.hasChunk(c.x(), c.z())) return;
        for (var entry : data.fates().entrySet()) {
            BlockPos m = middle(BlockPos.of(Long.parseLong(entry.getKey())));
            int reach = entry.getValue().state() == STABLE ? 0 : entry.getValue().reach();
            for (int x = c.getMinBlockX(); x <= c.getMaxBlockX(); x++)
                for (int z = c.getMinBlockZ(); z <= c.getMaxBlockZ(); z++) {
                    double far = Math.hypot(x - m.getX(), z - m.getZ());
                    if (far <= reach && far > FIRST_REACH) turn(level, x, z, true);
                }
        }
    }

    /** Every column between two distances from the stone, rotted or healed (only what is loaded). */
    static void ring(ServerLevel level, BlockPos middle, int from, int to, boolean rot) {
        for (int dx = -to; dx <= to; dx++)
            for (int dz = -to; dz <= to; dz++) {
                double far = Math.hypot(dx, dz);
                if (far > to || far <= from || far <= FIRST_REACH - 1) continue; // the stone's own platform stands as built
                if (level.hasChunk(middle.getX() + dx >> 4, middle.getZ() + dz >> 4)) turn(level, middle.getX() + dx, middle.getZ() + dz, rot);
            }
    }

    private static boolean claimed(ServerLevel level, ChunkPos c) {
        return Clans.ownerOf(level, c) != null || Lands.npcLandAt(level, c);
    }

    /** One column: plants and trees die, the ground under them turns; or, healing, the turned ground comes back. */
    static void turn(ServerLevel level, int x, int z, boolean rot) {
        int top = level.getHeight(Heightmap.Types.WORLD_SURFACE, x, z) - 1;
        BlockPos.MutableBlockPos p = new BlockPos.MutableBlockPos(x, top, z);
        boolean canopy = false;
        for (int i = 0; i < 40 && p.getY() > level.getMinY(); i++, p.move(0, -1, 0)) {
            BlockState s = level.getBlockState(p);
            if (!rot) {
                if (s.is(EARTH.get())) {
                    level.setBlock(p, Blocks.GRASS_BLOCK.defaultBlockState(), Block.UPDATE_CLIENTS);
                    return;
                }
                if (s.is(EARTH_SLAB.get()) || s.is(EARTH_STAIRS.get())) {
                    Block grass = s.is(EARTH_SLAB.get()) ? EarthBlocks.GRASS_SLAB.get() : EarthBlocks.GRASS_STAIRS.get();
                    level.setBlock(p, grass.withPropertiesOf(s), Block.UPDATE_CLIENTS);
                    return;
                }
                if (s.is(STONE.get())) {
                    level.setBlock(p, Blocks.STONE.defaultBlockState(), Block.UPDATE_CLIENTS);
                    return;
                }
                continue;
            }
            if (i == 0 && claimed(level, ChunkPos.containing(p))) return;
            if (s.isAir()) continue;
            if (s.getBlock() instanceof LeavesBlock && !s.getValue(LeavesBlock.PERSISTENT)) {
                canopy = true;
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            } else if (canopy && s.is(BlockTags.LOGS)) {
                continue; // a tree's trunk stands, dead and bare: logs without leaves over them are somebody's
            } else if (RoadBuilding.plant(s) || s.is(Blocks.SNOW) || clutter(s)) {
                level.setBlock(p, Blocks.AIR.defaultBlockState(), Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE);
            } else if (RoadBuilding.groundStep(s)) {
                Block turned = s.getBlock() instanceof StairBlock ? EARTH_STAIRS.get() : EARTH_SLAB.get();
                level.setBlock(p, turned.withPropertiesOf(s), Block.UPDATE_CLIENTS);
                return;
            } else if (s.is(BlockTags.SUBSTRATE_OVERWORLD) || s.is(BlockTags.DIRT) || s.is(BlockTags.SAND) || s.is(Blocks.GRAVEL) || s.is(Blocks.CLAY) || s.is(Blocks.SNOW_BLOCK)
                    || s.is(Blocks.GRASS_BLOCK) || s.is(Blocks.PODZOL) || s.is(Blocks.MYCELIUM)) {
                level.setBlock(p, EARTH.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                return;
            } else if (s.is(BlockTags.BASE_STONE_OVERWORLD)) {
                level.setBlock(p, STONE.get().defaultBlockState(), Block.UPDATE_CLIENTS);
                return;
            } else {
                return; // water, or something made: left as it is, and so is what lies under it
            }
        }
    }

    private static boolean clutter(BlockState s) {
        var id = BuiltInRegistries.BLOCK.getKey(s.getBlock());
        return s.getFluidState().isEmpty() && (s.getBlock() instanceof OldBonesBlock
                || id.getNamespace().equals(Mechanical.MODID) && CLUTTER.matcher(id.getPath()).matches());
    }

    // ------------------------------------------------------------------ the fall

    private static void fall(ServerLevel level, RiftData data, BlockPos anchor, RiftData.Fate fate) {
        BlockPos m = middle(anchor);
        // nothing happens to a stone nobody's world has loaded: it waits, so that the scene is never lost to a restart
        if (!level.isPositionEntityTicking(m)) {
            level.getChunk(m);
            level.getChunkSource().addTicketWithRadius(net.minecraft.server.level.TicketType.FORCED, ChunkPos.containing(m), 3);
        }
        int clock = fate.clock() + 1;
        data.fate(anchor, new RiftData.Fate(fate.level(), FALLING, clock, fate.reach()));
        if (clock == 1) {
            for (ServerPlayer p : List.copyOf(level.getServer().getPlayerList().getPlayers())) {
                var visit = data.visit(p.getUUID());
                if (visit != null && visit.stone().equals(anchor) && p.isAlive()) {
                    p.sendSystemMessage(Component.translatable("message.mechanical.rift.torn_out"));
                    Rift.leave(p);
                }
            }
        }
        List<ServerPlayer> near = level.getPlayers(p -> p.isAlive() && p.blockPosition().closerThan(m, 64));
        if (clock == CRY) {
            near.forEach(p -> p.sendSystemMessage(Component.translatable("chat.mechanical.warden.cannot_hold")));
            level.playSound(null, m, net.minecraft.sounds.SoundEvent.createVariableRangeEvent(net.minecraft.resources.Identifier
                    .fromNamespaceAndPath("mechanical", "voice.chat.mechanical.warden.cannot_hold")), net.minecraft.sounds.SoundSource.NEUTRAL, 4.0F, 1.0F);
        }
        CorruptWatcher warden = CorruptWatcher.around(level, anchor).stream().filter(CorruptWatcher::leader).findFirst().orElse(null);
        if (clock > CRY + 40 && clock <= SEND && warden != null) {
            Vec3 from = warden.position().add(0, 2.2, 0);
            for (ServerPlayer p : near) {
                Vec3 to = p.position().add(0, 1.2, 0);
                for (int i = 0; i < 14; i++) {
                    Vec3 at = from.lerp(to, (i + (clock % 5) / 5.0) / 14);
                    level.sendParticles(StoneWatchers.mote(i % 3 == 0 ? 0xFFFFFF : 0x6CF07A), at.x, at.y, at.z, 1, 0.05, 0.05, 0.05, 0);
                }
            }
            if (clock % 20 == 0) level.playSound(null, warden.blockPosition(), SoundEvents.BEACON_AMBIENT, SoundSource.NEUTRAL, 3.0F, 1.4F);
        }
        if (clock == SEND) {
            for (ServerPlayer p : near) sendAway(level, p, m);
            CorruptWatcher.around(level, anchor).forEach(w -> {
                level.sendParticles(ParticleTypes.END_ROD, w.getX(), w.getY() + 1, w.getZ(), 50, 0.3, 0.9, 0.3, 0.08);
                w.discard();
            });
        }
        if (clock > SHAKE && clock < BURST && clock % 4 == 0) {
            double worse = (clock - SHAKE) / (double) (BURST - SHAKE);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, m.getX(), m.getY() + level.getRandom().nextInt(26), m.getZ(), (int) (6 + 30 * worse), 2, 1, 2, 0.05);
            level.sendParticles(StoneWatchers.mote(CorruptWatcher.RED), m.getX(), m.getY() + level.getRandom().nextInt(28), m.getZ(), (int) (10 + 60 * worse), 2.2, 2, 2.2, 0.2);
            if (clock % 20 == 0)
                level.playSound(null, m, SoundEvents.WARDEN_HEARTBEAT, SoundSource.BLOCKS, 8.0F, 0.5F + (float) worse);
        }
        if (clock >= BURST) {
            burst(level, anchor, RandomSource.create(anchor.asLong()));
            data.fate(anchor, new RiftData.Fate(LEVELS, FALLEN, 0, fate.reach()));
        }
    }

    /** The Warden's last gift: set down far enough off to live. */
    private static void sendAway(ServerLevel level, ServerPlayer p, BlockPos m) {
        Vec3 away = new Vec3(p.getX() - m.getX(), 0, p.getZ() - m.getZ());
        away = away.lengthSqr() < 1 ? new Vec3(1, 0, 0) : away.normalize();
        int x = (int) Math.floor(m.getX() + away.x * SEND_AWAY), z = (int) Math.floor(m.getZ() + away.z * SEND_AWAY);
        level.getChunk(x >> 4, z >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        p.stopRiding();
        p.teleportTo(level, x + 0.5, y, z + 0.5, Set.of(), p.getYRot(), p.getXRot(), true);
        p.fallDistance = 0;
        level.sendParticles(ParticleTypes.END_ROD, x + 0.5, y + 1, z + 0.5, 60, 0.3, 0.9, 0.3, 0.05);
        level.playSound(null, p.blockPosition(), SoundEvents.BEACON_DEACTIVATE, SoundSource.PLAYERS, 1.5F, 1.6F);
    }

    /** The stone bursts: a bowl torn out of the land with Ichor in its bottom, and the broken stone lying across it. */
    static void burst(ServerLevel level, BlockPos anchor, RandomSource random) {
        BlockPos m = middle(anchor);
        int floor = anchor.getY() - 1;
        for (int cx = (m.getX() - CRATER - 4) >> 4; cx <= (m.getX() + CRATER + 4) >> 4; cx++)
            for (int cz = (m.getZ() - CRATER - 4) >> 4; cz <= (m.getZ() + CRATER + 4) >> 4; cz++) level.getChunk(cx, cz);
        int quiet = Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS;
        for (int dy = 0; dy < CorruptWaystones.HEIGHT; dy++)
            for (int dx = 0; dx < CorruptWaystones.WIDTH; dx++)
                for (int dz = 0; dz < CorruptWaystones.WIDTH; dz++) level.setBlock(anchor.offset(dx, dy, dz), Blocks.AIR.defaultBlockState(), quiet);
        for (int dx = -CRATER - 3; dx <= CRATER + 3; dx++)
            for (int dz = -CRATER - 3; dz <= CRATER + 3; dz++) {
                double d = Math.hypot(dx, dz) + random.nextDouble() * 1.6 - 0.8;
                if (d > CRATER + 2.5) continue;
                int deep = d >= CRATER ? 0 : (int) Math.round(DEPTH * (1 - (d / CRATER) * (d / CRATER)));
                for (int y = floor + 14; y > floor - deep; y--) {
                    BlockPos p = new BlockPos(m.getX() + dx, y, m.getZ() + dz);
                    if (!level.getBlockState(p).isAir()) level.setBlock(p, Blocks.AIR.defaultBlockState(), quiet);
                }
                BlockPos bed = new BlockPos(m.getX() + dx, floor - deep, m.getZ() + dz);
                level.setBlock(bed, (random.nextInt(7) == 0 ? CorruptWaystones.SCAR.get() : STONE.get()).defaultBlockState(), quiet);
                level.setBlock(bed.below(), STONE.get().defaultBlockState(), quiet);
                // the Ichor stands level in the bottom of the bowl; it never flows, so it can go nowhere
                for (int y = floor - deep + 1; y <= floor - DEPTH + 3; y++)
                    level.setBlock(new BlockPos(m.getX() + dx, y, m.getZ() + dz), Rift.ICHOR.get().defaultBlockState(), quiet);
                if (d >= CRATER && random.nextInt(3) == 0) // the lip thrown up
                    level.setBlock(bed.above(), STONE.get().defaultBlockState(), quiet);
            }
        // the stone itself, snapped in three, lying in its own crater
        int base = floor - DEPTH + 1;
        double heading = random.nextDouble() * Math.PI * 2;
        double ux = Math.cos(heading), uz = Math.sin(heading);
        double[][] pieces = {{-11, -3, 1.5}, {-1, 6, 3.0}, {8, 12, 4.5}};
        for (double[] piece : pieces)
            for (double along = piece[0]; along <= piece[1]; along += 0.5)
                for (int w = -2; w <= 1; w++)
                    for (int h = 0; h < 3; h++) {
                        double x = m.getX() + ux * along - uz * w, z = m.getZ() + uz * along + ux * w;
                        int y = base + h + (int) Math.round(piece[2] * (along - piece[0]) / (piece[1] - piece[0]));
                        BlockState s = (random.nextInt(9) == 0 ? CorruptWaystones.RUNE : CorruptWaystones.TILE).get().defaultBlockState();
                        level.setBlock(BlockPos.containing(x, y, z), random.nextInt(11) == 0 ? CorruptWaystones.SCAR.get().defaultBlockState() : s, quiet);
                    }
        level.sendParticles(ParticleTypes.EXPLOSION_EMITTER, m.getX(), floor + 3, m.getZ(), 14, 6, 4, 6, 0);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, m.getX(), floor + 8, m.getZ(), 300, 8, 8, 8, 0.2);
        for (int i = 0; i < 400; i++)
            level.sendParticles(StoneWatchers.mote(i % 4 == 0 ? CorruptWatcher.BLACK : CorruptWatcher.RED), m.getX(), floor + 4, m.getZ(), 0,
                    random.nextGaussian(), random.nextDouble() * 1.4, random.nextGaussian(), 0.8);
        level.playSound(null, m, SoundEvents.GENERIC_EXPLODE.value(), SoundSource.BLOCKS, 16.0F, 0.5F);
        level.playSound(null, m, SoundEvents.WITHER_SPAWN, SoundSource.HOSTILE, 8.0F, 0.6F);
    }

    /** What keeps crawling out of a crater while anyone is near it: never more than six about at once. */
    private static void crawl(ServerLevel level, BlockPos m) {
        if (level.getNearestPlayer(m.getX(), m.getY(), m.getZ(), 56, p -> !p.isSpectator() && !((net.minecraft.world.entity.player.Player) p).isCreative()) == null) return;
        if (level.getEntitiesOfClass(RiftMonster.class, new AABB(m).inflate(48, 24, 48)).size()
                + level.getEntitiesOfClass(RiftFlyer.class, new AABB(m).inflate(48, 40, 48)).size() >= 6) return;
        if (level.getRandom().nextInt(3) == 0) { // a wretch, out of the black blood itself and up, with no Warden left to catch it
            RiftFlyer wretch = RiftCreatures.FREE_WRETCH.get().create(level, EntitySpawnReason.TRIGGERED);
            if (wretch == null) return;
            wretch.snapTo(m.getX() + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, m.getX(), m.getZ()) + 1, m.getZ() + 0.5, 0, 0);
            wretch.setDeltaMovement(0, 0.8, 0);
            level.addFreshEntity(wretch);
            level.sendParticles(ParticleTypes.LARGE_SMOKE, wretch.getX(), wretch.getY(), wretch.getZ(), 30, 0.4, 0.7, 0.4, 0.05);
            level.playSound(null, wretch.blockPosition(), SoundEvents.VEX_CHARGE, SoundSource.HOSTILE, 2.0F, 0.5F);
            return;
        }
        RiftMonster.Kind[] kinds = {RiftMonster.Kind.ASH_HUSK, RiftMonster.Kind.ASH_HUSK, RiftMonster.Kind.CHAIN_WRAITH,
                RiftMonster.Kind.EYE_ACOLYTE, RiftMonster.Kind.BLOODBOUND_KNIGHT};
        RiftMonster monster = RiftCreatures.MONSTERS.get(kinds[level.getRandom().nextInt(kinds.length)]).get().create(level, EntitySpawnReason.TRIGGERED);
        if (monster == null) return;
        double a = level.getRandom().nextDouble() * Math.PI * 2, r = CRATER + 4 + level.getRandom().nextInt(6);
        int x = (int) Math.floor(m.getX() + Math.cos(a) * r), z = (int) Math.floor(m.getZ() + Math.sin(a) * r);
        if (!level.hasChunk(x >> 4, z >> 4)) return;
        monster.snapTo(x + 0.5, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z), z + 0.5, 0, 0);
        level.addFreshEntity(monster);
        level.sendParticles(ParticleTypes.LARGE_SMOKE, monster.getX(), monster.getY() + 0.8, monster.getZ(), 30, 0.4, 0.7, 0.4, 0.03);
    }

    @SubscribeEvent
    static void onStopped(ServerStoppedEvent event) {
        LATE.clear();
    }

    private RiftStones() {}
}
