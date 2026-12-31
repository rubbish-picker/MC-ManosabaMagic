package com.rubbishpicker.manosabamagic.common.witchfactor.client.tools;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorStageProfile;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchEffectTuning;

import net.minecraft.client.Minecraft;
import net.minecraft.client.multiplayer.ClientLevel;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.neoforged.neoforge.client.event.InputEvent;

public final class WitchInputDistortionTools {
    private static long restoreSlotAtTick = -1L;
    private static int restoreSlot = -1;
    private static long restoreAimAtTick = -1L;
    private static float restoreYaw = 0.0f;
    private static float restorePitch = 0.0f;
    private static long nextIntentDriftAllowedTick = 0L;
    private static long nextAttackJamAllowedTick = 0L;

    private WitchInputDistortionTools() {
    }

    public static void resetDisruptionState() {
        restoreSlotAtTick = -1L;
        restoreSlot = -1;
        restoreAimAtTick = -1L;
        restoreYaw = 0.0f;
        restorePitch = 0.0f;
        nextIntentDriftAllowedTick = 0L;
        nextAttackJamAllowedTick = 0L;
    }

    public static void applyMildAimDrift(
            ClientLevel level,
            LocalPlayer player,
            WitchFactorStageProfile profile) {
        if (level == null || player == null || !WitchEffectTuning.isMasterEnabled() || !WitchEffectTuning.isStageEnabled(3)) {
            return;
        }
        float severity = WitchEffectTuning.stageProgress(3);
        int interval = Math.max(1, Config.WITCH_CLIENT.stage3AimDriftIntervalTicks.get());
        if (player.tickCount % interval == 0) {
            float yawStrength = Mth.clamp(
                    Config.WITCH_CLIENT.stage3AimDriftYawStrength.get().floatValue(),
                    0.0f,
                    8.0f) * severity;
            float pitchStrength = Mth.clamp(
                    Config.WITCH_CLIENT.stage3AimDriftPitchStrength.get().floatValue(),
                    0.0f,
                    8.0f) * severity;
            float yawNudge = (player.getRandom().nextFloat() - 0.5f) * 2.0f * yawStrength;
            float pitchNudge = (player.getRandom().nextFloat() - 0.5f) * 2.0f * pitchStrength;
            player.turn(yawNudge, pitchNudge);
        }
    }

    public static void applyMovementResistance(
            ClientLevel level,
            LocalPlayer player,
            WitchFactorStageProfile profile) {
        if (level == null || player == null || !WitchEffectTuning.isMasterEnabled()) {
            return;
        }
        float severity = resolveControlSeverity();
        if (severity <= 0.0f) {
            return;
        }
        if (player.tickCount % 8 == 0) {
            float damp = 1.0f - Mth.clamp(profile.controlWeight() * 0.08f * severity, 0.0f, 0.22f);
            player.zza *= damp;
            player.xxa *= damp;
        }
        if (player.tickCount % 20 == 0 && player.isSprinting() && player.getRandom().nextFloat() < 0.10f * severity) {
            player.setSprinting(false);
        }
    }

    public static void tickInteractionDisruption(Minecraft mc, long gameTick) {
        if (mc.player == null || mc.level == null || !WitchEffectTuning.isMasterEnabled()) {
            resetDisruptionState();
            return;
        }
        if (resolveControlSeverity() <= 0.0f) {
            resetDisruptionState();
            return;
        }
        LocalPlayer player = mc.player;

        if (restoreSlotAtTick >= 0L && gameTick >= restoreSlotAtTick) {
            if (restoreSlot >= 0 && restoreSlot <= 8) {
                player.getInventory().selected = restoreSlot;
            }
            restoreSlotAtTick = -1L;
            restoreSlot = -1;
        }

        if (restoreAimAtTick >= 0L && gameTick >= restoreAimAtTick) {
            player.setYRot(restoreYaw);
            player.setYHeadRot(restoreYaw);
            player.setXRot(restorePitch);
            restoreAimAtTick = -1L;
        }
    }

