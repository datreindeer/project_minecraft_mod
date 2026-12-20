package com.mechanical.client.people;

import com.mechanical.people.SpawnIntro;
import com.mechanical.people.SpawnSpirit;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.network.chat.Component;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.util.Util;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * The first arrival: the Spawn Spirit welcomes the player to the world by its name (page one), then asks where their
 * strength begins (page two, the shared {@link SkillPointsScreen}): {@link SpawnIntro#POINTS} points over the skills with +
 * and -, then Confirm. Drawn in code in the spirit's light blue. The player cannot leave it: Escape does nothing and the
 * server sends it again if it is gone; the server closes it when the answer is taken (SpawnIntro.Open with 0 points).
 */
public class SpawnIntroScreen extends SkillPointsScreen {
    private static final int GLOW = 0xFF9FE8FF, MID = 0xFF4E9CC4, DEEP = 0xFF2A5C80, PALE = 0xFFE8FBFF, TEXT = 0xFFD2EAF6, DIM = 0xFF7FA6BC;
    static final Palette SPIRIT = new Palette(0xF00E1624, 0xFF132033, 0xFF070B12, GLOW, MID, DEEP, PALE, TEXT, DIM, 0xFFFFD27A,
            0xFF1A3550, 0xFF182A40, 0xFF1C2C40, 0xFF204A6C, 0xFF2E6C94, 0xFF16202E, 0xFF22324A, 0xFF506A80);
    private static final String[] QUEST = {"gui.mechanical.spawn_intro.body_1", "gui.mechanical.spawn_intro.body_2", "gui.mechanical.spawn_intro.body_3"};
    private static final String[] PLAIN = {"gui.mechanical.spawn_intro.plain_1", "gui.mechanical.spawn_intro.plain_2"};

    private final String world;
    private final String[] body;
    private int page;
    private Voices voice;
    private boolean spoke;

    public SpawnIntroScreen(String world, int budget, boolean quest) {
        super(Component.translatable("gui.mechanical.spawn_intro.title"), SPIRIT, "gui.mechanical.spawn_intro", budget);
        this.world = world;
        this.body = quest ? QUEST : PLAIN;
    }

    @Override
    protected boolean pointsPage() {
        return page == 1;
    }

    @Override
    protected void confirm() {
        ClientPacketDistributor.sendToServer(new SpawnIntro.Confirm(java.util.Arrays.stream(points).boxed().toList()));
    }

    // ------------------------------------------------------------------ layout

    @Override
    protected void init() {
        if (!spoke) voice = Voices.play(Component.translatable(body[0]));
        spoke = true;
        if (page == 0) {
            w = Math.min(320, width - 16);
            int text = head().size() * 20;
            for (String key : body) text += font.split(Component.translatable(key), w - 32).size() * 10 + 4;
            h = 58 + text + 8 + 20 + 12;
            button = new int[] {0, 0, 90, 20};
        } else layoutPoints();
        place();
    }

    @Override
    public void removed() {
        if (voice != null) voice.stop();
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    /** The headline, drawn at twice the size, so wrapped at half the width. */
    private java.util.List<FormattedCharSequence> head() {
        return font.split(Component.translatable("gui.mechanical.spawn_intro.welcome", Component.literal(world)), (w - 32) / 2);
    }

    // ------------------------------------------------------------------ input

    @Override
    protected boolean advance() {
        if (page == 0) {
            page = 1;
            if (voice != null) voice.stop();
            click(1.0F);
            rebuildWidgets();
            return true;
        }
        return super.advance();
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        if (event.key() == InputConstants.KEY_RETURN || event.key() == InputConstants.KEY_NUMPADENTER) return advance() || true;
        return true; // nothing else: not Escape, not the inventory
    }

    /** Screenshot harness (DeepShots): {@code next}, {@code pts MINING=3,COOKING=7}, {@code confirm}. */
    @Override
    public void harness(String cmd) {
        if (cmd.equals("next")) {
            if (page == 0) advance();
        } else super.harness(cmd);
    }

    // ------------------------------------------------------------------ drawing

    @Override
    protected void header(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        orb(g, left + 22, top + 24);
        Component name = Component.translatable("entity.mechanical.spawn_spirit");
        g.text(font, name, left + 40, top + 15, 0xFF000000 | SpawnSpirit.GLOW, true);
        g.text(font, Component.translatable(page == 0 ? "gui.mechanical.spawn_intro.speaks" : "gui.mechanical.spawn_intro.road"), left + 40, top + 26, DIM, false);
    }

    @Override
    protected void page(GuiGraphicsExtractor g, int mouseX, int mouseY) {
        var pose = g.pose();
        pose.pushMatrix();
        pose.translate(left + w / 2.0F, top + 54);
        pose.scale(2, 2);
        int row = 0;
        for (FormattedCharSequence line : head()) g.text(font, line, -font.width(line) / 2, 10 * row++, PALE, true);
        pose.popMatrix();
        int y = top + 58 + row * 20;
        for (String key : body) {
            for (FormattedCharSequence line : font.split(Component.translatable(key), w - 32)) {
                g.text(font, line, left + 16, y, TEXT, false);
                y += 10;
            }
            y += 4;
        }
        button(g, button, Component.translatable("gui.mechanical.spawn_intro.continue"), true, in(button, mouseX, mouseY));
    }

    /** The spirit's portrait: a pale orb in rings of blue, with a few motes of light turning round it. */
    private void orb(GuiGraphicsExtractor g, int cx, int cy) {
        for (int dy = -5; dy <= 5; dy++)
            for (int dx = -5; dx <= 5; dx++) {
                double d = Math.hypot(dx, dy);
                int c = d <= 1.6 ? PALE : d <= 3.1 ? GLOW : d <= 4.4 ? MID : d <= 5.3 ? DEEP : 0;
                if (c == 0) continue;
                g.fill(cx + dx * 2 - 1, cy + dy * 2 - 1, cx + dx * 2 + 1, cy + dy * 2 + 1, 0xFF000000 | c);
            }
        g.fill(cx - 5, cy - 6, cx - 3, cy - 4, 0xFFFFFFFF);
        double t = Util.getMillis() / 900.0;
        for (int k = 0; k < 3; k++) {
            double a = t + k * Math.PI * 2 / 3;
            int mx = cx + (int) Math.round(Math.cos(a) * 12), my = cy + (int) Math.round(Math.sin(a) * 12 * 0.7);
            g.fill(mx - 1, my - 1, mx + 1, my + 1, 0xFF000000 | (k == 1 ? PALE : GLOW));
        }
    }
}
