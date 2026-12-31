package com.rubbishpicker.manosabamagic.noa.client;

import net.minecraft.client.Minecraft;

public final class NoaIllusionBlockRenderState {
    private NoaIllusionBlockRenderState() {
    }

    public static void refreshAllChunks() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.levelRenderer != null) {
            mc.levelRenderer.allChanged();
        }
    }
}
