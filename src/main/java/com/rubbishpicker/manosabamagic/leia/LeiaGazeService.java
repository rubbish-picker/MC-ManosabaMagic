package com.rubbishpicker.manosabamagic.leia;

import java.util.HashMap;
import java.util.Iterator;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaGazePullPayload;

import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Leia's gaze-guidance logic for both players and other living entities.
 */
public final class LeiaGazeService {
    private LeiaGazeService() {
    }

    private static final int SINGLE_DURATION_TICKS = 100;
    private static final double MARKER_GAZE_RADIUS = 20.0D;

    private static final class CastCooldownState {
        long lastSingleTick = -1L;
        long lastAoeTick = -1L;
    }

    private static final class ActiveGaze {
        final UUID casterId;
        final Vec3 targetPos;
        final double strength;
        long endTick;

        ActiveGaze(UUID casterId, Vec3 targetPos, double strength, long endTick) {
            this.casterId = casterId;
            this.targetPos = targetPos;
            this.strength = strength;
            this.endTick = endTick;
        }
    }

    private static final Map<UUID, CastCooldownState> COOLDOWNS = new HashMap<>();
    private static final Map<UUID, ActiveGaze> ACTIVE_SINGLE_GAZE = new HashMap<>();
    private static final Map<UUID, Double> ACTIVE_AOE_CASTERS = new HashMap<>();
    private static final Map<UUID, Vec3> GAZE_MARKERS = new HashMap<>();

    public static void castSingle(ServerPlayer caster) {
        if (!GenericRegistryTag.hasTag(caster, "leia")) {
            return;
        }

        long now = caster.level().getGameTime();
        CastCooldownState cooldownState = COOLDOWNS.computeIfAbsent(caster.getUUID(),
                ignored -> new CastCooldownState());
        if (!isCooldownReady(now, cooldownState.lastSingleTick, Config.LEIA_SERVER.singleCooldownTicks.get())) {
            return;
        }
        if (applySingleGaze(caster, now)) {
            cooldownState.lastSingleTick = now;
        }
    }

    public static void startAoe(ServerPlayer caster) {
        if (!GenericRegistryTag.hasTag(caster, "leia")) {
            return;
        }

        long now = caster.level().getGameTime();
        CastCooldownState cooldownState = COOLDOWNS.computeIfAbsent(caster.getUUID(),
                ignored -> new CastCooldownState());
        if (!isCooldownReady(now, cooldownState.lastAoeTick, Config.LEIA_SERVER.aoeCooldownTicks.get())) {
            return;
        }

        cooldownState.lastAoeTick = now;
        ACTIVE_AOE_CASTERS.put(caster.getUUID(), Config.LEIA_SERVER.aoePullStrength.get());
    }

    public static void stopAoe(ServerPlayer caster) {
        ACTIVE_AOE_CASTERS.remove(caster.getUUID());
    }

    public static void clearState(net.minecraft.world.entity.player.Player player) {
        if (player == null) {
            return;
        }
        UUID playerId = player.getUUID();
        COOLDOWNS.remove(playerId);
        ACTIVE_AOE_CASTERS.remove(playerId);
        GAZE_MARKERS.remove(playerId);
        ACTIVE_SINGLE_GAZE.entrySet().removeIf(entry -> entry.getValue().casterId.equals(playerId));
    }

    public static void setGazeMarker(ServerPlayer player, Vec3 marker) {
        if (player == null || marker == null || !GenericRegistryTag.hasTag(player, "leia")) {
            return;
        }
        Vec3 eye = player.getEyePosition();
        if (eye.distanceToSqr(marker) > 8.5D * 8.5D) {
            return;
        }
        GAZE_MARKERS.put(player.getUUID(), marker);
    }

    public static void clearGazeMarker(ServerPlayer player) {
        if (player != null) {
            GAZE_MARKERS.remove(player.getUUID());
        }
    }

