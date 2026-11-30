package com.mechanical.rift;

import java.io.IOException;
import java.nio.file.Files;
import java.nio.file.Path;

/**
 * Keeps shaders off while the player is in the Rift (client.RiftShaders drives it with Iris). A shader pack draws the
 * Rift's sky as pure light: everything dark in it vanishes. Switched off once on the way in (the player may switch them on
 * again inside); the debt is a file, so that they come back even after the game was closed or crashed in there. No client
 * classes here, so that the game test can run it.
 */
public final class ShaderHold {
    /** The shader mod's on/off switch. */
    public interface Switch {
        boolean enabled();

        void set(boolean on);
    }

    private final Path debt;
    private boolean owed, inside;

    public ShaderHold(Path debt) {
        this.debt = debt;
        owed = Files.exists(debt);
    }

    /** Called every client tick. True the moment the shaders were just taken. */
    public boolean tick(boolean inRift, Switch shaders) throws IOException {
        boolean entered = inRift && !inside;
        inside = inRift;
        if (entered && shaders.enabled()) {
            Files.createDirectories(debt.getParent());
            Files.writeString(debt, "The Rift turned the shaders off and owes them back.\n"); // first: never off without the note
            owed = true;
            shaders.set(false);
            return true;
        }
        if (!inRift && owed) {
            shaders.set(true);
            Files.deleteIfExists(debt);
            owed = false;
        }
        return false;
    }
}
