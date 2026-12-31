package com.rubbishpicker.manosabamagic.shelly.network;

import com.rubbishpicker.manosabamagic.shelly.client.ShellyClientPayloadHandler;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyDashStatePayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyExplosionEffectPayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyJumpKeyPayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyMagicKeyPayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellySetModePayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyShockwaveEffectPayload;

import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

public final class ShellyNetwork {
        public static final String NETWORK_VERSION = "5";

        private ShellyNetwork() {
        }

        public static void register(final RegisterPayloadHandlersEvent event) {
                final PayloadRegistrar registrar = event.registrar(NETWORK_VERSION);

                // Tag sync is now handled by CharacterRegistry
                registrar.playToClient(ShellyShockwaveEffectPayload.TYPE, ShellyShockwaveEffectPayload.STREAM_CODEC,
                                ShellyClientPayloadHandler::handleShockwaveEffectOnMain);
                registrar.playToClient(ShellyExplosionEffectPayload.TYPE, ShellyExplosionEffectPayload.STREAM_CODEC,
                                ShellyClientPayloadHandler::handleExplosionEffectOnMain);
                registrar.playToClient(ShellyDashStatePayload.TYPE, ShellyDashStatePayload.STREAM_CODEC,
                                ShellyClientPayloadHandler::handleDashStateOnMain);

                registrar.playToServer(ShellySetModePayload.TYPE, ShellySetModePayload.STREAM_CODEC,
                                ShellyServerPayloadHandler::handleSetModeOnMain);
                registrar.playToServer(ShellyMagicKeyPayload.TYPE, ShellyMagicKeyPayload.STREAM_CODEC,
                                ShellyServerPayloadHandler::handleMagicKeyOnMain);
                registrar.playToServer(ShellyJumpKeyPayload.TYPE, ShellyJumpKeyPayload.STREAM_CODEC,
                                ShellyServerPayloadHandler::handleJumpKeyOnMain);
        }
}
