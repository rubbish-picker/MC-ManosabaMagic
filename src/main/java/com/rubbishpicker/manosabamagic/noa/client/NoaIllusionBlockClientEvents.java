package com.rubbishpicker.manosabamagic.noa.client;

import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.common.registry.ModBlocks;

import net.minecraft.client.Minecraft;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.BlockHitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.RenderHighlightEvent;

public final class NoaIllusionBlockClientEvents {
    private NoaIllusionBlockClientEvents() {
    }

    @SubscribeEvent
    public static void onRenderBlockHighlight(RenderHighlightEvent.Block event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }

        BlockHitResult hit = event.getTarget();
        BlockState state = mc.level.getBlockState(hit.getBlockPos());
        if (!ModBlocks.isNoaIllusionBlock(state.getBlock())) {
            return;
        }

        if (!isLocalNoa(mc)) {
            event.setCanceled(true);
        }
    }

    private static boolean isLocalNoa(Minecraft mc) {
        return CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.NOA, "noa");
    }
}
