package com.rubbishpicker.manosabamagic.ema.network;

import com.rubbishpicker.manosabamagic.ema.client.EmaClientPayloadHandler;
import com.rubbishpicker.manosabamagic.ema.network.payload.EmaActivateAbilityPayload;
import com.rubbishpicker.manosabamagic.ema.network.payload.EmaKillerPaintPayload;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class EmaNetwork {
        public static final String NETWORK_VERSION = "1";

        private EmaNetwork() {
        }

        public static void register(final RegisterPayloadHandlersEvent event) {
                final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);

                registrar.playToClient(EmaKillerPaintPayload.TYPE, EmaKillerPaintPayload.STREAM_CODEC,
                                EmaClientPayloadHandler::handleKillerPaintOnMain);
                registrar.playToServer(EmaActivateAbilityPayload.TYPE, EmaActivateAbilityPayload.STREAM_CODEC,
                                EmaServerPayloadHandler::handleActivateAbilityOnMain);
        }
}
