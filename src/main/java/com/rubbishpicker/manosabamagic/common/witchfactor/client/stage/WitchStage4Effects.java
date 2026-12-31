package com.rubbishpicker.manosabamagic.common.witchfactor.client.stage;

import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchTickContext;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchInputDistortionTools;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.InputEvent;

public final class WitchStage4Effects {
    private WitchStage4Effects() {
    }

    public static void tick(WitchTickContext ctx) {
        WitchInputDistortionTools.applyMovementResistance(ctx.mc().level, ctx.player(), ctx.profile());
        WitchInputDistortionTools.tickInteractionDisruption(ctx.mc(), ctx.gameTick());
    }

    public static void onInteraction(InputEvent.InteractionKeyMappingTriggered event, Minecraft mc) {
        WitchInputDistortionTools.applyInteractionNoise(event, mc);
    }

    public static void renderGui(GuiGraphics gg, Minecraft mc, long gameTick) {
        // Removed by design: fake cooldown bar misleads real attack timing too much.
    }

    public static void reset() {
        WitchInputDistortionTools.resetDisruptionState();
    }
}
