package com.rubbishpicker.manosabamagic.hiro;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class HiroFullFlowAutomation {
    private static final String CONTROL_FILE = "hiro-full-flow-control.txt";
    private static final String DONE_FILE = "hiro-full-flow-done.txt";
    private static final List<String> EXPECTED_PLAYERS = List.of("DevClient1", "DevClient2");

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean preparedPlayers;
    private static boolean snapshotOneCreated;
    private static boolean snapshotTwoCreated;
    private static boolean rollbackRequested;
    private static boolean verifiedRejoin;
    private static volatile Thread workerThread;

    private HiroFullFlowAutomation() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        startWorker(event.getServer());
    }

    public static void startWorker(MinecraftServer server) {
        if (server == null) {
            return;
        }
        Thread existing = workerThread;
        if (existing != null && existing.isAlive()) {
            return;
        }

        Path serverRoot = getServerRoot(server);
        Thread worker = new Thread(() -> {
            ManosabaMagic.LOGGER.info("Hiro full-flow automation worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("Hiro full-flow automation worker tick failed", t);
                    try {
                        Thread.sleep(1000L);
                    } catch (InterruptedException interrupted) {
                        Thread.currentThread().interrupt();
                        return;
                    }
                }
            }
        }, "manosabamagic-hiro-full-flow");
        worker.setDaemon(true);
        workerThread = worker;
        worker.start();
    }

    public static void tick(MinecraftServer server) {
        if (server == null || server.isStopped()) {
            return;
        }

        Path serverRoot = getServerRoot(server);
        Path control = serverRoot.resolve(CONTROL_FILE);
        if (!Files.isRegularFile(control)) {
            resetIfInactive();
            return;
        }

        String phase = readPhase(control);
        if (!"start".equals(phase) && !"verify".equals(phase)) {
            return;
        }

        if (!phase.equals(activePhase)) {
            activePhase = phase;
            startedAtTick = server.getTickCount();
            preparedPlayers = false;
            snapshotOneCreated = false;
            snapshotTwoCreated = false;
            rollbackRequested = false;
            verifiedRejoin = false;
            ManosabaMagic.LOGGER.info("Hiro full-flow automation phase '{}' started", phase);
        }

        if ("start".equals(phase)) {
            runStartPhase(server);
        } else {
            runVerifyPhase(server, serverRoot);
        }
    }

    private static void runStartPhase(MinecraftServer server) {
        if (rollbackRequested || !expectedPlayersOnline(server)) {
            return;
        }

        int elapsed = server.getTickCount() - startedAtTick;
        if (!preparedPlayers) {
            for (ServerPlayer player : server.getPlayerList().getPlayers()) {
                RegisterService.applyCharacterTag(player, RegisterService.CharacterTag.HIRO);
                WitchFactorScoreboard.setScore(player, WitchFactorScoreboard.MAX_SCORE);
            }
            preparedPlayers = true;
            ManosabaMagic.LOGGER.info("Hiro full-flow automation prepared {} player(s) as Hiro",
                    server.getPlayerList().getPlayerCount());
        }

        if (!snapshotOneCreated && elapsed >= 20) {
            HiroTimelineService.createManualSnapshot(server, "full-flow-before-branch");
            snapshotOneCreated = true;
            return;
        }

        if (!snapshotTwoCreated && elapsed >= 60) {
            HiroTimelineService.createManualSnapshot(server, "full-flow-current-head");
            snapshotTwoCreated = true;
            return;
        }

        if (snapshotTwoCreated && elapsed >= 100) {
            rollbackRequested = HiroTimelineService.requestTimelineRollback(server, "full-flow-automation");
            ManosabaMagic.LOGGER.info("Hiro full-flow automation rollback requested={}", rollbackRequested);
        }
    }

    private static void runVerifyPhase(MinecraftServer server, Path serverRoot) {
        if (verifiedRejoin || !expectedPlayersOnline(server)) {
            return;
        }

        verifiedRejoin = true;
        Path done = serverRoot.resolve(DONE_FILE);
        try {
            Files.writeString(done, "rejoined", StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("Hiro full-flow automation verified rejoin; wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("Failed to write Hiro full-flow done file", t);
        }

        if (server instanceof DedicatedServer) {
            server.halt(false);
        }
    }

    private static boolean expectedPlayersOnline(MinecraftServer server) {
        for (String expected : EXPECTED_PLAYERS) {
            if (server.getPlayerList().getPlayerByName(expected) == null) {
                return false;
            }
        }
        return true;
    }

    private static Path getServerRoot(MinecraftServer server) {
        Path worldRoot = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        Path parent = worldRoot.getParent();
        return parent != null ? parent : worldRoot;
    }

    private static String readPhase(Path control) {
        try {
            return Files.readString(control, StandardCharsets.UTF_8).trim();
        } catch (Throwable t) {
            return "";
        }
    }

    private static void resetIfInactive() {
        activePhase = "";
        startedAtTick = -1;
        preparedPlayers = false;
        snapshotOneCreated = false;
        snapshotTwoCreated = false;
        rollbackRequested = false;
        verifiedRejoin = false;
    }
}
