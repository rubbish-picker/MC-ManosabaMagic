package com.rubbishpicker.manosabamagic.common.witchfactor;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.neoforged.neoforge.common.ModConfigSpec;

public final class WitchConfig {
    private WitchConfig() {
    }

    private static final String I18N_PREFIX = "config." + ManosabaMagic.MODID + ".witch.";

    public static class Server {
        public final ModConfigSpec.IntValue criticalDeathCountdownTicks;
        public final ModConfigSpec.IntValue criticalFinalOverlayTicks;
        public final ModConfigSpec.BooleanValue stageUpHeartbeatEnabled;
        public final ModConfigSpec.ConfigValue<String> stageUpHeartbeatSoundId;
        public final ModConfigSpec.DoubleValue stageUpHeartbeatVolume;
        public final ModConfigSpec.DoubleValue stageUpHeartbeatPitch;
        public final ModConfigSpec.BooleanValue criticalDeathSetSpectator;
        public final ModConfigSpec.BooleanValue rpChatSettlementEnabled;
        public final ModConfigSpec.IntValue rpChatBatchSize;
        public final ModConfigSpec.IntValue rpChatContextMessages;
        public final ModConfigSpec.DoubleValue rpChatConfidenceThreshold;
        public final ModConfigSpec.IntValue rpChatRetryIntervalTicks;
        public final ModConfigSpec.IntValue rpChatMaxIncreaseDelta;
        public final ModConfigSpec.IntValue rpChatMaxDecreaseDelta;
        public final ModConfigSpec.IntValue rpChatArrowDurationTicks;

        public Server(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "serverSection").push("witch_server");

            criticalDeathCountdownTicks = builder
                    .comment("How long a player can stay at witch factor 100 before forced death.")
                    .translation(I18N_PREFIX + "criticalDeathCountdownTicks")
                    .defineInRange("criticalDeathCountdownTicks", 20 * 120, 20, 20 * 60 * 30);

            criticalFinalOverlayTicks = builder
                    .comment("Final red-overlay duration before forced death.")
                    .translation(I18N_PREFIX + "criticalFinalOverlayTicks")
                    .defineInRange("criticalFinalOverlayTicks", 20 * 10, 20, 20 * 60);

            stageUpHeartbeatEnabled = builder
                    .comment("Play heavy heartbeat sound when witch stage increases.")
                    .translation(I18N_PREFIX + "stageUpHeartbeatEnabled")
                    .define("stageUpHeartbeatEnabled", true);

            stageUpHeartbeatSoundId = builder
                    .comment("Sound id used for stage-up heartbeat (namespace:path).")
                    .translation(I18N_PREFIX + "stageUpHeartbeatSoundId")
                    .define("stageUpHeartbeatSoundId", "minecraft:entity.warden.heartbeat");

            stageUpHeartbeatVolume = builder
                    .comment("Stage-up heartbeat volume.")
                    .translation(I18N_PREFIX + "stageUpHeartbeatVolume")
                    .defineInRange("stageUpHeartbeatVolume", 1.2D, 0.0D, 8.0D);

            stageUpHeartbeatPitch = builder
                    .comment("Stage-up heartbeat pitch.")
                    .translation(I18N_PREFIX + "stageUpHeartbeatPitch")
                    .defineInRange("stageUpHeartbeatPitch", 0.68D, 0.1D, 2.0D);

            criticalDeathSetSpectator = builder
                    .comment("Set player to spectator after critical death at witch factor 100.")
                    .translation(I18N_PREFIX + "criticalDeathSetSpectator")
                    .define("criticalDeathSetSpectator", true);

            rpChatSettlementEnabled = builder
                    .comment("Enable LLM settlement of RP chat into witch factor changes.")
                    .translation(I18N_PREFIX + "rpChatSettlementEnabled")
                    .define("rpChatSettlementEnabled", true);

            rpChatBatchSize = builder
                    .comment("Unsettled heard RP messages per listener before requesting one LLM settlement.")
                    .translation(I18N_PREFIX + "rpChatBatchSize")
                    .defineInRange("rpChatBatchSize", 20, 1, 200);

            rpChatContextMessages = builder
                    .comment("Recent heard RP messages included as context for each listener settlement.")
                    .translation(I18N_PREFIX + "rpChatContextMessages")
                    .defineInRange("rpChatContextMessages", 100, 10, 500);

            rpChatConfidenceThreshold = builder
                    .comment("Minimum LLM confidence required before applying RP chat witch factor delta.")
                    .translation(I18N_PREFIX + "rpChatConfidenceThreshold")
                    .defineInRange("rpChatConfidenceThreshold", 0.68D, 0.0D, 1.0D);

            rpChatRetryIntervalTicks = builder
                    .comment("Background retry interval for pending RP chat LLM settlements.")
                    .translation(I18N_PREFIX + "rpChatRetryIntervalTicks")
                    .defineInRange("rpChatRetryIntervalTicks", 20 * 30, 20, 20 * 60 * 30);

            rpChatMaxIncreaseDelta = builder
                    .comment("Maximum positive witch factor delta from one RP chat settlement.")
                    .translation(I18N_PREFIX + "rpChatMaxIncreaseDelta")
                    .defineInRange("rpChatMaxIncreaseDelta", 8, 0, 100);

