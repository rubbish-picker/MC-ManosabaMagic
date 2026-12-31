package com.rubbishpicker.manosabamagic.common.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.rubbishpicker.manosabamagic.coco.client.pip.CocoPipRenderer;

import net.minecraft.client.renderer.LevelRenderer;

@Mixin(LevelRenderer.class)
public class LevelRendererDisableOutlinesInPipMixin {
    @Inject(method = "shouldShowEntityOutlines", at = @At("HEAD"), cancellable = true)
    private void coco$disableEntityOutlinesInPip(CallbackInfoReturnable<Boolean> cir) {
        if (CocoPipRenderer.isRenderingPipPass()) {
            cir.setReturnValue(false);
        }
    }
}
