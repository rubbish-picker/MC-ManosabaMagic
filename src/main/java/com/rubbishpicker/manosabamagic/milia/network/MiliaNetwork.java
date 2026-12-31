package com.rubbishpicker.manosabamagic.milia.network;

import com.rubbishpicker.manosabamagic.milia.client.MiliaClientPayloadHandler;
import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaCastSwapPayload;
import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaConsentReplyPayload;
import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaConsentRequestPayload;
import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaSwapEffectPayload;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class MiliaNetwork {
        public static final String NETWORK_VERSION = "1";

        private MiliaNetwork() {
        }

        public static void register(final RegisterPayloadHandlersEvent event) {
                final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);

                // Tag sync is now handled by CharacterRegistry
                registrar.playToClient(MiliaConsentRequestPayload.TYPE, MiliaConsentRequestPayload.STREAM_CODEC,
                                MiliaClientPayloadHandler::handleConsentRequestOnMain);
                registrar.playToClient(MiliaSwapEffectPayload.TYPE, MiliaSwapEffectPayload.STREAM_CODEC,
                                MiliaClientPayloadHandler::handleSwapEffectOnMain);

                registrar.playToServer(MiliaCastSwapPayload.TYPE, MiliaCastSwapPayload.STREAM_CODEC,
                                MiliaServerPayloadHandler::handleCastSwapOnMain);
                registrar.playToServer(MiliaConsentReplyPayload.TYPE, MiliaConsentReplyPayload.STREAM_CODEC,
                                MiliaServerPayloadHandler::handleConsentReplyOnMain);
        }
}
