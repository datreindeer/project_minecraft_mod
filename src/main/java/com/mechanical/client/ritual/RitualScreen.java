package com.mechanical.client.ritual;

import java.util.ArrayList;
import java.util.List;

import com.mechanical.Mechanical;
import com.mechanical.ritual.Ritual;
import com.mojang.blaze3d.platform.InputConstants;

import net.minecraft.client.gui.GuiGraphicsExtractor;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.input.MouseButtonEvent;
import net.minecraft.client.resources.sounds.SimpleSoundInstance;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.network.chat.Component;
import net.minecraft.resources.Identifier;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.util.FormattedCharSequence;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.Items;
import net.neoforged.neoforge.client.network.ClientPacketDistributor;

/**
 * A Ritual Circle's altar, right-clicked (ritual.Ritual.Open): the circle's name for its biome group, its level as five
 * pips, the waves, the finale boss, who stands in the inner ring, what each survivor gets, and Start / Leave. A dark
 * panel in a bronze frame with an ember line, drawn in code like the mod's other pages (people.SkillPointsScreen).
 * Start is only lit when the server said this player may start (the server checks again when it comes).
 */
public class RitualScreen extends Screen {
    private static final int BG = 0xF0120808, BG_IN = 0xFF1C0E0C, DARK = 0xFF070303, BRONZE = 0xFFB07A3A, BRONZE_DEEP = 0xFF5A3A1C,
            EMBER = 0xFFFF6A2A, EMBER_PALE = 0xFFFFD27A, TEXT = 0xFFE8D8C0, DIM = 0xFF9A8670, RED = 0xFFE0503A, PIP_OFF = 0xFF3A2420;
    private static final String K = "gui.mechanical.ritual.";
    private static final String[] ROMAN = {"I", "II", "III", "IV", "V"};
    /** What each level gives (docs/ritual-circles-plan.md "Materials per level"), as icons; missing items are left out. */
    private static final String[][] REWARDS = {
            {"scroll_of_experience", "rough_amber", "rough_citrine", "tin_ingot", "lead_ingot"},
            {"scroll_of_experience", "rough_citrine", "rough_topaz", "bronze_ingot", "silver_ingot"},
            {"scroll_of_greater_experience", "rough_topaz", "rough_garnet", "electrum_ingot", "wrought_iron_ingot"},
            {"scroll_of_greater_experience", "flawless_garnet", "flawless_sapphire", "wrought_iron_ingot", "steel_ingot"},
            {"scroll_of_superior_experience", "flawless_garnet", "flawless_ruby", "emberheart", "steel_ingot"}};

    private final Ritual.Open data;
    private final List<ItemStack> rewards = new ArrayList<>();
    private int left, top, w = 270, h = 214;
    private int[] start = new int[4], leave = new int[4];

    public RitualScreen(Ritual.Open data) {
        super(Component.translatable(K + "circle." + group(data).key()));
        this.data = data;
        for (String id : REWARDS[Math.clamp(data.level(), 1, Ritual.LEVELS) - 1]) {
            var item = BuiltInRegistries.ITEM.getValue(Identifier.fromNamespaceAndPath(Mechanical.MODID, id));
            if (item != Items.AIR) rewards.add(new ItemStack(item));
        }
    }

    private static Ritual.Group group(Ritual.Open data) {
        return Ritual.Group.values()[Math.clamp(data.group(), 0, Ritual.Group.values().length - 1)];
    }

    private boolean canStart() {
        return data.status() == Ritual.OK && data.inside();
    }

    @Override
    protected void init() {
        left = (width - w) / 2;
        top = Math.max(4, (height - h) / 2);
        start = new int[] {left + w - 14 - 80, top + h - 14 - 20, 80, 20};
        leave = new int[] {left + 14, top + h - 14 - 20, 80, 20};
    }

    @Override
    public boolean isPauseScreen() {
        return false;
    }

    private static boolean in(int[] r, double x, double y) {
        return x >= r[0] && x < r[0] + r[2] && y >= r[1] && y < r[1] + r[3];
    }

