package com.rubbishpicker.manosabamagic.mago.network;

import com.rubbishpicker.manosabamagic.mago.client.MagoClientPayloadHandler;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoBlockedAuraSyncPayload;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoCastPayload;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoMarkPayload;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoPlaySoundPayload;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoSyncPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class MagoNetwork {
    public static final String NETWORK_VERSION = "1";

    private MagoNetwork() {
    }

    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);

        registrar.playToClient(MagoSyncPayload.TYPE, MagoSyncPayload.STREAM_CODEC,
                MagoClientPayloadHandler::handleSyncOnMain);
        registrar.playToClient(MagoBlockedAuraSyncPayload.TYPE, MagoBlockedAuraSyncPayload.STREAM_CODEC,
                MagoClientPayloadHandler::handleBlockedAuraSyncOnMain);
        registrar.playToClient(MagoPlaySoundPayload.TYPE, MagoPlaySoundPayload.STREAM_CODEC,
                MagoClientPayloadHandler::handlePlaySoundOnMain);

        registrar.playToServer(MagoCastPayload.TYPE, MagoCastPayload.STREAM_CODEC,
                MagoServerPayloadHandler::handleCastOnMain);
        registrar.playToServer(MagoMarkPayload.TYPE, MagoMarkPayload.STREAM_CODEC,
                MagoServerPayloadHandler::handleMarkOnMain);
    }
}
