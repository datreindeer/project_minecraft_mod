package com.mechanical.worldgen;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

import com.mechanical.Mechanical;

/**
 * Whether the world has the main quest's land: The Warded Wood round 0,0 and The Old Ward with everything that hangs on it. Off, the
 * world is the plain region-engine world (same biome sizes, no spawn forest, no wall, no Wardens' Clearing); the Capital is the same.
 * A dedicated server reads {@code classic.mainquest} (true = the main quest's land exists, the default; false = a plain world) from server.properties (DedicatedServerPropertiesMixin) for a NEW world only: the
 * answer is written into the world folder and wins ever after, and a world that already has a level.dat keeps the main quest.
 */
public final class MainQuestSetting {
    /** Read by the worldgen (RouterValues, WardLine); true everywhere but a dedicated server that turned it off. */
    public static volatile boolean enabled = !BareWorld.ON;

    private MainQuestSetting() {}

    /** Settles {@link #enabled} for the world folder {@code world}, given server.properties' value. */
    public static void settle(Path world, boolean wanted) {
        wanted &= !BareWorld.ON;
        Path file = world.resolve("mechanical_main_quest.txt");
        boolean on = wanted;
        try {
            if (Files.exists(file)) on = Boolean.parseBoolean(Files.readString(file).trim());
            else {
                if (Files.exists(world.resolve("level.dat"))) on = true; // an existing world keeps what it was made with
                Files.createDirectories(world);
                Files.writeString(file, Boolean.toString(on));
            }
        } catch (IOException e) {
            Mechanical.LOGGER.warn("Main quest setting: could not read or write {}", file, e);
        }
        enabled = on;
        Mechanical.LOGGER.info("Main quest land (Warded Wood, Old Ward): {}", on ? "on" : "off");
    }
}