    @Override
    public boolean mouseClicked(MouseButtonEvent event, boolean doubleClick) {
        if (event.button() != InputConstants.MOUSE_BUTTON_LEFT) return super.mouseClicked(event, doubleClick);
        if (in(leave, event.x(), event.y())) {
            click(0.8F);
            onClose();
            return true;
        }
        if (in(start, event.x(), event.y()) && canStart()) {
            ClientPacketDistributor.sendToServer(new Ritual.Start(data.pos()));
            minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.RESPAWN_ANCHOR_CHARGE, 0.7F));
            onClose();
            return true;
        }
        return super.mouseClicked(event, doubleClick);
    }

    private void click(float pitch) {
        minecraft.getSoundManager().play(SimpleSoundInstance.forUI(SoundEvents.UI_BUTTON_CLICK, pitch));
    }

    @Override
    public void extractBackground(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        super.extractBackground(g, mouseX, mouseY, a);
        for (int k = 5; k >= 1; k--) frame(g, left - k * 2, top - k * 2, w + k * 4, h + k * 4, (0x0E - k) << 24 | EMBER & 0xFFFFFF);
        frame(g, left - 1, top - 1, w + 2, h + 2, DARK);
        frame(g, left, top, w, h, BRONZE);
        frame(g, left + 1, top + 1, w - 2, h - 2, BG);
        frame(g, left + 3, top + 3, w - 6, h - 6, BRONZE_DEEP);
        frame(g, left + 4, top + 4, w - 8, h - 8, BG);
    }

    /** A filled rectangle with its corner pixels cut. */
    private static void frame(GuiGraphicsExtractor g, int x, int y, int w, int h, int colour) {
        g.fill(x + 1, y, x + w - 1, y + 1, colour);
        g.fill(x, y + 1, x + w, y + h - 1, colour);
        g.fill(x + 1, y + h - 1, x + w - 1, y + h, colour);
    }

    @Override
    public void extractRenderState(GuiGraphicsExtractor g, int mouseX, int mouseY, float a) {
        int x = left + 14, y = top + 14;
        g.text(font, title, x, y, EMBER_PALE, true);
        // level: the numeral and five pips
        Component lv = Component.translatable(K + "level", ROMAN[Math.clamp(data.level(), 1, 5) - 1]);
        g.text(font, lv, x, y + 13, DIM, false);
        for (int i = 0; i < Ritual.LEVELS; i++) {
            int px = x + font.width(lv) + 8 + i * 9, py = y + 13;
            boolean on = i < data.level();
            g.fill(px, py, px + 7, py + 7, DARK);
            g.fill(px + 1, py + 1, px + 6, py + 6, on ? EMBER : PIP_OFF);
            if (on) g.fill(px + 1, py + 1, px + 3, py + 3, EMBER_PALE);
        }
        // the ember line under the header
        g.fill(x, y + 27, left + w - 14, y + 28, EMBER);
        g.fill(x, y + 28, left + w - 14, y + 29, BRONZE_DEEP);

        int row = y + 36, col = x + 92;
        row = line(g, x, col, row, Component.translatable(K + "waves"),
                Component.translatable(K + "waves_value", Ritual.waves(data.level())), TEXT);
        row = line(g, x, col, row, Component.translatable(K + "finale"), Component.translatable(K + "boss." + group(data).key()), RED);
        Component who = data.players().isEmpty() ? Component.translatable(K + "nobody") : Component.literal(String.join(", ", data.players()));
        row = line(g, x, col, row, Component.translatable(K + "inside"), who, data.players().isEmpty() ? DIM : TEXT);

        // the reward, as icons in dark slots
        row += 4;
        g.text(font, Component.translatable(K + "reward"), x, row, DIM, false);
        row += 11;
        for (int i = 0; i < rewards.size(); i++) {
            int sx = x + i * 22;
            g.fill(sx, row, sx + 20, row + 20, DARK);
            g.fill(sx + 1, row + 1, sx + 19, row + 19, BG_IN);
            g.fill(sx + 1, row + 1, sx + 19, row + 2, BRONZE_DEEP);
            g.item(rewards.get(i), sx + 2, row + 2);
            if (mouseX >= sx && mouseX < sx + 20 && mouseY >= row && mouseY < row + 20)
                g.setTooltipForNextFrame(font, rewards.get(i).getHoverName(), mouseX, mouseY);
        }
        row += 26;

        // why (not), in a short paragraph
        String key = switch (data.status()) {
            case Ritual.USED -> "used";
            case Ritual.RUNNING_NOW -> "running";
            case Ritual.SLEEPS -> "sleeps";
            default -> data.inside() ? "warning" : "step_in";
        };
        int colour = data.status() == Ritual.OK && data.inside() ? DIM : RED;
        for (FormattedCharSequence l : font.split(Component.translatable(K + key), w - 28)) {
            g.text(font, l, x, row, colour, false);
            row += 10;
        }

        button(g, leave, Component.translatable(K + "leave"), true, in(leave, mouseX, mouseY));
        button(g, start, Component.translatable(K + "start"), canStart(), in(start, mouseX, mouseY));
        super.extractRenderState(g, mouseX, mouseY, a);
    }

    /** A label in dim and its value after it; returns the next row. */
    private int line(GuiGraphicsExtractor g, int x, int col, int row, Component label, Component value, int colour) {
        g.text(font, label, x, row, DIM, false);
        List<FormattedCharSequence> lines = font.split(value, left + w - 14 - col);
        for (FormattedCharSequence l : lines) {
            g.text(font, l, col, row, colour, false);
            row += 10;
        }
        return row + 3;
    }

    private void button(GuiGraphicsExtractor g, int[] r, Component label, boolean enabled, boolean hover) {
        int x = r[0], y = r[1], bw = r[2], bh = r[3];
        g.fill(x, y, x + bw, y + bh, DARK);
        g.fill(x + 1, y + 1, x + bw - 1, y + bh - 1, !enabled ? 0xFF1A1414 : hover ? 0xFF4A2418 : 0xFF2E1610);
        g.fill(x + 1, y + 1, x + bw - 1, y + 2, !enabled ? 0xFF2A2222 : hover ? EMBER_PALE : EMBER);
        if (enabled) g.fill(x + 1, y + bh - 2, x + bw - 1, y + bh - 1, BRONZE_DEEP);
        g.text(font, label, x + (bw - font.width(label)) / 2, y + (bh - 8) / 2, enabled ? TEXT : 0xFF5A4A40, enabled);
    }
}
