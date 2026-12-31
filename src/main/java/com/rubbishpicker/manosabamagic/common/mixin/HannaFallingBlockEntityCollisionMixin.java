package com.rubbishpicker.manosabamagic.common.mixin;

import com.rubbishpicker.manosabamagic.hanna.HannaHairControlService;

import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.item.FallingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Mixin(Entity.class)
public abstract class HannaFallingBlockEntityCollisionMixin {
    @Inject(method = "canBeCollidedWith", at = @At("HEAD"), cancellable = true)
    private void manosabamagic$hannaFallingBlockCanBeCollidedWith(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof FallingBlockEntity falling
                && HannaHairControlService.isHannaFallingBlockCollidable(falling)) {
            cir.setReturnValue(true);
        }
    }

    @Inject(method = "isPushable", at = @At("HEAD"), cancellable = true)
    private void manosabamagic$hannaFallingBlockIsPushable(CallbackInfoReturnable<Boolean> cir) {
        if ((Object) this instanceof FallingBlockEntity falling
                && HannaHairControlService.isHannaFallingBlockCollidable(falling)) {
            cir.setReturnValue(true);
        }
    }
}