            rpChatMaxDecreaseDelta = builder
                    .comment("Maximum negative witch factor delta magnitude from one RP chat settlement.")
                    .translation(I18N_PREFIX + "rpChatMaxDecreaseDelta")
                    .defineInRange("rpChatMaxDecreaseDelta", 2, 0, 100);

            rpChatArrowDurationTicks = builder
                    .comment("Client HUD arrow hint duration after RP chat changes witch factor.")
                    .translation(I18N_PREFIX + "rpChatArrowDurationTicks")
                    .defineInRange("rpChatArrowDurationTicks", 60, 5, 20 * 30);

            builder.pop();
        }
    }

    public static class Client {
        public final ModConfigSpec.BooleanValue witchEffectsEnabled;
        public final ModConfigSpec.BooleanValue stage1Enabled;
        public final ModConfigSpec.BooleanValue stage2Enabled;
        public final ModConfigSpec.BooleanValue stage3Enabled;
        public final ModConfigSpec.BooleanValue stage4Enabled;
        public final ModConfigSpec.BooleanValue stage5Enabled;
        public final ModConfigSpec.BooleanValue stage1FlashAlways;
        public final ModConfigSpec.IntValue stage1FlashIntervalMs;
        public final ModConfigSpec.IntValue stage1BaseChancePermille;
        public final ModConfigSpec.IntValue stage1SkyChancePermille;
        public final ModConfigSpec.IntValue stage1FlashHoldMs;
        public final ModConfigSpec.IntValue stage1FlashFadeMs;
        public final ModConfigSpec.DoubleValue stage1FlashMinVisibleAlpha;
        public final ModConfigSpec.BooleanValue stageStatusHudEnabled;
        public final ModConfigSpec.DoubleValue stage2ColorShiftStrength;
        public final ModConfigSpec.DoubleValue stage2DangerRedStrength;
        public final ModConfigSpec.DoubleValue stage2DangerRedWarmThreshold;
        public final ModConfigSpec.DoubleValue stage2DangerRedSatThreshold;
        public final ModConfigSpec.DoubleValue stage2WarmIgnoreThreshold;
        public final ModConfigSpec.DoubleValue stage2WarmFullThreshold;
        public final ModConfigSpec.DoubleValue stage2TorchCyanBoost;
        public final ModConfigSpec.DoubleValue stage2BreathStrength;
        public final ModConfigSpec.DoubleValue stage2BreathAmplitude;
        public final ModConfigSpec.IntValue stage2BreathTriggerMs;
        public final ModConfigSpec.IntValue stage2BreathRampMs;
        public final ModConfigSpec.BooleanValue stage2DebugBreathOverlay;
        public final ModConfigSpec.IntValue stage2DebugColorShiftMode;
        public final ModConfigSpec.DoubleValue stage2DebugColorShiftBoost;
        public final ModConfigSpec.BooleanValue stage2ShadowEnabled;
        public final ModConfigSpec.BooleanValue stage2ShadowForceShow;
        public final ModConfigSpec.IntValue stage2ShadowAttemptMinTicks;
        public final ModConfigSpec.IntValue stage2ShadowAttemptMaxTicks;
        public final ModConfigSpec.IntValue stage2ShadowSpawnChancePermille;
        public final ModConfigSpec.IntValue stage2ShadowMinLifetimeTicks;
        public final ModConfigSpec.IntValue stage2ShadowMaxLifetimeTicks;
        public final ModConfigSpec.DoubleValue stage2ShadowAlpha;
        public final ModConfigSpec.DoubleValue stage2ShadowWidth;
        public final ModConfigSpec.DoubleValue stage2ShadowHeight;
        public final ModConfigSpec.BooleanValue stage2FootstepEnabled;
        public final ModConfigSpec.IntValue stage2FootstepMinIntervalMs;
        public final ModConfigSpec.IntValue stage2FootstepMaxIntervalMs;
        public final ModConfigSpec.DoubleValue stage2FootstepVolume;
        public final ModConfigSpec.IntValue stage2SoundReplaceChancePermille;
        public final ModConfigSpec.DoubleValue stage2SoundReplaceVolume;
        public final ModConfigSpec.BooleanValue stage3VisualEnabled;
        public final ModConfigSpec.DoubleValue stage3AberrationBasePx;
        public final ModConfigSpec.DoubleValue stage3AberrationTurnScale;
        public final ModConfigSpec.DoubleValue stage3AberrationDamageKickPx;
        public final ModConfigSpec.DoubleValue stage3AberrationKickDecayPerTick;
        public final ModConfigSpec.DoubleValue stage3BlackTideBaseAlpha;
        public final ModConfigSpec.DoubleValue stage3BlackTideDarkBoostAlpha;
        public final ModConfigSpec.IntValue stage3BlackTideDarkLightThreshold;
        public final ModConfigSpec.DoubleValue stage3BlackTideBreathSpeed;
        public final ModConfigSpec.BooleanValue stage3ShadowEnabled;
        public final ModConfigSpec.IntValue stage3ShadowAttemptMinTicks;
        public final ModConfigSpec.IntValue stage3ShadowAttemptMaxTicks;
        public final ModConfigSpec.IntValue stage3ShadowSpawnChancePermille;
        public final ModConfigSpec.IntValue stage3ShadowTeleportChancePermille;
        public final ModConfigSpec.DoubleValue stage3ShadowAlpha;
        public final ModConfigSpec.DoubleValue stage3ShadowDistanceMin;
        public final ModConfigSpec.DoubleValue stage3ShadowDistanceMax;
        public final ModConfigSpec.BooleanValue stage3ItemMimicEnabled;
        public final ModConfigSpec.BooleanValue stage3ItemMimicDebugEnabled;
        public final ModConfigSpec.IntValue stage3ItemMimicMinIntervalTicks;
        public final ModConfigSpec.IntValue stage3ItemMimicMaxIntervalTicks;
        public final ModConfigSpec.ConfigValue<String> stage3ItemMimicItemId;
        public final ModConfigSpec.DoubleValue stage3ItemMimicPickupVolume;
        public final ModConfigSpec.BooleanValue stage3AudioLagEnabled;
        public final ModConfigSpec.IntValue stage3AudioLagMinDelayTicks;
        public final ModConfigSpec.IntValue stage3AudioLagMaxDelayTicks;
        public final ModConfigSpec.DoubleValue stage3AudioLagVolume;
        public final ModConfigSpec.BooleanValue stage3HeartbeatEnabled;
        public final ModConfigSpec.IntValue stage3HeartbeatMinIntervalMs;
        public final ModConfigSpec.IntValue stage3HeartbeatMaxIntervalMs;
        public final ModConfigSpec.DoubleValue stage3HeartbeatVolume;
        public final ModConfigSpec.BooleanValue stage3PhantomPainEnabled;
        public final ModConfigSpec.IntValue stage3PhantomPainMinIntervalTicks;
        public final ModConfigSpec.IntValue stage3PhantomPainMaxIntervalTicks;
        public final ModConfigSpec.DoubleValue stage3PhantomPainVolume;
        public final ModConfigSpec.IntValue stage3TooltipObfuscateChancePermille;
        public final ModConfigSpec.IntValue stage3AimDriftIntervalTicks;
        public final ModConfigSpec.DoubleValue stage3AimDriftYawStrength;
        public final ModConfigSpec.DoubleValue stage3AimDriftPitchStrength;
        public final ModConfigSpec.BooleanValue stage4VisualEnabled;
        public final ModConfigSpec.DoubleValue stage4GeometryBreakBase;
        public final ModConfigSpec.IntValue stage4MonoChancePermille;
        public final ModConfigSpec.IntValue stage4MonoMinIntervalMs;
        public final ModConfigSpec.IntValue stage4MonoMaxIntervalMs;
        public final ModConfigSpec.IntValue stage4MonoMinDurationMs;
        public final ModConfigSpec.IntValue stage4MonoMaxDurationMs;
        public final ModConfigSpec.DoubleValue stage4SnowStrengthMin;
        public final ModConfigSpec.DoubleValue stage4SnowStrengthMax;
        public final ModConfigSpec.BooleanValue stage4IntentDriftEnabled;
        public final ModConfigSpec.IntValue stage4IntentDriftChancePermille;
        public final ModConfigSpec.IntValue stage4IntentDriftCooldownMinTicks;
        public final ModConfigSpec.IntValue stage4IntentDriftCooldownMaxTicks;
        public final ModConfigSpec.BooleanValue stage4AttackJamEnabled;
        public final ModConfigSpec.IntValue stage4AttackJamChancePermille;
        public final ModConfigSpec.IntValue stage4AttackJamCooldownMinTicks;
        public final ModConfigSpec.IntValue stage4AttackJamCooldownMaxTicks;
        public final ModConfigSpec.BooleanValue stage5ClearMonoEnabled;
        public final ModConfigSpec.IntValue stage5MonoMinIntervalMs;
        public final ModConfigSpec.IntValue stage5MonoMaxIntervalMs;
        public final ModConfigSpec.IntValue stage5MonoMinDurationMs;
        public final ModConfigSpec.IntValue stage5MonoMaxDurationMs;
        public final ModConfigSpec.DoubleValue stage5MonoBaseBlend;
        public final ModConfigSpec.DoubleValue stage5MonoPulseBlend;
        public final ModConfigSpec.BooleanValue stage5PresenceHighlightEnabled;

        public Client(ModConfigSpec.Builder builder) {
            builder.translation(I18N_PREFIX + "section").push("witch");

            witchEffectsEnabled = builder
                    .comment("Master switch for all witchification client effects.")
                    .translation(I18N_PREFIX + "witchEffectsEnabled")
                    .define("witchEffectsEnabled", true);

            stage1Enabled = builder
                    .comment("Master switch for stage1 effects.")
                    .translation(I18N_PREFIX + "stage1Enabled")
                    .define("stage1Enabled", true);

            stage2Enabled = builder
                    .comment("Master switch for stage2 effects.")
                    .translation(I18N_PREFIX + "stage2Enabled")
                    .define("stage2Enabled", true);

            stage3Enabled = builder
                    .comment("Master switch for stage3 effects.")
                    .translation(I18N_PREFIX + "stage3Enabled")
                    .define("stage3Enabled", true);

            stage4Enabled = builder
                    .comment("Master switch for stage4 effects.")
                    .translation(I18N_PREFIX + "stage4Enabled")
                    .define("stage4Enabled", true);

            stage5Enabled = builder
                    .comment("Master switch for stage5 effects.")
                    .translation(I18N_PREFIX + "stage5Enabled")
                    .define("stage5Enabled", true);

            stage1FlashAlways = builder
                    .comment("Always trigger stage1 center flash for acceptance testing.")
                    .translation(I18N_PREFIX + "stage1FlashAlways")
                    .define("stage1FlashAlways", false);

            stage1FlashIntervalMs = builder
                    .comment("Stage1 flash cycle interval in milliseconds. Lower value = more frequent.")
                    .translation(I18N_PREFIX + "stage1FlashIntervalMs")
                    .defineInRange("stage1FlashIntervalMs", 6000, 100, 120000);

            stage1BaseChancePermille = builder
                    .comment("Stage1 base trigger chance per tick (permille). 5 = 0.5%.")
                    .translation(I18N_PREFIX + "stage1BaseChancePermille")
                    .defineInRange("stage1BaseChancePermille", 5, 0, 1000);

            stage1SkyChancePermille = builder
                    .comment("Stage1 trigger chance per tick while looking up in daytime (permille).")
                    .translation(I18N_PREFIX + "stage1SkyChancePermille")
                    .defineInRange("stage1SkyChancePermille", 100, 0, 1000);

            stage1FlashHoldMs = builder
                    .comment("Stage1 flash hold duration in milliseconds at stage endpoint.")
                    .translation(I18N_PREFIX + "stage1FlashHoldMs")
                    .defineInRange("stage1FlashHoldMs", 120, 0, 5000);

            stage1FlashFadeMs = builder
                    .comment("Stage1 flash fade duration in milliseconds at stage endpoint.")
                    .translation(I18N_PREFIX + "stage1FlashFadeMs")
                    .defineInRange("stage1FlashFadeMs", 280, 50, 8000);

            stage1FlashMinVisibleAlpha = builder
                    .comment("Stage1 minimum visible alpha at stage endpoint.")
                    .translation(I18N_PREFIX + "stage1FlashMinVisibleAlpha")
                    .defineInRange("stage1FlashMinVisibleAlpha", 0.08D, 0.0D, 1.0D);

            stageStatusHudEnabled = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stageStatusHudEnabled")
                    .define("stageStatusHudEnabled", true);

            stage2ColorShiftStrength = builder
                    .comment("Stage2 cold/warm color shift strength multiplier.")
                    .translation(I18N_PREFIX + "stage2ColorShiftStrength")
                    .defineInRange("stage2ColorShiftStrength", 4.0D, 0.0D, 4.0D);

            stage2DangerRedStrength = builder
                    .comment("Stage2 danger red saturation strength multiplier.")
                    .translation(I18N_PREFIX + "stage2DangerRedStrength")
                    .defineInRange("stage2DangerRedStrength", 1.0D, 0.0D, 4.0D);

            stage2DangerRedWarmThreshold = builder
                    .comment("Stage2 danger-red warm threshold.")
                    .translation(I18N_PREFIX + "stage2DangerRedWarmThreshold")
                    .defineInRange("stage2DangerRedWarmThreshold", 0.8D, -0.2D, 0.8D);

            stage2DangerRedSatThreshold = builder
                    .comment("Stage2 danger-red saturation threshold.")
                    .translation(I18N_PREFIX + "stage2DangerRedSatThreshold")
                    .defineInRange("stage2DangerRedSatThreshold", 0.10D, 0.0D, 0.9D);

            stage2WarmIgnoreThreshold = builder
                    .comment("Stage2 ignore cold-shift below this warm value.")
                    .translation(I18N_PREFIX + "stage2WarmIgnoreThreshold")
                    .defineInRange("stage2WarmIgnoreThreshold", 0.10D, -0.2D, 0.8D);

            stage2WarmFullThreshold = builder
                    .comment("Stage2 warm value where cold-shift reaches full gate.")
                    .translation(I18N_PREFIX + "stage2WarmFullThreshold")
                    .defineInRange("stage2WarmFullThreshold", 0.28D, -0.1D, 1.2D);

            stage2TorchCyanBoost = builder
                    .comment("Stage2 torch-like warm light cyanization boost.")
                    .translation(I18N_PREFIX + "stage2TorchCyanBoost")
                    .defineInRange("stage2TorchCyanBoost", 1.35D, 0.0D, 4.0D);

            stage2BreathStrength = builder
                    .comment("Stage2 focused block breathing strength multiplier.")
                    .translation(I18N_PREFIX + "stage2BreathStrength")
                    .defineInRange("stage2BreathStrength", 0.1D, 0.0D, 4.0D);

            stage2BreathAmplitude = builder
                    .comment("Stage2 focused block breathing screen distortion amplitude multiplier.")
                    .translation(I18N_PREFIX + "stage2BreathAmplitude")
                    .defineInRange("stage2BreathAmplitude", 0.1D, 0.0D, 12.0D);

            stage2BreathTriggerMs = builder
                    .comment("How long the player must stare at one block before stage2 breathing starts.")
                    .translation(I18N_PREFIX + "stage2BreathTriggerMs")
                    .defineInRange("stage2BreathTriggerMs", 5000, 0, 20000);

            stage2BreathRampMs = builder
                    .comment("How long stage2 breathing takes to ramp from 0 to full after trigger.")
                    .translation(I18N_PREFIX + "stage2BreathRampMs")
                    .defineInRange("stage2BreathRampMs", 2000, 1, 20000);

            stage2DebugBreathOverlay = builder
                    .comment("Show stage2 breathing focus debug overlay.")
                    .translation(I18N_PREFIX + "stage2DebugBreathOverlay")
                    .define("stage2DebugBreathOverlay", false);

            stage2DebugColorShiftMode = builder
                    .comment(
                            "Stage2 color shift debug mode: 0=off, 1=safeWarm mask, 2=coolAmount heatmap, 3=force shift, 4=danger mask.")
                    .translation(I18N_PREFIX + "stage2DebugColorShiftMode")
                    .defineInRange("stage2DebugColorShiftMode", 0, 0, 4);

            stage2DebugColorShiftBoost = builder
                    .comment("Stage2 debug multiplier for color-shift diagnostics (also used by force-shift mode).")
                    .translation(I18N_PREFIX + "stage2DebugColorShiftBoost")
                    .defineInRange("stage2DebugColorShiftBoost", 1.0D, 0.1D, 20.0D);

            stage2ShadowEnabled = builder
                    .comment("Enable stage2 shadow people rendering.")
                    .translation(I18N_PREFIX + "stage2ShadowEnabled")
                    .define("stage2ShadowEnabled", true);

            stage2ShadowForceShow = builder
                    .comment("Force stage2 shadow attempt every cycle for debugging.")
                    .translation(I18N_PREFIX + "stage2ShadowForceShow")
                    .define("stage2ShadowForceShow", false);

            stage2ShadowAttemptMinTicks = builder
                    .comment("Stage2 shadow attempt minimum interval in ticks.")
                    .translation(I18N_PREFIX + "stage2ShadowAttemptMinTicks")
                    .defineInRange("stage2ShadowAttemptMinTicks", 100, 5, 20 * 60);

            stage2ShadowAttemptMaxTicks = builder
                    .comment("Stage2 shadow attempt maximum interval in ticks.")
                    .translation(I18N_PREFIX + "stage2ShadowAttemptMaxTicks")
                    .defineInRange("stage2ShadowAttemptMaxTicks", 300, 5, 20 * 60);

            stage2ShadowSpawnChancePermille = builder
                    .comment("Stage2 shadow spawn chance per attempt (permille).")
                    .translation(I18N_PREFIX + "stage2ShadowSpawnChancePermille")
                    .defineInRange("stage2ShadowSpawnChancePermille", 300, 0, 1000);

            stage2ShadowMinLifetimeTicks = builder
                    .comment("Stage2 shadow minimum lifetime in ticks.")
                    .translation(I18N_PREFIX + "stage2ShadowMinLifetimeTicks")
                    .defineInRange("stage2ShadowMinLifetimeTicks", 28, 2, 20 * 60);

            stage2ShadowMaxLifetimeTicks = builder
                    .comment("Stage2 shadow maximum lifetime in ticks.")
                    .translation(I18N_PREFIX + "stage2ShadowMaxLifetimeTicks")
                    .defineInRange("stage2ShadowMaxLifetimeTicks", 54, 2, 20 * 60);

            stage2ShadowAlpha = builder
                    .comment("Stage2 shadow alpha.")
                    .translation(I18N_PREFIX + "stage2ShadowAlpha")
                    .defineInRange("stage2ShadowAlpha", 0.48D, 0.05D, 1.0D);

            stage2ShadowWidth = builder
                    .comment("Stage2 shadow width.")
                    .translation(I18N_PREFIX + "stage2ShadowWidth")
                    .defineInRange("stage2ShadowWidth", 0.55D, 0.1D, 5.0D);

            stage2ShadowHeight = builder
                    .comment("Stage2 shadow height.")
                    .translation(I18N_PREFIX + "stage2ShadowHeight")
                    .defineInRange("stage2ShadowHeight", 1.75D, 0.2D, 6.0D);

            stage2FootstepEnabled = builder
                    .comment("Enable stage2 phantom footsteps.")
                    .translation(I18N_PREFIX + "stage2FootstepEnabled")
                    .define("stage2FootstepEnabled", true);

            stage2FootstepMinIntervalMs = builder
                    .comment("Stage2 footstep minimum interval in ms.")
                    .translation(I18N_PREFIX + "stage2FootstepMinIntervalMs")
                    .defineInRange("stage2FootstepMinIntervalMs", 2000, 100, 120000);

            stage2FootstepMaxIntervalMs = builder
                    .comment("Stage2 footstep maximum interval in ms.")
                    .translation(I18N_PREFIX + "stage2FootstepMaxIntervalMs")
                    .defineInRange("stage2FootstepMaxIntervalMs", 4800, 100, 120000);

            stage2FootstepVolume = builder
                    .comment("Stage2 footstep base volume.")
                    .translation(I18N_PREFIX + "stage2FootstepVolume")
                    .defineInRange("stage2FootstepVolume", 0.10D, 0.0D, 2.0D);

            stage2SoundReplaceChancePermille = builder
                    .comment("Stage2 misplaced-sound replacement chance (permille).")
                    .translation(I18N_PREFIX + "stage2SoundReplaceChancePermille")
                    .defineInRange("stage2SoundReplaceChancePermille", 100, 0, 1000);

            stage2SoundReplaceVolume = builder
                    .comment("Stage2 misplaced-sound replacement volume multiplier at stage endpoint.")
                    .translation(I18N_PREFIX + "stage2SoundReplaceVolume")
                    .defineInRange("stage2SoundReplaceVolume", 1.0D, 0.0D, 3.0D);

            stage3VisualEnabled = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage3VisualEnabled")
                    .define("stage3VisualEnabled", true);

            stage3AberrationBasePx = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage3AberrationBasePx")
                    .defineInRange("stage3AberrationBasePx", 0.5D, 0.0D, 8.0D);

            stage3AberrationTurnScale = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage3AberrationTurnScale")
                    .defineInRange("stage3AberrationTurnScale", 14.0D, 0.0D, 64.0D);

            stage3AberrationDamageKickPx = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage3AberrationDamageKickPx")
                    .defineInRange("stage3AberrationDamageKickPx", 2.5D, 0.0D, 12.0D);

            stage3AberrationKickDecayPerTick = builder
                    .comment("Stage3 damage kick decay factor per tick.")
                    .translation(I18N_PREFIX + "stage3AberrationKickDecayPerTick")
                    .defineInRange("stage3AberrationKickDecayPerTick", 0.86D, 0.50D, 0.999D);

            stage3BlackTideBaseAlpha = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage3BlackTideBaseAlpha")
                    .defineInRange("stage3BlackTideBaseAlpha", 0.12D, 0.0D, 1.0D);

            stage3BlackTideDarkBoostAlpha = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage3BlackTideDarkBoostAlpha")
                    .defineInRange("stage3BlackTideDarkBoostAlpha", 0.22D, 0.0D, 1.0D);

            stage3BlackTideDarkLightThreshold = builder
                    .comment("Stage3 darkness threshold (light <= threshold gets dark boost).")
                    .translation(I18N_PREFIX + "stage3BlackTideDarkLightThreshold")
                    .defineInRange("stage3BlackTideDarkLightThreshold", 11, 0, 15);

            stage3BlackTideBreathSpeed = builder
                    .comment("Stage3 black tide breathing speed.")
                    .translation(I18N_PREFIX + "stage3BlackTideBreathSpeed")
                    .defineInRange("stage3BlackTideBreathSpeed", 1.0D, 0.0D, 8.0D);

            stage3ShadowEnabled = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage3ShadowEnabled")
                    .define("stage3ShadowEnabled", true);

            stage3ShadowAttemptMinTicks = builder
                    .comment("Stage3 shadow spawn attempt min interval.")
                    .translation(I18N_PREFIX + "stage3ShadowAttemptMinTicks")
                    .defineInRange("stage3ShadowAttemptMinTicks", 80, 5, 20 * 60);

            stage3ShadowAttemptMaxTicks = builder
                    .comment("Stage3 shadow spawn attempt max interval.")
                    .translation(I18N_PREFIX + "stage3ShadowAttemptMaxTicks")
                    .defineInRange("stage3ShadowAttemptMaxTicks", 180, 5, 20 * 60);

            stage3ShadowSpawnChancePermille = builder
                    .comment("Stage3 shadow spawn chance per attempt.")
                    .translation(I18N_PREFIX + "stage3ShadowSpawnChancePermille")
                    .defineInRange("stage3ShadowSpawnChancePermille", 350, 0, 1000);

            stage3ShadowTeleportChancePermille = builder
                    .comment("Stage3 shadow chance to teleport behind player when looked at.")
                    .translation(I18N_PREFIX + "stage3ShadowTeleportChancePermille")
                    .defineInRange("stage3ShadowTeleportChancePermille", 450, 0, 1000);

            stage3ShadowAlpha = builder
                    .comment("Stage3 shadow model alpha.")
                    .translation(I18N_PREFIX + "stage3ShadowAlpha")
                    .defineInRange("stage3ShadowAlpha", 0.62D, 0.05D, 1.0D);

            stage3ShadowDistanceMin = builder
                    .comment("Stage3 shadow min spawn distance.")
                    .translation(I18N_PREFIX + "stage3ShadowDistanceMin")
                    .defineInRange("stage3ShadowDistanceMin", 6.0D, 1.0D, 48.0D);

            stage3ShadowDistanceMax = builder
                    .comment("Stage3 shadow max spawn distance.")
                    .translation(I18N_PREFIX + "stage3ShadowDistanceMax")
                    .defineInRange("stage3ShadowDistanceMax", 11.0D, 1.0D, 64.0D);

            stage3ItemMimicEnabled = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage3ItemMimicEnabled")
                    .define("stage3ItemMimicEnabled", true);

            stage3ItemMimicDebugEnabled = builder
                    .comment("Show stage3 fake-item debug info and markers.")
                    .translation(I18N_PREFIX + "stage3ItemMimicDebugEnabled")
                    .define("stage3ItemMimicDebugEnabled", false);

            stage3ItemMimicMinIntervalTicks = builder
                    .comment("Stage3 fake item minimum spawn interval.")
                    .translation(I18N_PREFIX + "stage3ItemMimicMinIntervalTicks")
                    .defineInRange("stage3ItemMimicMinIntervalTicks", 12000, 200, 20 * 60 * 60);

            stage3ItemMimicMaxIntervalTicks = builder
                    .comment("Stage3 fake item maximum spawn interval.")
                    .translation(I18N_PREFIX + "stage3ItemMimicMaxIntervalTicks")
                    .defineInRange("stage3ItemMimicMaxIntervalTicks", 24000, 200, 20 * 60 * 60);

            stage3ItemMimicItemId = builder
                    .comment("Stage3 fake item id (minecraft namespace).")
                    .translation(I18N_PREFIX + "stage3ItemMimicItemId")
                    .define("stage3ItemMimicItemId", "minecraft:diamond");

            stage3ItemMimicPickupVolume = builder
                    .comment("Stage3 fake-item pickup sound volume multiplier at stage endpoint.")
                    .translation(I18N_PREFIX + "stage3ItemMimicPickupVolume")
                    .defineInRange("stage3ItemMimicPickupVolume", 1.0D, 0.0D, 3.0D);

            stage3AudioLagEnabled = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage3AudioLagEnabled")
                    .define("stage3AudioLagEnabled", true);

            stage3AudioLagMinDelayTicks = builder
                    .comment("Stage3 self-action sound delay min ticks.")
                    .translation(I18N_PREFIX + "stage3AudioLagMinDelayTicks")
                    .defineInRange("stage3AudioLagMinDelayTicks", 4, 1, 40);

            stage3AudioLagMaxDelayTicks = builder
                    .comment("Stage3 self-action sound delay max ticks.")
                    .translation(I18N_PREFIX + "stage3AudioLagMaxDelayTicks")
                    .defineInRange("stage3AudioLagMaxDelayTicks", 10, 1, 60);

            stage3AudioLagVolume = builder
                    .comment("Stage3 delayed self-action sound volume multiplier at stage endpoint.")
                    .translation(I18N_PREFIX + "stage3AudioLagVolume")
                    .defineInRange("stage3AudioLagVolume", 1.0D, 0.0D, 3.0D);

            stage3HeartbeatEnabled = builder
                    .comment("Enable stage3 heartbeat ambience.")
                    .translation(I18N_PREFIX + "stage3HeartbeatEnabled")
                    .define("stage3HeartbeatEnabled", true);

            stage3HeartbeatMinIntervalMs = builder
                    .comment("Stage3 heartbeat minimum interval (ms).")
                    .translation(I18N_PREFIX + "stage3HeartbeatMinIntervalMs")
                    .defineInRange("stage3HeartbeatMinIntervalMs", 850, 100, 120000);

            stage3HeartbeatMaxIntervalMs = builder
                    .comment("Stage3 heartbeat maximum interval (ms).")
                    .translation(I18N_PREFIX + "stage3HeartbeatMaxIntervalMs")
                    .defineInRange("stage3HeartbeatMaxIntervalMs", 2100, 100, 120000);

            stage3HeartbeatVolume = builder
                    .comment("Stage3 heartbeat base volume at stage endpoint.")
                    .translation(I18N_PREFIX + "stage3HeartbeatVolume")
                    .defineInRange("stage3HeartbeatVolume", 0.05D, 0.0D, 1.5D);

            stage3PhantomPainEnabled = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage3PhantomPainEnabled")
                    .define("stage3PhantomPainEnabled", true);

            stage3PhantomPainMinIntervalTicks = builder
                    .comment("Stage3 phantom pain min interval.")
                    .translation(I18N_PREFIX + "stage3PhantomPainMinIntervalTicks")
                    .defineInRange("stage3PhantomPainMinIntervalTicks", 320, 20, 20 * 60 * 10);

            stage3PhantomPainMaxIntervalTicks = builder
                    .comment("Stage3 phantom pain max interval.")
                    .translation(I18N_PREFIX + "stage3PhantomPainMaxIntervalTicks")
                    .defineInRange("stage3PhantomPainMaxIntervalTicks", 740, 20, 20 * 60 * 10);

            stage3PhantomPainVolume = builder
                    .comment("Stage3 phantom pain volume multiplier at stage endpoint.")
                    .translation(I18N_PREFIX + "stage3PhantomPainVolume")
                    .defineInRange("stage3PhantomPainVolume", 1.0D, 0.0D, 3.0D);

            stage3TooltipObfuscateChancePermille = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage3TooltipObfuscateChancePermille")
                    .defineInRange("stage3TooltipObfuscateChancePermille", 300, 0, 1000);

            stage3AimDriftIntervalTicks = builder
                    .comment("Stage3 mild aim-drift interval in ticks.")
                    .translation(I18N_PREFIX + "stage3AimDriftIntervalTicks")
                    .defineInRange("stage3AimDriftIntervalTicks", 18, 1, 200);

            stage3AimDriftYawStrength = builder
                    .comment("Stage3 mild aim-drift yaw nudge strength at stage endpoint.")
                    .translation(I18N_PREFIX + "stage3AimDriftYawStrength")
                    .defineInRange("stage3AimDriftYawStrength", 0.13D, 0.0D, 8.0D);

            stage3AimDriftPitchStrength = builder
                    .comment("Stage3 mild aim-drift pitch nudge strength at stage endpoint.")
                    .translation(I18N_PREFIX + "stage3AimDriftPitchStrength")
                    .defineInRange("stage3AimDriftPitchStrength", 0.08D, 0.0D, 8.0D);

            stage4VisualEnabled = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4VisualEnabled")
                    .define("stage4VisualEnabled", true);

            stage4GeometryBreakBase = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4GeometryBreakBase")
                    .defineInRange("stage4GeometryBreakBase", 0.35D, 0.0D, 2.0D);

            stage4MonoChancePermille = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4MonoChancePermille")
                    .defineInRange("stage4MonoChancePermille", 300, 0, 1000);

            stage4MonoMinIntervalMs = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4MonoMinIntervalMs")
                    .defineInRange("stage4MonoMinIntervalMs", 1400, 100, 30000);

            stage4MonoMaxIntervalMs = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4MonoMaxIntervalMs")
                    .defineInRange("stage4MonoMaxIntervalMs", 3600, 100, 30000);

            stage4MonoMinDurationMs = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4MonoMinDurationMs")
                    .defineInRange("stage4MonoMinDurationMs", 280, 50, 30000);

            stage4MonoMaxDurationMs = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4MonoMaxDurationMs")
                    .defineInRange("stage4MonoMaxDurationMs", 1180, 50, 30000);

            stage4SnowStrengthMin = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4SnowStrengthMin")
                    .defineInRange("stage4SnowStrengthMin", 0.60D, 0.0D, 2.0D);

            stage4SnowStrengthMax = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4SnowStrengthMax")
                    .defineInRange("stage4SnowStrengthMax", 1.0D, 0.0D, 2.0D);

            stage4IntentDriftEnabled = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4IntentDriftEnabled")
                    .define("stage4IntentDriftEnabled", true);

            stage4IntentDriftChancePermille = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4IntentDriftChancePermille")
                    .defineInRange("stage4IntentDriftChancePermille", 200, 0, 1000);

            stage4IntentDriftCooldownMinTicks = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4IntentDriftCooldownMinTicks")
                    .defineInRange("stage4IntentDriftCooldownMinTicks", 14, 1, 1200);

            stage4IntentDriftCooldownMaxTicks = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4IntentDriftCooldownMaxTicks")
                    .defineInRange("stage4IntentDriftCooldownMaxTicks", 33, 1, 1200);

            stage4AttackJamEnabled = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4AttackJamEnabled")
                    .define("stage4AttackJamEnabled", true);

            stage4AttackJamChancePermille = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4AttackJamChancePermille")
                    .defineInRange("stage4AttackJamChancePermille", 240, 0, 1000);

            stage4AttackJamCooldownMinTicks = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4AttackJamCooldownMinTicks")
                    .defineInRange("stage4AttackJamCooldownMinTicks", 12, 1, 1200);

            stage4AttackJamCooldownMaxTicks = builder
                    .comment("Witch effect option.")
                    .translation(I18N_PREFIX + "stage4AttackJamCooldownMaxTicks")
                    .defineInRange("stage4AttackJamCooldownMaxTicks", 31, 1, 1200);


            stage5ClearMonoEnabled = builder
                    .comment("Enable stage5 clear-mono visual pulse.")
                    .translation(I18N_PREFIX + "stage5ClearMonoEnabled")
                    .define("stage5ClearMonoEnabled", true);

            stage5MonoMinIntervalMs = builder
                    .comment("Stage5 clear-mono pulse minimum interval (ms).")
                    .translation(I18N_PREFIX + "stage5MonoMinIntervalMs")
                    .defineInRange("stage5MonoMinIntervalMs", 4200, 100, 30000);

            stage5MonoMaxIntervalMs = builder
                    .comment("Stage5 clear-mono pulse maximum interval (ms).")
                    .translation(I18N_PREFIX + "stage5MonoMaxIntervalMs")
                    .defineInRange("stage5MonoMaxIntervalMs", 7600, 100, 30000);

            stage5MonoMinDurationMs = builder
                    .comment("Stage5 clear-mono pulse minimum duration (ms).")
                    .translation(I18N_PREFIX + "stage5MonoMinDurationMs")
                    .defineInRange("stage5MonoMinDurationMs", 900, 50, 30000);

            stage5MonoMaxDurationMs = builder
                    .comment("Stage5 clear-mono pulse maximum duration (ms).")
                    .translation(I18N_PREFIX + "stage5MonoMaxDurationMs")
                    .defineInRange("stage5MonoMaxDurationMs", 1500, 50, 30000);

            stage5MonoBaseBlend = builder
                    .comment("Stage5 clear-mono base blend.")
                    .translation(I18N_PREFIX + "stage5MonoBaseBlend")
                    .defineInRange("stage5MonoBaseBlend", 0.48D, 0.0D, 1.0D);

            stage5MonoPulseBlend = builder
                    .comment("Stage5 clear-mono pulse blend bonus.")
                    .translation(I18N_PREFIX + "stage5MonoPulseBlend")
                    .defineInRange("stage5MonoPulseBlend", 0.14D, 0.0D, 1.0D);

            stage5PresenceHighlightEnabled = builder
                    .comment("Enable stage5 highlighting of other players.")
                    .translation(I18N_PREFIX + "stage5PresenceHighlightEnabled")
                    .define("stage5PresenceHighlightEnabled", true);

            builder.pop();
        }
    }
}

