package com.rubbishpicker.manosabamagic.common.witchfactor.client.tools;

import java.util.List;
import java.util.Locale;
import com.mojang.blaze3d.systems.RenderSystem;
import com.mojang.blaze3d.shaders.AbstractUniform;
import com.mojang.blaze3d.vertex.BufferBuilder;
import com.mojang.blaze3d.vertex.BufferUploader;
import com.mojang.blaze3d.vertex.DefaultVertexFormat;
import com.mojang.blaze3d.vertex.PoseStack;
import com.mojang.blaze3d.vertex.Tesselator;
import com.mojang.blaze3d.vertex.VertexFormat;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.mixin.PostChainPassesAccessor;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorStageProfile;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchEffectTuning;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchFactorClientState;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.renderer.EffectInstance;
import net.minecraft.client.renderer.GameRenderer;
import net.minecraft.client.renderer.PostChain;
import net.minecraft.client.renderer.PostPass;
import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.util.Mth;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import org.joml.Matrix4f;
import org.joml.Vector4f;

public final class WitchVisualCoreTools {
    private static final ResourceLocation VIGNETTE_LOCATION = ResourceLocation
            .withDefaultNamespace("textures/misc/vignette.png");
    private static final ResourceLocation COLOR_POST_EFFECT = ResourceLocation.fromNamespaceAndPath(
            ManosabaMagic.MODID, "shaders/post/witch_color_pass.json");
    private static float flashOverlayAlpha = 0.0f;
    private static float flashOverlayPeakAlpha = 0.0f;
    private static long stage1FlashStartMs = 0L;
    private static long stage1FlashEndMs = 0L;
    private static long stage1NextFlashRollMs = 0L;
    private static boolean peripheralShadowVisible = false;
    private static Vec3 peripheralShadowPos = Vec3.ZERO;
    private static long peripheralShadowExpireTick = 0L;
    private static long nextPeripheralShadowAttemptTick = 0L;
    private static final long FOCUS_LOST_GRACE_MS = 180L;
    private static final double FOCUS_TOLERANCE_SQR = 0.18D * 0.18D;
    private static BlockPos focusedBlockPos = null;
    private static Direction focusedFace = null;
    private static Vec3 focusedHitPoint = null;
    private static long focusedSinceMs = 0L;
    private static long focusedLastSeenMs = 0L;
    private static boolean debugFocusHit = false;
    private static boolean debugFocusProjected = false;
    private static float debugFocusU = 0.0f;
    private static float debugFocusV = 0.0f;
    private static float debugBreathFactor = 0.0f;
    private static long debugFocusedMs = 0L;
    private static long debugLastChainLogMs = 0L;
    private static boolean ownsColorPostEffect = false;
    private static boolean colorPostLoadFailed = false;
    private static long colorPostWarnMs = 0L;
    private static long noiseMonoUntilMs = 0L;
    private static long nextNoiseMonoRollMs = 0L;
    private static float noiseMonoBlend = 0.0f;
    private static float noiseSnowStrength = 0.0f;
    private static long clearMonoUntilMs = 0L;
    private static long clearMonoStartMs = 0L;
    private static int clearMonoDurationMs = 0;
    private static long nextClearMonoRollMs = 0L;
    private static float clearMonoBlend = 0.0f;

    private WitchVisualCoreTools() {
    }

    public static void tick(Minecraft mc, WitchFactorStageProfile profile, int seed) {
        if (!WitchEffectTuning.isMasterEnabled()) {
            flashOverlayPeakAlpha = 0.0f;
            flashOverlayAlpha = 0.0f;
            stage1FlashStartMs = 0L;
            stage1FlashEndMs = 0L;
            stage1NextFlashRollMs = 0L;
            disableColorPostShader(mc);
            clearFocusState();
            clearDebugState();
            clearNoiseState();
            clearMonoState();
            return;
        }
        float stage1Scale = stageScale(1);
        float stage2Scale = stageScale(2);
        float stage4Scale = stageScale(4);
        boolean stage5Mode = profile.stage() >= 5;
        boolean monoClearMode = stage5Mode && isMonoClearMode(profile);

        if (profile.stage() >= 1 && profile.stage() < 5 && stage1Scale > 0.0f) {
            tickFlashOverlay(mc);
        } else {
            flashOverlayAlpha = Mth.lerp(0.20f, flashOverlayAlpha, 0.0f);
            if (flashOverlayAlpha < 0.005f) {
                flashOverlayAlpha = 0.0f;
            }
        }

        if (stage5Mode || stage2Scale > 0.0f) {
            long nowMs = System.currentTimeMillis();
            if (stage5Mode) {
                clearFocusState();
                clearDebugState();
                clearNoiseState();
                tickClearMonoState(mc, nowMs, monoClearMode);
            } else {
                clearMonoState();
                tickNoiseState(mc, nowMs, stage4Scale);
            }
        } else {
            clearFocusState();
            clearDebugState();
            clearNoiseState();
            clearMonoState();
        }
    }

    public static void syncColorPostShader(Minecraft mc, WitchFactorStageProfile profile) {
        if (ownsColorPostEffect && mc.gameRenderer.currentEffect() == null) {
            ownsColorPostEffect = false;
        }
        float stage2Scale = stageScale(2);
        boolean stage5Mode = profile.stage() >= 5;
        boolean monoClearMode = stage5Mode && isMonoClearMode(profile);
        boolean shouldEnable = mc.level != null
                && mc.player != null
                && ((stage2Scale > 0.0f && !stage5Mode) || monoClearMode);
        if (!shouldEnable) {
            if (ownsColorPostEffect || colorPostLoadFailed) {
                disableColorPostShader(mc);
            }
            return;
        }
        if (colorPostLoadFailed) {
            return;
        }
        if (ownsColorPostEffect) {
            return;
        }
        if (mc.gameRenderer.currentEffect() != null) {
            return;
        }
        mc.gameRenderer.loadEffect(COLOR_POST_EFFECT);
        ownsColorPostEffect = mc.gameRenderer.currentEffect() != null;
        if (!ownsColorPostEffect) {
            colorPostLoadFailed = true;
            ManosabaMagic.LOGGER.warn("[WITCH_COLOR_POST] loadEffect failed for {}", COLOR_POST_EFFECT);
        }
    }

