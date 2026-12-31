package com.rubbishpicker.manosabamagic.noa.client;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.EnumSet;
import java.util.UUID;

import com.mojang.logging.LogUtils;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CharacterRoleClientState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.core.BlockPos;
import net.minecraft.core.RegistryAccess;
import net.minecraft.core.registries.Registries;
import net.minecraft.resources.ResourceLocation;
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

public final class NoaPaintingHallucinationVisualProbeCapture {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PROBE_FLAG = "manosaba.noa.paintingHallucination.visualProbe";
    private static final String WORLD_NAME_PROPERTY = "manosaba.noa.paintingHallucination.visualProbe.world";
    private static final String MOTIVE_PROPERTY = "manosaba.noa.paintingHallucination.visualProbe.motive";
    private static final String WORLD_NAME_DEFAULT = "Manosaba-Noa-Painting-Hallucination-Visual-Probe";
    private static final String MOTIVE_DEFAULT =
            "immersive_paintings:380df991-f603-344c-a090-369bad2a924a/31de4c3736156c32ab5f5d5907468c95";
    private static final UUID MOTIVE_AUTHOR_UUID = UUID.fromString("380df991-f603-344c-a090-369bad2a924a");
    private static final String MOTIVE_HASH = "31de4c3736156c32ab5f5d5907468c95";
    private static final String SHOT_NAME = "noa-painting-hallucination-visual-probe.png";
    private static final String DONE_NAME = "noa-painting-hallucination-visual-probe.done";
    private static final String FAILED_NAME = "noa-painting-hallucination-visual-probe.failed";
    private static final int CREATE_WORLD_DELAY_TICKS = 40;
    private static final int CAPTURE_DELAY_AFTER_READY_TICKS = 140;
    private static final int EXIT_DELAY_AFTER_CAPTURE_TICKS = 40;
    private static final int TIMEOUT_TICKS = 20 * 100;
    private static final int HALLUCINATION_DURATION_TICKS = 240;
    private static final BlockPos PROBE_ORIGIN = new BlockPos(0, 80, 0);

    private static State state = State.WAIT_TITLE;
    private static int ticks;
    private static int readyTicks;
    private static int capturedTick = -1;
    private static boolean scenePrepared;
    private static boolean hallucinationStarted;
    private static boolean metadataRegistered;
    private static int resolvedTextureTick = -1;

