package com.rubbishpicker.manosabamagic.alisa.network;

import com.rubbishpicker.manosabamagic.alisa.network.payload.AlisaMagicKeyPayload;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class AlisaNetwork {
    public static final String NETWORK_VERSION = "1";

    private AlisaNetwork() {
    }

    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);
        registrar.playToServer(AlisaMagicKeyPayload.TYPE, AlisaMagicKeyPayload.STREAM_CODEC,
                AlisaServerPayloadHandler::handleMagicKeyOnMain);
    }
}
