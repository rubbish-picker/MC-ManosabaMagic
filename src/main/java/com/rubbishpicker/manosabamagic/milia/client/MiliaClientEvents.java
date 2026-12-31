package com.rubbishpicker.manosabamagic.milia.client;

import java.util.Map;
import java.util.UUID;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.KeyMappings;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaCastSwapPayload;
import com.rubbishpicker.manosabamagic.milia.network.payload.MiliaConsentReplyPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class MiliaClientEvents {
    private MiliaClientEvents() {
    }

    private static long localCooldownEndTick = 0L;
    private static int localCooldownDurationTicks = 0;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        LocalPlayer player = mc.player;

        // Clean up old swap effects
        MiliaClientState.cleanupOldEffects();

        if (KeyMappings.USE_MAGIC == null) {
            return;
        }

        if (mc.screen != null) {
            return;
        }

        MiliaClientState.PendingConsent pendingConsent = MiliaClientState.getPendingConsent(mc.level.getGameTime());
        if (pendingConsent != null && KeyMappings.USE_MAGIC.consumeClick()) {
            PacketDistributor.sendToServer(new MiliaConsentReplyPayload(pendingConsent.requestId()));
            MiliaClientState.clearPendingConsent(pendingConsent.requestId());
            player.displayClientMessage(Component.literal("§d你回应了那只手。"), true);
            return;
        }

        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MILIA, "milia")) {
            localCooldownEndTick = 0L;
            localCooldownDurationTicks = 0;
            return;
        }

        if (KeyMappings.USE_MAGIC.consumeClick()) {
            if (mc.level.getGameTime() >= localCooldownEndTick) {
                PacketDistributor.sendToServer(new MiliaCastSwapPayload());
                localCooldownDurationTicks = Config.MILIA_SERVER.swapCooldownTicks.get();
                localCooldownEndTick = mc.level.getGameTime() + localCooldownDurationTicks;
                player.displayClientMessage(Component.literal("§cMilia：尝试与准星目标互换"), true);
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        // Render swap effects
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        Map<UUID, Long> activeEffects = MiliaClientState.getActiveSwapEffects();
        if (activeEffects.isEmpty()) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        Vec3 cameraPos = event.getCamera().getPosition();
        long currentTime = System.currentTimeMillis();

        for (var entry : activeEffects.entrySet()) {
            UUID playerId = entry.getKey();
            long startTime = entry.getValue();
            float progress = Math.min(1.0f, (currentTime - startTime) / 2000.0f); // 2 seconds duration

            Player player = mc.level.getPlayerByUUID(playerId);
            if (player == null) {
                continue;
            }

            renderSwapEffect(poseStack, player, cameraPos, progress, currentTime);
        }
    }

    private static void renderSwapEffect(PoseStack poseStack, Player player, Vec3 cameraPos,
            float progress, long time) {
        Vec3 playerPos = player.position();
        double x = playerPos.x;
        double y = playerPos.y;
        double z = playerPos.z;
        float height = player.getBbHeight();

        poseStack.pushPose();
        poseStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        // Color transitions: Purple -> Gold -> White
        float r, g, b;
        if (progress < 0.5f) {
            // Purple to Gold
            float t = progress / 0.5f;
            r = 0.5f + t * 0.5f; // 0.5 to 1.0
            g = 0.0f + t * 0.84f; // 0.0 to 0.84
            b = 0.5f - t * 0.5f; // 0.5 to 0.0
        } else {
            // Gold to White
            float t = (progress - 0.5f) / 0.5f;
            r = 1.0f;
            g = 0.84f + t * 0.16f; // 0.84 to 1.0
            b = 0.0f + t * 1.0f; // 0.0 to 1.0
        }
        float alpha = 1.0f - progress; // Fade out

        // Render spiraling particles around player
        renderSpiralParticles(poseStack, x, y, z, height, progress, time, r, g, b, alpha);

        // Render expanding rings
        renderExpandingRings(poseStack, x, y, z, height, progress, r, g, b, alpha);

        // Render vertical beam
        renderVerticalBeam(poseStack, x, y, z, height, progress, r, g, b, alpha);

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();

        poseStack.popPose();
    }

    private static void renderSpiralParticles(PoseStack poseStack, double x, double y, double z,
            float height, float progress, long time,
            float r, float g, float b, float a) {
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_COLOR);

        int particleCount = 20;
        float spiralHeight = height * 2.0f * progress; // Rise up
        float radius = 0.5f + progress * 0.5f; // Expand outward

        for (int i = 0; i < particleCount; i++) {
            float t = (float) i / particleCount;
            float angle = (float) (t * Math.PI * 4 + time / 100.0); // Multiple spirals
            float particleY = (float) (y + t * spiralHeight);

            float px = (float) (x + Math.cos(angle) * radius * (1.0f - t));
            float pz = (float) (z + Math.sin(angle) * radius * (1.0f - t));
            float size = 0.15f * (1.0f - progress);

            // Render particle as a small quad
            buffer.addVertex(poseStack.last(), px - size, particleY - size, pz).setColor(r, g, b, a);
            buffer.addVertex(poseStack.last(), px - size, particleY + size, pz).setColor(r, g, b, a);
            buffer.addVertex(poseStack.last(), px + size, particleY + size, pz).setColor(r, g, b, a);
            buffer.addVertex(poseStack.last(), px + size, particleY - size, pz).setColor(r, g, b, a);
        }

        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static void renderExpandingRings(PoseStack poseStack, double x, double y, double z,
            float height, float progress,
            float r, float g, float b, float a) {
        Tesselator tesselator = Tesselator.getInstance();

        // Render 3 expanding rings at different heights
        for (int ring = 0; ring < 3; ring++) {
            float ringY = (float) (y + height * 0.5f + ring * 0.3f);
            float radius = progress * (2.0f + ring * 0.5f);
            float ringAlpha = a * (1.0f - ring * 0.2f);

            BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.DEBUG_LINES,
                    DefaultVertexFormat.POSITION_COLOR);

            int segments = 32;
            for (int i = 0; i <= segments; i++) {
                float angle1 = (float) (i * Math.PI * 2 / segments);
                float angle2 = (float) ((i + 1) * Math.PI * 2 / segments);

                float x1 = (float) (x + Math.cos(angle1) * radius);
                float z1 = (float) (z + Math.sin(angle1) * radius);
                float x2 = (float) (x + Math.cos(angle2) * radius);
                float z2 = (float) (z + Math.sin(angle2) * radius);

                buffer.addVertex(poseStack.last(), x1, ringY, z1).setColor(r, g, b, ringAlpha);
                buffer.addVertex(poseStack.last(), x2, ringY, z2).setColor(r, g, b, ringAlpha);
            }

            BufferUploader.drawWithShader(buffer.buildOrThrow());
        }
    }

    private static void renderVerticalBeam(PoseStack poseStack, double x, double y, double z,
            float height, float progress,
            float r, float g, float b, float a) {
        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.QUADS,
                DefaultVertexFormat.POSITION_COLOR);

        float beamHeight = height * 3.0f * progress;
        float beamWidth = 0.3f * (1.0f - progress * 0.5f);

        // Render vertical beam as a quad facing the camera
        float x1 = (float) (x - beamWidth);
        float x2 = (float) (x + beamWidth);
        float y1 = (float) y;
        float y2 = (float) (y + beamHeight);

        buffer.addVertex(poseStack.last(), x1, y1, (float) z).setColor(r, g, b, a * 0.5f);
        buffer.addVertex(poseStack.last(), x1, y2, (float) z).setColor(r, g, b, 0.0f);
        buffer.addVertex(poseStack.last(), x2, y2, (float) z).setColor(r, g, b, 0.0f);
        buffer.addVertex(poseStack.last(), x2, y1, (float) z).setColor(r, g, b, a * 0.5f);

        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    public static float getCooldownProgress(Minecraft mc) {
        if (mc == null || mc.level == null
                || !CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MILIA, "milia")) {
            return 0.0f;
        }
        if (localCooldownDurationTicks <= 0) {
            return 0.0f;
        }
        long remaining = localCooldownEndTick - mc.level.getGameTime();
        if (remaining <= 0L) {
            return 0.0f;
        }
        return remaining / (float) localCooldownDurationTicks;
    }
}
