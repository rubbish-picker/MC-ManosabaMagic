package com.rubbishpicker.manosabamagic.ema.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;

import com.mojang.logging.LogUtils;
import com.rubbishpicker.manosabamagic.ema.EmaKillerPaintGeometry.ScreenRect;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import org.slf4j.Logger;

public final class EmaKillerPaintVisualProbeCapture {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PROBE_FLAG = "manosaba.ema.killerPaint.visualProbe";
    private static final String WORLD_NAME_PROPERTY = "manosaba.ema.killerPaint.visualProbe.world";
    private static final String WORLD_NAME_DEFAULT = "Manosaba-Ema-Killer-Paint-Visual-Probe";
    private static final String SHOT_NAME = "ema-killer-paint-visual-probe.png";
    private static final String DONE_NAME = "ema-killer-paint-visual-probe.done";
    private static final String FAILED_NAME = "ema-killer-paint-visual-probe.failed";
    private static final int CREATE_WORLD_DELAY_TICKS = 40;
    private static final int CAPTURE_DELAY_AFTER_READY_TICKS = 120;
    private static final int EXIT_DELAY_AFTER_CAPTURE_TICKS = 40;
    private static final int TIMEOUT_TICKS = 20 * 90;
    private static final BlockPos PROBE_ORIGIN = new BlockPos(0, 80, 0);
    private static final float PROGRESS = 0.92F;
    private static final long SEED = 0xEAA11EAA11L;

    private static State state = State.WAIT_TITLE;
    private static int ticks;
    private static int readyTicks;
    private static int capturedTick = -1;
    private static boolean scenePrepared;

    private EmaKillerPaintVisualProbeCapture() {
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

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        if (!isEnabled() || state != State.WORLD_READY) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        int width = mc.getWindow().getGuiScaledWidth();
        int height = mc.getWindow().getGuiScaledHeight();
        if (width <= 0 || height <= 0) {
            return;
        }
        float targetWidth = Math.max(96.0F, width * 0.22F);
        float targetHeight = Math.max(150.0F, height * 0.46F);
        float centerX = width * 0.54F;
        float centerY = height * 0.48F;
        ScreenRect rect = new ScreenRect(
                centerX - targetWidth * 0.5F,
                centerY - targetHeight * 0.5F,
                centerX + targetWidth * 0.5F,
                centerY + targetHeight * 0.5F);
        EmaClientEvents.renderScreenPaint(event.getGuiGraphics(), rect, PROGRESS, SEED);
    }

    private static void waitTitle(Minecraft mc) {
        if (ticks < CREATE_WORLD_DELAY_TICKS || !(mc.screen instanceof TitleScreen)) {
            return;
        }

        state = State.CREATE_WORLD_REQUESTED;
        String worldName = System.getProperty(WORLD_NAME_PROPERTY, WORLD_NAME_DEFAULT);
        LOGGER.info("[EmaPaintVisualProbe] creating world name={}", worldName);
        try {
            LevelSettings settings = new LevelSettings(
                    worldName,
                    GameType.CREATIVE,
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
                    EmaKillerPaintVisualProbeCapture::createFlatWorldDimensions,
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
        LOGGER.info("[EmaPaintVisualProbe] world ready player={} uuid={}",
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
            LOGGER.info("[EmaPaintVisualProbe] closing screen before capture: {}", mc.screen.getClass().getName());
            mc.setScreen(null);
        }
        prepareProbeScene(mc);
        if (readyTicks == 1 || readyTicks == 40 || readyTicks == CAPTURE_DELAY_AFTER_READY_TICKS) {
            LOGGER.info("[EmaPaintVisualProbe] readyTick={} gui={}x{}",
                    readyTicks,
                    mc.getWindow().getGuiScaledWidth(),
                    mc.getWindow().getGuiScaledHeight());
        }
        if (readyTicks < CAPTURE_DELAY_AFTER_READY_TICKS) {
            return;
        }

        Screenshot.grab(mc.gameDirectory, SHOT_NAME, mc.getMainRenderTarget(),
                message -> LOGGER.info("[EmaPaintVisualProbe] screenshot: {}", message.getString()));
        writeMarker(mc, DONE_NAME, "ok\n");
        capturedTick = ticks;
        state = State.CAPTURED;
        LOGGER.info("[EmaPaintVisualProbe] requested screenshot {} and wrote {}", SHOT_NAME, DONE_NAME);
    }

    private static void prepareProbeScene(Minecraft mc) {
        if (scenePrepared || mc.getSingleplayerServer() == null) {
            return;
        }
        ServerPlayer serverPlayer = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        if (serverPlayer == null) {
            return;
        }
        ServerLevel level = serverPlayer.serverLevel();
        level.setDayTime(6000L);
        level.setWeatherParameters(0, 0, false, false);
        serverPlayer.setGameMode(GameType.CREATIVE);

        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (int x = -7; x <= 7; x++) {
            for (int y = -2; y <= 7; y++) {
                for (int z = -7; z <= 7; z++) {
                    mutable.set(PROBE_ORIGIN.getX() + x, PROBE_ORIGIN.getY() + y, PROBE_ORIGIN.getZ() + z);
                    level.setBlock(mutable, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        int platformY = PROBE_ORIGIN.getY() - 1;
        for (int x = -6; x <= 6; x++) {
            for (int z = -6; z <= 6; z++) {
                mutable.set(PROBE_ORIGIN.getX() + x, platformY, PROBE_ORIGIN.getZ() + z);
                level.setBlock(mutable, ((x + z) & 1) == 0
                        ? Blocks.LIGHT_GRAY_CONCRETE.defaultBlockState()
                        : Blocks.WHITE_CONCRETE.defaultBlockState(), 3);
            }
        }
        for (int x = -2; x <= 2; x++) {
            for (int y = 0; y <= 4; y++) {
                mutable.set(PROBE_ORIGIN.getX() + x, PROBE_ORIGIN.getY() + y, PROBE_ORIGIN.getZ() - 4);
                level.setBlock(mutable, Blocks.BLACK_CONCRETE.defaultBlockState(), 3);
            }
        }
        serverPlayer.teleportTo(level,
                PROBE_ORIGIN.getX() + 0.5D,
                PROBE_ORIGIN.getY(),
                PROBE_ORIGIN.getZ() + 4.5D,
                java.util.Set.of(),
                180.0F,
                0.0F);
        scenePrepared = true;
        LOGGER.info("[EmaPaintVisualProbe] prepared scene origin={}", PROBE_ORIGIN);
    }

    private static void exitAfterCapture(Minecraft mc) {
        if (ticks - capturedTick < EXIT_DELAY_AFTER_CAPTURE_TICKS) {
            return;
        }
        state = State.EXITING;
        LOGGER.info("[EmaPaintVisualProbe] closing client");
        mc.stop();
    }

    private static void fail(Minecraft mc, String reason) {
        if (state == State.FAILED) {
            return;
        }
        state = State.FAILED;
        LOGGER.error("[EmaPaintVisualProbe] failed: {}", reason);
        writeMarker(mc, FAILED_NAME, reason + "\n");
        mc.stop();
    }

    private static void writeMarker(Minecraft mc, String name, String content) {
        Path path = mc.gameDirectory.toPath().resolve(name);
        try {
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("[EmaPaintVisualProbe] failed writing {}", path, e);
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
