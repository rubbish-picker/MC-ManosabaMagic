package com.rubbishpicker.manosabamagic.common.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Mutable;
import org.spongepowered.asm.mixin.gen.Accessor;

import com.mojang.blaze3d.pipeline.RenderTarget;

import net.minecraft.client.Minecraft;

@Mixin(Minecraft.class)
public interface MinecraftMainTargetAccessor {
    @Accessor("mainRenderTarget")
    RenderTarget cocoGetMainRenderTarget();

    @Mutable
    @Accessor("mainRenderTarget")
    void cocoSetMainRenderTarget(RenderTarget target);
}
