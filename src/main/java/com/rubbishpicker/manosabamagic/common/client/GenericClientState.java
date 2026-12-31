package com.rubbishpicker.manosabamagic.common.client;

import com.rubbishpicker.manosabamagic.common.character.CharacterConfig;

import java.util.HashMap;
import java.util.Map;
import java.util.function.BiConsumer;

/**
 * Generic client state manager for character tags.
 * Stores tag status for all registered characters on the client side.
 */
public final class GenericClientState {
    private static final Map<String, CharacterState> CHARACTER_STATES = new HashMap<>();

    private GenericClientState() {
    }

    /**
     * Register a character for client state tracking.
     * 
     * @param config       The character configuration
     * @param onTagChanged Optional callback when tag state changes (can be null)
     */
    public static void register(CharacterConfig config, BiConsumer<Boolean, Boolean> onTagChanged) {
        CHARACTER_STATES.put(config.getCharacterName(), new CharacterState(onTagChanged));
    }

    /**
     * Register a character for client state tracking without callback.
     * 
     * @param config The character configuration
     */
    public static void register(CharacterConfig config) {
        register(config, null);
    }

    public static void setTagChangedCallback(String characterName, BiConsumer<Boolean, Boolean> onTagChanged) {
        CharacterState state = CHARACTER_STATES.get(characterName);
        if (state != null) {
            state.setOnTagChanged(onTagChanged);
        }
    }

    /**
     * Set the tag status for a character.
     * 
     * @param characterName The character name
     * @param hasTag        Whether the player has the tag
     */
    public static void setTag(String characterName, boolean hasTag) {
        CharacterState state = CHARACTER_STATES.get(characterName);
        if (state != null) {
            state.setTag(hasTag);
        }
    }

    /**
     * Check if the player has a character's tag.
     * 
     * @param characterName The character name
     * @return true if the player has the tag
     */
    public static boolean hasTag(String characterName) {
        CharacterState state = CHARACTER_STATES.get(characterName);
        return state != null && state.hasTag();
    }

    /**
     * Check if the tag status is known (has been synced from server).
     * 
     * @param characterName The character name
     * @return true if the tag status is known
     */
    public static boolean isKnownTag(String characterName) {
        CharacterState state = CHARACTER_STATES.get(characterName);
        return state != null && state.isKnown();
    }

    /**
     * Internal class to track state for a single character.
     */
    private static class CharacterState {
        private boolean hasTag = false;
        private boolean known = false;
        private BiConsumer<Boolean, Boolean> onTagChanged;

        CharacterState(BiConsumer<Boolean, Boolean> onTagChanged) {
            this.onTagChanged = onTagChanged;
        }

        void setOnTagChanged(BiConsumer<Boolean, Boolean> onTagChanged) {
            this.onTagChanged = onTagChanged;
        }

        void setTag(boolean hasTag) {
            boolean oldValue = this.hasTag;
            this.hasTag = hasTag;
            this.known = true;

            if (onTagChanged != null) {
                onTagChanged.accept(oldValue, hasTag);
            }
        }

        boolean hasTag() {
            return hasTag;
        }

        boolean isKnown() {
            return known;
        }
    }
}
