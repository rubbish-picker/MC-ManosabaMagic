package com.rubbishpicker.manosabamagic.common.witchfactor.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.mojang.logging.LogUtils;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

public final class WitchFactorDeltaHintVisualProbeCapture {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PROBE_FLAG = "manosaba.witchfactor.deltaHint.visualProbe";
    private static final String WORLD_NAME_PROPERTY = "manosaba.witchfactor.deltaHint.visualProbe.world";
    private static final String WORLD_NAME_DEFAULT = "Manosaba-WitchFactor-DeltaHint-Visual-Probe";
    private static final String SHOT_NAME = "witchfactor-delta-hint-visual-probe.png";
    private static final String DONE_NAME = "witchfactor-delta-hint-visual-probe.done";
    private static final String FAILED_NAME = "witchfactor-delta-hint-visual-probe.failed";
    private static final int CREATE_WORLD_DELAY_TICKS = 40;
    private static final int CAPTURE_DELAY_AFTER_READY_TICKS = 80;
    private static final int EXIT_DELAY_AFTER_CAPTURE_TICKS = 40;
    private static final int TIMEOUT_TICKS = 20 * 90;
    private static final BlockPos PROBE_ORIGIN = new BlockPos(0, 80, 0);

    private static State state = State.WAIT_TITLE;
    private static int ticks;
    private static int readyTicks;
    private static int capturedTick = -1;
    private static boolean scenePrepared;

    private WitchFactorDeltaHintVisualProbeCapture() {
    }

    public static boolean isEnabled() {
        return Boolean.getBoolean(PROBE_FLAG);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!isEnabled()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        ticks++;
        if (ticks > TIMEOUT_TICKS && state != State.CAPTURED && state != State.EXITING && state != State.FAILED) {
            fail(mc, "timeout state=" + state + " ticks=" + ticks);
            return;
        }

        switch (state) {
            case WAIT_TITLE -> waitTitle(mc);
            case CREATE_WORLD_REQUESTED -> waitWorld(mc);
            case WORLD_READY -> runProbe(mc);
            case CAPTURED -> exitAfterCapture(mc);
            case FAILED, EXITING -> {
            }
        }
    }

    private static void waitTitle(Minecraft mc) {
        if (ticks < CREATE_WORLD_DELAY_TICKS || !(mc.screen instanceof TitleScreen)) {
            return;
        }

        state = State.CREATE_WORLD_REQUESTED;
        String worldName = System.getProperty(WORLD_NAME_PROPERTY, WORLD_NAME_DEFAULT);
        LOGGER.info("[WitchDeltaHintVisualProbe] creating world name={}", worldName);
        try {
            LevelSettings settings = new LevelSettings(
                    worldName,
                    GameType.SURVIVAL,
                    false,
                    Difficulty.PEACEFUL,
                    true,
                    new GameRules(),
                    WorldDataConfiguration.DEFAULT);
            WorldOptions options = new WorldOptions(20260702L, false, false);
            mc.createWorldOpenFlows().createFreshLevel(
                    worldName,
                    settings,
                    options,
                    WitchFactorDeltaHintVisualProbeCapture::createFlatWorldDimensions,
                    mc.screen);
        } catch (Throwable t) {
            fail(mc, "createFreshLevel failed: " + t.getClass().getName() + ": " + t.getMessage());
        }
    }

    private static WorldDimensions createFlatWorldDimensions(RegistryAccess registry) {
        return registry.registryOrThrow(Registries.WORLD_PRESET)
                .getHolderOrThrow(WorldPresets.FLAT)
                .value()
                .createWorldDimensions();
    }

    private static void waitWorld(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) {
            return;
        }