    public static void tickPeripheralShadow(Minecraft mc, WitchFactorStageProfile profile, long gameTick, int seed) {
        float stage2Scale = stageScale(2);
        boolean stage5Mode = profile.stage() >= 5;
        if (mc.player == null
                || mc.level == null
                || stage2Scale <= 0.0f
                || stage5Mode
                || !Config.WITCH_CLIENT.stage2ShadowEnabled.get()) {
            peripheralShadowVisible = false;
            return;
        }

        if (peripheralShadowVisible) {
            if (gameTick >= peripheralShadowExpireTick) {
                peripheralShadowVisible = false;
            } else {
                Vec3 look = mc.player.getLookAngle().normalize();
                Vec3 toShadow = peripheralShadowPos.subtract(mc.player.getEyePosition()).normalize();
                double dot = look.dot(toShadow);
                if (dot > 0.80) {
                    peripheralShadowVisible = false;
                }
                return;
            }
        }

        if (gameTick < nextPeripheralShadowAttemptTick) {
            return;
        }
        int minGap = scaleIntervalInverseSeverity(
                Config.WITCH_CLIENT.stage2ShadowAttemptMinTicks.get(),
                stage2Scale,
                5);
        int maxGap = scaleIntervalInverseSeverity(
                Config.WITCH_CLIENT.stage2ShadowAttemptMaxTicks.get(),
                stage2Scale,
                5);
        if (maxGap < minGap) {
            maxGap = minGap;
        }
        int delta = maxGap - minGap + 1;
        nextPeripheralShadowAttemptTick = gameTick + minGap + (delta > 1 ? mc.player.getRandom().nextInt(delta) : 0);
        float chance = (Config.WITCH_CLIENT.stage2ShadowSpawnChancePermille.get() / 1000.0f) * stage2Scale;
        if (!Config.WITCH_CLIENT.stage2ShadowForceShow.get() && mc.player.getRandom().nextFloat() > chance) {
            return;
        }

        Vec3 spawn = findShadowSpawnPos(mc, seed);
        if (spawn != null) {
            peripheralShadowPos = spawn;
            int minLife = Config.WITCH_CLIENT.stage2ShadowMinLifetimeTicks.get();
            int maxLife = Config.WITCH_CLIENT.stage2ShadowMaxLifetimeTicks.get();
            if (maxLife < minLife) {
                maxLife = minLife;
            }
            int lifeDelta = maxLife - minLife + 1;
            int baseLife = minLife + (lifeDelta > 1 ? mc.player.getRandom().nextInt(lifeDelta) : 0);
            int scaledLife = Math.max(4, Math.round(baseLife * stage2Scale * 0.45f));
            peripheralShadowExpireTick = gameTick + scaledLife;
            peripheralShadowVisible = true;
        }
    }

    public static void renderPeripheralShadow(RenderLevelStageEvent event, Minecraft mc, WitchFactorStageProfile profile) {
        float stage2Scale = stageScale(2);
        if (profile.stage() >= 5 || stage2Scale <= 0.0f || !peripheralShadowVisible) {
            return;
        }
        renderShadowSticker(event, stage2Scale);
    }

