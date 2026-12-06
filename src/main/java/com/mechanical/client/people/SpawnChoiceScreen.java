package com.mechanical.client.people;

import java.util.List;

import com.mechanical.people.SpawnIntro;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.KeyEvent;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.network.chat.Component;
import net.minecraft.sounds.SoundEvents;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * After the skill points: where does the road begin? A 2 x 2 grid of pictures (here in blue, desert orange, snow white,
 * jungle green), each with its name above and how far away it lies below. A click selects a picture, Confirm sends the
 * choice, which cannot be undone. Pictures are drawn in code. Cannot be escaped; the server closes it.
 */
public class SpawnChoiceScreen extends Screen {
    private static final int DARK = 0xFF070B12, BG = 0xFF0E1624, PALE = 0xFFE8FBFF, TEXT = 0xFFD2EAF6, DIM = 0xFF7FA6BC, GLOW = 0xFF9FE8FF, DEEP = 0xFF2A5C80;
    /** Accent colour, sky top, sky bottom, ground, ground shade for here, desert, snow, jungle. */
    private static final int[][] LOOK = {
            {0xFF4E9CC4, 0xFF16304A, 0xFF4E8FB8, 0xFF3F7F3A, 0xFF2E6A2C},
            {0xFFE08A2E, 0xFF5A7FB0, 0xFFF2C98A, 0xFFE3B66C, 0xFFC99A52},
            {0xFFEAF4FA, 0xFF7FA3C4, 0xFFD8E8F2, 0xFFF4F9FC, 0xFFD3E2EC},
            {0xFF3FA34D, 0xFF2E5B3A, 0xFF7FC98A, 0xFF2F7A32, 0xFF1F5A28}};
    private static final String[] NAME = {"here", "desert", "snow", "jungle"};

    private List<Integer> blocks;
    private int selected = -1, left, top, w, h, cw, ch;
    private final int[] confirm = new int[4];

    public SpawnChoiceScreen(List<Integer> blocks) {
        super(Component.translatable("gui.mechanical.spawn_choice.title"));
        this.blocks = blocks;
    }

    /** The server found more (or gave up): same screen, same pick, new distances. */
    public void update(List<Integer> blocks) {
        this.blocks = blocks;
        if (selected >= 0 && !found(selected)) selected = -1;
    }

    private int cardX(int i) {
        return left + 14 + i % 2 * (cw + 10);
    }

    private int cardY(int i) {
        return top + 44 + i / 2 * (ch + 36);
    }

