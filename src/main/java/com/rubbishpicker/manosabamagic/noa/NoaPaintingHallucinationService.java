package com.rubbishpicker.manosabamagic.noa;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationSelectionPayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaPaintingHallucinationSyncPayload;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NoaPaintingHallucinationService {
    private static final int WITCH_STAGE_REQUIRED = 5;
    private static final Map<UUID, ResourceLocation> SELECTED_MOTIVE_BY_NOA = new HashMap<>();

    private NoaPaintingHallucinationService() {
    }

    public static boolean cycleSelection(ServerPlayer player, int step) {
        Selection selection = resolveSelection(player, step == 0 ? 1 : step, true);
        sendSelection(player, selection);
        return selection.motive() != null;
    }

    public static boolean castAtLookTarget(ServerPlayer caster) {
        if (!isEligibleCaster(caster)) {
            return false;
        }
        Selection selection = resolveSelection(caster, 0, false);
        if (selection.motive() == null) {
            sendSelection(caster, selection);
            return false;
        }
        Optional<ServerPlayer> target = findLookTargetPlayer(caster, Config.NOA_SERVER.paintingHallucinationReach.get());
        if (target.isEmpty()) {
            return false;
        }
        sendHallucination(target.get(), selection.motive());
        return true;
    }

    public static HallucinationCastResult castForAutomation(ServerPlayer caster, ServerPlayer target) {
        if (!isEligibleCaster(caster)) {
            return new HallucinationCastResult(false, null, 0);
        }
        Selection selection = resolveSelection(caster, 0, false);
        if (selection.motive() == null || target == null) {
            return new HallucinationCastResult(false, selection.motive(), selection.total());
        }
        return new HallucinationCastResult(true, selection.motive(), selection.total());
    }

    public static Selection cycleSelectionForAutomation(ServerPlayer player, int step) {
        return resolveSelection(player, step == 0 ? 1 : step, true);
    }

    public static boolean isEligibleCaster(Player player) {
        return player instanceof ServerPlayer serverPlayer
                && RegisterService.CharacterTag.fromPlayer(serverPlayer) == RegisterService.CharacterTag.NOA
                && WitchFactorScoreboard.getStage(serverPlayer) >= WITCH_STAGE_REQUIRED;
    }

    public static ResourceLocation getSelectedForAutomation(UUID playerId) {
        return SELECTED_MOTIVE_BY_NOA.get(playerId);
    }

    public static void clearState(Player player) {
        if (player != null) {
            SELECTED_MOTIVE_BY_NOA.remove(player.getUUID());
        }
    }

    public static void clearAllForAutomation() {
        SELECTED_MOTIVE_BY_NOA.clear();
        NoaPaintingMemoryRegistry.clearForAutomation();
    }

    private static Selection resolveSelection(ServerPlayer player, int step, boolean advance) {
        if (!isEligibleCaster(player)) {
            return Selection.empty();
        }
        List<ResourceLocation> paintings = NoaPaintingMemoryRegistry.getPaintings(player.getUUID());
        if (paintings.isEmpty()) {
            SELECTED_MOTIVE_BY_NOA.remove(player.getUUID());
            return Selection.empty();
        }

        ResourceLocation current = SELECTED_MOTIVE_BY_NOA.get(player.getUUID());
        int index = current == null ? -1 : paintings.indexOf(current);
        if (index < 0) {
            index = 0;
        } else if (advance) {
            index = Math.floorMod(index + step, paintings.size());
        }
        ResourceLocation next = paintings.get(index);
        SELECTED_MOTIVE_BY_NOA.put(player.getUUID(), next);
        return new Selection(next, index, paintings.size());
    }

    private static void sendSelection(ServerPlayer player, Selection selection) {
        if (player == null) {
            return;
        }
        PacketDistributor.sendToPlayer(player,
                new NoaPaintingHallucinationSelectionPayload(selection.motive(), selection.index(), selection.total()));
    }

    private static void sendHallucination(ServerPlayer target, ResourceLocation motive) {
        PacketDistributor.sendToPlayer(target, new NoaPaintingHallucinationSyncPayload(motive,
                Config.NOA_SERVER.paintingHallucinationDurationTicks.get()));
    }

    private static Optional<ServerPlayer> findLookTargetPlayer(ServerPlayer player, double reach) {
        double clampedReach = Math.max(1.0D, reach);
        Vec3 eyePos = player.getEyePosition(1.0F);
        Vec3 lookVec = player.getViewVector(1.0F);
        Vec3 endPos = eyePos.add(lookVec.scale(clampedReach));
        AABB searchBox = player.getBoundingBox().expandTowards(lookVec.scale(clampedReach)).inflate(1.0D);

        ServerPlayer closest = null;
        double closestDistance = clampedReach;
        for (Entity entity : player.level().getEntities(player, searchBox)) {
            if (!(entity instanceof ServerPlayer target) || target.isSpectator()) {
                continue;
            }
            if (target.getUUID().equals(player.getUUID())) {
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

    public record Selection(ResourceLocation motive, int index, int total) {
        private static Selection empty() {
            return new Selection(null, -1, 0);
        }
    }

    public record HallucinationCastResult(boolean cast, ResourceLocation motive, int ownedPaintings) {
    }
}