    public static void updateColorPostUniforms(
            RenderLevelStageEvent event,
            Minecraft mc,
            WitchFactorStageProfile profile,
            long nowMs) {
        float stage2Scale = stageScale(2);
        boolean stage5Mode = profile.stage() >= 5;
        boolean monoClearMode = stage5Mode && isMonoClearMode(profile);
        if ((!stage5Mode && stage2Scale <= 0.0f) || (stage5Mode && !monoClearMode)) {
            clearDebugState();
            return;
        }
        PostChain chain = mc.gameRenderer.currentEffect();
        if (!ownsColorPostEffect || chain == null) {
            long now = System.currentTimeMillis();
            if (now - colorPostWarnMs > 1500L) {
                colorPostWarnMs = now;
                ManosabaMagic.LOGGER.warn(
                        "[WITCH_COLOR_POST] no active post chain. owns={} chainNull={} currentEffectNull={}",
                        ownsColorPostEffect,
                        chain == null,
                        mc.gameRenderer.currentEffect() == null);
            }
            clearDebugState();
            return;
        }

        float baseIntensity = Mth.clamp(profile.visualWeight(), 0.0f, 1.45f);
        float colorStrength = monoClearMode ? 0.0f : Mth.clamp(
                baseIntensity * Config.WITCH_CLIENT.stage2ColorShiftStrength.get().floatValue(),
                0.0f,
                3.0f) * stage2Scale;
        float dangerStrength = monoClearMode ? 0.0f : Mth.clamp(
                baseIntensity * Config.WITCH_CLIENT.stage2DangerRedStrength.get().floatValue(),
                0.0f,
                3.0f) * stage2Scale;
        float dangerWarmThreshold = Mth.clamp(
                Config.WITCH_CLIENT.stage2DangerRedWarmThreshold.get().floatValue(),
                -0.2f,
                0.8f);
        float dangerSatThreshold = Mth.clamp(
                Config.WITCH_CLIENT.stage2DangerRedSatThreshold.get().floatValue(),
                0.0f,
                0.9f);
        float warmIgnoreThreshold = Mth.clamp(
                Config.WITCH_CLIENT.stage2WarmIgnoreThreshold.get().floatValue(),
                -0.2f,
                0.8f);
        float warmFullThreshold = Mth.clamp(
                Config.WITCH_CLIENT.stage2WarmFullThreshold.get().floatValue(),
                -0.1f,
                1.2f);
        if (warmFullThreshold <= warmIgnoreThreshold + 0.001f) {
            warmFullThreshold = warmIgnoreThreshold + 0.001f;
        }
        float torchCyanBoost = Mth.clamp(
                Config.WITCH_CLIENT.stage2TorchCyanBoost.get().floatValue(),
                0.0f,
                4.0f);
        float debugColorShiftMode = monoClearMode ? 0.0f : Mth.clamp(Config.WITCH_CLIENT.stage2DebugColorShiftMode.get(), 0, 4);
        float debugColorShiftBoost = monoClearMode ? 1.0f
                : Mth.clamp(Config.WITCH_CLIENT.stage2DebugColorShiftBoost.get().floatValue(), 0.1f, 20.0f);
        float breathStrength = monoClearMode ? 0.0f : Mth.clamp(
                Math.max(0.85f, baseIntensity) * Config.WITCH_CLIENT.stage2BreathStrength.get().floatValue(),
                0.0f,
                3.0f) * stage2Scale;
        float breathAmplitude = monoClearMode ? 0.0f : Mth.clamp(Config.WITCH_CLIENT.stage2BreathAmplitude.get().floatValue(), 0.0f, 12.0f) * stage2Scale;
        float witchTimeSec = (nowMs % 600000L) / 1000.0f;
        float stage4Scale = stageScale(4);
        boolean distortionEnabled = !monoClearMode
                && stage4Scale > 0.0f
                && Config.WITCH_CLIENT.stage4VisualEnabled.get();
        float distortionScale = stage4Scale;
        float geometryBreak = distortionEnabled
                ? Mth.clamp(
                        Config.WITCH_CLIENT.stage4GeometryBreakBase.get().floatValue(),
                        0.0f,
                        1.6f) * distortionScale
                : 0.0f;
        float monoNoise = distortionEnabled ? noiseMonoBlend * distortionScale : 0.0f;
        float snowNoise = distortionEnabled ? noiseSnowStrength * distortionScale : 0.0f;
        float monoClear = monoClearMode ? clearMonoBlend : 0.0f;
        float witchSeed = WitchFactorClientState.getSeed();

        FocusTracking focusTracking = monoClearMode ? FocusTracking.miss() : updateFocusedBlockFocus(event, mc, nowMs);
        float stareMs = focusTracking.stareMs();
        int breathTriggerMs = scaleIntervalInverseSeverity(
                Math.max(0, Config.WITCH_CLIENT.stage2BreathTriggerMs.get()),
                stage2Scale,
                150);
        int breathRampMs = Math.max(1, scaleIntervalInverseSeverity(
                Math.max(1, Config.WITCH_CLIENT.stage2BreathRampMs.get()),
                stage2Scale,
                100));
        float breathFactor = stareMs >= breathTriggerMs
                ? Mth.clamp((stareMs - breathTriggerMs) / breathRampMs, 0.0f, 1.0f)
                : 0.0f;
        float[] projection = projectFocusedPoint(event, focusTracking.hitPoint());
        float[] focusedParams = new float[] {
                projection[0],
                projection[1],
                projection[2],
                projection[3] > 0.5f ? breathFactor : 0.0f
        };
        debugFocusHit = focusTracking.hasHit();
        debugFocusProjected = projection[3] > 0.5f;
        debugFocusU = projection[0];
        debugFocusV = projection[1];
        debugBreathFactor = focusedParams[3];
        debugFocusedMs = (long) stareMs;

        List<PostPass> passes = ((PostChainPassesAccessor) chain).manosaba$getPasses();
        for (PostPass pass : passes) {
            EffectInstance effect = pass.getEffect();
            setUniform(effect, "ColorShiftStrength", colorStrength);
            setUniform(effect, "DangerRedStrength", dangerStrength);
            setUniform(effect, "DangerRedWarmThreshold", dangerWarmThreshold);
            setUniform(effect, "DangerRedSatThreshold", dangerSatThreshold);
            setUniform(effect, "WarmIgnoreThreshold", warmIgnoreThreshold);
            setUniform(effect, "WarmFullThreshold", warmFullThreshold);
            setUniform(effect, "TorchCyanBoost", torchCyanBoost);
            setUniform(effect, "DebugColorShiftMode", debugColorShiftMode);
            setUniform(effect, "DebugColorShiftBoost", debugColorShiftBoost);
            setUniform(effect, "BreathStrength", breathStrength);
            setUniform(effect, "BreathAmplitude", breathAmplitude);
            setUniform(effect, "WitchTime", witchTimeSec);
            setUniform(effect, "GeometryBreak", geometryBreak);
            setUniform(effect, "MonoNoise", monoNoise);
            setUniform(effect, "SnowNoiseStrength", snowNoise);
            setUniform(effect, "MonoClear", monoClear);
            setUniform(effect, "WitchSeed", witchSeed);
            setUniform(effect, "FocusedParams",
                    focusedParams[0],
                    focusedParams[1],
                    focusedParams[2],
                    focusedParams[3]);
        }
        logColorChainDebug(
                nowMs,
                breathStrength,
                breathAmplitude,
                witchTimeSec,
                colorStrength,
                dangerStrength,
                debugColorShiftMode,
                debugColorShiftBoost,
                focusedParams,
                passes);
    }

