package com.rubbishpicker.manosabamagic.milia;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.milia.MiliaConfig.SwapMode;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class MiliaSwapProbeAutomation {
    private static final String CONTROL_FILE = "milia-swap-probe-control.txt";
    private static final String DONE_FILE = "milia-swap-probe-done.txt";
    private static final GameProfile CASTER_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000d001"), "MiliaProbeCaster");
    private static final GameProfile TARGET_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000d002"), "MiliaProbeTarget");

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean completed;
    private static volatile Thread workerThread;

    private MiliaSwapProbeAutomation() {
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
            ManosabaMagic.LOGGER.info("[MiliaSwapProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[MiliaSwapProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-milia-swap-probe");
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
            ManosabaMagic.LOGGER.info("[MiliaSwapProbe] phase '{}' started", phase);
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
        FakePlayer caster = FakePlayerFactory.get(level, CASTER_PROFILE);
        FakePlayer target = FakePlayerFactory.get(level, TARGET_PROFILE);
        prepare(caster, target);

        UUID requestId = MiliaTagSwapService.requestConsentForAutomation(caster, target);
        boolean consentCreated = requestId != null;
        boolean unchangedBeforeAccept = role(caster) == RegisterService.CharacterTag.MILIA
                && role(target) == RegisterService.CharacterTag.HIRO
                && !MiliaTagSwapService.hasActiveSessionForAutomation(caster.getUUID(), target.getUUID());
        boolean accepted = requestId != null && MiliaTagSwapService.acceptConsentForAutomation(caster, target, requestId);
        boolean rpSwapped = role(caster) == RegisterService.CharacterTag.HIRO
                && role(target) == RegisterService.CharacterTag.MILIA
                && MiliaTagSwapService.hasActiveSessionForAutomation(caster.getUUID(), target.getUUID());
        boolean recastRestored = MiliaTagSwapService.endSwapForAutomation(caster, target)
                && role(caster) == RegisterService.CharacterTag.MILIA
                && role(target) == RegisterService.CharacterTag.HIRO
                && !MiliaTagSwapService.hasActiveSessionForAutomation(caster.getUUID(), target.getUUID());

        prepare(caster, target);
        boolean rpStartedForDeath = MiliaTagSwapService.startSwapForAutomation(caster, target, SwapMode.RP);
        boolean rpDeathRestored = MiliaTagSwapService.restoreAfterDeathForAutomation(caster, target)
                && role(caster) == RegisterService.CharacterTag.MILIA
                && role(target) == RegisterService.CharacterTag.HIRO
                && !MiliaTagSwapService.hasActiveSessionForAutomation(caster.getUUID(), target.getUUID());

        prepare(caster, target);
        boolean gpStartedForDeath = MiliaTagSwapService.startSwapForAutomation(caster, target, SwapMode.GP);
        boolean gpDeathIgnored = !MiliaTagSwapService.restoreAfterDeathForAutomation(caster, target)
                && role(caster) == RegisterService.CharacterTag.HIRO
                && role(target) == RegisterService.CharacterTag.MILIA
                && MiliaTagSwapService.hasActiveSessionForAutomation(caster.getUUID(), target.getUUID());
        MiliaTagSwapService.endSwapForAutomation(caster, target);

        return new ProbeResult(consentCreated, unchangedBeforeAccept, accepted, rpSwapped, recastRestored,
                rpStartedForDeath, rpDeathRestored, gpStartedForDeath, gpDeathIgnored);
    }

    private static void prepare(FakePlayer caster, FakePlayer target) {
        MiliaTagSwapService.clearAllForAutomation();
        RegisterService.applyCharacterTag(caster, RegisterService.CharacterTag.MILIA);
        RegisterService.applyCharacterTag(target, RegisterService.CharacterTag.HIRO);
    }

    private static RegisterService.CharacterTag role(FakePlayer player) {
        return MiliaTagSwapService.getRoleForAutomation(player);
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "consent_created=" + result.consentCreated() + System.lineSeparator()
                + "unchanged_before_accept=" + result.unchangedBeforeAccept() + System.lineSeparator()
                + "accepted=" + result.accepted() + System.lineSeparator()
                + "rp_swapped=" + result.rpSwapped() + System.lineSeparator()
                + "recast_restored=" + result.recastRestored() + System.lineSeparator()
                + "rp_started_for_death=" + result.rpStartedForDeath() + System.lineSeparator()
                + "rp_death_restored=" + result.rpDeathRestored() + System.lineSeparator()
                + "gp_started_for_death=" + result.gpStartedForDeath() + System.lineSeparator()
                + "gp_death_ignored=" + result.gpDeathIgnored() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[MiliaSwapProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[MiliaSwapProbe] failed to write done file", t);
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

    private record ProbeResult(boolean consentCreated, boolean unchangedBeforeAccept, boolean accepted,
            boolean rpSwapped, boolean recastRestored, boolean rpStartedForDeath, boolean rpDeathRestored,
            boolean gpStartedForDeath, boolean gpDeathIgnored) {
    }
}
