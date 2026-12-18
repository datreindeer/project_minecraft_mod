package com.mechanical.village;

import static com.mechanical.Mechanical.ITEMS;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Supplier;

import com.mechanical.Mechanical;
import com.mechanical.equipment.Accessory;
import com.mechanical.equipment.CloakItem;
import com.mechanical.equipment.Equipment;
import com.mechanical.skills.Skill;
import com.mojang.serialization.Codec;

import net.minecraft.ChatFormatting;
import net.minecraft.core.component.DataComponents;
import net.minecraft.core.registries.Registries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.TagKey;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.Item;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Rarity;
import net.minecraft.world.item.component.ItemLore;
import net.minecraft.world.item.equipment.ArmorMaterial;
import net.minecraft.world.item.equipment.ArmorType;
import net.minecraft.world.item.equipment.EquipmentAssets;
import net.neoforged.neoforge.attachment.AttachmentType;
import net.neoforged.neoforge.registries.DeferredItem;

/**
 * A player's rank in the town guilds (docs/town-life-plan.md, 2a): one rank per kind of guild (0 magic, 1 archery, 2 melee, as
 * {@link TownGuild#KINDS}), the same in every town with that kind of guild. Taken on as Apprentice after the trial ({@link GuildYard}),
 * then Journeyman, Adept and Master by the guild's tasks (GuildQuests). Journeyman brings the guild's Badge (Charm slot), Master its
 * Cloak (Cloak slot, +2 to the guild's skill while worn). Kept on the player, through death.
 */
public final class GuildRanks {
    public static final int NONE = 0, APPRENTICE = 1, JOURNEYMAN = 2, ADEPT = 3, MASTER = 4;
    public static final String[] RANKS = {"none", "apprentice", "journeyman", "adept", "master"};
    /** The skill level a guild asks before it lets anyone take its trial. */
    public static final int TRIAL_LEVEL = 10;
    /** Each kind's skill. */
    public static final Skill[] SKILLS = {Skill.MAGIC, Skill.ARCHERY, Skill.MELEE};
    /** What the guild's Cloak adds to its skill while worn. */
    public static final int CLOAK_LEVELS = 2;

    /** "rank.&lt;kind&gt;" to the rank, and the guild's other doings per player (training, tasks): small numbers by key. */
    public static final Supplier<AttachmentType<Map<String, Integer>>> STANDING = Mechanical.ATTACHMENTS.register("town_guild", () -> AttachmentType
            .<Map<String, Integer>>builder(() -> Map.of())
            .serialize(Codec.unboundedMap(Codec.STRING, Codec.INT).fieldOf("standing"))
            .copyOnDeath()
            .build());

    public static final List<DeferredItem<Item>> BADGES = List.of(badge("magic"), badge("archery"), badge("melee"));
    public static final List<DeferredItem<CloakItem>> CLOAKS = List.of(cloak("magic"), cloak("archery"), cloak("melee"));

    private static DeferredItem<Item> badge(String kind) {
        return ITEMS.registerSimpleItem("guild_badge_" + kind, p -> p.stacksTo(1).rarity(Rarity.UNCOMMON));
    }

    /** Fine wool, no harder than a tabard: worn for what it says, not for the blows it stops. */
    private static ArmorMaterial material(String kind) {
        return new ArmorMaterial(12, Map.of(ArmorType.HELMET, 1, ArmorType.CHESTPLATE, 1, ArmorType.LEGGINGS, 1, ArmorType.BOOTS, 1, ArmorType.BODY, 1), 18,
                SoundEvents.ARMOR_EQUIP_LEATHER, 0.0F, 0.0F, TagKey.create(Registries.ITEM, Identifier.fromNamespaceAndPath(Mechanical.MODID, "repairs_guild_cloak")),
                ResourceKey.create(EquipmentAssets.ROOT_ID, Identifier.fromNamespaceAndPath(Mechanical.MODID, "guild_cloak_" + kind)));
    }

    private static DeferredItem<CloakItem> cloak(String kind) {
        ArmorMaterial m = material(kind);
        return ITEMS.registerItem("guild_cloak_" + kind, p -> new CloakItem(p, m, true), p -> CloakItem.properties(p.stacksTo(1).rarity(Rarity.RARE), m));
    }

