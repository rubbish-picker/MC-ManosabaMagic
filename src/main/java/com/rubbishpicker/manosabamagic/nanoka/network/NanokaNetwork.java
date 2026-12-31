package com.rubbishpicker.manosabamagic.nanoka.network;

import com.rubbishpicker.manosabamagic.nanoka.client.NanokaClientPayloadHandler;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaCastVisionPayload;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaBlockHistoryPayload;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaCastFeedbackPayload;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaVisionTextPayload;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class NanokaNetwork {
    public static final String NETWORK_VERSION = "1";

    private NanokaNetwork() {
    }

    public static void register(final RegisterPayloadHandlersEvent event) {
        PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);
        registrar.playToServer(NanokaCastVisionPayload.TYPE, NanokaCastVisionPayload.STREAM_CODEC,
                NanokaServerPayloadHandler::handleCastVisionOnMain);
        registrar.playToClient(NanokaBlockHistoryPayload.TYPE, NanokaBlockHistoryPayload.STREAM_CODEC,
                NanokaClientPayloadHandler::handleBlockHistoryOnMain);
        registrar.playToClient(NanokaCastFeedbackPayload.TYPE, NanokaCastFeedbackPayload.STREAM_CODEC,
                NanokaClientPayloadHandler::handleCastFeedbackOnMain);
        registrar.playToClient(NanokaVisionTextPayload.TYPE, NanokaVisionTextPayload.STREAM_CODEC,
                NanokaClientPayloadHandler::handleVisionTextOnMain);
    }
}