    private static boolean applySingleGaze(ServerPlayer caster, long now) {
        Vec3 marker = GAZE_MARKERS.get(caster.getUUID());
        if (marker != null) {
            return applyMarkerGaze(caster, marker, now);
        }

        double range = Config.LEIA_SERVER.singleRange.get();
        Optional<LivingEntity> targetOpt = findLookTargetEntity(caster, range);
        if (targetOpt.isEmpty()) {
            return false;
        }

        LivingEntity target = targetOpt.get();
        if (target.getUUID().equals(caster.getUUID())) {
            return false;
        }

        long endTick = now + singleDurationTicks();
        ACTIVE_SINGLE_GAZE.put(target.getUUID(), new ActiveGaze(
                caster.getUUID(),
                null,
                Config.LEIA_SERVER.singlePullStrength.get(),
                endTick));
        return true;
    }

    private static boolean applyMarkerGaze(ServerPlayer caster, Vec3 marker, long now) {
        double radius = MARKER_GAZE_RADIUS;
        AABB area = new AABB(caster.position(), caster.position()).inflate(radius);
        long endTick = now + singleDurationTicks();
        boolean applied = false;

        for (LivingEntity target : caster.level().getEntitiesOfClass(LivingEntity.class, area)) {
            if (target.getUUID().equals(caster.getUUID())
                    || target.isRemoved()
                    || target.isDeadOrDying()
                    || target.isSpectator()) {
                continue;
            }
            if (target.distanceToSqr(caster.position()) > radius * radius) {
                continue;
            }

            ACTIVE_SINGLE_GAZE.put(target.getUUID(), new ActiveGaze(
                    caster.getUUID(),
                    marker,
                    Config.LEIA_SERVER.singlePullStrength.get(),
                    endTick));
            applied = true;
        }

        return applied;
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        if (!ACTIVE_SINGLE_GAZE.isEmpty()) {
            tickSingleGaze(event);
        }
        if (!ACTIVE_AOE_CASTERS.isEmpty()) {
            tickAoeGaze(event);
        }
    }