    public static void render(
            GuiGraphics gg,
            Minecraft mc,
            WitchFactorStageProfile profile,
            int score,
            int seed,
            long nowMs,
            long gameTick) {
        if (profile.stage() <= 0) {
            return;
        }
        float stage2Scale = stageScale(2);
        float stage4Scale = stageScale(4);
        boolean stage5Mode = profile.stage() >= 5;
        int w = gg.guiWidth();
        int h = gg.guiHeight();
        float intensity = Mth.clamp(profile.visualWeight(), 0.0f, 1.45f);

        if (profile.stage() >= 1 && profile.stage() < 5) {
            renderDormantFlash(gg, w, h);
        }
        if (stage5Mode) {
            return;
        }
        if (stage2Scale > 0.0f) {
            renderBreathDebugOverlay(gg, mc);
        }
        if (stage4Scale > 0.0f && Config.WITCH_CLIENT.stage4VisualEnabled.get()) {
            renderFractureBands(gg, w, h, nowMs, intensity);
        }
    }

    private static void renderDormantFlash(GuiGraphics gg, int w, int h) {
        if (flashOverlayAlpha <= 0.005f) {
            return;
        }

        RenderSystem.disableDepthTest();
        RenderSystem.depthMask(false);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.setShader(GameRenderer::getPositionTexShader);
        RenderSystem.setShaderTexture(0, VIGNETTE_LOCATION);
        RenderSystem.setShaderColor(0.8F, 0.0F, 1.0F, flashOverlayAlpha);
        gg.blit(VIGNETTE_LOCATION, 0, 0, -90, 0.0F, 0.0F, w, h, w, h);
        RenderSystem.setShaderColor(1.0F, 1.0F, 1.0F, 1.0F);
        RenderSystem.depthMask(true);
        RenderSystem.enableDepthTest();
    }

    private static void tickFlashOverlay(Minecraft mc) {
        if (mc.player == null || mc.level == null) {
            flashOverlayAlpha = Mth.lerp(0.20f, flashOverlayAlpha, 0.0f);
            return;
        }
        if (!WitchEffectTuning.isStageEnabled(1)) {
            flashOverlayAlpha = Mth.lerp(0.20f, flashOverlayAlpha, 0.0f);
            return;
        }
        long nowMs = System.currentTimeMillis();
        float flashScale = WitchEffectTuning.stageProgress(1);
        boolean activeFlash = nowMs < stage1FlashEndMs;

        if (!activeFlash) {
            if (Config.WITCH_CLIENT.stage1FlashAlways.get()) {
                if (nowMs >= stage1NextFlashRollMs) {
                    startStage1Flash(mc, nowMs, flashScale);
                    int holdMs = Math.max(0, Config.WITCH_CLIENT.stage1FlashHoldMs.get());
                    int fadeMs = Math.max(50, Config.WITCH_CLIENT.stage1FlashFadeMs.get());
                    int alwaysGap = Math.max(700, holdMs + fadeMs + 260);
                    stage1NextFlashRollMs = nowMs + alwaysGap;
                }
            } else if (nowMs >= stage1NextFlashRollMs) {
                long interval = Math.max(250L, Config.WITCH_CLIENT.stage1FlashIntervalMs.get());
                stage1NextFlashRollMs = nowMs + interval;
                double chance = (Config.WITCH_CLIENT.stage1BaseChancePermille.get() / 1000.0D) * flashScale;
                if (mc.level.isDay() && mc.player.getXRot() < -45.0f) {
                    chance = (Config.WITCH_CLIENT.stage1SkyChancePermille.get() / 1000.0D) * flashScale;
                }
                if (mc.player.getRandom().nextDouble() < chance) {
                    startStage1Flash(mc, nowMs, flashScale);
                }
            }
        }

        if (nowMs < stage1FlashEndMs && flashOverlayPeakAlpha > 0.0f) {
            float elapsed = Math.max(0.0f, nowMs - stage1FlashStartMs);
            int holdMs = Math.max(0, Math.round(Config.WITCH_CLIENT.stage1FlashHoldMs.get() * Math.max(0.2f, flashScale)));
            int fadeMs = Math.max(50, Math.round(Config.WITCH_CLIENT.stage1FlashFadeMs.get() * Math.max(0.2f, flashScale)));
            int attackMs = Math.max(60, Math.min(220, Math.max(1, holdMs / 2)));
            float minVisibleAlpha = Config.WITCH_CLIENT.stage1FlashMinVisibleAlpha.get().floatValue() * flashScale;
            float targetAlpha;
            if (elapsed < attackMs) {
                float t = Mth.clamp(elapsed / Math.max(1.0f, attackMs), 0.0f, 1.0f);
                float smooth = t * t * (3.0f - 2.0f * t);
                targetAlpha = flashOverlayPeakAlpha * smooth;
            } else if (elapsed < attackMs + holdMs) {
                targetAlpha = flashOverlayPeakAlpha;
            } else {
                float t = Mth.clamp((elapsed - attackMs - holdMs) / Math.max(1.0f, fadeMs), 0.0f, 1.0f);
                float out = 1.0f - t;
                targetAlpha = flashOverlayPeakAlpha * out * out;
            }
            if (targetAlpha > 0.0f) {
                targetAlpha = Math.max(targetAlpha, minVisibleAlpha);
            }
            flashOverlayAlpha = Mth.lerp(0.35f, flashOverlayAlpha, targetAlpha);
        } else {
            flashOverlayAlpha = Mth.lerp(0.20f, flashOverlayAlpha, 0.0f);
            if (flashOverlayAlpha < 0.005f) {
                flashOverlayAlpha = 0.0f;
            }
        }
    }

