package com.rubbishpicker.manosabamagic.common.character;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.service.GenericTagSyncService;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Unified event handler for all character tag synchronization.
 * Eliminates the need for character-specific event handlers.
 */
@EventBusSubscriber(modid = ManosabaMagic.MODID)
public final class CharacterTagSyncEvents {

    private CharacterTagSyncEvents() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        GenericTagSyncService.handlePlayerLoggedIn(event);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        GenericTagSyncService.handleServerTick(event);
    }
}
