package com.rubbishpicker.manosabamagic.common.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.rubbishpicker.manosabamagic.worldgit.WorldGitService;

import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.chunk.LevelChunk;

@Mixin(LevelChunk.class)
public abstract class WorldGitLevelChunkMixin {
    @Inject(method = "setBlockEntity", at = @At("TAIL"))
    private void manosabamagic$worldgitObserveBlockEntity(BlockEntity blockEntity, CallbackInfo ci) {
        WorldGitService.observeBlockEntity(blockEntity);
    }
}
