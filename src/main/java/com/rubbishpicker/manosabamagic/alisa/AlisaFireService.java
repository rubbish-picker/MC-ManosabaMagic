package com.rubbishpicker.manosabamagic.alisa;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;

import net.minecraft.core.BlockPos;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.DamageTypeTags;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.BaseFireBlock;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.living.LivingIncomingDamageEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

/**
 * Rewritten Alisa skill service.
 * - short press: ignite
 * - long press: blast (gated by witch stage)
 * - all major values are stage-scaled by config
 */
public final class AlisaFireService {
    private AlisaFireService() {
    }

    private static final class CastState {
        boolean holding;
        long holdStartTick;
        long nextIgniteTick;
        long nextBlastTick;
        long lastHurtTick = -1L;
    }

    private static final Map<UUID, CastState> STATES = new HashMap<>();

    public static void clearState(Player player) {
        if (player != null) {
            STATES.remove(player.getUUID());
        }
    }

    public static void handleMagicKey(ServerPlayer player, boolean pressed) {
        if (!GenericRegistryTag.hasTag(player, "alisa")) {
            STATES.remove(player.getUUID());
            return;
        }

        CastState state = STATES.computeIfAbsent(player.getUUID(), ignored -> new CastState());
        long now = player.level().getGameTime();

        if (pressed) {
            if (!state.holding) {
                state.holding = true;
                state.holdStartTick = now;
            }
            return;
        }

        if (!state.holding) {
            return;
        }
        state.holding = false;

        long heldTicks = Math.max(0L, now - state.holdStartTick);
        tryCastOnRelease(player, state, now, heldTicks);
    }

    private static void tryCastOnRelease(ServerPlayer caster, CastState state, long now, long heldTicks) {
        int stage = WitchFactorScoreboard.getStage(caster);
        int chargeTicks = scaledChargeTicks(stage);
        boolean tryBlast = heldTicks >= chargeTicks;

        if (tryBlast && stage >= Config.ALISA_SERVER.blastUnlockStage.get()) {
            castBlast(caster, state, now, stage);
            return;
        }

        if (tryBlast) {
            ManosabaMagic.LOGGER.debug(
                    "Alisa blast locked: player={} stage={} unlockStage={} heldTicks={} chargeScaled={} fallback=ignite",
                    caster.getScoreboardName(),
                    stage,
                    Config.ALISA_SERVER.blastUnlockStage.get(),
                    heldTicks,
                    chargeTicks);
        }
        castIgnite(caster, state, now, stage);
    }

    private static void castIgnite(ServerPlayer caster, CastState state, long now, int stage) {
        int cooldown = scaledCooldown(Config.ALISA_SERVER.igniteCooldownTicks.get(), stage);
        if (now < state.nextIgniteTick) {
            ManosabaMagic.LOGGER.debug(
                    "Alisa ignite blocked: player={} stage={} cooldownBase={} cooldownMul={} cooldownScaled={} remainTicks={}",
                    caster.getScoreboardName(),
                    stage,
                    Config.ALISA_SERVER.igniteCooldownTicks.get(),
                    Config.ALISA_SERVER.getStageCooldownMul(stage),
                    cooldown,
                    state.nextIgniteTick - now);
            return;
        }

        double range = scaledRange(Config.ALISA_SERVER.igniteRange.get(), stage);
        ServerLevel level = caster.serverLevel();
        Vec3 effectPos;

        Optional<Entity> targetOpt = findLookTargetEntity(caster, range);
        if (targetOpt.isPresent()) {
            Entity target = targetOpt.get();
            target.igniteForSeconds((float) Config.ALISA_SERVER.igniteSeconds.get());
            effectPos = target.position().add(0.0, target.getBbHeight() * 0.5, 0.0);
        } else {
            BlockHitResult hit = raycastBlock(caster, range);
            if (hit == null || hit.getType() != HitResult.Type.BLOCK) {
                return;
            }
            BlockPos firePos = hit.getBlockPos().relative(hit.getDirection());
            if (!level.isEmptyBlock(firePos)) {
                return;
            }
            var fireState = BaseFireBlock.getState(level, firePos);
            if (!fireState.canSurvive(level, firePos)) {
                return;
            }
            level.setBlockAndUpdate(firePos, fireState);
            effectPos = Vec3.atCenterOf(firePos);
        }

        state.nextIgniteTick = now + cooldown;
        ManosabaMagic.LOGGER.debug(
                "Alisa ignite cast: player={} stage={} rangeScaled={} cooldownBase={} cooldownMul={} cooldownScaled={}",
                caster.getScoreboardName(),
                stage,
                range,
                Config.ALISA_SERVER.igniteCooldownTicks.get(),
                Config.ALISA_SERVER.getStageCooldownMul(stage),
                cooldown);

        spawnIgniteParticles(level, caster.getEyePosition(), effectPos);
        level.playSound(
                null,
                effectPos.x,
                effectPos.y,
                effectPos.z,
                SoundEvents.FLINTANDSTEEL_USE,
                SoundSource.PLAYERS,
                0.8F,
                1.1F);
    }

