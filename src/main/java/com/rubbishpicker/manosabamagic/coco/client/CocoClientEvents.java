package com.rubbishpicker.manosabamagic.coco.client;

import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchFactorClientState;
import com.rubbishpicker.manosabamagic.coco.CocoConfig;
import com.rubbishpicker.manosabamagic.coco.client.gui.RadialWheelScreen;
import com.rubbishpicker.manosabamagic.coco.client.pip.CocoPipRenderer;
import com.rubbishpicker.manosabamagic.coco.network.payload.SelectTargetPayload;
import com.rubbishpicker.manosabamagic.hiro.client.gui.HiroTimelinePanelScreen;

import com.rubbishpicker.manosabamagic.common.KeyMappings;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.inventory.InventoryScreen;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CocoClientEvents {
    private CocoClientEvents() {
    }

    private static boolean wasWheelDown = false;
    private static int wheelGraceTicks = 0;

    private static final ResourceLocation EYE_ICON = ResourceLocation.fromNamespaceAndPath(
            "minecraft", "textures/mob_effect/night_vision.png");

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        if (!CocoClientState.isKnownCocoTag() || !CocoClientState.hasCocoTag()) {
            closeReadOnlyTimelineIfOpen(mc);
            CocoClientState.clearTimelineDiff();
            return;
        }

        if (WitchFactorClientState.getStage() < 5) {
            closeReadOnlyTimelineIfOpen(mc);
            CocoClientState.clearTimelineDiff();
        } else if (KeyMappings.MAGO_PANEL != null && KeyMappings.MAGO_PANEL.consumeClick()) {
            if (!(mc.screen instanceof HiroTimelinePanelScreen screen && screen.isReadOnlyView())) {
                HiroTimelinePanelScreen.openReadOnlyCoco(mc);
            }
        }

        if (KeyMappings.USE_MAGIC == null) {
            return;
        }

        boolean down = KeyMappings.isPhysicallyDown(mc, KeyMappings.USE_MAGIC);
        Screen current = mc.screen;

        if (down) {
            if (current == null) {
                if (shouldEnableUi(mc.player)) {
                    mc.setScreen(new RadialWheelScreen());
                    wheelGraceTicks = 2;
                }
            }
        } else {
            if (wheelGraceTicks > 0 && current instanceof RadialWheelScreen) {
                down = true;
            } else if (wasWheelDown && current instanceof RadialWheelScreen wheel) {
                // 轮盘键松开：由 Screen 自己决定选中/取消/打开列表
                wheel.onWheelReleased();
            }
        }

        if (wheelGraceTicks > 0) {
            wheelGraceTicks--;
        }

        wasWheelDown = down;
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null) {
            return;
        }

        GuiGraphics gg = event.getGuiGraphics();

        boolean showEye = shouldEnableUi(player) && !CocoClientState.getWatchersView().isEmpty();
        if (showEye) {
            int x = gg.guiWidth() - 16 - 6;
            int y = 6;
            gg.blit(EYE_ICON, x, y, 0, 0, 16, 16, 18, 18);
        }

        // Minimal "PIP": render the selected player entity as a top-down-ish preview.
        Optional<UUID> targetId = CocoClientState.getPipTarget();
        if (targetId.isEmpty()) {
            return;
        }

        Player target = mc.level.getPlayerByUUID(targetId.get());
        if (target == null) {
            return;
        }

        if (Config.COCO_CLIENT.closePipIfTargetNotWatching.get()
                && !CocoClientState.getWatchersView().contains(targetId.get())) {
            // client-side performance/UX close
            PacketDistributor.sendToServer(new SelectTargetPayload(Optional.empty()));
            CocoClientState.setPipTarget(Optional.empty());
            return;
        }

        int w = Config.COCO_CLIENT.pipWidth.get();
        int h = Config.COCO_CLIENT.pipHeight.get();

        int x0;
        int y0;
        int offX = Config.COCO_CLIENT.pipOffsetX.get();
        int offY = Config.COCO_CLIENT.pipOffsetY.get();
        switch (Config.COCO_CLIENT.pipAnchor.get()) {
            case TOP_LEFT -> {
                x0 = 0 + offX;
                y0 = 0 + offY;
            }
            case BOTTOM_LEFT -> {
                x0 = 0 + offX;
                y0 = gg.guiHeight() - h + offY;
            }
            case BOTTOM_RIGHT -> {
                x0 = gg.guiWidth() - w + offX;
                y0 = gg.guiHeight() - h + offY;
            }
            case TOP_RIGHT -> {
                x0 = gg.guiWidth() - w + offX;
                y0 = 0 + offY;
            }
            default -> {
                x0 = gg.guiWidth() - w - 6;
                y0 = 6;
            }
        }

        if (Config.COCO_CLIENT.pipAvoidEyeIcon.get() && showEye
                && Config.COCO_CLIENT.pipAnchor.get() == CocoConfig.PipAnchor.TOP_RIGHT) {
            // Eye icon is at (guiWidth-22, 6) size ~16.
            y0 = Math.max(y0, 6 + 16 + 4);
        }

        // Clamp to screen
        x0 = Math.max(0, Math.min(x0, gg.guiWidth() - w));
        y0 = Math.max(0, Math.min(y0, gg.guiHeight() - h));

        gg.fill(x0 - 1, y0 - 1, x0 + w + 1, y0 + h + 1, 0xAA000000);
        gg.fill(x0, y0, x0 + w, y0 + h, 0xFF101010);

        int scale = Math.min(w, h);
        int entityScale = Math.max(20, scale / 3);

        if (CocoPipRenderer.hasTexture() && CocoPipRenderer.isAvailable()) {
            CocoPipRenderer.blitToGui(gg, x0, y0, w, h);
        } else {
            // Fallback: renders entity model without world, but guarantees visibility.
            // Signature: (graphics, left, top, right, bottom, scale, yawInput, pitchInput,
            // rollInput, entity)
            InventoryScreen.renderEntityInInventoryFollowsAngle(
                    gg,
                    x0,
                    y0,
                    x0 + w,
                    y0 + h,
                    entityScale,
                    0.0F,
                    4.5F,
                    0.0F,
                    target);
        }

        int nameWidth = mc.font.width(target.getName());
        int nameX = x0 + w - nameWidth - 8;
        gg.drawString(mc.font, target.getName(), nameX, y0 + 6, 0xFFFFFF, true);
    }

    private static boolean shouldEnableUi(LocalPlayer player) {
        // IMPORTANT: entity tags are not guaranteed to be synced to the client.
        // Server-side eligibility is enforced by only syncing watcher data to eligible
        // COCO players.
        return !player.isSpectator() && !player.isInvisible();
    }

    private static void closeReadOnlyTimelineIfOpen(Minecraft mc) {
        if (mc != null && mc.screen instanceof HiroTimelinePanelScreen screen && screen.isReadOnlyView()) {
            mc.setScreen(null);
        }
    }
}
