package com.rubbishpicker.manosabamagic.noa.mixin;

import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.Coerce;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

/**
 * 兜底：即使有其它方式触发了网络包，也会在服务端拒绝。
 * 注意：不拦截 ImageRequestPayload（否则无标签玩家可能看不到他人画作贴图）。
 */
public final class ImmersivePaintingPayloadDenyMixin {

    @Pseudo
    @Mixin(targets = "net.conczin.immersive_paintings.network.payload.c2s.PaintingEditPayload")
    public static abstract class PaintingEdit {
        @Inject(method = "handle(Lnet/minecraft/world/entity/player/Player;Lnet/conczin/immersive_paintings/network/payload/ImmersivePayload$Runner;)V", at = @At("HEAD"), cancellable = true)
        private void manosabamagic$deny(Player player, @Coerce Object runner, CallbackInfo ci) {
            if (!(player instanceof ServerPlayer)) {
                return;
            }
            if (GenericRegistryTag.hasTag(player, "noa")) {
                return;
            }
            ci.cancel();
        }
    }

    @Pseudo
    @Mixin(targets = "net.conczin.immersive_paintings.network.payload.c2s.PaintingDeletePayload")
    public static abstract class PaintingDelete {
        @Inject(method = "handle(Lnet/minecraft/world/entity/player/Player;Lnet/conczin/immersive_paintings/network/payload/ImmersivePayload$Runner;)V", at = @At("HEAD"), cancellable = true)
        private void manosabamagic$deny(Player player, @Coerce Object runner, CallbackInfo ci) {
            if (!(player instanceof ServerPlayer)) {
                return;
            }
            if (GenericRegistryTag.hasTag(player, "noa")) {
                return;
            }
            ci.cancel();
        }
    }

    @Pseudo
    @Mixin(targets = "net.conczin.immersive_paintings.network.payload.c2s.PaintingRegisterPayload")
    public static abstract class PaintingRegister {
        @Inject(method = "handle(Lnet/minecraft/world/entity/player/Player;Lnet/conczin/immersive_paintings/network/payload/ImmersivePayload$Runner;)V", at = @At("HEAD"), cancellable = true)
        private void manosabamagic$deny(Player player, @Coerce Object runner, CallbackInfo ci) {
            if (!(player instanceof ServerPlayer)) {
                return;
            }
            if (GenericRegistryTag.hasTag(player, "noa")) {
                return;
            }
            ci.cancel();
        }
    }

    @Pseudo
    @Mixin(targets = "net.conczin.immersive_paintings.network.payload.c2s.ImageUploadPayload")
    public static abstract class ImageUpload {
        @Inject(method = "handle(Lnet/minecraft/world/entity/player/Player;Lnet/conczin/immersive_paintings/network/payload/ImmersivePayload$Runner;)V", at = @At("HEAD"), cancellable = true)
        private void manosabamagic$deny(Player player, @Coerce Object runner, CallbackInfo ci) {
            if (!(player instanceof ServerPlayer)) {
                return;
            }
            if (GenericRegistryTag.hasTag(player, "noa")) {
                return;
            }
            ci.cancel();
        }
    }
}
