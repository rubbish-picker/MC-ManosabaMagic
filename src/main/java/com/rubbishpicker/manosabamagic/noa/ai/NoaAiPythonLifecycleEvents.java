package com.rubbishpicker.manosabamagic.noa.ai;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

public final class NoaAiPythonLifecycleEvents {
    private NoaAiPythonLifecycleEvents() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        NoaAiPythonLifecycle.start();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        NoaAiPythonLifecycle.stop();
    }
}
