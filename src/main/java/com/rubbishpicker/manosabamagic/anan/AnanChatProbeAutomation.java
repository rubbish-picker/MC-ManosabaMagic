package com.rubbishpicker.manosabamagic.anan;

import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import com.mojang.authlib.GameProfile;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.anan.tool.AnanFunctionBridge;
import com.rubbishpicker.manosabamagic.anan.tool.AnanFunctionCall;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.storage.LevelResource;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.common.util.FakePlayer;
import net.neoforged.neoforge.common.util.FakePlayerFactory;
import net.neoforged.neoforge.event.server.ServerStartedEvent;

public final class AnanChatProbeAutomation {
    private static final String CONTROL_FILE = "anan-chat-probe-control.txt";
    private static final String DONE_FILE = "anan-chat-probe-done.txt";
    private static final GameProfile CASTER_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000a001"), "AnanProbeCaster");
    private static final GameProfile TARGET_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000a002"), "AnanProbeTarget");
    private static final GameProfile CREATIVE_PROFILE = new GameProfile(
            UUID.fromString("00000000-0000-0000-0000-00000000a003"), "AnanProbeCreative");

    private static String activePhase = "";
    private static int startedAtTick = -1;
    private static boolean completed;
    private static volatile Thread workerThread;

    private AnanChatProbeAutomation() {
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
            ManosabaMagic.LOGGER.info("[AnanChatProbe] worker watching {}", serverRoot.resolve(CONTROL_FILE));
            while (!server.isStopped()) {
                try {
                    server.execute(() -> tick(server));
                    Thread.sleep(250L);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    return;
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[AnanChatProbe] worker tick failed", t);
                    sleepQuietly(1000L);
                }
            }
        }, "manosabamagic-anan-chat-probe");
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
            ManosabaMagic.LOGGER.info("[AnanChatProbe] phase '{}' started", phase);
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
        boolean bracketSentenceResolves = AnanChatTriggerService.shouldResolveChatForAutomation("【不要过来】快走");
        boolean middleBracketResolves = AnanChatTriggerService.shouldResolveChatForAutomation("快【不要过来】走");
        boolean plainSentenceResolves = AnanChatTriggerService.shouldResolveChatForAutomation("不要过来，快走");
        boolean blankResolves = AnanChatTriggerService.shouldResolveChatForAutomation("   ");
        double configuredRadius = Config.ANAN_SERVER.aoeRadius.get();
        double defaultCallRadius = AnanFunctionBridge.getFieldRadius(AnanFunctionBridge.defaultSlowCall());

        FakePlayer caster = FakePlayerFactory.get(level, CASTER_PROFILE);
        FakePlayer target = FakePlayerFactory.get(level, TARGET_PROFILE);
        FakePlayer creative = FakePlayerFactory.get(level, CREATIVE_PROFILE);
        prepareProbePlayers(level, caster, target, creative);

        AnanFunctionCall walkCall = new AnanFunctionCall(AnanFunctionBridge.FN_FORCE_WALK_FORWARD,
                Map.of("move_speed", "0.31", "unknown_arg", "dropped"));
        AnanFunctionCall sanitizedWalkCall = AnanFunctionBridge.sanitizeFunctionCalls(List.of(walkCall)).getFirst();
        boolean walkDroppedUnknownArg = !sanitizedWalkCall.args().containsKey("unknown_arg")
                && sanitizedWalkCall.args().containsKey("move_speed");
        boolean walkIsContinuous = AnanFunctionBridge.isContinuousFunction(AnanFunctionBridge.FN_FORCE_WALK_FORWARD);
        boolean preventAttackIsOneShot = !AnanFunctionBridge.isContinuousFunction(AnanFunctionBridge.FN_PREVENT_ATTACK);
        boolean inputControlVisualEligible = AnanMindControlService.hasInputControlFunctionForAutomation(
                List.of(sanitizedWalkCall));
        boolean slowFieldVisualEligible = AnanMindControlService.hasInputControlFunctionForAutomation(
                List.of(AnanFunctionBridge.defaultSlowCall()));

        target.setDeltaMovement(0.4D, 0.0D, 0.3D);
        AnanFunctionBridge.applyPulse(target, caster,
                new AnanFunctionCall(AnanFunctionBridge.FN_FORCE_STOP_MOVING, Map.of()));
        Vec3 stopped = target.getDeltaMovement();
        boolean stopClearsHorizontalMotion = Math.abs(stopped.x) < 1.0E-6D && Math.abs(stopped.z) < 1.0E-6D;

        target.setYRot(0.0F);
        target.setXRot(0.0F);
        target.setDeltaMovement(Vec3.ZERO);
        AnanFunctionBridge.applyPulse(target, caster, sanitizedWalkCall);
        Vec3 walked = target.getDeltaMovement();
        boolean walkMovesForward = walked.z > 0.25D && Math.abs(walked.x) < 0.05D;

        AnanFunctionBridge.applyPulse(target, caster,
                new AnanFunctionCall(AnanFunctionBridge.FN_FORCE_LOOK_DIRECTION,
                        Map.of("look_yaw", "90", "look_pitch", "0")));
        Vec3 lookDirection = target.getLookAngle();
        boolean lookDirectionApplied = lookDirection.x < -0.75D && Math.abs(lookDirection.z) < 0.35D;

        target.setOnGround(true);
        target.setDeltaMovement(Vec3.ZERO);
        AnanFunctionBridge.applyPulse(target, caster,
                new AnanFunctionCall(AnanFunctionBridge.FN_FORCE_JUMP, Map.of()));
        boolean jumpAddsUpwardMotion = target.getDeltaMovement().y > 0.0D;

        AnanInputControlState.clearState(target);
        AnanFunctionBridge.applyPulse(target, caster,
                new AnanFunctionCall(AnanFunctionBridge.FN_PREVENT_ATTACK,
                        Map.of("field_duration_ticks", "20")));
        AnanFunctionBridge.applyPulse(target, caster,
                new AnanFunctionCall(AnanFunctionBridge.FN_PREVENT_INTERACTION,
                        Map.of("field_duration_ticks", "20")));
        boolean attackPrevented = AnanInputControlState.isAttackPreventedForAutomation(target);
        boolean interactionPrevented = AnanInputControlState.isInteractionPreventedForAutomation(target);

        AnanInputControlState.clearState(creative);
        AnanFunctionBridge.applyPulse(creative, caster,
                new AnanFunctionCall(AnanFunctionBridge.FN_PREVENT_ATTACK,
                        Map.of("field_duration_ticks", "20")));
        boolean creativeAttackPrevented = AnanInputControlState.isAttackPreventedForAutomation(creative);
        int puppetStringPointCount = AnanMindControlService.puppetStringPointCountForAutomation(target);

        AnanInputControlState.clearState(target);
        AnanInputControlState.clearState(creative);
        target.setGameMode(GameType.SURVIVAL);
        creative.setGameMode(GameType.SURVIVAL);

        return new ProbeResult(bracketSentenceResolves, middleBracketResolves, plainSentenceResolves, blankResolves,
                configuredRadius, defaultCallRadius, walkDroppedUnknownArg, walkIsContinuous, preventAttackIsOneShot,
                stopClearsHorizontalMotion, walkMovesForward, lookDirectionApplied, jumpAddsUpwardMotion,
                attackPrevented, interactionPrevented, creativeAttackPrevented, inputControlVisualEligible,
                slowFieldVisualEligible, puppetStringPointCount);
    }

    private static void prepareProbePlayers(ServerLevel level, FakePlayer caster, FakePlayer target,
            FakePlayer creative) {
        caster.setGameMode(GameType.SURVIVAL);
        target.setGameMode(GameType.SURVIVAL);
        creative.setGameMode(GameType.CREATIVE);
        caster.moveTo(0.5D, level.getMinBuildHeight() + 4.0D, 0.5D, 180.0F, 0.0F);
        target.moveTo(0.5D, level.getMinBuildHeight() + 4.0D, 3.5D, 0.0F, 0.0F);
        creative.moveTo(0.5D, level.getMinBuildHeight() + 4.0D, 5.5D, 0.0F, 0.0F);
    }

    private static void writeDone(Path serverRoot, ProbeResult result) {
        Path done = serverRoot.resolve(DONE_FILE);
        String text = "bracket_sentence_resolves=" + result.bracketSentenceResolves() + System.lineSeparator()
                + "middle_bracket_resolves=" + result.middleBracketResolves() + System.lineSeparator()
                + "plain_sentence_resolves=" + result.plainSentenceResolves() + System.lineSeparator()
                + "blank_resolves=" + result.blankResolves() + System.lineSeparator()
                + "configured_radius=" + result.configuredRadius() + System.lineSeparator()
                + "default_call_radius=" + result.defaultCallRadius() + System.lineSeparator()
                + "walk_dropped_unknown_arg=" + result.walkDroppedUnknownArg() + System.lineSeparator()
                + "walk_is_continuous=" + result.walkIsContinuous() + System.lineSeparator()
                + "prevent_attack_is_one_shot=" + result.preventAttackIsOneShot() + System.lineSeparator()
                + "stop_clears_horizontal_motion=" + result.stopClearsHorizontalMotion() + System.lineSeparator()
                + "walk_moves_forward=" + result.walkMovesForward() + System.lineSeparator()
                + "look_direction_applied=" + result.lookDirectionApplied() + System.lineSeparator()
                + "jump_adds_upward_motion=" + result.jumpAddsUpwardMotion() + System.lineSeparator()
                + "attack_prevented=" + result.attackPrevented() + System.lineSeparator()
                + "interaction_prevented=" + result.interactionPrevented() + System.lineSeparator()
                + "creative_attack_prevented=" + result.creativeAttackPrevented() + System.lineSeparator()
                + "input_control_visual_eligible=" + result.inputControlVisualEligible() + System.lineSeparator()
                + "slow_field_visual_eligible=" + result.slowFieldVisualEligible() + System.lineSeparator()
                + "puppet_string_point_count=" + result.puppetStringPointCount() + System.lineSeparator();
        try {
            Files.writeString(done, text, StandardCharsets.UTF_8);
            ManosabaMagic.LOGGER.info("[AnanChatProbe] wrote {}", done);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[AnanChatProbe] failed to write done file", t);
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

    private record ProbeResult(boolean bracketSentenceResolves, boolean middleBracketResolves,
            boolean plainSentenceResolves, boolean blankResolves, double configuredRadius, double defaultCallRadius,
            boolean walkDroppedUnknownArg, boolean walkIsContinuous, boolean preventAttackIsOneShot,
            boolean stopClearsHorizontalMotion, boolean walkMovesForward, boolean lookDirectionApplied,
            boolean jumpAddsUpwardMotion, boolean attackPrevented, boolean interactionPrevented,
            boolean creativeAttackPrevented, boolean inputControlVisualEligible, boolean slowFieldVisualEligible,
            int puppetStringPointCount) {
    }
}
