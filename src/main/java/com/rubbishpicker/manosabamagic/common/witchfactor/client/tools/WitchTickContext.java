package com.rubbishpicker.manosabamagic.common.witchfactor.client.tools;

import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorStageProfile;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;

public record WitchTickContext(
        Minecraft mc,
        LocalPlayer player,
        WitchFactorStageProfile profile,
        int stage,
        int score,
        int seed,
        long nowMs,
        long gameTick) {
}
