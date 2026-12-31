package com.rubbishpicker.manosabamagic.nanoka.network;

import com.rubbishpicker.manosabamagic.nanoka.NanokaVisionService;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaCastVisionPayload;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class NanokaServerPayloadHandler {
    private NanokaServerPayloadHandler() {
    }

    public static void handleCastVisionOnMain(final NanokaCastVisionPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            NanokaVisionService.handleCastRequest(player);
        });
    }
}
