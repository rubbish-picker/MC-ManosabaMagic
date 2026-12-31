package com.rubbishpicker.manosabamagic.leia.client;

import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.common.registry.ModBlocks;

import net.minecraft.client.Minecraft;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;

public final class LeiaGazeMarkerRenderEvents {
    private LeiaGazeMarkerRenderEvents() {
    }

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null
                || !CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.LEIA, "leia")) {
            return;
        }

        Vec3 marker = LeiaClientEvents.getPreviewMarkerPos(mc);
        if (marker == null) {
            marker = LeiaClientState.getMarkerPos();
        }
        if (marker == null) {
            return;
        }

        long tick = mc.level.getGameTime();
        double radius = LeiaClientState.isPlacingMarker() ? 0.24D : 0.17D;
        double bob = Math.sin((tick % 40L) * 0.314159265D) * 0.035D;

        mc.level.addParticle(ModBlocks.LEIA_GAZE_MARKER.get(), marker.x, marker.y + bob, marker.z,
                0.0D, 0.0D, 0.0D);
        for (int i = 0; i < 8; i++) {
            double angle = tick * 0.18D + i * (Math.PI / 4.0D);
            double x = marker.x + Math.cos(angle) * radius;
            double z = marker.z + Math.sin(angle) * radius;
            double y = marker.y + bob + Math.sin(angle * 2.0D) * 0.035D;
            mc.level.addParticle(ModBlocks.LEIA_GAZE_MARKER.get(), x, y, z, 0.0D, 0.0D, 0.0D);
        }
    }
}
