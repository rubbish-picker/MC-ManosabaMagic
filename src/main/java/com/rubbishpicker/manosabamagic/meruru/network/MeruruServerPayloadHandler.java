package com.rubbishpicker.manosabamagic.meruru.network;

import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.meruru.MeruruHealService;
import com.rubbishpicker.manosabamagic.meruru.MeruruWorldgitService;
import com.rubbishpicker.manosabamagic.meruru.network.payload.MeruruCastPayload;
import com.rubbishpicker.manosabamagic.meruru.type.CastType;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class MeruruServerPayloadHandler {
    private MeruruServerPayloadHandler() {
    }

    public static void handleCastOnMain(final MeruruCastPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            if (!GenericRegistryTag.hasTag(player, "meruru")) {
                return;
            }

            CastType castType = payload.castType();
            if (castType == CastType.SINGLE) {
                MeruruHealService.castSingle(player, payload.targetUUID());
            } else if (castType == CastType.AOE_START) {
                MeruruHealService.startAoe(player);
            } else if (castType == CastType.AOE_STOP) {
                MeruruHealService.stopAoe(player);
            } else if (castType == CastType.REWIND_BLOCK) {
                payload.targetPos().ifPresent(pos -> MeruruWorldgitService.castRewindBlock(player, pos));
            }
        });
    }
}
