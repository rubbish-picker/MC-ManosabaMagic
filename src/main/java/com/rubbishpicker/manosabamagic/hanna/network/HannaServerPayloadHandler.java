package com.rubbishpicker.manosabamagic.hanna.network;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.hanna.HannaHairControlService;
import com.rubbishpicker.manosabamagic.hanna.HannaFloatService;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaActivateAbilityPayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaHairBindBlockPayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaHairBindEntityPayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaHairReleasePayload;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaSpaceKeyPayload;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class HannaServerPayloadHandler {
    private HannaServerPayloadHandler() {
    }

    public static void handleActivateAbilityOnMain(final HannaActivateAbilityPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            // Verify player has Hanna tag
            if (!GenericRegistryTag.hasTag(player, "hanna")) {
                ManosabaMagic.LOGGER.warn("Player {} tried to activate Hanna ability without tag",
                        player.getName().getString());
                return;
            }

            HannaFloatService.setAbilityActive(player, payload.active());
            ManosabaMagic.LOGGER.debug("Hanna {} {} ability",
                    player.getName().getString(),
                    payload.active() ? "activated" : "deactivated");
        });
    }

    public static void handleSpaceKeyOnMain(final HannaSpaceKeyPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            // Verify player has Hanna tag and ability is active
            if (!GenericRegistryTag.hasTag(player, "hanna")) {
                return;
            }

            if (!HannaFloatService.isAbilityActive(player)) {
                return;
            }

            HannaFloatService.setSpaceKeyPressed(player, payload.pressed());
        });
    }

    public static void handleHairBindEntityOnMain(final HannaHairBindEntityPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                HannaHairControlService.toggleEntity(player, payload.entityId());
            }
        });
    }

    public static void handleHairBindBlockOnMain(final HannaHairBindBlockPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                HannaHairControlService.toggleBlock(player, payload.pos());
            }
        });
    }

    public static void handleHairReleaseOnMain(final HannaHairReleasePayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (context.player() instanceof ServerPlayer player) {
                HannaHairControlService.clearState(player, false);
            }
        });
    }
}
