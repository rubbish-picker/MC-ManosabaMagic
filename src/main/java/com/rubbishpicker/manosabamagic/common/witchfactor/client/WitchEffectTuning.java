package com.rubbishpicker.manosabamagic.common.witchfactor.client;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;

import net.minecraft.util.Mth;

public final class WitchEffectTuning {
    private static int currentScore = 0;
    private static int currentStage = 0;

    private WitchEffectTuning() {
    }

    public static void updateContext(int score, int stage) {
        currentScore = score;
        currentStage = stage;
    }

    public static boolean isMasterEnabled() {
        return Config.WITCH_CLIENT.witchEffectsEnabled.get();
    }

    public static boolean isStageEnabled(int stage) {
        return switch (stage) {
            case 1 -> Config.WITCH_CLIENT.stage1Enabled.get();
            case 2 -> Config.WITCH_CLIENT.stage2Enabled.get();
            case 3 -> Config.WITCH_CLIENT.stage3Enabled.get();
            case 4 -> Config.WITCH_CLIENT.stage4Enabled.get();
            case 5 -> Config.WITCH_CLIENT.stage5Enabled.get();
            default -> false;
        };
    }

    public static float stageProgress(int stage) {
        if (stage <= 0) {
            return 0.0f;
        }
        if (stage >= 5) {
            return 1.0f;
        }
        int start = WitchFactorScoreboard.getScoreForStage(stage);
        int end = WitchFactorScoreboard.getScoreForStage(stage + 1);
        if (end <= start) {
            return 1.0f;
        }
        return Mth.clamp((currentScore - start) / (float) (end - start), 0.0f, 1.0f);
    }

    public static float scaleByStage(int stage, float maxValue) {
        return maxValue * stageProgress(stage);
    }

    public static int scaleIntByStage(int stage, int maxValue) {
        return Math.max(0, Math.round(maxValue * stageProgress(stage)));
    }

    public static int currentStage() {
        return currentStage;
    }
}
