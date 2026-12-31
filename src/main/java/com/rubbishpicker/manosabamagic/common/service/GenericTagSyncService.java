package com.rubbishpicker.manosabamagic.common.service;

import com.rubbishpicker.manosabamagic.common.character.CharacterConfig;
import com.rubbishpicker.manosabamagic.common.network.payload.GenericTagSyncPayload;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

import java.util.HashMap;
import java.util.Map;

/**
 * Generic tag synchronization service that works for any character.
 * Eliminates the need for character-specific TagSyncService classes.
 * 
 * <p>
 * Usage example:
 * 
 * <pre>
 * {@code
 * // In your character's initialization
 * CharacterConfig config = new CharacterConfig("coco");
 * GenericTagSyncService.register(config);
 * 
 * // In your EventBusSubscriber
 * &#64;SubscribeEvent
 * public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
 *     GenericTagSyncService.handlePlayerLoggedIn(event);
 * }
 * 
 * @SubscribeEvent
 * public static void onServerTick(ServerTickEvent.Post event) {
 *     GenericTagSyncService.handleServerTick(event);
 * }
 * }
 * </pre>
 */
public final class GenericTagSyncService {
    private static final int DEFAULT_SYNC_INTERVAL = 20; // 1 second
    private static final Map<String, CharacterTagSync> REGISTERED_CHARACTERS = new HashMap<>();

    private GenericTagSyncService() {
    }

    /**
     * Register a character for tag synchronization.
     * 
     * @param config The character configuration
     */
    public static void register(CharacterConfig config) {
        register(config, DEFAULT_SYNC_INTERVAL);
    }

    /**
     * Register a character for tag synchronization with custom sync interval.
     * 
     * @param config       The character configuration
     * @param syncInterval Ticks between sync checks
     */
    public static void register(CharacterConfig config, int syncInterval) {
        REGISTERED_CHARACTERS.put(config.getCharacterName(), new CharacterTagSync(config, syncInterval));
    }

    /**
     * Handle player login event for all registered characters.
     * Call this from a static @SubscribeEvent method.
     */
    public static void handlePlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer serverPlayer) {
            REGISTERED_CHARACTERS.values().forEach(sync -> sync.syncToPlayer(serverPlayer));
        }
    }

    /**
     * Handle server tick event for all registered characters.
     * Call this from a static @SubscribeEvent method.
     */
    public static void handleServerTick(ServerTickEvent.Post event) {
        REGISTERED_CHARACTERS.values().forEach(CharacterTagSync::tick);
    }

    public static void syncAllToPlayer(ServerPlayer player) {
        REGISTERED_CHARACTERS.values().forEach(sync -> sync.syncToPlayer(player));
    }

    /**
     * Internal class to manage synchronization for a single character.
     */
    private static class CharacterTagSync {
        private final CharacterConfig config;
        private final int syncInterval;
        private final Map<ServerPlayer, Boolean> lastKnownStates = new HashMap<>();
        private int tickCounter = 0;

        CharacterTagSync(CharacterConfig config, int syncInterval) {
            this.config = config;
            this.syncInterval = syncInterval;
        }

        void tick() {
            tickCounter++;
            if (tickCounter >= syncInterval) {
                tickCounter = 0;
                checkAndSyncAll();
            }
        }

        void checkAndSyncAll() {
            lastKnownStates.entrySet().removeIf(entry -> {
                ServerPlayer player = entry.getKey();
                if (player.hasDisconnected()) {
                    return true;
                }

                boolean currentState = hasTag(player);
                Boolean lastState = entry.getValue();

                if (lastState == null || lastState != currentState) {
                    syncToPlayer(player);
                }
                return false;
            });
        }

        void syncToPlayer(ServerPlayer player) {
            boolean hasTag = hasTag(player);
            lastKnownStates.put(player, hasTag);

            GenericTagSyncPayload payload = new GenericTagSyncPayload(hasTag, config);
            PacketDistributor.sendToPlayer(player, payload);
        }

        boolean hasTag(Player player) {
            return player.getTags().contains(config.getTagName());
        }
    }
}