    @Override
    protected void init() {
        cw = Math.min(130, (width - 16 - 28 - 10) / 2);
        ch = Math.clamp((height - 150) / 2 - 8, 36, 84);
        w = 28 + 2 * cw + 10;
        h = 44 + 2 * (ch + 36) + 34;
        left = (width - w) / 2;
        top = Math.max(4, (height - h) / 2);
        confirm[2] = 100;
        confirm[3] = 20;
        confirm[0] = left + w - 14 - confirm[2];
        confirm[1] = top + h - 12 - confirm[3];
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    @Override
    public boolean shouldCloseOnEsc() {
        return false;
    }

    private boolean found(int i) {
        return i == 0 || blocks.size() > i && blocks.get(i) >= 0;
    }

    private int cardAt(double mx, double my) {
        for (int i = 0; i < 4; i++)
            if (mx >= cardX(i) && mx < cardX(i) + cw && my >= cardY(i) && my < cardY(i) + ch) return i;
        return -1;
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return true;
        int i = cardAt(event.x(), event.y());
        if (i >= 0 && found(i)) {
            selected = i;
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, 1.2F));
        } else if (selected >= 0 && event.x() >= confirm[0] && event.x() < confirm[0] + confirm[2] && event.y() >= confirm[1] && event.y() < confirm[1] + confirm[3]) {
            ClientPacketDistributor.sendToServer(new SpawnIntro.Choose(selected));
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.AMETHYST_BLOCK_RESONATE, 1.2F));
        }
        return true;
    }

    @Override
    public boolean keyPressed(KeyEvent event) {
        return true; // nothing: not Escape, not the inventory
    }

    /** Screenshot harness: {@code pick 2}. */
    public void harness(String cmd) {
        if (cmd.startsWith("pick ")) selected = Integer.parseInt(cmd.substring(5));
    }

    // ------------------------------------------------------------------ drawing

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractBackground(g, mouseX, mouseY, a);
        SpawnIntroScreen.frame(g, left - 1, top - 1, w + 2, h + 2, DARK);
        SpawnIntroScreen.frame(g, left, top, w, h, GLOW);
        SpawnIntroScreen.frame(g, left + 1, top + 1, w - 2, h - 2, BG);
        SpawnIntroScreen.frame(g, left + 3, top + 3, w - 6, h - 6, DEEP);
        SpawnIntroScreen.frame(g, left + 4, top + 4, w - 8, h - 8, BG);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        Component head = Component.translatable("gui.mechanical.spawn_choice.head");
        g.text(font, head, left + w / 2 - font.width(head) / 2, top + 12, PALE, true);
        Component sub = Component.translatable("gui.mechanical.spawn_choice.sub");
        g.text(font, sub, left + w / 2 - font.width(sub) / 2, top + 25, DIM, false);
        int hover = cardAt(mouseX, mouseY);
        for (int i = 0; i < 4; i++) {
            int x = cardX(i), y = cardY(i), accent = LOOK[i][0];
            boolean ok = found(i), sel = i == selected;
            Component name = Component.translatable("gui.mechanical.spawn_choice." + NAME[i]);
            g.text(font, name, x + cw / 2 - font.width(name) / 2, y - 11, sel ? accent : TEXT, sel);
            scene(g, i, x, y, cw, ch, ok);
            // frame: the land's colour when picked, pale when hovered
            int rim = sel ? accent : ok && hover == i ? PALE : DARK;
            for (int k = 0; k < (sel ? 2 : 1); k++) {
                g.fill(x - 1 - k, y - 1 - k, x + cw + 1 + k, y - k, rim);
                g.fill(x - 1 - k, y + ch + k, x + cw + 1 + k, y + ch + 1 + k, rim);
                g.fill(x - 1 - k, y - k, x - k, y + ch + k, rim);
                g.fill(x + cw + k, y - k, x + cw + 1 + k, y + ch + k, rim);
            }
            Component dist = i == 0 ? Component.translatable("gui.mechanical.spawn_choice.here_dist")
                    : ok ? Component.translatable("gui.mechanical.spawn_choice.blocks", blocks.get(i))
                    : Component.translatable(blocks.size() > i && blocks.get(i) == -2 ? "gui.mechanical.spawn_choice.searching" : "gui.mechanical.spawn_choice.none");
            g.text(font, dist, x + cw / 2 - font.width(dist) / 2, y + ch + 5, ok ? DIM : 0xFF506A80, false);
        }
        boolean ready = selected >= 0, hot = ready && mouseX >= confirm[0] && mouseX < confirm[0] + confirm[2] && mouseY >= confirm[1] && mouseY < confirm[1] + confirm[3];
        int bx = confirm[0], by = confirm[1], bw = confirm[2], bh = confirm[3];
        g.fill(bx, by, bx + bw, by + bh, DARK);
        g.fill(bx + 1, by + 1, bx + bw - 1, by + bh - 1, !ready ? 0xFF16202E : hot ? 0xFF2E6C94 : 0xFF204A6C);
        if (ready) g.fill(bx + 1, by + 1, bx + bw - 1, by + 2, hot ? PALE : GLOW);
        Component label = Component.translatable("gui.mechanical.spawn_choice.confirm");
        g.text(font, label, bx + (bw - font.width(label)) / 2, by + (bh - 8) / 2, ready ? PALE : 0xFF506A80, ready);
        Component hint = Component.translatable(ready ? "gui.mechanical.spawn_choice.final" : "gui.mechanical.spawn_choice.pick");
        g.text(font, hint, left + 14, by + 6, ready ? 0xFFFFD27A : DIM, false);
        super.extractRenderState(g, mouseX, mouseY, a);
    }

    /** A little landscape in the land's colours with the monument standing in it (dimmed when no such land was found). */
    private static void scene(GuiGraphicsExtractor g, int kind, int x, int y, int w, int h, boolean ok) {
        int[] c = LOOK[kind];
        int horizon = y + h * 58 / 100;
        for (int row = 0; row < horizon - y; row++) { // sky: two colours blended down the picture
            int t = row * 255 / Math.max(1, horizon - y);
            g.fill(x, y + row, x + w, y + row + 1, mix(c[1], c[2], t));
        }
        g.fill(x, horizon, x + w, y + h, c[3]);
        for (int k = 0; k < w; k += 4) g.fill(x + k, horizon + 2 + (k * 7 % 5) * h / 30, x + k + 3, horizon + 3 + (k * 7 % 5) * h / 30, c[4]);
        int sun = Math.max(5, h / 9);
        g.fill(x + w - sun - 8, y + 6, x + w - 8, y + 6 + sun, kind == 2 ? 0xFFFFFFFF : 0xFFFFE9A8);
        switch (kind) {
            case 1 -> { // dunes and a cactus
                for (int i = 0; i < w / 2; i++) g.fill(x + i, horizon - (int) (Math.sin(i * 0.12) * 3 + 3), x + i + 1, horizon, c[3]);
                g.fill(x + 10, horizon - 12, x + 13, horizon + 2, 0xFF3F7A3A);
                g.fill(x + 7, horizon - 8, x + 10, horizon - 6, 0xFF3F7A3A);
                g.fill(x + 7, horizon - 11, x + 9, horizon - 7, 0xFF3F7A3A);
            }
            case 2 -> { // snowy hills and a pine
                for (int i = 0; i < w / 2; i++) g.fill(x + w - 1 - i, horizon - (int) (Math.sin(i * 0.1) * 4 + 4), x + w - i, horizon, c[3]);
                for (int k = 0; k < 4; k++) g.fill(x + 12 - k * 2 - 1 + 3, horizon - 6 - k * 4, x + 12 + k * 2 + 4, horizon - 2 - k * 4, k % 2 == 0 ? 0xFF2F5A3A : 0xFFE8F1F7);
                g.fill(x + 13, horizon - 2, x + 15, horizon + 2, 0xFF5A3A22);
            }
            case 3 -> { // two broad trees, a fringe of leaves along the top
                for (int t = 0; t < 2; t++) {
                    int tx = x + 8 + t * (w - 28);
                    g.fill(tx + 6, horizon - 14, tx + 9, horizon + 3, 0xFF5A3A22);
                    g.fill(tx, horizon - 22, tx + 15, horizon - 12, 0xFF2F8A3A);
                    g.fill(tx + 2, horizon - 25, tx + 13, horizon - 22, 0xFF3FA34D);
                }
            }
            default -> { // a lone tree
                g.fill(x + 8, horizon - 11, x + 10, horizon + 2, 0xFF5A3A22);
                g.fill(x + 4, horizon - 19, x + 14, horizon - 10, 0xFF2F7A32);
            }
        }
        // the monument: a low platform, two pillars with a light each, a glow on the platform
        int mx = x + w / 2, base = horizon + h / 8, pw = Math.max(18, w / 4);
        g.fill(mx - pw, base - 3, mx + pw, base, mix(c[0], 0xFF333844, 150));
        g.fill(mx - pw + 2, base - 5, mx + pw - 2, base - 3, mix(c[0], 0xFF555B66, 110));
        for (int s = -1; s <= 1; s += 2) {
            int px = mx + s * (pw - 5);
            g.fill(px - 2, base - 20, px + 2, base - 5, mix(c[0], 0xFF444A55, 130));
            g.fill(px - 2, base - 25, px + 2, base - 20, c[0]);
            g.fill(px - 1, base - 24, px + 1, base - 22, 0xFFFFFFFF);
        }
        g.fill(mx - 3, base - 8, mx + 3, base - 5, c[0]);
        g.fill(mx - 1, base - 18, mx + 1, base - 9, (c[0] & 0xFFFFFF) | 0x66000000); // the spirit, a pale light
        g.fill(mx - 1, base - 20, mx + 1, base - 18, 0xFFFFFFFF);
        if (!ok) g.fill(x, y, x + w, y + h, 0xCC0E1624);
    }

    private static int mix(int a, int b, int t) {
        int r = 0xFF000000;
        for (int s = 0; s <= 16; s += 8) r |= (((a >> s & 255) * (255 - t) + (b >> s & 255) * t) / 255) << s;
        return r;
    }
}
