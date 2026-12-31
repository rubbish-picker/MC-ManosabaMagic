package com.rubbishpicker.manosabamagic.meruru;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.worldgit.WorldGitService;
import com.rubbishpicker.manosabamagic.worldgit.WorldGitService.RewindResult;

import net.minecraft.core.BlockPos;
import net.minecraft.network.chat.Component;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

public final class MeruruWorldgitService {
    private MeruruWorldgitService() {
    }

    public static RewindResult castRewindBlock(ServerPlayer caster, BlockPos pos) {
        if (caster == null || pos == null || !(caster.level() instanceof ServerLevel level)) {
            return RewindResult.failed("missing-caster-or-pos");
        }
        double range = Config.MERURU_SERVER.singleRange.get();
        if (caster.getEyePosition().distanceTo(Vec3.atCenterOf(pos)) > range + 1.0D) {
            return RewindResult.failed("out-of-range");
        }
        RewindResult result = WorldGitService.rewindBlockToPreviousCommit(level, pos, "meruru:" + caster.getGameProfile().getName());
        if (result.applied()) {
            caster.displayClientMessage(Component.literal("……时间轻轻倒回了一点。"), true);
        } else {
            caster.displayClientMessage(Component.literal("……没有找到可回溯的痕迹。"), true);
        }
        return result;
    }

    public static RewindResult rewindBlockForAutomation(ServerLevel level, BlockPos pos, String source) {
        return WorldGitService.rewindBlockToPreviousCommit(level, pos, source);
    }
}