    private static void startStage1Flash(Minecraft mc, long nowMs, float flashScale) {
        float stageScale = Mth.clamp(flashScale, 0.0f, 1.0f);
        float minVisible = Config.WITCH_CLIENT.stage1FlashMinVisibleAlpha.get().floatValue() * stageScale;
        // Peak alpha reaches stage-end value linearly as progress increases.
        flashOverlayPeakAlpha = Mth.clamp(minVisible + (0.18f * stageScale), 0.0f, 1.0f);
        int holdMs = Math.max(0, Math.round(Config.WITCH_CLIENT.stage1FlashHoldMs.get() * Math.max(0.2f, stageScale)));
        int fadeMs = Math.max(50, Math.round(Config.WITCH_CLIENT.stage1FlashFadeMs.get() * Math.max(0.2f, stageScale)));
        int attackMs = Math.max(60, Math.min(220, Math.max(1, holdMs / 2)));
        int duration = attackMs + holdMs + fadeMs;
        stage1FlashStartMs = nowMs;
        stage1FlashEndMs = nowMs + duration;
    }

    private static FocusTracking updateFocusedBlockFocus(RenderLevelStageEvent event, Minecraft mc, long nowMs) {
        if (mc.level == null || mc.player == null) {
            clearFocusState();
            return FocusTracking.miss();
        }

        Vec3 eye = event.getCamera().getPosition();
        Vec3 look = mc.player.getLookAngle();
        if (look.lengthSqr() <= 1.0E-6D) {
            clearFocusState();
            return FocusTracking.miss();
        }
        double reach = Math.max(1.0D, mc.player.blockInteractionRange());
        Vec3 end = eye.add(look.normalize().scale(reach));
        HitResult hit = mc.level.clip(new ClipContext(
                eye,
                end,
                ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE,
                mc.player));
        if (!(hit instanceof BlockHitResult blockHit) || hit.getType() != HitResult.Type.BLOCK) {
            if (focusedHitPoint != null
                    && focusedSinceMs > 0L
                    && nowMs - focusedLastSeenMs <= FOCUS_LOST_GRACE_MS) {
                return new FocusTracking(focusedHitPoint, nowMs - focusedSinceMs);
            }
            clearFocusState();
            return FocusTracking.miss();
        }

        BlockPos blockPos = blockHit.getBlockPos();
        Direction hitFace = blockHit.getDirection();
        Vec3 hitPoint = blockHit.getLocation();
        boolean sameBlockFace = focusedBlockPos != null
                && focusedFace != null
                && focusedBlockPos.equals(blockPos)
                && focusedFace == hitFace;
        boolean sameHitArea = focusedHitPoint != null
                && focusedHitPoint.distanceToSqr(hitPoint) <= FOCUS_TOLERANCE_SQR;
        if (!sameBlockFace && !sameHitArea) {
            focusedSinceMs = nowMs;
        } else if (focusedSinceMs <= 0L) {
            focusedSinceMs = nowMs;
        }
        focusedBlockPos = blockPos.immutable();
        focusedFace = hitFace;
        focusedHitPoint = hitPoint;
        focusedLastSeenMs = nowMs;
        float stareMs = focusedSinceMs > 0L ? (nowMs - focusedSinceMs) : 0.0f;
        return new FocusTracking(hitPoint, stareMs);
    }

    private static void disableColorPostShader(Minecraft mc) {
        if (ownsColorPostEffect) {
            mc.gameRenderer.shutdownEffect();
        }
        ownsColorPostEffect = false;
        colorPostLoadFailed = false;
        clearFocusState();
        clearDebugState();
        clearNoiseState();
        clearMonoState();
    }

    private static void setUniform(EffectInstance effect, String name, float value) {
        AbstractUniform uniform = effect.safeGetUniform(name);
        if (uniform != null) {
            uniform.set(value);
        }
    }

    private static void setUniform(EffectInstance effect, String name, float x, float y, float z, float w) {
        AbstractUniform uniform = effect.safeGetUniform(name);
        if (uniform != null) {
            uniform.set(x, y, z, w);
        }
    }

    private static boolean hasUniform(EffectInstance effect, String name) {
        return effect != null && effect.safeGetUniform(name) != null;
    }

    private static float[] projectFocusedPoint(RenderLevelStageEvent event, Vec3 worldPos) {
        if (worldPos == null) {
            return new float[] { 0.0f, 0.0f, 1.0f, 0.0f };
        }

        Vec3 cameraPos = event.getCamera().getPosition();
        Matrix4f modelView = new Matrix4f(RenderSystem.getModelViewMatrix());
        Matrix4f projection = new Matrix4f(RenderSystem.getProjectionMatrix());
        Vector4f view = new Vector4f(
                (float) (worldPos.x - cameraPos.x),
                (float) (worldPos.y - cameraPos.y),
                (float) (worldPos.z - cameraPos.z),
                1.0f);
        modelView.transform(view);
        Vector4f clip = new Vector4f(view);
        projection.transform(clip);

        if (Math.abs(clip.w) <= 1.0E-5f) {
            return new float[] { 0.0f, 0.0f, 1.0f, 0.0f };
        }
        float invW = 1.0f / clip.w;
        float ndcX = clip.x * invW;
        float ndcY = clip.y * invW;
        float ndcZ = clip.z * invW;
        if (ndcX < -1.0f || ndcX > 1.0f || ndcY < -1.0f || ndcY > 1.0f) {
            return new float[] { 0.0f, 0.0f, 1.0f, 0.0f };
        }

        float u = ndcX * 0.5f + 0.5f;
        float v = ndcY * 0.5f + 0.5f;
        float depthLike = Mth.clamp(ndcZ * 0.5f + 0.5f, 0.0f, 1.0f);
        return new float[] { u, v, depthLike, 1.0f };
    }

