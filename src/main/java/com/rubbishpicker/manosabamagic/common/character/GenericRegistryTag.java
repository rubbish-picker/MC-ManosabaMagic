package com.rubbishpicker.manosabamagic.common.character;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.minecraft.world.entity.player.Player;

/**
 * Generic registry tag utilities for all characters.
 * Provides a unified way to check if a player has a character tag.
 * 
 * <p>
 * Usage:
 * 
 * <pre>{@code
 * // Check if player has a character tag
 * if (GenericRegistryTag.hasTag(player, "coco")) {
 *     // Player has coco tag
 * }
 * 
 * // Get the tag name for a character
 * String tagName = GenericRegistryTag.getTagName("coco");
 * // Returns: "manosabamagic_coco"
 * }</pre>
 */
public final class GenericRegistryTag {

    private GenericRegistryTag() {
    }

    /**
     * Get the tag name for a character.
     * 
     * @param characterName The character name (e.g., "coco", "shelly")
     * @return The full tag name (e.g., "manosabamagic_coco")
     */
    public static String getTagName(String characterName) {
        return ManosabaMagic.MODID + "_" + characterName;
    }

    /**
     * Check if a player has a character tag.
     * 
     * @param player        The player to check
     * @param characterName The character name (e.g., "coco", "shelly")
     * @return true if the player has the tag
     */
    public static boolean hasTag(Player player, String characterName) {
        return player.getTags().contains(getTagName(characterName));
    }

    /**
     * Check if a player is eligible for a character (has tag, not spectator, not
     * invisible).
     * 
     * @param player        The player to check
     * @param characterName The character name
     * @return true if the player is eligible
     */
    public static boolean isEligible(Player player, String characterName) {
        return hasTag(player, characterName) && !player.isSpectator() && !player.isInvisible();
    }
}
