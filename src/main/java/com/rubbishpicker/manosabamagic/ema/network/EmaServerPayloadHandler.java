package com.rubbishpicker.manosabamagic.ema.network;

import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.ema.EmaDeathStareService;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.ema.network.payload.EmaActivateAbilityPayload;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.effect.MobEffectInstance;
import net.minecraft.world.effect.MobEffects;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class EmaServerPayloadHandler {
    private EmaServerPayloadHandler() {
    }

    public static void handleActivateAbilityOnMain(final EmaActivateAbilityPayload payload,
            final IPayloadContext ctx) {
        ctx.enqueueWork(() -> {
            if (!(ctx.player() instanceof ServerPlayer sender)) {
                return;
            }

            if (!GenericRegistryTag.isEligible(sender, "ema")) {
                ManosabaMagic.LOGGER.warn("Player {} tried to use Ema ability without tag", sender.getName());
                return;
            }

            int stage = WitchFactorScoreboard.getStage(sender);
            Optional<ServerPlayer> resolvedTarget = stage >= 5
                    ? payload.targetId().flatMap(targetId -> resolveTargetPlayer(sender, targetId))
                    : findLookTargetPlayer(sender, Math.max(1.0D, sender.entityInteractionRange()));

            if (resolvedTarget.isPresent()) {
                ServerPlayer serverTarget = resolvedTarget.get();

                if (stage >= 5) {
                    EmaDeathStareService.startStaring(sender, serverTarget);
                } else {
                    EmaDeathStareService.stopStaring(sender);
                    int amplifier = Math.max(0, stage - 1);
                    serverTarget.addEffect(
                            new MobEffectInstance(MobEffects.WEAKNESS, 120, amplifier, false, true));
                }
            } else {
                // Stop staring
                EmaDeathStareService.stopStaring(sender);
            }
        });
    }

    private static Optional<ServerPlayer> resolveTargetPlayer(ServerPlayer sender, UUID targetId) {
        if (targetId == null) {
            return Optional.empty();
        }
        Player target = sender.level().getPlayerByUUID(targetId);
        if (!(target instanceof ServerPlayer serverTarget)) {
            return Optional.empty();
        }
        if (serverTarget.getUUID().equals(sender.getUUID())) {
            return Optional.empty();
        }
        if (!serverTarget.level().dimension().equals(sender.level().dimension())) {
            return Optional.empty();
        }
        return Optional.of(serverTarget);
    }

    private static Optional<ServerPlayer> findLookTargetPlayer(ServerPlayer sender, double reach) {
        Vec3 eyePos = sender.getEyePosition(1.0F);
        Vec3 lookVec = sender.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(reach));
        AABB searchBox = sender.getBoundingBox().expandTowards(lookVec.scale(reach)).inflate(1.0D);

        ServerPlayer closest = null;
        double closestDistance = reach;
        for (Entity entity : sender.level().getEntities(sender, searchBox)) {
            if (!(entity instanceof ServerPlayer target) || target.isSpectator()) {
                continue;
            }
            if (target.getUUID().equals(sender.getUUID())) {
                continue;
            }

            Optional<Vec3> hitPos = target.getBoundingBox().inflate(0.3D).clip(eyePos, endPos);
            if (hitPos.isEmpty()) {
                continue;
            }

            double distance = eyePos.distanceTo(hitPos.get());
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = target;
            }
        }
        return Optional.ofNullable(closest);
    }
}
