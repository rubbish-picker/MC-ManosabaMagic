package com.rubbishpicker.manosabamagic.common.mixin;

import com.rubbishpicker.manosabamagic.coco.client.pip.CocoPipRenderer;
import net.caffeinemc.mods.sodium.client.gl.device.CommandList;
import net.caffeinemc.mods.sodium.client.render.chunk.ChunkRenderMatrices;
import net.caffeinemc.mods.sodium.client.render.chunk.DefaultChunkRenderer;
import net.caffeinemc.mods.sodium.client.render.chunk.lists.ChunkRenderListIterable;
import net.caffeinemc.mods.sodium.client.render.chunk.terrain.TerrainRenderPass;
import net.caffeinemc.mods.sodium.client.render.viewport.CameraTransform;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(value = DefaultChunkRenderer.class, remap = false)
public abstract class SodiumDefaultChunkRendererOffscreenPipMixin {
    @Inject(method = "render", at = @At("HEAD"))
    private void manosabamagic$traceCocoPipSodiumChunkRenderHead(ChunkRenderMatrices matrices,
            CommandList commandList, ChunkRenderListIterable renderLists, TerrainRenderPass pass,
            CameraTransform camera, CallbackInfo ci) {
        CocoPipRenderer.traceSodiumDefaultChunkRender("head", this, pass, renderLists, camera, matrices);
    }

    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;executeDrawBatch(Lnet/caffeinemc/mods/sodium/client/gl/device/CommandList;Lnet/caffeinemc/mods/sodium/client/gl/tessellation/GlTessellation;Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;)V"))
    private void manosabamagic$traceCocoPipSodiumChunkDrawBatch(ChunkRenderMatrices matrices, CommandList commandList,
            ChunkRenderListIterable renderLists, TerrainRenderPass pass, CameraTransform camera, CallbackInfo ci) {
        CocoPipRenderer.traceSodiumDefaultChunkRender("drawBatchBefore", this, pass, renderLists, camera, matrices);
    }

    @Inject(
            method = "render",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/caffeinemc/mods/sodium/client/render/chunk/DefaultChunkRenderer;executeDrawBatch(Lnet/caffeinemc/mods/sodium/client/gl/device/CommandList;Lnet/caffeinemc/mods/sodium/client/gl/tessellation/GlTessellation;Lnet/caffeinemc/mods/sodium/client/gl/device/MultiDrawBatch;)V",
                    shift = At.Shift.AFTER))
    private void manosabamagic$traceCocoPipSodiumChunkDrawBatchAfter(ChunkRenderMatrices matrices,
            CommandList commandList, ChunkRenderListIterable renderLists, TerrainRenderPass pass,
            CameraTransform camera, CallbackInfo ci) {
        CocoPipRenderer.traceSodiumDefaultChunkRender("drawBatchAfter", this, pass, renderLists, camera, matrices);
    }
}
