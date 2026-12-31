package com.rubbishpicker.manosabamagic.noa;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class NoaPaintingHallucinationProbeAutomation {
    private static final String CONTROL_FILE = "noa-painting-hallucination-probe-control.txt";
    private static final String DONE_FILE = "noa-painting-hallucination-probe-done.txt";
    private static final ResourceLocation MOTIVE_A = ResourceLocation.fromNamespaceAndPath(
            "immersive_paintings", "probe_noa_a");
    private static final ResourceLocation MOTIVE_B = ResourceLocation.fromNamespaceAndPath(
            "immersive_paintings", "probe_noa_b");
    private static final ResourceLocation OTHER_MOTIVE = ResourceLocation.fromNamespaceAndPath(
            "immersive_paintings", "probe_other");
    private static final GameProfile WITCH_NOA_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000e001"), "NoaProbeWitch");
    private static final GameProfile REGULAR_NOA_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000e002"), "NoaProbeRegular");
    private static final GameProfile TARGET_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000e003"), "NoaProbeTarget");

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean completed;
    private static volatile Thread workerThread;

    private NoaPaintingHallucinationProbeAutomation() {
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
            ManosabaMagic.LOGGER.info("[NoaPaintingProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[NoaPaintingProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-noa-painting-probe");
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
            ManosabaMagic.LOGGER.info("[NoaPaintingProbe] phase '{}' started", phase);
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
        FakePlayer witchNoa = FakePlayerFactory.get(level, WITCH_NOA_PROFILE);
        FakePlayer regularNoa = FakePlayerFactory.get(level, REGULAR_NOA_PROFILE);
        FakePlayer target = FakePlayerFactory.get(level, TARGET_PROFILE);

        NoaPaintingHallucinationService.clearAllForAutomation();
        preparePlayers(server, witchNoa, regularNoa, target);
        NoaPaintingMemoryRegistry.recordRegisteredPainting(witchNoa.getUUID(), MOTIVE_A);
        NoaPaintingMemoryRegistry.recordRegisteredPainting(witchNoa.getUUID(), MOTIVE_B);
        NoaPaintingMemoryRegistry.recordRegisteredPainting(regularNoa.getUUID(), OTHER_MOTIVE);

        boolean witchEligible = NoaPaintingHallucinationService.isEligibleCaster(witchNoa);
        boolean regularEligible = NoaPaintingHallucinationService.isEligibleCaster(regularNoa);

        NoaPaintingHallucinationService.Selection first =
                NoaPaintingHallucinationService.cycleSelectionForAutomation(witchNoa, 1);
        NoaPaintingHallucinationService.Selection second =
                NoaPaintingHallucinationService.cycleSelectionForAutomation(witchNoa, 1);
        NoaPaintingHallucinationService.Selection wrapped =
                NoaPaintingHallucinationService.cycleSelectionForAutomation(witchNoa, 1);

        boolean selectionTotal = first.total() == 2 && second.total() == 2 && wrapped.total() == 2;
        boolean cyclesOwnPaintings = MOTIVE_A.equals(first.motive())
                && MOTIVE_B.equals(second.motive())
                && MOTIVE_A.equals(wrapped.motive());
        boolean excludesOtherOwner = !OTHER_MOTIVE.equals(first.motive()) && !OTHER_MOTIVE.equals(second.motive())
                && !OTHER_MOTIVE.equals(wrapped.motive());

        NoaPaintingHallucinationService.HallucinationCastResult cast =
                NoaPaintingHallucinationService.castForAutomation(witchNoa, target);
        NoaPaintingHallucinationService.HallucinationCastResult regularCast =
                NoaPaintingHallucinationService.castForAutomation(regularNoa, target);

        return new ProbeResult(witchEligible, !regularEligible, selectionTotal, cyclesOwnPaintings,
                excludesOtherOwner, cast.cast(), MOTIVE_A.equals(cast.motive()), !regularCast.cast());
    }

    private static void preparePlayers(MinecraftServer server, FakePlayer witchNoa, FakePlayer regularNoa,
            FakePlayer target) {
        RegisterService.applyCharacterTag(witchNoa, RegisterService.CharacterTag.NOA);
        RegisterService.applyCharacterTag(regularNoa, RegisterService.CharacterTag.NOA);
        RegisterService.applyCharacterTag(target, RegisterService.CharacterTag.HIRO);
        WitchFactorScoreboard.ensureObjective(server);
        WitchFactorScoreboard.setScore(witchNoa, WitchFactorScoreboard.MAX_SCORE);
        WitchFactorScoreboard.setScore(regularNoa, 0);
        WitchFactorScoreboard.setScore(target, 0);
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "witch_eligible=" + result.witchEligible() + System.lineSeparator()
                + "regular_rejected=" + result.regularRejected() + System.lineSeparator()
                + "selection_total=" + result.selectionTotal() + System.lineSeparator()
                + "cycles_own_paintings=" + result.cyclesOwnPaintings() + System.lineSeparator()
                + "excludes_other_owner=" + result.excludesOtherOwner() + System.lineSeparator()
                + "cast_success=" + result.castSuccess() + System.lineSeparator()
                + "cast_motive_matches=" + result.castMotiveMatches() + System.lineSeparator()
                + "regular_cast_rejected=" + result.regularCastRejected() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[NoaPaintingProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[NoaPaintingProbe] failed to write done file", t);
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

    private record ProbeResult(boolean witchEligible, boolean regularRejected, boolean selectionTotal,
            boolean cyclesOwnPaintings, boolean excludesOtherOwner, boolean castSuccess, boolean castMotiveMatches,
            boolean regularCastRejected) {
    }
}
