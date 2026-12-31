package com.rubbishpicker.manosabamagic.noa.mixin;

import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.client.GenericClientState;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.entity.player.Player;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.Pseudo;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfoReturnable;

@Pseudo
@Mixin(targets = "net.conczin.immersive_paintings.entity.ImmersivePaintingEntity")
public abstract class ImmersivePaintingEntityDenyInteractMixin {
    @Inject(method = "interact(Lnet/minecraft/world/entity/player/Player;Lnet/minecraft/world/InteractionHand;)Lnet/minecraft/world/InteractionResult;", at = @At("HEAD"), cancellable = true)
    private void manosabamagic$denyInteract(Player player, InteractionHand hand,
            CallbackInfoReturnable<InteractionResult> cir) {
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
