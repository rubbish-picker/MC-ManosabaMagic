package com.rubbishpicker.manosabamagic.noa.client;

import com.rubbishpicker.manosabamagic.common.KeyMappings;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchFactorClientState;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationCastPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationSelectPayload;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NoaPaintingHallucinationClientEvents {
    private static final int WITCH_STAGE_REQUIRED = 5;

    private NoaPaintingHallucinationClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.screen != null) {
            return;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.NOA, "noa")
                || WitchFactorClientState.getStage() < WITCH_STAGE_REQUIRED) {
            return;
        }

        if (KeyMappings.MAGO_PANEL != null && KeyMappings.MAGO_PANEL.consumeClick()) {
            PacketDistributor.sendToServer(new NoaPaintingHallucinationSelectPayload(1));
        }
        if (KeyMappings.AUX_MAGIC != null && KeyMappings.AUX_MAGIC.consumeClick()) {
            PacketDistributor.sendToServer(new NoaPaintingHallucinationCastPayload());
        }
    }
}
