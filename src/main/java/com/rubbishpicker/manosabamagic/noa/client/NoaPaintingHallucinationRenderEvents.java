package com.rubbishpicker.manosabamagic.noa.client;

import java.lang.reflect.Method;
import java.util.Optional;

import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.VertexConsumer;
import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.client.Minecraft;
import net.minecraft.client.renderer.LightTexture;
import net.minecraft.client.renderer.MultiBufferSource;
import net.minecraft.client.renderer.RenderType;
import net.minecraft.client.renderer.texture.OverlayTexture;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;

public final class NoaPaintingHallucinationRenderEvents {
    private static Method getImageIdentifierMethod;
    private static Object fullSizeEnum;
    private static Method getPaintingMethod;
    private static Method widthMethod;
    private static Method heightMethod;
    private static boolean reflectionFailed;
    private static boolean probeDiagnosticsLogged;

    private NoaPaintingHallucinationRenderEvents() {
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

        NoaPaintingHallucinationClientState.ActiveHallucination active =
                NoaPaintingHallucinationClientState.getActiveHallucination(mc.level.getGameTime());
        if (active == null) {
            return;
        }
        float alpha = active.alpha(mc.level.getGameTime());
        if (alpha <= 0.01F) {
            return;
        }

        ResourceLocation texture = resolvePaintingTexture(active.motive());
        logProbeDiagnostics(active.motive(), texture, alpha);
        if (texture == null) {
            return;
        }
        renderBillboard(event.getPoseStack(), event.getCamera().getPosition(), mc.player.getEyePosition(),
                mc.player.getViewVector(event.getPartialTick().getGameTimeDeltaPartialTick(false)), active.motive(),
                texture, alpha);
    }

    private static void renderBillboard(PoseStack poseStack, Vec3 cameraPos, Vec3 eyePos, Vec3 look,
            ResourceLocation motive, ResourceLocation texture, float alpha) {
        Vec3 forward = safeNormalize(look, new Vec3(0.0D, 0.0D, 1.0D));
        Vec3 right = safeNormalize(new Vec3(0.0D, 1.0D, 0.0D).cross(forward), new Vec3(1.0D, 0.0D, 0.0D));
        Vec3 up = safeNormalize(forward.cross(right), new Vec3(0.0D, 1.0D, 0.0D));

        double aspect = resolveAspectRatio(motive);
        double height = 1.35D;
        double width = height * aspect;
        Vec3 center = eyePos.add(forward.scale(3.0D)).add(up.scale(0.05D));
        Vec3 halfRight = right.scale(width * 0.5D);
        Vec3 halfUp = up.scale(height * 0.5D);

        Vec3 p1 = center.subtract(halfRight).add(halfUp).subtract(cameraPos);
        Vec3 p2 = center.add(halfRight).add(halfUp).subtract(cameraPos);
        Vec3 p3 = center.add(halfRight).subtract(halfUp).subtract(cameraPos);
        Vec3 p4 = center.subtract(halfRight).subtract(halfUp).subtract(cameraPos);

        poseStack.pushPose();
        MultiBufferSource.BufferSource bufferSource = Minecraft.getInstance().renderBuffers().bufferSource();
        RenderType renderType = RenderType.entityTranslucent(texture);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        VertexConsumer consumer = bufferSource.getBuffer(renderType);
        int colorAlpha = Math.max(0, Math.min(255, Math.round(alpha * 255.0F)));
        addPaintingVertex(poseStack.last(), consumer, p1, 0.0F, 0.0F, colorAlpha, forward);
        addPaintingVertex(poseStack.last(), consumer, p2, 1.0F, 0.0F, colorAlpha, forward);
        addPaintingVertex(poseStack.last(), consumer, p3, 1.0F, 1.0F, colorAlpha, forward);
        addPaintingVertex(poseStack.last(), consumer, p4, 0.0F, 1.0F, colorAlpha, forward);
        bufferSource.endBatch(renderType);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.disableBlend();
        poseStack.popPose();
    }

