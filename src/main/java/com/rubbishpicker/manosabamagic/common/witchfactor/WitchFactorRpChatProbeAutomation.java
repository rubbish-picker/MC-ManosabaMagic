package com.rubbishpicker.manosabamagic.common.witchfactor;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.character.CharacterRoleDisplayService;

import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class WitchFactorRpChatProbeAutomation {
    private static final String CONTROL_FILE = "rp-witch-probe-control.txt";
    private static final String DONE_FILE = "rp-witch-probe-done.txt";
    private static final GameProfile SPEAKER_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000b101"), "RpProbeSpeaker");
    private static final GameProfile LISTENER_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000b102"), "RpProbeListener");

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean completed;
    private static volatile Thread workerThread;

    private WitchFactorRpChatProbeAutomation() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        startWorker(event.getServer());
    }

    private static void startWorker(MinecraftServer server) {
        Thread existing = workerThread;
        if (existing != null && existing.isAlive()) {
            return;
        }
        Path serverRoot = getServerRoot(server);
        Thread worker = new Thread(() -> {
            ManosabaMagic.LOGGER.info("[RpWitchProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[RpWitchProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-rp-witch-probe");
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
            ManosabaMagic.LOGGER.info("[RpWitchProbe] phase '{}' started", phase);
        }
        if (completed || server.getTickCount() - startedAtTick < 20) {
            return;
        }

        ProbeResult result = runProbe(server.overworld());
        writeDone(serverRoot, result);
        completed = true;
        if (server instanceof DedicatedServer) {
            server.halt(false);
        }
    }

    private static ProbeResult runProbe(ServerLevel level) {
        WitchFactorRpChatService.clearForAutomation();
        FakePlayer speaker = FakePlayerFactory.get(level, SPEAKER_PROFILE);
        FakePlayer listener = FakePlayerFactory.get(level, LISTENER_PROFILE);
        speaker.setGameMode(GameType.SURVIVAL);
        listener.setGameMode(GameType.SURVIVAL);
        speaker.addTag(RegisterService.CharacterTag.SHELLY.getTagName());
        listener.addTag(RegisterService.CharacterTag.HANNA.getTagName());
        speaker.moveTo(0.5D, level.getMinBuildHeight() + 4.0D, 0.5D, 0.0F, 0.0F);
        listener.moveTo(0.5D, level.getMinBuildHeight() + 4.0D, 2.5D, 0.0F, 0.0F);
        WitchFactorScoreboard.setScore(listener, 10);

        for (int i = 0; i < 20; i++) {
            recordProbeLine(speaker, listener, "我不会抛下你，汉娜。" + i);
        }
        int listenerUnsettled = WitchFactorRpChatService.unsettledCountForAutomation(listener.getUUID());
        int speakerUnsettled = WitchFactorRpChatService.unsettledCountForAutomation(speaker.getUUID());
        var high = WitchFactorRpChatService.applySyntheticReviewForAutomation(listener, 5, 0.92D);

        for (int i = 0; i < 20; i++) {
            recordProbeLine(speaker, listener, "只是普通闲聊。" + i);
        }
        int beforeLow = WitchFactorScoreboard.getScore(listener);
        WitchFactorRpChatService.ProbePayloadShape payloadShape =
                WitchFactorRpChatService.payloadShapeForAutomation(listener);
        var low = WitchFactorRpChatService.applySyntheticReviewForAutomation(listener, 8, 0.10D);
        int afterLow = WitchFactorScoreboard.getScore(listener);

        speaker.removeTag(RegisterService.CharacterTag.SHELLY.getTagName());
        listener.removeTag(RegisterService.CharacterTag.HANNA.getTagName());
        return new ProbeResult(
                listenerUnsettled == 20,
                speakerUnsettled == 20,
                high.changed() && high.beforeScore() == 10 && high.afterScore() == 15 && high.remainingUnsettled() == 0,
                beforeLow == afterLow && !low.changed() && low.remainingUnsettled() == 0,
                payloadShape.contextMessages() == 40
                        && payloadShape.newMessages() == 20
                        && payloadShape.contextOnlyMessages() == 20
                        && payloadShape.settlementMessageIds() == 20,
                payloadShape.hasStructuredSceneFields(),
                payloadShape.hasConversationTranscript(),
                payloadShape.hasSafeReviewRequestLog(),
                payloadShape.hasCorrelatedReviewDiagnostics(),
                payloadShape.hasCorrelatedReviewErrorDiagnostics());
    }

    private static void recordProbeLine(FakePlayer speaker, FakePlayer listener, String text) {
        var delivery = new CharacterRoleDisplayService.DistanceChatDelivery(
                RegisterService.CharacterTag.SHELLY,
                Component.literal("橘雪莉"),
                List.of(
                        new CharacterRoleDisplayService.HeardChat(listener, text),
                        new CharacterRoleDisplayService.HeardChat(speaker, text)));
        WitchFactorRpChatService.recordChat(speaker, RegisterService.CharacterTag.SHELLY, text, delivery);
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "listener_unsettled_twenty=" + result.listenerUnsettledTwenty() + System.lineSeparator()
                + "speaker_counts_as_listener=" + result.speakerCountsAsListener() + System.lineSeparator()
                + "high_confidence_applies_and_clears=" + result.highConfidenceAppliesAndClears()
                + System.lineSeparator()
                + "low_confidence_clears_without_delta=" + result.lowConfidenceClearsWithoutDelta()
                + System.lineSeparator()
                + "payload_separates_history_and_new=" + result.payloadSeparatesHistoryAndNew()
                + System.lineSeparator()
                + "payload_keeps_scene_snapshot=" + result.payloadKeepsSceneSnapshot()
                + System.lineSeparator()
                + "payload_keeps_conversation_transcript=" + result.payloadKeepsConversationTranscript()
                + System.lineSeparator()
                + "payload_keeps_safe_request_log=" + result.payloadKeepsSafeRequestLog()
                + System.lineSeparator()
                + "payload_correlates_request_and_settlement=" + result.payloadCorrelatesRequestAndSettlement()
                + System.lineSeparator()
                + "payload_correlates_request_and_error=" + result.payloadCorrelatesRequestAndError()
                + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[RpWitchProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[RpWitchProbe] failed to write done file", t);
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

    private record ProbeResult(boolean listenerUnsettledTwenty, boolean speakerCountsAsListener,
            boolean highConfidenceAppliesAndClears, boolean lowConfidenceClearsWithoutDelta,
            boolean payloadSeparatesHistoryAndNew, boolean payloadKeepsSceneSnapshot,
            boolean payloadKeepsConversationTranscript, boolean payloadKeepsSafeRequestLog,
            boolean payloadCorrelatesRequestAndSettlement, boolean payloadCorrelatesRequestAndError) {
    }
}
