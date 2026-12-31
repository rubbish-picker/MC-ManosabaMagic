package com.rubbishpicker.manosabamagic.noa.network;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.noa.liquid.NoaLiquidCarryService;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaLiquidAdjustDistancePayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaLiquidStatusPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaLiquidToggleCarryPayload;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class NoaLiquidServerPayloadHandler {
    private NoaLiquidServerPayloadHandler() {
    }

    public static void handleToggleCarryOnMain(final NoaLiquidToggleCarryPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!GenericRegistryTag.hasTag(player, "noa")) {
                ManosabaMagic.LOGGER.warn("Player {} tried to toggle liquid carry without Noa tag",
                        player.getName());
                return;
            }

            if (payload.target() == null) {
                ManosabaMagic.LOGGER.warn("Player {} sent null target position", player.getName());
                return;
            }

            NoaLiquidCarryService.ToggleResult result = NoaLiquidCarryService.toggleCarry(player, payload.target());
            if (result == NoaLiquidCarryService.ToggleResult.STARTED) {
                var currentPos = NoaLiquidCarryService.getCurrentPos(player);
                PacketDistributor.sendToPlayer(player,
                        NoaLiquidStatusPayload.of(true, currentPos.orElse(null)));
            } else if (result == NoaLiquidCarryService.ToggleResult.STOPPED) {
                PacketDistributor.sendToPlayer(player, NoaLiquidStatusPayload.of(false));
            }
        });
    }

    public static void handleAdjustDistanceOnMain(final NoaLiquidAdjustDistancePayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!GenericRegistryTag.hasTag(player, "noa")) {
                ManosabaMagic.LOGGER.warn("Player {} tried to adjust liquid distance without Noa tag",
                        player.getName());
                return;
            }

            int deltaSteps = payload.deltaSteps();
            if (Math.abs(deltaSteps) > 10) {
                ManosabaMagic.LOGGER.warn("Player {} sent excessive deltaSteps: {}",
                        player.getName(), deltaSteps);
                return;
            }

            NoaLiquidCarryService.adjustDistance(player, deltaSteps);
        });
    }
}
