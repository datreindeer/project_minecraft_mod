package com.mechanical;

import java.util.IdentityHashMap;
import java.util.Map;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.decoration.ArmorStand;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingHealEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Damage and heal numbers (client.HpBarsClient draws them). Hits and heals are gathered per creature and sent every
 * {@link #FLUSH} ticks, so a rapid burst becomes one number; only players within {@link #RANGE} blocks get them.
 * Also holds the HP bar tiers: boss (own bar at the top of the screen, styles in client.BossBarArt) and mini-boss
 * (a grander bar over the head) are entity type tags, everything else is a normal mob.
 */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class HpBars {
    public static final TagKey<EntityType<?>> BOSS = TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "hp_boss"));
    public static final TagKey<EntityType<?>> MINIBOSS = TagKey.create(Registries.ENTITY_TYPE, Identifier.fromNamespaceAndPath(Mechanical.MODID, "hp_miniboss"));
    private static final int FLUSH = 4, MAX_PENDING = 128, MAX_PER_FLUSH = 48;
    private static final double RANGE = 48;
    private static final float MIN = 0.05F;

    /** Net damage and heal gathered since the last flush. */
    private static final Map<LivingEntity, float[]> PENDING = new IdentityHashMap<>();

    public record Payload(int entity, float amount, boolean heal) implements CustomPacketPayload {
        public static final Type<Payload> TYPE = new Type<>(Identifier.fromNamespaceAndPath(Mechanical.MODID, "hp_number"));
        public static final StreamCodec<RegistryFriendlyByteBuf, Payload> CODEC = StreamCodec.composite(ByteBufCodecs.VAR_INT, Payload::entity,
                ByteBufCodecs.FLOAT, Payload::amount, ByteBufCodecs.BOOL, Payload::heal, Payload::new);

        @Override
        public Type<Payload> type() {
            return TYPE;
        }
    }

    @SubscribeEvent
    static void registerPayloads(RegisterPayloadHandlersEvent event) {
        event.registrar("1").optional().playToClient(Payload.TYPE, Payload.CODEC);
    }

    private static void add(LivingEntity entity, float amount, int slot) {
        if (amount < MIN || entity.level().isClientSide() || entity instanceof ArmorStand || entity.isInvisible()) return;
        float[] sums = PENDING.get(entity);
        if (sums == null) {
            if (PENDING.size() >= MAX_PENDING) return;
            PENDING.put(entity, sums = new float[2]);
        }
        sums[slot] += amount;
    }

    @SubscribeEvent
    static void onDamage(LivingDamageEvent.Post event) {
        add(event.getEntity(), event.getHealthDamage(), 0);
    }

    @SubscribeEvent
    static void onHeal(LivingHealEvent event) {
        LivingEntity entity = event.getEntity();
        add(entity, Math.min(event.getAmount(), entity.getMaxHealth() - entity.getHealth()), 1); // overheal does not count
    }

    @SubscribeEvent
    static void onTick(ServerTickEvent.Post event) {
        if (PENDING.isEmpty() || event.getServer().getTickCount() % FLUSH != 0) return;
        int sent = 0;
        for (Map.Entry<LivingEntity, float[]> e : PENDING.entrySet()) {
            LivingEntity entity = e.getKey();
            if (sent >= MAX_PER_FLUSH || !(entity.level() instanceof ServerLevel level)) break;
            for (int slot = 0; slot < 2; slot++) {
                float amount = e.getValue()[slot];
                if (amount < MIN) continue;
                sent++;
                Payload payload = new Payload(entity.getId(), amount, slot == 1);
                for (ServerPlayer player : level.players()) {
                    if (player.distanceToSqr(entity) <= RANGE * RANGE) PacketDistributor.sendToPlayer(player, payload);
                }
            }
        }
        PENDING.clear();
    }

    private HpBars() {}
}
