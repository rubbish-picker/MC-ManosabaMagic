package com.rubbishpicker.manosabamagic.nanoka.client;

import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaCastFeedbackPayload;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaBlockHistoryPayload;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaVisionTextPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class NanokaClientPayloadHandler {
    private NanokaClientPayloadHandler() {
    }

    public static void handleVisionTextOnMain(final NanokaVisionTextPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && payload.message() != null && !payload.message().isBlank()) {
                mc.player.displayClientMessage(Component.literal(payload.message()), false);
            }
        });
    }

    public static void handleBlockHistoryOnMain(final NanokaBlockHistoryPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            long clientGameTick = mc.level == null ? 0L : mc.level.getGameTime();
            NanokaClientState.setBlockHistory(payload, clientGameTick);
        });
    }

    public static void handleCastFeedbackOnMain(final NanokaCastFeedbackPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> NanokaClientState.setCastFeedback(payload.feedbackType(), payload.durationTicks()));
    }
}
