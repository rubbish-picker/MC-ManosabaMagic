package com.rubbishpicker.manosabamagic.milia.network;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.milia.MiliaTagSwapService;
import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaCastSwapPayload;
import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaConsentReplyPayload;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class MiliaServerPayloadHandler {
    private MiliaServerPayloadHandler() {
    }

    public static void handleCastSwapOnMain(final MiliaCastSwapPayload payload,
            final IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }

            if (!GenericRegistryTag.hasTag(player, "milia")) {
                ManosabaMagic.LOGGER.warn("Player {} tried to cast Milia swap without tag",
                        player.getName());
                return;
            }

            MiliaTagSwapService.trySwapWithLookTarget(player);
        });
    }

    public static void handleConsentReplyOnMain(final MiliaConsentReplyPayload payload,
            final IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer player)) {
                return;
            }
            MiliaTagSwapService.acceptConsent(player, payload.requestId());
        });
    }
}
