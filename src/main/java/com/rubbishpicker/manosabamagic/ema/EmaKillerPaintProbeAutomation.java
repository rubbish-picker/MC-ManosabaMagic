package com.rubbishpicker.manosabamagic.ema;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.ema.EmaKillerPaintGeometry.ScreenRect;
import com.rubbishpicker.manosabamagic.ema.EmaKillerPaintGeometry.Stroke;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class EmaKillerPaintProbeAutomation {
    private static final String CONTROL_FILE = "ema-killer-paint-probe-control.txt";
    private static final String DONE_FILE = "ema-killer-paint-probe-done.txt";

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean completed;
    private static volatile Thread workerThread;

    private EmaKillerPaintProbeAutomation() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        startWorker(event.getServer());
    }

    private static void startWorker(MinecraftServer server) {
        if (server == null) {
            return;
        }
        Thread existing = workerThread;
        if (existing != null && existing.isAlive()) {
            return;
        }
        Path serverRoot = getServerRoot(server);
        Thread worker = new Thread(() -> {
            ManosabaMagic.LOGGER.info("[EmaPaintProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[EmaPaintProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-ema-paint-probe");
        worker.setDaemon(true);
        workerThread = worker;
        worker.start();
    }

    private static void tick(MinecraftServer server) {
        Path serverRoot = getServerRoot(server);
        Path control = serverRoot.resolve(CONTROL_FILE);
        if (!Files.isRegularFile(control)) {
            reset();
            return;
        }
        String phase = readPhase(control);
        if (!"start".equals(phase)) {
            return;
        }
        if (!phase.equals(activePhase)) {
            activePhase = phase;
            startedAtTick = server.getTickCount();
            completed = false;
            ManosabaMagic.LOGGER.info("[EmaPaintProbe] phase '{}' started", phase);
        }
        if (completed || server.getTickCount() - startedAtTick < 20) {
            return;
        }
        ProbeResult result = runProbe();
        writeDone(serverRoot, result);
        completed = true;
        if (server instanceof DedicatedServer) {
            server.halt(false);
        }
    }

    private static ProbeResult runProbe() {
        ScreenRect targetRect = new ScreenRect(100.0F, 80.0F, 180.0F, 230.0F);
        List<Stroke> early = EmaKillerPaintGeometry.generateStrokes(targetRect, 0.15F, 42L);
        List<Stroke> late = EmaKillerPaintGeometry.generateStrokes(targetRect, 0.90F, 42L);
        List<Stroke> lateRepeat = EmaKillerPaintGeometry.generateStrokes(targetRect, 0.90F, 42L);
        ScreenRect partial = new ScreenRect(-20.0F, 90.0F, 60.0F, 180.0F);
        ScreenRect offscreen = new ScreenRect(900.0F, 90.0F, 980.0F, 180.0F);
        ScreenRect clamped = EmaKillerPaintGeometry.clampToViewport(partial, 800.0F, 600.0F);

        boolean strokeDensityIncreases = early.size() < late.size();
        boolean alphaIncreases = !early.isEmpty() && !late.isEmpty() && early.get(0).alpha() < late.get(0).alpha();
        boolean deterministic = late.equals(lateRepeat);
        boolean partialVisible = EmaKillerPaintGeometry.intersectsViewport(partial, 800.0F, 600.0F)
                && EmaKillerPaintGeometry.hasUsableArea(clamped);
        boolean offscreenRejected = !EmaKillerPaintGeometry.intersectsViewport(offscreen, 800.0F, 600.0F);
        boolean tinyRejected = !EmaKillerPaintGeometry.hasUsableArea(new ScreenRect(4.0F, 4.0F, 5.0F, 5.0F));
        return new ProbeResult(strokeDensityIncreases, alphaIncreases, deterministic, partialVisible,
                offscreenRejected, tinyRejected);
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "stroke_density_increases=" + result.strokeDensityIncreases() + System.lineSeparator()
                + "alpha_increases=" + result.alphaIncreases() + System.lineSeparator()
                + "deterministic=" + result.deterministic() + System.lineSeparator()
                + "partial_visible=" + result.partialVisible() + System.lineSeparator()
                + "offscreen_rejected=" + result.offscreenRejected() + System.lineSeparator()
                + "tiny_rejected=" + result.tinyRejected() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[EmaPaintProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[EmaPaintProbe] failed to write done file", t);
        }
    }

    private static Path getServerRoot(MinecraftServer server) {
        Path worldRoot = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        Path parent = worldRoot.getParent();
        return parent != null ? parent : worldRoot;
    }

    private static String readPhase(Path control) {
        try {
            String text = Files.readString(control, StandardCharsets.UTF_8);
            if (!text.isEmpty() && text.charAt(0) == '\uFEFF') {
                text = text.substring(1);
            }
            return text.trim();
        } catch (Throwable t) {
            return "";
        }
    }

    private static void reset() {
        activePhase = "";
        startedAtTick = -1;
        completed = false;
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private record ProbeResult(boolean strokeDensityIncreases, boolean alphaIncreases, boolean deterministic,
            boolean partialVisible, boolean offscreenRejected, boolean tinyRejected) {
    }
}
