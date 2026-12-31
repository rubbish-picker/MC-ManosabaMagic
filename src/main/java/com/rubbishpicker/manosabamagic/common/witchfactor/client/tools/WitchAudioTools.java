package com.rubbishpicker.manosabamagic.common.witchfactor.client.tools;

import java.util.ArrayDeque;
import java.util.Deque;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.witchfactor.client.WitchEffectTuning;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.util.Mth;
import net.minecraft.world.level.block.SoundType;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.neoforge.client.event.sound.PlaySoundEvent;

public final class WitchAudioTools {
    private static boolean replacingLocalSound = false;
    private static boolean replayingQueuedSound = false;
    private static final Deque<DelayedSound> DELAYED_PLAYER_SOUNDS = new ArrayDeque<>();

    private static long nextWhisperAtMs = 0L;
    private static long nextFootstepHallucinationAtMs = 0L;
    private static long nextEarRingingAtMs = 0L;
    private static long nextHeartbeatAtMs = 0L;
    private static long nextPhantomPainAtMs = 0L;

    private WitchAudioTools() {
    }

    public static void tickFootstepHallucination(
            Minecraft mc,
            LocalPlayer player,
            long nowMs) {
        if (mc.level == null || !WitchEffectTuning.isMasterEnabled() || !WitchEffectTuning.isStageEnabled(2)) {
            return;
        }
        float stage2Scale = WitchEffectTuning.stageProgress(2);
        if (nowMs >= nextFootstepHallucinationAtMs) {
            if (Config.WITCH_CLIENT.stage2FootstepEnabled.get()) {
                playHallucinatedFootstep(mc, player, stage2Scale);
            }
            int minMs = Config.WITCH_CLIENT.stage2FootstepMinIntervalMs.get();
            int maxMs = Math.max(minMs, Config.WITCH_CLIENT.stage2FootstepMaxIntervalMs.get());
            nextFootstepHallucinationAtMs = nowMs + sampleScaledIntervalMs(mc, minMs, maxMs, stage2Scale);
        }
    }

    public static void tickDistressAmbience(
            Minecraft mc,
            LocalPlayer player,
            long nowMs) {
        if (mc.level == null || !WitchEffectTuning.isMasterEnabled() || !WitchEffectTuning.isStageEnabled(3)) {
            return;
        }
        float stage3Scale = WitchEffectTuning.stageProgress(3);
        if (stage3Scale <= 0.0f) {
            return;
        }

        if (nowMs >= nextWhisperAtMs) {
            playWhisper(mc, player, stage3Scale);
            nextWhisperAtMs = nowMs + sampleScaledIntervalMs(mc, 1400, 2600, stage3Scale);
        }

        if (nowMs >= nextEarRingingAtMs) {
            playEarRinging(mc, player, stage3Scale);
            nextEarRingingAtMs = nowMs + sampleScaledIntervalMs(mc, 2200, 5200, stage3Scale);
        }

        if (Config.WITCH_CLIENT.stage3HeartbeatEnabled.get() && nowMs >= nextHeartbeatAtMs) {
            playHeartbeat(mc, player, stage3Scale);
            int minMs = Math.max(100, Config.WITCH_CLIENT.stage3HeartbeatMinIntervalMs.get());
            int maxMs = Math.max(minMs, Config.WITCH_CLIENT.stage3HeartbeatMaxIntervalMs.get());
            nextHeartbeatAtMs = nowMs + sampleScaledIntervalMs(mc, minMs, maxMs, stage3Scale);
        }

        if (Config.WITCH_CLIENT.stage3PhantomPainEnabled.get() && nowMs >= nextPhantomPainAtMs) {
            playPhantomPain(mc, player, stage3Scale);
            int minTicks = Math.max(1, Config.WITCH_CLIENT.stage3PhantomPainMinIntervalTicks.get());
            int maxTicks = Math.max(minTicks, Config.WITCH_CLIENT.stage3PhantomPainMaxIntervalTicks.get());
            int delayTicks = sampleScaledIntervalTicks(mc, minTicks, maxTicks, stage3Scale);
            nextPhantomPainAtMs = nowMs + delayTicks * 50L;
        }
    }

