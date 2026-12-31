package com.rubbishpicker.manosabamagic.coco.client.pip;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.Optional;
import java.util.Set;

import com.mojang.logging.LogUtils;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.coco.client.CocoClientState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Difficulty;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.GameType;
import net.minecraft.world.level.LevelSettings;
import net.minecraft.world.level.WorldDataConfiguration;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.minecraft.world.phys.Vec3;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

@EventBusSubscriber(value = Dist.CLIENT)
public final class CocoPipIrisProbeCapture {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PROBE_FLAG = "manosaba.coco.pip.irisProbe";
    private static final String WORLD_NAME_PROPERTY = "manosaba.coco.pip.irisProbe.world";
    private static final String WORLD_NAME_DEFAULT = "Manosaba-Coco-PIP-Iris-Probe";
    private static final String SHOT_NAME = "coco-pip-iris-probe.png";
    private static final String DONE_NAME = "coco-pip-iris-probe.done";
    private static final String FAILED_NAME = "coco-pip-iris-probe.failed";
    private static final int CREATE_WORLD_DELAY_TICKS = 40;
    private static final int CAPTURE_DELAY_AFTER_READY_TICKS = 180;
    private static final int CAPTURE_INTERVAL_TICKS = 30;
    private static final int CAPTURE_COUNT = 3;
    private static final int EXIT_DELAY_AFTER_CAPTURE_TICKS = 60;
    private static final int TIMEOUT_TICKS = 20 * 90;
    private static final BlockPos PROBE_ORIGIN = new BlockPos(0, 80, 0);

    private static State state = State.WAIT_TITLE;
    private static int ticks;
    private static int readyTicks;
    private static int capturedTick = -1;
    private static int capturedFrames;
    private static boolean scenePrepared;

    private CocoPipIrisProbeCapture() {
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
        if (ticks < CREATE_WORLD_DELAY_TICKS) {
            return;
        }
        if (!(mc.screen instanceof TitleScreen)) {
            return;
        }

        state = State.CREATE_WORLD_REQUESTED;
        String worldName = System.getProperty(WORLD_NAME_PROPERTY, WORLD_NAME_DEFAULT);
        LOGGER.info("[CocoPIP/IrisProbe] creating world name={} irisShaderpackEnabled={} diagnostics={}",
                worldName,
                isIrisShaderpackEnabled(),
                Boolean.getBoolean("manosaba.coco.pip.irisDiagnostics"));
        try {
            LevelSettings settings = new LevelSettings(
                    worldName,
                    GameType.CREATIVE,
                    false,
                    Difficulty.PEACEFUL,
                    true,
                    new GameRules(),
                    WorldDataConfiguration.DEFAULT);
            WorldOptions options = new WorldOptions(20260701L, false, false);
            mc.createWorldOpenFlows().createFreshLevel(
                    worldName,
                    settings,
                    options,
                    WorldPresets::createNormalWorldDimensions,
                    mc.screen);
        } catch (Throwable t) {
            fail(mc, "createFreshLevel failed: " + t.getClass().getName() + ": " + t.getMessage());
        }
    }

    private static void waitWorld(Minecraft mc) {
        if (mc.level == null || mc.player == null || mc.getSingleplayerServer() == null) {
            return;
        }

        state = State.WORLD_READY;
        readyTicks = 0;
        LOGGER.info("[CocoPIP/IrisProbe] world ready player={} uuid={} pos={} irisShaderpackEnabled={}",
                mc.player.getGameProfile().getName(),
                mc.player.getUUID(),
                vec(mc.player.position()),
                isIrisShaderpackEnabled());
    }

    private static void runProbe(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            return;
        }

        readyTicks++;
        applyProbeState(mc);
        mc.options.pauseOnLostFocus = false;
        mc.options.hideGui = true;
        if (mc.screen != null) {
            LOGGER.info("[CocoPIP/IrisProbe] closing screen before capture: {}", mc.screen.getClass().getName());
            mc.setScreen(null);
        }

        if (readyTicks == 1 || readyTicks == 40 || readyTicks == CAPTURE_DELAY_AFTER_READY_TICKS) {
            LOGGER.info(
                    "[CocoPIP/IrisProbe] readyTick={} cocoTag={} pipTarget={} hasTexture={} irisShaderpackEnabled={} playerPos={} screen={}",
                    readyTicks,
                    CocoClientState.hasCocoTag(),
                    CocoClientState.getPipTarget(),
                    CocoPipRenderer.hasTexture(),
                    isIrisShaderpackEnabled(),
                    vec(mc.player.position()),
                    mc.screen == null ? "null" : mc.screen.getClass().getName());
        }

        int nextCaptureTick = CAPTURE_DELAY_AFTER_READY_TICKS + capturedFrames * CAPTURE_INTERVAL_TICKS;
        if (readyTicks < nextCaptureTick) {
            return;
        }

        int frameNumber = capturedFrames + 1;
        String shotName = shotName(frameNumber);
        Screenshot.grab(mc.gameDirectory, shotName, mc.getMainRenderTarget(),
                message -> LOGGER.info("[CocoPIP/IrisProbe] screenshot: {}", message.getString()));
        capturedFrames = frameNumber;
        LOGGER.info("[CocoPIP/IrisProbe] requested screenshot {} frame={}/{}", shotName, capturedFrames, CAPTURE_COUNT);

