package com.rubbishpicker.manosabamagic.noa.network;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.noa.NoaPaintingHallucinationService;
import com.rubbishpicker.manosabamagic.noa.ml.NoaCocoPaintingRegistry;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationCastPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationSelectPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingClassificationQueryPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingClassificationResultPayload;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class NoaServerPayloadHandler {
    private NoaServerPayloadHandler() {
    }

    public static void handlePaintingClassificationQueryOnMain(final NoaPaintingClassificationQueryPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            ResourceLocation motive = payload.motive();
            byte status = 0;

            if (Config.NOA_SERVER.cocoPaintingClassifierEnabled.get()) {
                Boolean v = NoaCocoPaintingRegistry.getMotiveIsTarget(motive);
                if (v != null) {
                    status = v.booleanValue() ? (byte) 2 : (byte) 1;
                }
            }

            PacketDistributor.sendToPlayer(player, new NoaPaintingClassificationResultPayload(motive, status));
        });
    }

    public static void handlePaintingHallucinationSelectOnMain(final NoaPaintingHallucinationSelectPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                NoaPaintingHallucinationService.cycleSelection(player, payload.step());
            }
        });
    }

    public static void handlePaintingHallucinationCastOnMain(final NoaPaintingHallucinationCastPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                NoaPaintingHallucinationService.castAtLookTarget(player);
            }
        });
    }
}