    private static void renderBreathDebugOverlay(GuiGraphics gg, Minecraft mc) {
        if (!Config.WITCH_CLIENT.stage2DebugBreathOverlay.get()) {
            return;
        }

        String hitText = "hit: " + (debugFocusHit ? "yes" : "no");
        String projectedText = "projected: " + (debugFocusProjected ? "yes" : "no");
        String stareText = "stareMs: " + debugFocusedMs;
        String breathText = String.format(Locale.ROOT, "breath: %.3f", debugBreathFactor);
        String uvText = debugFocusProjected
                ? String.format(Locale.ROOT, "focusUv: %.3f, %.3f", debugFocusU, debugFocusV)
                : "focusUv: -, -";

        int x = 8;
        int y = 8;
        int lineHeight = 10;
        int textColor = 0xFFE9E9E9;
        int statusColor = debugFocusHit ? 0xFF9CFF9C : 0xFFFFA3A3;
        int width = 0;
        width = Math.max(width, mc.font.width(hitText));
        width = Math.max(width, mc.font.width(projectedText));
        width = Math.max(width, mc.font.width(stareText));
        width = Math.max(width, mc.font.width(breathText));
        width = Math.max(width, mc.font.width(uvText));

        gg.fill(x - 4, y - 4, x + width + 6, y + lineHeight * 5 + 2, 0xA0000000);
        gg.drawString(mc.font, hitText, x, y, statusColor, false);
        gg.drawString(mc.font, projectedText, x, y + lineHeight, textColor, false);
        gg.drawString(mc.font, stareText, x, y + lineHeight * 2, textColor, false);
        gg.drawString(mc.font, breathText, x, y + lineHeight * 3, textColor, false);
        gg.drawString(mc.font, uvText, x, y + lineHeight * 4, textColor, false);
    }

    private static void clearFocusState() {
        focusedBlockPos = null;
        focusedFace = null;
        focusedHitPoint = null;
        focusedSinceMs = 0L;
        focusedLastSeenMs = 0L;
    }

    private static void clearDebugState() {
        debugFocusHit = false;
        debugFocusProjected = false;
        debugFocusU = 0.0f;
        debugFocusV = 0.0f;
        debugBreathFactor = 0.0f;
        debugFocusedMs = 0L;
        debugLastChainLogMs = 0L;
    }

    private static void tickNoiseState(Minecraft mc, long nowMs, float stage4Scale) {
        if (stage4Scale <= 0.0f
                || !Config.WITCH_CLIENT.stage4VisualEnabled.get()
                || mc.level == null
                || mc.player == null) {
            clearNoiseState();
            return;
        }
        if (nowMs >= nextNoiseMonoRollMs) {
            int minInterval = Math.max(100, Config.WITCH_CLIENT.stage4MonoMinIntervalMs.get());
            int maxInterval = Math.max(minInterval, Config.WITCH_CLIENT.stage4MonoMaxIntervalMs.get());
            minInterval = scaleIntervalInverseSeverity(minInterval, stage4Scale, 100);
            maxInterval = Math.max(minInterval, scaleIntervalInverseSeverity(maxInterval, stage4Scale, 100));
            int intervalDelta = maxInterval - minInterval + 1;
            nextNoiseMonoRollMs = nowMs + minInterval + (intervalDelta > 1 ? mc.level.random.nextInt(intervalDelta) : 0);
            float chance = (Mth.clamp(Config.WITCH_CLIENT.stage4MonoChancePermille.get(), 0, 1000) / 1000.0f) * stage4Scale;
            if (mc.level.random.nextFloat() < chance) {
                int minDuration = Math.max(50, Config.WITCH_CLIENT.stage4MonoMinDurationMs.get());
                int maxDuration = Math.max(minDuration, Config.WITCH_CLIENT.stage4MonoMaxDurationMs.get());
                minDuration = scaleValueBySeverity(minDuration, stage4Scale, 50);
                maxDuration = Math.max(minDuration, scaleValueBySeverity(maxDuration, stage4Scale, 50));
                int durationDelta = maxDuration - minDuration + 1;
                noiseMonoUntilMs = nowMs + minDuration + (durationDelta > 1 ? mc.level.random.nextInt(durationDelta) : 0);
                float minSnow = Mth.clamp(Config.WITCH_CLIENT.stage4SnowStrengthMin.get().floatValue(), 0.0f, 2.0f);
                float maxSnow = Mth.clamp(Config.WITCH_CLIENT.stage4SnowStrengthMax.get().floatValue(), 0.0f, 2.0f);
                if (maxSnow < minSnow) {
                    float tmp = minSnow;
                    minSnow = maxSnow;
                    maxSnow = tmp;
                }
                noiseSnowStrength = (minSnow + mc.level.random.nextFloat() * (maxSnow - minSnow)) * stage4Scale;
            }
        }

        if (nowMs < noiseMonoUntilMs) {
            float life = Mth.clamp((noiseMonoUntilMs - nowMs) / 240.0f, 0.0f, 1.0f);
            noiseMonoBlend = Mth.clamp(0.70f + life * 0.25f, 0.0f, 1.0f);
        } else {
            noiseMonoBlend = Mth.lerp(0.35f, noiseMonoBlend, 0.0f);
            noiseSnowStrength = Mth.lerp(0.35f, noiseSnowStrength, 0.0f);
            if (noiseMonoBlend < 0.02f) {
                noiseMonoBlend = 0.0f;
            }
            if (noiseSnowStrength < 0.02f) {
                noiseSnowStrength = 0.0f;
            }
        }
    }

    private static void clearNoiseState() {
        noiseMonoUntilMs = 0L;
        nextNoiseMonoRollMs = 0L;
        noiseMonoBlend = 0.0f;
        noiseSnowStrength = 0.0f;
    }

