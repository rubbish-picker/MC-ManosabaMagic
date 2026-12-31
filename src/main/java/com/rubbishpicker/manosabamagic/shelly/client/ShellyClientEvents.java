package com.rubbishpicker.manosabamagic.shelly.client;

import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;

import com.mojang.blaze3d.platform.GlStateManager;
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
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyExplosionEffectPayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyJumpKeyPayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyMagicKeyPayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellySetModePayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyShockwaveEffectPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.network.chat.Component;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ShellyClientEvents {
    private static final List<ActiveShockwave> ACTIVE_SHOCKWAVES = new ArrayList<>();
    private static final List<ActiveExplosion> ACTIVE_EXPLOSIONS = new ArrayList<>();
    private static int attackMagicHoldTicks = 0;
    private static long localShockwaveCooldownEndTick = 0L;
    private static int localShockwaveCooldownDurationTicks = 0;

    private ShellyClientEvents() {
    }

    private static boolean wasMagicKeyDown = false;
    private static boolean wasJumpKeyDown = false;

    private static final class ActiveShockwave {
        private final Vec3 start;
        private final Vec3 direction;
        private final Vec3 right;
        private final Vec3 up;
        private final double distance;
        private final long startTick;
        private final int durationTicks;

        private ActiveShockwave(Vec3 start, Vec3 direction, double distance, long startTick, int durationTicks) {
            this.start = start;
            this.direction = direction;
            this.right = createRight(direction);
            this.up = this.right.cross(direction).normalize();
            this.distance = distance;
            this.startTick = startTick;
            this.durationTicks = durationTicks;
        }

        private boolean isExpired(float ageTicks) {
            return ageTicks > this.durationTicks + 3.0F;
        }
    }

    private static final class ActiveExplosion {
        private final Vec3 center;
        private final boolean breakBlocks;
        private final long startTick;
        private final int durationTicks;

        private ActiveExplosion(Vec3 center, boolean breakBlocks, long startTick, int durationTicks) {
            this.center = center;
            this.breakBlocks = breakBlocks;
            this.startTick = startTick;
            this.durationTicks = durationTicks;
        }

        private boolean isExpired(float ageTicks) {
            return ageTicks > this.durationTicks + 3.0F;
        }
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            ACTIVE_SHOCKWAVES.clear();
            ACTIVE_EXPLOSIONS.clear();
            wasMagicKeyDown = false;
            wasJumpKeyDown = false;
            attackMagicHoldTicks = 0;
            return;
        }

        pruneExpiredEffects(mc.level.getGameTime(), 0.0F);

        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.SHELLY, "shelly")) {
            ShellyClientState.reset();
            wasMagicKeyDown = false;
            wasJumpKeyDown = false;
            attackMagicHoldTicks = 0;
            localShockwaveCooldownEndTick = 0L;
            localShockwaveCooldownDurationTicks = 0;
            return;
        }

        if (mc.screen == null && KeyMappings.SHELLY_MODE_TOGGLE != null) {
            while (KeyMappings.SHELLY_MODE_TOGGLE.consumeClick()) {
                boolean nextAttackMode = !ShellyClientState.isAttackMode();
                if (!nextAttackMode && wasMagicKeyDown) {
                    PacketDistributor.sendToServer(new ShellyMagicKeyPayload(false));
                    wasMagicKeyDown = false;
                }
                if (nextAttackMode && wasJumpKeyDown) {
                    PacketDistributor.sendToServer(new ShellyJumpKeyPayload(false));
                    wasJumpKeyDown = false;
                }
                ShellyClientState.setAttackMode(nextAttackMode);
                PacketDistributor.sendToServer(new ShellySetModePayload(nextAttackMode));
                if (nextAttackMode) {
                    mc.player.displayClientMessage(Component.literal("§6Shelly 模式：攻击"), true);
                } else {
                    mc.player.displayClientMessage(Component.literal("§7Shelly 模式：移动（按")
                            .append(KeyMappings.useMagicKeyMessage())
                            .append("冲刺，落地并短暂冷却后恢复）"), true);
                }
            }
        }

        if (KeyMappings.USE_MAGIC == null) {
            return;
        }

        boolean magicKeyDown = KeyMappings.isPhysicallyDown(mc, KeyMappings.USE_MAGIC);
        boolean jumpKeyDown = mc.options.keyJump.isDown();

        if (!ShellyClientState.isAttackMode()) {
            attackMagicHoldTicks = 0;
            if (mc.screen != null) {
                wasMagicKeyDown = magicKeyDown;
                if (wasJumpKeyDown) {
                    PacketDistributor.sendToServer(new ShellyJumpKeyPayload(false));
                    wasJumpKeyDown = false;
                }
                return;
            }
            if (magicKeyDown && !wasMagicKeyDown) {
                PacketDistributor.sendToServer(new ShellyMagicKeyPayload(true));
            }
            if (jumpKeyDown != wasJumpKeyDown) {
                PacketDistributor.sendToServer(new ShellyJumpKeyPayload(jumpKeyDown));
                wasJumpKeyDown = jumpKeyDown;
            }
            wasMagicKeyDown = magicKeyDown;
            return;
        }

        if (mc.screen != null) {
            if (wasMagicKeyDown) {
                PacketDistributor.sendToServer(new ShellyMagicKeyPayload(false));
                wasMagicKeyDown = false;
            }
            if (wasJumpKeyDown) {
                PacketDistributor.sendToServer(new ShellyJumpKeyPayload(false));
                wasJumpKeyDown = false;
            }
            attackMagicHoldTicks = 0;
            return;
        }

        boolean shockwaveReady = isShockwaveReady(mc);
        boolean sendMagicKeyDown = magicKeyDown && shockwaveReady;
        if (magicKeyDown && shockwaveReady) {
            attackMagicHoldTicks++;
        } else {
            if (wasMagicKeyDown && attackMagicHoldTicks >= Config.SHELLY_SERVER.shockwaveChargeTicks.get()
                    && shockwaveReady) {
                localShockwaveCooldownDurationTicks = Config.SHELLY_SERVER.shockwaveCooldownTicks.get();
                localShockwaveCooldownEndTick = mc.level.getGameTime() + localShockwaveCooldownDurationTicks;
            }
            attackMagicHoldTicks = 0;
        }

        if (sendMagicKeyDown != wasMagicKeyDown) {
            PacketDistributor.sendToServer(new ShellyMagicKeyPayload(sendMagicKeyDown));
            wasMagicKeyDown = sendMagicKeyDown;
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || (ACTIVE_SHOCKWAVES.isEmpty() && ACTIVE_EXPLOSIONS.isEmpty())) {
            return;
        }

        float partialTick = event.getPartialTick().getGameTimeDeltaPartialTick(false);
        long gameTime = mc.level.getGameTime();
        pruneExpiredEffects(gameTime, partialTick);
        if (ACTIVE_SHOCKWAVES.isEmpty() && ACTIVE_EXPLOSIONS.isEmpty()) {
            return;
        }

        PoseStack poseStack = event.getPoseStack();
        Vec3 cameraPos = event.getCamera().getPosition();

        poseStack.pushPose();
        poseStack.translate(-cameraPos.x, -cameraPos.y, -cameraPos.z);

        RenderSystem.enableBlend();
        RenderSystem.blendFuncSeparate(
                GlStateManager.SourceFactor.SRC_ALPHA,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA,
                GlStateManager.SourceFactor.ONE,
                GlStateManager.DestFactor.ONE_MINUS_SRC_ALPHA);
        RenderSystem.depthMask(false);
        RenderSystem.disableCull();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);

        Tesselator tesselator = Tesselator.getInstance();
        BufferBuilder buffer = tesselator.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        boolean hasGeometry = false;
        for (ActiveShockwave shockwave : ACTIVE_SHOCKWAVES) {
            float ageTicks = (gameTime - shockwave.startTick) + partialTick;
            if (shockwave.isExpired(ageTicks)) {
                continue;
            }
            renderShockwave(buffer, poseStack, shockwave, ageTicks);
            hasGeometry = true;
        }
        for (ActiveExplosion explosion : ACTIVE_EXPLOSIONS) {
            float ageTicks = (gameTime - explosion.startTick) + partialTick;
            if (explosion.isExpired(ageTicks)) {
                continue;
            }
            renderExplosion(buffer, poseStack, explosion, ageTicks);
            hasGeometry = true;
        }

        if (hasGeometry) {
            BufferUploader.drawWithShader(buffer.buildOrThrow());
        }

        RenderSystem.enableCull();
        RenderSystem.depthMask(true);
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    public static void addShockwaveEffect(ShellyShockwaveEffectPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        Vec3 direction = new Vec3(payload.dirX(), payload.dirY(), payload.dirZ());
        if (direction.lengthSqr() < 1.0E-6D) {
            direction = new Vec3(0.0D, 0.0D, 1.0D);
        } else {
            direction = direction.normalize();
        }

        int durationTicks = Math.max(1, payload.travelTicks());
        ACTIVE_SHOCKWAVES.add(new ActiveShockwave(
                new Vec3(payload.startX(), payload.startY(), payload.startZ()),
                direction,
                payload.distance(),
                mc.level.getGameTime(),
                durationTicks));
        if (ACTIVE_SHOCKWAVES.size() > 16) {
            ACTIVE_SHOCKWAVES.remove(0);
        }
    }

    public static void addExplosionEffect(ShellyExplosionEffectPayload payload) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null) {
            return;
        }

        int durationTicks = payload.breakBlocks() ? 11 : 8;
        ACTIVE_EXPLOSIONS.add(new ActiveExplosion(
                new Vec3(payload.x(), payload.y(), payload.z()),
                payload.breakBlocks(),
                mc.level.getGameTime(),
                durationTicks));
        if (ACTIVE_EXPLOSIONS.size() > 16) {
            ACTIVE_EXPLOSIONS.remove(0);
        }
    }

    private static void pruneExpiredEffects(long gameTime, float partialTick) {
        Iterator<ActiveShockwave> shockwaveIterator = ACTIVE_SHOCKWAVES.iterator();
        while (shockwaveIterator.hasNext()) {
            ActiveShockwave shockwave = shockwaveIterator.next();
            float ageTicks = (gameTime - shockwave.startTick) + partialTick;
            if (shockwave.isExpired(ageTicks)) {
                shockwaveIterator.remove();
            }
        }

        Iterator<ActiveExplosion> explosionIterator = ACTIVE_EXPLOSIONS.iterator();
        while (explosionIterator.hasNext()) {
            ActiveExplosion explosion = explosionIterator.next();
            float ageTicks = (gameTime - explosion.startTick) + partialTick;
            if (explosion.isExpired(ageTicks)) {
                explosionIterator.remove();
            }
        }
    }

    private static void renderShockwave(BufferBuilder buffer, PoseStack poseStack, ActiveShockwave shockwave,
            float ageTicks) {
        float travelProgress = Mth.clamp(ageTicks / shockwave.durationTicks, 0.0F, 1.0F);
        float lingerProgress = Mth.clamp((ageTicks - shockwave.durationTicks) / 3.0F, 0.0F, 1.0F);
        float visibility = 1.0F - lingerProgress;
        Vec3 front = shockwave.start.add(shockwave.direction.scale(shockwave.distance * travelProgress));

        double width = 3.0D + 0.50D * travelProgress;
        double height = 1.10D + 0.16D * travelProgress;
        double thickness = 0.22D + 0.05D * (1.0D - travelProgress);
        float shellAlpha = (0.34F + 0.10F * (1.0F - travelProgress)) * visibility;
        float coreAlpha = (0.54F + 0.08F * (1.0F - travelProgress)) * visibility;

        for (int layer = 0; layer < 3; layer++) {
            double layerDepth = thickness * layer;
            double layerWidth = width * (1.0D - layer * 0.06D);
            double layerHeight = height * (1.0D - layer * 0.08D);
            float layerAlpha = shellAlpha * (1.0F - layer * 0.24F);
            renderShockwaveBanana(
                    buffer,
                    poseStack,
                    front.subtract(shockwave.direction.scale(layerDepth)),
                    shockwave.right,
                    shockwave.up,
                    shockwave.direction,
                    layerWidth,
                    layerHeight,
                    layerAlpha,
                    0.78F,
                    0.90F,
                    1.0F);
        }

        renderShockwaveBanana(
                buffer,
                poseStack,
                front.add(shockwave.direction.scale(0.06D)),
                shockwave.right,
                shockwave.up,
                shockwave.direction,
                width * 0.78D,
                height * 0.86D,
                coreAlpha,
                0.96F,
                0.98F,
                1.0F);
    }

    private static void renderShockwaveBanana(
            BufferBuilder buffer,
            PoseStack poseStack,
            Vec3 front,
            Vec3 right,
            Vec3 up,
            Vec3 direction,
            double width,
            double height,
            float alpha,
            float red,
            float green,
            float blue) {
        int segments = 22;
        for (int i = 0; i < segments; i++) {
            double t0 = -1.0D + (2.0D * i) / segments;
            double t1 = -1.0D + (2.0D * (i + 1)) / segments;

            Vec3 outer0 = sampleBananaCurve(front, right, up, direction, width, height, t0, false);
            Vec3 inner0 = sampleBananaCurve(front, right, up, direction, width, height, t0, true);
            Vec3 inner1 = sampleBananaCurve(front, right, up, direction, width, height, t1, true);
            Vec3 outer1 = sampleBananaCurve(front, right, up, direction, width, height, t1, false);

            float segment0 = (float) Math.pow(1.0D - Math.abs(t0), 0.58D);
            float segment1 = (float) Math.pow(1.0D - Math.abs(t1), 0.58D);
            float outerAlpha0 = alpha * (0.55F + 0.45F * segment0);
            float outerAlpha1 = alpha * (0.55F + 0.45F * segment1);
            float innerAlpha0 = alpha * (0.20F + 0.20F * segment0);
            float innerAlpha1 = alpha * (0.20F + 0.20F * segment1);

            buffer.addVertex(poseStack.last(), (float) outer0.x, (float) outer0.y, (float) outer0.z)
                    .setColor(red, green, blue, outerAlpha0);
            buffer.addVertex(poseStack.last(), (float) inner0.x, (float) inner0.y, (float) inner0.z)
                    .setColor(red, green, blue, innerAlpha0);
            buffer.addVertex(poseStack.last(), (float) inner1.x, (float) inner1.y, (float) inner1.z)
                    .setColor(red, green, blue, innerAlpha1);
            buffer.addVertex(poseStack.last(), (float) outer1.x, (float) outer1.y, (float) outer1.z)
                    .setColor(red, green, blue, outerAlpha1);
        }
    }

    private static Vec3 sampleBananaCurve(
            Vec3 front,
            Vec3 right,
            Vec3 up,
            Vec3 direction,
            double width,
            double height,
            double t,
            boolean inner) {
        double absT = Math.abs(t);
        double curve = Math.pow(1.0D - absT, 0.74D);
        double widthScale = inner ? 0.72D : 1.0D;
        double heightScale = inner ? 0.42D : 1.0D;
        double lateral = width * 0.5D * widthScale * t;
        double vertical = height * heightScale * curve + (inner ? 0.20D : 0.06D);
        double forward = (inner ? 0.10D : 0.26D) + curve * (inner ? 0.16D : 0.34D);
        double downwardBias = inner ? 0.18D : 0.0D;
        return front
                .add(right.scale(lateral))
                .add(up.scale(vertical - downwardBias))
                .add(direction.scale(forward));
    }

    private static void renderExplosion(BufferBuilder buffer, PoseStack poseStack, ActiveExplosion explosion,
            float ageTicks) {
        float progress = Mth.clamp(ageTicks / explosion.durationTicks, 0.0F, 1.0F);
        float fade = 1.0F - Mth.clamp((ageTicks - explosion.durationTicks + 2.0F) / 3.0F, 0.0F, 1.0F);
        double radius = explosion.breakBlocks ? 4.2D : 2.2D;
        double outerRadius = radius * (0.28D + 0.92D * progress);
        double innerRadius = outerRadius * 0.58D;
        double crownHeight = (explosion.breakBlocks ? 1.4D : 0.9D) * (1.0D - progress * 0.35D);
        float shellAlpha = (explosion.breakBlocks ? 0.52F : 0.40F) * fade;
        float ringAlpha = (explosion.breakBlocks ? 0.36F : 0.28F) * fade;
        Vec3 center = explosion.center.add(0.0D, 0.05D, 0.0D);

        renderExplosionRing(buffer, poseStack, center, innerRadius, outerRadius, ringAlpha);
        renderExplosionCrown(buffer, poseStack, center, outerRadius, crownHeight, shellAlpha);
    }

    private static void renderExplosionRing(
            BufferBuilder buffer,
            PoseStack poseStack,
            Vec3 center,
            double innerRadius,
            double outerRadius,
            float alpha) {
        int segments = 28;
        for (int i = 0; i < segments; i++) {
            double angle0 = (Math.PI * 2.0D * i) / segments;
            double angle1 = (Math.PI * 2.0D * (i + 1)) / segments;
            Vec3 inner0 = center.add(Math.cos(angle0) * innerRadius, 0.0D, Math.sin(angle0) * innerRadius);
            Vec3 outer0 = center.add(Math.cos(angle0) * outerRadius, 0.0D, Math.sin(angle0) * outerRadius);
            Vec3 outer1 = center.add(Math.cos(angle1) * outerRadius, 0.0D, Math.sin(angle1) * outerRadius);
            Vec3 inner1 = center.add(Math.cos(angle1) * innerRadius, 0.0D, Math.sin(angle1) * innerRadius);

            buffer.addVertex(poseStack.last(), (float) inner0.x, (float) inner0.y, (float) inner0.z)
                    .setColor(0.92F, 0.96F, 1.0F, alpha * 0.88F);
            buffer.addVertex(poseStack.last(), (float) outer0.x, (float) outer0.y, (float) outer0.z)
                    .setColor(0.78F, 0.90F, 1.0F, 0.0F);
            buffer.addVertex(poseStack.last(), (float) outer1.x, (float) outer1.y, (float) outer1.z)
                    .setColor(0.78F, 0.90F, 1.0F, 0.0F);
            buffer.addVertex(poseStack.last(), (float) inner1.x, (float) inner1.y, (float) inner1.z)
                    .setColor(0.92F, 0.96F, 1.0F, alpha * 0.88F);
        }
    }

    private static void renderExplosionCrown(
            BufferBuilder buffer,
            PoseStack poseStack,
            Vec3 center,
            double radius,
            double height,
            float alpha) {
        int segments = 24;
        for (int i = 0; i < segments; i++) {
            double angle0 = (Math.PI * 2.0D * i) / segments;
            double angle1 = (Math.PI * 2.0D * (i + 1)) / segments;
            Vec3 base0 = center.add(Math.cos(angle0) * radius, 0.0D, Math.sin(angle0) * radius);
            Vec3 top0 = center.add(Math.cos(angle0) * radius * 0.56D, height, Math.sin(angle0) * radius * 0.56D);
            Vec3 top1 = center.add(Math.cos(angle1) * radius * 0.56D, height, Math.sin(angle1) * radius * 0.56D);
            Vec3 base1 = center.add(Math.cos(angle1) * radius, 0.0D, Math.sin(angle1) * radius);

            buffer.addVertex(poseStack.last(), (float) base0.x, (float) base0.y, (float) base0.z)
                    .setColor(0.82F, 0.91F, 1.0F, alpha * 0.70F);
            buffer.addVertex(poseStack.last(), (float) top0.x, (float) top0.y, (float) top0.z)
                    .setColor(0.97F, 0.99F, 1.0F, alpha * 0.18F);
            buffer.addVertex(poseStack.last(), (float) top1.x, (float) top1.y, (float) top1.z)
                    .setColor(0.97F, 0.99F, 1.0F, alpha * 0.18F);
            buffer.addVertex(poseStack.last(), (float) base1.x, (float) base1.y, (float) base1.z)
                    .setColor(0.82F, 0.91F, 1.0F, alpha * 0.70F);
        }
    }

    private static Vec3 createRight(Vec3 direction) {
        Vec3 reference = Math.abs(direction.y) > 0.92D ? new Vec3(1.0D, 0.0D, 0.0D) : new Vec3(0.0D, 1.0D, 0.0D);
        Vec3 right = direction.cross(reference);
        if (right.lengthSqr() < 1.0E-6D) {
            right = new Vec3(1.0D, 0.0D, 0.0D);
        }
        return right.normalize();
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
    }

    public static boolean shouldRenderDashIcon() {
        Minecraft mc = Minecraft.getInstance();
        return CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.SHELLY, "shelly")
                && !ShellyClientState.isAttackMode();
    }

    public static boolean isAttackMode() {
        return ShellyClientState.isAttackMode();
    }

    public static boolean isDashReady() {
        return ShellyClientState.isDashRecovered();
    }

    public static float getShockwaveChargeProgress() {
        Minecraft mc = Minecraft.getInstance();
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.SHELLY, "shelly")
                || !ShellyClientState.isAttackMode()
                || !isShockwaveReady(mc)) {
            return 0.0f;
        }
        int chargeTicks = Math.max(1, Config.SHELLY_SERVER.shockwaveChargeTicks.get());
        return Mth.clamp(attackMagicHoldTicks / (float) chargeTicks, 0.0f, 1.0f);
    }

    private static boolean isShockwaveReady(Minecraft mc) {
        return mc != null && mc.level != null && mc.level.getGameTime() >= localShockwaveCooldownEndTick;
    }

    public static float getShockwaveCooldownProgress() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null
                || !CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.SHELLY, "shelly")) {
            return 0.0f;
        }
        if (localShockwaveCooldownDurationTicks <= 0) {
            return 0.0f;
        }
        long remaining = localShockwaveCooldownEndTick - mc.level.getGameTime();
        if (remaining <= 0L) {
            return 0.0f;
        }
        return Mth.clamp(remaining / (float) localShockwaveCooldownDurationTicks, 0.0f, 1.0f);
    }

    public static float getDashCooldownProgress() {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null
                || !CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.SHELLY, "shelly")
                || ShellyClientState.isAttackMode()) {
            return 0.0f;
        }
        int duration = ShellyClientState.getDashCooldownDurationTicks();
        if (duration <= 0) {
            return 0.0f;
        }
        long remaining = ShellyClientState.getDashCooldownEndTick() - mc.level.getGameTime();
        if (remaining <= 0L) {
            return 0.0f;
        }
        return Mth.clamp(remaining / (float) duration, 0.0f, 1.0f);
    }
}
