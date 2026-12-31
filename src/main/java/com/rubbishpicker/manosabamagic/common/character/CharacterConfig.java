package com.rubbishpicker.manosabamagic.common.character;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.minecraft.resources.ResourceLocation;

/**
 * Configuration for a character in the mod.
 * Encapsulates all character-specific information needed for tag
 * synchronization.
 */
public final class CharacterConfig {
    private final String characterName;
    private final String tagName;
    private final ResourceLocation payloadId;

    /**
     * Create a character configuration from a character name.
     * Automatically generates tag name and payload ID following naming conventions.
     *
     * @param characterName The character name (e.g., "coco", "shelly")
     */
    public CharacterConfig(String characterName) {
        this.characterName = characterName;
        this.tagName = ManosabaMagic.MODID + "_" + characterName;
        this.payloadId = ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, characterName + "_tag_sync");
    }

    public String getCharacterName() {
        return characterName;
    }

    public String getTagName() {
        return tagName;
    }

    public ResourceLocation getPayloadId() {
        return payloadId;
    }

    @Override
    public String toString() {
        return "CharacterConfig{" +
                "characterName='" + characterName + '\'' +
                ", tagName='" + tagName + '\'' +
                ", payloadId=" + payloadId +
                '}';
    }
}
