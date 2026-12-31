package com.rubbishpicker.manosabamagic.hiro.client;

import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineSyncPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineTransitionPayload;

import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class HiroClientPayloadHandler {
    private HiroClientPayloadHandler() {
    }

    public static void handleTimelineTransitionOnMain(final HiroTimelineTransitionPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> HiroClientState.beginTransition(payload));
    }

    public static void handleTimelineSyncOnMain(final HiroTimelineSyncPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> HiroClientState.updateTimeline(payload));
    }
}
