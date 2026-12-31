package com.rubbishpicker.manosabamagic.ema.client;

import com.rubbishpicker.manosabamagic.ema.network.payload.EmaKillerPaintPayload;

import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class EmaClientPayloadHandler {
    private EmaClientPayloadHandler() {
    }

    public static void handleKillerPaintOnMain(final EmaKillerPaintPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!payload.active()) {
                EmaClientState.clearKillerPaint();
                return;
            }
            EmaClientState.updateKillerPaint(payload.targetId(), payload.progress());
        });
    }
}
