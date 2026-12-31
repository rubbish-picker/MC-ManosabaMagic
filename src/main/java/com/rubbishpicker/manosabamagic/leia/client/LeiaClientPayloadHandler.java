package com.rubbishpicker.manosabamagic.leia.client;

import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaGazePullPayload;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class LeiaClientPayloadHandler {
    private LeiaClientPayloadHandler() {
    }

    public static void handleGazePullOnMain(final LeiaGazePullPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            LeiaClientState.setGazePull(payload.yaw(), payload.pitch(), payload.strength(), payload.ticks());
        });
    }
}
