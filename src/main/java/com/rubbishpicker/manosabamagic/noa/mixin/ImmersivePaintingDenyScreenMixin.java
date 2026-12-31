package com.rubbishpicker.manosabamagic.noa.mixin;

import com.rubbishpicker.manosabamagic.common.client.GenericClientState;
import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.Screen;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Pseudo
@Mixin(targets = "net.conczin.immersive_paintings.client.gui.ImmersivePaintingScreen")
public abstract class ImmersivePaintingDenyScreenMixin {
    @Inject(method = "init", at = @At("HEAD"), cancellable = true)
    private void manosabamagic$denyScreenIfNoTag(CallbackInfo ci) {
        // 只在“已经同步且明确无权限”的情况下关闭，避免客户端标签不同步导致误判
        if (!GenericClientState.isKnownTag("noa")) {
            return;
        }
        if (GenericClientState.hasTag("noa")) {
            return;
        }

        ci.cancel();
        Minecraft.getInstance().setScreen((Screen) null);
    }
}
