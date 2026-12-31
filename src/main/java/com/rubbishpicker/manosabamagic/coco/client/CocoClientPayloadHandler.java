package com.rubbishpicker.manosabamagic.coco.client;

import com.rubbishpicker.manosabamagic.coco.network.payload.SetPipTargetPayload;
import com.rubbishpicker.manosabamagic.coco.network.payload.CocoTimelineDiffSyncPayload;
import com.rubbishpicker.manosabamagic.coco.network.payload.WatchersUpdatePayload;

import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class CocoClientPayloadHandler {
    private CocoClientPayloadHandler() {
    }

    // Tag sync is now handled by CharacterRegistry

    public static void handleWatchersUpdateOnMain(final WatchersUpdatePayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> CocoClientState.setWatchers(payload.watchers()));
    }

    public static void handleSetPipTargetOnMain(final SetPipTargetPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> CocoClientState.setPipTarget(payload.target()));
    }

    public static void handleTimelineDiffSyncOnMain(final CocoTimelineDiffSyncPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> CocoClientState.setTimelineDiff(payload));
    }
}
