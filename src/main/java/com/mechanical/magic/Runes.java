package com.mechanical.magic;

import static com.mechanical.Mechanical.MODID;

import java.util.Collections;
import java.util.EnumSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;

import org.jspecify.annotations.Nullable;

import com.mechanical.Casting;
import com.mechanical.equipment.RunePouch;
import com.mechanical.skills.Skill;
import com.mechanical.skills.Skills;
import com.mojang.serialization.Codec;
import com.mojang.serialization.codecs.RecordCodecBuilder;

import net.minecraft.core.component.DataComponentType;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.chat.Component;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.resources.Identifier;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.level.Level;
import net.neoforged.neoforge.registries.DeferredHolder;

/**
 * Runes on staffs (docs/staff-crafting-plan.md, "Fas 4"): which special spell each rune holds and which elements it fits, the
 * inscription a staff carries ({@link #STAFF_RUNES}, its own component, so a staff without one is just a staff) and shift +
 * right-click ({@link #use}). A rune inscribed at the Novice bench is ammunition: each cast uses up a rune of the same kind,
 * from the worn Rune Pouch first, then the inventory. One inscribed at the Order's Arcane bench is permanent. The special
 * spell's cooldown is the rune item's own, so it runs beside the staff's and shows on the runes you carry.
 */
public final class Runes {
    public static final int INSCRIBE_LEVEL = 10, INSCRIBE_XP = 30;
    /** MAGIC XP of a special spell that reached something (or did its effect on the caster). */
    public static final int CAST_XP = 15;
    /** A rune whose elements hold the staff's: stronger and cheaper; any other one costs more. */
    public static final float MATCH_POWER = 1.25F, MATCH_MANA = 0.75F, OTHER_MANA = 1.25F;

    /** What a rune does: its special spell, and the staff elements it fits. */
    public record Rune(Spell spell, Set<Element> fits) {}

    /** A rune on a staff: the rune item, and whether it is permanent (Arcane bench) or uses runes (Novice bench). */
    public record Inscription(Item rune, boolean permanent) {
        static final Codec<Inscription> CODEC = RecordCodecBuilder.create(i -> i.group(
                BuiltInRegistries.ITEM.byNameCodec().fieldOf("rune").forGetter(Inscription::rune),
                Codec.BOOL.optionalFieldOf("permanent", false).forGetter(Inscription::permanent)).apply(i, Inscription::new));
        static final StreamCodec<RegistryFriendlyByteBuf, Inscription> STREAM = StreamCodec.composite(
                ByteBufCodecs.registry(Registries.ITEM), Inscription::rune, ByteBufCodecs.BOOL, Inscription::permanent, Inscription::new);
    }

    /** The runes on a staff. A list of one today: the Runed Core (MAGIC 75) will give a second. */
    public static final DeferredHolder<DataComponentType<?>, DataComponentType<List<Inscription>>> STAFF_RUNES = Casting.COMPONENTS.registerComponentType(
            "staff_runes", b -> b.persistent(Inscription.CODEC.listOf()).networkSynchronized(Inscription.STREAM.apply(ByteBufCodecs.list())));

    /** By rune item id path. */
    private static final Map<String, Rune> RUNES = new LinkedHashMap<>();

    static {
        RUNES.put("rune_of_flame", new Rune(RuneSpells.FLAME_BURST, EnumSet.of(Element.FIRE, Element.BLOOD, Element.EMBER)));
        RUNES.put("rune_of_frost", new Rune(RuneSpells.FROST_NOVA, EnumSet.of(Element.ICE, Element.WATER)));
        RUNES.put("rune_of_light", new Rune(RuneSpells.DAWNFLARE, EnumSet.of(Element.LIGHT, Element.DAWN, Element.NATURE)));
        RUNES.put("rune_of_ward", new Rune(RuneSpells.WARDING, EnumSet.of(Element.EARTH, Element.ARCANE)));
        RUNES.put("rune_of_storm", new Rune(RuneSpells.THUNDERCLAP, EnumSet.of(Element.LIGHTNING, Element.WIND)));
        RUNES.put("rune_of_gale", new Rune(RuneSpells.UPDRAFT, EnumSet.of(Element.WIND, Element.WATER)));
        RUNES.put("rune_of_stone", new Rune(RuneSpells.QUAKE, EnumSet.of(Element.EARTH)));
        RUNES.put("rune_of_growth", new Rune(RuneSpells.BRAMBLE_FIELD, EnumSet.of(Element.NATURE)));
        RUNES.put("rune_of_shade", new Rune(RuneSpells.VEIL, EnumSet.of(Element.SHADOW)));
        RUNES.put("rune_of_grave", new Rune(RuneSpells.WITHERING_GROUND, EnumSet.of(Element.DEATH, Element.SOUL)));
        RUNES.put("rune_of_blood", new Rune(RuneSpells.BLOOD_RITE, EnumSet.of(Element.BLOOD)));
        RUNES.put("rune_of_mind", new Rune(RuneSpells.MIND_SNARE, EnumSet.of(Element.MIND)));
    }

    static void init() {}

    public static Map<String, Rune> all() {
        return Collections.unmodifiableMap(RUNES);
    }