    public static void applyInteractionNoise(InputEvent.InteractionKeyMappingTriggered event, Minecraft mc) {
        if (mc.player == null || mc.level == null || !WitchEffectTuning.isMasterEnabled()) {
            return;
        }
        if (!Config.WITCH_CLIENT.stage4IntentDriftEnabled.get() && !Config.WITCH_CLIENT.stage4AttackJamEnabled.get()) {
            return;
        }
        LocalPlayer player = mc.player;
        long gameTick = mc.level.getGameTime();
        float severity = resolveControlSeverity();
        if (severity <= 0.0f) {
            return;
        }

        if (Config.WITCH_CLIENT.stage4IntentDriftEnabled.get() && event.isUseItem() && gameTick >= nextIntentDriftAllowedTick) {
            float chance = (Mth.clamp(Config.WITCH_CLIENT.stage4IntentDriftChancePermille.get(), 0, 1000) / 1000.0f) * severity;
            if (mc.level.random.nextFloat() < chance) {
                applyIntentDrift(player, gameTick);
                int minCd = Math.max(1, Config.WITCH_CLIENT.stage4IntentDriftCooldownMinTicks.get());
                int maxCd = Math.max(minCd, Config.WITCH_CLIENT.stage4IntentDriftCooldownMaxTicks.get());
                minCd = scaleIntervalInverseSeverity(minCd, severity, 1);
                maxCd = Math.max(minCd, scaleIntervalInverseSeverity(maxCd, severity, 1));
                int delta = maxCd - minCd + 1;
                nextIntentDriftAllowedTick = gameTick + minCd + (delta > 1 ? mc.level.random.nextInt(delta) : 0);
            }
        }

        if (Config.WITCH_CLIENT.stage4AttackJamEnabled.get() && event.isAttack() && gameTick >= nextAttackJamAllowedTick) {
            float jamChance = (Mth.clamp(Config.WITCH_CLIENT.stage4AttackJamChancePermille.get(), 0, 1000) / 1000.0f) * severity;
            if (mc.level.random.nextFloat() < jamChance) {
                event.setCanceled(true);
                int minCd = Math.max(1, Config.WITCH_CLIENT.stage4AttackJamCooldownMinTicks.get());
                int maxCd = Math.max(minCd, Config.WITCH_CLIENT.stage4AttackJamCooldownMaxTicks.get());
                minCd = scaleIntervalInverseSeverity(minCd, severity, 1);
                maxCd = Math.max(minCd, scaleIntervalInverseSeverity(maxCd, severity, 1));
                int delta = maxCd - minCd + 1;
                nextAttackJamAllowedTick = gameTick + minCd + (delta > 1 ? mc.level.random.nextInt(delta) : 0);
                mc.level.playLocalSound(
                        player.getX(),
                        player.getY(),
                        player.getZ(),
                        SoundEvents.NOTE_BLOCK_SNARE.value(),
                        SoundSource.AMBIENT,
                        0.14f,
                        0.55f + mc.level.random.nextFloat() * 0.25f,
                        false);
            }
        }
    }

    private static float resolveControlSeverity() {
        if (!WitchEffectTuning.isMasterEnabled()) {
            return 0.0f;
        }
        int stage = WitchEffectTuning.currentStage();
        if (stage == 4 && WitchEffectTuning.isStageEnabled(4)) {
            return Mth.clamp(WitchEffectTuning.stageProgress(4), 0.0f, 1.0f);
        }
        return 0.0f;
    }

    private static void applyIntentDrift(LocalPlayer player, long gameTick) {
        if (player.level().random.nextFloat() < 0.65f) {
            int current = player.getInventory().selected;
            int dir = player.level().random.nextBoolean() ? 1 : -1;
            player.getInventory().selected = (current + dir + 9) % 9;
            restoreSlot = current;
            restoreSlotAtTick = gameTick + 3L;
            return;
        }
        restoreYaw = player.getYRot();
        restorePitch = player.getXRot();
        player.turn((player.level().random.nextFloat() - 0.5f) * 9.0f, (player.level().random.nextFloat() - 0.5f) * 4.0f);
        restoreAimAtTick = gameTick + 1L;
    }

    private static int scaleIntervalInverseSeverity(int value, float severity, int minValue) {
        int base = Math.max(minValue, value);
        float inv = 1.0f / Mth.clamp(severity, 0.10f, 1.0f);
        return Math.max(minValue, Math.round(base * inv));
    }

}
