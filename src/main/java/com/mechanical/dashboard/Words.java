package com.mechanical.dashboard;

import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.Arrays;
import java.util.IllegalFormatException;
import java.util.Optional;

import com.google.gson.JsonElement;
import com.google.gson.JsonObject;
import com.google.gson.JsonParser;
import com.mechanical.Mechanical;

import net.minecraft.locale.Language;
import net.minecraft.network.chat.Component;
import net.minecraft.network.chat.contents.TranslatableContents;

/** English text on a dedicated server, which knows Minecraft's own lines but none of the mod's: those are read from the jar. */
final class Words {
    private static final JsonObject MOD = load();

    private Words() {}

    private static JsonObject load() {
        try (InputStream in = Words.class.getResourceAsStream("/assets/mechanical/lang/en_us.json")) {
            return JsonParser.parseReader(new InputStreamReader(in, StandardCharsets.UTF_8)).getAsJsonObject();
        } catch (IOException | RuntimeException e) {
            Mechanical.LOGGER.warn("Mechanical dashboard: no language file, names show as keys", e);
            return new JsonObject();
        }
    }

    static String of(String key) {
        JsonElement mod = MOD.get(key);
        return mod != null ? mod.getAsString() : Language.getInstance().getOrDefault(key);
    }

    static String of(Component c) {
        StringBuilder out = new StringBuilder();
        if (c.getContents() instanceof TranslatableContents t) {
            String line = of(t.getKey());
            try {
                line = String.format(line, Arrays.stream(t.getArgs()).map(a -> a instanceof Component x ? of(x) : a).toArray());
            } catch (IllegalFormatException e) {
                // a line with a stray %: shown as it is written
            }
            out.append(line);
        } else c.getContents().visit(s -> {
            out.append(s);
            return Optional.empty();
        });
        for (Component s : c.getSiblings()) out.append(of(s));
        return out.toString();
    }
}
