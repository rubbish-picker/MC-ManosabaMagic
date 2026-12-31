package com.rubbishpicker.manosabamagic.common.character;

import com.rubbishpicker.manosabamagic.common.client.GenericClientState;
import com.rubbishpicker.manosabamagic.common.client.CharacterRoleClientState;
import com.rubbishpicker.manosabamagic.common.network.payload.GenericTagSyncPayload;
import com.rubbishpicker.manosabamagic.common.network.payload.CharacterRoleSyncPayload;
import com.rubbishpicker.manosabamagic.common.service.GenericTagSyncService;
import net.neoforged.neoforge.network.handling.IPayloadContext;
import net.neoforged.neoforge.network.registration.PayloadRegistrar;

import java.util.ArrayList;
import java.util.List;
import java.util.function.BiConsumer;

/**
 * Central registry for all characters in the mod.
 * Manages character registration, network setup, and tag synchronization.
 * 
 * <p>
 * Usage:
 * 
 * <pre>{@code
 * // During mod initialization
 * CharacterRegistry.registerCharacter("coco");
 * CharacterRegistry.registerCharacter("shelly");
 * 
 * // During network registration
 * CharacterRegistry.registerNetworkPayloads(registrar);
 * 
 * // In EventBusSubscriber
 * &#64;SubscribeEvent
 * public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
 *     CharacterRegistry.handlePlayerLoggedIn(event);
 * }
 * }</pre>
 */
public final class CharacterRegistry {
    private static final List<CharacterConfig> REGISTERED_CHARACTERS = new ArrayList<>();

    private CharacterRegistry() {
    }

    /**
     * Register a character with default settings.
     * 
     * @param characterName The character name (e.g., "coco", "shelly")
     * @return The created CharacterConfig
     */
    public static CharacterConfig registerCharacter(String characterName) {
        return registerCharacter(characterName, null);
    }

    /**
     * Register a character with a custom tag change callback.
     * 
     * @param characterName The character name
     * @param onTagChanged  Callback when tag state changes on client (oldValue,
     *                      newValue)
     * @return The created CharacterConfig
     */
    public static CharacterConfig registerCharacter(String characterName, BiConsumer<Boolean, Boolean> onTagChanged) {
        CharacterConfig config = new CharacterConfig(characterName);
        REGISTERED_CHARACTERS.add(config);

        // Register for server-side tag sync
        GenericTagSyncService.register(config);

        // Register for client-side state tracking
        GenericClientState.register(config, onTagChanged);

        return config;
    }

    public static void setClientTagChangedCallback(String characterName, BiConsumer<Boolean, Boolean> onTagChanged) {
        GenericClientState.setTagChangedCallback(characterName, onTagChanged);
    }

    /**
     * Register all character network payloads.
     * Call this during the RegisterPayloadHandlersEvent.
     * 
     * @param registrar The payload registrar
     */
    public static void registerNetworkPayloads(PayloadRegistrar registrar) {
        for (CharacterConfig config : REGISTERED_CHARACTERS) {
            registrar.playToClient(
                    GenericTagSyncPayload.createType(config),
                    GenericTagSyncPayload.createStreamCodec(config),
                    (payload, context) -> handleTagSyncOnClient(payload, context));
        }
        registrar.playToClient(
                CharacterRoleSyncPayload.TYPE,
                CharacterRoleSyncPayload.STREAM_CODEC,
                (payload, context) -> handleRoleSyncOnClient(payload, context));
    }

    /**
     * Handle tag sync payload on client.
     */
    private static void handleTagSyncOnClient(GenericTagSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            GenericClientState.setTag(payload.config().getCharacterName(), payload.hasTag());
        });
    }

    private static void handleRoleSyncOnClient(CharacterRoleSyncPayload payload, IPayloadContext context) {
        context.enqueueWork(() -> {
            CharacterRoleClientState.setRole(payload.playerId(), payload.role());
        });
    }

    /**
     * Get all registered characters.
     * 
     * @return List of registered character configs
     */
    public static List<CharacterConfig> getRegisteredCharacters() {
        return new ArrayList<>(REGISTERED_CHARACTERS);
    }

    /**
     * Get a character config by name.
     * 
     * @param characterName The character name
     * @return The character config, or null if not found
     */
    public static CharacterConfig getCharacter(String characterName) {
        return REGISTERED_CHARACTERS.stream()
                .filter(config -> config.getCharacterName().equals(characterName))
                .findFirst()
                .orElse(null);
    }
}
