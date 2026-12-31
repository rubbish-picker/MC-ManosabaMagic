package com.rubbishpicker.manosabamagic.mago.network;

import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.mago.MagoSoundService;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoCastPayload;
import com.rubbishpicker.manosabamagic.mago.network.payload.MagoMarkPayload;
import com.rubbishpicker.manosabamagic.mago.type.MagoMarkAction;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class MagoServerPayloadHandler {
    private MagoServerPayloadHandler() {
    }

    public static void handleCastOnMain(final MagoCastPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!GenericRegistryTag.hasTag(player, "mago")) {
                return;
            }
            if (MagoSoundService.isSelectedVoice(player)) {
                MagoSoundService.toggleVoiceMimic(player);
            } else {
                MagoSoundService.castSelectedSound(player);
            }
        });
    }

    public static void handleMarkOnMain(final MagoMarkPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!GenericRegistryTag.hasTag(player, "mago")) {
                return;
            }

            MagoMarkAction action = payload.action();
            String soundId = payload.soundId();
            if (action == MagoMarkAction.TOGGLE_FAVORITE) {
                MagoSoundService.toggleFavorite(player, soundId);
            } else if (action == MagoMarkAction.TOGGLE_BLOCKED) {
                MagoSoundService.toggleBlocked(player, soundId);
            } else if (action == MagoMarkAction.SET_SELECTED) {
                MagoSoundService.setSelected(player, soundId);
            } else if (action == MagoMarkAction.CLEAR_SELECTED) {
                MagoSoundService.clearSelected(player);
            }
        });
    }
}
