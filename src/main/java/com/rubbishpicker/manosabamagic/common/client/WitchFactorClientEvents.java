package com.rubbishpicker.manosabamagic.common.client;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.client.CharacterAbilityHud.BarState;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorStageProfile;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchFactorClientState;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchEffectTuning;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchAudioTools;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchTickContext;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchUiTools;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.tools.WitchVisualCoreTools;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.stage.WitchStage1Effects;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.stage.WitchStage2Effects;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.stage.WitchStage3Effects;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.stage.WitchStage4Effects;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.stage.WitchStage5Effects;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.GuiGraphics;
import net.minecraft.client.player.LocalPlayer;
import net.neoforged.bus.api.EventPriority;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.client.event.RenderGuiEvent;
import net.neoforged.neoforge.client.event.RenderLevelStageEvent;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;
import net.neoforged.neoforge.event.entity.player.ItemTooltipEvent;

public final class WitchFactorClientEvents {
    private static final int MAX_STAGE = 5;
    private static boolean hasStateSnapshot = false;
    private static boolean lastWorldReady = false;
    private static boolean lastMasterEnabled = false;
    private static int lastAppliedStage = 0;
    private static final boolean[] lastStageEnabled = new boolean[MAX_STAGE + 1];

    private WitchFactorClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        boolean worldReady = mc.level != null && player != null;
        if (!worldReady) {
            if (lastWorldReady) {
                resetAllClientEffects(mc);
                clearStateSnapshot();
            }
            WitchFactorClientState.reset();
            return;
        }

        int stage = WitchFactorClientState.getStage();
        int score = WitchFactorClientState.getScore();
        WitchEffectTuning.updateContext(score, stage);
        boolean masterEnabled = WitchEffectTuning.isMasterEnabled();
        boolean[] currentStageEnabled = collectStageEnabled();
        applyTransitionActions(mc, stage, worldReady, masterEnabled, currentStageEnabled);
        if (!masterEnabled) {
            return;
        }
        WitchFactorStageProfile profile = WitchFactorStageProfile.byStage(stage);
        int seed = WitchFactorClientState.getSeed();
        long nowMs = System.currentTimeMillis();
        long gameTick = mc.level.getGameTime();
        WitchTickContext ctx = new WitchTickContext(mc, player, profile, stage, score, seed, nowMs, gameTick);

        switch (stage) {
            case 1, 2, 3, 4 -> tickUpToStage4(ctx, stage);
            case 5 -> {
                if (WitchEffectTuning.isStageEnabled(5)) {
                    WitchStage5Effects.tick(ctx);
                }
            }
            default -> {
            }
        }

