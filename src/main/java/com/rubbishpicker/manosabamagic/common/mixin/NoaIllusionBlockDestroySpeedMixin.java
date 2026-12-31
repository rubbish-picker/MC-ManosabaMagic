package com.rubbishpicker.manosabamagic.common.mixin;

import com.rubbishpicker.manosabamagic.common.registry.ModBlocks;
import com.rubbishpicker.manosabamagic.noa.NoaIdentity;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.BlockGetter;
import net.minecraft.world.level.block.state.BlockBehaviour;
import net.minecraft.world.level.block.state.BlockState;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(BlockBehaviour.class)
public abstract class NoaIllusionBlockDestroySpeedMixin {
    private static final float NOA_DESTROY_PROGRESS_PER_TICK = 1.0F / 20.0F;
    private static final float DEFAULT_DESTROY_PROGRESS_PER_TICK = 1.0F / 100.0F;

    @Inject(method = "getDestroyProgress", at = @At("HEAD"), cancellable = true)
    private void manosabamagic$adjustNoaIllusionDestroyProgress(BlockState state, Player player,
            BlockGetter level, BlockPos pos, CallbackInfoReturnable<Float> cir) {
        if (state == null || player == null || !ModBlocks.isNoaIllusionBlock(state.getBlock())) {
            return;
        }
        if (NoaIdentity.isNoa(player)) {
            cir.setReturnValue(NOA_DESTROY_PROGRESS_PER_TICK);
        } else {
            cir.setReturnValue(DEFAULT_DESTROY_PROGRESS_PER_TICK);
        }
    }
}
