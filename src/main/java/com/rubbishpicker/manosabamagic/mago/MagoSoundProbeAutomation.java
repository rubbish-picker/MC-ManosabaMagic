package com.rubbishpicker.manosabamagic.mago;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.mago.model.MagoSoundEntry;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class MagoSoundProbeAutomation {
    private static final String CONTROL_FILE = "mago-sound-probe-control.txt";
    private static final String DONE_FILE = "mago-sound-probe-done.txt";
    private static final String OBSERVED_SOUND = "minecraft:block.note_block.bell";
    private static final String UNOBSERVED_SOUND = "manosabamagic:probe_unobserved_sound";
    private static final String HIRO_VOICE = "voice:HIRO";
    private static final GameProfile REGULAR_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000b001"), "MagoProbeRegular");
    private static final GameProfile WITCH_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000b002"), "MagoProbeWitch");

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean completed;
    private static volatile Thread workerThread;

    private MagoSoundProbeAutomation() {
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
            ManosabaMagic.LOGGER.info("[MagoSoundProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[MagoSoundProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-mago-sound-probe");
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
            ManosabaMagic.LOGGER.info("[MagoSoundProbe] phase '{}' started", phase);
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
        FakePlayer regular = FakePlayerFactory.get(level, REGULAR_PROFILE);
        FakePlayer witch = FakePlayerFactory.get(level, WITCH_PROFILE);
        prepareProbePlayers(level.getServer(), regular, witch);

        MagoSoundService.clearObservedSoundsForAutomation();
        MagoSoundService.clearProfileForAutomation(regular);
        MagoSoundService.clearProfileForAutomation(witch);
        MagoSoundService.recordObservedSoundForAutomation(OBSERVED_SOUND);

        List<MagoSoundEntry> regularInitial = MagoSoundService.buildEntriesForAutomation(regular);
        List<MagoSoundEntry> witchInitial = MagoSoundService.buildEntriesForAutomation(witch);

        boolean regularSeesObserved = containsSound(regularInitial, OBSERVED_SOUND);
        boolean regularSeesHiroVoice = containsSound(regularInitial, HIRO_VOICE);
        boolean witchSeesObserved = containsSound(witchInitial, OBSERVED_SOUND);
        boolean witchSeesHiroVoice = containsSound(witchInitial, HIRO_VOICE);
        boolean witchSeesUnobservedSound = containsSound(witchInitial, UNOBSERVED_SOUND);

        MagoSoundService.toggleFavorite(regular, OBSERVED_SOUND);
        List<MagoSoundEntry> regularAfterToggle = MagoSoundService.buildEntriesForAutomation(regular);
        MagoSoundEntry regularObservedAfterToggle = findSound(regularAfterToggle, OBSERVED_SOUND);
        boolean regularCandidateAddedAfterToggle = regularObservedAfterToggle != null;
        boolean regularCandidateFavoriteAfterToggle = regularObservedAfterToggle != null
                && regularObservedAfterToggle.favorite();

        MagoSoundService.toggleFavorite(witch, OBSERVED_SOUND);
        MagoSoundService.toggleBlocked(witch, OBSERVED_SOUND);
        MagoSoundService.setSelected(witch, HIRO_VOICE);
        MagoSoundService.toggleVoiceMimic(witch);
        List<MagoSoundEntry> witchAfterOps = MagoSoundService.buildEntriesForAutomation(witch);
        MagoSoundEntry observedAfterOps = findSound(witchAfterOps, OBSERVED_SOUND);
        MagoSoundEntry hiroAfterOps = findSound(witchAfterOps, HIRO_VOICE);
        boolean witchObservedFavorite = observedAfterOps != null && observedAfterOps.favorite();
        boolean witchObservedBlocked = observedAfterOps != null && observedAfterOps.blocked();
        boolean witchHiroSelected = hiroAfterOps != null && hiroAfterOps.selected();
        boolean witchMimicHiro = MagoSoundService.resolveMimicVoiceTag(witch) == RegisterService.CharacterTag.HIRO;

        WitchFactorScoreboard.setScore(witch, 0);
        List<MagoSoundEntry> witchAfterLowerStage = MagoSoundService.buildEntriesForAutomation(witch);
        boolean witchVoiceWrittenAfterSelect = containsSound(witchAfterLowerStage, HIRO_VOICE);
        boolean witchObservedWrittenAfterOps = containsSound(witchAfterLowerStage, OBSERVED_SOUND);

        return new ProbeResult(regularSeesObserved, regularSeesHiroVoice, witchSeesObserved, witchSeesHiroVoice,
                witchSeesUnobservedSound, regularCandidateAddedAfterToggle, regularCandidateFavoriteAfterToggle,
                witchObservedFavorite, witchObservedBlocked, witchHiroSelected, witchMimicHiro,
                witchVoiceWrittenAfterSelect, witchObservedWrittenAfterOps);
    }

    private static void prepareProbePlayers(MinecraftServer server, FakePlayer regular, FakePlayer witch) {
        RegisterService.applyCharacterTag(regular, RegisterService.CharacterTag.MAGO);
        RegisterService.applyCharacterTag(witch, RegisterService.CharacterTag.MAGO);
        WitchFactorScoreboard.ensureObjective(server);
        WitchFactorScoreboard.setScore(regular, 0);
        WitchFactorScoreboard.setScore(witch, WitchFactorScoreboard.MAX_SCORE);
    }

    private static boolean containsSound(List<MagoSoundEntry> entries, String soundId) {
        return findSound(entries, soundId) != null;
    }

    private static MagoSoundEntry findSound(List<MagoSoundEntry> entries, String soundId) {
        for (MagoSoundEntry entry : entries) {
            if (entry.soundId().equals(soundId)) {
                return entry;
            }
        }
        return null;
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "regular_sees_observed=" + result.regularSeesObserved() + System.lineSeparator()
                + "regular_sees_hiro_voice=" + result.regularSeesHiroVoice() + System.lineSeparator()
                + "witch_sees_observed=" + result.witchSeesObserved() + System.lineSeparator()
                + "witch_sees_hiro_voice=" + result.witchSeesHiroVoice() + System.lineSeparator()
                + "witch_sees_unobserved_sound=" + result.witchSeesUnobservedSound() + System.lineSeparator()
                + "regular_candidate_added_after_toggle=" + result.regularCandidateAddedAfterToggle()
                + System.lineSeparator()
                + "regular_candidate_favorite_after_toggle=" + result.regularCandidateFavoriteAfterToggle()
                + System.lineSeparator()
                + "witch_observed_favorite=" + result.witchObservedFavorite() + System.lineSeparator()
                + "witch_observed_blocked=" + result.witchObservedBlocked() + System.lineSeparator()
                + "witch_hiro_selected=" + result.witchHiroSelected() + System.lineSeparator()
                + "witch_mimic_hiro=" + result.witchMimicHiro() + System.lineSeparator()
                + "witch_voice_written_after_select=" + result.witchVoiceWrittenAfterSelect() + System.lineSeparator()
                + "witch_observed_written_after_ops=" + result.witchObservedWrittenAfterOps() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[MagoSoundProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[MagoSoundProbe] failed to write done file", t);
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

    private record ProbeResult(boolean regularSeesObserved, boolean regularSeesHiroVoice, boolean witchSeesObserved,
            boolean witchSeesHiroVoice, boolean witchSeesUnobservedSound, boolean regularCandidateAddedAfterToggle,
            boolean regularCandidateFavoriteAfterToggle, boolean witchObservedFavorite, boolean witchObservedBlocked,
            boolean witchHiroSelected, boolean witchMimicHiro, boolean witchVoiceWrittenAfterSelect,
            boolean witchObservedWrittenAfterOps) {
    }
}
