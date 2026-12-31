package com.rubbishpicker.manosabamagic.leia.client;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.KeyMappings;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CurrentCharacterClientRole;
import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaClearGazeMarkerPayload;
import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaCastPayload;
import com.rubbishpicker.manosabamagic.leia.network.payload.LeiaPlaceGazeMarkerPayload;
import com.rubbishpicker.manosabamagic.leia.type.LeiaCastAction;

import net.minecraft.client.Minecraft;
import net.minecraft.util.Mth;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientTickEvent;
import net.neoforged.neoforge.client.event.InputEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class LeiaClientEvents {
    private LeiaClientEvents() {
    }

    private static int holdTicks = 0;
    private static boolean wasKeyDown = false;
    private static boolean aoeStarted = false;
    private static long localSingleCooldownEndTick = 0L;
    private static int localSingleCooldownDurationTicks = 0;
    private static long localAoeCooldownEndTick = 0L;
    private static int localAoeCooldownDurationTicks = 0;

    @SubscribeEvent
    public static void onClientTick(ClientTickEvent.Post event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.player == null) {
            return;
        }

        applyIncomingGazePull(mc);

        if (mc.level == null
                || !CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.LEIA, "leia")) {
            resetCastState(true);
            LeiaClientState.resetTransientState();
            clearCooldowns();
            return;
        }
        if (KeyMappings.USE_MAGIC == null || KeyMappings.AUX_MAGIC == null) {
            return;
        }
        if (mc.screen != null) {
            resetCastState(true);
            LeiaClientState.setPlacingMarker(false);
            return;
        }

        while (KeyMappings.AUX_MAGIC.consumeClick()) {
            handleAuxMagicKey();
        }
        if (LeiaClientState.isPlacingMarker()) {
            resetCastState(true);
            wasKeyDown = KeyMappings.USE_MAGIC.isDown();
            return;
        }

        boolean keyDown = KeyMappings.USE_MAGIC.isDown();
        long nowTick = mc.level.getGameTime();
        int threshold = Math.max(1, Config.LEIA_SERVER.longPressThresholdTicks.get());
        if (keyDown) {
            if (nowTick >= localAoeCooldownEndTick) {
                holdTicks++;
            } else {
                holdTicks = 0;
            }
            if (!aoeStarted && holdTicks >= threshold && nowTick >= localAoeCooldownEndTick) {
                startAoeCooldown(nowTick);
                PacketDistributor.sendToServer(new LeiaCastPayload(LeiaCastAction.AOE_START));
                aoeStarted = true;
            }
        } else if (wasKeyDown) {
            if (aoeStarted) {
                PacketDistributor.sendToServer(new LeiaCastPayload(LeiaCastAction.AOE_STOP));
            } else if (holdTicks > 0 && nowTick >= localSingleCooldownEndTick) {
                startSingleCooldown(nowTick);
                PacketDistributor.sendToServer(new LeiaCastPayload(LeiaCastAction.SINGLE));
            }
            holdTicks = 0;
            aoeStarted = false;
        }

        wasKeyDown = keyDown;
    }

    @SubscribeEvent
    public static void onMouseScroll(InputEvent.MouseScrollingEvent event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.screen != null) {
            return;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.LEIA, "leia")) {
            return;
        }
        if (!LeiaClientState.isPlacingMarker()) {
            return;
        }

        double dy = event.getScrollDeltaY();
        if (dy == 0.0D) {
            return;
        }

        LeiaClientState.adjustMarkerDistance(dy > 0.0D ? 1 : -1);
        event.setCanceled(true);
    }

    @SubscribeEvent
    public static void onInteractionKey(InputEvent.InteractionKeyMappingTriggered event) {
        Minecraft mc = Minecraft.getInstance();
        if (mc.level == null || mc.player == null || mc.screen != null) {
            return;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.LEIA, "leia")) {
            return;
        }
        if (!LeiaClientState.isPlacingMarker() || !event.isUseItem()) {
            return;
        }

        Vec3 marker = computeMarkerPos(mc);
        LeiaClientState.setMarkerPos(marker);
        LeiaClientState.setPlacingMarker(false);
        PacketDistributor.sendToServer(new LeiaPlaceGazeMarkerPayload(marker.x, marker.y, marker.z));
        event.setCanceled(true);
    }

    public static Vec3 getPreviewMarkerPos(Minecraft mc) {
        if (mc == null || mc.player == null || !LeiaClientState.isPlacingMarker()) {
            return null;
        }
        return computeMarkerPos(mc);
    }

    private static void handleAuxMagicKey() {
        if (LeiaClientState.isPlacingMarker()) {
            LeiaClientState.setPlacingMarker(false);
            if (LeiaClientState.hasMarker()) {
                LeiaClientState.clearMarker();
                PacketDistributor.sendToServer(new LeiaClearGazeMarkerPayload());
            }
            return;
        }

        LeiaClientState.setPlacingMarker(true);
    }

    private static Vec3 computeMarkerPos(Minecraft mc) {
        Vec3 eye = mc.player.getEyePosition();
        Vec3 look = mc.player.getLookAngle();
        return eye.add(look.scale(LeiaClientState.getMarkerDistance()));
    }

    private static void applyIncomingGazePull(Minecraft mc) {
        if (LeiaClientState.getForcedTicks() <= 0) {
            return;
        }
        float factor = Mth.clamp(LeiaClientState.getForcedStrength(), 0.01F, 1.0F);
        float nextYaw = lerpRotation(mc.player.getYRot(), LeiaClientState.getForcedYaw(), factor);
        float nextPitch = lerpRotation(mc.player.getXRot(), LeiaClientState.getForcedPitch(), factor);
        mc.player.setYRot(nextYaw);
        mc.player.setYHeadRot(nextYaw);
        mc.player.setXRot(nextPitch);
        LeiaClientState.tickForced();
    }

    private static float lerpRotation(float current, float target, float factor) {
        float delta = target - current;
        while (delta < -180.0F) {
            delta += 360.0F;
        }
        while (delta >= 180.0F) {
            delta -= 360.0F;
        }
        return current + delta * factor;
    }

    public static float getCastChargeProgress(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) {
            return 0.0f;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.LEIA, "leia")) {
            return 0.0f;
        }
        if (aoeStarted || holdTicks <= 0 || mc.level.getGameTime() < localAoeCooldownEndTick) {
            return 0.0f;
        }

        int threshold = Math.max(1, Config.LEIA_SERVER.longPressThresholdTicks.get());
        return Mth.clamp(holdTicks / (float) threshold, 0.0f, 1.0f);
    }

    public static float getCooldownProgress(Minecraft mc) {
        if (mc == null || mc.level == null || mc.player == null) {
            return 0.0f;
        }
        if (!CurrentCharacterClientRole.isCurrentRole(mc, RegisterService.CharacterTag.LEIA, "leia")) {
            return 0.0f;
        }

        long nowTick = mc.level.getGameTime();
        long singleRemaining = Math.max(0L, localSingleCooldownEndTick - nowTick);
        long aoeRemaining = Math.max(0L, localAoeCooldownEndTick - nowTick);
        if (singleRemaining <= 0L && aoeRemaining <= 0L) {
            return 0.0f;
        }

        if (aoeRemaining >= singleRemaining && localAoeCooldownDurationTicks > 0) {
            return Mth.clamp(aoeRemaining / (float) localAoeCooldownDurationTicks, 0.0f, 1.0f);
        }
        if (localSingleCooldownDurationTicks > 0) {
            return Mth.clamp(singleRemaining / (float) localSingleCooldownDurationTicks, 0.0f, 1.0f);
        }
        return 0.0f;
    }

    private static void resetCastState(boolean sendStop) {
        if (sendStop && aoeStarted) {
            PacketDistributor.sendToServer(new LeiaCastPayload(LeiaCastAction.AOE_STOP));
        }
        holdTicks = 0;
        wasKeyDown = false;
        aoeStarted = false;
    }

    private static void clearCooldowns() {
        localSingleCooldownEndTick = 0L;
        localSingleCooldownDurationTicks = 0;
        localAoeCooldownEndTick = 0L;
        localAoeCooldownDurationTicks = 0;
    }

    private static void startSingleCooldown(long nowTick) {
        localSingleCooldownDurationTicks = Math.max(0, Config.LEIA_SERVER.singleCooldownTicks.get());
        if (localSingleCooldownDurationTicks > 0) {
            localSingleCooldownEndTick = nowTick + localSingleCooldownDurationTicks;
        }
    }

    private static void startAoeCooldown(long nowTick) {
        localAoeCooldownDurationTicks = Math.max(0, Config.LEIA_SERVER.aoeCooldownTicks.get());
        if (localAoeCooldownDurationTicks > 0) {
            localAoeCooldownEndTick = nowTick + localAoeCooldownDurationTicks;
        }
    }
}
