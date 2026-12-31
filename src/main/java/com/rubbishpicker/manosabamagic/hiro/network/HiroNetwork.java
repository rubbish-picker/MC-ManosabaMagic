package com.rubbishpicker.manosabamagic.hiro.network;

import com.rubbishpicker.manosabamagic.hiro.client.HiroClientPayloadHandler;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineCreateSnapshotPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineExecuteRewindPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineQueryPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineRenamePayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineRewindPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineSetNextPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineSyncPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineTransitionPayload;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class HiroNetwork {
    public static final String NETWORK_VERSION = "1";

    private HiroNetwork() {
    }

    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);

        registrar.playToClient(HiroTimelineSyncPayload.TYPE, HiroTimelineSyncPayload.STREAM_CODEC,
                HiroClientPayloadHandler::handleTimelineSyncOnMain);
        registrar.playToClient(HiroTimelineTransitionPayload.TYPE, HiroTimelineTransitionPayload.STREAM_CODEC,
                HiroClientPayloadHandler::handleTimelineTransitionOnMain);

        registrar.playToServer(HiroTimelineQueryPayload.TYPE, HiroTimelineQueryPayload.STREAM_CODEC,
                HiroServerPayloadHandler::handleQueryOnMain);
        registrar.playToServer(HiroTimelineRenamePayload.TYPE, HiroTimelineRenamePayload.STREAM_CODEC,
                HiroServerPayloadHandler::handleRenameOnMain);
        registrar.playToServer(HiroTimelineSetNextPayload.TYPE, HiroTimelineSetNextPayload.STREAM_CODEC,
                HiroServerPayloadHandler::handleSetNextOnMain);
        registrar.playToServer(HiroTimelineCreateSnapshotPayload.TYPE, HiroTimelineCreateSnapshotPayload.STREAM_CODEC,
                HiroServerPayloadHandler::handleCreateSnapshotOnMain);
        registrar.playToServer(HiroTimelineRewindPayload.TYPE, HiroTimelineRewindPayload.STREAM_CODEC,
                HiroServerPayloadHandler::handleRewindOnMain);
        registrar.playToServer(HiroTimelineExecuteRewindPayload.TYPE, HiroTimelineExecuteRewindPayload.STREAM_CODEC,
                HiroServerPayloadHandler::handleExecuteRewindOnMain);
    }
}
