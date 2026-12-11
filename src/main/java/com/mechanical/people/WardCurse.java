package com.mechanical.people;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.RigTravel;
import com.mechanical.worldgen.WardLine;

import io.netty.buffer.ByteBuf;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.levelgen.Heightmap;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * The Ward's Curse (docs/wardens-clearing-plan.md §10): the strength that keeps the monsters out of The Warded Wood keeps
 * its people in, and the people outside out. The dark is a band across The Wardens' Clearing: a player in it without a lit
 * Warden's Lantern ({@link WardensLantern#carriesLight}) walks into a darkness of souls, thicker the further from either
 * edge ({@link #darkness}); {@link #DEPTH} blocks past an edge's {@link #MARGIN} (or after {@link #LINGER} ticks in it)
 * the screen fades and they wake on the side they came from: inside the wall at the nearest gate facing in, or beyond the
 * clearing facing out. Each player's side changes only by crossing with a light; on the other side without one (a pearl,
 * the Nether, a teleport) they are taken back. No harm, nothing lost; a ridden horse or boat comes along. Players only,
 * not creative or spectators; worlds without a wall (no {@link WardLine}) have no curse. It never breaks.
 * The client draws it all from {@link CursePayload} (client/WardCurseClient).
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class WardCurse {
    /** The band starts this far out from the wall and ends this far in from the clearing's outer edge: both walls are free. */
    public static final double MARGIN = 12;
    /** How far into the band from an edge the dark takes you. */
    public static final double DEPTH = 16;
    /** Standing in the dark this long takes you too. */
    public static final int LINGER = 400;
    /** Ticks the screen takes to go black before the waking. */
    public static final int FADE = 50;
    /** How far past the outer wall a player from the outside wakes: clear of its rubble and towers. */
    static final double OUT_HOME = 16;
    public static final byte NONE = 0, TAKING = 1, WOKE = 2;

    /**
     * The wall as the curse sees it: the signed distance (negative inside), the clearing's width there, and where a taken
     * player wakes {x, z, yaw}, inside or out.
     */
    public interface Ward {
        double distance(double x, double z);

        double width(double x, double z);

        double[] home(double x, double z, boolean outside);
    }

    /** Each player's state, kept over log-outs (a take under way starts over). */
    static final class State {
        float sent = -1;
        int inDark, taking = -1;
        /** Taken by the dead of the watch ({@link #curse}): a lit lantern does not stop it. */
        boolean forced;
        /** The side the player belongs to, null until first seen by a wall. */
        @Nullable Boolean outside;
    }

    // shortcut: kept in memory only, so a server restart forgets sides (a Nether trip across then gets through); save it in player data if that matters
    private static final Map<UUID, State> STATES = new HashMap<>();

    public static void init() {
        Aldric.CURSE_TOLD.add(WardCurse::toldByAldric);
    }

    /** How dark it is without a light at a signed distance from the wall where the clearing is {@code width} wide: 0 near either edge, 1 at depth. */
    public static float darkness(double distance, double width) {
        return (float) Mth.clamp(Math.min(distance - MARGIN, width - MARGIN - distance) / DEPTH, 0, 1);
    }

    /** Which side a point is on: past the band's middle is outside. */
    static boolean outside(double distance, double width) {
        return distance > width / 2;
    }

    /** The world's wall, or null (another dimension, a world without one, the line still being worked out). */
    static @Nullable Ward ward(ServerLevel level) {
        if (level.dimension() != Level.OVERWORLD) return null;
        WardLine line = WardLine.ready(level);
        if (line == null) return null;
        return new Ward() {
            @Override
            public double distance(double x, double z) {
                return line.distance(x, z);
            }

            @Override
            public double width(double x, double z) {
                return line.distance(x, z) - line.outer().distance(x, z); // inner wall to outer wall
            }

            @Override
            public double[] home(double x, double z, boolean outside) {
                return outside ? line.homeOutside(level, x, z, OUT_HOME) : line.home(level, x, z);
            }
        };
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player instanceof FakePlayer) return;
        tick(player, ward(player.level()));
    }

    @SubscribeEvent
    static void onLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        State s = STATES.get(event.getEntity().getUUID());
        if (s == null) return;
        s.taking = -1;
        s.forced = false;
        s.inDark = 0;
        s.sent = -1;
    }

    /** One tick of the curse for one player against {@code ward} (tests call this with a wall of their own). */
    public static void tick(ServerPlayer player, @Nullable Ward ward) {
        State s = STATES.computeIfAbsent(player.getUUID(), k -> new State());
        boolean exempt = ward == null || player.isCreative() || player.isSpectator() || !player.isAlive();
        double d = ward == null ? 0 : ward.distance(player.getX(), player.getZ());
        double w = ward == null || d <= 0 ? 0 : ward.width(player.getX(), player.getZ());
        boolean out = ward != null && outside(d, w);
        if (exempt) {
            if (ward != null && player.isAlive()) s.outside = out; // creative crosses freely (the Nether keeps the side)
            s.taking = -1;
            s.forced = false;
            s.inDark = 0;
            send(player, s, 0, NONE);
            return;
        }
        float dark = 0;
        if (WardensLantern.carriesLight(player)) {
            if (!s.forced) s.taking = -1;
            s.outside = out;
            if (d > -6 && d < w + 6 && player.tickCount % 5 == 0) shy(player);
            if (d > w) FirePit.award(player, "main_quest/beyond_the_ward");
        } else {
            if (s.outside == null) s.outside = out;
            dark = s.outside == out ? darkness(d, w) : 1; // on the other side without having crossed with a light: taken back
        }
        if (s.taking >= 0) {
            if (++s.taking < FADE) {
                send(player, s, 1, TAKING);
                return;
            }
            take(player, ward, Boolean.TRUE.equals(s.outside));
            s.taking = -1;
            s.forced = false;
            s.inDark = 0;
            send(player, s, 0, WOKE);
            return;
        }
        s.inDark = dark > 0 ? s.inDark + 1 : 0;
        if (dark >= 1 || s.inDark > LINGER) {
            s.taking = 0;
            player.level().playSound(null, player.blockPosition(), SoundEvents.SOUL_ESCAPE.value(), SoundSource.PLAYERS, 1.0F, 0.6F);
            send(player, s, 1, TAKING);
            return;
        }
        send(player, s, dark, NONE);
    }

    /**
     * The curse laid on a grave robber (worldgen.WardRuins: a warden's cairn dug into): the souls take the player now,
     * wherever they stand and lantern or not, with the same fade and waking at the nearest gate. Not creative or spectators,
     * nor in a world without a wall.
     */
    public static void curse(ServerPlayer player) {
        if (player.isCreative() || player.isSpectator() || ward(player.level()) == null) return;
        State s = STATES.computeIfAbsent(player.getUUID(), k -> new State());
        if (s.taking >= 0) return;
        s.taking = 0;
        s.forced = true;
        send(player, s, 1, TAKING);
    }

    /** Whether the curse is taking this player right now (the screen going black). */
    public static boolean taking(ServerPlayer player) {
        State s = STATES.get(player.getUUID());
        return s != null && s.taking >= 0;
    }

    /** Sets the player (with a horse or boat they steer) down on their side: inside at the nearest gate facing in, or beyond the clearing facing out. */
    static void take(ServerPlayer player, Ward ward, boolean outside) {
        ServerLevel level = player.level();
        double[] h = ward.home(player.getX(), player.getZ(), outside);
        int x = Mth.floor(h[0]), z = Mth.floor(h[1]);
        level.getChunk(x >> 4, z >> 4);
        int y = level.getHeight(Heightmap.Types.MOTION_BLOCKING_NO_LEAVES, x, z);
        Entity root = player.getRootVehicle();
        if (root != player && root.getControllingPassenger() != player) {
            player.stopRiding();
            root = player;
        }
        // shortcut: a cart or wagon behind the horse stays where it was (RigTravel.rig could bring it), when a player asks
        level.sendParticles(ParticleTypes.SOUL, player.getX(), player.getY() + 1, player.getZ(), 12, 0.4, 0.8, 0.4, 0.04);
        RigTravel.move(level, Map.of(root, new Vec3(x + 0.5, y, z + 0.5)), (float) h[2]);
        player.resetFallDistance();
        level.playSound(null, x + 0.5, y + 1, z + 0.5, SoundEvents.AMBIENT_SOUL_SAND_VALLEY_MOOD.value(), SoundSource.PLAYERS, 0.8F, 0.7F);
        player.sendOverlayMessage(Component.translatable(outside ? "message.mechanical.ward_curse.woke_out" : "message.mechanical.ward_curse.woke"));
        FirePit.award(player, "stone_age/the_ward_holds");
    }

    /** Souls gather round a lantern's bearer near the wall, but shy from its light: they drift away as they rise. */
    private static void shy(ServerPlayer player) {
        ServerLevel level = player.level();
        var r = player.getRandom();
        for (int i = 0; i < 2; i++) {
            double a = r.nextDouble() * Math.PI * 2, dist = 3.2 + r.nextDouble() * 1.8;
            double x = player.getX() + Math.cos(a) * dist, z = player.getZ() + Math.sin(a) * dist, y = player.getY() + 0.2 + r.nextDouble() * 1.6;
            level.sendParticles(i == 0 ? ParticleTypes.SOUL : ParticleTypes.SCULK_SOUL, x, y, z, 0, Math.cos(a), 0.5, Math.sin(a), 0.04);
        }
        if (r.nextInt(16) == 0)
            level.playSound(null, player.blockPosition(), SoundEvents.AMBIENT_SOUL_SAND_VALLEY_ADDITIONS.value(), SoundSource.AMBIENT, 0.35F, 0.8F);
    }

    private static void send(ServerPlayer player, State s, float dark, byte phase) {
        float q = Math.round(dark * 50) / 50F + phase * 2; // phase folded in: a change of either is sent
        if (q == s.sent) return;
        s.sent = q;
        if (player.connection != null && player.connection.hasChannel(CursePayload.TYPE)) PacketDistributor.sendToPlayer(player, new CursePayload(dark, phase));
    }

    /**
     * TODO(feat/lindholt): the main quest step "find old Aldric in Lindholt" plugs in here. Old Aldric calls this when he
     * has told the player of the wall and the curse; add the row ("aldric", "eldrin", ...) to main_quest in
     * gen_advancements.py and make it the parent of "wardens_lantern" there.
     */
    public static void toldByAldric(ServerPlayer player) {
        FirePit.award(player, "main_quest/aldric");
    }

    /**
     * May the player be sent to x,z (a wizard's teleport)? Not into the clearing's dark nor to the other side without a lit
     * lantern: the souls would only drag them straight back.
     */
    public static boolean mayGoTo(ServerPlayer player, ServerLevel to, double x, double z) {
        if (player.isCreative() || WardensLantern.carriesLight(player)) return true;
        Ward ward = ward(to);
        if (ward == null) return true;
        double d = ward.distance(x, z), w = d <= 0 ? 0 : ward.width(x, z);
        State s = STATES.get(player.getUUID());
        boolean side = s != null && s.outside != null ? s.outside : false; // never seen by a wall: they start inside
        return darkness(d, w) == 0 && outside(d, w) == side;
    }

    /** Server -> client: how dark the curse is (0..1) and its phase ({@link #NONE}, {@link #TAKING}, {@link #WOKE}). */
    public record CursePayload(float dark, byte phase) implements CustomPacketPayload {
        public static final Type<CursePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "ward_curse"));
        public static final StreamCodec<ByteBuf, CursePayload> CODEC = StreamCodec.composite(ByteBufCodecs.FLOAT, CursePayload::dark,
                ByteBufCodecs.BYTE, CursePayload::phase, CursePayload::new);

        @Override
        public Type<CursePayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(CursePayload.TYPE, CursePayload.CODEC);
    }

    private WardCurse() {}
}
