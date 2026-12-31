package com.rubbishpicker.manosabamagic.noa.client;

import com.rubbishpicker.manosabamagic.noa.network.payload.NoaLiquidStatusPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationSelectionPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationSyncPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingClassificationResultPayload;
import net.minecraft.client.Minecraft;
import net.minecraft.network.chat.Component;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class NoaClientPayloadHandler {
    private NoaClientPayloadHandler() {
    }

    // Tag sync is now handled by CharacterRegistry

    public static void handlePaintingClassificationResultOnMain(final NoaPaintingClassificationResultPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            NoaPaintingClassificationClientState.setStatus(payload.motive(), payload.status());
        });
    }

    public static void handleNoaLiquidStatusOnMain(final NoaLiquidStatusPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            NoaLiquidClientState.setCarrying(payload.carrying());
            NoaLiquidRenderEvents.updateCarriedBlockPos(payload);

            Minecraft mc = Minecraft.getInstance();
            if (mc.gui != null) {
                Component msg = Component.translatable(
                        payload.carrying() ? "manosabamagic.noa.liquid_carrying" : "manosabamagic.noa.liquid_dropped");
                mc.gui.setOverlayMessage(msg, false);
            }
        });
    }

    public static void handlePaintingHallucinationSelectionOnMain(
            final NoaPaintingHallucinationSelectionPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            NoaPaintingHallucinationClientState.setSelection(payload.motive(), payload.index(), payload.total());
            Minecraft mc = Minecraft.getInstance();
            if (mc.player != null && payload.motive() != null) {
                mc.player.displayClientMessage(Component.literal("§b画作：" + payload.motive()), true);
            } else if (mc.player != null) {
                mc.player.displayClientMessage(Component.literal("§b没有读到自己的画。"), true);
            }
        });
    }

    public static void handlePaintingHallucinationSyncOnMain(final NoaPaintingHallucinationSyncPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            long gameTime = mc.level == null ? 0L : mc.level.getGameTime();
            NoaPaintingHallucinationClientState.showHallucination(payload.motive(), gameTime,
                    payload.durationTicks());
        });
    }
}
