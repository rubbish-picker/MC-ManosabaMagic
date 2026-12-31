package com.rubbishpicker.manosabamagic.anan;

import com.rubbishpicker.manosabamagic.anan.spell.AnanPythonResolverLifecycle;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

/**
 * Server lifecycle hooks for Anan python sidecar process.
 */
public final class AnanPythonLifecycleEvents {
    private AnanPythonLifecycleEvents() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        AnanPythonResolverLifecycle.start();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        AnanPythonResolverLifecycle.stop();
    }
}