    private static void tickSingleGaze(ServerTickEvent.Post event) {
        Iterator<Map.Entry<UUID, ActiveGaze>> iterator = ACTIVE_SINGLE_GAZE.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, ActiveGaze> entry = iterator.next();
            UUID targetId = entry.getKey();
            ActiveGaze gaze = entry.getValue();

            ServerPlayer caster = event.getServer().getPlayerList().getPlayer(gaze.casterId);
            if (caster == null || caster.isRemoved() || caster.isDeadOrDying()) {
                iterator.remove();
                continue;
            }
            if (!GenericRegistryTag.hasTag(caster, "leia")) {
                iterator.remove();
                continue;
            }

            LivingEntity target = findLivingEntityByUuid(event, targetId);
            if (target == null || target.isRemoved() || target.isDeadOrDying()) {
                iterator.remove();
                continue;
            }

            long now = caster.level().getGameTime();
            if (now > gaze.endTick) {
                iterator.remove();
                continue;
            }

            applyLookPull(caster, target, gaze.targetPos != null ? gaze.targetPos : caster.getEyePosition(),
                    gaze.strength);
        }
    }

    private static void tickAoeGaze(ServerTickEvent.Post event) {
        Iterator<Map.Entry<UUID, Double>> iterator = ACTIVE_AOE_CASTERS.entrySet().iterator();
        while (iterator.hasNext()) {
            Map.Entry<UUID, Double> entry = iterator.next();
            UUID casterId = entry.getKey();
            double strength = entry.getValue();

            ServerPlayer caster = event.getServer().getPlayerList().getPlayer(casterId);
            if (caster == null || caster.isRemoved() || caster.isDeadOrDying()) {
                iterator.remove();
                continue;
            }
            if (!GenericRegistryTag.hasTag(caster, "leia")) {
                iterator.remove();
                continue;
            }

            double radius = Config.LEIA_SERVER.aoeRadius.get();
            Vec3 center = caster.position();
            AABB area = new AABB(center, center).inflate(radius);
            for (LivingEntity target : caster.level().getEntitiesOfClass(LivingEntity.class, area)) {
                if (target.getUUID().equals(casterId)) {
                    continue;
                }
                if (target.distanceToSqr(center) > radius * radius) {
                    continue;
                }
                applyLookPull(caster, target, caster.getEyePosition(), strength);
            }
        }
    }

    private static void applyLookPull(ServerPlayer caster, LivingEntity target, Vec3 lookTarget, double strength) {
        Vec3 from = target.getEyePosition();
        Vec3 to = lookTarget;
        Vec3 delta = to.subtract(from);
        double horizontal = Math.sqrt(delta.x * delta.x + delta.z * delta.z);
        if (horizontal < 1.0E-6 && Math.abs(delta.y) < 1.0E-6) {
            return;
        }

        float desiredYaw = (float) (Math.atan2(delta.z, delta.x) * (180.0 / Math.PI)) - 90.0F;
        float desiredPitch = (float) (-(Math.atan2(delta.y, horizontal) * (180.0 / Math.PI)));
        float pull = (float) Math.max(0.01D, Math.min(1.0D, strength));

        if (target instanceof ServerPlayer serverTarget) {
            PacketDistributor.sendToPlayer(serverTarget, new LeiaGazePullPayload(desiredYaw, desiredPitch, pull, 2));
            return;
        }

        float nextYaw = lerpRotation(target.getYRot(), desiredYaw, pull);
        float nextPitch = lerpRotation(target.getXRot(), desiredPitch, pull);
        target.setYRot(nextYaw);
        target.setYHeadRot(nextYaw);
        target.setYBodyRot(nextYaw);
        target.setXRot(nextPitch);
    }

    private static LivingEntity findLivingEntityByUuid(ServerTickEvent.Post event, UUID targetId) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            Entity entity = level.getEntity(targetId);
            if (entity instanceof LivingEntity livingEntity) {
                return livingEntity;
            }
        }
        return null;
    }

    private static Optional<LivingEntity> findLookTargetEntity(ServerPlayer player, double reach) {
        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookVec = player.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(reach));
        AABB searchBox = player.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0);

        LivingEntity closest = null;
        double closestDistance = reach;
        for (Entity entity : player.level().getEntities(player, searchBox)) {
            if (!(entity instanceof LivingEntity livingEntity)) {
                continue;
            }
            if (!entity.isPickable() || entity.isSpectator()) {
                continue;
            }

            AABB entityBox = entity.getBoundingBox().inflate(0.3);
            Optional<Vec3> hitPos = entityBox.clip(eyePos, endPos);
            if (hitPos.isEmpty()) {
                continue;
            }

            double distance = eyePos.distanceTo(hitPos.get());
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = livingEntity;
            }
        }

        return Optional.ofNullable(closest);
    }

    private static boolean isCooldownReady(long now, long lastCastTick, int cooldownTicks) {
        if (lastCastTick < 0L) {
            return true;
        }
        return now - lastCastTick >= cooldownTicks;
    }

    private static int singleDurationTicks() {
        return SINGLE_DURATION_TICKS;
    }

    private static float lerpRotation(float current, float target, float factor) {
        float delta = target - current;
        while (delta < -180.0F) {
            delta += 360.0F;
        }
        while (delta >= 180.0F) {
            delta -= 360.0F;
        }
        return current + delta * factor;
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID id = event.getEntity().getUUID();
        COOLDOWNS.remove(id);
        ACTIVE_SINGLE_GAZE.remove(id);
        ACTIVE_SINGLE_GAZE.entrySet().removeIf(e -> e.getValue().casterId.equals(id));
        ACTIVE_AOE_CASTERS.remove(id);
        GAZE_MARKERS.remove(id);
    }
}
