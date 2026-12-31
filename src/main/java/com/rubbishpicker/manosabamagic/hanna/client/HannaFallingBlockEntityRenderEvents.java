package com.rubbishpicker.manosabamagic.hanna.client;

import com.mojang.blaze3d.vertex.PoseStack;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

public final class HannaFallingBlockEntityRenderEvents {
    private HannaFallingBlockEntityRenderEvents() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        Camera camera = event.getCamera();
        Vec3 cameraPos = camera.getPosition();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();

        for (Entity entity : mc.level.entitiesForRendering()) {
            if (!(entity instanceof FallingBlockEntity falling)) {
                continue;
            }
            BlockState state = falling.getBlockState();
            if (!(state.getBlock() instanceof EntityBlock entityBlock)) {
                continue;
            }

            BlockEntity blockEntity = entityBlock.newBlockEntity(falling.blockPosition(), state);
            if (blockEntity == null || mc.getBlockEntityRenderDispatcher().getRenderer(blockEntity) == null) {
                continue;
            }

            blockEntity.setLevel(mc.level);
            blockEntity.clearRemoved();

            double x = falling.getX() - cameraPos.x - 0.5D;
            double y = falling.getY() - cameraPos.y;
            double z = falling.getZ() - cameraPos.z - 0.5D;
            int light = LevelRenderer.getLightColor(mc.level, falling.blockPosition());

            poseStack.pushPose();
            poseStack.translate(x, y, z);
            mc.getBlockEntityRenderDispatcher().renderItem(
                    blockEntity,
                    poseStack,
                    bufferSource,
                    light,
                    OverlayTexture.NO_OVERLAY);
            poseStack.popPose();
        }

        bufferSource.endBatch();
    }
}
