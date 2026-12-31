package com.rubbishpicker.manosabamagic.ema.client;

import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.common.KeyMappings;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchFactorClientState;
import com.rubbishpicker.manosabamagic.ema.EmaDeathStareService;
import com.rubbishpicker.manosabamagic.ema.EmaKillerPaintGeometry;
import com.rubbishpicker.manosabamagic.ema.EmaKillerPaintGeometry.ScreenRect;
import com.rubbishpicker.manosabamagic.ema.EmaKillerPaintGeometry.Stroke;
import com.rubbishpicker.manosabamagic.ema.network.payload.EmaActivateAbilityPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.EntityHitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import org.joml.Matrix4f;
import org.joml.Vector3f;
import org.joml.Vector4f;

public final class EmaClientEvents {
    private static UUID lockTargetId;
    private static int lockTicks = 0;
    private static ScreenRect projectedPaintRect;
    private static float projectedPaintProgress;
    private static UUID projectedPaintTarget;
    private static long projectedPaintGameTime = -1L;

    private EmaClientEvents() {
    }

    private static boolean wasKeyDown = false;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            resetLockProgress();
            return;
        }

        LocalPlayer player = mc.player;

        // Only process if player has Ema tag (use synced state from server)
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.EMA, "ema")) {
            EmaClientState.setCurrentTarget(Optional.empty());
            EmaClientState.clearKillerPaint();
            resetLockProgress();
            return;
        }

        if (KeyMappings.USE_MAGIC == null) {
            return;
        }

        int stage = Mth.clamp(WitchFactorClientState.getStage(), 0, 5);
        if (mc.screen != null) {
            if (stage >= 5 && wasKeyDown) {
                wasKeyDown = false;
                EmaClientState.setCurrentTarget(Optional.empty());
                PacketDistributor.sendToServer(new EmaActivateAbilityPayload(Optional.empty()));
            }
            resetLockProgress();
            return;
        }

        if (stage < 5) {
            while (KeyMappings.USE_MAGIC.consumeClick()) {
                EmaClientState.setCurrentTarget(Optional.empty());
                PacketDistributor.sendToServer(new EmaActivateAbilityPayload(Optional.empty()));
            }
            wasKeyDown = false;
            resetLockProgress();
            return;
        }

        boolean keyDown = KeyMappings.isPhysicallyDown(mc, KeyMappings.USE_MAGIC);

        if (!keyDown && wasKeyDown) {
            EmaClientState.setCurrentTarget(Optional.empty());
            PacketDistributor.sendToServer(new EmaActivateAbilityPayload(Optional.empty()));
            resetLockProgress();
        }

        // While key is held, check for target
        if (keyDown) {
            Player target = getPlayerLookingAt(mc, player);
            if (target != null) {
                UUID targetId = target.getUUID();
                Optional<UUID> currentTarget = EmaClientState.getCurrentTarget();

                if (currentTarget.isEmpty() || !currentTarget.get().equals(targetId)) {
                    // New target or changed target
                    EmaClientState.setCurrentTarget(Optional.of(targetId));
                    PacketDistributor.sendToServer(new EmaActivateAbilityPayload(Optional.of(targetId)));
                    lockTargetId = targetId;
                    lockTicks = 1;
                } else {
                    tickLockProgress(targetId);
                }
            } else {
                // No target
                if (EmaClientState.getCurrentTarget().isPresent()) {
                    EmaClientState.setCurrentTarget(Optional.empty());
                    PacketDistributor.sendToServer(new EmaActivateAbilityPayload(Optional.empty()));
                }
                resetLockProgress();
            }
        } else {
            resetLockProgress();
        }

        wasKeyDown = keyDown;
    }

    public static float getLockProgress() {
        Minecraft mc = Minecraft.getInstance();
        if (mc == null || mc.level == null || mc.player == null) {
            return 0.0f;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.EMA, "ema")) {
            return 0.0f;
        }
        if (EmaClientState.getCurrentTarget().isEmpty() || lockTicks <= 0) {
            return 0.0f;
        }
        return Mth.clamp(lockTicks / (float) EmaDeathStareService.LOCK_TICKS, 0.0f, 1.0f);
    }

    private static void tickLockProgress(UUID targetId) {
        if (targetId.equals(lockTargetId)) {
            lockTicks = Math.min(EmaDeathStareService.LOCK_TICKS, lockTicks + 1);
            return;
        }
        lockTargetId = targetId;
        lockTicks = 1;
    }

    private static void resetLockProgress() {
        lockTargetId = null;
        lockTicks = 0;
    }

    private static Player getPlayerLookingAt(Minecraft mc, LocalPlayer player) {
        double reach = 100.0; // Long range for death stare
        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookVec = player.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(reach));

        AABB searchBox = player.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0);

        EntityHitResult result = null;
        double closestDistance = reach;

        for (Entity entity : mc.level.getEntities(player, searchBox)) {
            if (entity instanceof Player targetPlayer && !targetPlayer.isSpectator()) {
                AABB entityBox = entity.getBoundingBox().inflate(0.3);
                Optional<Vec3> hitPos = entityBox.clip(eyePos, endPos);

                if (hitPos.isPresent()) {
                    double distance = eyePos.distanceTo(hitPos.get());
                    if (distance < closestDistance) {
                        closestDistance = distance;
                        result = new EntityHitResult(targetPlayer, hitPos.get());
                    }
                }
            }
        }

        return result != null ? (Player) result.getEntity() : null;
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        projectedPaintRect = null;
        projectedPaintTarget = null;
        projectedPaintGameTime = -1L;

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.EMA, "ema")) {
            return;
        }

        Optional<UUID> paintTargetId = EmaClientState.getKillerPaintTarget();
        if (paintTargetId.isEmpty()) {
            return;
        }
        Player target = mc.level.getPlayerByUUID(paintTargetId.get());
        if (target == null || target.isRemoved() || target.isDeadOrDying()) {
            return;
        }

        float progress = EmaClientState.getKillerPaintProgress();
        projectTargetBox(event, target).ifPresent(rect -> {
            projectedPaintRect = rect;
            projectedPaintProgress = progress;
            projectedPaintTarget = target.getUUID();
            projectedPaintGameTime = mc.level.getGameTime();
        });
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || projectedPaintRect == null || projectedPaintTarget == null) {
            return;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.EMA, "ema")) {
            return;
        }
        if (mc.level.getGameTime() - projectedPaintGameTime > 1L) {
            projectedPaintRect = null;
            projectedPaintTarget = null;
            return;
        }
        long seed = projectedPaintTarget.getMostSignificantBits()
                ^ projectedPaintTarget.getLeastSignificantBits()
                ^ (mc.level.getGameTime() / 4L);
        renderScreenPaint(event.getGuiGraphics(), projectedPaintRect, projectedPaintProgress, seed);
    }

    private static Optional<ScreenRect> projectTargetBox(RenderLevelStageEvent event, Player target) {
        Minecraft mc = Minecraft.getInstance();
        int guiWidth = mc.getWindow().getGuiScaledWidth();
        int guiHeight = mc.getWindow().getGuiScaledHeight();
        if (guiWidth <= 0 || guiHeight <= 0) {
            return Optional.empty();
        }
        AABB box = target.getBoundingBox().inflate(0.12D, 0.08D, 0.12D);
        if (event.getFrustum() != null && !event.getFrustum().isVisible(box)) {
            return Optional.empty();
        }
        Vec3 cameraPos = event.getCamera().getPosition();
        Vec3 center = box.getCenter();
        Vector3f look = event.getCamera().getLookVector();
        Vec3 toTarget = center.subtract(cameraPos);
        if (toTarget.x * look.x() + toTarget.y * look.y() + toTarget.z * look.z() <= 0.05D) {
            return Optional.empty();
        }

        Matrix4f modelView = new Matrix4f(event.getModelViewMatrix());
        Matrix4f projection = new Matrix4f(event.getProjectionMatrix());
        float minX = Float.POSITIVE_INFINITY;
        float minY = Float.POSITIVE_INFINITY;
        float maxX = Float.NEGATIVE_INFINITY;
        float maxY = Float.NEGATIVE_INFINITY;
        int projected = 0;
        double[] xs = { box.minX, box.maxX };
        double[] ys = { box.minY, box.maxY };
        double[] zs = { box.minZ, box.maxZ };
        for (double x : xs) {
            for (double y : ys) {
                for (double z : zs) {
                    Vector4f clip = project(modelView, projection, cameraPos, x, y, z);
                    if (Math.abs(clip.w()) <= 1.0E-5F) {
                        continue;
                    }
                    float invW = 1.0F / clip.w();
                    float ndcX = clip.x() * invW;
                    float ndcY = clip.y() * invW;
                    float sx = (ndcX * 0.5F + 0.5F) * guiWidth;
                    float sy = (0.5F - ndcY * 0.5F) * guiHeight;
                    minX = Math.min(minX, sx);
                    minY = Math.min(minY, sy);
                    maxX = Math.max(maxX, sx);
                    maxY = Math.max(maxY, sy);
                    projected++;
                }
            }
        }
        if (projected == 0) {
            return Optional.empty();
        }
        ScreenRect unclamped = EmaKillerPaintGeometry.padded(
                new ScreenRect(minX, minY, maxX, maxY),
                Math.max(6.0F, Math.min(guiWidth, guiHeight) * 0.008F));
        if (!EmaKillerPaintGeometry.intersectsViewport(unclamped, guiWidth, guiHeight)) {
            return Optional.empty();
        }
        ScreenRect clamped = EmaKillerPaintGeometry.clampToViewport(unclamped, guiWidth, guiHeight);
        return EmaKillerPaintGeometry.hasUsableArea(clamped) ? Optional.of(clamped) : Optional.empty();
    }

    private static Vector4f project(Matrix4f modelView, Matrix4f projection, Vec3 cameraPos, double x, double y,
            double z) {
        Vector4f view = new Vector4f(
                (float) (x - cameraPos.x),
                (float) (y - cameraPos.y),
                (float) (z - cameraPos.z),
                1.0F);
        modelView.transform(view);
        projection.transform(view);
        return view;
    }

    static void renderScreenPaint(GuiGraphics graphics, ScreenRect rect, float progress, long seed) {
        if (!EmaKillerPaintGeometry.hasUsableArea(rect)) {
            return;
        }
        for (Stroke stroke : EmaKillerPaintGeometry.generateStrokes(rect, progress, seed)) {
            addScreenStroke(graphics, stroke);
        }
        graphics.flush();
    }

    private static void addScreenStroke(GuiGraphics graphics, Stroke stroke) {
        float dx = stroke.x2() - stroke.x1();
        float dy = stroke.y2() - stroke.y1();
        float length = Mth.sqrt(dx * dx + dy * dy);
        if (length <= 0.001F) {
            return;
        }
        float alpha = Mth.clamp(stroke.alpha(), 0.0F, 1.0F);
        int color = ((int) (alpha * 255.0F) << 24) | 0xF20A08;
        float half = Math.max(1.0F, stroke.width() * 0.5F);
        float stepLength = Math.max(2.0F, stroke.width() * 0.32F);
        int steps = Math.max(1, Mth.ceil(length / stepLength));
        for (int i = 0; i <= steps; i++) {
            float t = i / (float) steps;
            float x = Mth.lerp(t, stroke.x1(), stroke.x2());
            float y = Mth.lerp(t, stroke.y1(), stroke.y2());
            int minX = Mth.floor(x - half);
            int minY = Mth.floor(y - half);
            int maxX = Mth.ceil(x + half);
            int maxY = Mth.ceil(y + half);
            graphics.fill(minX, minY, maxX, maxY, 400, color);
        }
    }

}
