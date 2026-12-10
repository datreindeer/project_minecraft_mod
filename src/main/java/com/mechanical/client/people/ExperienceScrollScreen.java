package com.mechanical.client.people;

import com.mechanical.people.ExperienceScrolls;
import com.mechanical.skills.Skills;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.network.chat.Component;
import net.minecraft.world.item.ItemStack;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * A Scroll of Experience read (people.ExperienceScrolls): the first arrival's points page in a parchment frame, its points
 * each a level in a skill. Escape closes it and keeps the scroll; Confirm sends the answer and closes it, and the server
 * opens it again if it refuses.
 */
public class ExperienceScrollScreen extends SkillPointsScreen {
    static final Palette PARCHMENT = new Palette(0xF01C130B, 0xFF281C11, 0xFF0B0704, 0xFFEAD7A6, 0xFFB8935A, 0xFF7A5A32, 0xFFFFF6DE,
            0xFFE4D4B0, 0xFFA68D68, 0xFFF2C14E, 0xFF46321E, 0xFF372716, 0xFF33251A, 0xFF654727, 0xFF876136, 0xFF2C2015, 0xFF3D2C1D, 0xFF7A6650);

    private final ItemStack scroll;

    public ExperienceScrollScreen(int points) {
        super(Component.translatable("gui.mechanical.experience_scroll.title"), PARCHMENT, "gui.mechanical.experience_scroll", points);
        scroll = new ItemStack(points >= 15 ? ExperienceScrolls.SUPERIOR.get() : points >= 10 ? ExperienceScrolls.GREATER.get() : ExperienceScrolls.SCROLL.get());
    }

    /** No skill past the top level. */
    @Override
    protected int cap(int i) {
        return Skills.MAX_LEVEL - Skills.level(minecraft.player, SKILLS[i]);
    }

    @Override
    protected void confirm() {
        ClientPacketDistributor.sendToServer(new ExperienceScrolls.Confirm(budget, java.util.Arrays.stream(points).boxed().toList()));
        onClose();
    }

    @Override
    protected void header(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(left + 10, top + 12);
        pose.scale(1.5F, 1.5F);
        g.item(scroll, 0, 0);
        pose.popMatrix();
        g.text(font, scroll.getHoverName(), left + 40, top + 15, c.glow(), true);
        g.text(font, Component.translatable("gui.mechanical.experience_scroll.line"), left + 40, top + 26, c.dim(), false);
    }
}
