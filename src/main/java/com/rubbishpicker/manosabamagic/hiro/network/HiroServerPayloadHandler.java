package com.rubbishpicker.manosabamagic.hiro.network;

import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.hiro.HiroTimelineService;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineCreateSnapshotPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineExecuteRewindPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineQueryPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineRenamePayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineRewindPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineSetNextPayload;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.neoforge.network.handling.IPayloadContext;

public final class HiroServerPayloadHandler {
    private HiroServerPayloadHandler() {
    }

    public static void handleQueryOnMain(final HiroTimelineQueryPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (GenericRegistryTag.hasTag(player, "hiro")) {
                HiroTimelineService.sendTimelineSync(player, "");
                return;
            }
            if (GenericRegistryTag.hasTag(player, "coco") && WitchFactorScoreboard.getStage(player) >= 5) {
                HiroTimelineService.sendTimelineReadOnlySync(player, "");
            }
        });
    }

    public static void handleRenameOnMain(final HiroTimelineRenamePayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!GenericRegistryTag.hasTag(player, "hiro")) {
                return;
            }

            boolean renamed = HiroTimelineService.renameSnapshot(player.server, payload.snapshotId(),
                    payload.message());
            HiroTimelineService.sendTimelineSync(player, renamed ? "已更新节点名称" : "更新节点名称失败");
        });
    }

    public static void handleSetNextOnMain(final HiroTimelineSetNextPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!GenericRegistryTag.hasTag(player, "hiro")) {
                return;
            }

            HiroTimelineService.setNextSnapshotMessage(player.server, payload.message());
            HiroTimelineService.sendTimelineSync(player,
                    payload.message() == null || payload.message().isBlank() ? "已清空下一次提交名" : "已更新下一次提交名");
        });
    }

    public static void handleCreateSnapshotOnMain(final HiroTimelineCreateSnapshotPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!GenericRegistryTag.hasTag(player, "hiro")) {
                return;
            }

            String snapshotId = HiroTimelineService.createManualSnapshot(player.server, payload.message());
            HiroTimelineService.sendTimelineSync(player, snapshotId.isBlank() ? "新增节点失败" : "已新增节点");
        });
    }

    public static void handleRewindOnMain(final HiroTimelineRewindPayload payload, final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!GenericRegistryTag.hasTag(player, "hiro")) {
                return;
            }

            if (payload.snapshotId() == null || payload.snapshotId().isBlank()) {
                HiroTimelineService.setSelectedRollbackSnapshotId(player.server, "");
                HiroTimelineService.sendTimelineSync(player, "");
                return;
            }

            if (!HiroTimelineService.canPlayerSelectRollbackTarget(player, payload.snapshotId())) {
                HiroTimelineService.sendTimelineSync(player, "");
                return;
            }

            HiroTimelineService.setSelectedRollbackSnapshotId(player.server, payload.snapshotId());
            HiroTimelineService.sendTimelineSync(player, "");
        });
    }

    public static void handleExecuteRewindOnMain(final HiroTimelineExecuteRewindPayload payload,
            final IPayloadContext context) {
        context.enqueueWork(() -> {
            if (!(context.player() instanceof ServerPlayer player)) {
                return;
            }
            if (!GenericRegistryTag.hasTag(player, "hiro")) {
                return;
            }

            boolean scheduled = HiroTimelineService.requestTimelineRollback(player, "hiro-panel");
            if (!scheduled) {
                HiroTimelineService.sendTimelineSync(player, "回溯启动失败");
            }
        });
    }
}
