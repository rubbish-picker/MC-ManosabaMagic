package com.rubbishpicker.manosabamagic.common.witchfactor.client.tools;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchEffectTuning;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.util.Mth;

public final class WitchVisualAberrationTools {
    private static float smoothedTurnDelta = 0.0f;
    private static float smoothedTurnSigned = 0.0f;
    private static float damageKick = 0.0f;
    private static float lastYaw = 0.0f;
    private static float lastPitch = 0.0f;
    private static int lastHurtTime = 0;
    private static boolean hasLastAngles = false;

    private WitchVisualAberrationTools() {
    }

    public static void reset() {
        smoothedTurnDelta = 0.0f;
        smoothedTurnSigned = 0.0f;
        damageKick = 0.0f;
        lastYaw = 0.0f;
        lastPitch = 0.0f;
        lastHurtTime = 0;
        hasLastAngles = false;
    }

    public static void tick(LocalPlayer player) {
        float yaw = player.getYRot();
        float pitch = player.getXRot();
        if (!hasLastAngles) {
            lastYaw = yaw;
            lastPitch = pitch;
            hasLastAngles = true;
        }
        float deltaYaw = Math.abs(Mth.wrapDegrees(yaw - lastYaw));
        float signedYaw = Mth.wrapDegrees(yaw - lastYaw);
        float deltaPitch = Math.abs(Mth.wrapDegrees(pitch - lastPitch));
        float turnDelta = deltaYaw + deltaPitch * 0.8f;
        smoothedTurnDelta = Mth.lerp(0.28f, smoothedTurnDelta, turnDelta);
        smoothedTurnSigned = Mth.lerp(0.25f, smoothedTurnSigned, signedYaw);
        lastYaw = yaw;
        lastPitch = pitch;

        if (player.hurtTime > lastHurtTime) {
            damageKick = Math.min(1.0f, damageKick + 0.9f);
        }
        lastHurtTime = player.hurtTime;
        float decay = Mth.clamp(Config.WITCH_CLIENT.stage3AberrationKickDecayPerTick.get().floatValue(), 0.50f, 0.999f);
        damageKick *= decay;
        if (damageKick < 0.001f) {
            damageKick = 0.0f;
        }
    }

    public static void renderGui(GuiGraphics gg, Minecraft mc, long nowMs) {
        int w = gg.guiWidth();
        int h = gg.guiHeight();
        float aberrationPx = computeAberrationPx();
        renderDynamicChromaticAberration(gg, w, h, nowMs, aberrationPx);
        renderBlackTide(gg, mc, w, h, nowMs);
    }

    private static float computeAberrationPx() {
        float severity = WitchEffectTuning.stageProgress(3);
        float base = Config.WITCH_CLIENT.stage3AberrationBasePx.get().floatValue();
        float turnScale = Config.WITCH_CLIENT.stage3AberrationTurnScale.get().floatValue();
        float kickPx = Config.WITCH_CLIENT.stage3AberrationDamageKickPx.get().floatValue();
        float turnNorm = Mth.clamp(smoothedTurnDelta / 110.0f, 0.0f, 1.0f);
        float turnPart = turnNorm * turnScale;
        float surgePart = turnNorm * turnNorm * 7.0f;
        float kickPart = (float) Math.pow(Mth.clamp(damageKick, 0.0f, 1.0f), 0.72f) * kickPx * 1.35f;
        return Mth.clamp((base + turnPart + surgePart + kickPart) * severity, 0.0f, 30.0f);
    }

