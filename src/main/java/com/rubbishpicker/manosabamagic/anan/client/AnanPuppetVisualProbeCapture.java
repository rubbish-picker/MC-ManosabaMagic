package com.rubbishpicker.manosabamagic.anan.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;

import com.mojang.logging.LogUtils;
import com.rubbishpicker.manosabamagic.anan.AnanMindControlService;
import com.rubbishpicker.manosabamagic.anan.spell.AnanSpellPlan;
import com.rubbishpicker.manosabamagic.anan.tool.AnanFunctionBridge;
import com.rubbishpicker.manosabamagic.anan.tool.AnanFunctionCall;
import com.rubbishpicker.manosabamagic.common.RegisterService;

import net.minecraft.client.CameraType;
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
import net.minecraft.world.level.levelgen.WorldDimensions;
import net.minecraft.world.level.levelgen.WorldOptions;
import net.minecraft.world.level.levelgen.presets.WorldPresets;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

public final class AnanPuppetVisualProbeCapture {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PROBE_FLAG = "manosaba.anan.puppet.visualProbe";
    private static final String WORLD_NAME_PROPERTY = "manosaba.anan.puppet.visualProbe.world";
    private static final String WORLD_NAME_DEFAULT = "Manosaba-Anan-Puppet-Visual-Probe";
    private static final String SHOT_NAME = "anan-puppet-visual-probe.png";
    private static final String DONE_NAME = "anan-puppet-visual-probe.done";
    private static final String FAILED_NAME = "anan-puppet-visual-probe.failed";
    private static final int CREATE_WORLD_DELAY_TICKS = 40;
    private static final int CAPTURE_DELAY_AFTER_READY_TICKS = 120;
    private static final int EXIT_DELAY_AFTER_CAPTURE_TICKS = 40;
    private static final int TIMEOUT_TICKS = 20 * 90;
    private static final BlockPos PROBE_ORIGIN = new BlockPos(0, 80, 0);

    private static State state = State.WAIT_TITLE;
    private static int ticks;
    private static int readyTicks;
    private static int capturedTick = -1;
    private static boolean scenePrepared;
    private static boolean controlStarted;

    private AnanPuppetVisualProbeCapture() {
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
        LOGGER.info("[AnanPuppetVisualProbe] creating world name={}", worldName);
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
                    AnanPuppetVisualProbeCapture::createFlatWorldDimensions,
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
        LOGGER.info("[AnanPuppetVisualProbe] world ready player={} uuid={}",
                mc.player.getGameProfile().getName(), mc.player.getUUID());
    }

    private static void runProbe(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            return;
        }

        readyTicks++;
        mc.options.pauseOnLostFocus = false;
        mc.options.hideGui = true;
        mc.options.setCameraType(CameraType.THIRD_PERSON_BACK);
        if (mc.screen != null) {
            LOGGER.info("[AnanPuppetVisualProbe] closing screen before capture: {}", mc.screen.getClass().getName());
            mc.setScreen(null);
        }
        prepareProbeScene(mc);
        startMindControl(mc);
        if (readyTicks == 1 || readyTicks == 40 || readyTicks == CAPTURE_DELAY_AFTER_READY_TICKS) {
            LOGGER.info("[AnanPuppetVisualProbe] readyTick={} gui={}x{} controlStarted={}",
                    readyTicks,
                    mc.getWindow().getGuiScaledWidth(),
                    mc.getWindow().getGuiScaledHeight(),
                    controlStarted);
        }
        if (readyTicks < CAPTURE_DELAY_AFTER_READY_TICKS) {
            return;
        }

        Screenshot.grab(mc.gameDirectory, SHOT_NAME, mc.getMainRenderTarget(),
                message -> LOGGER.info("[AnanPuppetVisualProbe] screenshot: {}", message.getString()));
        writeMarker(mc, DONE_NAME, "ok\n");
        capturedTick = ticks;
        state = State.CAPTURED;
        LOGGER.info("[AnanPuppetVisualProbe] requested screenshot {} and wrote {}", SHOT_NAME, DONE_NAME);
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
        level.setDayTime(18000L);
        level.setWeatherParameters(0, 0, false, false);
        serverPlayer.setGameMode(GameType.SURVIVAL);

        BlockPos.MutableBlockPos mutable = new BlockPos.MutableBlockPos();
        for (int x = -7; x <= 7; x++) {
            for (int y = -2; y <= 8; y++) {
                for (int z = -8; z <= 6; z++) {
                    mutable.set(PROBE_ORIGIN.getX() + x, PROBE_ORIGIN.getY() + y, PROBE_ORIGIN.getZ() + z);
                    level.setBlock(mutable, Blocks.AIR.defaultBlockState(), 3);
                }
            }
        }
        int platformY = PROBE_ORIGIN.getY() - 1;
        for (int x = -6; x <= 6; x++) {
            for (int z = -7; z <= 5; z++) {
                mutable.set(PROBE_ORIGIN.getX() + x, platformY, PROBE_ORIGIN.getZ() + z);
                level.setBlock(mutable, Blocks.BLACK_CONCRETE.defaultBlockState(), 3);
            }
        }
        for (int x = -4; x <= 4; x++) {
            for (int y = 0; y <= 5; y++) {
                mutable.set(PROBE_ORIGIN.getX() + x, PROBE_ORIGIN.getY() + y, PROBE_ORIGIN.getZ() - 3);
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
        LOGGER.info("[AnanPuppetVisualProbe] prepared scene origin={}", PROBE_ORIGIN);
    }

    private static void startMindControl(Minecraft mc) {
        if (controlStarted || mc.getSingleplayerServer() == null || mc.player == null) {
            return;
        }
        ServerPlayer serverPlayer = mc.getSingleplayerServer().getPlayerList().getPlayer(mc.player.getUUID());
        if (serverPlayer == null) {
            return;
        }
        RegisterService.applyCharacterTag(serverPlayer, RegisterService.CharacterTag.ANAN);
        AnanFunctionCall call = new AnanFunctionCall(AnanFunctionBridge.FN_FORCE_STOP_MOVING,
                Map.of("field_duration_ticks", "200", "field_radius", "8"));
        boolean started = AnanMindControlService.tryActivate(serverPlayer,
                new AnanSpellPlan(List.of(call), 1.0D, "visual-probe"));
        controlStarted = started;
        LOGGER.info("[AnanPuppetVisualProbe] started mind control={}", started);
    }

    private static void exitAfterCapture(Minecraft mc) {
        if (ticks - capturedTick < EXIT_DELAY_AFTER_CAPTURE_TICKS) {
            return;
        }
        state = State.EXITING;
        LOGGER.info("[AnanPuppetVisualProbe] closing client");
        mc.stop();
    }

    private static void fail(Minecraft mc, String reason) {
        if (state == State.FAILED) {
            return;
        }
        state = State.FAILED;
        LOGGER.error("[AnanPuppetVisualProbe] failed: {}", reason);
        writeMarker(mc, FAILED_NAME, reason + "\n");
        mc.stop();
    }

    private static void writeMarker(Minecraft mc, String name, String content) {
        Path path = mc.gameDirectory.toPath().resolve(name);
        try {
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("[AnanPuppetVisualProbe] failed writing {}", path, e);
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
