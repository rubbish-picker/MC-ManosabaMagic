package com.rubbishpicker.manosabamagic.noa.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaLiquidStatusPayload;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

/**
 * 渲染被操控的液体方块的边框提示
 */
public final class NoaLiquidRenderEvents {
    private NoaLiquidRenderEvents() {
    }

    // 存储当前被操控方块的位置（从服务器同步）
    private static BlockPos carriedBlockPos = null;

    /**
     * 更新被操控方块的位置（由网络包处理器调用）
     */
    public static void updateCarriedBlockPos(NoaLiquidStatusPayload payload) {
        if (payload.isCarrying() && payload.currentPos().isPresent()) {
            carriedBlockPos = payload.currentPos().get();
        } else {
            carriedBlockPos = null;
        }
    }

    /**
     * 在世界渲染后绘制被操控方块的边框
     */
    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        // 只在AFTER_TRANSLUCENT_BLOCKS阶段渲染，确保在半透明方块之后
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_TRANSLUCENT_BLOCKS) {
            return;
        }

        // 检查是否正在搬运液体方块
        if (!NoaLiquidClientState.isCarrying() || carriedBlockPos == null) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        // 获取相机信息
        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();

        // 获取渲染缓冲区
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        // 使用LINES渲染类型绘制边框
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.lines());

        // 计算方块相对于相机的位置
        double x = carriedBlockPos.getX() - camPos.x;
        double y = carriedBlockPos.getY() - camPos.y;
        double z = carriedBlockPos.getZ() - camPos.z;

        // 绘制方块边框，使用青色（水的颜色）高亮
        // 颜色：青色 (0, 255, 255)，透明度 255
        LevelRenderer.renderLineBox(
            poseStack,
            consumer,
            x, y, z,
            x + 1.0, y + 1.0, z + 1.0,
            0.0F,   // red
            1.0F,   // green
            1.0F,   // blue
            1.0F    // alpha
        );

        // 提交渲染
        bufferSource.endBatch(RenderType.lines());
    }
}