    public static boolean queuePlayerSoundEcho(PlaySoundEvent event, Minecraft mc) {
        if (replacingLocalSound || event.getSound() == null || mc.level == null || mc.player == null) {
            return false;
        }
        if (replayingQueuedSound
                || !Config.WITCH_CLIENT.stage3AudioLagEnabled.get()
                || event.getSound().getSource() != SoundSource.PLAYERS) {
            return false;
        }
        float stage3Scale = WitchEffectTuning.stageProgress(3);
        if (stage3Scale <= 0.0f || mc.level.random.nextFloat() > stage3Scale) {
            return false;
        }
        float lagVolumeScale = Mth.clamp(
                Config.WITCH_CLIENT.stage3AudioLagVolume.get().floatValue(),
                0.0f,
                3.0f) * stage3Scale;
        if (lagVolumeScale <= 0.0f) {
            return false;
        }
        int minDelay = Math.max(1, Config.WITCH_CLIENT.stage3AudioLagMinDelayTicks.get());
        int maxDelay = Math.max(minDelay, Config.WITCH_CLIENT.stage3AudioLagMaxDelayTicks.get());
        long delayTicks = sampleScaledValueTicks(mc, minDelay, maxDelay, stage3Scale);
        DELAYED_PLAYER_SOUNDS.addLast(new DelayedSound(
                event.getSound().getLocation(),
                event.getSound().getX(),
                event.getSound().getY(),
                event.getSound().getZ(),
                event.getSound().getSource(),
                safeVolume(event.getSound()) * lagVolumeScale,
                safePitch(event.getSound()),
                mc.level.getGameTime() + delayTicks));
        event.setSound(null);
        return true;
    }

    public static void replaceNearbySound(PlaySoundEvent event, Minecraft mc) {
        if (replacingLocalSound || event.getSound() == null || mc.level == null || mc.player == null) {
            return;
        }
        float stage2Scale = WitchEffectTuning.stageProgress(2);
        float replaceChance = (Config.WITCH_CLIENT.stage2SoundReplaceChancePermille.get() / 1000.0f)
                * stage2Scale;
        if (mc.level.random.nextFloat() >= replaceChance) {
            return;
        }
        float replaceVolumeScale = Mth.clamp(
                Config.WITCH_CLIENT.stage2SoundReplaceVolume.get().floatValue(),
                0.0f,
                3.0f) * stage2Scale;
        if (replaceVolumeScale <= 0.0f) {
            return;
        }
        String id = event.getSound().getLocation().toString();
        if (id.contains("chest.open")) {
            event.setSound(null);
            playLocalReplacement(mc, SoundEvents.GHAST_WARN, 0.1f * replaceVolumeScale, 0.5f);
        } else if (id.contains("eat")) {
            event.setSound(null);
            playLocalReplacement(mc, SoundEvents.SLIME_SQUISH, 0.5f * replaceVolumeScale, 0.9f);
        } else if (id.contains("villager")) {
            event.setSound(null);
            playLocalReplacement(mc, SoundEvents.VEX_CHARGE, 0.2f * replaceVolumeScale, 1.0f);
        }
    }

    public static void flushQueuedPlayerSounds(Minecraft mc, long gameTick) {
        if (mc.level == null || DELAYED_PLAYER_SOUNDS.isEmpty()) {
            return;
        }
        while (!DELAYED_PLAYER_SOUNDS.isEmpty() && DELAYED_PLAYER_SOUNDS.peekFirst().playAtTick <= gameTick) {
            DelayedSound delayed = DELAYED_PLAYER_SOUNDS.pollFirst();
            if (delayed == null) {
                continue;
            }
            SoundEvent sound = BuiltInRegistries.SOUND_EVENT.getOptional(delayed.soundId).orElse(null);
            if (sound == null) {
                continue;
            }
            replayingQueuedSound = true;
            try {
                mc.level.playLocalSound(
                        delayed.x,
                        delayed.y,
                        delayed.z,
                        sound,
                        delayed.source,
                        delayed.volume,
                        delayed.pitch,
                        false);
            } finally {
                replayingQueuedSound = false;
            }
        }
    }

    public static void clearQueuedPlayerSounds() {
        DELAYED_PLAYER_SOUNDS.clear();
    }

    public static void resetSoundState() {
        DELAYED_PLAYER_SOUNDS.clear();
        replacingLocalSound = false;
        replayingQueuedSound = false;
    }

    private static void playWhisper(Minecraft mc, LocalPlayer player, float severity) {
        float volume = 0.04f * severity;
        float pitch = 0.66f + player.getRandom().nextFloat() * 0.18f;
        mc.level.playLocalSound(
                player.getX(),
                player.getY(),
                player.getZ(),
                SoundEvents.AMBIENT_SOUL_SAND_VALLEY_MOOD.value(),
                SoundSource.AMBIENT,
                volume,
                pitch,
                false);
    }

    private static void playHallucinatedFootstep(Minecraft mc, LocalPlayer player, float severity) {
        double theta = player.getRandom().nextDouble() * Math.PI * 2.0;
        double radius = 2.8 + player.getRandom().nextDouble() * 3.0;
        float volume = Config.WITCH_CLIENT.stage2FootstepVolume.get().floatValue() * severity;
        BlockPos below = BlockPos.containing(player.getX(), player.getY() - 0.2, player.getZ());
        BlockState state = mc.level.getBlockState(below);
        SoundType type = state.getSoundType(mc.level, below, player);
        SoundEvent step = type.getStepSound();
        if (step == null) {
            step = SoundEvents.STONE_STEP;
        }
        mc.level.playLocalSound(
                player.getX() + Math.cos(theta) * radius,
                player.getY(),
                player.getZ() + Math.sin(theta) * radius,
                step,
                SoundSource.AMBIENT,
                volume,
                0.85f + player.getRandom().nextFloat() * 0.2f,
                false);
    }

