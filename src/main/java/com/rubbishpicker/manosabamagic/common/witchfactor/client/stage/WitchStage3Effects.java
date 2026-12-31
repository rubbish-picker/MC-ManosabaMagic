package com.rubbishpicker.manosabamagic.common.witchfactor.client.stage;

import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchTickContext;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchAudioTools;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchInputDistortionTools;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchUiTools;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchVisualHallucinationTools;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

public final class WitchStage3Effects {
    private WitchStage3Effects() {
    }

    public static void tick(WitchTickContext ctx) {
        WitchAudioTools.tickDistressAmbience(ctx.mc(), ctx.player(), ctx.nowMs());
        WitchInputDistortionTools.applyMildAimDrift(ctx.mc().level, ctx.player(), ctx.profile());
        WitchVisualHallucinationTools.tick(ctx.mc(), ctx.gameTick(), ctx.seed());
    }

    public static void renderGui(GuiGraphics gg, Minecraft mc, long nowMs) {
        WitchVisualHallucinationTools.renderGui(gg, mc, nowMs);
    }

    public static void renderLevel(RenderLevelStageEvent event, Minecraft mc, long gameTick) {
        WitchVisualHallucinationTools.renderLevel(event, mc, gameTick);
    }

    public static void reset(Minecraft mc) {
        WitchVisualHallucinationTools.reset(mc);
    }

    public static boolean onPlaySound(PlaySoundEvent event, Minecraft mc) {
        return WitchAudioTools.queuePlayerSoundEcho(event, mc);
    }

    public static void onItemTooltip(ItemTooltipEvent event, Minecraft mc) {
        WitchUiTools.obfuscateTooltip(event, mc);
    }

    public static void postTick(Minecraft mc, long gameTick) {
        WitchAudioTools.flushQueuedPlayerSounds(mc, gameTick);
    }
}