    private static void castBlast(ServerPlayer caster, CastState state, long now, int stage) {
        int cooldown = scaledCooldown(Config.ALISA_SERVER.blastCooldownTicks.get(), stage);
        if (now < state.nextBlastTick) {
            ManosabaMagic.LOGGER.debug(
                    "Alisa blast blocked: player={} stage={} cooldownBase={} cooldownMul={} cooldownScaled={} remainTicks={}",
                    caster.getScoreboardName(),
                    stage,
                    Config.ALISA_SERVER.blastCooldownTicks.get(),
                    Config.ALISA_SERVER.getStageCooldownMul(stage),
                    cooldown,
                    state.nextBlastTick - now);
            return;
        }

        double castRange = scaledRange(Config.ALISA_SERVER.blastRange.get(), stage);
        Vec3 center = findBlastCenter(caster, castRange);
        if (center == null) {
            return;
        }

        double explosionStrength = Config.ALISA_SERVER.blastStrength.get()
                * Config.ALISA_SERVER.blastExplosionRangeMul.get()
                * Config.ALISA_SERVER.getStageBlastExplosionRangeMul(stage);
        double damageRadius = scaledRange(Config.ALISA_SERVER.blastRadius.get(), stage);
        double flameRadius = Config.ALISA_SERVER.blastFlameRadius.get() * Config.ALISA_SERVER.getStageBlastFlameRangeMul(stage);
        double stageDamageMul = Config.ALISA_SERVER.getStageDamageMul(stage);
        double lowHpMul = computeLowHpDamageMul(caster, stage);
        double noHurtMul = computeNoHurtDamageMul(state, now, stage);

        state.nextBlastTick = now + cooldown;
        ManosabaMagic.LOGGER.debug(
                "Alisa blast cast: player={} stage={} chargeScaled={} rangeScaled={} radiusScaled={} flameRadiusScaled={} strengthScaled={} "
                        + "cooldownBase={} cooldownMul={} cooldownScaled={} damageMul={} lowHpMul={} noHurtMul={}",
                caster.getScoreboardName(),
                stage,
                scaledChargeTicks(stage),
                castRange,
                damageRadius,
                flameRadius,
                explosionStrength,
                Config.ALISA_SERVER.blastCooldownTicks.get(),
                Config.ALISA_SERVER.getStageCooldownMul(stage),
                cooldown,
                stageDamageMul,
                lowHpMul,
                noHurtMul);

        ServerLevel level = caster.serverLevel();
        spawnBlastParticles(level, center, explosionStrength);
        if (Config.ALISA_SERVER.blastBreakBlocks.get()) {
            level.explode(
                    null,
                    center.x,
                    center.y,
                    center.z,
                    (float) explosionStrength,
                    Level.ExplosionInteraction.BLOCK);
        } else {
            level.playSound(
                    null,
                    center.x,
                    center.y,
                    center.z,
                    SoundEvents.GENERIC_EXPLODE.value(),
                    SoundSource.PLAYERS,
                    1.0F,
                    0.95F);
            int particleCount = Math.max(12, (int) (12 * explosionStrength));
            level.sendParticles(ParticleTypes.EXPLOSION, center.x, center.y, center.z, particleCount, 0.5, 0.4, 0.5,
                    0.0);
            level.sendParticles(ParticleTypes.FLAME, center.x, center.y, center.z, particleCount * 2, 0.7, 0.3, 0.7,
                    0.02);
        }

        applyBlastDamage(level, caster, center, damageRadius, flameRadius, stageDamageMul * lowHpMul * noHurtMul);
    }