    private static void playEarRinging(Minecraft mc, LocalPlayer player, float severity) {
        float volume = Mth.clamp((0.05f + 0.04f * severity) * severity, 0.0f, 0.20f);
        float pitch = 1.55f + player.getRandom().nextFloat() * 0.2f;
        mc.level.playLocalSound(
                player.getX(),
                player.getY(),
                player.getZ(),
                SoundEvents.NOTE_BLOCK_HAT.value(),
                SoundSource.AMBIENT,
                volume,
                pitch,
                false);
    }

    private static void playHeartbeat(Minecraft mc, LocalPlayer player, float severity) {
        float volume = Mth.clamp(Config.WITCH_CLIENT.stage3HeartbeatVolume.get().floatValue(), 0.0f, 1.5f) * severity;
        float pitch = Mth.clamp(0.72f + severity * 0.18f, 0.65f, 1.2f);
        mc.level.playLocalSound(
                player.getX(),
                player.getY(),
                player.getZ(),
                SoundEvents.WARDEN_HEARTBEAT,
                SoundSource.AMBIENT,
                volume,
                pitch,
                false);
    }

    private static void playPhantomPain(Minecraft mc, LocalPlayer player, float severity) {
        float volumeScale = Mth.clamp(Config.WITCH_CLIENT.stage3PhantomPainVolume.get().floatValue(), 0.0f, 3.0f) * severity;
        if (player.getRandom().nextBoolean()) {
            mc.level.playLocalSound(
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    SoundEvents.PLAYER_HURT,
                    SoundSource.AMBIENT,
                    0.55f * volumeScale,
                    0.85f + player.getRandom().nextFloat() * 0.25f,
                    false);
        } else {
            mc.level.playLocalSound(
                    player.getX(),
                    player.getY(),
                    player.getZ(),
                    SoundEvents.ARMOR_EQUIP_CHAIN.value(),
                    SoundSource.AMBIENT,
                    0.50f * volumeScale,
                    0.70f + player.getRandom().nextFloat() * 0.12f,
                    false);
        }
    }

    private static void playLocalReplacement(Minecraft mc, SoundEvent sound, float volume, float pitch) {
        replacingLocalSound = true;
        try {
            mc.level.playLocalSound(
                    mc.player.getX(),
                    mc.player.getY(),
                    mc.player.getZ(),
                    sound,
                    SoundSource.AMBIENT,
                    volume,
                    pitch,
                    false);
        } finally {
            replacingLocalSound = false;
        }
    }

    private static float safeVolume(net.minecraft.client.resources.sounds.SoundInstance sound) {
        try {
            return sound.getVolume();
        } catch (Throwable ignored) {
            return 1.0f;
        }
    }

    private static int sampleScaledIntervalTicks(Minecraft mc, int minTicks, int maxTicks, float severity) {
        int base = sampleInterval(minTicks, maxTicks, mc.level.random.nextInt());
        float inv = 1.0f / Mth.clamp(severity, 0.10f, 1.0f);
        return Math.max(1, Math.round(base * inv));
    }

    private static int sampleScaledValueTicks(Minecraft mc, int minTicks, int maxTicks, float severity) {
        int base = sampleInterval(minTicks, maxTicks, mc.level.random.nextInt());
        return Math.max(1, Math.round(base * Mth.clamp(severity, 0.0f, 1.0f)));
    }

    private static long sampleScaledIntervalMs(Minecraft mc, int minMs, int maxMs, float severity) {
        int base = sampleInterval(minMs, maxMs, mc.level.random.nextInt());
        float inv = 1.0f / Mth.clamp(severity, 0.10f, 1.0f);
        return Math.max(1L, Math.round(base * inv));
    }

    private static int sampleInterval(int minValue, int maxValue, int randomSeed) {
        int min = Math.max(1, minValue);
        int max = Math.max(min, maxValue);
        int delta = max - min + 1;
        if (delta <= 1) {
            return min;
        }
        int pick = Math.floorMod(randomSeed, delta);
        return min + pick;
    }

    private static float safePitch(net.minecraft.client.resources.sounds.SoundInstance sound) {
        try {
            return sound.getPitch();
        } catch (Throwable ignored) {
            return 1.0f;
        }
    }

    private record DelayedSound(
            ResourceLocation soundId,
            double x,
            double y,
            double z,
            SoundSource source,
            float volume,
            float pitch,
            long playAtTick) {
    }
}

