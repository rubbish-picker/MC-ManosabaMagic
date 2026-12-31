package com.rubbishpicker.manosabamagic.coco.client.pip;

import net.minecraft.client.Minecraft;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

public final class CocoPipRenderEvents {
    private CocoPipRenderEvents() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() == RenderLevelStageEvent.Stage.AFTER_LEVEL) {
            CocoPipRenderer.renderToTarget(event);
        }
    }

    /**
     * 当玩家登出或世界卸载时，清理 PIP 的 LevelRenderer 资源。
     */
    @SubscribeEvent
    public static void onPlayerLoggedOut(ClientPlayerNetworkEvent.LoggingOut event) {
        CocoPipRenderer.disposePipLevelRenderer();
    }

    /**
     * 当玩家登入新世界时，更新 PIP LevelRenderer 的世界引用。
     */
    @SubscribeEvent
    public static void onPlayerLoggedIn(ClientPlayerNetworkEvent.LoggingIn event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level != null) {
            CocoPipRenderer.onLevelChanged(mc);
        }
    }
}
