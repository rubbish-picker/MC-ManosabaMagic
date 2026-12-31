package com.rubbishpicker.manosabamagic.hanna.client;

import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaFloatStatePayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaHairStatePayload;

import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class HannaClientPayloadHandler {
    private HannaClientPayloadHandler() {
    }

    public static void handleFloatStateOnMain(final HannaFloatStatePayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> HannaClientEvents.applyServerFloatState(payload));
    }

    public static void handleHairStateOnMain(final HannaHairStatePayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> HannaHairClientState.apply(payload));
    }
}
