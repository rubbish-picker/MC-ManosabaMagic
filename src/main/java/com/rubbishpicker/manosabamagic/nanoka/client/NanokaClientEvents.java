package com.rubbishpicker.manosabamagic.nanoka.client;

import java.util.Map;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.KeyMappings;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaCastVisionPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.core.BlockPos;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NanokaClientEvents {
    private static long localCooldownEndTick = 0L;
    private static int localCooldownDurationTicks = 0;

    private NanokaClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.NANOKA, "nanoka")) {
            NanokaClientState.clearBlockHistory();
            localCooldownEndTick = 0L;
            localCooldownDurationTicks = 0;
            return;
        }

        if (KeyMappings.USE_MAGIC != null && mc.screen == null && KeyMappings.USE_MAGIC.consumeClick()
                && mc.level.getGameTime() >= localCooldownEndTick) {
            PacketDistributor.sendToServer(new NanokaCastVisionPayload());
            localCooldownDurationTicks = Config.NANOKA_SERVER.cooldownTicks.get();
            localCooldownEndTick = mc.level.getGameTime() + localCooldownDurationTicks;
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.NANOKA, "nanoka")) {
            return;
        }
        int feedbackType = NanokaClientState.getCastFeedbackType();
        if (feedbackType == 0) {
            return;
        }
        renderCrosshairFeedback(event.getGuiGraphics(), feedbackType);
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.NANOKA, "nanoka")) {
            return;
        }
        NanokaClientState.advanceAndGetBlockHistory(mc.level.getGameTime())
                .ifPresent(session -> renderBlockHistory(mc, event, session));
    }

    public static float getCooldownProgress(Minecraft mc) {
        if (mc == null || mc.level == null
                || !CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.NANOKA, "nanoka")) {
            return 0.0f;
        }
        if (localCooldownDurationTicks <= 0) {
            return 0.0f;
        }
        long remaining = localCooldownEndTick - mc.level.getGameTime();
        if (remaining <= 0L) {
            return 0.0f;
        }
        return Mth.clamp(remaining / (float) localCooldownDurationTicks, 0.0f, 1.0f);
    }

    private static void renderBlockHistory(Minecraft mc, RenderLevelStageEvent event,
            NanokaClientState.BlockHistorySession session) {
        Map<BlockPos, BlockState> states = session.visibleStates();
        if (states.isEmpty()) {
            return;
        }
        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        MultiBufferSource.BufferSource buffer = mc.renderBuffers().bufferSource();

        com.mojang.blaze3d.systems.RenderSystem.enableBlend();
        com.mojang.blaze3d.systems.RenderSystem.defaultBlendFunc();
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(0.62F, 0.86F, 1.0F, 0.52F);
        for (Map.Entry<BlockPos, BlockState> entry : states.entrySet()) {
            BlockState state = entry.getValue();
            if (state == null || state.isAir()) {
                continue;
            }
            BlockPos pos = entry.getKey();
            pose.pushPose();
            pose.translate(pos.getX() - cam.x, pos.getY() - cam.y, pos.getZ() - cam.z);
            pose.translate(-0.001D, -0.001D, -0.001D);
            pose.scale(1.002F, 1.002F, 1.002F);
            mc.getBlockRenderer().renderSingleBlock(state, pose, buffer, LightTexture.FULL_BRIGHT,
                    OverlayTexture.NO_OVERLAY, net.neoforged.neoforge.client.model.data.ModelData.EMPTY,
                    RenderType.translucent());
            pose.popPose();
        }
        buffer.endBatch(RenderType.translucent());
        renderHistoryOutlines(pose, buffer, cam, states);
        com.mojang.blaze3d.systems.RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        com.mojang.blaze3d.systems.RenderSystem.disableBlend();
    }

    private static void renderHistoryOutlines(PoseStack pose, MultiBufferSource.BufferSource buffer, Vec3 cam,
            Map<BlockPos, BlockState> states) {
        VertexConsumer consumer = buffer.getBuffer(RenderType.lines());
        for (Map.Entry<BlockPos, BlockState> entry : states.entrySet()) {
            BlockState state = entry.getValue();
            if (state == null || state.isAir()) {
                continue;
            }
            BlockPos pos = entry.getKey();
            double x = pos.getX() - cam.x;
            double y = pos.getY() - cam.y;
            double z = pos.getZ() - cam.z;
            LevelRenderer.renderLineBox(pose, consumer,
                    x - 0.02D, y - 0.02D, z - 0.02D,
                    x + 1.02D, y + 1.02D, z + 1.02D,
                    0.46F, 0.92F, 1.0F, 0.95F);
            LevelRenderer.renderLineBox(pose, consumer,
                    x - 0.07D, y - 0.07D, z - 0.07D,
                    x + 1.07D, y + 1.07D, z + 1.07D,
                    0.18F, 0.66F, 1.0F, 0.42F);
        }
        buffer.endBatch(RenderType.lines());
    }

    private static void renderCrosshairFeedback(GuiGraphics gg, int feedbackType) {
        int cx = gg.guiWidth() / 2;
        int cy = gg.guiHeight() / 2;
        long pulseMs = System.currentTimeMillis() % 220L;
        float pulse = 1.0f - (pulseMs / 220.0f);
        int a = Mth.clamp((int) (pulse * 180.0f), 24, 180);
        int rgb = switch (feedbackType) {
            case 2 -> 0xFFB347;
            default -> 0xBFBFBF;
        };
        int color = (a << 24) | rgb;

        int size = 9;
        int gap = 3;
        gg.fill(cx - 1, cy - size, cx + 1, cy - gap, color);
        gg.fill(cx - 1, cy + gap, cx + 1, cy + size, color);
        gg.fill(cx - size, cy - 1, cx - gap, cy + 1, color);
        gg.fill(cx + gap, cy - 1, cx + size, cy + 1, color);
    }
}
