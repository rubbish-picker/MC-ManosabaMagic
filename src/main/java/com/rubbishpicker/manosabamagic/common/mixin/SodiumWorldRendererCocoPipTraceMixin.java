package com.rubbishpicker.manosabamagic.common.mixin;

import com.rubbishpicker.manosabamagic.coco.client.pip.CocoPipRenderer;
import net.caffeinemc.mods.sodium.client.render.SodiumWorldRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.viewport.Viewport;
import net.minecraft.client.Camera;
import net.minecraft.client.renderer.RenderType;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = SodiumWorldRenderer.class, remap = false)
public abstract class SodiumWorldRendererCocoPipTraceMixin {
    @Inject(method = "setupTerrain", at = @At("HEAD"))
    private void manosabamagic$traceCocoPipSetupTerrainHead(Camera camera, Viewport viewport,
            boolean spectator, boolean updateChunksImmediately, CallbackInfo ci) {
        CocoPipRenderer.traceSodiumWorldSetup("head", this, camera, viewport);
    }

    @Inject(method = "setupTerrain", at = @At("RETURN"))
    private void manosabamagic$traceCocoPipSetupTerrainReturn(Camera camera, Viewport viewport,
            boolean spectator, boolean updateChunksImmediately, CallbackInfo ci) {
        CocoPipRenderer.traceSodiumWorldSetup("return", this, camera, viewport);
    }

    @Inject(method = "drawChunkLayer", at = @At("HEAD"))
    private void manosabamagic$traceCocoPipDrawChunkLayerHead(RenderType renderType,
            ChunkRenderMatrices matrices, double x, double y, double z, CallbackInfo ci) {
        CocoPipRenderer.traceSodiumWorldDrawLayer("head", this, renderType, matrices, x, y, z);
    }

    @Inject(method = "drawChunkLayer", at = @At("RETURN"))
    private void manosabamagic$traceCocoPipDrawChunkLayerReturn(RenderType renderType,
            ChunkRenderMatrices matrices, double x, double y, double z, CallbackInfo ci) {
        CocoPipRenderer.traceSodiumWorldDrawLayer("return", this, renderType, matrices, x, y, z);
    }
}