    private static void addPaintingVertex(PoseStack.Pose pose, VertexConsumer consumer, Vec3 point,
            float u, float v, int alpha, Vec3 forward) {
        consumer.addVertex(pose, (float) point.x, (float) point.y, (float) point.z)
                .setColor(255, 255, 255, alpha)
                .setUv(u, v)
                .setOverlay(OverlayTexture.NO_OVERLAY)
                .setLight(LightTexture.FULL_BRIGHT)
                .setNormal(pose, (float) -forward.x, (float) -forward.y, (float) -forward.z);
    }

    private static ResourceLocation resolvePaintingTexture(ResourceLocation motive) {
        if (motive == null || reflectionFailed) {
            return null;
        }
        try {
            ensureReflection();
            if (getImageIdentifierMethod == null || fullSizeEnum == null) {
                return null;
            }
            Object value = getImageIdentifierMethod.invoke(null, motive, fullSizeEnum);
            return value instanceof ResourceLocation texture ? texture : null;
        } catch (Throwable t) {
            reflectionFailed = true;
            ManosabaMagic.LOGGER.debug("NOA painting hallucination texture lookup failed for {}", motive, t);
            return null;
        }
    }

    private static double resolveAspectRatio(ResourceLocation motive) {
        if (motive == null || reflectionFailed) {
            return 1.0D;
        }
        try {
            ensureReflection();
            if (getPaintingMethod == null || widthMethod == null || heightMethod == null) {
                return 1.0D;
            }
            Object optional = getPaintingMethod.invoke(null, motive);
            if (!(optional instanceof Optional<?> opt) || opt.isEmpty()) {
                return 1.0D;
            }
            Object painting = opt.get();
            Object width = widthMethod.invoke(painting);
            Object height = heightMethod.invoke(painting);
            if (width instanceof Integer w && height instanceof Integer h && h > 0) {
                return Math.max(0.25D, Math.min(4.0D, w / (double) h));
            }
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.debug("NOA painting hallucination aspect lookup failed for {}", motive, t);
        }
        return 1.0D;
    }

    private static void logProbeDiagnostics(ResourceLocation motive, ResourceLocation texture, float alpha) {
        if (probeDiagnosticsLogged || !NoaPaintingHallucinationVisualProbeCapture.isEnabled()) {
            return;
        }
        probeDiagnosticsLogged = true;
        ManosabaMagic.LOGGER.info(
                "[NoaPaintingVisualProbe] render active motive={} alpha={} texture={} aspect={} reflectionFailed={}",
                motive,
                alpha,
                texture,
                resolveAspectRatio(motive),
                reflectionFailed);
    }

    @SuppressWarnings({ "unchecked", "rawtypes" })
    private static void ensureReflection() throws ReflectiveOperationException {
        if (getImageIdentifierMethod != null || reflectionFailed) {
            return;
        }
        Class<?> managerClass = Class.forName("net.conczin.immersive_paintings.ClientPaintingManager");
        Class<?> sizeClass = Class.forName("net.conczin.immersive_paintings.Painting$Size");
        Class<?> paintingClass = Class.forName("net.conczin.immersive_paintings.Painting");
        getImageIdentifierMethod = managerClass.getMethod("getImageIdentifier", ResourceLocation.class, sizeClass);
        getPaintingMethod = managerClass.getMethod("getPainting", ResourceLocation.class);
        fullSizeEnum = Enum.valueOf(sizeClass.asSubclass(Enum.class), "FULL");
        widthMethod = paintingClass.getMethod("width");
        heightMethod = paintingClass.getMethod("height");
    }

    private static Vec3 safeNormalize(Vec3 value, Vec3 fallback) {
        if (value == null || value.lengthSqr() < 1.0E-8D) {
            return fallback;
        }
        return value.normalize();
    }
}
