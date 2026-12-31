package com.rubbishpicker.manosabamagic.common.witchfactor.client.stage;

import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorStageProfile;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchTickContext;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchVisualCoreTools;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;

public final class WitchStage1Effects {
    private WitchStage1Effects() {
    }

    public static void tick(WitchTickContext ctx) {
        WitchVisualCoreTools.tick(ctx.mc(), ctx.profile(), ctx.seed());
        WitchVisualCoreTools.syncColorPostShader(ctx.mc(), ctx.profile());
    }

    public static void renderGui(
            GuiGraphics gg,
            Minecraft mc,
            WitchFactorStageProfile profile,
            int score,
            int seed,
            long nowMs,
            long gameTick) {
        WitchVisualCoreTools.render(gg, mc, profile, score, seed, nowMs, gameTick);
    }
}
