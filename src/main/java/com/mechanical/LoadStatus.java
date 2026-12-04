package com.mechanical;

import org.jspecify.annotations.Nullable;

/**
 * What a starting server is busy with, for the loading screen (client.LoadStatusOverlay reads it: in singleplayer the
 * server runs in the same game). {@code total} 0 means no progress bar.
 */
public record LoadStatus(String key, int done, int total) {
    private static volatile @Nullable LoadStatus current;

    public static @Nullable LoadStatus current() {
        return current;
    }

    public static void set(String key) {
        set(key, 0, 0);
    }

    public static void set(String key, int done, int total) {
        current = new LoadStatus("gui.mechanical.loading." + key, done, total);
    }

    public static void clear() {
        current = null;
    }
}
