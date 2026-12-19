package com.mechanical.village;

import com.mechanical.Calendar;
import com.mechanical.Coins;
import com.mechanical.skills.Skills;

import net.minecraft.ChatFormatting;
import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.world.entity.Entity;

/**
 * An hour in the guild's yard (docs/town-life-plan.md, 2b): paid to the master (5 Copper, a copper less for each rank above Apprentice and
 * for the Badge worn, never under 1), then every blow at a straw man or pell, arrow in the butts or spell on a target near him gives XP in the
 * guild's skill: {@link #XP_PER_DAY} at most a day and skill, and nothing past level {@link #LEVEL_CAP}: beyond that one learns in the world.
 * An hour is one of the clock's (Calendar: 3000 ticks). Kept on the player (GuildRanks#STANDING).
 */
public final class GuildTraining {
    public static final int XP_PER_DAY = 300, LEVEL_CAP = 30;
    /** One clock hour in game ticks. */
    static final int HOUR = Calendar.DAY / 24;
    /** XP a blow and a spell give; an arrow gives its points. */
    static final int BLOW_XP = 4, SPELL_XP = 6;

    private GuildTraining() {}

    /** What an hour costs this player at a guild of this kind. */
    static int price(ServerPlayer player, int kind) {
        int rank = GuildRanks.rank(player, kind);
        return Math.max(1, 5 - Math.max(0, rank - 1) - (GuildRanks.wearsBadge(player, kind) ? 1 : 0));
    }

    /** The master's Train button: pays and starts the hour; false (and the master says why) when past the cap or short of coin. */
    static boolean start(ServerPlayer player, Entity master, int kind) {
        String at = "message.mechanical.guild.train.";
        if (Skills.level(player, GuildRanks.SKILLS[kind]) >= LEVEL_CAP) {
            player.sendSystemMessage(Component.translatable(at + "capped", LEVEL_CAP).withStyle(ChatFormatting.GRAY));
            return false;
        }
        int price = price(player, kind);
        if (!Coins.pay(player, price)) {
            player.sendSystemMessage(Component.translatable(at + "poor", price).withStyle(ChatFormatting.GRAY));
            return false;
        }
        GuildRanks.put(player, "train.kind", kind + 1);
        GuildRanks.put(player, "train.until", (int) ((player.level().getGameTime() + HOUR) / 20));
        GuildRanks.put(player, "train.x", master.getBlockX());
        GuildRanks.put(player, "train.z", master.getBlockZ());
        player.sendSystemMessage(Component.translatable(at + "begun." + TownGuild.KINDS[kind], price).withStyle(ChatFormatting.YELLOW));
        player.level().playSound(null, master.blockPosition(), SoundEvents.NOTE_BLOCK_BELL.value(), SoundSource.NEUTRAL, 1.0F, 1.0F);
        return true;
    }

    /** Whether this player is in an hour of training of this kind, near {@code pos}. */
    static boolean training(ServerPlayer player, int kind, BlockPos pos) {
        if (GuildRanks.get(player, "train.kind") != kind + 1 || player.level().getGameTime() / 20 > GuildRanks.get(player, "train.until")) return false;
        double dx = pos.getX() - GuildRanks.get(player, "train.x"), dz = pos.getZ() - GuildRanks.get(player, "train.z");
        return dx * dx + dz * dz <= GuildYard.REACH * GuildYard.REACH;
    }

    /** A hit at the yard's targets in an hour of training: its XP, within the day's and the level's caps. Returns the XP given. */
    static int hit(ServerPlayer player, int kind, BlockPos pos, int xp) {
        if (!training(player, kind, pos)) return 0;
        var skill = GuildRanks.SKILLS[kind];
        if (Skills.level(player, skill) >= LEVEL_CAP) {
            player.sendSystemMessage(Component.translatable("message.mechanical.guild.train.capped", LEVEL_CAP), true);
            return 0;
        }
        String key = "train.xp." + TownGuild.KINDS[kind];
        int today = (int) Calendar.day(player.level().getOverworldClockTime());
        int done = GuildRanks.get(player, key + ".day") == today ? GuildRanks.get(player, key) : 0;
        int give = Math.min(xp, XP_PER_DAY - done);
        if (give <= 0) {
            player.sendSystemMessage(Component.translatable("message.mechanical.guild.train.tired", XP_PER_DAY), true);
            return 0;
        }
        GuildRanks.put(player, key + ".day", today);
        GuildRanks.put(player, key, done + give);
        Skills.addXp(player, skill, give);
        Towns.award(player, "guild_training");
        return give;
    }
}