        switch (stage) {
            case 1, 2 -> WitchAudioTools.clearQueuedPlayerSounds();
            case 3, 4 -> WitchStage3Effects.postTick(mc, gameTick);
            default -> WitchAudioTools.clearQueuedPlayerSounds();
        }
    }

    @SubscribeEvent
    public static void onRenderGui(RenderGuiEvent.Post event) {
        int stage = WitchFactorClientState.getStage();
        if (!WitchEffectTuning.isMasterEnabled()) {
            return;
        }

        Minecraft mc = Minecraft.getInstance();
        GuiGraphics gg = event.getGuiGraphics();
        int score = WitchFactorClientState.getScore();
        int seed = WitchFactorClientState.getSeed();
        long nowMs = System.currentTimeMillis();
        long gameTick = mc.level != null ? mc.level.getGameTime() : 0L;
        BarState abilityHud = CharacterAbilityHud.resolve(mc);
        CharacterAbilityHud.IconState iconState = CharacterAbilityHud.resolveIcon(mc);
        boolean showAbilityHud = abilityHud != null || iconState != null;

        switch (stage) {
            case 1, 2, 3, 4 -> {
                WitchFactorStageProfile profile = WitchFactorStageProfile.byStage(stage);
                renderGuiUpToStage4(gg, mc, profile, score, seed, nowMs, gameTick, stage);
            }
            case 5 -> {
                if (WitchEffectTuning.isStageEnabled(5)) {
                }
            }
            default -> {
            }
        }

        if (Config.WITCH_CLIENT.stageStatusHudEnabled.get() && (score > 0 || showAbilityHud)) {
            WitchUiTools.renderStatusHud(
                    gg,
                    mc,
                    score,
                    stage,
                    WitchFactorClientState.getCriticalRemainingTicks(gameTick),
                    WitchFactorClientState.getCriticalTotalTicks(),
                    WitchFactorClientState.getCriticalOverlayTicks(),
                    seed,
                    gameTick,
                    iconState != null);
            WitchUiTools.renderCharacterAbilityHud(gg, abilityHud, iconState);
        }
    }

    @SubscribeEvent(priority = EventPriority.HIGHEST)
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!WitchEffectTuning.isMasterEnabled()) {
            return;
        }
        int stage = WitchFactorClientState.getStage();
        switch (stage) {
            case 4 -> {
                if (WitchEffectTuning.isStageEnabled(4)) {
                    WitchStage4Effects.onInteraction(event, mc);
                }
            }
            default -> {
            }
        }
    }

    @SubscribeEvent
    public static void onRenderLevelStage(RenderLevelStageEvent event) {
        if (event.getStage() != RenderLevelStageEvent.Stage.AFTER_ENTITIES) {
            return;
        }
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!WitchEffectTuning.isMasterEnabled()) {
            return;
        }
        int stage = WitchFactorClientState.getStage();
        switch (stage) {
            case 2, 3, 4 -> {
                WitchFactorStageProfile profile = WitchFactorStageProfile.byStage(stage);
                long nowMs = System.currentTimeMillis();
                renderLevelUpToStage4(event, mc, profile, nowMs, stage);
            }
            case 5 -> {
                if (WitchEffectTuning.isStageEnabled(5)) {
                    WitchFactorStageProfile profile = WitchFactorStageProfile.byStage(5);
                    long nowMs = System.currentTimeMillis();
                    WitchStage2Effects.renderLevel(event, mc, profile, nowMs);
                }
            }
            default -> {
            }
        }
    }

    @SubscribeEvent
    public static void onPlaySound(PlaySoundEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || event.getSound() == null) {
            return;
        }
        if (!WitchEffectTuning.isMasterEnabled()) {
            return;
        }
        int stage = WitchFactorClientState.getStage();
        switch (stage) {
            case 2 -> {
                if (WitchEffectTuning.isStageEnabled(2)) {
                    WitchStage2Effects.onPlaySound(event, mc);
                }
            }
            case 3, 4 -> {
                if (WitchEffectTuning.isStageEnabled(3) && WitchStage3Effects.onPlaySound(event, mc)) {
                    return;
                }
                if (WitchEffectTuning.isStageEnabled(2)) {
                    WitchStage2Effects.onPlaySound(event, mc);
                }
            }
            default -> {
            }
        }
    }

    @SubscribeEvent
    public static void onItemTooltip(ItemTooltipEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (!WitchEffectTuning.isMasterEnabled()) {
            return;
        }
        int stage = WitchFactorClientState.getStage();
        switch (stage) {
            case 3, 4 -> {
                if (WitchEffectTuning.isStageEnabled(3)) {
                    WitchStage3Effects.onItemTooltip(event, mc);
                }
            }
            default -> {
            }
        }
    }

    private static void resetAllClientEffects(Minecraft mc) {
        WitchVisualCoreTools.syncColorPostShader(mc, WitchFactorStageProfile.byStage(0));
        WitchStage3Effects.reset(mc);
        WitchStage4Effects.reset();
        WitchStage5Effects.reset(mc);
        WitchAudioTools.resetSoundState();
    }

    private static boolean[] collectStageEnabled() {
        boolean[] enabled = new boolean[MAX_STAGE + 1];
        for (int stage = 1; stage <= MAX_STAGE; stage++) {
            enabled[stage] = WitchEffectTuning.isStageEnabled(stage);
        }
        return enabled;
    }

    private static void applyTransitionActions(
            Minecraft mc,
            int stage,
            boolean worldReady,
            boolean masterEnabled,
            boolean[] currentStageEnabled) {
        if (!hasStateSnapshot) {
            saveStateSnapshot(stage, worldReady, masterEnabled, currentStageEnabled);
            return;
        }

        boolean masterChanged = masterEnabled != lastMasterEnabled;
        boolean stageChanged = stage != lastAppliedStage;
        boolean stageToggleChanged = false;
        for (int current = 1; current <= MAX_STAGE; current++) {
            if (currentStageEnabled[current] != lastStageEnabled[current]) {
                stageToggleChanged = true;
                break;
            }
        }

        if (masterChanged) {
            if (!masterEnabled) {
                resetAllClientEffects(mc);
            } else {
                // Re-entering witch effects should start from a clean baseline.
                resetAllClientEffects(mc);
            }
        }

        if (stageChanged) {
            resetExitedStages(mc, lastAppliedStage, stage);
        }

        if (stageToggleChanged) {
            for (int current = 1; current <= MAX_STAGE; current++) {
                if (lastStageEnabled[current] && !currentStageEnabled[current]) {
                    resetOnStageExit(mc, current);
                }
            }
        }

        saveStateSnapshot(stage, worldReady, masterEnabled, currentStageEnabled);
    }

    private static void resetExitedStages(Minecraft mc, int previousStage, int currentStage) {
        if (previousStage <= currentStage) {
            return;
        }
        for (int stage = previousStage; stage > currentStage; stage--) {
            resetOnStageExit(mc, stage);
        }
    }

    private static void resetOnStageExit(Minecraft mc, int stage) {
        switch (stage) {
            case 2 -> WitchVisualCoreTools.syncColorPostShader(mc, WitchFactorStageProfile.byStage(0));
            case 3 -> {
                WitchStage3Effects.reset(mc);
                WitchAudioTools.clearQueuedPlayerSounds();
            }
            case 4 -> WitchStage4Effects.reset();
            case 5 -> WitchStage5Effects.reset(mc);
            default -> {
            }
        }
    }

    private static void saveStateSnapshot(
            int stage,
            boolean worldReady,
            boolean masterEnabled,
            boolean[] currentStageEnabled) {
        hasStateSnapshot = true;
        lastAppliedStage = stage;
        lastWorldReady = worldReady;
        lastMasterEnabled = masterEnabled;
        for (int current = 1; current <= MAX_STAGE; current++) {
            lastStageEnabled[current] = currentStageEnabled[current];
        }
    }

    private static void clearStateSnapshot() {
        hasStateSnapshot = false;
        lastWorldReady = false;
        lastMasterEnabled = false;
        lastAppliedStage = 0;
        for (int current = 1; current <= MAX_STAGE; current++) {
            lastStageEnabled[current] = false;
        }
    }

    private static void tickUpToStage4(WitchTickContext ctx, int stage) {
        for (int current = 1; current <= stage; current++) {
            if (!WitchEffectTuning.isStageEnabled(current)) {
                continue;
            }
            switch (current) {
                case 1 -> WitchStage1Effects.tick(ctx);
                case 2 -> WitchStage2Effects.tick(ctx);
                case 3 -> WitchStage3Effects.tick(ctx);
                case 4 -> WitchStage4Effects.tick(ctx);
                default -> {
                }
            }
        }
    }

    private static void renderGuiUpToStage4(
            GuiGraphics gg,
            Minecraft mc,
            WitchFactorStageProfile profile,
            int score,
            int seed,
            long nowMs,
            long gameTick,
            int stage) {
        boolean baseVisualRendered = false;
        for (int current = 1; current <= stage; current++) {
            if (!WitchEffectTuning.isStageEnabled(current)) {
                continue;
            }
            switch (current) {
                case 1, 2, 3, 4 -> {
                    if (!baseVisualRendered) {
                        WitchStage1Effects.renderGui(gg, mc, profile, score, seed, nowMs, gameTick);
                        baseVisualRendered = true;
                    }
                    if (current == 3) {
                        WitchStage3Effects.renderGui(gg, mc, nowMs);
                    }
                    if (current == 4) {
                        WitchStage4Effects.renderGui(gg, mc, gameTick);
                    }
                }
                default -> {
                }
            }
        }
    }

    private static void renderLevelUpToStage4(
            RenderLevelStageEvent event,
            Minecraft mc,
            WitchFactorStageProfile profile,
            long nowMs,
            int stage) {
        for (int current = 2; current <= stage; current++) {
            if (!WitchEffectTuning.isStageEnabled(current)) {
                continue;
            }
            switch (current) {
                case 2 -> WitchStage2Effects.renderLevel(event, mc, profile, nowMs);
                case 3 -> WitchStage3Effects.renderLevel(event, mc, mc.level.getGameTime());
                default -> {
                }
            }
        }
    }

}
