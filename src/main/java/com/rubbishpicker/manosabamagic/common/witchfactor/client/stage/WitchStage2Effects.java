package com.rubbishpicker.manosabamagic.common.witchfactor.client.stage;

import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorStageProfile;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchEffectTuning;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchAudioTools;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchTickContext;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchVisualCoreTools;

import net.minecraft.client.Minecraft;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

public final class WitchStage2Effects {
    private WitchStage2Effects() {
    }

    public static void tick(WitchTickContext ctx) {
        // Core visual tick/sync is already executed by stage1 in the stacked stage pipeline.
        // Keep this fallback so stage2 still works when stage1 toggle is disabled.
        if (!WitchEffectTuning.isStageEnabled(1)) {
            WitchVisualCoreTools.tick(ctx.mc(), ctx.profile(), ctx.seed());
            WitchVisualCoreTools.syncColorPostShader(ctx.mc(), ctx.profile());
        }
        WitchVisualCoreTools.tickPeripheralShadow(ctx.mc(), ctx.profile(), ctx.gameTick(), ctx.seed());
        WitchAudioTools.tickFootstepHallucination(ctx.mc(), ctx.player(), ctx.nowMs());
    }

    public static void renderLevel(
            RenderLevelStageEvent event,
            Minecraft mc,
            WitchFactorStageProfile profile,
            long nowMs) {
        WitchVisualCoreTools.updateColorPostUniforms(event, mc, profile, nowMs);
        WitchVisualCoreTools.renderPeripheralShadow(event, mc, profile);
    }

    public static void onPlaySound(PlaySoundEvent event, Minecraft mc) {
        WitchAudioTools.replaceNearbySound(event, mc);
    }
}
