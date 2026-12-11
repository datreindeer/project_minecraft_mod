package com.mechanical.client;

import com.mechanical.Mechanical;
import com.mechanical.magic.Mana;

import net.minecraft.client.AttackIndicatorStatus;
import net.minecraft.client.DeltaTracker;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.renderer.RenderPipelines;
import net.minecraft.resources.Identifier;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.HumanoidArm;
import net.minecraft.world.entity.player.Player;

/**
 * The mana orb right of the hotbar (magic.Mana): dark glass, violet-blue mana filling it from the bottom with a gently
 * moving surface and a few rising sparks, and a silver rim (textures: scripts/gen_mana_textures.py). Hidden until the
 * player has woken to magic and in spectator; fades in with a pulse the first time. The number shows with F3 open or a
 * staff in hand.
 */
final class ManaOrb {
    static final Identifier ID = Identifier.fromNamespaceAndPath(Mechanical.MODID, "mana_orb");
    private static final Identifier BACK = tex("orb_back"), LIQUID = tex("orb_liquid"), RIM = tex("orb_rim");
    private static final int SIZE = 32;
    private static final float INNER = 12.6F, CENTRE = 15.5F; // as in gen_mana_textures.py
    private static final int FADE = 30;

    /** The awake state last seen, and the game time the orb woke (-1: no fade running). */
    private static boolean wasAwake;
    private static long wokeAt = -1;
    /** The shown level eases towards the real one, so a spend drains instead of jumping. */
    private static float shown = -1;

    private ManaOrb() {}

    private static Identifier tex(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "textures/gui/mana/" + name + ".png");
    }

    static void render(GuiGraphicsExtractor g, DeltaTracker delta) {
        Minecraft mc = Minecraft.getInstance();
        Player p = mc.player;
        if (p == null || mc.gui.hud.isHidden() || p.isSpectator()) return;
        boolean awake = Mana.awakened(p);
        if (awake && !wasAwake && p.tickCount > 40) wokeAt = p.level().getGameTime(); // not on joining: the data arrives a moment late
        wasAwake = awake;
        if (!awake) {
            shown = -1;
            return;
        }
        float t = p.level().getGameTime() + delta.getGameTimeDeltaPartialTick(false);
        float since = wokeAt < 0 ? Float.MAX_VALUE : t - wokeAt;
        if (since > FADE + 40) wokeAt = -1;
        float alpha = Mth.clamp(since / FADE, 0, 1);

        float max = Mana.max(p), now = Mana.get(p);
        float target = max <= 0 ? 0 : Mth.clamp(now / max, 0, 1);
        shown = shown < 0 ? target : shown + (target - shown) * 0.25F;

        int x = g.guiWidth() / 2 + 91 + 4, y = g.guiHeight() - SIZE;
        HumanoidArm offhand = p.getMainArm().getOpposite();
        if (offhand == HumanoidArm.RIGHT && !p.getOffhandItem().isEmpty()) x += 29;
        if (mc.options.attackIndicator().get() == AttackIndicatorStatus.HOTBAR) x += 20;

        g.pose().pushMatrix();
        if (since < FADE + 40) { // the pulse: a swell that settles
            float s = 1 + 0.22F * (float) Math.exp(-since / 14F) * Mth.sin(since * 0.35F);
            g.pose().translate(x + 16, y + 16);
            g.pose().scale(s, s);
            g.pose().translate(-(x + 16), -(y + 16));
        }
        int tint = Math.round(alpha * 255) << 24 | 0xFFFFFF;
        g.blit(RenderPipelines.GUI_TEXTURED, BACK, x, y, 0, 0, SIZE, SIZE, SIZE, SIZE, tint);
        liquid(g, x, y, shown, t, alpha);
        g.blit(RenderPipelines.GUI_TEXTURED, RIM, x, y, 0, 0, SIZE, SIZE, SIZE, SIZE, tint);
        if (since < FADE + 40) { // a violet flash over the glass as it wakes
            int a = Math.round(Mth.clamp(1 - since / (FADE + 40F), 0, 1) * 150);
            g.blit(RenderPipelines.GUI_TEXTURED, LIQUID, x, y, 0, 0, SIZE, SIZE, SIZE, SIZE, a << 24 | 0xE8DDFF);
        }
        g.pose().popMatrix();

        boolean staff = p.getMainHandItem().is(Mana.STAFFS) || p.getOffhandItem().is(Mana.STAFFS);
        if (alpha >= 1 && (staff || mc.debugEntries.isOverlayVisible())) {
            String text = Mth.floor(now) + "/" + Mth.floor(max);
            g.pose().pushMatrix();
            g.pose().translate(x + 16, y + 13);
            g.pose().scale(0.75F, 0.75F);
            g.centeredText(mc.font, text, 0, 0, 0xFFE6DEFF);
            g.pose().popMatrix();
        }
    }

    /** Column by column up to a surface that rolls slowly; a bright line on top and a few sparks rising through it. */
    private static void liquid(GuiGraphicsExtractor g, int x, int y, float fill, float t, float alpha) {
        if (fill <= 0.001F) return;
        float level = CENTRE + INNER - fill * 2 * INNER; // texture row of the surface
        boolean full = fill > 0.995F;
        int tint = Math.round(alpha * 255) << 24 | 0xFFFFFF;
        for (int c = 0; c < SIZE; c++) {
            float wave = full ? 0 : 0.8F * Mth.sin(t * 0.09F + c * 0.45F) + 0.5F * Mth.sin(t * 0.05F - c * 0.8F);
            int top = Math.max(0, Math.round(level + wave));
            if (top >= SIZE) continue;
            g.blit(RenderPipelines.GUI_TEXTURED, LIQUID, x + c, y + top, c, top, 1, SIZE - top, SIZE, SIZE, tint);
            if (!full && inside(c, top)) g.fill(x + c, y + top, x + c + 1, y + top + 1, Math.round(alpha * 200) << 24 | 0xCFC2FF);
        }
        for (int i = 0; i < 4; i++) { // sparks drifting up, each on its own column and speed
            float speed = 0.12F + 0.05F * i;
            int sx = 9 + (i * 37 + (int) (t / 90) * 13) % 14;
            float sy = CENTRE + INNER - ((t * speed + i * 11) % (2 * INNER));
            if (sy > level + 1 && inside(sx, (int) sy)) {
                int a = Math.round(alpha * (120 + 100 * Mth.sin(t * 0.3F + i)));
                g.fill(x + sx, y + (int) sy, x + sx + 1, y + (int) sy + 1, Mth.clamp(a, 0, 255) << 24 | 0xF0EAFF);
            }
        }
    }

    private static boolean inside(int c, int row) {
        float dx = c - CENTRE, dy = row - CENTRE;
        return dx * dx + dy * dy < (INNER - 0.6F) * (INNER - 0.6F);
    }
}
