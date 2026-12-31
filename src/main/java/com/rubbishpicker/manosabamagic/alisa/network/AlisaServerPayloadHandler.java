package com.rubbishpicker.manosabamagic.alisa.network;

import com.rubbishpicker.manosabamagic.alisa.AlisaFireService;
import com.rubbishpicker.manosabamagic.alisa.network.payload.AlisaMagicKeyPayload;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class AlisaServerPayloadHandler {
    private AlisaServerPayloadHandler() {
    }

    public static void handleMagicKeyOnMain(final AlisaMagicKeyPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            AlisaFireService.handleMagicKey(player, payload.pressed());
        });
    }
}
