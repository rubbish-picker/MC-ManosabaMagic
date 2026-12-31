package com.rubbishpicker.manosabamagic.nanoka.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;

import com.mojang.logging.LogUtils;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CharacterRoleClientState;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaBlockHistoryPayload;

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

public final class NanokaHistoryVisualProbeCapture {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PROBE_FLAG = "manosaba.nanoka.history.visualProbe";
    private static final String WORLD_NAME_PROPERTY = "manosaba.nanoka.history.visualProbe.world";
    private static final String WORLD_NAME_DEFAULT = "Manosaba-Nanoka-History-Visual-Probe";
    private static final String SHOT_NAME = "nanoka-history-visual-probe.png";
    private static final String DONE_NAME = "nanoka-history-visual-probe.done";
    private static final String FAILED_NAME = "nanoka-history-visual-probe.failed";
    private static final int CREATE_WORLD_DELAY_TICKS = 40;
    private static final int CAPTURE_DELAY_AFTER_READY_TICKS = 90;
    private static final int EXIT_DELAY_AFTER_CAPTURE_TICKS = 40;
    private static final int TIMEOUT_TICKS = 20 * 90;
    private static final int HISTORY_DURATION_TICKS = 180;
    private static final BlockPos PROBE_ORIGIN = new BlockPos(0, 80, 0);
    private static final BlockPos HISTORY_CENTER = PROBE_ORIGIN.offset(0, 1, -4);

    private static State state = State.WAIT_TITLE;
    private static int ticks;
    private static int readyTicks;
    private static int capturedTick = -1;
    private static boolean scenePrepared;
    private static boolean historyStarted;

    private NanokaHistoryVisualProbeCapture() {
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
        LOGGER.info("[NanokaHistoryVisualProbe] creating world name={}", worldName);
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
                    NanokaHistoryVisualProbeCapture::createFlatWorldDimensions,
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
        LOGGER.info("[NanokaHistoryVisualProbe] world ready player={} uuid={}",
                mc.player.getGameProfile().getName(), mc.player.getUUID());
    }

    private static void runProbe(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            return;
        }

        readyTicks++;
        mc.options.pauseOnLostFocus = false;
        mc.options.hideGui = true;
        if (mc.screen != null) {
            LOGGER.info("[NanokaHistoryVisualProbe] closing screen before capture: {}", mc.screen.getClass().getName());
            mc.setScreen(null);
        }
        prepareProbeScene(mc);
        startHistory(mc);
        if (readyTicks == 1 || readyTicks == 40 || readyTicks == CAPTURE_DELAY_AFTER_READY_TICKS) {
            LOGGER.info("[NanokaHistoryVisualProbe] readyTick={} gui={}x{} historyStarted={}",
                    readyTicks,
                    mc.getWindow().getGuiScaledWidth(),
                    mc.getWindow().getGuiScaledHeight(),
                    historyStarted);
        }
        if (readyTicks < CAPTURE_DELAY_AFTER_READY_TICKS) {
            return;
        }

