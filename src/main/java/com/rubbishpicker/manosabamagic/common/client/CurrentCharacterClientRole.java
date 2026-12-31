package com.rubbishpicker.manosabamagic.common.client;

import java.util.Optional;

import com.rubbishpicker.manosabamagic.common.RegisterService;

import net.minecraft.client.Minecraft;

public final class CurrentCharacterClientRole {
    private CurrentCharacterClientRole() {
    }

    public static boolean isCurrentRole(Minecraft mc, RegisterService.CharacterTag role, String fallbackTagName) {
        if (mc == null || mc.player == null || role == null) {
            return false;
        }

        Optional<RegisterService.CharacterTag> currentRole = CharacterRoleClientState.getRole(mc.player.getUUID());
        if (currentRole.isPresent()) {
            return currentRole.get() == role;
        }

        return fallbackTagName != null
                && GenericClientState.isKnownTag(fallbackTagName)
                && GenericClientState.hasTag(fallbackTagName);
    }
}