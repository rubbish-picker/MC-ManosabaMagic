package com.rubbishpicker.manosabamagic.hiro.client;

import java.io.File;

import com.mojang.logging.LogUtils;
import com.rubbishpicker.manosabamagic.hiro.client.gui.HiroTimelinePanelScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

@EventBusSubscriber(value = Dist.CLIENT)
public final class HiroTimelinePreviewCapture {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PREVIEW_FLAG = "manosaba.hiro.preview";
    private static final String BRANCH_SCENARIO_FLAG = "manosaba.hiro.preview.branchScenario";
    private static final String PREVIEW_SHOT_NAME = "hiro-preview.png";
    private static final int OPEN_DELAY_TICKS = 40;
    private static final int CAPTURE_DELAY_TICKS = 90;
    private static final int EXIT_DELAY_TICKS = 180;

    private static boolean opened = false;
    private static boolean interactionSmokeRan = false;
    private static boolean captured = false;
    private static boolean exitRequested = false;
    private static int ticks = 0;

    private HiroTimelinePreviewCapture() {
    }

    public static boolean isEnabled() {
        return Boolean.getBoolean(PREVIEW_FLAG);
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        if (!isEnabled()) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }
        ticks++;

        if (!opened
                && ticks >= OPEN_DELAY_TICKS
                && mc.screen != null
                && !(mc.screen instanceof HiroTimelinePanelScreen)) {
            HiroClientState.applyMockTimelinePreview();
            HiroTimelinePanelScreen.open(mc);
            opened = true;
            LOGGER.info("Opened Hiro preview screen from {}", mc.screen.getClass().getName());
            return;
        }

        if (opened && !interactionSmokeRan && ticks >= CAPTURE_DELAY_TICKS - 20
                && mc.screen instanceof HiroTimelinePanelScreen screen) {
            interactionSmokeRan = true;
            boolean passed = Boolean.getBoolean(BRANCH_SCENARIO_FLAG)
                    ? screen.previewBranchScenario()
                    : screen.previewSmokeInteractions();
            LOGGER.info("Hiro preview interaction smoke: {}", passed ? "pass" : "fail");
            return;
        }

        if (opened && !captured && ticks >= CAPTURE_DELAY_TICKS && mc.screen instanceof HiroTimelinePanelScreen) {
            File gameDir = mc.gameDirectory;
            Screenshot.grab(gameDir, PREVIEW_SHOT_NAME, mc.getMainRenderTarget(),
                    message -> LOGGER.info("Hiro preview capture: {}", message.getString()));
            captured = true;
            LOGGER.info("Requested Hiro preview screenshot: {}", PREVIEW_SHOT_NAME);
            return;
        }

        if (captured && !exitRequested && ticks >= EXIT_DELAY_TICKS) {
            exitRequested = true;
            LOGGER.info("Closing client after Hiro preview capture");
            mc.stop();
        }
    }
}