    /** What this item does as a rune, or null: it is none. */
    public static @Nullable Rune of(Item item) {
        Identifier id = BuiltInRegistries.ITEM.getKey(item);
        return id.getNamespace().equals(MODID) ? RUNES.get(id.getPath()) : null;
    }

    public static boolean isRune(ItemStack stack) {
        return !stack.isEmpty() && of(stack.getItem()) != null;
    }

    /** The rune inscribed on this staff, or null. */
    public static @Nullable Inscription on(ItemStack staff) {
        List<Inscription> runes = staff.get(STAFF_RUNES.get());
        return runes == null || runes.isEmpty() ? null : runes.getFirst();
    }

    /** A copy of {@code staff} with the rune on it; everything else it carries (wear, name, enchantments) stays. */
    public static ItemStack inscribe(ItemStack staff, Item rune, boolean permanent) {
        ItemStack out = staff.copy();
        out.set(STAFF_RUNES.get(), List.of(new Inscription(rune, permanent)));
        return out;
    }

    public static boolean canInscribe(Player player) {
        return Skills.level(player, Skill.MAGIC) >= INSCRIBE_LEVEL;
    }

    /** Does the rune fit this staff's element? */
    public static boolean fits(ItemStack staff, Rune rune) {
        StaffStats.Parts parts = staff.get(Staffs.STAFF_PARTS.get());
        return parts != null && rune.fits().contains(StaffStats.element(parts));
    }

    /** What a cast costs with this staff: mana, or health for a Blood spell (Spells.costsHealth). */
    public static float mana(ItemStack staff, Rune rune) {
        return rune.spell().mana() * (fits(staff, rune) ? MATCH_MANA : OTHER_MANA);
    }

    /** The staff's multiplier for the rune's spell (Spells.multiplier: the bench's craftsmanship is already in the stats), more when it fits. */
    public static float power(ItemStack staff, Rune rune, StaffStats.Stats stats) {
        return Spells.multiplier(stats, rune.spell().element()) * (fits(staff, rune) ? MATCH_POWER : 1);
    }

    /** The inscribed rune's look, the value of the item model property mechanical:staff_part "rune": its id path, or "none". */
    public static String look(ItemStack staff) {
        Inscription on = on(staff);
        return on == null ? "none" : BuiltInRegistries.ITEM.getKey(on.rune()).getPath();
    }

    // ---- ammunition ----

    private static int inInventory(Player player, Item rune) {
        for (int i = 0; i < player.getInventory().getContainerSize(); i++)
            if (player.getInventory().getItem(i).is(rune)) return i;
        return -1;
    }

    private static boolean hasAmmo(Player player, Item rune) {
        return RunePouch.holds(player, rune) || inInventory(player, rune) >= 0;
    }

    /** Takes one rune of this kind: from the worn Rune Pouch, else from the inventory. */
    private static void useAmmo(Player player, Item rune) {
        if (!RunePouch.take(player, rune)) player.getInventory().removeItem(inInventory(player, rune), 1);
    }

    // ---- shift + right-click ----

    /** Casts the staff's special spell. Without a rune on it nothing happens. */
    static InteractionResult use(Level level, Player player, InteractionHand hand, ItemStack staff) {
        Inscription on = on(staff);
        Rune rune = on == null ? null : of(on.rune());
        if (rune == null) return InteractionResult.PASS;
        ItemStack stone = new ItemStack(on.rune()); // the cooldown is kept on the rune
        if (player.getCooldowns().isOnCooldown(stone)) return InteractionResult.PASS;
        boolean ammo = !on.permanent() && !player.hasInfiniteMaterials();
        if (ammo && !hasAmmo(player, on.rune())) {
            if (player instanceof ServerPlayer sp) {
                sp.sendOverlayMessage(Component.translatable("message.mechanical.rune.none_left", stone.getHoverName()));
                Spells.fizzle(sp, stone);
            }
            return InteractionResult.FAIL;
        }
        float mana = mana(staff, rune);
        boolean blood = Spells.costsHealth(rune.spell());
        if (blood ? player.getHealth() < mana + Spells.BLOOD_HEALTH_LEFT : Mana.get(player) < mana) {
            if (player instanceof ServerPlayer sp) Spells.fizzle(sp, stone);
            return InteractionResult.FAIL;
        }
        if (!(level instanceof ServerLevel server) || !(player instanceof ServerPlayer sp)) return InteractionResult.SUCCESS;
        if (blood) sp.setHealth(sp.getHealth() - mana); // paid like the base Blood spells: no hurt, nothing to block it
        else if (!Mana.trySpend(sp, mana)) return InteractionResult.FAIL;
        if (ammo) useAmmo(sp, on.rune());
        StaffStats.Stats stats = Spells.stats(sp, staff);
        if (rune.spell().effect().run(new Spell.Cast(server, sp, staff, rune.spell(), power(staff, rune, stats), 0))) reward(sp);
        sp.getCooldowns().addCooldown(stone, Spells.cooldownTicks(rune.spell(), stats));
        staff.hurtAndBreak(1, sp, hand);
        Spells.award(sp, "bronze_age/special_spell");
        return InteractionResult.SUCCESS;
    }

    /** The special spell reached something. */
    static void reward(ServerPlayer player) {
        Skills.addXp(player, Skill.MAGIC, CAST_XP);
    }

    private Runes() {}
}
