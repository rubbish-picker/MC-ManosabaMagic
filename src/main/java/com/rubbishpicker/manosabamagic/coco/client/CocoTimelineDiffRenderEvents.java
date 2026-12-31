package com.rubbishpicker.manosabamagic.coco.client;

import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.rubbishpicker.manosabamagic.coco.network.payload.CocoTimelineDiffSyncPayload;

import net.minecraft.client.Camera;
import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.core.BlockPos;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

public final class CocoTimelineDiffRenderEvents {
    private CocoTimelineDiffRenderEvents() {
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || CocoClientState.getTimelineDiffEntries().isEmpty()) {
            return;
        }
        String dimension = mc.level.dimension().location().toString();
        Camera camera = event.getCamera();
        Vec3 camPos = camera.getPosition();
        PoseStack poseStack = event.getPoseStack();
        MultiBufferSource.BufferSource bufferSource = mc.renderBuffers().bufferSource();
        VertexConsumer consumer = bufferSource.getBuffer(RenderType.lines());
        for (CocoTimelineDiffSyncPayload.Entry entry : CocoClientState.getTimelineDiffEntries()) {
            if (!entry.dimension().equals(dimension)) {
                continue;
            }
            float[] color = colorFor(entry.kind());
            AABB box = new AABB(new BlockPos(entry.x(), entry.y(), entry.z())).inflate(0.012D)
                    .move(-camPos.x, -camPos.y, -camPos.z);
            LevelRenderer.renderLineBox(
                    poseStack,
                    consumer,
                    box.minX,
                    box.minY,
                    box.minZ,
                    box.maxX,
                    box.maxY,
                    box.maxZ,
                    color[0],
                    color[1],
                    color[2],
                    0.92F);
        }
        bufferSource.endBatch(RenderType.lines());
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || CocoClientState.getTimelineDiffEntries().isEmpty()) {
            return;
        }
        if (!(mc.hitResult instanceof BlockHitResult blockHit) || blockHit.getType() != HitResult.Type.BLOCK) {
            return;
        }
        BlockPos pos = blockHit.getBlockPos();
        String dimension = mc.level.dimension().location().toString();
        CocoClientState.findTimelineDiffEntry(dimension, pos.getX(), pos.getY(), pos.getZ())
                .ifPresent(entry -> {
                    String label = labelFor(entry.kind()) + "  " + entry.selectedState() + " -> "
                            + entry.currentState();
                    int x = event.getGuiGraphics().guiWidth() / 2 + 10;
                    int y = event.getGuiGraphics().guiHeight() / 2 + 10;
                    event.getGuiGraphics().drawString(mc.font, label, x, y, 0xFFFFF2D8, true);
                });
    }

    private static float[] colorFor(String kind) {
        return switch (kind) {
            case "ADDED" -> new float[] { 0.20F, 1.00F, 0.34F };
            case "REMOVED" -> new float[] { 1.00F, 0.22F, 0.20F };
            default -> new float[] { 1.00F, 0.86F, 0.24F };
        };
    }

    private static String labelFor(String kind) {
        return switch (kind) {
            case "ADDED" -> "新增";
            case "REMOVED" -> "删除";
            default -> "修改";
        };
    }
}
