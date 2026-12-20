package com.mechanical.ritual;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.Locale;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.mechanical.Mechanical;
import com.mechanical.ritual.items.RitualEffects;
import com.mojang.brigadier.arguments.IntegerArgumentType;
import com.mojang.brigadier.builder.LiteralArgumentBuilder;

import net.minecraft.commands.CommandSourceStack;
import net.minecraft.commands.Commands;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.Mob;
import net.minecraft.world.entity.monster.Enemy;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.EntityJoinLevelEvent;
import net.neoforged.neoforge.event.entity.EntityTeleportEvent;
import net.neoforged.neoforge.event.entity.living.LivingDropsEvent;
import net.neoforged.neoforge.event.entity.living.LivingExperienceDropEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.level.BlockEvent;
import net.neoforged.neoforge.event.level.block.BreakBlockEvent;
import net.neoforged.neoforge.event.level.ExplosionEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Ritual Circles (TODO #51, docs/ritual-circles-plan.md): the rules round the altar ({@link RitualAltarBlockEntity}
 * runs a ritual itself). Right-click the altar: {@link #open} sends the screen (client.ritual.RitualScreen); its Start
 * comes back as {@link Start} and {@link #start} checks it: not Peaceful, nothing running, not used up by this player,
 * standing in the inner ring. While a ritual runs nobody breaks or places a block in its arena, explosions spare it,
 * participants can't pearl, eat chorus fruit or be spread out of it, its monsters drop nothing, a participant's grave
 * goes just outside the barrier ({@link #graveSpot}, used by graves.Graves), and one who logs out is moved outside the
 * barrier when he next logs in. {@code /ritual place <level> <group>} builds a whole circle at your feet (RitualCircle).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Ritual {
    public static final int LEVELS = 5;
    /** Waves per level (the last is the boss), boss health per level (more for each extra participant). */
    static final int[] WAVES = {3, 4, 5, 6, 8};
    static final int[] BOSS_HEALTH = {120, 180, 260, 360, 500};
    /** The inner ring (who stands in it at Start takes part), the barrier's radius and height. */
    public static final double INNER = 6.5, BARRIER = 11, HEIGHT = 6.5;
    public static final int COUNTDOWN = 60, NEXT_WAVE = 100;
    public static final String MOB_TAG = "mechanical_ritual", BOSS_TAG = "mechanical_ritual_boss";
    /** Persistent player data: where the ritual he logged out of stood, to put him outside it on his next login. */
    static final String EJECT = "mechanical_ritual_eject";

    /** Altars with a ritual running, on the server. */
    public static final Set<RitualAltarBlockEntity> RUNNING = Collections.newSetFromMap(new java.util.IdentityHashMap<>());

    public enum Group {
        COLD, SAND, FOREST, SWAMP, MOUNTAIN, PLAINS;

        public String key() {
            return name().toLowerCase(Locale.ROOT);
        }

        public static Group of(String key) {
            for (Group g : values()) if (g.key().equals(key)) return g;
            return PLAINS;
        }
    }

    public static int waves(int level) {
        return WAVES[Math.clamp(level, 1, LEVELS) - 1];
    }

    /** Max health is capped at 1024 by vanilla; past that the boss takes less damage instead (see {@link #bossDamageTaken}). */
    public static float bossHealth(int level, int participants) {
        return Math.min(1024F, rawBossHealth(level, participants));
    }

    static float rawBossHealth(int level, int participants) {
        return BOSS_HEALTH[Math.clamp(level, 1, LEVELS) - 1] * (1 + 0.6F * Math.max(0, participants - 1));
    }

    /** Share of incoming damage a boss takes, so a capped boss lasts as long as its uncapped health would. */
    public static float bossDamageTaken(int level, int participants) {
        return bossHealth(level, participants) / rawBossHealth(level, participants);
    }

    public static void init() {
        RitualBlocks.init();
    }

    // ------------------------------------------------------------------ payloads

    /** The screen's state of the circle for this player. */
    public static final int OK = 0, USED = 1, RUNNING_NOW = 2, SLEEPS = 3;

    /** Server to client: open the altar's screen. */
    public record Open(BlockPos pos, int level, int group, int status, boolean inside, List<String> players) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "ritual_open"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Open::pos,
                ByteBufCodecs.VAR_INT, Open::level, ByteBufCodecs.VAR_INT, Open::group, ByteBufCodecs.VAR_INT, Open::status,
                ByteBufCodecs.BOOL, Open::inside, ByteBufCodecs.STRING_UTF8.apply(ByteBufCodecs.list(64)), Open::players, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** Client to server: Start pressed at the altar here. */
    public record Start(BlockPos pos) implements CustomPacketPayload {
        public static final Type<Start> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "ritual_start"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Start> CODEC = StreamCodec.composite(BlockPos.STREAM_CODEC, Start::pos, Start::new);

        @Override
        public Type<Start> type() {
            return TYPE;
        }
    }

    /** Server to client: the ritual HUD; {@code waves == 0} clears it. Countdown and next wave in ticks. */
    public record Hud(int wave, int waves, int left, int countdown, int next) implements CustomPacketPayload {
        public static final Type<Hud> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "ritual_hud"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Hud> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Hud::wave,
                ByteBufCodecs.VAR_INT, Hud::waves, ByteBufCodecs.VAR_INT, Hud::left, ByteBufCodecs.VAR_INT, Hud::countdown,
                ByteBufCodecs.VAR_INT, Hud::next, Hud::new);

        @Override
        public Type<Hud> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Open.TYPE, Open.CODEC).playToClient(Hud.TYPE, Hud.CODEC)
                .playToServer(Start.TYPE, Start.CODEC, (payload, context) -> {
                    if (context.player() instanceof ServerPlayer p && p.level().isLoaded(payload.pos())
                            && p.level().getBlockEntity(payload.pos()) instanceof RitualAltarBlockEntity altar
                            && p.distanceToSqr(Vec3.atCenterOf(payload.pos())) < 16 * 16)
                        start(p, altar);
                });
    }

    static void hud(ServerPlayer p, @Nullable RitualAltarBlockEntity altar) {
        if (p instanceof FakePlayer || p.hasDisconnected()) return;
        PacketDistributor.sendToPlayer(p, altar == null ? new Hud(0, 0, 0, 0, 0)
                : new Hud(altar.wave, altar.waves, altar.enemiesLeft(), altar.sealed() ? 0 : altar.countdown, altar.nextIn));
    }

    // ------------------------------------------------------------------ the screen and Start

    /** Why this player can't start a ritual here now, or null if he can. */
    public static @Nullable Component refuse(ServerPlayer p, RitualAltarBlockEntity altar) {
        int status = status(p, altar);
        if (status != OK) return Component.translatable(switch (status) {
            case USED -> "message.mechanical.ritual.used";
            case RUNNING_NOW -> "message.mechanical.ritual.running";
            default -> "message.mechanical.ritual.sleeps";
        });
        return altar.inRing(p) ? null : Component.translatable("message.mechanical.ritual.step_in");
    }

    static int status(ServerPlayer p, RitualAltarBlockEntity altar) {
        if (p.level().getDifficulty() == Difficulty.PEACEFUL) return SLEEPS;
        if (altar.running()) return RUNNING_NOW;
        return altar.usedBy().contains(p.getUUID()) ? USED : OK;
    }

    /** Everyone standing in the inner ring now (and {@code p} if he does). */
    static List<ServerPlayer> inside(ServerPlayer p, RitualAltarBlockEntity altar) {
        List<ServerPlayer> out = new ArrayList<>();
        if (altar.inRing(p) && !p.isSpectator()) out.add(p);
        for (ServerPlayer other : p.level().players())
            if (other != p && !other.isSpectator() && other.isAlive() && altar.inRing(other)) out.add(other);
        return out;
    }

    public static void open(ServerPlayer p, RitualAltarBlockEntity altar) {
        if (p instanceof FakePlayer) return;
        List<String> names = inside(p, altar).stream().map(s -> s.getName().getString()).toList();
        PacketDistributor.sendToPlayer(p, new Open(altar.getBlockPos(), altar.ritualLevel(), altar.group().ordinal(), status(p, altar),
                altar.inRing(p), names));
    }

    /** Start pressed: true if the ritual began (with everyone in the ring); else the player is told why not. */
    public static boolean start(ServerPlayer p, RitualAltarBlockEntity altar) {
        Component no = refuse(p, altar);
        if (no != null) {
            p.sendOverlayMessage(no);
            return false;
        }
        altar.begin(inside(p, altar));
        return true;
    }

    // ------------------------------------------------------------------ the arena's rules

    static @Nullable RitualAltarBlockEntity arenaAt(Level level, BlockPos pos) {
        for (RitualAltarBlockEntity a : RUNNING) if (a.getLevel() == level && a.inArena(pos)) return a;
        return null;
    }

    public static @Nullable RitualAltarBlockEntity ritualOf(Entity e) {
        for (RitualAltarBlockEntity a : RUNNING) if (a.participants().containsKey(e.getUUID())) return a;
        return null;
    }

    @SubscribeEvent
    static void onBreak(BreakBlockEvent event) {
        if (event.getLevel() instanceof Level level && arenaAt(level, event.getPos()) != null) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onPlace(BlockEvent.EntityPlaceEvent event) {
        if (event.getLevel() instanceof Level level && arenaAt(level, event.getPos()) != null) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onExplode(ExplosionEvent.Detonate event) {
        if (!RUNNING.isEmpty()) event.getAffectedBlocks().removeIf(p -> arenaAt(event.getLevel(), p) != null);
    }

    /** Pearls, chorus fruit, /spreadplayers: not out of a ritual (anything else that gets out is put back by the barrier). */
    @SubscribeEvent
    static void onTeleport(EntityTeleportEvent event) {
        if (!(event instanceof EntityTeleportEvent.TeleportCommand) && ritualOf(event.getEntity()) != null) event.setCanceled(true);
    }

    /** A ritual's monsters drop nothing (the rewards come from the altar), not even XP orbs over the vanilla ones. */
    @SubscribeEvent
    static void onDrops(LivingDropsEvent event) {
        if (event.getEntity().entityTags().contains(MOB_TAG)) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onXp(LivingExperienceDropEvent event) {
        if (event.getEntity().entityTags().contains(BOSS_TAG)) event.setDroppedExperience(0); // the boss pays out in the cache
    }

    /** A monster coming into a sealed arena (a Necromancer's Draugr, a boss's adds, the boss itself) is the ritual's. */
    @SubscribeEvent
    static void onJoin(EntityJoinLevelEvent event) {
        if (RUNNING.isEmpty() || !(event.getEntity() instanceof Mob m) || event.getLevel().isClientSide() || RitualEffects.isGuard(m)) return;
        RitualAltarBlockEntity altar = arenaAt(event.getLevel(), m.blockPosition());
        if (altar == null || !altar.sealed()) return;
        boolean tagged = m.entityTags().contains(MOB_TAG); // a boss's adds come with the tag on; their boss keeps count of them
        if (tagged || m instanceof Enemy) altar.free(m);
        if (!tagged && m instanceof Enemy) altar.takeIn(m);
    }

    /** Where a participant's grave goes: just outside the barrier, on the ground, on his side of the circle. */
    public static BlockPos graveSpot(ServerPlayer p) {
        RitualAltarBlockEntity altar = ritualOf(p);
        if (altar == null || altar.getLevel() != p.level()) return p.blockPosition();
        return outside(p.level(), altar, p.getX(), p.getZ());
    }

    /** The middle of the running circle this stands in, else where it stands: what a boss calls its home. */
    public static Vec3 middle(Entity e) {
        RitualAltarBlockEntity altar = arenaAt(e.level(), e.blockPosition());
        return altar != null ? altar.centre() : e.position();
    }

    static BlockPos outside(ServerLevel level, RitualAltarBlockEntity altar, double x, double z) {
        Vec3 c = altar.centre();
        double dx = x - c.x, dz = z - c.z, d = Math.hypot(dx, dz);
        if (d < 1.0E-3) {
            dx = 1;
            d = 1;
        }
        double k = (BARRIER + 2.0) / d;
        int bx = (int) Math.floor(c.x + dx * k), bz = (int) Math.floor(c.z + dz * k);
        return new BlockPos(bx, level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, bx, bz), bz);
    }

    /** Puts a player at x, y, z here (a FakePlayer-like test player's connection ignores teleports: set it too). */
    static void move(ServerPlayer p, ServerLevel level, double x, double y, double z) {
        if (p.level() != level) {
            p.teleportTo(level, x, y, z, Set.of(), p.getYRot(), p.getXRot(), false);
            return;
        }
        p.setPos(x, y, z);
        p.connection.teleport(x, y, z, p.getYRot(), p.getXRot());
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p)) return;
        RitualAltarBlockEntity altar = ritualOf(p);
        if (altar == null) return;
        CompoundTag tag = new CompoundTag();
        tag.putLong("pos", altar.getBlockPos().asLong());
        tag.putString("dim", altar.getLevel().dimension().identifier().toString());
        p.getPersistentData().put(EJECT, tag);
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer p) || !p.getPersistentData().contains(EJECT)) return;
        CompoundTag tag = p.getPersistentData().getCompoundOrEmpty(EJECT);
        p.getPersistentData().remove(EJECT);
        ServerLevel level = p.level().getServer().getLevel(ResourceKey.create(Registries.DIMENSION,
                Identifier.parse(tag.getStringOr("dim", "minecraft:overworld"))));
        if (level == null || p.level() != level) return;
        BlockPos pos = BlockPos.of(tag.getLongOr("pos", 0));
        if (!(level.getBlockEntity(pos) instanceof RitualAltarBlockEntity altar) || !altar.inArena(p.blockPosition())) return;
        BlockPos out = outside(level, altar, p.getX(), p.getZ());
        move(p, level, out.getX() + 0.5, out.getY(), out.getZ() + 0.5);
        p.sendSystemMessage(Component.translatable("message.mechanical.ritual.cast_out"));
    }

    // ------------------------------------------------------------------ /ritual place

    @SubscribeEvent
    static void registerCommands(RegisterCommandsEvent event) {
        var lvl = Commands.argument("level", IntegerArgumentType.integer(1, LEVELS));
        for (Group g : Group.values()) lvl.then(Commands.literal(g.key()).executes(ctx -> place(ctx.getSource(),
                IntegerArgumentType.getInteger(ctx, "level"), g)));
        LiteralArgumentBuilder<CommandSourceStack> root = Commands.literal("ritual").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.literal("place").then(lvl));
        event.getDispatcher().register(root);
    }

    private static int place(CommandSourceStack source, int level, Group group) {
        BlockPos feet = BlockPos.containing(source.getPosition());
        BlockPos altar = RitualCircle.build(source.getLevel(), feet, level, group);
        source.sendSuccess(() -> Component.literal("Built a level " + level + " " + group.key() + " Ritual Circle, altar at "
                + altar.getX() + " " + altar.getY() + " " + altar.getZ()), true);
        if (source.getEntity() instanceof Player p) p.teleportTo(altar.getX() + 0.5, altar.getY(), altar.getZ() + 2.5); // off the altar's block
        return 1;
    }

    private Ritual() {}
}