    private static void tickClearMonoState(Minecraft mc, long nowMs, boolean monoClearMode) {
        if (!monoClearMode || mc.level == null || mc.player == null) {
            clearMonoState();
            return;
        }
        if (nowMs >= nextClearMonoRollMs) {
            int minInterval = Math.max(100, Config.WITCH_CLIENT.stage5MonoMinIntervalMs.get());
            int maxInterval = Math.max(minInterval, Config.WITCH_CLIENT.stage5MonoMaxIntervalMs.get());
            int intervalDelta = maxInterval - minInterval + 1;
            nextClearMonoRollMs = nowMs + minInterval + (intervalDelta > 1 ? mc.level.random.nextInt(intervalDelta) : 0);
            int minDuration = Math.max(50, Config.WITCH_CLIENT.stage5MonoMinDurationMs.get());
            int maxDuration = Math.max(minDuration, Config.WITCH_CLIENT.stage5MonoMaxDurationMs.get());
            int durationDelta = maxDuration - minDuration + 1;
            clearMonoDurationMs = minDuration + (durationDelta > 1 ? mc.level.random.nextInt(durationDelta) : 0);
            clearMonoStartMs = nowMs;
            clearMonoUntilMs = nowMs + clearMonoDurationMs;
        }

        if (nowMs < clearMonoUntilMs) {
            int duration = Math.max(1, clearMonoDurationMs);
            float t = Mth.clamp((nowMs - clearMonoStartMs) / (float) duration, 0.0f, 1.0f);
            float rampIn = Mth.clamp(duration * 0.28f, 90.0f, 420.0f);
            float rampOut = Mth.clamp(duration * 0.22f, 80.0f, 360.0f);
            float inFactor = Mth.clamp((nowMs - clearMonoStartMs) / rampIn, 0.0f, 1.0f);
            float outFactor = Mth.clamp((clearMonoUntilMs - nowMs) / rampOut, 0.0f, 1.0f);
            inFactor = inFactor * inFactor * (3.0f - 2.0f * inFactor);
            outFactor = outFactor * outFactor * (3.0f - 2.0f * outFactor);
            float life = Mth.clamp(Math.min(inFactor, outFactor), 0.0f, 1.0f);
            float base = Mth.clamp(Config.WITCH_CLIENT.stage5MonoBaseBlend.get().floatValue(), 0.0f, 1.0f);
            float pulse = Mth.clamp(Config.WITCH_CLIENT.stage5MonoPulseBlend.get().floatValue(), 0.0f, 1.0f);
            float envelope = 0.92f + 0.08f * (float) Math.sin((0.5f + t * 2.8f) * Math.PI);
            clearMonoBlend = Mth.clamp((base + life * pulse) * life * envelope, 0.0f, 1.0f);
        } else {
            clearMonoBlend = Mth.lerp(0.25f, clearMonoBlend, 0.0f);
            if (clearMonoBlend < 0.02f) {
                clearMonoBlend = 0.0f;
            }
        }
    }

    private static void clearMonoState() {
        clearMonoUntilMs = 0L;
        clearMonoStartMs = 0L;
        clearMonoDurationMs = 0;
        nextClearMonoRollMs = 0L;
        clearMonoBlend = 0.0f;
    }

    private static void logColorChainDebug(
            long nowMs,
            float breathStrength,
            float breathAmplitude,
            float witchTimeSec,
            float colorStrength,
            float dangerStrength,
            float debugColorShiftMode,
            float debugColorShiftBoost,
            float[] focusedParams,
            List<PostPass> passes) {
        boolean debugBreath = Config.WITCH_CLIENT.stage2DebugBreathOverlay.get();
        boolean debugColorShift = Config.WITCH_CLIENT.stage2DebugColorShiftMode.get() > 0;
        if (!debugBreath && !debugColorShift) {
            return;
        }
        if (nowMs - debugLastChainLogMs < 1000L) {
            return;
        }
        debugLastChainLogMs = nowMs;

        EffectInstance effect = passes.isEmpty() ? null : passes.get(0).getEffect();
        boolean hasColorShiftStrength = hasUniform(effect, "ColorShiftStrength");
        boolean hasDangerRedStrength = hasUniform(effect, "DangerRedStrength");
        boolean hasDebugColorShiftMode = hasUniform(effect, "DebugColorShiftMode");
        boolean hasDebugColorShiftBoost = hasUniform(effect, "DebugColorShiftBoost");
        boolean hasFocused = hasUniform(effect, "FocusedParams");
        boolean hasBreathStrength = hasUniform(effect, "BreathStrength");
        boolean hasBreathAmplitude = hasUniform(effect, "BreathAmplitude");

        ManosabaMagic.LOGGER.info(
                "[WITCH_COLOR_CHAIN] hit={} projected={} stareMs={} breathFactor={} color={} danger={} debugMode={} debugBoost={} breathStrength={} breathAmplitude={} witchTimeSec={} focusUv=({}, {}) uniforms=color:{}/danger:{}/debugMode:{}/debugBoost:{}/focus:{}/breath:{}/breathAmp:{}",
                debugFocusHit,
                debugFocusProjected,
                debugFocusedMs,
                debugBreathFactor,
                colorStrength,
                dangerStrength,
                debugColorShiftMode,
                debugColorShiftBoost,
                breathStrength,
                breathAmplitude,
                witchTimeSec,
                focusedParams[0],
                focusedParams[1],
                hasColorShiftStrength,
                hasDangerRedStrength,
                hasDebugColorShiftMode,
                hasDebugColorShiftBoost,
                hasFocused,
                hasBreathStrength,
                hasBreathAmplitude);
    }

    private static final class FocusTracking {
        private static final FocusTracking MISS = new FocusTracking(null, 0.0f);
        private final Vec3 hitPoint;
        private final float stareMs;

        private FocusTracking(Vec3 hitPoint, float stareMs) {
            this.hitPoint = hitPoint;
            this.stareMs = stareMs;
        }

        private static FocusTracking miss() {
            return MISS;
        }

        private boolean hasHit() {
            return this.hitPoint != null;
        }

        private Vec3 hitPoint() {
            return this.hitPoint;
        }

        private float stareMs() {
            return this.stareMs;
        }
    }

