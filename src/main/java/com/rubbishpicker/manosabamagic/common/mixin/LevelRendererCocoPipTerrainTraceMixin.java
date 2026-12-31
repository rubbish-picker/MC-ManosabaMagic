package com.rubbishpicker.manosabamagic.common.mixin;

import com.rubbishpicker.manosabamagic.coco.client.pip.CocoPipRenderer;
import net.minecraft.client.renderer.LevelRenderer;
import net.minecraft.client.renderer.RenderType;
import org.joml.Matrix4f;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(LevelRenderer.class)
public abstract class LevelRendererCocoPipTerrainTraceMixin {
    @Inject(method = "renderSectionLayer", at = @At("HEAD"))
    private void manosabamagic$traceCocoPipTerrainLayerHead(RenderType renderType, double x, double y, double z,
            Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        CocoPipRenderer.traceTerrainLayer("head", renderType);
    }

    @Inject(method = "renderSectionLayer", at = @At("RETURN"))
    private void manosabamagic$traceCocoPipTerrainLayerReturn(RenderType renderType, double x, double y, double z,
            Matrix4f frustumMatrix, Matrix4f projectionMatrix, CallbackInfo ci) {
        CocoPipRenderer.traceTerrainLayer("return", renderType);
    }
}
