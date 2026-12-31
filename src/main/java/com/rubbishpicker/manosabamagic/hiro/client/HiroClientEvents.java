package com.rubbishpicker.manosabamagic.hiro.client;

import com.rubbishpicker.manosabamagic.common.KeyMappings;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.hiro.client.gui.HiroTimelinePanelScreen;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

public final class HiroClientEvents {
    private HiroClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null) {
            return;
        }

        HiroClientState.onClientTick(mc);

        if (mc.level == null || mc.player == null) {
            return;
        }

        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.HIRO, "hiro")) {
            if (mc.screen instanceof HiroTimelinePanelScreen screen && !screen.isReadOnlyView()) {
                mc.setScreen(null);
            }
            return;
        }

        if (KeyMappings.MAGO_PANEL != null && KeyMappings.MAGO_PANEL.consumeClick()) {
            if (!(mc.screen instanceof HiroTimelinePanelScreen)) {
                HiroTimelinePanelScreen.open(mc);
            }
        }
    }
}
