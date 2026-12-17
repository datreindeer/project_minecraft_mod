package com.mechanical.dashboard;

import java.util.ArrayDeque;
import java.util.Deque;

import com.google.gson.JsonArray;
import com.google.gson.JsonObject;
import com.mechanical.Mechanical;
import com.mechanical.skills.Skill;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.entity.player.AdvancementEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;

/** The dashboard's latest events (/api/activity): players coming, going, dying, earning advancements and reaching skill milestones, newest first, since the server started. */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class Activity {
    private static final int KEPT = 60;
    private static final Deque<JsonObject> LAST = new ArrayDeque<>(); // server thread only
    static volatile String json = "[]";

    private Activity() {}

    private static void add(String kind, ServerPlayer p, String text) {
        if (!Dashboard.isRunning() || p instanceof FakePlayer) return;
        JsonObject o = new JsonObject();
        o.addProperty("t", System.currentTimeMillis());
        o.addProperty("kind", kind);
        o.addProperty("uuid", p.getUUID().toString());
        o.addProperty("text", text);
        LAST.addFirst(o);
        if (LAST.size() > KEPT) LAST.removeLast();
        JsonArray all = new JsonArray();
        LAST.forEach(all::add);
        json = all.toString();
    }

    private static String name(ServerPlayer p) {
        return p.getGameProfile().name();
    }

    /** A skill passed a full ten levels (skills.Skills#addXp). */
    public static void milestone(ServerPlayer p, Skill skill, int level) {
        add("skill", p, name(p) + " reached " + Words.of(skill.langKey()) + " level " + level);
    }

    @SubscribeEvent
    static void onJoin(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) add("join", p, name(p) + " joined");
    }

    @SubscribeEvent
    static void onLeave(PlayerEvent.PlayerLoggedOutEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) add("leave", p, name(p) + " left");
    }

    @SubscribeEvent(priority = EventPriority.LOWEST)
    static void onDeath(LivingDeathEvent event) {
        if (event.getEntity() instanceof ServerPlayer p) Dashboard.guard("activity", () -> add("death", p, Words.of(p.getCombatTracker().getDeathMessage())));
    }

    @SubscribeEvent
    static void onAdvancement(AdvancementEvent.AdvancementEarnEvent event) {
        if (event.getEntity() instanceof ServerPlayer p)
            event.getAdvancement().value().display().ifPresent(d -> add("advancement", p, name(p) + " earned " + Words.of(d.title())));
    }
}
