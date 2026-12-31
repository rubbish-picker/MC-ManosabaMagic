package com.rubbishpicker.manosabamagic.ema;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorInfectionService;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.ema.network.payload.EmaKillerPaintPayload;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class EmaDeathStareService {
    public static final int LOCK_TICKS = 10;

    private EmaDeathStareService() {
    }

    private static class StareData {
        ServerPlayer attacker;
        ServerPlayer victim;
        int ticksStaring;
        boolean locked;
        int startWitchScore;
        int ticksToCritical;
        int totalTicksToDeath;
        boolean criticalTriggered;
        static final int FINAL_OVERLAY_TICKS = 100;

        StareData(ServerPlayer attacker, ServerPlayer victim) {
            this.attacker = attacker;
            this.victim = victim;
            this.ticksStaring = 0;
            this.locked = false;
            this.startWitchScore = WitchFactorScoreboard.getScore(victim);
            this.ticksToCritical = Math.max(0, WitchFactorScoreboard.MAX_SCORE - this.startWitchScore);
            this.totalTicksToDeath = Math.max(1, this.ticksToCritical + FINAL_OVERLAY_TICKS);
            this.criticalTriggered = false;
        }
    }

    private static final Map<UUID, StareData> activeStares = new HashMap<>();

    public static void clearState(ServerPlayer attacker) {
        if (attacker == null) {
            return;
        }
        Iterator<Map.Entry<UUID, StareData>> iterator = activeStares.entrySet().iterator();
        while (iterator.hasNext()) {
            StareData data = iterator.next().getValue();
            if (data.attacker.getUUID().equals(attacker.getUUID())) {
                sendPaintClear(attacker);
                iterator.remove();
            }
        }
    }

    public static void startStaring(ServerPlayer attacker, ServerPlayer victim) {
        if (!GenericRegistryTag.isEligible(attacker, "ema") || WitchFactorScoreboard.getStage(attacker) < 5) {
            return;
        }
        UUID victimId = victim.getUUID();

        StareData existing = activeStares.get(victimId);
        if (existing != null) {
            if (existing.locked) {
                return;
            }
            if (existing.attacker.getUUID().equals(attacker.getUUID())) {
                return;
            }
            sendPaintClear(existing.attacker);
            activeStares.remove(victimId);
        }

        activeStares.put(victimId, new StareData(attacker, victim));
        ManosabaMagic.LOGGER.debug("Ema {} started staring at {}", attacker.getName().getString(),
                victim.getName().getString());
    }

    public static void stopStaring(ServerPlayer attacker) {
        Iterator<Map.Entry<UUID, StareData>> iterator = activeStares.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, StareData> entry = iterator.next();
            StareData data = entry.getValue();
            if (data.attacker.getUUID().equals(attacker.getUUID()) && !data.locked) {
                sendPaintClear(data.attacker);
                iterator.remove();
                ManosabaMagic.LOGGER.debug("Ema {} stopped staring (not locked)", attacker.getName().getString());
            }
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (activeStares.isEmpty()) {
            return;
        }

        Iterator<Map.Entry<UUID, StareData>> iterator = activeStares.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, StareData> entry = iterator.next();
            StareData data = entry.getValue();

            if (data.attacker.isRemoved() || data.attacker.isDeadOrDying()
                    || !GenericRegistryTag.isEligible(data.attacker, "ema")) {
                sendPaintClear(data.attacker);
                iterator.remove();
                continue;
            }
            if (data.victim.isRemoved() || data.victim.isDeadOrDying()) {
                sendPaintClear(data.attacker);
                iterator.remove();
                continue;
            }

            data.ticksStaring++;

            if (!data.locked && data.ticksStaring >= LOCK_TICKS) {
                data.locked = true;
                ManosabaMagic.LOGGER.debug("Ema {} locked target {}",
                        data.attacker.getName().getString(),
                        data.victim.getName().getString());
            }

            int targetScore = Math.min(
                    WitchFactorScoreboard.MAX_SCORE,
                    data.startWitchScore + data.ticksStaring);
            int currentScore = WitchFactorScoreboard.getScore(data.victim);
            if (targetScore > currentScore) {
                WitchFactorScoreboard.setScore(data.victim, targetScore);
            }

            if (!data.criticalTriggered && data.ticksStaring >= data.ticksToCritical) {
                WitchFactorInfectionService.startForcedCriticalCountdown(
                        data.victim,
                        StareData.FINAL_OVERLAY_TICKS,
                        StareData.FINAL_OVERLAY_TICKS);
                data.criticalTriggered = true;
                ManosabaMagic.LOGGER.debug("Ema {} forced {} into witch critical state",
                        data.attacker.getName().getString(),
                        data.victim.getName().getString());
            }

            float progress = Math.min(1.0f, data.ticksStaring / (float) data.totalTicksToDeath);
            sendPaintProgress(data.attacker, data.victim.getUUID(), progress);

            if (data.ticksStaring >= data.totalTicksToDeath) {
                sendPaintClear(data.attacker);
                iterator.remove();
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID playerId = event.getEntity().getUUID();

        Iterator<Map.Entry<UUID, StareData>> iterator = activeStares.entrySet().iterator();
        while (iterator.hasNext()) {
            StareData data = iterator.next().getValue();
            if (data.victim.getUUID().equals(playerId)) {
                sendPaintClear(data.attacker);
                iterator.remove();
                continue;
            }
            if (data.attacker.getUUID().equals(playerId)) {
                iterator.remove();
            }
        }
    }

    private static void sendPaintProgress(ServerPlayer attacker, UUID targetId, float progress) {
        if (attacker != null && !attacker.isRemoved()) {
            PacketDistributor.sendToPlayer(attacker, new EmaKillerPaintPayload(targetId, progress, true));
        }
    }

    private static void sendPaintClear(ServerPlayer attacker) {
        if (attacker != null && !attacker.isRemoved()) {
            PacketDistributor.sendToPlayer(attacker,
                    new EmaKillerPaintPayload(new UUID(0L, 0L), 0.0f, false));
        }
    }
}