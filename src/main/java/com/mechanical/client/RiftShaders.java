package com.mechanical.client;

import java.lang.reflect.Method;

import com.mechanical.Mechanical;
import com.mechanical.rift.Rift;
import com.mechanical.rift.ShaderHold;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.ModList;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;

/**
 * Turns Iris's shaders off in the Rift and back on outside it (rift.ShaderHold), through Iris's public API, reached by
 * reflection since the mod neither needs nor ships Iris. Without Iris this does nothing.
 */
@EventBusSubscriber(modid = Mechanical.MODID, value = Dist.CLIENT)
public final class RiftShaders {
    private static ShaderHold hold;
    private static ShaderHold.Switch iris;
    private static boolean unusable;

    @SubscribeEvent
    static void tick(ClientTickEvent.Post event) {
        if (unusable) return;
        Minecraft mc = Minecraft.getInstance();
        if (mc.gui.overlay() != null || mc.level != null && mc.player == null) return; // still loading: change nothing
        try {
            if (iris == null) {
                if (!ModList.get().isLoaded("iris")) {
                    unusable = true;
                    return;
                }
                iris = irisSwitch();
                hold = new ShaderHold(mc.gameDirectory.toPath().resolve("config/mechanical-rift-shaders.txt"));
            }
            if (hold.tick(mc.level != null && mc.level.dimension() == Rift.LEVEL, iris))
                mc.player.sendSystemMessage(Component.translatable("message.mechanical.rift.shaders_off"));
        } catch (Exception | LinkageError e) {
            unusable = true;
            Mechanical.LOGGER.error("Cannot switch Iris's shaders for the Rift; they are left as they are", e);
        }
    }

    private static ShaderHold.Switch irisSwitch() throws ReflectiveOperationException {
        Class<?> api = Class.forName("net.irisshaders.iris.api.v0.IrisApi"), config = Class.forName("net.irisshaders.iris.api.v0.IrisApiConfig");
        Object settings = api.getMethod("getConfig").invoke(api.getMethod("getInstance").invoke(null));
        Method enabled = config.getMethod("areShadersEnabled"), set = config.getMethod("setShadersEnabledAndApply", boolean.class);
        return new ShaderHold.Switch() {
            @Override
            public boolean enabled() {
                return (Boolean) call(enabled);
            }

            @Override
            public void set(boolean on) {
                call(set, on);
            }

            private Object call(Method method, Object... args) {
                try {
                    return method.invoke(settings, args);
                } catch (ReflectiveOperationException e) {
                    throw new IllegalStateException(e);
                }
            }
        };
    }

    private RiftShaders() {}
}
