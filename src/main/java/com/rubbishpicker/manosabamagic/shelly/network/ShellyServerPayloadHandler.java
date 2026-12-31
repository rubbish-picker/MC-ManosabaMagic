package com.rubbishpicker.manosabamagic.shelly.network;

import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.shelly.ShellyAbilityService;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyJumpKeyPayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyMagicKeyPayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellySetModePayload;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class ShellyServerPayloadHandler {
    private ShellyServerPayloadHandler() {
    }

    public static void handleSetModeOnMain(final ShellySetModePayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            // Verify player has Shelly tag
            if (!GenericRegistryTag.hasTag(player, "shelly")) {
                return;
            }

            ShellyAbilityService.setAttackMode(player, payload.attackMode());
        });
    }

    public static void handleMagicKeyOnMain(final ShellyMagicKeyPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            // Verify player has Shelly tag
            if (!GenericRegistryTag.hasTag(player, "shelly")) {
                return;
            }

            ShellyAbilityService.handleMagicKey(player, payload.pressed());
        });
    }

    public static void handleJumpKeyOnMain(final ShellyJumpKeyPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            if (!GenericRegistryTag.hasTag(player, "shelly")) {
                return;
            }

            ShellyAbilityService.handleJumpKey(player, payload.pressed());
        });
    }
}
