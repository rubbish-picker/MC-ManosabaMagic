package com.rubbishpicker.manosabamagic.noa.ml;

import java.lang.reflect.Method;
import java.util.HashSet;
import java.util.Set;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.utils.OcclusionUtil;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.phys.Vec3;

public final class NoaCocoPaintingSightContribution {
    private NoaCocoPaintingSightContribution() {
    }

    private static final String PAINTING_ENTITY_CLASS = "net.conczin.immersive_paintings.entity.ImmersivePaintingEntity";

    public static Set<UUID> collectWatchersSeeingTargetPaintings(ServerLevel level) {
        Set<UUID> out = new HashSet<>();
        if (level == null) {
            return out;
        }
        if (!Config.NOA_SERVER.cocoPaintingClassifierEnabled.get()) {
            return out;
        }

        double range = Config.COCO_SERVER.range.get();
        double rangeSqr = range * range;
        double fovDegrees = Config.COCO_SERVER.fovDegrees.get();
        boolean includeSpectators = Config.COCO_SERVER.includeSpectatorAsWatcher.get();
        boolean requireLos = Config.COCO_SERVER.requireLineOfSight.get();

        for (Entity e : level.getEntities().getAll()) {
            if (e == null) {
                continue;
            }
            if (!PAINTING_ENTITY_CLASS.equals(e.getClass().getName())) {
                continue;
            }

            ResourceLocation motive = getMotiveReflect(e);
            if (!NoaCocoPaintingRegistry.isKnownMotive(motive)) {
                NoaIpPaintingBackfillService.requestBackfill(level, motive);
                continue;
            }

            if (!NoaCocoPaintingRegistry.isTargetMotive(motive)) {
                continue;
            }

            Vec3 target = paintingCenter(e);

            for (ServerPlayer watcher : level.players()) {
                if (!includeSpectators && watcher.isSpectator()) {
                    continue;
                }

                if (watcher.distanceToSqr(e) > rangeSqr) {
                    continue;
                }

                if (!inFov(watcher, target, fovDegrees)) {
                    continue;
                }

                if (requireLos) {
                    Vec3 bEye = watcher.getEyePosition();
                    boolean occluded = OcclusionUtil.isOccluded(level, bEye, target);
                    if (occluded) {
                        continue;
                    }
                }

                out.add(watcher.getUUID());
            }
        }

        return out;
    }

    private static Vec3 paintingCenter(Entity e) {
        Vec3 p = e.position();
        return new Vec3(p.x, p.y + Math.max(0.5, e.getBbHeight() * 0.5), p.z);
    }

    private static ResourceLocation getMotiveReflect(Entity e) {
        try {
            Method m = e.getClass().getMethod("getMotive");
            Object v = m.invoke(e);
            return (v instanceof ResourceLocation rl) ? rl : null;
        } catch (Throwable ignored) {
            return null;
        }
    }

    private static boolean inFov(ServerPlayer watcher, Vec3 targetPos, double fovDegrees) {
        Vec3 watcherEye = watcher.getEyePosition();
        Vec3 toTarget = targetPos.subtract(watcherEye);
        if (toTarget.lengthSqr() < 1.0E-6) {
            return true;
        }

        Vec3 dirToTarget = toTarget.normalize();
        Vec3 look = watcher.getViewVector(1.0F).normalize();

        double threshold = Math.cos(Math.toRadians(fovDegrees * 0.5));
        return look.dot(dirToTarget) >= threshold;
    }
}
