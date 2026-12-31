package com.rubbishpicker.manosabamagic.mago.client;

import java.io.File;

import com.mojang.logging.LogUtils;
import com.rubbishpicker.manosabamagic.mago.client.gui.MagoSoundPanelScreen;

import net.minecraft.client.Minecraft;
import net.minecraft.client.Screenshot;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import org.slf4j.Logger;

@EventBusSubscriber(value = Dist.CLIENT)
public final class MagoPanelPreviewCapture {
    private static final Logger LOGGER = LogUtils.getLogger();
    private static final String PREVIEW_FLAG = "manosaba.mago.preview";
    private static final String PREVIEW_SHOT_NAME = "mago-preview.png";
    private static final int OPEN_DELAY_TICKS = 40;
    private static final int CAPTURE_DELAY_TICKS = 90;
    private static final int EXIT_DELAY_TICKS = 180;

    private static boolean opened = false;
    private static boolean captured = false;
    private static boolean exitRequested = false;
    private static int ticks = 0;

    private MagoPanelPreviewCapture() {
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
                && !(mc.screen instanceof MagoSoundPanelScreen)) {
            MagoClientState.applyMockPanelPreview();
            MagoSoundPanelScreen.open(mc);
            opened = true;
            LOGGER.info("Opened Mago preview screen from {}", mc.screen.getClass().getName());
            return;
        }

        if (opened && !captured && ticks >= CAPTURE_DELAY_TICKS && mc.screen instanceof MagoSoundPanelScreen) {
            File gameDir = mc.gameDirectory;
            Screenshot.grab(gameDir, PREVIEW_SHOT_NAME, mc.getMainRenderTarget(),
                    message -> LOGGER.info("Mago preview capture: {}", message.getString()));
            captured = true;
            LOGGER.info("Requested Mago preview screenshot: {}", PREVIEW_SHOT_NAME);
            return;
        }

        if (captured && !exitRequested && ticks >= EXIT_DELAY_TICKS) {
            exitRequested = true;
            LOGGER.info("Closing client after Mago preview capture");
            mc.stop();
        }
    }
}
