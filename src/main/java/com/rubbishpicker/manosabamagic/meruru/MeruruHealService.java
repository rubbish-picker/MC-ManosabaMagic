package com.rubbishpicker.manosabamagic.meruru;

import java.util.ArrayList;
import java.util.Collection;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;

import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectCategory;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class MeruruHealService {
    private MeruruHealService() {
    }

    private static final class AoeState {
        long startTick;
        long lastHealTick;

        AoeState(long tick) {
            this.startTick = tick;
            this.lastHealTick = tick - Config.MERURU_SERVER.aoeHealIntervalTicks.get();
        }
    }

    private static final Map<UUID, AoeState> ACTIVE_AOE = new HashMap<>();
    private static final Map<UUID, Long> SINGLE_COOLDOWN_END_TICKS = new HashMap<>();
    private static final Map<UUID, Long> AOE_COOLDOWN_END_TICKS = new HashMap<>();

    public static void clearState(Player player) {
        if (player != null) {
            ACTIVE_AOE.remove(player.getUUID());
            SINGLE_COOLDOWN_END_TICKS.remove(player.getUUID());
            AOE_COOLDOWN_END_TICKS.remove(player.getUUID());
        }
    }

    public static void castSingle(ServerPlayer caster, Optional<UUID> targetUUID) {
        long nowTick = caster.serverLevel().getGameTime();
        if (nowTick < SINGLE_COOLDOWN_END_TICKS.getOrDefault(caster.getUUID(), 0L)) {
            return;
        }
        if (targetUUID.isEmpty()) {
            return;
        }

        Player target = caster.level().getPlayerByUUID(targetUUID.get());
        if (!(target instanceof ServerPlayer serverTarget)) {
            return;
        }
        if (target.level() != caster.level()) {
            return;
        }
        if (target.isSpectator() || target.isInvisible()) {
            return;
        }

        double maxRange = Config.MERURU_SERVER.singleRange.get();
        if (caster.distanceToSqr(target) > maxRange * maxRange) {
            return;
        }

        healAndClearOneHarmfulEffect(serverTarget, Config.MERURU_SERVER.singleHealAmount.get().floatValue());
        spawnSingleParticles((ServerLevel) caster.level(), target.position(), target.getBbHeight());
        int cooldownTicks = Config.MERURU_SERVER.singleCooldownTicks.get();
        if (cooldownTicks > 0) {
            SINGLE_COOLDOWN_END_TICKS.put(caster.getUUID(), nowTick + cooldownTicks);
        }
    }

    public static void startAoe(ServerPlayer caster) {
        long nowTick = caster.serverLevel().getGameTime();
        if (nowTick < AOE_COOLDOWN_END_TICKS.getOrDefault(caster.getUUID(), 0L)) {
            return;
        }
        ACTIVE_AOE.put(caster.getUUID(), new AoeState(caster.level().getGameTime()));
        int cooldownTicks = Config.MERURU_SERVER.aoeCooldownTicks.get();
        if (cooldownTicks > 0) {
            AOE_COOLDOWN_END_TICKS.put(caster.getUUID(), nowTick + cooldownTicks);
        }
    }

    public static void stopAoe(ServerPlayer caster) {
        ACTIVE_AOE.remove(caster.getUUID());
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (ACTIVE_AOE.isEmpty()) {
            return;
        }

        var iterator = ACTIVE_AOE.entrySet().iterator();
        while (iterator.hasNext()) {
            var entry = iterator.next();
            UUID casterId = entry.getKey();
            AoeState state = entry.getValue();

            ServerPlayer caster = event.getServer().getPlayerList().getPlayer(casterId);
            if (caster == null || caster.isRemoved() || caster.isDeadOrDying()) {
                iterator.remove();
                continue;
            }
            if (!GenericRegistryTag.hasTag(caster, "meruru")) {
                iterator.remove();
                continue;
            }

            ServerLevel level = (ServerLevel) caster.level();
            long now = level.getGameTime();
            if (isAoeExpired(state, now)) {
                iterator.remove();
                continue;
            }
            maybeHealNearbyPlayers(caster, state, now);
            spawnExpandingRing(level, caster.position(), now - state.startTick);
        }
    }

    static boolean isAoeActiveForAutomation(ServerPlayer caster) {
        return caster != null && ACTIVE_AOE.containsKey(caster.getUUID());
    }

    static void tickAoeForAutomation(ServerPlayer caster, Iterable<? extends Player> targets, long now) {
        AoeState state = ACTIVE_AOE.get(caster.getUUID());
        if (state == null) {
            return;
        }
        if (isAoeExpired(state, now)) {
            ACTIVE_AOE.remove(caster.getUUID());
            return;
        }
        double radius = Config.MERURU_SERVER.aoeRadius.get();
        maybeHealPlayers(caster, state, now, targets, caster.position(), radius);
    }

    static int countHarmfulEffectsForAutomation(Player target) {
        return countHarmfulEffects(target);
    }

    private static boolean isAoeExpired(AoeState state, long now) {
        return now - state.startTick >= Config.MERURU_SERVER.aoeMaxDurationTicks.get();
    }

    private static void maybeHealNearbyPlayers(ServerPlayer caster, AoeState state, long now) {
        double radius = Config.MERURU_SERVER.aoeRadius.get();
        Vec3 center = caster.position();
        AABB area = new AABB(center, center).inflate(radius);

        maybeHealPlayers(caster, state, now, caster.level().getEntitiesOfClass(Player.class, area), center, radius);
    }

    private static void maybeHealPlayers(ServerPlayer caster, AoeState state, long now, Iterable<? extends Player> targets,
            Vec3 center, double radius) {
        int interval = Config.MERURU_SERVER.aoeHealIntervalTicks.get();
        if (now - state.lastHealTick < interval) {
            return;
        }
        state.lastHealTick = now;

        float healAmount = Config.MERURU_SERVER.aoeHealAmount.get().floatValue();
        double radiusSqr = radius * radius;

        for (Player target : targets) {
            if (target.isSpectator() || target.isInvisible()) {
                continue;
            }
            if (target.distanceToSqr(center) > radiusSqr) {
                continue;
            }
            healAndClearOneHarmfulEffect(target, healAmount);
        }
    }

    private static void healAndClearOneHarmfulEffect(Player target, float healAmount) {
        target.heal(healAmount);
        clearOneHarmfulEffect(target);
    }

    private static boolean clearOneHarmfulEffect(Player target) {
        Collection<MobEffectInstance> activeEffects = new ArrayList<>(target.getActiveEffects());
        for (MobEffectInstance instance : activeEffects) {
            if (instance.getEffect().value().getCategory() != MobEffectCategory.HARMFUL) {
                continue;
            }
            return target.removeEffect(instance.getEffect());
        }
        return false;
    }

    private static int countHarmfulEffects(Player target) {
        int count = 0;
        for (MobEffectInstance instance : target.getActiveEffects()) {
            if (instance.getEffect().value().getCategory() == MobEffectCategory.HARMFUL) {
                count++;
            }
        }
        return count;
    }

    private static void spawnSingleParticles(ServerLevel level, Vec3 targetPos, float height) {
        level.sendParticles(ParticleTypes.HEART,
                targetPos.x, targetPos.y + height * 0.6, targetPos.z,
                10, 0.3, 0.3, 0.3, 0.02);
    }

    private static void spawnExpandingRing(ServerLevel level, Vec3 center, long elapsedTicks) {
        double maxRadius = Config.MERURU_SERVER.aoeRadius.get() * Config.MERURU_SERVER.aoeRingVisualScale.get();
        int cycleTicks = Math.max(1, Config.MERURU_SERVER.aoeRingCycleTicks.get());
        double cycleProgress = (elapsedTicks % cycleTicks) / (double) cycleTicks;
        double radius = Math.max(0.2, maxRadius * cycleProgress);
        int points = Math.max(12, (int) (radius * 24));
        double y = center.y + 0.15;

        for (int i = 0; i < points; i++) {
            double angle = (Math.PI * 2 * i) / points;
            double px = center.x + Math.cos(angle) * radius;
            double pz = center.z + Math.sin(angle) * radius;
            level.sendParticles(ParticleTypes.HAPPY_VILLAGER, px, y, pz, 1, 0.0, 0.0, 0.0, 0.0);
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        ACTIVE_AOE.remove(event.getEntity().getUUID());
    }
}
