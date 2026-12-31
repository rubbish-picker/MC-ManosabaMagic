package com.rubbishpicker.manosabamagic.coco.network;

import java.util.Optional;
import java.util.List;
import java.util.Set;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.coco.CocoSightScanService;
import com.rubbishpicker.manosabamagic.coco.network.payload.CocoTimelineDiffQueryPayload;
import com.rubbishpicker.manosabamagic.coco.network.payload.CocoTimelineDiffSyncPayload;
import com.rubbishpicker.manosabamagic.coco.network.payload.SelectTargetPayload;
import com.rubbishpicker.manosabamagic.coco.network.payload.SetPipTargetPayload;
import com.rubbishpicker.manosabamagic.worldgit.WorldGitService;

import net.minecraft.core.BlockPos;
import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.PacketDistributor;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class CocoServerPayloadHandler {
    private CocoServerPayloadHandler() {
    }

    public static void handleSelectTargetOnMain(final SelectTargetPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }

            if (!GenericRegistryTag.isEligible(player, "coco")) {
                PacketDistributor.sendToPlayer(player, new SetPipTargetPayload(Optional.empty()));
                return;
            }

            Optional<UUID> requested = payload.target();
            if (requested.isEmpty()) {
                PacketDistributor.sendToPlayer(player, new SetPipTargetPayload(Optional.empty()));
                return;
            }

            UUID targetId = requested.get();
            Set<UUID> watchers = CocoSightScanService.getWatchers(player.getUUID());
            if (!watchers.contains(targetId)) {
                PacketDistributor.sendToPlayer(player, new SetPipTargetPayload(Optional.empty()));
                return;
            }

            PacketDistributor.sendToPlayer(player, new SetPipTargetPayload(Optional.of(targetId)));
        });
    }

    public static void handleTimelineDiffQueryOnMain(final CocoTimelineDiffQueryPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!isTimelineDiffEligible(player)) {
                PacketDistributor.sendToPlayer(player, new CocoTimelineDiffSyncPayload("", "", "", false, List.of()));
                return;
            }

            int radius = Config.COCO_SERVER.timelineDiffRadius.get();
            int limit = Config.COCO_SERVER.timelineDiffMaxEntries.get();
            BlockPos center = player.blockPosition();
            WorldGitService.DiffResult diff = WorldGitService.collectDiffToCurrent(
                    player.server,
                    payload.snapshotId(),
                    player.level().dimension().location(),
                    center,
                    radius,
                    limit);
            if (!diff.success()) {
                PacketDistributor.sendToPlayer(player, new CocoTimelineDiffSyncPayload(
                        payload.snapshotId(),
                        WorldGitService.getCurrentCommitId(player.server).orElse(""),
                        diff.reason(),
                        false,
                        List.of()));
                return;
            }

            List<CocoTimelineDiffSyncPayload.Entry> entries = diff.entries().stream()
                    .map(CocoServerPayloadHandler::toPayloadEntry)
                    .toList();
            PacketDistributor.sendToPlayer(player, new CocoTimelineDiffSyncPayload(
                    diff.selectedCommitId(),
                    diff.currentCommitId(),
                    "",
                    diff.truncated(),
                    entries));
        });
    }

    private static boolean isTimelineDiffEligible(ServerPlayer player) {
        return player != null
                && GenericRegistryTag.hasTag(player, "coco")
                && WitchFactorScoreboard.getStage(player) >= 5;
    }

    public static boolean isTimelineDiffEligibleForAutomation(ServerPlayer player) {
        return isTimelineDiffEligible(player);
    }

    private static CocoTimelineDiffSyncPayload.Entry toPayloadEntry(WorldGitService.DiffEntry entry) {
        return new CocoTimelineDiffSyncPayload.Entry(
                entry.key().dimension().toString(),
                entry.key().pos().getX(),
                entry.key().pos().getY(),
                entry.key().pos().getZ(),
                entry.kind().name(),
                describeSnapshot(entry.selectedSnapshot()),
                describeSnapshot(entry.currentSnapshot()));
    }

    private static String describeSnapshot(WorldGitService.BlockSnapshot snapshot) {
        if (snapshot == null) {
            return "";
        }
        return snapshot.state() + (snapshot.hasBlockEntityData() ? " + NBT" : "");
    }
}
