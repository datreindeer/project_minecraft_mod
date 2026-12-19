package com.mechanical.client.map;

import java.util.ArrayList;
import java.util.List;
import java.util.function.Consumer;

import com.mechanical.Mechanical;
import com.mojang.blaze3d.platform.NativeImage;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.texture.DynamicTexture;
import net.minecraft.resources.Identifier;
import net.minecraft.util.ARGB;

/** The map's painted-in-code pictures: the parchment, the markers, and the inking of a region's picture. */
final class MapArt {
    static final int PARCHMENT_SIZE = 128, MARKER_SIZE = 48;
    private static final int PARCHMENT = 0xFFD9C397, INK = 0xFF4A3620;
    static final Identifier PAPER = id("paper"), ARROW = id("arrow"), PIN_RIM = id("pin_rim"), PIN_CORE = id("pin_core");
    private static boolean made;

    private static Identifier id(String name) {
        return Identifier.fromNamespaceAndPath(Mechanical.MODID, "map_art/" + name);
    }

    static void register(Identifier id, NativeImage image) {
        Minecraft.getInstance().getTextureManager().register(id, new DynamicTexture(id::toString, image));
    }

    /** Makes the fixed textures the first time a map is opened. */
    static void make() {
        if (made) return;
        made = true;
        NativeImage paper = new NativeImage(PARCHMENT_SIZE, PARCHMENT_SIZE, false);
        for (int y = 0; y < PARCHMENT_SIZE; y++)
            for (int x = 0; x < PARCHMENT_SIZE; x++) {
                // broad stains, finer mottling and grain; every layer wraps, so the sheet tiles without seams
                float n = (noise(x, y, 32) - 0.5F) * 18 + (noise(x, y, 8) - 0.5F) * 9 + (hash(x, y) - 0.5F) * 8;
                if (hash(x * 7 + 3, y * 13 + 1) > 0.992F) n -= 18; // flecks in the fibre
                paper.setPixel(x, y, shade(PARCHMENT, Math.round(n)));
            }
        register(PAPER, paper);

        // a navigation arrow pointing up: dark rim, cream edge, two red facets
        float[][] arrow = {{24, 2}, {42, 43}, {24, 33}, {6, 43}};
        NativeImage a = new NativeImage(MARKER_SIZE, MARKER_SIZE, true);
        for (int y = 0; y < MARKER_SIZE; y++)
            for (int x = 0; x < MARKER_SIZE; x++) {
                if (!inside(arrow, x + 0.5F, y + 0.5F)) continue;
                float edge = edgeDistance(arrow, x + 0.5F, y + 0.5F);
                a.setPixel(x, y, edge < 2.6F ? 0xFF1A0E08 : edge < 5.4F ? 0xFFFFF4DC : x < 24 ? 0xFFE05A38 : 0xFFAE3422);
            }
        register(ARROW, a);

        // a tribe mate: a rim that stays dark and cream, and a white core tinted with the tribe's colour when drawn
        NativeImage rim = new NativeImage(MARKER_SIZE, MARKER_SIZE, true), core = new NativeImage(MARKER_SIZE, MARKER_SIZE, true);
        for (int y = 0; y < MARKER_SIZE; y++)
            for (int x = 0; x < MARKER_SIZE; x++) {
                double r = Math.hypot(x + 0.5 - 24, y + 0.5 - 24);
                if (r <= 21 && r > 18) rim.setPixel(x, y, 0xFF1A0E08);
                else if (r <= 18 && r > 13) rim.setPixel(x, y, 0xFFFFF4DC);
                else if (r <= 13) core.setPixel(x, y, x + y < 44 ? 0xFFFFFFFF : 0xFFD8D8D8);
            }
        register(PIN_RIM, rim);
        register(PIN_CORE, core);

        icons();
    }

    /** Icon textures are this many pixels square, showing a 32x32 drawing box (the dashboard's 24x24 shapes plus their rim). */
    static final int ICON_SIZE = 64;
    static final Identifier PIT_RING = id("pit_ring"), GLOW = id("glow");
    private static final int HALO = 0xEB120D09;

    static Identifier icon(String kind) {
        return id("icon_" + kind);
    }

    /** {group, runes, eye, iris}; "" is the plain icon (legend, a mark without a name). */
    private static final String[][] RITUAL_EYES = {
            {"", "e0642a", "d2561c", "ffc861"}, {"cold", "3a8fd8", "3a8fd8", "bfe8ff"}, {"sand", "c8921c", "c8921c", "ffe08a"},
            {"forest", "8fb02a", "8fb02a", "e0f27a"}, {"swamp", "3f7a3a", "3f7a3a", "9fd08a"}, {"mountain", "e0642a", "d2561c", "ffc861"},
            {"plains", "9bb894", "9bb894", "e6f2dc"}};

    /** A place's icon: a ritual circle by the group its name ends in ("Ritual Circle III (Cold)"), every other place by its kind. */
    static Identifier icon(MapMarks.Place p) {
        if (!p.kind().equals("ritual_circle") || p.name() == null || !p.name().endsWith(")")) return icon(p.kind());
        String group = p.name().substring(p.name().lastIndexOf('(') + 1, p.name().length() - 1).toLowerCase(java.util.Locale.ROOT);
        for (String[] g : RITUAL_EYES) if (g[0].equals(group)) return icon("ritual_circle_" + group);
        return icon(p.kind());
    }