    private static void applyBlastDamage(
            ServerLevel level,
            ServerPlayer caster,
            Vec3 center,
            double damageRadius,
            double flameRadius,
            double damageMul) {
        double maxDamage = Config.ALISA_SERVER.blastDamage.get() * damageMul;
        int fireTicks = Config.ALISA_SERVER.blastFireSeconds.get() * 20;
        DamageSource source = level.damageSources().playerAttack(caster);
        AABB area = new AABB(center, center).inflate(Math.max(damageRadius, flameRadius));

        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area)) {
            if (target.getUUID().equals(caster.getUUID())) {
                continue;
            }
            if (target.distanceToSqr(center) > damageRadius * damageRadius) {
                continue;
            }

            double distance = target.position().distanceTo(center);
            float damage = (float) (maxDamage * Math.max(0.0, 1.0 - distance / damageRadius));
            if (damage <= 0.0F) {
                continue;
            }

            boolean damaged = target.hurt(source, damage);
            if (damaged && fireTicks > 0) {
                target.setRemainingFireTicks(Math.max(target.getRemainingFireTicks(), fireTicks));
            }
        }

        igniteBlastArea(level, center, flameRadius);
    }

    private static int scaledCooldown(int baseCooldown, int stage) {
        return Math.max(0, (int) Math.round(baseCooldown * Config.ALISA_SERVER.getStageCooldownMul(stage)));
    }

    private static int scaledChargeTicks(int stage) {
        double scaled = Config.ALISA_SERVER.blastChargeTicks.get() * Config.ALISA_SERVER.getStageChargeMul(stage);
        return Math.max(1, (int) Math.round(scaled));
    }

    private static double scaledRange(double baseRange, int stage) {
        return baseRange * Config.ALISA_SERVER.getStageRangeMul(stage);
    }

    private static double computeLowHpDamageMul(ServerPlayer caster, int stage) {
        double maxHealth = Math.max(1.0D, caster.getMaxHealth());
        double healthRatio = Mth.clamp(caster.getHealth() / maxHealth, 0.0D, 1.0D);
        double missingRatio = 1.0D - healthRatio;
        return 1.0D + missingRatio * Config.ALISA_SERVER.getStageLowHpBonusMax(stage);
    }

    private static double computeNoHurtDamageMul(CastState state, long now, int stage) {
        if (state.lastHurtTick < 0L) {
            return 1.0D;
        }

        long idleTicks = Math.max(0L, now - state.lastHurtTick);
        int grace = Config.ALISA_SERVER.getStageNoHurtGraceTicks(stage);
        if (idleTicks <= grace) {
            return 1.0D;
        }

        int fadeTicks = Math.max(1, Config.ALISA_SERVER.getStageNoHurtFadeTicks(stage));
        double minMul = Config.ALISA_SERVER.getStageNoHurtMinMul(stage);
        double t = Mth.clamp((idleTicks - grace) / (double) fadeTicks, 0.0D, 1.0D);
        return 1.0D - (1.0D - minMul) * t;
    }

    private static Vec3 findBlastCenter(ServerPlayer caster, double range) {
        Vec3 eye = caster.getEyePosition();
        Vec3 end = eye.add(caster.getLookAngle().scale(range));

        Optional<Entity> target = findLookTargetEntity(caster, range);
        if (target.isPresent()) {
            Entity entity = target.get();
            return entity.position().add(0.0, entity.getBbHeight() * 0.5, 0.0);
        }

        ClipContext clipContext = new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster);
        BlockHitResult hit = caster.level().clip(clipContext);
        if (hit.getType() == HitResult.Type.BLOCK) {
            return hit.getLocation();
        }
        return end;
    }

    private static BlockHitResult raycastBlock(ServerPlayer caster, double range) {
        Vec3 eye = caster.getEyePosition();
        Vec3 end = eye.add(caster.getLookAngle().scale(range));
        ClipContext clipContext = new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, caster);
        BlockHitResult hit = caster.level().clip(clipContext);
        return hit.getType() == HitResult.Type.BLOCK ? hit : null;
    }

    private static Optional<Entity> findLookTargetEntity(ServerPlayer player, double reach) {
        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookVec = player.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(reach));
        AABB searchBox = player.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0);

        Entity closest = null;
        double closestDistance = reach;
        for (Entity entity : player.level().getEntities(player, searchBox)) {
            if (!entity.isPickable() || entity.isSpectator()) {
                continue;
            }

            Optional<Vec3> hitPos = entity.getBoundingBox().inflate(0.3).clip(eyePos, endPos);
            if (hitPos.isEmpty()) {
                continue;
            }

            double distance = eyePos.distanceTo(hitPos.get());
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = entity;
            }
        }

        return Optional.ofNullable(closest);
    }

    private static void spawnIgniteParticles(ServerLevel level, Vec3 from, Vec3 to) {
        Vec3 delta = to.subtract(from);
        int segments = 8;
        for (int i = 0; i <= segments; i++) {
            double t = i / (double) segments;
            Vec3 p = from.add(delta.scale(t));
            level.sendParticles(ParticleTypes.SMALL_FLAME, p.x, p.y, p.z, 1, 0.02, 0.02, 0.02, 0.001);
        }

        level.sendParticles(ParticleTypes.FLAME, to.x, to.y, to.z, 16, 0.25, 0.25, 0.25, 0.02);
        level.sendParticles(ParticleTypes.SMOKE, to.x, to.y, to.z, 8, 0.2, 0.2, 0.2, 0.01);
    }

    private static void spawnBlastParticles(ServerLevel level, Vec3 center, double strength) {
        int flameCount = Math.max(24, (int) (24 * strength));
        int smokeCount = Math.max(14, (int) (14 * strength));
        int lavaCount = Math.max(10, (int) (10 * strength));

        level.sendParticles(ParticleTypes.FLAME, center.x, center.y, center.z, flameCount, 1.0, 0.35, 1.0, 0.03);
        level.sendParticles(ParticleTypes.SMOKE, center.x, center.y, center.z, smokeCount, 1.0, 0.5, 1.0, 0.02);
        level.sendParticles(ParticleTypes.LAVA, center.x, center.y + 0.1, center.z, lavaCount, 0.6, 0.3, 0.6, 0.0);
    }

    private static void igniteBlastArea(ServerLevel level, Vec3 center, double radius) {
        int r = Math.max(1, (int) Math.ceil(radius));
        BlockPos base = BlockPos.containing(center);

        for (int dx = -r; dx <= r; dx++) {
            for (int dz = -r; dz <= r; dz++) {
                if (Math.sqrt(dx * dx + dz * dz) > radius) {
                    continue;
                }
                for (int dy = -2; dy <= 2; dy++) {
                    BlockPos firePos = base.offset(dx, dy, dz);
                    if (!level.isEmptyBlock(firePos)) {
                        continue;
                    }
                    var fireState = BaseFireBlock.getState(level, firePos);
                    if (!fireState.canSurvive(level, firePos)) {
                        continue;
                    }
                    level.setBlockAndUpdate(firePos, fireState);
                    break;
                }
            }
        }
    }

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        if (!(event.getEntity() instanceof Player player) || !GenericRegistryTag.hasTag(player, "alisa")) {
            return;
        }

        if (player instanceof ServerPlayer serverPlayer && event.getNewDamage() > 0.0F) {
            boolean immuneFire = event.getSource().is(DamageTypeTags.IS_FIRE) && !event.getSource().is(DamageTypes.LAVA);
            if (!immuneFire) {
                CastState state = STATES.computeIfAbsent(serverPlayer.getUUID(), ignored -> new CastState());
                state.lastHurtTick = serverPlayer.level().getGameTime();
            }
        }

        if (event.getSource().is(DamageTypeTags.IS_FIRE) && !event.getSource().is(DamageTypes.LAVA)) {
            event.setNewDamage(0.0F);
        }
    }

    @SubscribeEvent
    public static void onIncomingDamage(LivingIncomingDamageEvent event) {
        if (!(event.getEntity() instanceof Player player) || !GenericRegistryTag.hasTag(player, "alisa")) {
            return;
        }
        if (event.getSource().is(DamageTypeTags.IS_FIRE) && !event.getSource().is(DamageTypes.LAVA)) {
            event.setCanceled(true);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerLevel level : event.getServer().getAllLevels()) {
            for (ServerPlayer player : level.players()) {
                if (!GenericRegistryTag.hasTag(player, "alisa")) {
                    continue;
                }
                if (player.isOnFire() && !player.isInLava()) {
                    player.clearFire();
                }
            }
        }
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        STATES.remove(event.getEntity().getUUID());
    }
}