        Screenshot.grab(mc.gameDirectory, SHOT_NAME, mc.getMainRenderTarget(),
                message -> LOGGER.info("[NanokaHistoryVisualProbe] screenshot: {}", message.getString()));
        writeMarker(mc, DONE_NAME, "ok\n");
        capturedTick = ticks;
        state = State.CAPTURED;
        LOGGER.info("[NanokaHistoryVisualProbe] requested screenshot {} and wrote {}", SHOT_NAME, DONE_NAME);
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
        serverPlayer.setGameMode(GameType.CREATIVE);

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
                level.setBlock(mutable, ((x + z) & 1) == 0
                        ? Blocks.BLACK_CONCRETE.defaultBlockState()
                        : Blocks.GRAY_CONCRETE.defaultBlockState(), 3);
            }
        }
        for (int x = -3; x <= 3; x++) {
            for (int y = 0; y <= 4; y++) {
                mutable.set(PROBE_ORIGIN.getX() + x, PROBE_ORIGIN.getY() + y, PROBE_ORIGIN.getZ() - 7);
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
        LOGGER.info("[NanokaHistoryVisualProbe] prepared scene origin={} historyCenter={}",
                PROBE_ORIGIN, HISTORY_CENTER);
    }

    private static void startHistory(Minecraft mc) {
        if (historyStarted || mc.level == null || mc.player == null) {
            return;
        }
        CharacterRoleClientState.setRole(mc.player.getUUID(), RegisterService.CharacterTag.NANOKA);
        NanokaClientState.setBlockHistory(createPayload(), mc.level.getGameTime());
        historyStarted = true;
        LOGGER.info("[NanokaHistoryVisualProbe] started Nanoka block history payload");
    }

    private static NanokaBlockHistoryPayload createPayload() {
        BlockPos anchor = HISTORY_CENTER;
        BlockPos a = anchor;
        BlockPos b = anchor.east();
        BlockPos c = anchor.above();
        NanokaBlockHistoryPayload.Frame appear = new NanokaBlockHistoryPayload.Frame(
                "nanoka-visual-appear",
                1L,
                List.of(
                        new NanokaBlockHistoryPayload.Entry(
                                a,
                                "added",
                                Blocks.AIR.defaultBlockState(),
                                Blocks.DIAMOND_BLOCK.defaultBlockState()),
                        new NanokaBlockHistoryPayload.Entry(
                                b,
                                "added",
                                Blocks.AIR.defaultBlockState(),
                                Blocks.EMERALD_BLOCK.defaultBlockState()),
                        new NanokaBlockHistoryPayload.Entry(
                                c,
                                "added",
                                Blocks.AIR.defaultBlockState(),
                                Blocks.GLOWSTONE.defaultBlockState())));
        NanokaBlockHistoryPayload.Frame modify = new NanokaBlockHistoryPayload.Frame(
                "nanoka-visual-modify",
                2L,
                List.of(
                        new NanokaBlockHistoryPayload.Entry(
                                a,
                                "modified",
                                Blocks.DIAMOND_BLOCK.defaultBlockState(),
                                Blocks.LAPIS_BLOCK.defaultBlockState()),
                        new NanokaBlockHistoryPayload.Entry(
                                b,
                                "modified",
                                Blocks.EMERALD_BLOCK.defaultBlockState(),
                                Blocks.GOLD_BLOCK.defaultBlockState())));
        NanokaBlockHistoryPayload.Frame remove = new NanokaBlockHistoryPayload.Frame(
                "nanoka-visual-remove",
                3L,
                List.of(new NanokaBlockHistoryPayload.Entry(
                        c,
                        "removed",
                        Blocks.GLOWSTONE.defaultBlockState(),
                        Blocks.AIR.defaultBlockState())));
        return new NanokaBlockHistoryPayload(true, anchor, HISTORY_DURATION_TICKS, false,
                List.of(appear, modify, remove));
    }

    private static void exitAfterCapture(Minecraft mc) {
        if (ticks - capturedTick < EXIT_DELAY_AFTER_CAPTURE_TICKS) {
            return;
        }
        state = State.EXITING;
        LOGGER.info("[NanokaHistoryVisualProbe] closing client");
        mc.stop();
    }

    private static void fail(Minecraft mc, String reason) {
        if (state == State.FAILED) {
            return;
        }
        state = State.FAILED;
        LOGGER.error("[NanokaHistoryVisualProbe] failed: {}", reason);
        writeMarker(mc, FAILED_NAME, reason + "\n");
        mc.stop();
    }

    private static void writeMarker(Minecraft mc, String name, String content) {
        Path path = mc.gameDirectory.toPath().resolve(name);
        try {
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("[NanokaHistoryVisualProbe] failed writing {}", path, e);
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
