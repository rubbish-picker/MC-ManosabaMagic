package com.rubbishpicker.manosabamagic.common.witchfactor.client;

import com.rubbishpicker.manosabamagic.common.witchfactor.network.payload.WitchFactorDeltaHintPayload;
import com.rubbishpicker.manosabamagic.common.witchfactor.network.payload.WitchFactorSyncPayload;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class WitchFactorClientPayloadHandler {
    private WitchFactorClientPayloadHandler() {
    }

    public static void handleSyncOnMain(final WitchFactorSyncPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            long gameTick = mc.level != null ? mc.level.getGameTime() : 0L;
            WitchFactorClientState.updateFromServer(
                    payload.score(),
                    payload.stage(),
                    payload.seed(),
                    payload.stageChanged(),
                    payload.criticalRemainingTicks(),
                    payload.criticalTotalTicks(),
                    payload.criticalOverlayTicks(),
                    gameTick);
        });
    }

    public static void handleDeltaHintOnMain(final WitchFactorDeltaHintPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            Minecraft mc = Minecraft.getInstance();
            long gameTick = mc.level != null ? mc.level.getGameTime() : 0L;
            WitchFactorClientState.showDeltaHint(payload.direction(), payload.durationTicks(), gameTick);
        });
    }
}