    private static void renderFractureBands(GuiGraphics gg, int w, int h, long nowMs, float intensity) {
        int bandCount = 3 + (int) (intensity * 4.0f);
        for (int i = 0; i < bandCount; i++) {
            int y = (int) (((nowMs / 8L) + i * 71L) % h);
            int alpha = 20 + i * 4;
            gg.fill(0, y, w, Math.min(h, y + 2), (alpha << 24) | 0x280808);
        }
    }

    private static float stageScale(int stage) {
        if (!WitchEffectTuning.isStageEnabled(stage)) {
            return 0.0f;
        }
        return Mth.clamp(WitchEffectTuning.stageProgress(stage), 0.0f, 1.0f);
    }

    private static boolean isMonoClearMode(WitchFactorStageProfile profile) {
        return profile.stage() >= 5 && Config.WITCH_CLIENT.stage5ClearMonoEnabled.get();
    }

    public static boolean isStage5MonoPulseActive() {
        return clearMonoBlend > 0.0f;
    }

    private static int scaleIntervalInverseSeverity(int value, float severity, int minValue) {
        int base = Math.max(minValue, value);
        float inv = 1.0f / Mth.clamp(severity, 0.10f, 1.0f);
        return Math.max(minValue, Math.round(base * inv));
    }

    private static int scaleValueBySeverity(int value, float severity, int minValue) {
        int base = Math.max(minValue, value);
        return Math.max(minValue, Math.round(base * Mth.clamp(severity, 0.0f, 1.0f)));
    }

    private static Vec3 findShadowSpawnPos(Minecraft mc, int seed) {
        double sideSign = ((mc.player.getRandom().nextInt() + seed) & 1) == 0 ? -1.0 : 1.0;
        double angleDeg = 70.0 + mc.player.getRandom().nextDouble() * 30.0;
        double yaw = Math.toRadians(mc.player.getYRot() + (float) (sideSign * angleDeg));
        double dist = 6.0 + mc.player.getRandom().nextDouble() * 5.0;
        double x = mc.player.getX() - Math.sin(yaw) * dist;
        double z = mc.player.getZ() + Math.cos(yaw) * dist;
        return validateShadowSpawn(mc, x, z);
    }

    private static Vec3 validateShadowSpawn(Minecraft mc, double x, double z) {
        int bx = Mth.floor(x);
        int bz = Mth.floor(z);
        int centerY = Mth.floor(mc.player.getY());
        for (int dy = 2; dy >= -6; dy--) {
            BlockPos ground = new BlockPos(bx, centerY + dy, bz);
            BlockPos feet = ground.above();
            if (!mc.level.getBlockState(ground).isFaceSturdy(mc.level, ground, Direction.UP)) {
                continue;
            }
            if (!mc.level.getBlockState(feet).isAir()) {
                continue;
            }
            Vec3 shadow = new Vec3(bx + 0.5, feet.getY(), bz + 0.5);
            Vec3 eye = mc.player.getEyePosition();
            HitResult hit = mc.level.clip(new ClipContext(eye, shadow.add(0.0, 0.9, 0.0), ClipContext.Block.COLLIDER,
                    ClipContext.Fluid.NONE, mc.player));
            if (hit.getType() == HitResult.Type.MISS) {
                return shadow;
            }
        }
        return null;
    }

    private static void renderShadowSticker(RenderLevelStageEvent event, float stage2Scale) {
        PoseStack pose = event.getPoseStack();
        Vec3 cam = event.getCamera().getPosition();
        float width = Mth.clamp(Config.WITCH_CLIENT.stage2ShadowWidth.get().floatValue() * stage2Scale * 0.45f, 0.08f, 0.42f);
        float height = Mth.clamp(Config.WITCH_CLIENT.stage2ShadowHeight.get().floatValue() * stage2Scale * 0.50f, 0.22f, 1.05f);
        float alpha = Mth.clamp(Config.WITCH_CLIENT.stage2ShadowAlpha.get().floatValue() * stage2Scale * 0.85f, 0.0f, 1.0f);
        Vec3 pos = peripheralShadowPos;
        double dx = cam.x - pos.x;
        double dz = cam.z - pos.z;
        double len = Math.max(0.001, Math.sqrt(dx * dx + dz * dz));
        float rx = (float) (-dz / len * (width * 0.5f));
        float rz = (float) (dx / len * (width * 0.5f));
        float y0 = (float) pos.y;
        float y1 = y0 + height;
        float cx = (float) pos.x;
        float cz = (float) pos.z;

        pose.pushPose();
        pose.translate(-cam.x, -cam.y, -cam.z);
        RenderSystem.enableBlend();
        RenderSystem.defaultBlendFunc();
        RenderSystem.disableCull();
        RenderSystem.disableDepthTest();
        RenderSystem.setShader(GameRenderer::getPositionColorShader);
        Tesselator t = Tesselator.getInstance();
        BufferBuilder b = t.begin(VertexFormat.Mode.QUADS, DefaultVertexFormat.POSITION_COLOR);
        b.addVertex(pose.last(), cx - rx, y0, cz - rz).setColor(0.0f, 0.0f, 0.0f, alpha);
        b.addVertex(pose.last(), cx + rx, y0, cz + rz).setColor(0.0f, 0.0f, 0.0f, alpha);
        b.addVertex(pose.last(), cx + rx, y1, cz + rz).setColor(0.0f, 0.0f, 0.0f, alpha);
        b.addVertex(pose.last(), cx - rx, y1, cz - rz).setColor(0.0f, 0.0f, 0.0f, alpha);
        BufferUploader.drawWithShader(b.buildOrThrow());
        RenderSystem.enableDepthTest();
        RenderSystem.enableCull();
        RenderSystem.disableBlend();
        pose.popPose();
    }
}
