package com.rubbishpicker.manosabamagic.noa.client;

import java.util.Optional;

import com.rubbishpicker.manosabamagic.common.KeyMappings;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaLiquidAdjustDistancePayload;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaLiquidToggleCarryPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class NoaLiquidClientEvents {
    private NoaLiquidClientEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        LocalPlayer player = mc.player;
        if (mc.level == null || player == null) {
            return;
        }

        if (KeyMappings.USE_MAGIC == null) {
            return;
        }

        if (mc.screen != null) {
            return;
        }

        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.NOA, "noa")) {
            return;
        }

        if (!KeyMappings.USE_MAGIC.consumeClick()) {
            return;
        }

        Optional<net.minecraft.core.BlockPos> target = findSourceFluidUnderCrosshair(mc, player);

        PacketDistributor.sendToServer(new NoaLiquidToggleCarryPayload(target));
    }

    private static Optional<net.minecraft.core.BlockPos> findSourceFluidUnderCrosshair(Minecraft mc,
            LocalPlayer player) {
        double reach = 5.0D;
        try {
            // 1.21.x: player reach is driven by attributes; prefer the actual runtime
            // value.
            reach = player.blockInteractionRange();
        } catch (Throwable ignored) {
        }

        // IMPORTANT: mc.hitResult can be computed with fluid picking disabled depending
        // on
        // settings/context, which causes aiming at water to hit the block under it.
        // Do an explicit pick with fluids enabled.
        HitResult hit;
        try {
            hit = player.pick(reach, 0.0F, true);
        } catch (Throwable t) {
            // Ultra defensive fallback: manual clip with fluids enabled.
            hit = player.level().clip(new ClipContext(
                    player.getEyePosition(),
                    player.getEyePosition().add(player.getLookAngle().scale(reach)),
                    ClipContext.Block.OUTLINE,
                    ClipContext.Fluid.ANY,
                    player));
        }

        if (hit instanceof BlockHitResult bhr && hit.getType() == HitResult.Type.BLOCK) {
            var pos = bhr.getBlockPos();
            var state = mc.level.getBlockState(pos);
            var fluid = state.getFluidState();
            if (!fluid.isEmpty() && fluid.isSource()) {
                return Optional.of(pos);
            }
        }

        return Optional.empty();
    }

    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null) {
            return;
        }
        if (mc.screen != null) {
            return;
        }

        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.NOA, "noa")) {
            return;
        }

        if (!NoaLiquidClientState.isCarrying()) {
            return;
        }

        double dy = event.getScrollDeltaY();
        if (dy == 0.0) {
            return;
        }

        int step = dy > 0 ? 1 : -1;
        event.setCanceled(true);
        PacketDistributor.sendToServer(new NoaLiquidAdjustDistancePayload(step));
    }
}
