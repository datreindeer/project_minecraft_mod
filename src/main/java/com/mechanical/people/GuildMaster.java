package com.mechanical.people;

import com.mechanical.Coins;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.ai.attributes.AttributeSupplier;
import net.minecraft.world.entity.ai.attributes.Attributes;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.Level;

/**
 * The Guild Master of the Mage Guild: an old archmage in a violet robe, a long starred cape and a high collar (art:
 * scripts/gen_wizards.py, client.people.GuildMasterModel). He fights like any Wizard but neither trades nor sets the Order's
 * tasks: he takes members in. A player on the Order's last task (WizardGoods "guild"), or whose tribe has done it, pays
 * {@link WizardGoods#GUILD_FEE} gold and joins ({@link #join}). Not placed anywhere yet: he will keep the guild hall in the
 * capital, which is not built (docs/wizard-quest-plan.md); spawn egg only.
 */
public class GuildMaster extends Wizard {
    public GuildMaster(EntityType<? extends GuildMaster> type, Level level) {
        super(type, level);
    }

    public static AttributeSupplier.Builder createAttributes() {
        return Wizard.createAttributes().add(Attributes.MAX_HEALTH, 60.0);
    }

    @Override
    protected void customServerAiStep(ServerLevel level) {
        super.customServerAiStep(level);
        if (tickCount % 9 == 0) { // the cape's hem thins into motes of violet light behind him
            double yaw = yBodyRot * Mth.DEG_TO_RAD, back = 0.45;
            level.sendParticles(ParticleTypes.WITCH, getX() + Math.sin(yaw) * back, getY() + 0.25, getZ() - Math.cos(yaw) * back, 1, 0.22, 0.12, 0.22, 0.0);
        }
    }

    /** May {@code player} join now: not a member, the Order's line at its last task or beyond, and not shut out by the Order. */
    static boolean mayJoin(Player player) {
        OakQuests.Line line = OakQuests.Line.WIZARDS;
        return !Wizards.guildMember(player) && OakQuests.of(line, player).stage() >= WizardGoods.QUESTS.size() - 1 && !OakQuests.closed(line, player);
    }

    @Override
    protected InteractionResult mobInteract(Player player, InteractionHand hand) {
        if (!isAlive() || player.getItemInHand(hand).is(Wizards.GUILD_MASTER_SPAWN_EGG.get())) return InteractionResult.PASS;
        if (level().isClientSide()) return InteractionResult.SUCCESS;
        if (hand != InteractionHand.MAIN_HAND || !(player instanceof ServerPlayer sp)) return InteractionResult.CONSUME;
        getNavigation().stop();
        getLookControl().setLookAt(player);
        Tribe order = Tribe.of(Tribe.WIZARDS);
        String line = getTarget() != null || order.hostileTo(sp) ? "refuse"
                : Wizards.guildMember(sp) ? "member" : mayJoin(sp) ? "fee" : "not_yet";
        if (line.equals("refuse")) playSound(SoundEvents.VILLAGER_NO, 1.0F, getVoicePitch());
        TribeDialog.open(sp, this, Component.translatable("talk.mechanical.guild_master." + line, WizardGoods.GUILD_FEE),
                line.equals("fee") ? TribeDialog.JOIN : 0);
        return InteractionResult.SUCCESS_SERVER;
    }

    @Override
    public void answer(ServerPlayer player, int choice) {
        if (choice != TribeDialog.CHOOSE_JOIN || getTarget() != null || !mayJoin(player)) return;
        if (!join(player)) TribeDialog.open(player, this, Component.translatable("talk.mechanical.guild_master.poor", WizardGoods.GUILD_FEE), 0);
        else TribeDialog.open(player, this, Component.translatable("talk.mechanical.guild_master.welcome"), 0);
    }

    /**
     * Takes the fee ({@link WizardGoods#GUILD_FEE} gold coins' worth, change given) and makes {@code player} a member: the
     * Order's last task is done for their tribe, they gain standing with the Order. False, and nothing taken, if they cannot pay.
     */
    static boolean join(ServerPlayer player) {
        if (!mayJoin(player) || !Coins.pay(player, WizardGoods.GUILD_FEE * Coins.GOLD)) return false;
        OakQuests.Line line = OakQuests.Line.WIZARDS;
        OakQuests.Progress p = OakQuests.of(line, player);
        if (!p.finished(line)) {
            OakQuests.set(line, player, new OakQuests.Progress(p.stage() + 1, 0, false));
            player.sendSystemMessage(Component.translatable("message.mechanical.wizard_quest.done", Component.translatable("quest.mechanical.wizard.guild")));
            com.mechanical.FirePit.award(player, "folklore/wizard_quest");
        }
        player.setData(Wizards.MAGE_GUILD, true);
        Tribe.of(Tribe.WIZARDS).addReputation(player, OakQuests.STANDING_PER_QUEST);
        player.level().playSound(null, player.blockPosition(), SoundEvents.AMETHYST_BLOCK_RESONATE, SoundSource.PLAYERS, 1.0F, 0.8F);
        com.mechanical.FirePit.award(player, "folklore/mage_guild");
        return true;
    }
}