    /** The same shapes the web dashboard draws (dashboard/app.js MARKS and fires). */
    private static void icons() {
        shapes("ancient_oak", new String[][] {
                {"M-2.5 11 L-1.8 2 L-6 -1 L-4 -2 L-1 0 L1 0 L4 -2 L6 -1 L1.8 2 L2.5 11 L6 12 L-6 12 Z", "8a6238"},
                {"M-5 3 C-10 4 -13 -1 -10 -4 C-12 -8 -7 -11 -4 -9 C-3 -13 4 -13 5 -9 C9 -11 13 -7 10 -4 C13 0 9 4 5 2 C3 4 -3 4 -5 3 Z", "5f9a48"},
                {"M-6 -5 C-6 -8 -2 -9 -1 -7 C-1 -5 -4 -4 -6 -5 Z M2 -9 C4 -10 7 -8 5 -6 C3 -6 2 -7 2 -9 Z", "9cc96a"}});
        shapes("waystone", new String[][] {
                {"M-8 12 L-6 8 L6 8 L8 12 Z", "6f675b"},
                {"M-5 8 L-4.5 -7 L0 -12 L4.5 -7 L5 8 Z", "b9b1a2"},
                {"M0 -7 L2.8 -3 L0 1 L-2.8 -3 Z M-1 2 L1 2 L1 6 L-1 6 Z", "7fe0e0"}});
        // a corrupt stone: a split black monolith bleeding red
        shapes("corrupt_waystone", new String[][] {
                {"M-8 12 L-6 8 L6 8 L8 12 Z", "3a2a2e"},
                {"M-5.5 8 L-5 -6 L-2 -12 L-0.8 -3 L-2 1 L0 8 Z M1.4 8 L0.4 1 L1.8 -3 L1 -9 L4.5 -7 L5.5 8 Z", "241419"},
                {"M-0.8 -3 L1 -9 L1.8 -3 L0.4 1 L1.4 8 L0 8 L-2 1 Z", "e8321c"}});
        // the world spawn: a stepped platform between two pillars, an orb of light on each and a bright one between them
        // Lindholt: a low log house under a green turf roof, smoke rising from the hole in its ridge
        shapes("lindholt", new String[][] {
                {"M-10 12 L-10 4 L10 4 L10 12 Z", "7a5434"},
                {"M-10 6.5 L10 6.5 L10 7.5 L-10 7.5 Z M-10 9.5 L10 9.5 L10 10.5 L-10 10.5 Z", "56381f"},
                {"M-2 12 L-2 6.5 L2 6.5 L2 12 Z", "c9a676"},
                {"M-12.5 5 L-6 -3 L6 -3 L12.5 5 Z", "6f9a3e"},
                {"M-12.5 5 L-6 -3 L-4.5 -3 L-10.5 5 Z", "8db65a"},
                {"M-1 -3 C-2.5 -6 0.5 -7 -0.5 -10 C1.5 -8 1.8 -5.5 1 -3 Z", "c8c2b8"}});
        // Ashford: a burnt house without its roof, its gable and chimney standing, a curl of smoke still over it
        shapes("ashford", new String[][] {
                {"M-10 12 L-10 1 L-6 -3 L-2 1 L-2 4 L8 4 L8 12 Z", "a59d8f"},
                {"M-2 4 L0 2.5 L2 4.5 L4 3 L6 4.5 L8 3.5 L8 4 Z", "8f887a"},
                {"M4 4 L4 -5 L7 -5 L7 4 Z", "8f887a"},
                {"M-7 12 L-7 7 L-5 7 L-5 12 Z M1 8 L3 8 L3 10 L1 10 Z", "2a2420"},
                {"M-10 1 L-6 -3 L-5 -2 L-9 2 Z", "3a3330"},
                {"M5.5 -5 C4 -8 7 -9 5.5 -12 C8 -10 8 -7.5 6.8 -5 Z", "c8c2b8"}});
        shapes("eldrin", new String[][] {
                {"M-10 12 L-10 3 L3 3 L3 12 Z", "e6dcc4"},
                {"M-11.5 3.5 L-3.5 -5 L3 2 L3 3.5 Z", "8a5636"},
                {"M3 12 L3 -4 L10 -4 L10 12 Z", "a59d8f"},
                {"M1.5 -4 L6.5 -13 L11.5 -4 Z", "8a5fd6"},
                {"M-5.5 12 L-5.5 7.5 C-5.5 5 -1.5 5 -1.5 7.5 L-1.5 12 Z", "3b2a1c"},
                {"M5.3 -1 L7.7 -1 L7.7 2.5 L5.3 2.5 Z", "ffd978"}});
        shapes("world_spawn", new String[][] {
                {"M-11 12 L-11 10 L11 10 L11 12 Z", "a9a294"},
                {"M-7 10 L-7 -7 L-6 -10 L-4.5 -9 L-3.5 -12 L-2 -9.5 L-0.5 -8 L1 -5 L2.5 -5.5 L4 -2.5 L5.5 -3 L7 0 L7 10 Z", "d6cfbf"},
                {"M3 10 L3 -4.2 L4 -2.5 L5.5 -3 L7 0 L7 10 Z", "b3ab9c"},
                {"M-7 3 L7 3 L7 4 L-7 4 Z", "8f887a"},
                {"M-2 10 L-2 7 C-2 4.8 2 4.8 2 7 L2 10 Z", "3b2a1c"},
                {"M8 10 L8 8 L10.5 8 L10.5 10 Z M9.5 8 L9.5 6.3 L11.5 6.3 L11.5 8 Z", "8f887a"},
                {"M-1.4 0.5 C-1.4 -1.4 1.4 -1.4 1.4 0.5 C1.4 2.4 -1.4 2.4 -1.4 0.5 Z", "9fe8ff"}});
        // a walled town: roofs and a tower over a crenellated wall with its gate
        shapes("town", new String[][] {
                {"M-10 1 L-6.5 -6 L-3 1 Z M3 1 L6.5 -6 L10 1 Z M-3.6 -6.5 L0 -12.5 L3.6 -6.5 Z", "b5533c"},
                {"M-2.6 1 L-2.6 -6.5 L2.6 -6.5 L2.6 1 Z", "a59d8f"},
                {"M-11 11 L-11 0 L-8 0 L-8 2 L-5 2 L-5 0 L-2 0 L-2 2 L2 2 L2 0 L5 0 L5 2 L8 2 L8 0 L11 0 L11 11 Z", "c9c1b0"},
                {"M-2.5 11 L-2.5 7 C-2.5 4.5 2.5 4.5 2.5 7 L2.5 11 Z", "3b2a1c"}});
        // a ruin (village.TownInn's maps and rumours): a broken arch on its footing, a fallen block before it
        shapes("ruin", new String[][] {
                {"M-11 12 L-11 9 L11 9 L11 12 Z", "6f675b"},
                {"M-9 9 L-9 -4 C-9 -10 -2 -12 1 -10 L-1 -7 C-4 -7 -5 -5 -5 -3 L-5 9 Z M5 9 L5 -1 L7 -4 L9 -2 L9 9 Z", "a59d8f"},
                {"M-9 -4 L-9 -2 L-5 -2 L-5 -3 Z M5 3 L9 3 L9 4 L5 4 Z", "7d7466"},
                {"M0 9 L1 5.5 L4 6 L3.5 9 Z", "8c8476"}});
        // a meteor crater: a raised rim round a dark bowl, the fallen star glowing in it and its trail
        shapes("meteor_crater", new String[][] {
                {"M-11.5 4 C-11.5 -3.5 11.5 -3.5 11.5 4 C11.5 11.5 -11.5 11.5 -11.5 4 Z", "7a6650"},
                {"M-8.5 4.6 C-8.5 -0.4 8.5 -0.4 8.5 4.6 C8.5 9 -8.5 9 -8.5 4.6 Z", "2f2723"},
                {"M-7 2.6 L-5.5 1.6 L-4.6 3 Z M5.2 1.4 L6.8 2.2 L5.6 3.2 Z M-2 8.2 L0 7.4 L1.6 8.4 Z", "4b6a5c"},
                {"M-3.4 5.6 L-2.6 2.4 L0.4 1.4 L3.2 2.8 L3 5.8 L-0.4 6.8 Z", "4a4038"},
                {"M1.2 1.8 L9.6 -10.6 L11.8 -9.2 L3 2.6 Z", "7aa2e2"},
                {"M-1.2 3.6 L0 2.8 L1.2 3.6 L0 4.4 Z M9.6 -12.6 L10.6 -10.6 L12.6 -9.6 L10.6 -8.6 L9.6 -6.6 L8.6 -8.6 L6.6 -9.6 L8.6 -10.6 Z", "e2f0ff"}});
        // an ember vent: a glowing crack across blackened ground, smoke rising from it
        shapes("ember_vent", new String[][] {
                {"M-11.5 6 C-11.5 -1 11.5 -1 11.5 6 C11.5 12 -11.5 12 -11.5 6 Z", "3b3330"},
                {"M-9 5.6 C-10 3 -6 1.8 -1 2.2 L1 2.2 C6 1.8 10 3 9 5.6 C10 8.6 -10 8.6 -9 5.6 Z", "1f1a19"},
                {"M-8.6 5.4 L-5 3.6 L-2 5.2 L1.5 3.2 L5 4.8 L8.8 3.6 L8.4 5.4 L5 6.8 L1.5 5.2 L-2 7.4 L-5 5.6 L-8.2 6.8 Z", "d2561c"},
                {"M-6.8 5.4 L-5 4.5 L-2 6.1 L1.5 4.2 L5 5.7 L7 4.7 L5 6.1 L1.5 4.9 L-2 6.7 L-5 5.1 Z", "ffc861"},
                {"M-1.5 1 C-4 0 -3.5 -3.5 -1 -3.5 C-1.5 -6 2 -7 3 -5 C5.5 -5.5 6 -2 3.5 -1.5 C3.5 0.5 0 1.5 -1.5 1 Z", "8d8781"},
                {"M2 -7.5 C0.5 -8 0.8 -10.5 2.8 -10.5 C3.5 -12.5 6.5 -12 6.3 -10 C8 -9.6 7.5 -7.4 5.8 -7.2 C5 -6.3 3 -6.6 2 -7.5 Z", "aaa49d"}});
        // a ritual circle: a dark ring of rune stones round a black pit, the ember Eye open in it
        // one picture per group, runes and Eye in the group's colour (dashboard/app.js RITUAL_EYES); plain ritual_circle is the mountain ember
        for (String[] g : RITUAL_EYES)
            shapes(g[0].isEmpty() ? "ritual_circle" : "ritual_circle_" + g[0], new String[][] {
                {"M-11 0 C-11 -6.08 -6.08 -11 0 -11 C6.08 -11 11 -6.08 11 0 C11 6.08 6.08 11 0 11 C-6.08 11 -11 6.08 -11 0 Z", "4a3f55"},
                {"M-7.6 0 C-7.6 -4.2 -4.2 -7.6 0 -7.6 C4.2 -7.6 7.6 -4.2 7.6 0 C7.6 4.2 4.2 7.6 0 7.6 C-4.2 7.6 -7.6 4.2 -7.6 0 Z", "17111d"},
                {"M0 -10.6 L0.9 -9.3 L0 -8 L-0.9 -9.3 Z M10.6 0 L9.3 0.9 L8 0 L9.3 -0.9 Z M0 10.6 L-0.9 9.3 L0 8 L0.9 9.3 Z M-10.6 0 L-9.3 -0.9 L-8 0 L-9.3 0.9 Z", g[1]},
                {"M-5.8 0 C-3 -4.2 3 -4.2 5.8 0 C3 4.2 -3 4.2 -5.8 0 Z", g[2]},
                {"M-2.5 0 C-2.5 -1.38 -1.38 -2.5 0 -2.5 C1.38 -2.5 2.5 -1.38 2.5 0 C2.5 1.38 1.38 2.5 0 2.5 C-1.38 2.5 -2.5 1.38 -2.5 0 Z", g[3]},
                {"M0 -2.3 C0.9 -1 0.9 1 0 2.3 C-0.9 1 -0.9 -1 0 -2.3 Z", "1f0d08"}});
        // a moonwood: a silver bole under a violet crown, pale blossom and motes of light
        shapes("moonwood", new String[][] {
                {"M-1.6 11 L-1.2 2 L-5.5 -1.5 L-4.4 -2.6 L-0.6 0 L0.6 0 L4.4 -2.6 L5.5 -1.5 L1.2 2 L1.6 11 L5 12 L-5 12 Z", "d8d4e4"},
                {"M-4 2.5 C-9.5 3.5 -12 -1.5 -9 -4.5 C-11 -8.5 -6.5 -11.5 -3.5 -9.5 C-2.5 -13.5 3.5 -13.5 4.5 -9.5 C8 -11.5 12 -8 9.5 -4.5 C12 -1 9 3.5 4.5 2 C2.5 3.5 -2.5 3.5 -4 2.5 Z", "8a5fd6"},
                {"M-6 -5 C-6 -8 -2.5 -8.8 -1.5 -7 C-1.5 -5 -4 -4 -6 -5 Z M2 -8.6 C4 -9.6 7 -7.6 5.2 -5.6 C3.2 -5.6 2 -6.6 2 -8.6 Z M5.6 -1.8 L6.4 -3 L7.2 -1.8 L6.4 -0.6 Z", "e9d8ff"},
                {"M-8.2 6 L-7.4 4.8 L-6.6 6 L-7.4 7.2 Z M7 7.4 L7.6 6.4 L8.2 7.4 L7.6 8.4 Z", "ffe9b4"}});
        // the dawn stones: a ring of standing stones on a summit, open in the middle where the sun rises behind the glowing heart
        shapes("dawn_stones", new String[][] {
                {"M-7 2 C-7 -7.3 7 -7.3 7 2 Z", "f2b84a"},
                {"M0 -10.5 L1.1 -7.6 L-1.1 -7.6 Z M-7.6 -6.6 L-5 -5.6 L-6 -4.3 Z M7.6 -6.6 L6 -4.3 L5 -5.6 Z M-10.5 -1 L-7.8 -0.6 L-7.8 0.8 Z M10.5 -1 L7.8 0.8 L7.8 -0.6 Z", "f7d27a"},
                {"M-12 11 L-12 5 C-7 1.5 7 1.5 12 5 L12 11 Z", "7d776c"},
                {"M-10.4 5.4 L-10.4 -3 L-7 -3.8 L-7 4.2 Z M-5.4 3.6 L-5.4 -0.8 L-2.8 -1.2 L-2.8 3.2 Z M2.8 3.2 L2.8 -1.2 L5.4 -0.8 L5.4 3.6 Z M7 4.2 L7 -3.8 L10.4 -3 L10.4 5.4 Z", "57524a"},
                {"M-1.4 3 L-1.4 0.6 L0 -0.4 L1.4 0.6 L1.4 3 Z", "ffd76a"}});
        // the Capital: its emblem, a gold crowned tower on a blue shield edged in gold (scripts/capital_emblem.py)
        shapes("capital", new String[][] {
                {"M-10.5 -11.5 L10.5 -11.5 L10.5 1 C10.5 6.5 5.5 10.5 0 12.5 C-5.5 10.5 -10.5 6.5 -10.5 1 Z", "e8be4a"},
                {"M-8 -9 L8 -9 L8 1 C8 5 4.2 8 0 9.8 C-4.2 8 -8 5 -8 1 Z", "2e4494"},
                {"M-4.6 -3.6 L-4.6 -7.6 L-2.3 -5.4 L0 -8.4 L2.3 -5.4 L4.6 -7.6 L4.6 -3.6 Z", "fae080"},
                {"M-4.4 -2.4 L-2.6 -2.4 L-2.6 -1.4 L-0.9 -1.4 L-0.9 -2.4 L0.9 -2.4 L0.9 -1.4 L2.6 -1.4 L2.6 -2.4 L4.4 -2.4 L4.4 0.4 L3 0.4 L3 8.6 L-3 8.6 L-3 0.4 L-4.4 0.4 Z", "c4922c"},
                {"M-1.4 8.6 L-1.4 5.6 C-1.4 4.2 1.4 4.2 1.4 5.6 L1.4 8.6 Z", "0e0c16"}});
        // a Capital gate: a blue gatehouse edged in gold, its gate shut behind the portcullis; one picture for all four
        for (String side : new String[] {"south", "east", "west", "north"})
            shapes("capital_" + side + "_gate", new String[][] {
                    {"M-11 12 L-11 -8 L-6 -8 L-6 -4 L6 -4 L6 -8 L11 -8 L11 12 Z", "e8be4a"},
                    {"M-9.5 10.5 L-9.5 -6.5 L-7.5 -6.5 L-7.5 -2.5 L7.5 -2.5 L7.5 -6.5 L9.5 -6.5 L9.5 10.5 Z", "2e4494"},
                    {"M-11 -8 L-11 -11 L-9.5 -11 L-9.5 -9.5 L-7.5 -9.5 L-7.5 -11 L-6 -11 L-6 -8 Z M6 -8 L6 -11 L7.5 -11 L7.5 -9.5 L9.5 -9.5 L9.5 -11 L11 -11 L11 -8 Z", "fae080"},
                    {"M-4 10.5 L-4 3 C-4 -1.5 4 -1.5 4 3 L4 10.5 Z", "0e0c16"},
                    {"M-2.2 10.5 L-2.2 1.2 L-1.4 0.9 L-1.4 10.5 Z M1.4 10.5 L1.4 0.9 L2.2 1.2 L2.2 10.5 Z M-4 5.5 L4 5.5 L4 6.3 L-4 6.3 Z", "c4922c"}});
        // the Capital's places: a gold-rimmed blue roundel with the place's sign (scripts/capital_map_icons.py)
        shapes("capital_castle", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M-7 7 L-7 -2.6 L-5.6 -2.6 L-5.6 -1.2 L-4.2 -1.2 L-4.2 -2.6 L-2.8 -2.6 L-2.8 0.4 L-2.2 0.4 L-2.2 -5.6 L-0.9 -5.6 L-0.9 -4.4 L0.9 -4.4 L0.9 -5.6 L2.2 -5.6 L2.2 0.4 L2.8 0.4 L2.8 -2.6 L4.2 -2.6 L4.2 -1.2 L5.6 -1.2 L5.6 -2.6 L7 -2.6 L7 7 Z", "f6ecd0"},
                {"M-0.35 -4.4 L-0.35 -9.2 L3.4 -8 L0.35 -6.9 L0.35 -4.4 Z", "fae080"},
                {"M-1.6 7 L-1.6 4 C-1.6 2.2 1.6 2.2 1.6 4 L1.6 7 Z", "0e0c16"},
                {"M-5.4 2 L-4.4 2 L-4.4 4 L-5.4 4 Z M4.4 2 L5.4 2 L5.4 4 L4.4 4 Z M-0.5 -2.4 L0.5 -2.4 L0.5 -0.4 L-0.5 -0.4 Z", "2e4494"}});
        shapes("capital_market", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M-6.6 -1.2 L-5.6 -1.2 L-5.6 7 L-6.6 7 Z M5.6 -1.2 L6.6 -1.2 L6.6 7 L5.6 7 Z", "d6cfbf"},
                {"M-5.6 2.6 L5.6 2.6 L5.6 7 L-5.6 7 Z", "c4922c"},
                {"M-4 2.6 C-4 0.4 -1.2 0.4 -1.2 2.6 Z M-0.6 2.6 C-0.6 0.8 1.8 0.8 1.8 2.6 Z M2.2 2.6 C2.2 1 4.4 1 4.4 2.6 Z", "fae080"},
                {"M-8 -1 L-6.2 -6.4 L6.2 -6.4 L8 -1 Z", "f6ecd0"},
                {"M-3.72 -6.4 L-1.24 -6.4 L-1.6 -1 L-4.8 -1 Z M1.24 -6.4 L3.72 -6.4 L4.8 -1 L1.6 -1 Z M-6.2 -6.4 L-8 -1 L-8 -1 Z", "d8563c"},
                {"M-8 -1 C-8 1 -4.8 1 -4.8 -1 Z M-1.6 -1 C-1.6 1 1.6 1 1.6 -1 Z M4.8 -1 C4.8 1 8 1 8 -1 Z", "f6ecd0"},
                {"M-4.8 -1 C-4.8 1 -1.6 1 -1.6 -1 Z M1.6 -1 C1.6 1 4.8 1 4.8 -1 Z", "d8563c"}});
        shapes("capital_melee_guild", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M5 -7.4 L7.4 -7.4 L7.4 -5 L-2 4.4 L-4.4 2 Z", "f6ecd0"},
                {"M-5 -7.4 L-7.4 -7.4 L-7.4 -5 L2 4.4 L4.4 2 Z", "d6cfbf"},
                {"M-5.8 1.6 L-1.6 5.8 L-2.8 7 L-7 2.8 Z M5.8 1.6 L1.6 5.8 L2.8 7 L7 2.8 Z", "fae080"},
                {"M-5 4 L-4 5 L-6.6 7.6 L-7.6 6.6 Z M5 4 L4 5 L6.6 7.6 L7.6 6.6 Z", "c4922c"}});
        shapes("capital_archery_guild", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M-3.2 -8 C5.6 -4.8 5.6 4.8 -3.2 8 L-3.9 6.7 C2.9 4 2.9 -4 -3.9 -6.7 Z", "c4922c"},
                {"M-3.75 -7.2 L-3.15 -7.2 L-3.15 7.2 L-3.75 7.2 Z", "f6ecd0"},
                {"M-6.6 -0.45 L5 -0.45 L5 0.45 L-6.6 0.45 Z", "fae080"},
                {"M4.4 -2 L8.4 0 L4.4 2 Z M-8 -1.7 L-5.8 -1.7 L-4.8 0 L-5.8 1.7 L-8 1.7 L-7 0 Z", "f6ecd0"}});
        shapes("capital_magic_guild", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M0 -8.2 L1.7 -1.7 L8.2 0 L1.7 1.7 L0 8.2 L-1.7 1.7 L-8.2 0 L-1.7 -1.7 Z", "d9c2ff"},
                {"M0 -4.4 L0.9 -0.9 L4.4 0 L0.9 0.9 L0 4.4 L-0.9 0.9 L-4.4 0 L-0.9 -0.9 Z", "ffffff"},
                {"M5 -6.6 L5.6 -5.1 L7.1 -4.5 L5.6 -3.9 L5 -2.4 L4.4 -3.9 L2.9 -4.5 L4.4 -5.1 Z M-5 2.8 L-4.5 4.1 L-3.2 4.6 L-4.5 5.1 L-5 6.4 L-5.5 5.1 L-6.8 4.6 L-5.5 4.1 Z", "fae080"}});
        shapes("capital_harbour", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M-7.2 1.4 L-5.3 0.9 C-4.7 4 -2 5.6 0 5.8 C2 5.6 4.7 4 5.3 0.9 L7.2 1.4 C6.5 5.5 3 8.2 0 8.4 C-3 8.2 -6.5 5.5 -7.2 1.4 Z", "f6ecd0"},
                {"M-8.4 3 L-6.7 -0.8 L-4.2 2.2 Z M8.4 3 L6.7 -0.8 L4.2 2.2 Z", "f6ecd0"},
                {"M-0.85 -5 L0.85 -5 L0.85 7 L-0.85 7 Z M-4.2 -3.6 L4.2 -3.6 L4.2 -2.1 L-4.2 -2.1 Z", "f6ecd0"},
                {"M-2.1 -6.6 C-2.1 -7.76 -1.16 -8.7 0 -8.7 C1.16 -8.7 2.1 -7.76 2.1 -6.6 C2.1 -5.44 1.16 -4.5 0 -4.5 C-1.16 -4.5 -2.1 -5.44 -2.1 -6.6 Z", "fae080"},
                {"M-0.9 -6.6 C-0.9 -7.1 -0.5 -7.5 0 -7.5 C0.5 -7.5 0.9 -7.1 0.9 -6.6 C0.9 -6.1 0.5 -5.7 0 -5.7 C-0.5 -5.7 -0.9 -6.1 -0.9 -6.6 Z", "2e4494"}});
        shapes("capital_cathedral", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M-7.2 7 L-7.2 2.2 L-2.3 -0.6 L-2.3 7 Z M2.3 7 L2.3 -0.6 L7.2 2.2 L7.2 7 Z", "d6cfbf"},
                {"M-2.3 7 L-2.3 -2.2 L0 -6.2 L2.3 -2.2 L2.3 7 Z", "f6ecd0"},
                {"M-0.45 -9.4 L0.45 -9.4 L0.45 -8.4 L1.5 -8.4 L1.5 -7.5 L0.45 -7.5 L0.45 -6 L-0.45 -6 L-0.45 -7.5 L-1.5 -7.5 L-1.5 -8.4 L-0.45 -8.4 Z", "fae080"},
                {"M-1.1 0 C-1.1 -0.61 -0.61 -1.1 0 -1.1 C0.61 -1.1 1.1 -0.61 1.1 0 C1.1 0.61 0.61 1.1 0 1.1 C-0.61 1.1 -1.1 0.61 -1.1 0 Z", "fae080"},
                {"M-1.1 7 L-1.1 4.4 C-1.1 3 1.1 3 1.1 4.4 L1.1 7 Z", "0e0c16"},
                {"M-5.6 3.6 L-4.4 3.6 L-4.4 5.6 L-5.6 5.6 Z M4.4 3.6 L5.6 3.6 L5.6 5.6 L4.4 5.6 Z", "2e4494"}});
        shapes("capital_library", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M-8 -3.4 L8 -3.4 L8 6.6 L0 7.6 L-8 6.6 Z", "8a6238"},
                {"M-7.4 -4.2 C-5 -5.6 -2 -5.2 0 -3.8 L0 6 C-2 4.6 -5 4.2 -7.4 5.6 Z", "f6ecd0"},
                {"M7.4 -4.2 C5 -5.6 2 -5.2 0 -3.8 L0 6 C2 4.6 5 4.2 7.4 5.6 Z", "e4d8b8"},
                {"M-6 -2.2 L-1.5 -1.6 L-1.5 -0.9 L-6 -1.5 Z M-6 0.4 L-1.5 1 L-1.5 1.7 L-6 1.1 Z M-6 3 L-1.5 3.6 L-1.5 4.3 L-6 3.7 Z M6 -2.2 L1.5 -1.6 L1.5 -0.9 L6 -1.5 Z M6 0.4 L1.5 1 L1.5 1.7 L6 1.1 Z", "8a6238"},
                {"M2.6 2.2 L4 2.4 L4 8.2 L3.3 7.4 L2.6 8 Z", "d8563c"}});
        shapes("capital_arena", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M-8.4 1.6 C-8.4 -1.49 -4.64 -4 0 -4 C4.64 -4 8.4 -1.49 8.4 1.6 C8.4 4.69 4.64 7.2 0 7.2 C-4.64 7.2 -8.4 4.69 -8.4 1.6 Z", "d6cfbf"},
                {"M-8.4 0.6 C-8.4 -2.27 -4.64 -4.6 0 -4.6 C4.64 -4.6 8.4 -2.27 8.4 0.6 C8.4 3.47 4.64 5.8 0 5.8 C-4.64 5.8 -8.4 3.47 -8.4 0.6 Z", "f6ecd0"},
                {"M-5.6 0.8 C-5.6 -0.86 -3.09 -2.2 0 -2.2 C3.09 -2.2 5.6 -0.86 5.6 0.8 C5.6 2.46 3.09 3.8 0 3.8 C-3.09 3.8 -5.6 2.46 -5.6 0.8 Z", "c4922c"},
                {"M-4.4 1.2 C-4.4 0.04 -2.43 -0.9 0 -0.9 C2.43 -0.9 4.4 0.04 4.4 1.2 C4.4 2.36 2.43 3.3 0 3.3 C-2.43 3.3 -4.4 2.36 -4.4 1.2 Z", "fae080"},
                {"M-6.6 3.6 L-5.6 4.4 L-5.6 6 L-6.6 5.2 Z M-3.6 5.3 L-2.5 5.6 L-2.5 7 L-3.6 6.7 Z M-0.55 5.8 L0.55 5.8 L0.55 7.2 L-0.55 7.2 Z M3.6 5.3 L2.5 5.6 L2.5 7 L3.6 6.7 Z M6.6 3.6 L5.6 4.4 L5.6 6 L6.6 5.2 Z", "2e4494"},
                {"M-4.4 -3.6 L-4.4 -8.6 L-1.2 -7.5 L-3.8 -6.5 L-3.8 -3.9 Z M3.8 -3.9 L3.8 -8.6 L7 -7.5 L4.4 -6.5 L4.4 -3.6 Z", "fae080"}});
        shapes("capital_bank", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M-7 4.6 L1 4.6 L1 6 C1 8.4 -7 8.4 -7 6 Z", "c4922c"},
                {"M-7 4.6 C-7 3.55 -5.21 2.7 -3 2.7 C-0.79 2.7 1 3.55 1 4.6 C1 5.65 -0.79 6.5 -3 6.5 C-5.21 6.5 -7 5.65 -7 4.6 Z", "fae080"},
                {"M-6.4 1.2 L1.6 1.2 L1.6 2.6 C1.6 5 -6.4 5 -6.4 2.6 Z", "c4922c"},
                {"M-6.4 1.2 C-6.4 0.15 -4.61 -0.7 -2.4 -0.7 C-0.19 -0.7 1.6 0.15 1.6 1.2 C1.6 2.25 -0.19 3.1 -2.4 3.1 C-4.61 3.1 -6.4 2.25 -6.4 1.2 Z", "fae080"},
                {"M-7 -2.2 L1 -2.2 L1 -0.8 C1 1.6 -7 1.6 -7 -0.8 Z", "c4922c"},
                {"M-7 -2.2 C-7 -3.25 -5.21 -4.1 -3 -4.1 C-0.79 -4.1 1 -3.25 1 -2.2 C1 -1.15 -0.79 -0.3 -3 -0.3 C-5.21 -0.3 -7 -1.15 -7 -2.2 Z", "fae080"},
                {"M-5.2 -2.2 C-5.2 -2.7 -4.22 -3.1 -3 -3.1 C-1.78 -3.1 -0.8 -2.7 -0.8 -2.2 C-0.8 -1.7 -1.78 -1.3 -3 -1.3 C-4.22 -1.3 -5.2 -1.7 -5.2 -2.2 Z", "c4922c"},
                {"M0.8 -3.6 C0.8 -5.59 2.41 -7.2 4.4 -7.2 C6.39 -7.2 8 -5.59 8 -3.6 C8 -1.61 6.39 0 4.4 0 C2.41 0 0.8 -1.61 0.8 -3.6 Z", "c4922c"},
                {"M1.5 -3.6 C1.5 -5.2 2.8 -6.5 4.4 -6.5 C6 -6.5 7.3 -5.2 7.3 -3.6 C7.3 -2 6 -0.7 4.4 -0.7 C2.8 -0.7 1.5 -2 1.5 -3.6 Z", "fae080"},
                {"M3.3 -4.4 L3.9 -5.6 L4.4 -4.6 L4.9 -5.6 L5.5 -4.4 L5.5 -2.2 L3.3 -2.2 Z", "c4922c"}});
        shapes("capital_craft", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M-7.4 0.4 L4.6 0.4 L4.6 -0.6 L8.2 -0.6 L8.2 1.4 L5.4 3 L3 3 L2 5.2 L4.2 6.2 L4.2 7.8 L-5.2 7.8 L-5.2 6.2 L-3 5.2 L-4 3 L-7.4 3 Z", "f6ecd0"},
                {"M-2.9 -6.6 L-2.1 -7.6 L5.6 -2 L4.8 -1 Z", "c4922c"},
                {"M-6.4 -6.4 L-2.8 -9.2 L-0.4 -6 L-4 -3.2 Z", "d6cfbf"}});
        shapes("capital_inn", new String[][] {
                {"M-11.6 0 C-11.6 -6.41 -6.41 -11.6 0 -11.6 C6.41 -11.6 11.6 -6.41 11.6 0 C11.6 6.41 6.41 11.6 0 11.6 C-6.41 11.6 -11.6 6.41 -11.6 0 Z", "e8be4a"},
                {"M-9.9 0 C-9.9 -5.47 -5.47 -9.9 0 -9.9 C5.47 -9.9 9.9 -5.47 9.9 0 C9.9 5.47 5.47 9.9 0 9.9 C-5.47 9.9 -9.9 5.47 -9.9 0 Z", "2e4494"},
                {"M3 -1 L5.2 -1 C8 -1 8 5.2 5.2 5.2 L3 5.2 L3 3.7 L4.8 3.7 C6.1 3.7 6.1 0.5 4.8 0.5 L3 0.5 Z", "f6ecd0"},
                {"M-5.2 -3 L3.2 -3 L3.2 7.4 L-5.2 7.4 Z", "c4922c"},
                {"M-5.2 0 L3.2 0 L3.2 1 L-5.2 1 Z M-5.2 4.6 L3.2 4.6 L3.2 5.6 L-5.2 5.6 Z", "8a6238"},
                {"M-6.2 -2.4 C-7 -5.6 -3.6 -6.8 -2.8 -5 C-2 -7.8 2 -7.4 1.8 -5 C4 -6.2 5.2 -3.4 3.9 -2.4 L3.2 -2.4 L3.2 -1.2 L-3 -1.2 C-3 0.6 -5.2 0.6 -5.2 -1.2 L-5.2 -2.4 Z", "f6ecd0"}});
        shapes("tribe_village", new String[][] {
                {"M-11 10 L0 -9 L11 10 Z", "c9955c"},
                {"M-4 10 L0 1 L4 10 Z", "3b2a1c"},
                {"M0 -9 L-4 -13 L-2.8 -13.6 L0 -10.5 L2.8 -13.6 L4 -13 Z", "e8dcc0"}});

        paint(icon("campfire"), g -> {
            rim(g, flame(0, 0, 9));
            fire(g, 0, 0, 9, 2.7);
        });
        // a Fire Pit: the flame in a ring of stones on a dark disc; the big one has more of them
        for (int stones : new int[] {8, 10})
            paint(icon(stones == 10 ? "big_fire_pit" : "fire_pit"), g -> {
                g.setColor(new java.awt.Color(HALO, true));
                g.fill(new java.awt.geom.Ellipse2D.Double(-15, -15, 30, 30));
                for (int i = 0; i < stones; i++) {
                    double a = i * Math.PI * 2 / stones, r = stones == 10 ? 2.4 : 2.8;
                    var stone = new java.awt.geom.Ellipse2D.Double(Math.cos(a) * 9 - r, Math.sin(a) * 9 - r, r * 2, r * 2);
                    g.setColor(new java.awt.Color(0xA59C8D));
                    g.fill(stone);
                    g.setColor(new java.awt.Color(0x3B332A));
                    g.setStroke(new java.awt.BasicStroke(0.8F));
                    g.draw(stone);
                }
                fire(g, 0, 0.8, 5.5, 2.4);
            });
        // white, tinted with the tribe's colour when drawn
        paint(PIT_RING, g -> {
            g.setColor(java.awt.Color.WHITE);
            g.setStroke(new java.awt.BasicStroke(2.2F));
            g.draw(new java.awt.geom.Ellipse2D.Double(-13.6, -13.6, 27.2, 27.2));
        });
        // a soft ring of light round the mark under the cursor
        paint(GLOW, g -> {
            g.setColor(new java.awt.Color(255, 216, 112, 34));
            for (int r = 16; r > 9; r--) g.fill(new java.awt.geom.Ellipse2D.Double(-r, -r, r * 2, r * 2));
        });
    }

    private static void rim(java.awt.Graphics2D g, java.awt.Shape shape) {
        g.setColor(new java.awt.Color(HALO, true));
        g.setStroke(new java.awt.BasicStroke(3.5F, java.awt.BasicStroke.CAP_ROUND, java.awt.BasicStroke.JOIN_ROUND));
        g.draw(shape);
    }

    private static void fire(java.awt.Graphics2D g, double x, double y, double r, double drop) {
        g.setColor(new java.awt.Color(0xE2683C));
        g.fill(flame(x, y, r));
        g.setColor(new java.awt.Color(0xF2C25A));
        g.fill(flame(x, y + drop, r * 0.5));
    }

    private static java.awt.geom.Path2D flame(double x, double y, double r) {
        var p = new java.awt.geom.Path2D.Double();
        p.moveTo(x, y - r * 1.25);
        p.curveTo(x + r * .35, y - r * .55, x + r * .9, y - r * .2, x + r * .8, y + r * .35);
        p.curveTo(x + r * .8, y + r * 1.4, x - r * .8, y + r * 1.4, x - r * .8, y + r * .3);
        p.curveTo(x - r * .9, y - r * .1, x - r * .35, y - r * .5, x - r * .15, y - r * .9);
        p.curveTo(x, y - r * .7, x, y - r, x, y - r * 1.25);
        p.closePath();
        return p;
    }

    /** SVG path data using only absolute M, L, C and Z, each part {data, rrggbb}, all rimmed dark under the fills. */
    private static void shapes(String kind, String[][] parts) {
        List<java.awt.geom.Path2D> paths = new ArrayList<>();
        for (String[] part : parts) {
            var p = new java.awt.geom.Path2D.Double();
            var words = new java.util.StringTokenizer(part[0].replaceAll("([MLCZ])", " $1 "));
            char command = ' ';
            while (words.hasMoreTokens()) {
                String word = words.nextToken();
                if (Character.isLetter(word.charAt(0))) {
                    command = word.charAt(0);
                    if (command == 'Z') p.closePath();
                    continue;
                }
                double x = Double.parseDouble(word), y = Double.parseDouble(words.nextToken());
                if (command == 'M') p.moveTo(x, y);
                else if (command == 'L') p.lineTo(x, y);
                else p.curveTo(x, y, Double.parseDouble(words.nextToken()), Double.parseDouble(words.nextToken()),
                        Double.parseDouble(words.nextToken()), Double.parseDouble(words.nextToken()));
            }
            paths.add(p);
        }
        paint(icon(kind), g -> {
            paths.forEach(p -> rim(g, p));
            for (int i = 0; i < parts.length; i++) {
                g.setColor(new java.awt.Color(Integer.parseInt(parts[i][1], 16)));
                g.fill(paths.get(i));
            }
        });
    }

    private static void paint(Identifier id, Consumer<java.awt.Graphics2D> drawing) {
        var picture = new java.awt.image.BufferedImage(ICON_SIZE, ICON_SIZE, java.awt.image.BufferedImage.TYPE_INT_ARGB);
        var g = picture.createGraphics();
        g.setRenderingHint(java.awt.RenderingHints.KEY_ANTIALIASING, java.awt.RenderingHints.VALUE_ANTIALIAS_ON);
        g.translate(ICON_SIZE / 2.0, ICON_SIZE / 2.0);
        g.scale(ICON_SIZE / 32.0, ICON_SIZE / 32.0);
        drawing.accept(g);
        g.dispose();
        NativeImage image = new NativeImage(ICON_SIZE, ICON_SIZE, true);
        for (int y = 0; y < ICON_SIZE; y++)
            for (int x = 0; x < ICON_SIZE; x++) image.setPixel(x, y, picture.getRGB(x, y));
        register(id, image);
    }

    /**
     * Turns a region picture (map colours, transparent where unknown) into ink on parchment, in place: the colours are
     * warmed towards the paper, and where they meet the unknown the edge breaks up raggedly with a darker waterline.
     * shortcut: edges are only found within one region, so known land ending exactly on a region border stays straight;
     * pass the neighbours' edges in if that shows.
     */
    static void ink(NativeImage image, int worldX, int worldZ) {
        int w = image.getWidth(), h = image.getHeight(), far = 12;
        int[] d = new int[w * h];
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) d[y * w + x] = ARGB.alpha(image.getPixel(x, y)) == 0 ? 0 : far;
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int i = y * w + x;
                if (x > 0) d[i] = Math.min(d[i], d[i - 1] + 1);
                if (y > 0) d[i] = Math.min(d[i], d[i - w] + 1);
            }
        for (int y = h - 1; y >= 0; y--)
            for (int x = w - 1; x >= 0; x--) {
                int i = y * w + x;
                if (x < w - 1) d[i] = Math.min(d[i], d[i + 1] + 1);
                if (y < h - 1) d[i] = Math.min(d[i], d[i + w] + 1);
            }
        for (int y = 0; y < h; y++)
            for (int x = 0; x < w; x++) {
                int dist = d[y * w + x];
                if (dist == 0) continue;
                int c = mix(image.getPixel(x, y), PARCHMENT, 0.16F);
                if (dist < far) {
                    float ragged = dist + (noise(worldX + x, worldZ + y, 6) - 0.5F) * 10 + (hash(worldX + x, worldZ + y) - 0.5F) * 2;
                    if (ragged < 3) {
                        image.setPixel(x, y, 0);
                        continue;
                    }
                    if (ragged < 5) c = mix(c, INK, 0.7F);
                    else if (ragged < 10) c = mix(c, PARCHMENT, (10 - ragged) / 7);
                }
                image.setPixel(x, y, c);
            }
    }

    private static int mix(int from, int to, float t) {
        return ARGB.color(255, Math.round(ARGB.red(from) + (ARGB.red(to) - ARGB.red(from)) * t),
                Math.round(ARGB.green(from) + (ARGB.green(to) - ARGB.green(from)) * t),
                Math.round(ARGB.blue(from) + (ARGB.blue(to) - ARGB.blue(from)) * t));
    }

    private static int shade(int c, int by) {
        return ARGB.color(255, Math.clamp(ARGB.red(c) + by, 0, 255), Math.clamp(ARGB.green(c) + by, 0, 255), Math.clamp(ARGB.blue(c) + by, 0, 255));
    }

    private static float hash(int x, int y) {
        int h = x * 374761393 + y * 668265263;
        h = (h ^ h >>> 13) * 1274126177;
        return ((h ^ h >>> 16) & 0xFFFF) / 65535F;
    }

    /** Smooth value noise with {@code cell}-pixel cells; on the parchment it wraps when the cell divides the sheet. */
    private static float noise(int x, int y, int cell) {
        int period = PARCHMENT_SIZE % cell == 0 ? PARCHMENT_SIZE / cell : 1 << 20;
        int gx = Math.floorDiv(x, cell), gy = Math.floorDiv(y, cell);
        float tx = Math.floorMod(x, cell) / (float) cell, ty = Math.floorMod(y, cell) / (float) cell;
        tx = tx * tx * (3 - 2 * tx);
        ty = ty * ty * (3 - 2 * ty);
        int x0 = Math.floorMod(gx, period), x1 = Math.floorMod(gx + 1, period), y0 = Math.floorMod(gy, period), y1 = Math.floorMod(gy + 1, period);
        float top = hash(x0, y0) + (hash(x1, y0) - hash(x0, y0)) * tx, bottom = hash(x0, y1) + (hash(x1, y1) - hash(x0, y1)) * tx;
        return top + (bottom - top) * ty;
    }

    private static boolean inside(float[][] poly, float x, float y) {
        boolean in = false;
        for (int i = 0, j = poly.length - 1; i < poly.length; j = i++)
            if (poly[i][1] > y != poly[j][1] > y && x < (poly[j][0] - poly[i][0]) * (y - poly[i][1]) / (poly[j][1] - poly[i][1]) + poly[i][0]) in = !in;
        return in;
    }

    private static float edgeDistance(float[][] poly, float x, float y) {
        float best = Float.MAX_VALUE;
        for (int i = 0, j = poly.length - 1; i < poly.length; j = i++) {
            float ax = poly[j][0], ay = poly[j][1], bx = poly[i][0] - ax, by = poly[i][1] - ay;
            float t = Math.clamp(((x - ax) * bx + (y - ay) * by) / (bx * bx + by * by), 0, 1);
            best = Math.min(best, (float) Math.hypot(x - ax - t * bx, y - ay - t * by));
        }
        return best;
    }

    private MapArt() {}
}
