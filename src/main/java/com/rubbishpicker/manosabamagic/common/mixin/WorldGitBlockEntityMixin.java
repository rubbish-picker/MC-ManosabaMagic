package com.rubbishpicker.manosabamagic.common.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

import com.rubbishpicker.manosabamagic.worldgit.WorldGitService;

import net.minecraft.world.level.block.entity.BlockEntity;

@Mixin(BlockEntity.class)
public abstract class WorldGitBlockEntityMixin {
    @Inject(method = "setChanged", at = @At("HEAD"))
    private void manosabamagic$worldgitMarkBlockEntityChanged(CallbackInfo ci) {
        WorldGitService.markBlockEntityChanged((BlockEntity) (Object) this);
    }
}