    private NoaPaintingHallucinationVisualProbeCapture() {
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
        LOGGER.info("[NoaPaintingVisualProbe] creating world name={}", worldName);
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
                    NoaPaintingHallucinationVisualProbeCapture::createFlatWorldDimensions,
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
        LOGGER.info("[NoaPaintingVisualProbe] world ready player={} uuid={}",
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
            LOGGER.info("[NoaPaintingVisualProbe] closing screen before capture: {}", mc.screen.getClass().getName());
            mc.setScreen(null);
        }
        prepareProbeScene(mc);
        startHallucination(mc);
        if (readyTicks == 1 || readyTicks == 40 || readyTicks == CAPTURE_DELAY_AFTER_READY_TICKS) {
            LOGGER.info("[NoaPaintingVisualProbe] readyTick={} gui={}x{} hallucinationStarted={}",
                    readyTicks,
                    mc.getWindow().getGuiScaledWidth(),
                    mc.getWindow().getGuiScaledHeight(),
                    hallucinationStarted);
        }
        if (readyTicks < CAPTURE_DELAY_AFTER_READY_TICKS) {
            return;
        }

        Screenshot.grab(mc.gameDirectory, SHOT_NAME, mc.getMainRenderTarget(),
                message -> LOGGER.info("[NoaPaintingVisualProbe] screenshot: {}", message.getString()));
        writeMarker(mc, DONE_NAME, "ok\n");
        capturedTick = ticks;
        state = State.CAPTURED;
        LOGGER.info("[NoaPaintingVisualProbe] requested screenshot {} and wrote {}", SHOT_NAME, DONE_NAME);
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
                level.setBlock(mutable, Blocks.BLACK_CONCRETE.defaultBlockState(), 3);
            }
        }
        for (int x = -4; x <= 4; x++) {
            for (int y = 0; y <= 5; y++) {
                mutable.set(PROBE_ORIGIN.getX() + x, PROBE_ORIGIN.getY() + y, PROBE_ORIGIN.getZ() - 2);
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
        LOGGER.info("[NoaPaintingVisualProbe] prepared scene origin={}", PROBE_ORIGIN);
    }

    private static void startHallucination(Minecraft mc) {
        if (hallucinationStarted || mc.level == null || mc.player == null) {
            return;
        }
        ResourceLocation motive = ResourceLocation.parse(System.getProperty(MOTIVE_PROPERTY, MOTIVE_DEFAULT));
        if (!metadataRegistered) {
            registerPaintingMetadata(motive);
            metadataRegistered = true;
            return;
        }
        ResourceLocation texture = resolvePaintingTexture(motive);
        if (!isRealPaintingTexture(texture)) {
            if (readyTicks == 20 || readyTicks == 60 || readyTicks == 100) {
                LOGGER.info("[NoaPaintingVisualProbe] waiting for painting texture motive={} texture={}", motive, texture);
            }
            return;
        }
        if (resolvedTextureTick < 0) {
            resolvedTextureTick = ticks;
            LOGGER.info("[NoaPaintingVisualProbe] painting texture ready motive={} texture={}", motive, texture);
            return;
        }
        if (ticks <= resolvedTextureTick) {
            return;
        }
        CharacterRoleClientState.setRole(mc.player.getUUID(), RegisterService.CharacterTag.NOA);
        NoaPaintingHallucinationClientState.showHallucination(
                motive,
                mc.level.getGameTime(),
                HALLUCINATION_DURATION_TICKS);
        hallucinationStarted = true;
        LOGGER.info("[NoaPaintingVisualProbe] started hallucination motive={} durationTicks={}",
                motive, HALLUCINATION_DURATION_TICKS);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void registerPaintingMetadata(ResourceLocation motive) {
        try {
            Class<?> managerClass = Class.forName("net.conczin.immersive_paintings.ClientPaintingManager");
            Class<?> paintingClass = Class.forName("net.conczin.immersive_paintings.Painting");
            Class<?> typeClass = Class.forName("net.conczin.immersive_paintings.Painting$Type");
            Class<?> flagClass = Class.forName("net.conczin.immersive_paintings.Painting$Flag");
            Object type = Enum.valueOf(typeClass.asSubclass(Enum.class), "PAINTING");
            EnumSet<?> flags = EnumSet.noneOf(flagClass.asSubclass(Enum.class));
            Object painting = paintingClass
                    .getConstructor(int.class, int.class, int.class, String.class, String.class, UUID.class,
                            typeClass, EnumSet.class, String.class)
                    .newInstance(1, 2, 160, "Noa visual probe", "Noa", MOTIVE_AUTHOR_UUID, type, flags, MOTIVE_HASH);
            managerClass.getMethod("registerPainting", ResourceLocation.class, paintingClass)
                    .invoke(null, motive, painting);
            LOGGER.info("[NoaPaintingVisualProbe] registered painting metadata motive={}", motive);
        } catch (Throwable t) {
            LOGGER.warn("[NoaPaintingVisualProbe] failed to register painting metadata for {}", motive, t);
        }
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static ResourceLocation resolvePaintingTexture(ResourceLocation motive) {
        try {
            Class<?> managerClass = Class.forName("net.conczin.immersive_paintings.ClientPaintingManager");
            Class<?> sizeClass = Class.forName("net.conczin.immersive_paintings.Painting$Size");
            Object fullSize = Enum.valueOf(sizeClass.asSubclass(Enum.class), "FULL");
            Object value = managerClass.getMethod("getImageIdentifier", ResourceLocation.class, sizeClass)
                    .invoke(null, motive, fullSize);
            return value instanceof ResourceLocation location ? location : null;
        } catch (Throwable t) {
            LOGGER.warn("[NoaPaintingVisualProbe] failed to resolve painting texture for {}", motive, t);
            return null;
        }
    }

    private static boolean isRealPaintingTexture(ResourceLocation texture) {
        return texture != null
                && (!"immersive_paintings".equals(texture.getNamespace())
                        || !"textures/block/frame/canvas.png".equals(texture.getPath()));
    }

    private static void exitAfterCapture(Minecraft mc) {
        if (ticks - capturedTick < EXIT_DELAY_AFTER_CAPTURE_TICKS) {
            return;
        }
        state = State.EXITING;
        LOGGER.info("[NoaPaintingVisualProbe] closing client");
        mc.stop();
    }

    private static void fail(Minecraft mc, String reason) {
        if (state == State.FAILED) {
            return;
        }
        state = State.FAILED;
        LOGGER.error("[NoaPaintingVisualProbe] failed: {}", reason);
        writeMarker(mc, FAILED_NAME, reason + "\n");
        mc.stop();
    }

    private static void writeMarker(Minecraft mc, String name, String content) {
        Path path = mc.gameDirectory.toPath().resolve(name);
        try {
            Files.writeString(path, content, StandardCharsets.UTF_8);
        } catch (IOException e) {
            LOGGER.warn("[NoaPaintingVisualProbe] failed writing {}", path, e);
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
