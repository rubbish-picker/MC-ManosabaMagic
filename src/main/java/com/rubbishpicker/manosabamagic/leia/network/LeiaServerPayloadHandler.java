package com.rubbishpicker.manosabamagic.leia.network;

import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.leia.LeiaGazeService;
import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaClearGazeMarkerPayload;
import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaCastPayload;
import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaPlaceGazeMarkerPayload;
import com.rubbishpicker.manosabamagic.leia.type.LeiaCastAction;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class LeiaServerPayloadHandler {
    private LeiaServerPayloadHandler() {
    }

    public static void handleCastOnMain(final LeiaCastPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            LeiaCastAction action = payload.action();
            if (action == LeiaCastAction.SINGLE) {
                LeiaGazeService.castSingle(player);
            } else if (action == LeiaCastAction.AOE_START) {
                LeiaGazeService.startAoe(player);
            } else if (action == LeiaCastAction.AOE_STOP) {
                LeiaGazeService.stopAoe(player);
            }
        });
    }

    public static void handlePlaceGazeMarkerOnMain(final LeiaPlaceGazeMarkerPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)
                    || !GenericRegistryTag.hasTag(player, "leia")) {
                return;
            }
            LeiaGazeService.setGazeMarker(player, payload.pos());
        });
    }

    public static void handleClearGazeMarkerOnMain(final LeiaClearGazeMarkerPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            LeiaGazeService.clearGazeMarker(player);
        });
    }
}