    static void init() {}

    private GuildRanks() {}

    private static Map<String, Integer> standing(Player player) {
        return player.getData(STANDING.get());
    }

    static int get(Player player, String key) {
        return standing(player).getOrDefault(key, 0);
    }

    static void put(Player player, String key, int value) {
        Map<String, Integer> map = new HashMap<>(standing(player));
        if (value == 0) map.remove(key);
        else map.put(key, value);
        player.setData(STANDING.get(), map);
    }

    public static int rank(Player player, int kind) {
        return get(player, "rank." + TownGuild.KINDS[kind]);
    }

    /** "Journeyman of the Guild of the Bow". */
    static Component title(int kind, int rank) {
        return Component.translatable("guild.mechanical.title", Component.translatable("guild.mechanical.rank." + RANKS[rank]),
                Component.translatable("guild.mechanical.kind." + TownGuild.KINDS[kind]));
    }

    /**
     * Raises the player to {@code rank} in the guilds of that kind (never lowers it): the word goes out, Journeyman brings the Badge, Master
     * the Cloak, each rank its advancement. Returns false if the player stood there already.
     */
    public static boolean promote(ServerPlayer player, int kind, int rank) {
        int was = rank(player, kind);
        if (rank <= was) return false;
        put(player, "rank." + TownGuild.KINDS[kind], rank);
        for (int r = was + 1; r <= rank; r++) {
            Towns.award(player, "guild_" + RANKS[r]);
            if (r == JOURNEYMAN) give(player, stamp(new ItemStack(BADGES.get(kind).get()), kind, rank));
            if (r == MASTER) give(player, new ItemStack(CLOAKS.get(kind).get()));
        }
        restamp(player, kind, rank);
        player.level().playSound(null, player.blockPosition(), rank == MASTER ? SoundEvents.UI_TOAST_CHALLENGE_COMPLETE : SoundEvents.PLAYER_LEVELUP, SoundSource.PLAYERS, 0.8F, 1.0F);
        player.sendSystemMessage(Component.translatable("message.mechanical.guild.rank", title(kind, rank)).withStyle(ChatFormatting.GOLD));
        return true;
    }

    private static void give(ServerPlayer player, ItemStack stack) {
        player.getInventory().placeItemBackInInventory(stack, net.minecraft.util.Prediction.SERVER_ONLY);
    }

    /** The badge says whose it is and what they are. */
    private static ItemStack stamp(ItemStack badge, int kind, int rank) {
        badge.set(DataComponents.LORE, new ItemLore(List.of(title(kind, rank).copy().withStyle(ChatFormatting.GRAY))));
        return badge;
    }

    /** A new rank: the badges of that guild the player carries or wears say so. */
    private static void restamp(ServerPlayer player, int kind, int rank) {
        Item badge = BADGES.get(kind).get();
        for (ItemStack s : player.getInventory()) if (s.is(badge)) stamp(s, kind, rank);
        ItemStack worn = Equipment.get(player, Accessory.CHARM);
        if (worn.is(badge)) stamp(worn, kind, rank);
    }

    /** The guild kind whose Badge or Cloak this is, or -1. */
    public static int kindOf(ItemStack stack) {
        for (int k = 0; k < 3; k++) if (stack.is(BADGES.get(k).get()) || stack.is(CLOAKS.get(k).get())) return k;
        return -1;
    }

    /** What a worn guild Cloak adds to {@code skill} (Skills#bonus): {@link #CLOAK_LEVELS} for the cloak of that skill's guild. */
    public static int cloakBonus(Player player, Skill skill) {
        ItemStack cloak = Equipment.get(player, Accessory.CLOAK);
        for (int k = 0; k < 3; k++) if (SKILLS[k] == skill && cloak.is(CLOAKS.get(k).get())) return CLOAK_LEVELS;
        return 0;
    }

    /** Wears this guild's Badge (Charm slot). */
    public static boolean wearsBadge(Player player, int kind) {
        return Equipment.get(player, Accessory.CHARM).is(BADGES.get(kind).get());
    }
}
