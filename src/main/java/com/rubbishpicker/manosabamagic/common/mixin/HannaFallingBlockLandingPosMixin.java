package com.rubbishpicker.manosabamagic.common.mixin;

import com.rubbishpicker.manosabamagic.hanna.HannaHairControlService;

import net.minecraft.core.BlockPos;
import net.minecraft.world.entity.item.FallingBlockEntity;
import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.injection.At;
import org.spongepowered.asm.mixin.injection.Inject;
import org.spongepowered.asm.mixin.injection.Redirect;
import org.spongepowered.asm.mixin.injection.callback.CallbackInfo;

@Mixin(FallingBlockEntity.class)
public abstract class HannaFallingBlockLandingPosMixin {
    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;blockPosition()Lnet/minecraft/core/BlockPos;"))
    private BlockPos manosabamagic$useHannaReleasedLandingPos(FallingBlockEntity falling) {
        return HannaHairControlService.resolveReleasedLandingPos(falling, falling.blockPosition());
    }

    @Redirect(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;onGround()Z"))
    private boolean manosabamagic$useHannaReleasedOnGround(FallingBlockEntity falling) {
        return HannaHairControlService.shouldReleasedBlockUseVanillaOnGround(falling, falling.onGround());
    }

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;spawnAtLocation(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/entity/item/ItemEntity;",
                    ordinal = 0))
    private void manosabamagic$logHannaSetBlockFailureDrop(CallbackInfo ci) {
        HannaHairControlService.logReleasedVanillaDrop(
                (FallingBlockEntity) (Object) this,
                "reference/minecraft/world/entity/item/FallingBlockEntity.java:200-203",
                "vanilla setBlock returned false after flag2 && flag4");
    }

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;spawnAtLocation(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/entity/item/ItemEntity;",
                    ordinal = 1))
    private void manosabamagic$logHannaConditionFailureDrop(CallbackInfo ci) {
        HannaHairControlService.logReleasedVanillaDrop(
                (FallingBlockEntity) (Object) this,
                "reference/minecraft/world/entity/item/FallingBlockEntity.java:205-209",
                "vanilla placement conditions failed (!flag2 || !flag4)");
    }

    @Inject(
            method = "tick",
            at = @At(
                    value = "INVOKE",
                    target = "Lnet/minecraft/world/entity/item/FallingBlockEntity;spawnAtLocation(Lnet/minecraft/world/level/ItemLike;)Lnet/minecraft/world/entity/item/ItemEntity;",
                    ordinal = 2))
    private void manosabamagic$logHannaTimeoutDrop(CallbackInfo ci) {
        HannaHairControlService.logReleasedVanillaDrop(
                (FallingBlockEntity) (Object) this,
                "reference/minecraft/world/entity/item/FallingBlockEntity.java:217-224",
                "vanilla timeout/out-of-world drop");
    }
}
