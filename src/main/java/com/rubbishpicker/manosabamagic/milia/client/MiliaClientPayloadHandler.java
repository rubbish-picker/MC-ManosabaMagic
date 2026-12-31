package com.rubbishpicker.manosabamagic.milia.client;

import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaSwapEffectPayload;
import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaConsentRequestPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class MiliaClientPayloadHandler {
    private MiliaClientPayloadHandler() {
    }

    // Tag sync is now handled by CharacterRegistry

    public static void handleConsentRequestOnMain(final MiliaConsentRequestPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            MiliaClientState.setPendingConsent(payload.requestId(), payload.casterId(), payload.casterName(),
                    payload.expiresAtTick());
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null) {
                mc.player.displayClientMessage(
                        Component.literal("§d" + payload.casterName() + "向你伸出手。再次回应即可互换。"), true);
            }
        });
    }

    public static void handleSwapEffectOnMain(final MiliaSwapEffectPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            MiliaClientState.addSwapEffect(payload.player1Id());
            MiliaClientState.addSwapEffect(payload.player2Id());
        });
    }
}
