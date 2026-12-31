package com.rubbishpicker.manosabamagic.hanna.network;

import com.rubbishpicker.manosabamagic.hanna.client.HannaClientPayloadHandler;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaActivateAbilityPayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaFloatStatePayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaHairBindBlockPayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaHairBindEntityPayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaHairReleasePayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaHairStatePayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaSpaceKeyPayload;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class HannaNetwork {
        public static final String NETWORK_VERSION = "1";

        private HannaNetwork() {
        }

        public static void register(final RegisterPayloadHandlersEvent event) {
                final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);

                // Tag sync is now handled by CharacterRegistry

                registrar.playToClient(HannaFloatStatePayload.TYPE, HannaFloatStatePayload.STREAM_CODEC,
                                HannaClientPayloadHandler::handleFloatStateOnMain);
                registrar.playToClient(HannaHairStatePayload.TYPE, HannaHairStatePayload.STREAM_CODEC,
                                HannaClientPayloadHandler::handleHairStateOnMain);

                registrar.playToServer(HannaActivateAbilityPayload.TYPE, HannaActivateAbilityPayload.STREAM_CODEC,
                                HannaServerPayloadHandler::handleActivateAbilityOnMain);
                registrar.playToServer(HannaSpaceKeyPayload.TYPE, HannaSpaceKeyPayload.STREAM_CODEC,
                                HannaServerPayloadHandler::handleSpaceKeyOnMain);
                registrar.playToServer(HannaHairBindEntityPayload.TYPE, HannaHairBindEntityPayload.STREAM_CODEC,
                                HannaServerPayloadHandler::handleHairBindEntityOnMain);
                registrar.playToServer(HannaHairBindBlockPayload.TYPE, HannaHairBindBlockPayload.STREAM_CODEC,
                                HannaServerPayloadHandler::handleHairBindBlockOnMain);
                registrar.playToServer(HannaHairReleasePayload.TYPE, HannaHairReleasePayload.STREAM_CODEC,
                                HannaServerPayloadHandler::handleHairReleaseOnMain);
        }
}
