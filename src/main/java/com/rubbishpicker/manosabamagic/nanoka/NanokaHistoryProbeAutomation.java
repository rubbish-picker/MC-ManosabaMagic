package com.rubbishpicker.manosabamagic.nanoka;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.worldgit.WorldGitService;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class NanokaHistoryProbeAutomation {
    private static final String CONTROL_FILE = "nanoka-history-probe-control.txt";
    private static final String DONE_FILE = "nanoka-history-probe-done.txt";
    private static final BlockPos PROBE_POS = new BlockPos(411, 81, 411);

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean cleanCommitted;
    private static boolean stoneCommitted;
    private static boolean goldCommitted;
    private static boolean airCommitted;
    private static boolean completed;
    private static volatile Thread workerThread;

    private NanokaHistoryProbeAutomation() {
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
            ManosabaMagic.LOGGER.info("[NanokaHistoryProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[NanokaHistoryProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-nanoka-history-probe");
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
            cleanCommitted = false;
            stoneCommitted = false;
            goldCommitted = false;
            airCommitted = false;
            completed = false;
            WorldGitService.setCurrentCommitId(server, "");
            setBlock(server.overworld(), Blocks.AIR.defaultBlockState());
            ManosabaMagic.LOGGER.info("[NanokaHistoryProbe] phase '{}' started", phase);
        }
        if (completed) {
            return;
        }
        int elapsed = server.getTickCount() - startedAtTick;
        ServerLevel level = server.overworld();
        if (!cleanCommitted && elapsed >= 20) {
            WorldGitService.createManualCommit(server, "nanoka-history-probe-clean");
            cleanCommitted = true;
            return;
        }
        if (cleanCommitted && !stoneCommitted && elapsed >= 45) {
            setBlock(level, Blocks.STONE.defaultBlockState());
            WorldGitService.createManualCommit(server, "nanoka-history-probe-stone");
            stoneCommitted = true;
            return;
        }
        if (stoneCommitted && !goldCommitted && elapsed >= 70) {
            setBlock(level, Blocks.GOLD_BLOCK.defaultBlockState());
            WorldGitService.createManualCommit(server, "nanoka-history-probe-gold");
            goldCommitted = true;
            return;
        }
        if (goldCommitted && !airCommitted && elapsed >= 95) {
            setBlock(level, Blocks.AIR.defaultBlockState());
            WorldGitService.createManualCommit(server, "nanoka-history-probe-air");
            airCommitted = true;
            return;
        }
        if (airCommitted && elapsed >= 120) {
            ProbeResult result = runProbe(server);
            writeDone(serverRoot, result);
            completed = true;
            if (server instanceof DedicatedServer) {
                server.halt(false);
            }
        }
    }

    private static ProbeResult runProbe(MinecraftServer server) {
        WorldGitService.HistoryResult history = WorldGitService.collectRecentHistory(
                server,
                server.overworld().dimension().location(),
                PROBE_POS,
                0,
                5,
                16);
        boolean success = history.success();
        boolean hasThreeFrames = history.frames().size() >= 3;
        boolean added = hasKindAt(history, history.frames().size() - 3, WorldGitService.DiffKind.ADDED);
        boolean modified = hasKindAt(history, history.frames().size() - 2, WorldGitService.DiffKind.MODIFIED);
        boolean removed = hasKindAt(history, history.frames().size() - 1, WorldGitService.DiffKind.REMOVED);
        boolean chronological = hasThreeFrames && added && modified && removed;
        boolean scoped = history.frames().stream()
                .flatMap(frame -> frame.entries().stream())
                .allMatch(entry -> entry.key().pos().equals(PROBE_POS));
        return new ProbeResult(success, hasThreeFrames, chronological, added, modified, removed, scoped,
                history.truncated());
    }

    private static boolean hasKindAt(WorldGitService.HistoryResult history, int frameIndex,
            WorldGitService.DiffKind kind) {
        if (frameIndex < 0 || frameIndex >= history.frames().size()) {
            return false;
        }
        return history.frames().get(frameIndex).entries().stream()
                .anyMatch(entry -> entry.kind() == kind && entry.key().pos().equals(PROBE_POS));
    }

    private static void setBlock(ServerLevel level, BlockState state) {
        level.setBlock(PROBE_POS, state, 3);
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "success=" + result.success() + System.lineSeparator()
                + "has_three_frames=" + result.hasThreeFrames() + System.lineSeparator()
                + "chronological=" + result.chronological() + System.lineSeparator()
                + "added=" + result.added() + System.lineSeparator()
                + "modified=" + result.modified() + System.lineSeparator()
                + "removed=" + result.removed() + System.lineSeparator()
                + "scoped=" + result.scoped() + System.lineSeparator()
                + "not_truncated=" + !result.truncated() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[NanokaHistoryProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[NanokaHistoryProbe] failed to write done file", t);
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
        cleanCommitted = false;
        stoneCommitted = false;
        goldCommitted = false;
        airCommitted = false;
        completed = false;
    }

    private static void sleepQuietly(long millis) {
        try {
            Thread.sleep(millis);
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
        }
    }

    private record ProbeResult(boolean success, boolean hasThreeFrames, boolean chronological, boolean added,
            boolean modified, boolean removed, boolean scoped, boolean truncated) {
    }
}
