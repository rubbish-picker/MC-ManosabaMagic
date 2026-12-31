package com.rubbishpicker.manosabamagic.common.network;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.alisa.network.AlisaNetwork;
import com.rubbishpicker.manosabamagic.common.character.CharacterRegistry;
import com.rubbishpicker.manosabamagic.coco.network.CocoNetwork;
import com.rubbishpicker.manosabamagic.ema.network.EmaNetwork;
import com.rubbishpicker.manosabamagic.hanna.network.HannaNetwork;
import com.rubbishpicker.manosabamagic.hiro.network.HiroNetwork;
import com.rubbishpicker.manosabamagic.leia.network.LeiaNetwork;
import com.rubbishpicker.manosabamagic.mago.network.MagoNetwork;
import com.rubbishpicker.manosabamagic.meruru.network.MeruruNetwork;
import com.rubbishpicker.manosabamagic.milia.network.MiliaNetwork;
import com.rubbishpicker.manosabamagic.nanoka.network.NanokaNetwork;
import com.rubbishpicker.manosabamagic.noa.network.NoaNetwork;
import com.rubbishpicker.manosabamagic.shelly.network.ShellyNetwork;
import com.rubbishpicker.manosabamagic.common.witchfactor.network.WitchFactorNetwork;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.network.event.RegisterPayloadHandlersEvent;

/**
 * Centralized network registration for all mod features.
 * This class coordinates the registration of all network payloads and handlers
 * for Coco, Noa, Ema, Hanna, Meruru, Milia, and Shelly features.
 */
@EventBusSubscriber(modid = ManosabaMagic.MODID)
public final class NetworkRegistry {
    private NetworkRegistry() {
    }

    @SubscribeEvent
    public static void registerPayloads(final RegisterPayloadHandlersEvent event) {
        ManosabaMagic.LOGGER.debug("Registering network payloads for ManosabaMagic");

        // Register generic character tag sync payloads
        final var registrar = event.registrar("1");
        CharacterRegistry.registerNetworkPayloads(registrar);

        // Register all feature-specific networks (non-tag-sync payloads)
        CocoNetwork.register(event);
        NoaNetwork.register(event);
        EmaNetwork.register(event);
        HannaNetwork.register(event);
        MagoNetwork.register(event);
        MeruruNetwork.register(event);
        MiliaNetwork.register(event);
        ShellyNetwork.register(event);
        AlisaNetwork.register(event);
        LeiaNetwork.register(event);
        HiroNetwork.register(event);
        NanokaNetwork.register(event);
        WitchFactorNetwork.register(event);

        ManosabaMagic.LOGGER.debug("Network payload registration complete");
    }
}
