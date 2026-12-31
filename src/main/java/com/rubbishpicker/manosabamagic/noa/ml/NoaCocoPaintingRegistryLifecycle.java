package com.rubbishpicker.manosabamagic.noa.ml;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.server.ServerStartingEvent;
import net.neoforged.neoforge.event.server.ServerStoppingEvent;

@EventBusSubscriber(modid = ManosabaMagic.MODID)
public final class NoaCocoPaintingRegistryLifecycle {
    private NoaCocoPaintingRegistryLifecycle() {
    }

    @SubscribeEvent
    public static void onServerStarting(ServerStartingEvent event) {
        NoaCocoPaintingRegistry.loadFromDisk();
    }

    @SubscribeEvent
    public static void onServerStopping(ServerStoppingEvent event) {
        NoaCocoPaintingRegistry.flushToDiskNow();
    }
}
