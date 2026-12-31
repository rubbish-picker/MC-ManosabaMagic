package com.rubbishpicker.manosabamagic.meruru.client;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;

import java.util.Optional;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.rubbishpicker.manosabamagic.common.KeyMappings;
import com.rubbishpicker.manosabamagic.meruru.network.payload.MeruruCastPayload;
import com.rubbishpicker.manosabamagic.meruru.type.CastType;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class MeruruClientEvents {
    private MeruruClientEvents() {
    }

    private static int holdTicks = 0;
    private static int pressTicks = 0;
    private static final int LONG_PRESS_THRESHOLD = 30;
    private static boolean wasKeyDown = false;
    private static boolean aoeStarted = false;
    private static float chargeProgress = 0.0f;
    private static long localSingleCooldownEndTick = 0L;
    private static int localSingleCooldownDurationTicks = 0;
    private static long localAoeCooldownEndTick = 0L;
    private static int localAoeCooldownDurationTicks = 0;

    private static void resetCastState(boolean sendStop) {
        if (sendStop && aoeStarted) {
            PacketDistributor.sendToServer(new MeruruCastPayload(CastType.AOE_STOP, Optional.empty()));
        }
        holdTicks = 0;
        pressTicks = 0;
        wasKeyDown = false;
        aoeStarted = false;
        chargeProgress = 0.0f;
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        LocalPlayer player = mc.player;

        // Only process if player has Meruru tag (use synced state from server)
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MERURU, "meruru")) {
            resetCastState(true);
            localSingleCooldownEndTick = 0L;
            localSingleCooldownDurationTicks = 0;
            localAoeCooldownEndTick = 0L;
            localAoeCooldownDurationTicks = 0;
            return;
        }

        if (KeyMappings.USE_MAGIC == null) {
            return;
        }

        if (mc.screen != null) {
            resetCastState(true);
            return;
        }

        boolean keyDown = KeyMappings.USE_MAGIC.isDown();
        long nowTick = mc.level.getGameTime();
        if (keyDown && !wasKeyDown) {
            holdTicks = 0;
            pressTicks = 0;
            aoeStarted = false;
        }

        if (keyDown) {
            pressTicks++;
            if (nowTick >= localAoeCooldownEndTick) {
                holdTicks++;
                chargeProgress = Mth.clamp(holdTicks / (float) LONG_PRESS_THRESHOLD, 0.0f, 1.0f);
            } else {
                holdTicks = 0;
                chargeProgress = 0.0f;
            }

            if (!aoeStarted && holdTicks >= LONG_PRESS_THRESHOLD && nowTick >= localAoeCooldownEndTick) {
                aoeStarted = true;
                PacketDistributor.sendToServer(new MeruruCastPayload(CastType.AOE_START, Optional.empty()));
                startAoeCooldown(nowTick);
            }
        } else if (wasKeyDown) {
            if (aoeStarted) {
                PacketDistributor.sendToServer(new MeruruCastPayload(CastType.AOE_STOP, Optional.empty()));
            } else if (pressTicks > 0 && pressTicks < LONG_PRESS_THRESHOLD && nowTick >= localSingleCooldownEndTick) {
                Optional<Player> targetPlayer = getPlayerLookingAt(mc, player);
                boolean sentCast = false;
                if (targetPlayer.isPresent()) {
                    PacketDistributor.sendToServer(
                            new MeruruCastPayload(CastType.SINGLE, targetPlayer.map(Player::getUUID)));
                    sentCast = true;
                } else if (mc.hitResult instanceof BlockHitResult blockHit
                        && blockHit.getType() == HitResult.Type.BLOCK) {
                    PacketDistributor.sendToServer(new MeruruCastPayload(
                            CastType.REWIND_BLOCK,
                            Optional.empty(),
                            Optional.of(blockHit.getBlockPos())));
                    sentCast = true;
                }
                if (sentCast) {
                    startSingleCooldown(nowTick);
                }
            }

            holdTicks = 0;
            pressTicks = 0;
            aoeStarted = false;
            chargeProgress = 0.0f;
        }

        wasKeyDown = keyDown;
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        if (chargeProgress <= 0.0f || aoeStarted) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MERURU, "meruru")) {
            return;
        }

        Vec3 center = mc.player.position();
        Vec3 cameraPos = event.getCamera().getPosition();
        PoseStack poseStack = event.getPoseStack();

        poseStack.pushPose();
        poseStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);

        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        renderChargeRing(poseStack, center, chargeProgress);

        RenderSystem.enableDepthTest();
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static void renderChargeRing(PoseStack poseStack, Vec3 center, float progress) {
        float radius = 0.4f + progress * 1.0f;
        float y = (float) (center.y + 0.1);
        float alpha = 0.25f + progress * 0.45f;

        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.DEBUG_LINES, DefaultVertexFormat.POSITION_COLOR);
        int segments = 32;
        for (int i = 0; i <= segments; i++) {
            float angle1 = (float) (i * Math.PI * 2 / segments);
            float angle2 = (float) ((i + 1) * Math.PI * 2 / segments);

            float x1 = (float) (center.x + Math.cos(angle1) * radius);
            float z1 = (float) (center.z + Math.sin(angle1) * radius);
            float x2 = (float) (center.x + Math.cos(angle2) * radius);
            float z2 = (float) (center.z + Math.sin(angle2) * radius);

            buffer.addVertex(poseStack.last(), x1, y, z1).setColor(0.35f, 1.0f, 0.75f, alpha);
            buffer.addVertex(poseStack.last(), x2, y, z2).setColor(0.35f, 1.0f, 0.75f, alpha);
        }
        BufferUploader.drawWithShader(buffer.buildOrThrow());
    }

    private static Optional<Player> getPlayerLookingAt(Minecraft mc, LocalPlayer player) {
        if (mc.hitResult instanceof EntityHitResult ehr && ehr.getEntity() instanceof Player hitPlayer
                && !hitPlayer.isSpectator()) {
            return Optional.of(hitPlayer);
        }

        double reach = 6.0;
        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookVec = player.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(reach));
        AABB searchBox = player.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0);

        Player closest = null;
        double closestDistance = reach;
        for (Entity entity : mc.level.getEntities(player, searchBox)) {
            if (entity instanceof Player targetPlayer && !targetPlayer.isSpectator()) {
                AABB entityBox = entity.getBoundingBox().inflate(0.3);
                Optional<Vec3> hitPos = entityBox.clip(eyePos, endPos);
                if (hitPos.isEmpty()) {
                    continue;
                }

                double distance = eyePos.distanceTo(hitPos.get());
                if (distance < closestDistance) {
                    closestDistance = distance;
                    closest = targetPlayer;
                }
            }
        }

        return Optional.ofNullable(closest);
    }

    public static float getChargeProgress() {
        Minecraft mc = Minecraft.getInstance();
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MERURU, "meruru")
                || aoeStarted
                || mc.level == null
                || mc.level.getGameTime() < localAoeCooldownEndTick) {
            return 0.0f;
        }
        return chargeProgress;
    }

    public static float getCooldownProgress(Minecraft mc) {
        if (mc == null || mc.level == null
                || !CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.MERURU, "meruru")) {
            return 0.0f;
        }

        long nowTick = mc.level.getGameTime();
        long singleRemaining = Math.max(0L, localSingleCooldownEndTick - nowTick);
        long aoeRemaining = Math.max(0L, localAoeCooldownEndTick - nowTick);
        if (singleRemaining <= 0L && aoeRemaining <= 0L) {
            return 0.0f;
        }

        if (aoeRemaining >= singleRemaining && localAoeCooldownDurationTicks > 0) {
            return Mth.clamp(aoeRemaining / (float) localAoeCooldownDurationTicks, 0.0f, 1.0f);
        }
        if (localSingleCooldownDurationTicks > 0) {
            return Mth.clamp(singleRemaining / (float) localSingleCooldownDurationTicks, 0.0f, 1.0f);
        }

        return 0.0f;
    }

    private static void startSingleCooldown(long nowTick) {
        localSingleCooldownDurationTicks = Math.max(0, Config.MERURU_SERVER.singleCooldownTicks.get());
        if (localSingleCooldownDurationTicks > 0) {
            localSingleCooldownEndTick = nowTick + localSingleCooldownDurationTicks;
        }
    }

    private static void startAoeCooldown(long nowTick) {
        localAoeCooldownDurationTicks = Math.max(0, Config.MERURU_SERVER.aoeCooldownTicks.get());
        if (localAoeCooldownDurationTicks > 0) {
            localAoeCooldownEndTick = nowTick + localAoeCooldownDurationTicks;
        }
    }
}
