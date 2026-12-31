package com.rubbishpicker.manosabamagic.common.witchfactor.network;

import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchFactorClientPayloadHandler;
import com.rubbishpicker.manosabamagic.common.witchfactor.network.payload.WitchFactorDeltaHintPayload;
import com.rubbishpicker.manosabamagic.common.witchfactor.network.payload.WitchFactorSyncPayload;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class WitchFactorNetwork {
    public static final String NETWORK_VERSION = "2";

    private WitchFactorNetwork() {
    }

    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);
        registrar.playToClient(
                WitchFactorSyncPayload.TYPE,
                WitchFactorSyncPayload.STREAM_CODEC,
                WitchFactorClientPayloadHandler::handleSyncOnMain);
        registrar.playToClient(
                WitchFactorDeltaHintPayload.TYPE,
                WitchFactorDeltaHintPayload.STREAM_CODEC,
                WitchFactorClientPayloadHandler::handleDeltaHintOnMain);
    }
}
