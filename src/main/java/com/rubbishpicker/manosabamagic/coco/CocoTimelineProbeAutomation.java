package com.rubbishpicker.manosabamagic.coco;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.coco.network.CocoServerPayloadHandler;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.worldgit.WorldGitService;

import net.minecraft.core.BlockPos;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class CocoTimelineProbeAutomation {
    private static final String CONTROL_FILE = "coco-timeline-probe-control.txt";
    private static final String DONE_FILE = "coco-timeline-probe-done.txt";
    private static final String SELECTED_COMMIT_ID = "coco_probe_selected";
    private static final String CURRENT_COMMIT_ID = "coco_probe_current";
    private static final BlockPos ADD_POS = new BlockPos(7, 70, 7);
    private static final BlockPos REMOVE_POS = new BlockPos(8, 70, 7);
    private static final BlockPos MODIFY_POS = new BlockPos(9, 70, 7);
    private static final BlockPos FAR_POS = new BlockPos(90, 70, 90);
    private static final GameProfile REGULAR_COCO_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000c001"), "CocoProbeRegular");
    private static final GameProfile WITCH_COCO_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000c002"), "CocoProbeWitch");
    private static final GameProfile WITCH_HIRO_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000c003"), "CocoProbeHiro");

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean completed;
    private static volatile Thread workerThread;

    private CocoTimelineProbeAutomation() {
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
            ManosabaMagic.LOGGER.info("[CocoTimelineProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[CocoTimelineProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-coco-timeline-probe");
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
            ManosabaMagic.LOGGER.info("[CocoTimelineProbe] phase '{}' started", phase);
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
        FakePlayer regular = FakePlayerFactory.get(level, REGULAR_COCO_PROFILE);
        FakePlayer witch = FakePlayerFactory.get(level, WITCH_COCO_PROFILE);
        FakePlayer hiro = FakePlayerFactory.get(level, WITCH_HIRO_PROFILE);
        preparePlayers(server, regular, witch, hiro);

        WorldGitService.setCurrentCommitId(server, "");
        setBlock(level, ADD_POS, Blocks.AIR.defaultBlockState());
        setBlock(level, REMOVE_POS, Blocks.AIR.defaultBlockState());
        setBlock(level, MODIFY_POS, Blocks.AIR.defaultBlockState());
        setBlock(level, FAR_POS, Blocks.AIR.defaultBlockState());
        WorldGitService.createCommitForHiroSnapshot(server, "coco_probe_clean", "coco-probe-clean");

        setBlock(level, REMOVE_POS, Blocks.DIRT.defaultBlockState());
        setBlock(level, MODIFY_POS, Blocks.STONE.defaultBlockState());
        setBlock(level, FAR_POS, Blocks.STONE.defaultBlockState());
        String selectedCommitId = WorldGitService.createCommitForHiroSnapshot(server, SELECTED_COMMIT_ID,
                "coco-probe-selected");

        setBlock(level, ADD_POS, Blocks.GOLD_BLOCK.defaultBlockState());
        setBlock(level, REMOVE_POS, Blocks.AIR.defaultBlockState());
        setBlock(level, MODIFY_POS, Blocks.DIAMOND_BLOCK.defaultBlockState());
        setBlock(level, FAR_POS, Blocks.EMERALD_BLOCK.defaultBlockState());
        String currentCommitId = WorldGitService.createCommitForHiroSnapshot(server, CURRENT_COMMIT_ID,
                "coco-probe-current");

        WorldGitService.DiffResult diff = WorldGitService.collectDiffToCurrent(server, selectedCommitId,
                level.dimension().location(), ADD_POS, 8, 16);
        boolean hasAdded = hasKindAt(diff, ADD_POS, WorldGitService.DiffKind.ADDED);
        boolean hasRemoved = hasKindAt(diff, REMOVE_POS, WorldGitService.DiffKind.REMOVED);
        boolean hasModified = hasKindAt(diff, MODIFY_POS, WorldGitService.DiffKind.MODIFIED);
        boolean radiusExcludesFar = diff.entries().stream().noneMatch(entry -> entry.key().pos().equals(FAR_POS));

        return new ProbeResult(
                diff.success(),
                diff.entries().size(),
                hasAdded,
                hasRemoved,
                hasModified,
                radiusExcludesFar,
                currentCommitId.equals(diff.currentCommitId()),
                selectedCommitId.equals(diff.selectedCommitId()),
                CocoServerPayloadHandler.isTimelineDiffEligibleForAutomation(regular),
                CocoServerPayloadHandler.isTimelineDiffEligibleForAutomation(witch),
                CocoServerPayloadHandler.isTimelineDiffEligibleForAutomation(hiro));
    }

    private static void preparePlayers(MinecraftServer server, FakePlayer regular, FakePlayer witch, FakePlayer hiro) {
        RegisterService.applyCharacterTag(regular, RegisterService.CharacterTag.COCO);
        RegisterService.applyCharacterTag(witch, RegisterService.CharacterTag.COCO);
        RegisterService.applyCharacterTag(hiro, RegisterService.CharacterTag.HIRO);
        WitchFactorScoreboard.ensureObjective(server);
        WitchFactorScoreboard.setScore(regular, 0);
        WitchFactorScoreboard.setScore(witch, WitchFactorScoreboard.MAX_SCORE);
        WitchFactorScoreboard.setScore(hiro, WitchFactorScoreboard.MAX_SCORE);
    }

    private static void setBlock(ServerLevel level, BlockPos pos, net.minecraft.world.level.block.state.BlockState state) {
        level.setBlock(pos, state, 3);
        WorldGitService.getWorkingChangeCount(level.getServer());
    }

    private static boolean hasKindAt(WorldGitService.DiffResult diff, BlockPos pos, WorldGitService.DiffKind kind) {
        return diff.entries().stream().anyMatch(entry -> entry.key().pos().equals(pos) && entry.kind() == kind);
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "diff_success=" + result.diffSuccess() + System.lineSeparator()
                + "diff_count=" + result.diffCount() + System.lineSeparator()
                + "has_added=" + result.hasAdded() + System.lineSeparator()
                + "has_removed=" + result.hasRemoved() + System.lineSeparator()
                + "has_modified=" + result.hasModified() + System.lineSeparator()
                + "radius_excludes_far=" + result.radiusExcludesFar() + System.lineSeparator()
                + "current_id_matches=" + result.currentIdMatches() + System.lineSeparator()
                + "selected_id_matches=" + result.selectedIdMatches() + System.lineSeparator()
                + "regular_coco_eligible=" + result.regularCocoEligible() + System.lineSeparator()
                + "witch_coco_eligible=" + result.witchCocoEligible() + System.lineSeparator()
                + "witch_hiro_eligible=" + result.witchHiroEligible() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[CocoTimelineProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[CocoTimelineProbe] failed to write done file", t);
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

    private record ProbeResult(boolean diffSuccess, int diffCount, boolean hasAdded, boolean hasRemoved,
            boolean hasModified, boolean radiusExcludesFar, boolean currentIdMatches, boolean selectedIdMatches,
            boolean regularCocoEligible, boolean witchCocoEligible, boolean witchHiroEligible) {
    }
}
