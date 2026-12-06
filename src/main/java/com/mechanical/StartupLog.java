package com.mechanical;

import java.util.Arrays;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicInteger;
import java.util.stream.Collectors;

import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.level.ChunkEvent;
import net.neoforged.neoforge.event.server.ServerAboutToStartEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppedEvent;

/** A line every 15 s while the world starts, so a slow start can be told from a hung one. */
@EventBusSubscriber(modid = Mechanical.MODID)
public final class StartupLog {
    private static final AtomicInteger chunks = new AtomicInteger();
    private static volatile Thread reporter;

    private StartupLog() {}

    @SubscribeEvent
    static void onAboutToStart(ServerAboutToStartEvent event) {
        chunks.set(0);
        long start = System.nanoTime();
        reporter = Thread.ofPlatform().daemon().name("Jackt startup log").start(() -> {
            int before = 0;
            try {
                while (true) {
                    Thread.sleep(15_000);
                    long seconds = (System.nanoTime() - start) / 1_000_000_000;
                    int now = chunks.get();
                    Mechanical.LOGGER.info("Starting the world: {} min {} s, {} chunks done (+{}), busy in: {}",
                            seconds / 60, seconds % 60, now, now - before, busyIn());
                    before = now;
                }
            } catch (InterruptedException stop) {
                // the world is up
            }
        });
    }

    /** The innermost mod method of every thread that is in mod code; world gen runs on workers, not the server thread. */
    private static String busyIn() {
        String frames = Thread.getAllStackTraces().entrySet().stream()
                .filter(e -> e.getKey() != Thread.currentThread())
                .map(Map.Entry::getValue)
                .map(stack -> Arrays.stream(stack).filter(f -> f.getClassName().startsWith("com.mechanical.")).findFirst()
                        .map(f -> f.getClassName().substring(f.getClassName().lastIndexOf('.') + 1) + "." + f.getMethodName())
                        .orElse(null))
                .filter(Objects::nonNull)
                .collect(Collectors.groupingBy(f -> f, Collectors.counting()))
                .entrySet().stream().map(e -> e.getKey() + " x" + e.getValue()).sorted().collect(Collectors.joining(", "));
        return frames.isEmpty() ? "vanilla or other mods" : frames;
    }

    // HIGHEST: another mod's listener throwing must not stop the count
    @SubscribeEvent(priority = EventPriority.HIGHEST)
    static void onChunk(ChunkEvent.Load event) {
        if (reporter != null && !event.getLevel().isClientSide()) chunks.incrementAndGet();
    }

    @SubscribeEvent
    static void onStarted(ServerStartedEvent event) {
        stop();
    }

    @SubscribeEvent
    static void onStopped(ServerStoppedEvent event) {
        stop();
    }

    private static void stop() {
        if (reporter != null) reporter.interrupt();
        reporter = null;
    }
}
