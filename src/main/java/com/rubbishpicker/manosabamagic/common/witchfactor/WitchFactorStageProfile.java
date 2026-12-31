package com.rubbishpicker.manosabamagic.common.witchfactor;

public record WitchFactorStageProfile(
        int stage,
        float visualWeight,
        float audioWeight,
        float controlWeight,
        boolean runeHud,
        float shadowChance,
        float glitchChance) {

    public static WitchFactorStageProfile byStage(int stage) {
        return switch (stage) {
            case 1 -> new WitchFactorStageProfile(1, 0.08f, 0.05f, 0.00f, false, 0.00f, 0.01f);
            case 2 -> new WitchFactorStageProfile(2, 0.24f, 0.20f, 0.00f, false, 0.05f, 0.03f);
            case 3 -> new WitchFactorStageProfile(3, 0.45f, 0.40f, 0.10f, false, 0.08f, 0.08f);
            case 4 -> new WitchFactorStageProfile(4, 0.70f, 0.65f, 0.45f, false, 0.12f, 0.12f);
            case 5 -> new WitchFactorStageProfile(5, 0.70f, 0.65f, 0.45f, false, 0.12f, 0.12f);
            default -> new WitchFactorStageProfile(0, 0.00f, 0.00f, 0.00f, false, 0.00f, 0.00f);
        };
    }
}
