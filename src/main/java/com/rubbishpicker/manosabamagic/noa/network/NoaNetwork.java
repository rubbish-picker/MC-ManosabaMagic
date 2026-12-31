package com.rubbishpicker.manosabamagic.noa.network;

import com.rubbishpicker.manosabamagic.noa.client.NoaClientPayloadHandler;
import com.rubbishpicker.manosabamagic.noa.client.NoaAiClientPayloadHandler;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingClassificationQueryPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingClassificationResultPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationCastPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationSelectPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationSelectionPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationSyncPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaLiquidAdjustDistancePayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaLiquidStatusPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaLiquidToggleCarryPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaAiGenerateRequestPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaAiGenerateResultPayload;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class NoaNetwork {
        public static final String NETWORK_VERSION = "1";

        private NoaNetwork() {
        }

        public static void register(final RegisterPayloadHandlersEvent event) {
                final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);

                // Tag sync (NoaAccessSyncPayload) is now handled by CharacterRegistry

                registrar.playToServer(NoaPaintingClassificationQueryPayload.TYPE,
                                NoaPaintingClassificationQueryPayload.STREAM_CODEC,
                                NoaServerPayloadHandler::handlePaintingClassificationQueryOnMain);

                registrar.playToClient(NoaPaintingClassificationResultPayload.TYPE,
                                NoaPaintingClassificationResultPayload.STREAM_CODEC,
                                NoaClientPayloadHandler::handlePaintingClassificationResultOnMain);

                registrar.playToServer(NoaPaintingHallucinationSelectPayload.TYPE,
                                NoaPaintingHallucinationSelectPayload.STREAM_CODEC,
                                NoaServerPayloadHandler::handlePaintingHallucinationSelectOnMain);

                registrar.playToServer(NoaPaintingHallucinationCastPayload.TYPE,
                                NoaPaintingHallucinationCastPayload.STREAM_CODEC,
                                NoaServerPayloadHandler::handlePaintingHallucinationCastOnMain);

                registrar.playToClient(NoaPaintingHallucinationSelectionPayload.TYPE,
                                NoaPaintingHallucinationSelectionPayload.STREAM_CODEC,
                                NoaClientPayloadHandler::handlePaintingHallucinationSelectionOnMain);

                registrar.playToClient(NoaPaintingHallucinationSyncPayload.TYPE,
                                NoaPaintingHallucinationSyncPayload.STREAM_CODEC,
                                NoaClientPayloadHandler::handlePaintingHallucinationSyncOnMain);

                registrar.playToServer(NoaLiquidToggleCarryPayload.TYPE,
                                NoaLiquidToggleCarryPayload.STREAM_CODEC,
                                NoaLiquidServerPayloadHandler::handleToggleCarryOnMain);

                registrar.playToServer(NoaLiquidAdjustDistancePayload.TYPE,
                                NoaLiquidAdjustDistancePayload.STREAM_CODEC,
                                NoaLiquidServerPayloadHandler::handleAdjustDistanceOnMain);

                registrar.playToClient(NoaLiquidStatusPayload.TYPE,
                                NoaLiquidStatusPayload.STREAM_CODEC,
                                NoaClientPayloadHandler::handleNoaLiquidStatusOnMain);

                registrar.playToServer(NoaAiGenerateRequestPayload.TYPE,
                                NoaAiGenerateRequestPayload.STREAM_CODEC,
                                NoaAiServerPayloadHandler::handleGenerateOnMain);

                registrar.playToClient(NoaAiGenerateResultPayload.TYPE,
                                NoaAiGenerateResultPayload.STREAM_CODEC,
                                NoaAiClientPayloadHandler::handleGenerateResultOnMain);
        }
}
