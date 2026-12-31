package com.rubbishpicker.manosabamagic.coco.network;

import com.rubbishpicker.manosabamagic.coco.client.CocoClientPayloadHandler;
import com.rubbishpicker.manosabamagic.coco.network.payload.SelectTargetPayload;
import com.rubbishpicker.manosabamagic.coco.network.payload.SetPipTargetPayload;
import com.rubbishpicker.manosabamagic.coco.network.payload.CocoTimelineDiffQueryPayload;
import com.rubbishpicker.manosabamagic.coco.network.payload.CocoTimelineDiffSyncPayload;
import com.rubbishpicker.manosabamagic.coco.network.payload.WatchersUpdatePayload;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class CocoNetwork {
        public static final String NETWORK_VERSION = "1";

        private CocoNetwork() {
        }

        public static void register(final RegisterPayloadHandlersEvent event) {
                final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);

                // Tag sync is now handled by CharacterRegistry
                registrar.playToClient(WatchersUpdatePayload.TYPE, WatchersUpdatePayload.STREAM_CODEC,
                                CocoClientPayloadHandler::handleWatchersUpdateOnMain);
                registrar.playToClient(SetPipTargetPayload.TYPE, SetPipTargetPayload.STREAM_CODEC,
                                CocoClientPayloadHandler::handleSetPipTargetOnMain);
                registrar.playToClient(CocoTimelineDiffSyncPayload.TYPE, CocoTimelineDiffSyncPayload.STREAM_CODEC,
                                CocoClientPayloadHandler::handleTimelineDiffSyncOnMain);

                registrar.playToServer(SelectTargetPayload.TYPE, SelectTargetPayload.STREAM_CODEC,
                                CocoServerPayloadHandler::handleSelectTargetOnMain);
                registrar.playToServer(CocoTimelineDiffQueryPayload.TYPE, CocoTimelineDiffQueryPayload.STREAM_CODEC,
                                CocoServerPayloadHandler::handleTimelineDiffQueryOnMain);
        }
}
