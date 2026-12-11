package com.mechanical.magic;

import static com.mechanical.Mechanical.MODID;

import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;
import java.util.function.Supplier;
import java.util.function.ToDoubleFunction;

import com.mechanical.Mechanical;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;
import com.mojang.serialization.Codec;

import net.minecraft.core.registries.Registries;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.event.tick.PlayerTickEvent;

/**
 * Mana (docs/staff-crafting-plan.md, "Mana och HUD"). A player wakes to magic the first time an item tagged
 * {@code mechanical:magical} (Arcane Dust, Moonwood) is in their inventory: {@link #AWAKENED}, the advancement
 * folklore/spark_within, a chime, and the HUD orb (client.ManaOrb) fades in. Max Mana is {@link #BASE_MAX} plus the MAGIC
 * milestones ({@link #milestoneMax}) plus {@link #MAX_SOURCES}; it regenerates {@link #BASE_REGEN}/s (+0.5 % per MAGIC
 * level) plus {@link #REGEN_SOURCES}. Both attachments are kept through death; mana is not refilled by dying.
 */
@EventBusSubscriber(modid = MODID)
public final class Mana {
    public static final float BASE_MAX = 30, BASE_REGEN = 0.5F;
    /** Regen and the awakening check run every this many ticks, so the synced value changes (and is sent) at most twice a second. */
    static final int STEP = 10;
    public static final TagKey<Item> MAGICAL = tag("magical");
    /** Held staffs show the orb's number (client.ManaOrb); the staff branch adds its staffs to this tag. */
    public static final TagKey<Item> STAFFS = tag("staffs");

    /** Extra Max Mana from other systems (a held staff, gear), summed each time {@link #max} is asked. */
    public static final List<ToDoubleFunction<Player>> MAX_SOURCES = new CopyOnWriteArrayList<>();
    /** Extra regen in mana per second from other systems, summed each regen step. */
    public static final List<ToDoubleFunction<Player>> REGEN_SOURCES = new CopyOnWriteArrayList<>();

    public static final Supplier<AttachmentType<Float>> MANA = Mechanical.ATTACHMENTS.register("mana", () -> AttachmentType
            .builder(() -> 0F)
            .serialize(Codec.FLOAT.fieldOf("value"))
            .sync((holder, to) -> holder == to, ByteBufCodecs.FLOAT)
            .copyOnDeath()
            .build());
    public static final Supplier<AttachmentType<Boolean>> AWAKENED = Mechanical.ATTACHMENTS.register("magic_awakened", () -> AttachmentType
            .builder(() -> false)
            .serialize(Codec.BOOL.fieldOf("value"))
            .sync((holder, to) -> holder == to, ByteBufCodecs.BOOL)
            .copyOnDeath()
            .build());

    public static void init() {}

    private static TagKey<Item> tag(String name) {
        return TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(MODID, name));
    }

    /** Max Mana from the MAGIC level alone: +5 at 10, 20, 30, 40, 60, 70, 80, 90; +10 at 50 (60 in all); +20 at 100 (100 in all). */
    public static int milestoneMax(int level) {
        int max = (int) BASE_MAX;
        for (int l = 10; l <= Math.min(level, 100); l += 10) max += l == 50 ? 10 : l == 100 ? 20 : 5;
        return max;
    }

    public static boolean awakened(Player player) {
        return player.getData(AWAKENED);
    }

    public static float get(Player player) {
        return player.getData(MANA);
    }

    public static float max(Player player) {
        double extra = 0;
        for (var source : MAX_SOURCES) extra += source.applyAsDouble(player);
        return (float) (milestoneMax(Skills.effectiveLevel(player, Skill.MAGIC)) + extra);
    }

    /** Mana per second. */
    public static float regen(Player player) {
        double extra = 0;
        for (var source : REGEN_SOURCES) extra += source.applyAsDouble(player);
        return (float) (BASE_REGEN * (1 + 0.005 * Skills.effectiveLevel(player, Skill.MAGIC)) + extra);
    }

    public static void set(Player player, float value) {
        float v = Math.clamp(value, 0, max(player));
        if (v != get(player)) player.setData(MANA, v);
    }

    /** Adds (or with a negative amount takes) mana, kept within 0..max. */
    public static void add(Player player, float amount) {
        set(player, get(player) + amount);
    }

    /** Spends {@code amount} if the player has that much; false (and nothing spent) otherwise. */
    public static boolean trySpend(ServerPlayer player, float amount) {
        float now = get(player);
        if (amount < 0 || now < amount) return false;
        player.setData(MANA, now - amount);
        return true;
    }

    /** True if anything in the inventory (hands and armour too) is magical. */
    public static boolean holdsMagic(Player player) {
        return player.getInventory().hasAnyMatching(s -> s.is(MAGICAL));
    }

    /** Wakes the player to magic: full mana, the advancement and a chime. False if already awake. */
    public static boolean awaken(ServerPlayer player) {
        if (awakened(player)) return false;
        player.setData(AWAKENED, true);
        player.setData(MANA, max(player));
        if (!(player instanceof net.neoforged.neoforge.common.util.FakePlayer)) Skills.award(player, "folklore/spark_within");
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 1.4F);
        return true;
    }

    /** One regen step of {@link #STEP} ticks; also lowers mana to a fallen max (a staff put away). */
    static void step(ServerPlayer player) {
        if (!awakened(player)) {
            if (holdsMagic(player)) awaken(player);
            return;
        }
        if (!player.isAlive()) return;
        float now = get(player), max = max(player);
        if (now != max) set(player, Math.min(max, now + regen(player) * STEP / 20F));
    }

    @SubscribeEvent
    static void onTick(PlayerTickEvent.Post event) {
        if (event.getEntity() instanceof ServerPlayer player && player.tickCount % STEP == 0) step(player);
    }

    private Mana() {}
}
