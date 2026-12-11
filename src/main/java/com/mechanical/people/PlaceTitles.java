package com.mechanical.people;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Supplier;

import org.jspecify.annotations.Nullable;

import com.mechanical.FirePit;
import com.mechanical.Mechanical;
import com.mechanical.worldgen.CapitalSite;
import com.mechanical.worldgen.OldWard;
import com.mechanical.worldgen.WardLine;
import com.mechanical.worldgen.WardensClearing;
import com.mojang.serialization.Codec;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Place names as you walk in and out (docs/warded-wood-plan.md §4): once a second each player is checked against a
 * small list of places, each a signed distance (negative inside) and a margin. Leaving needs more than +MARGIN, entering
 * less than -MARGIN, so walking along a border never flickers. A change sends the client a calm title
 * (client/PlaceTitleOverlay). Who is inside what is kept per player, so logging in says nothing.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class PlaceTitles {
    public static final int MARGIN = 12;

    /** A place: its id (also the lang key place.mechanical.&lt;id&gt;), the advancement for entering and for leaving it (or null). */
    record Place(String id, @Nullable String enter, @Nullable String leave, Distance distance) {}

    interface Distance {
        /** Signed distance from x,z to the place's border, negative inside; null where the world has no such place (yet). */
        @Nullable Double at(ServerLevel level, double x, double z);
    }

    static final List<Place> PLACES = List.of(
            new Place("warded_wood", null, "stone_age/beyond_the_old_ward", (level, x, z) -> {
                WardLine line = WardLine.ready(level);
                return line == null ? null : line.distance(x, z);
            }),
            // after the wood: walking out through a gate shows "leaving The Warded Wood", then "entering The Wardens' Clearing"
            new Place("wardens_clearing", "stone_age/the_wardens_clearing", null, (level, x, z) -> {
                WardLine line = WardLine.ready(level);
                return line == null ? null : WardensClearing.ring(line, x, z);
            }),
            new Place("kingsreach", "stone_age/all_roads_lead_to_kingsreach", null, CapitalSite::distance),
            new Place("lindholt", "stone_age/lindholt", null, com.mechanical.worldgen.Lindholt::distance),
            new Place("ashford", "stone_age/ashes_of_ashford", null, com.mechanical.worldgen.AshfordTown::distance));

    /** The places a player is inside (ids); absent until the player is first checked, which records without a title. */
    public static final Supplier<AttachmentType<List<String>>> INSIDE = Mechanical.ATTACHMENTS.register("places_inside",
            () -> AttachmentType.<List<String>>builder(() -> List.of()).serialize(Codec.STRING.listOf().fieldOf("places")).copyOnDeath().build());

    public static void init() {}

    /**
     * The new state of one place given the old and the distance: inside only below -margin, outside only above +margin,
     * unchanged between.
     */
    public static boolean inside(boolean was, double distance, int margin) {
        return was ? distance <= margin : distance < -margin;
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (!(event.getEntity() instanceof ServerPlayer player) || player.tickCount % 20 != 7 || player.isSpectator()) return;
        if (!(player.level() instanceof ServerLevel level) || level.dimension() != Level.OVERWORLD) return;
        boolean known = player.hasData(INSIDE);
        List<String> was = player.getData(INSIDE), now = new ArrayList<>(was);
        Double[] ds = new Double[PLACES.size()];
        for (int i = 0; i < ds.length; i++) {
            ds[i] = PLACES.get(i).distance.at(level, player.getX(), player.getZ());
            // without a lit lantern the Ward holds you (WardCurse): no "leaving" title or advancement on the way to being dragged back
            if (ds[i] != null && PLACES.get(i).id.equals("warded_wood") && !player.isCreative() && !WardensLantern.carriesLight(player)) ds[i] = Math.min(ds[i], 0.0);
            if (ds[i] == null && !known) return; // first record once every place is known, or the first real check would greet
        }
        for (int i = 0; i < ds.length; i++) {
            Place p = PLACES.get(i);
            Double d = ds[i];
            if (d == null) continue;
            boolean in = was.contains(p.id), next = inside(in, d, MARGIN);
            if (next == in && known) continue;
            if (next) now.add(p.id);
            else now.remove(p.id);
            if (!known) continue; // the first check only records
            if (player.connection.hasChannel(PlaceTitlePayload.TYPE)) PacketDistributor.sendToPlayer(player, new PlaceTitlePayload(next, p.id));
            if (next && p.id.equals("wardens_clearing")) com.mechanical.map.Areas.visitClearing(player, WardLine.ready(level));
            String adv = next ? p.enter : p.leave;
            if (adv != null) FirePit.award(player, adv);
        }
        if (!known || !now.equals(was)) player.setData(INSIDE, List.copyOf(now));
        if (OldWard.inTower(level, player.blockPosition())) FirePit.award(player, "stone_age/the_watch_that_failed");
        net.minecraft.core.BlockPos tower = com.mechanical.worldgen.SpawnMonument.centre(level); // Highwatch: standing on its paving, inside the ring
        if (tower != null && Math.abs(player.getY() - tower.getY()) < 4 && Math.hypot(player.getX() - tower.getX() - 0.5, player.getZ() - tower.getZ() - 0.5) < 6.5)
            FirePit.award(player, "stone_age/highwatch");
    }

    /** Tells a client to show "You are now entering/leaving" over a place's name. */
    public record PlaceTitlePayload(boolean entering, String place) implements CustomPacketPayload {
        public static final Type<PlaceTitlePayload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "place_title"));
        public static final StreamCodec<ByteBuf, PlaceTitlePayload> CODEC = StreamCodec.composite(ByteBufCodecs.BOOL, PlaceTitlePayload::entering,
                ByteBufCodecs.STRING_UTF8, PlaceTitlePayload::place, PlaceTitlePayload::new);

        @Override
        public Type<PlaceTitlePayload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void register(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(PlaceTitlePayload.TYPE, PlaceTitlePayload.CODEC);
    }

    private PlaceTitles() {}
}