        if (capturedFrames < CAPTURE_COUNT) {
            return;
        }

        writeMarker(mc, DONE_NAME, "ok frames=" + capturedFrames + "\n");
        capturedTick = ticks;
        state = State.CAPTURED;
        LOGGER.info("[CocoPIP/IrisProbe] wrote {} after {} screenshots", DONE_NAME, capturedFrames);
    }

    private static String shotName(int frameNumber) {
        if (frameNumber <= 1) {
            return SHOT_NAME;
        }
        return "coco-pip-iris-probe-" + frameNumber + ".png";
    }

    private static void applyProbeState(Minecraft mc) {
        CocoClientState.setCocoTag(true);
        CocoClientState.setWatchers(Set.of(mc.player.getUUID()));
        CocoClientState.setPipTarget(Optional.of(mc.player.getUUID()));

        if (mc.getSingleplayerServer() != null) {
            ServerPlayer serverPlayer = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
            if (serverPlayer != null
                    && !RegisterService.hasExactCharacterTag(serverPlayer, RegisterService.CharacterTag.COCO.getTagName())) {
                RegisterService.applyCharacterTag(serverPlayer, RegisterService.CharacterTag.COCO);
                LOGGER.info("[CocoPIP/IrisProbe] applied server coco tag to {}", serverPlayer.getGameProfile().getName());
            }
            if (serverPlayer != null && !scenePrepared) {
                prepareProbeScene(serverPlayer);
            }
        }
    }

    private static void prepareProbeScene(ServerPlayer serverPlayer) {
        ServerLevel level = serverPlayer.serverLevel();
        level.setDayTime(6000L);
        level.setWeatherParameters(0, 0, false, false);
        serverPlayer.setGameMode(GameType.CREATIVE);

        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (int x = -8; x <= 8; x++) {
            for (int y = -2; y <= 10; y++) {
                for (int z = -8; z <= 8; z++) {
                    mutable.set(PROBE_ORIGIN.getX() + x, PROBE_ORIGIN.getY() + y, PROBE_ORIGIN.getZ() + z);
                    level.setBlock(mutable, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }

        BlockState[] palette = {
                Blocks.EMERALD_BLOCK.defaultBlockState(),
                Blocks.GOLD_BLOCK.defaultBlockState(),
                Blocks.DIAMOND_BLOCK.defaultBlockState(),
                Blocks.REDSTONE_BLOCK.defaultBlockState(),
                Blocks.LAPIS_BLOCK.defaultBlockState(),
                Blocks.QUARTZ_BLOCK.defaultBlockState(),
                Blocks.BLACK_CONCRETE.defaultBlockState(),
                Blocks.WHITE_CONCRETE.defaultBlockState(),
                Blocks.SEA_LANTERN.defaultBlockState()
        };
        int index = 0;
        int platformY = PROBE_ORIGIN.getY() - 1;
        for (int x = -5; x <= 5; x++) {
            for (int z = -5; z <= 5; z++) {
                mutable.set(PROBE_ORIGIN.getX() + x, platformY, PROBE_ORIGIN.getZ() + z);
                level.setBlock(mutable, palette[index++ % palette.length], 3);
            }
        }

        level.setBlock(PROBE_ORIGIN.below(), Blocks.BEACON.defaultBlockState(), 3);
        serverPlayer.teleportTo(level,
                PROBE_ORIGIN.getX() + 0.5D,
                PROBE_ORIGIN.getY(),
                PROBE_ORIGIN.getZ() + 0.5D,
                Set.of(),
                0.0F,
                90.0F);
        scenePrepared = true;
        LOGGER.info("[CocoPIP/IrisProbe] prepared high-contrast scene origin={} playerPos={}",
                PROBE_ORIGIN,
                vec(serverPlayer.position()));
    }

    private static void exitAfterCapture(Minecraft mc) {
        if (ticks - capturedTick < EXIT_DELAY_AFTER_CAPTURE_TICKS) {
            return;
        }
        state = State.EXITING;
        LOGGER.info("[CocoPIP/IrisProbe] closing client");
        mc.stop();
    }

    private static void fail(Minecraft mc, String reason) {
        if (state == State.FAILED) {
            return;
        }
        state = State.FAILED;
        LOGGER.error("[CocoPIP/IrisProbe] failed: {}", reason);
        writeMarker(mc, FAILED_NAME, reason + "\n");
        mc.stop();
    }

    private static void writeMarker(Minecraft mc, String name, String content) {
        Path path = mc.gameDirectory.toPath().resolve(name);
        try {
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("[CocoPIP/IrisProbe] failed writing {}", path, e);
        }
    }

    private static boolean isIrisShaderpackEnabled() {
        try {
            Class<?> irisApiClass = Class.forName("net.irisshaders.iris.api.v0.IrisApi");
            Object irisApi = irisApiClass.getMethod("getInstance").invoke(null);
            Object inUse = irisApiClass.getMethod("isShaderPackInUse").invoke(irisApi);
            return inUse instanceof Boolean b && b;
        } catch (Throwable ignored) {
            return false;
        }
    }

    private static String vec(Vec3 vec) {
        return "(" + vec.x + "," + vec.y + "," + vec.z + ")";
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