    private static void renderDynamicChromaticAberration(GuiGraphics gg, int w, int h, long nowMs, float aberrationPx) {
        if (aberrationPx <= 0.05f) {
            return;
        }
        int offset = Mth.clamp((int) Math.ceil(aberrationPx), 1, 16);
        int edgeWidth = Mth.clamp(2 + offset * 2, 2, Math.max(2, w / 6));
        int alpha = Mth.clamp((int) (14 + aberrationPx * 8.0f), 6, 72);
        for (int i = 0; i < edgeWidth; i++) {
            float t = 1.0f - (i / (float) edgeWidth);
            int a = Mth.clamp((int) (alpha * t * t), 0, 255);
            if (a <= 0) {
                continue;
            }
            int leftColor = (a << 24) | 0xB00000;
            int rightColor = (a << 24) | 0x00A8B8;
            gg.fill(i, 0, i + 1, h, leftColor);
            gg.fill(w - i - 1, 0, w - i, h, rightColor);
        }

        int lineStep = Mth.clamp(5 - (offset / 4), 2, 5);
        int lineAlpha = Mth.clamp((int) (alpha * 0.42f), 2, 36);
        int lineThickness = offset >= 6 ? 2 : 1;
        for (int y = (int) (nowMs % lineStep); y < h; y += lineStep) {
            int lineY2 = Math.min(h, y + lineThickness);
            gg.fill(0, y, offset, lineY2, (lineAlpha << 24) | 0xA80000);
            gg.fill(w - offset, y, w, lineY2, (lineAlpha << 24) | 0x00A8A8);
        }

        float surge = Mth.clamp(Math.abs(smoothedTurnSigned) / 55.0f + damageKick * 0.9f, 0.0f, 1.0f);
        if (surge > 0.08f) {
            int tearCount = Mth.clamp(1 + (int) (surge * 7.0f), 1, 8);
            int dir = smoothedTurnSigned >= 0.0f ? 1 : -1;
            int maxShift = Mth.clamp((int) (2 + aberrationPx * 0.9f), 2, 16);
            int tearAlpha = Mth.clamp((int) (24 + surge * 90.0f), 14, 128);
            for (int i = 0; i < tearCount; i++) {
                int y = (int) ((nowMs / (6L + i)) + i * 41L) % h;
                int thickness = 1 + ((i & 1) == 0 && surge > 0.35f ? 1 : 0);
                int shift = Mth.clamp((int) (maxShift * (0.55f + 0.45f * ((i + 1) / (float) tearCount))), 1, maxShift);
                int y2 = Math.min(h, y + thickness);
                gg.fill(Math.max(0, shift * dir), y, Math.min(w, w + shift * dir), y2, (tearAlpha << 24) | 0xA80000);
                gg.fill(Math.max(0, -shift * dir), y, Math.min(w, w - shift * dir), y2, (tearAlpha << 24) | 0x00A8A8);
            }
        }

        if (damageKick > 0.06f) {
            int bars = 2 + (int) (damageKick * 5.0f);
            for (int i = 0; i < bars; i++) {
                int y = (int) ((nowMs / 7L + i * 37L) % h);
                int a = Mth.clamp((int) (80 * damageKick), 16, 100);
                gg.fill(0, y, w, Math.min(h, y + 2), (a << 24) | 0xFF1A1A);
            }
        }
    }

    private static void renderBlackTide(GuiGraphics gg, Minecraft mc, int w, int h, long nowMs) {
        float severity = WitchEffectTuning.stageProgress(3);
        int light = mc.level.getMaxLocalRawBrightness(mc.player.blockPosition());
        int threshold = Math.max(1, Config.WITCH_CLIENT.stage3BlackTideDarkLightThreshold.get());
        float darkFactor = light <= threshold ? 1.0f - (light / (float) threshold) : 0.0f;
        float baseAlpha = Config.WITCH_CLIENT.stage3BlackTideBaseAlpha.get().floatValue() * severity;
        float darkBoost = Config.WITCH_CLIENT.stage3BlackTideDarkBoostAlpha.get().floatValue() * severity;
        float breathSpeed = Config.WITCH_CLIENT.stage3BlackTideBreathSpeed.get().floatValue();
        float breath = 0.82f + 0.18f * (float) Math.sin(nowMs / 380.0 * breathSpeed);
        float alphaFactor = Mth.clamp((baseAlpha + darkBoost * darkFactor) * breath, 0.0f, 1.0f);
        if (alphaFactor <= 0.001f) {
            return;
        }

        int edge = (int) (12 + h * (0.08f + darkFactor * 0.22f));
        int layers = Math.max(8, edge);
        for (int i = 0; i < layers; i++) {
            float t = 1.0f - (i / (float) layers);
            float wave = 0.78f + 0.22f * (float) Math.sin(nowMs / 230.0 + i * 0.35);
            int a = Mth.clamp((int) (255.0f * alphaFactor * t * wave), 0, 255);
            int color = (a << 24);
            gg.fill(i, i, w - i, i + 1, color);
            gg.fill(i, h - i - 1, w - i, h - i, color);
            gg.fill(i, i, i + 1, h - i, color);
            gg.fill(w - i - 1, i, w - i, h - i, color);
        }
    }
}

