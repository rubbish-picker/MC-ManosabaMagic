package com.rubbishpicker.manosabamagic.leia.network;

import com.rubbishpicker.manosabamagic.leia.client.LeiaClientPayloadHandler;
import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaClearGazeMarkerPayload;
import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaCastPayload;
import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaGazePullPayload;
import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaPlaceGazeMarkerPayload;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class LeiaNetwork {
    public static final String NETWORK_VERSION = "1";

    private LeiaNetwork() {
    }

    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);
        registrar.playToServer(LeiaCastPayload.TYPE, LeiaCastPayload.STREAM_CODEC,
                LeiaServerPayloadHandler::handleCastOnMain);
        registrar.playToServer(LeiaPlaceGazeMarkerPayload.TYPE, LeiaPlaceGazeMarkerPayload.STREAM_CODEC,
                LeiaServerPayloadHandler::handlePlaceGazeMarkerOnMain);
        registrar.playToServer(LeiaClearGazeMarkerPayload.TYPE, LeiaClearGazeMarkerPayload.STREAM_CODEC,
                LeiaServerPayloadHandler::handleClearGazeMarkerOnMain);
        registrar.playToClient(LeiaGazePullPayload.TYPE, LeiaGazePullPayload.STREAM_CODEC,
                LeiaClientPayloadHandler::handleGazePullOnMain);
    }
}
