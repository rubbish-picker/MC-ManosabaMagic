package com.rubbishpicker.manosabamagic.common.witchfactor;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.witchfactor.network.payload.WitchFactorSyncPayload;

import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.GameType;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvent;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.server.ServerStartedEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class WitchFactorInfectionService {
    private static final Map<UUID, Integer> LAST_STAGE = new HashMap<>();
    private static final Map<UUID, Integer> LAST_SCORE = new HashMap<>();
    private static final Map<UUID, Long> LAST_SYNC_TICK = new HashMap<>();
    private static final Map<UUID, Long> CRITICAL_START_TICK = new HashMap<>();
    private static final Map<UUID, CriticalOverride> FORCED_CRITICAL = new HashMap<>();
    private static final Set<UUID> PENDING_SPECTATOR = new HashSet<>();
    private static int tickCounter = 0;

    private WitchFactorInfectionService() {
    }

    @SubscribeEvent
    public static void onServerStarted(ServerStartedEvent event) {
        WitchFactorScoreboard.ensureObjective(event.getServer());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        tickCounter++;
        if (tickCounter % 2 != 0) {
            return;
        }

        WitchFactorScoreboard.ensureObjective(event.getServer());

        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                handlePlayer(level, player);
            }
        }
    }

    private static void handlePlayer(ServerLevel level, ServerPlayer player) {
        int score = WitchFactorScoreboard.getScore(player);
        int stage = WitchFactorScoreboard.getStageByScore(score);
        long gameTick = level.getGameTime();
        UUID id = player.getUUID();

        int oldStage = LAST_STAGE.getOrDefault(id, 0);
        int oldScore = LAST_SCORE.getOrDefault(id, -1);
        boolean stageChanged = stage != oldStage;
        boolean scoreChanged = score != oldScore;
        CriticalState criticalState = tickCriticalCountdown(player, score, stage, gameTick);
        score = criticalState.score();
        stage = criticalState.stage();
        scoreChanged = scoreChanged || score != oldScore;
        stageChanged = stageChanged || stage != oldStage;

        if (stageChanged) {
            if (stage > oldStage && Config.WITCH_SERVER.stageUpHeartbeatEnabled.get()) {
                level.playSound(
                        null,
                        player.blockPosition(),
                        resolveStageUpHeartbeatSound(),
                        SoundSource.PLAYERS,
                        Config.WITCH_SERVER.stageUpHeartbeatVolume.get().floatValue(),
                        Config.WITCH_SERVER.stageUpHeartbeatPitch.get().floatValue());
            }
        }

        if (scoreChanged || stageChanged || shouldKeepAliveSync(player)) {
            syncPlayer(player, score, stage, stageChanged, criticalState.remainingTicks(), criticalState.totalTicks(),
                    criticalState.overlayTicks());
        }

        LAST_STAGE.put(id, stage);
        LAST_SCORE.put(id, score);
    }

    private static boolean shouldKeepAliveSync(ServerPlayer player) {
        long nowTick = player.serverLevel().getGameTime();
        long last = LAST_SYNC_TICK.getOrDefault(player.getUUID(), -100L);
        return (nowTick - last) >= 20L;
    }

    private static void syncPlayer(
            ServerPlayer player,
            int score,
            int stage,
            boolean stageChanged,
            int remainingTicks,
            int totalTicks,
            int overlayTicks) {
        int seed = player.getUUID().hashCode() ^ ((int) player.serverLevel().getGameTime());
        PacketDistributor.sendToPlayer(
                player,
                new WitchFactorSyncPayload(score, stage, seed, stageChanged, remainingTicks, totalTicks, overlayTicks));
        LAST_SYNC_TICK.put(player.getUUID(), player.serverLevel().getGameTime());
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CriticalState criticalState = getCriticalState(player, WitchFactorScoreboard.getScore(player));
            syncPlayer(player, WitchFactorScoreboard.getScore(player), WitchFactorScoreboard.getStage(player), false,
                    criticalState.remainingTicks(), criticalState.totalTicks(), criticalState.overlayTicks());
        }
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            FORCED_CRITICAL.remove(player.getUUID());
            CRITICAL_START_TICK.remove(player.getUUID());
            if (Config.WITCH_SERVER.criticalDeathSetSpectator.get() && PENDING_SPECTATOR.remove(player.getUUID())) {
                player.setGameMode(GameType.SPECTATOR);
            } else {
                PENDING_SPECTATOR.remove(player.getUUID());
            }
            CriticalState criticalState = getCriticalState(player, WitchFactorScoreboard.getScore(player));
            syncPlayer(player, WitchFactorScoreboard.getScore(player), WitchFactorScoreboard.getStage(player), false,
                    criticalState.remainingTicks(), criticalState.totalTicks(), criticalState.overlayTicks());
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            CriticalState criticalState = getCriticalState(player, WitchFactorScoreboard.getScore(player));
            syncPlayer(player, WitchFactorScoreboard.getScore(player), WitchFactorScoreboard.getStage(player), false,
                    criticalState.remainingTicks(), criticalState.totalTicks(), criticalState.overlayTicks());
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        LAST_STAGE.remove(id);
        LAST_SCORE.remove(id);
        LAST_SYNC_TICK.remove(id);
        CRITICAL_START_TICK.remove(id);
        FORCED_CRITICAL.remove(id);
        PENDING_SPECTATOR.remove(id);
    }

    private static CriticalState tickCriticalCountdown(ServerPlayer player, int score, int stage, long gameTick) {
        UUID id = player.getUUID();
        CriticalOverride forced = FORCED_CRITICAL.get(id);
        if (forced != null) {
            if (score < WitchFactorScoreboard.MAX_SCORE || stage < 5) {
                score = WitchFactorScoreboard.setScore(player, WitchFactorScoreboard.MAX_SCORE);
                stage = WitchFactorScoreboard.getStageByScore(score);
            }
            int elapsedTicks = (int) Math.max(0L, gameTick - forced.startedTick());
            int remainingTicks = Math.max(0, forced.totalTicks() - elapsedTicks);
            if (remainingTicks == 0) {
                FORCED_CRITICAL.remove(id);
                CRITICAL_START_TICK.remove(id);
                WitchFactorScoreboard.setScore(player, 0);
                player.kill();
                if (Config.WITCH_SERVER.criticalDeathSetSpectator.get()) {
                    PENDING_SPECTATOR.add(id);
                } else {
                    PENDING_SPECTATOR.remove(id);
                }
                return new CriticalState(0, 0, 0, forced.totalTicks(), forced.overlayTicks());
            }
            return new CriticalState(score, stage, remainingTicks, forced.totalTicks(), forced.overlayTicks());
        }

        int totalTicks = Math.max(20, Config.WITCH_SERVER.criticalDeathCountdownTicks.get());
        int overlayTicks = Math.min(totalTicks, Math.max(20, Config.WITCH_SERVER.criticalFinalOverlayTicks.get()));
        if (score < WitchFactorScoreboard.MAX_SCORE || stage < 5) {
            CRITICAL_START_TICK.remove(id);
            return new CriticalState(score, stage, 0, totalTicks, overlayTicks);
        }

        long startedTick = CRITICAL_START_TICK.computeIfAbsent(id, unused -> gameTick);
        int elapsedTicks = (int) Math.max(0L, gameTick - startedTick);
        int remainingTicks = Math.max(0, totalTicks - elapsedTicks);
        if (remainingTicks == 0) {
            WitchFactorScoreboard.setScore(player, 0);
            player.kill();
            if (Config.WITCH_SERVER.criticalDeathSetSpectator.get()) {
                PENDING_SPECTATOR.add(id);
            } else {
                PENDING_SPECTATOR.remove(id);
            }
            CRITICAL_START_TICK.remove(id);
            return new CriticalState(0, 0, 0, totalTicks, overlayTicks);
        }
        return new CriticalState(score, stage, remainingTicks, totalTicks, overlayTicks);
    }

    private static CriticalState getCriticalState(ServerPlayer player, int score) {
        int stage = WitchFactorScoreboard.getStageByScore(score);
        long gameTick = player.serverLevel().getGameTime();
        return tickCriticalCountdown(player, score, stage, gameTick);
    }

    private static SoundEvent resolveStageUpHeartbeatSound() {
        String soundIdRaw = Config.WITCH_SERVER.stageUpHeartbeatSoundId.get();
        if (soundIdRaw == null || soundIdRaw.isBlank()) {
            return SoundEvents.WARDEN_HEARTBEAT;
        }
        ResourceLocation id = ResourceLocation.tryParse(soundIdRaw.trim());
        if (id == null) {
            return SoundEvents.WARDEN_HEARTBEAT;
        }
        return BuiltInRegistries.SOUND_EVENT.getOptional(id).orElse(SoundEvents.WARDEN_HEARTBEAT);
    }

    public static void startForcedCriticalCountdown(ServerPlayer player, int totalTicks, int overlayTicks) {
        int clampedTotalTicks = Math.max(20, totalTicks);
        int clampedOverlayTicks = Math.min(clampedTotalTicks, Math.max(20, overlayTicks));
        long gameTick = player.serverLevel().getGameTime();
        UUID id = player.getUUID();
        int oldScore = WitchFactorScoreboard.getScore(player);
        int oldStage = WitchFactorScoreboard.getStageByScore(oldScore);
        int score = WitchFactorScoreboard.setScore(player, WitchFactorScoreboard.MAX_SCORE);
        int stage = WitchFactorScoreboard.getStageByScore(score);

        FORCED_CRITICAL.put(id, new CriticalOverride(gameTick, clampedTotalTicks, clampedOverlayTicks));
        CRITICAL_START_TICK.remove(id);
        boolean stageChanged = stage != oldStage;
        syncPlayer(
                player,
                score,
                stage,
                stageChanged,
                clampedTotalTicks,
                clampedTotalTicks,
                clampedOverlayTicks);
    }

    private record CriticalState(int score, int stage, int remainingTicks, int totalTicks, int overlayTicks) {
    }

    private record CriticalOverride(long startedTick, int totalTicks, int overlayTicks) {
    }
}
