package com.rubbishpicker.manosabamagic.hiro;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class HiroWitchFactorProbeAutomation {
    private static final String CONTROL_FILE = "hiro-witchfactor-probe-control.txt";
    private static final String DONE_FILE = "hiro-witchfactor-probe-done.txt";
    private static final GameProfile NORMAL_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000f101"), "HiroWitchNormal");
    private static final GameProfile SUICIDE_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000f102"), "HiroWitchSuicide");
    private static final GameProfile OTHER_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000f103"), "HiroWitchOther");

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean completed;
    private static volatile Thread workerThread;

    private HiroWitchFactorProbeAutomation() {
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
            ManosabaMagic.LOGGER.info("[HiroWitchFactorProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[HiroWitchFactorProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-hiro-witchfactor-probe");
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
            ManosabaMagic.LOGGER.info("[HiroWitchFactorProbe] phase '{}' started", phase);
        }
        if (completed || server.getTickCount() - startedAtTick < 20) {
            return;
        }

        ProbeResult result = runProbe(server);
        writeDone(serverRoot, result);
        completed = true;
        if (server instanceof DedicatedServer) {
            server.halt(false);
        }
    }

    private static ProbeResult runProbe(MinecraftServer server) {
        ServerLevel level = server.overworld();
        FakePlayer normal = FakePlayerFactory.get(level, NORMAL_PROFILE);
        FakePlayer suicide = FakePlayerFactory.get(level, SUICIDE_PROFILE);
        FakePlayer other = FakePlayerFactory.get(level, OTHER_PROFILE);

        WitchFactorScoreboard.ensureObjective(server);
        WitchFactorScoreboard.setScore(normal, 40);
        WitchFactorScoreboard.setScore(suicide, 40);

        List<HiroTimelineService.WitchFactorCarryover> normalCarryovers = HiroTimelineService
                .createWitchFactorCarryovers(normal, false);
        List<HiroTimelineService.WitchFactorCarryover> suicideCarryovers = HiroTimelineService
                .createWitchFactorCarryovers(suicide, true);

        Path probeRoot = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize()
                .resolve("manosaba_timeline")
                .resolve("hiro_witchfactor_probe");
        Path normalBranch = probeRoot.resolve("normal_branch");
        Path suicideBranch = probeRoot.resolve("suicide_branch");

        HiroTimelineService.applyWitchFactorCarryoversToBranch(normalBranch, normalCarryovers);
        HiroTimelineService.applyWitchFactorCarryoversToBranch(suicideBranch, suicideCarryovers);

        int normalTarget = normalCarryovers.isEmpty() ? WitchFactorScoreboard.getScore(normal)
                : normalCarryovers.get(0).targetScore();
        int suicideTarget = suicideCarryovers.isEmpty() ? WitchFactorScoreboard.getScore(suicide)
                : suicideCarryovers.get(0).targetScore();

        int normalBranchScore = readBranchScore(normalBranch, normal.getScoreboardName());
        int suicideBranchScore = readBranchScore(suicideBranch, suicide.getScoreboardName());

        boolean genericKillSelf = HiroTimelineService.isSelfCausedDeath(normal, level.damageSources().genericKill());
        boolean fallSelf = HiroTimelineService.isSelfCausedDeath(normal, level.damageSources().fall());
        normal.setLastHurtByPlayer(other);
        boolean fallWithKillCreditSelf = HiroTimelineService.isSelfCausedDeath(normal, level.damageSources().fall());
        boolean otherPlayerAttackSelf = HiroTimelineService.isSelfCausedDeath(normal,
                level.damageSources().playerAttack(other));

        return new ProbeResult(normalTarget, suicideTarget, normalBranchScore, suicideBranchScore, genericKillSelf,
                fallSelf, fallWithKillCreditSelf, otherPlayerAttackSelf);
    }

    private static int readBranchScore(Path branch, String playerName) {
        Path scoreboardPath = branch.resolve("data").resolve("scoreboard.dat");
        try {
            CompoundTag root = NbtIo.readCompressed(scoreboardPath, NbtAccounter.unlimitedHeap());
            CompoundTag data = root.contains("data", Tag.TAG_COMPOUND) ? root.getCompound("data") : root;
            ListTag scores = data.getList("PlayerScores", Tag.TAG_COMPOUND);
            for (int i = 0; i < scores.size(); i++) {
                CompoundTag entry = scores.getCompound(i);
                if (playerName.equals(entry.getString("Name"))
                        && WitchFactorScoreboard.OBJECTIVE_NAME.equals(entry.getString("Objective"))) {
                    return entry.getInt("Score");
                }
            }
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[HiroWitchFactorProbe] failed to read branch score", t);
        }
        return -1;
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "normal_target=" + result.normalTarget() + System.lineSeparator()
                + "suicide_target=" + result.suicideTarget() + System.lineSeparator()
                + "normal_branch_score=" + result.normalBranchScore() + System.lineSeparator()
                + "suicide_branch_score=" + result.suicideBranchScore() + System.lineSeparator()
                + "generic_kill_self=" + result.genericKillSelf() + System.lineSeparator()
                + "fall_self=" + result.fallSelf() + System.lineSeparator()
                + "fall_with_kill_credit_self=" + result.fallWithKillCreditSelf() + System.lineSeparator()
                + "other_player_attack_self=" + result.otherPlayerAttackSelf() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[HiroWitchFactorProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[HiroWitchFactorProbe] failed to write done file", t);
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

    private record ProbeResult(int normalTarget, int suicideTarget, int normalBranchScore, int suicideBranchScore,
            boolean genericKillSelf, boolean fallSelf, boolean fallWithKillCreditSelf, boolean otherPlayerAttackSelf) {
    }
}
