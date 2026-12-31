package com.rubbishpicker.manosabamagic.common.witchfactor.client.stage;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchTickContext;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchVisualCoreTools;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchPresenceTools;

import net.minecraft.client.Minecraft;

public final class WitchStage5Effects {
    private WitchStage5Effects() {
    }

    public static void tick(WitchTickContext ctx) {
        WitchVisualCoreTools.tick(ctx.mc(), ctx.profile(), ctx.seed());
        WitchVisualCoreTools.syncColorPostShader(ctx.mc(), ctx.profile());
        boolean monoPulseActive = WitchVisualCoreTools.isStage5MonoPulseActive();
        if (Config.WITCH_CLIENT.stage5PresenceHighlightEnabled.get() && monoPulseActive) {
            WitchPresenceTools.highlightOtherPlayers(ctx.mc());
        } else {
            WitchPresenceTools.resetHighlight(ctx.mc());
        }
    }

    public static void reset(Minecraft mc) {
        WitchPresenceTools.resetHighlight(mc);
        WitchStage3Effects.reset(mc);
        WitchStage4Effects.reset();
    }
}
