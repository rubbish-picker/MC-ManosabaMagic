package com.rubbishpicker.manosabamagic.meruru.network;

import com.rubbishpicker.manosabamagic.meruru.network.payload.MeruruCastPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class MeruruNetwork {
    public static final String NETWORK_VERSION = "1";

    private MeruruNetwork() {
    }

    public static void register(final RegisterPayloadHandlersEvent event) {
        final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);
        registrar.playToServer(MeruruCastPayload.TYPE, MeruruCastPayload.STREAM_CODEC,
                MeruruServerPayloadHandler::handleCastOnMain);
    }
}
