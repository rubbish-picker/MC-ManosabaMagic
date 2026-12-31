package com.rubbishpicker.manosabamagic.noa.mixin;

import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.client.GenericClientState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.context.UseOnContext;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.conczin.immersive_paintings.item.ImmersivePaintingItem")
public abstract class ImmersivePaintingItemDenyUseMixin {
    @Inject(method = "useOn(Lnet/minecraft/world/item/context/UseOnContext;)Lnet/minecraft/world/InteractionResult;", at = @At("HEAD"), cancellable = true)
    private void manosabamagic$denyUseOn(UseOnContext context, CallbackInfoReturnable<InteractionResult> cir) {
        Player player = context.getPlayer();
        if (player == null) {
            return;
        }

        // Client-side prediction: only block when we are sure player is NOT eligible.
        if (!(player instanceof ServerPlayer)) {
            if (GenericClientState.isKnownTag("noa") && !GenericClientState.hasTag("noa")) {
                cir.setReturnValue(InteractionResult.FAIL);
            }
            return;
        }

        if (!GenericRegistryTag.hasTag(player, "noa")) {
            cir.setReturnValue(InteractionResult.FAIL);
        }
    }
}
