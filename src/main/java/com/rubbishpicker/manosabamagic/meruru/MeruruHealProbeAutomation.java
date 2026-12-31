package com.rubbishpicker.manosabamagic.meruru;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class MeruruHealProbeAutomation {
    private static final String CONTROL_FILE = "meruru-heal-probe-control.txt";
    private static final String DONE_FILE = "meruru-heal-probe-done.txt";
    private static final GameProfile PROBE_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000f001"), "MeruruProbe");

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean completed;
    private static volatile Thread workerThread;

    private MeruruHealProbeAutomation() {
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
            ManosabaMagic.LOGGER.info("[MeruruHealProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[MeruruHealProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-meruru-heal-probe");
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
            ManosabaMagic.LOGGER.info("[MeruruHealProbe] phase '{}' started", phase);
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
        FakePlayer probe = FakePlayerFactory.get(level, PROBE_PROFILE);
        MeruruHealService.clearState(probe);
        probe.removeAllEffects();
        probe.setPos(0.5D, level.getMinBuildHeight() + 4.0D, 0.5D);
        probe.setHealth(Math.max(1.0F, probe.getMaxHealth() - 10.0F));
        probe.addEffect(new MobEffectInstance(MobEffects.POISON, 200));
        probe.addEffect(new MobEffectInstance(MobEffects.WEAKNESS, 200));

        int harmfulBefore = MeruruHealService.countHarmfulEffectsForAutomation(probe);
        float healthBefore = probe.getHealth();
        long startTick = level.getGameTime();

        MeruruHealService.startAoe(probe);
        boolean activeAfterStart = MeruruHealService.isAoeActiveForAutomation(probe);

        long pulseTick = startTick + Config.MERURU_SERVER.aoeHealIntervalTicks.get();
        MeruruHealService.tickAoeForAutomation(probe, List.of(probe), pulseTick);
        float healthAfterPulse = probe.getHealth();
        int harmfulAfterPulse = MeruruHealService.countHarmfulEffectsForAutomation(probe);

        long expiryTick = startTick + Config.MERURU_SERVER.aoeMaxDurationTicks.get();
        MeruruHealService.tickAoeForAutomation(probe, List.of(probe), expiryTick);
        boolean activeAfterExpiry = MeruruHealService.isAoeActiveForAutomation(probe);

        MeruruHealService.clearState(probe);
        probe.removeAllEffects();

        return new ProbeResult(activeAfterStart, activeAfterExpiry, healthBefore, healthAfterPulse, harmfulBefore,
                harmfulAfterPulse, Config.MERURU_SERVER.aoeMaxDurationTicks.get(),
                Config.MERURU_SERVER.aoeHealIntervalTicks.get());
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "active_after_start=" + result.activeAfterStart() + System.lineSeparator()
                + "active_after_expiry=" + result.activeAfterExpiry() + System.lineSeparator()
                + "health_before=" + result.healthBefore() + System.lineSeparator()
                + "health_after_pulse=" + result.healthAfterPulse() + System.lineSeparator()
                + "harmful_before=" + result.harmfulBefore() + System.lineSeparator()
                + "harmful_after_pulse=" + result.harmfulAfterPulse() + System.lineSeparator()
                + "aoe_max_duration_ticks=" + result.aoeMaxDurationTicks() + System.lineSeparator()
                + "aoe_heal_interval_ticks=" + result.aoeHealIntervalTicks() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[MeruruHealProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[MeruruHealProbe] failed to write done file", t);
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

    private record ProbeResult(boolean activeAfterStart, boolean activeAfterExpiry, float healthBefore,
            float healthAfterPulse, int harmfulBefore, int harmfulAfterPulse, int aoeMaxDurationTicks,
            int aoeHealIntervalTicks) {
    }
}
