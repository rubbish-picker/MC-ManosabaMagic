package com.rubbishpicker.manosabamagic.common.mixin;

import org.spongepowered.asm.mixin.Mixin;
import org.spongepowered.asm.mixin.gen.Invoker;

import net.minecraft.world.entity.Entity;

@Mixin(Entity.class)
public interface EntitySharedFlagAccessor {
    @Invoker("setSharedFlag")
    void manosaba$setSharedFlag(int flag, boolean set);
}