        state = State.WORLD_READY;
        readyTicks = 0;
        LOGGER.info("[WitchDeltaHintVisualProbe] world ready player={} uuid={}",
                mc.player.getGameProfile().getName(), mc.player.getUUID());
    }

    private static void runProbe(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            return;
        }

        readyTicks++;
        mc.options.pauseOnLostFocus = false;
        mc.options.hideGui = false;
        if (mc.screen != null) {
            LOGGER.info("[WitchDeltaHintVisualProbe] closing screen before capture: {}", mc.screen.getClass().getName());
            mc.setScreen(null);
        }
        prepareProbeScene(mc);
        long gameTick = mc.level.getGameTime();
        WitchFactorClientState.updateFromServer(42, 1, 20260702, false, 0, 0, 0, gameTick);
        WitchFactorClientState.showDeltaHint(1, 200, gameTick);
        if (readyTicks == 1 || readyTicks == 40 || readyTicks == CAPTURE_DELAY_AFTER_READY_TICKS) {
            LOGGER.info("[WitchDeltaHintVisualProbe] readyTick={} gui={}x{} score={} stage={} hintDirection={}",
                    readyTicks,
                    mc.getWindow().getGuiScaledWidth(),
                    mc.getWindow().getGuiScaledHeight(),
                    WitchFactorClientState.getScore(),
                    WitchFactorClientState.getStage(),
                    WitchFactorClientState.getDeltaHintDirection(gameTick));
        }
        if (readyTicks < CAPTURE_DELAY_AFTER_READY_TICKS) {
            return;
        }

        Screenshot.grab(mc.gameDirectory, SHOT_NAME, mc.getMainRenderTarget(),
                message -> LOGGER.info("[WitchDeltaHintVisualProbe] screenshot: {}", message.getString()));
        writeMarker(mc, DONE_NAME, "ok\n");
        capturedTick = ticks;
        state = State.CAPTURED;
        LOGGER.info("[WitchDeltaHintVisualProbe] requested screenshot {} and wrote {}", SHOT_NAME, DONE_NAME);
    }

    private static void prepareProbeScene(Minecraft mc) {
        if (scenePrepared || mc.getSingleplayerServer() == null || mc.player == null) {
            return;
        }
        var serverPlayer = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        if (serverPlayer == null) {
            return;
        }
        var level = serverPlayer.serverLevel();
        level.setDayTime(6000L);
        level.setWeatherParameters(0, 0, false, false);
        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (int x = -4; x <= 4; x++) {
            for (int z = -4; z <= 4; z++) {
                mutable.set(PROBE_ORIGIN.getX() + x, PROBE_ORIGIN.getY() - 1, PROBE_ORIGIN.getZ() + z);
                level.setBlock(mutable, Blocks.BLACK_CONCRETE.defaultBlockState(), 3);
            }
        }
        serverPlayer.teleportTo(level,
                PROBE_ORIGIN.getX() + 0.5D,
                PROBE_ORIGIN.getY(),
                PROBE_ORIGIN.getZ() + 0.5D,
                java.util.Set.of(),
                0.0F,
                0.0F);
        scenePrepared = true;
        LOGGER.info("[WitchDeltaHintVisualProbe] prepared scene origin={}", PROBE_ORIGIN);
    }

    private static void exitAfterCapture(Minecraft mc) {
        if (ticks - capturedTick < EXIT_DELAY_AFTER_CAPTURE_TICKS) {
            return;
        }
        state = State.EXITING;
        LOGGER.info("[WitchDeltaHintVisualProbe] closing client");
        mc.stop();
    }

    private static void fail(Minecraft mc, String reason) {
        if (state == State.FAILED) {
            return;
        }
        state = State.FAILED;
        LOGGER.error("[WitchDeltaHintVisualProbe] failed: {}", reason);
        writeMarker(mc, FAILED_NAME, reason + "\n");
        mc.stop();
    }

    private static void writeMarker(Minecraft mc, String name, String content) {
        Path path = mc.gameDirectory.toPath().resolve(name);
        try {
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("[WitchDeltaHintVisualProbe] failed writing {}", path, e);
        }
    }

    private enum State {
        WAIT_TITLE,
        CREATE_WORLD_REQUESTED,
        WORLD_READY,
        CAPTURED,
        EXITING,
        FAILED
    }
}
