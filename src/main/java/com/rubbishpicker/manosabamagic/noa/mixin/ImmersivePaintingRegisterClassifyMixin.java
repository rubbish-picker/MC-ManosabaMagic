package com.rubbishpicker.manosabamagic.noa.mixin;

import java.awt.image.BufferedImage;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

import com.rubbishpicker.manosabamagic.noa.ml.NoaOnnxImageClassifier;
import com.rubbishpicker.manosabamagic.noa.NoaPaintingMemoryRegistry;

import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.entity.player.Player;

@Pseudo
@Mixin(targets = "net.conczin.immersive_paintings.network.payload.c2s.PaintingRegisterPayload")
public abstract class ImmersivePaintingRegisterClassifyMixin {

    @Inject(method = "handle(Lnet/minecraft/world/entity/player/Player;Ljava/awt/image/BufferedImage;Lnet/conczin/immersive_paintings/Painting;)Lnet/minecraft/resources/ResourceLocation;", at = @At("RETURN"))
    private static void manosabamagic$onRegisterHandle(Player player, BufferedImage image, @Coerce Object painting,
            CallbackInfoReturnable<ResourceLocation> cir) {
        ResourceLocation motive = cir.getReturnValue();
        if (motive == null || image == null) {
            return;
        }
        NoaPaintingMemoryRegistry.recordRegisteredPainting(player, motive);
        NoaOnnxImageClassifier.classifyAndCache(player, motive, image);
    }
}
