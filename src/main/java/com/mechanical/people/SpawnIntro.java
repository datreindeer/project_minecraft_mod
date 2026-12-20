package com.mechanical.people;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;
import java.util.function.Supplier;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;
import com.mechanical.worldgen.SpawnMonument;
import com.mojang.serialization.Codec;

import net.minecraft.commands.Commands;
import net.minecraft.commands.arguments.EntityArgument;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.core.BlockPos;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.stats.Stats;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.RegisterCommandsEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.handling.IPayloadContext;

/**
 * The first arrival (docs/spawn-monument.md): a player who has never played here stands frozen and unharmed on the World
 * Spawn Monument while the Spawn Spirit welcomes them to the world by its name, then puts 10 points among the skills
 * (client.people.SpawnIntroScreen). One point is one level in that skill. The server holds everything: it freezes and
 * protects the player, re-sends the screen every two seconds so closing it does nothing, checks the packet again (right
 * length, no negative number, at most 10 in all), and after 5 minutes spends the points evenly so nobody is stuck.
 * The state is saved on the player (0 never seen, 1 pending, 2 done): leaving mid-intro restarts it on the next join.
 * Who gets it by themselves: nobody who has played before. A player with state 0 gets it only when the monument stands
 * within 32 blocks, under a minute of play time and not a single skill XP; every other state-0 player is marked done
 * silently (that is every player of a world that existed before this). /spawnintro &lt;player&gt; replays it for an op.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class SpawnIntro {
    public static final int POINTS = 10, TIMEOUT = 20 * 60 * 5, RESEND = 40;
    static final int NEVER = 0, PENDING = 1, DONE = 2, FRESH_TICKS = 20 * 60;
    static final double NEAR = 32;

    /** 0 never seen, 1 pending, 2 done (3: saved by the removed biome choice, counts as done). Survives death. */
    public static final Supplier<AttachmentType<Integer>> STATE = Mechanical.ATTACHMENTS.register("spawn_intro", () -> AttachmentType
            .<Integer>builder(() -> NEVER).serialize(Codec.INT.fieldOf("state")).copyOnDeath().build());

    /** Server to client: show the intro (the world's name, points to give, whether it has the main quest); 0 points closes it. */
    public record Open(String world, int points, boolean quest) implements CustomPacketPayload {
        public static final Type<Open> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "spawn_intro"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Open> CODEC = StreamCodec.composite(
                ByteBufCodecs.STRING_UTF8, Open::world, ByteBufCodecs.VAR_INT, Open::points, ByteBufCodecs.BOOL, Open::quest, Open::new);

        @Override
        public Type<Open> type() {
            return TYPE;
        }
    }

    /** Client to server: points per skill, in {@link Skill#values()} order. */
    public record Confirm(List<Integer> points) implements CustomPacketPayload {
        public static final Type<Confirm> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "spawn_intro_confirm"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Confirm> CODEC = StreamCodec.composite(
                ByteBufCodecs.VAR_INT.apply(ByteBufCodecs.list(64)), Confirm::points, Confirm::new);

        @Override
        public Type<Confirm> type() {
            return TYPE;
        }
    }

    /** Who is in the intro right now, and for how long (server memory only: the saved state restarts it). */
    static final class Session {
        final Vec3 anchor;
        int ticks;

        Session(Vec3 anchor) {
            this.anchor = anchor;
        }
    }

    static final Map<UUID, Session> SESSIONS = new HashMap<>();

    /** Loads the class so the attachment registers. */
    public static void init() {}

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Open.TYPE, Open.CODEC).playToServer(Confirm.TYPE, Confirm.CODEC,
                (payload, context) -> onConfirm(payload, context));
    }

    private static void onConfirm(Confirm payload, IPayloadContext context) {
        if (context.player() instanceof ServerPlayer player && !confirm(player, payload.points())) send(player, POINTS); // refused: ask again
    }

    // ------------------------------------------------------------------ who gets it, and when

    public static boolean active(Player player) {
        return SESSIONS.containsKey(player.getUUID());
    }

    /** Whether a player the intro has never been decided for should get it: next to the monument, new to the world and the skills. */
    static boolean isNew(ServerPlayer player) {
        BlockPos c = SpawnMonument.centre((ServerLevel) player.level());
        return c != null && Math.hypot(c.getX() + 0.5 - player.getX(), c.getZ() + 0.5 - player.getZ()) < NEAR
                && player.getStats().getValue(Stats.CUSTOM.get(Stats.PLAY_TIME)) < FRESH_TICKS
                && player.getData(Skills.XP.get()).values().stream().allMatch(v -> v <= 0);
    }

    @SubscribeEvent
    static void onLogin(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        int state = player.getData(STATE.get());
        if (state == DONE) return;
        if (state > DONE) { // left while choosing a biome, which no longer is asked
            finish(player);
            return;
        }
        if (state == NEVER && !isNew(player)) {
            player.setData(STATE.get(), DONE);
            return;
        }
        begin(player);
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        SESSIONS.remove(event.getEntity().getUUID());
    }

    /** Starts (or restarts) the intro: frozen where the player stands, the spirit greets them, the screen opens. */
    public static void begin(ServerPlayer player) {
        player.setData(STATE.get(), PENDING);
        SESSIONS.put(player.getUUID(), new Session(player.position()));
        ServerLevel level = (ServerLevel) player.level();
        BlockPos c = SpawnMonument.centre(level);
        if (c != null) {
            SpawnSpirit spirit = SpawnMonument.ensureSpirit(level, c);
            if (spirit == null && !SpawnMonument.spirits(level, c).isEmpty()) spirit = SpawnMonument.spirits(level, c).getFirst();
            if (spirit != null) spirit.greet(player);
        }
        send(player, POINTS);
    }

    private static void send(ServerPlayer player, int points) {
        if (player instanceof FakePlayer) return;
        PacketDistributor.sendToPlayer(player, new Open(SpawnMonument.worldName(), points, com.mechanical.worldgen.MainQuestSetting.enabled));
    }

    // ------------------------------------------------------------------ while it lasts

    /** Per tick: hold the player at their anchor, ask again for the screen, give up after {@link #TIMEOUT}. */
    static void tick(ServerPlayer player) {
        Session s = SESSIONS.get(player.getUUID());
        if (s == null) return;
        if (++s.ticks > TIMEOUT) {
            timeout(player);
            return;
        }
        player.setDeltaMovement(Vec3.ZERO);
        if (!(player instanceof FakePlayer) && player.position().distanceToSqr(s.anchor) > 0.01)
            player.connection.teleport(s.anchor.x, s.anchor.y, s.anchor.z, player.getYRot(), player.getXRot());
        if (s.ticks % RESEND == 0) send(player, POINTS); // the client keeps its screen if it still has it, else it comes back
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player) tick(player);
    }

    @SubscribeEvent
    static void onDamage(LivingIncomingDamageEvent event) {
        if (event.getEntity() instanceof Player p && active(p)) event.setCanceled(true);
    }

    @SubscribeEvent
    static void onAttack(AttackEntityEvent event) {
        if (active(event.getEntity())) event.setCanceled(true);
    }

    // ------------------------------------------------------------------ the points

    /** Right length, nothing negative, at most {@link #POINTS} in all. */
    public static boolean valid(List<Integer> points) {
        if (points == null || points.size() != Skill.values().length) return false;
        long sum = 0;
        for (Integer n : points) {
            if (n == null || n < 0 || n > POINTS) return false;
            sum += n;
        }
        return sum <= POINTS;
    }

    /** The player's answer to the points: false (and nothing happens) unless they are in the intro and the answer is {@link #valid}. */
    public static boolean confirm(ServerPlayer player, List<Integer> points) {
        if (!active(player) || !valid(points)) return false;
        giveLevels(player, points);
        finish(player);
        return true;
    }

    /** One level per point in each skill (XP up to the start of that level), in {@link Skill#values()} order. Also the Scrolls of Experience. */
    static void giveLevels(ServerPlayer player, List<Integer> points) {
        Skill[] skills = Skill.values();
        for (int i = 0; i < skills.length; i++) {
            int n = points.get(i);
            if (n > 0) Skills.addXp(player, skills[i], Skills.xpForLevel(Skills.level(player, skills[i]) + n) - Skills.xp(player, skills[i]));
        }
    }

    /** Five minutes without an answer: the points go evenly over every skill (a bit under half a level each). */
    static void timeout(ServerPlayer player) {
        for (Skill s : Skill.values()) Skills.addXp(player, s, POINTS * 100 / Skill.values().length);
        finish(player);
    }

    private static void finish(ServerPlayer player) {
        SESSIONS.remove(player.getUUID());
        player.setData(STATE.get(), DONE);
        FirePit.award(player, "stone_age/light_at_the_start"); // the welcome was the meeting: no second click needed
        FirePit.award(player, "stone_age/first_strengths");
        FirePit.award(player, "main_quest/root");
        send(player, 0);
        if (!(player instanceof FakePlayer))
            player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.2F);
    }

    // ------------------------------------------------------------------ /spawnintro

    @SubscribeEvent
    static void registerCommands(RegisterCommandsEvent event) {
        event.getDispatcher().register(Commands.literal("spawnintro").requires(Commands.hasPermission(Commands.LEVEL_GAMEMASTERS))
                .then(Commands.argument("player", EntityArgument.player()).executes(ctx -> {
                    ServerPlayer p = EntityArgument.getPlayer(ctx, "player");
                    begin(p);
                    ctx.getSource().sendSuccess(() -> Component.literal("Replaying the welcome for " + p.getName().getString()), true);
                    return 1;
                })));
    }

    private SpawnIntro() {}
}
