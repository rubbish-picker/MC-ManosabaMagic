package com.rubbishpicker.manosabamagic.ema.client;

import com.rubbishpicker.manosabamagic.common.client.GenericClientState;

import java.util.Optional;
import java.util.UUID;

public final class EmaClientState {
    private EmaClientState() {
    }

    // The current target the local player is staring at
    private static Optional<UUID> currentTarget = Optional.empty();
    private static Optional<UUID> killerPaintTarget = Optional.empty();
    private static float killerPaintProgress = 0.0f;

    public static Optional<UUID> getCurrentTarget() {
        return currentTarget;
    }

    public static void setCurrentTarget(Optional<UUID> target) {
        currentTarget = target;
    }

    public static Optional<UUID> getKillerPaintTarget() {
        return killerPaintTarget;
    }

    public static float getKillerPaintProgress() {
        return killerPaintProgress;
    }

    public static void updateKillerPaint(UUID target, float progress) {
        killerPaintTarget = Optional.ofNullable(target);
        killerPaintProgress = Math.max(0.0f, Math.min(1.0f, progress));
    }

    public static void clearKillerPaint() {
        killerPaintTarget = Optional.empty();
        killerPaintProgress = 0.0f;
    }

    public static boolean isKnownEmaTag() {
        return GenericClientState.isKnownTag("ema");
    }

    public static boolean hasEmaTag() {
        return GenericClientState.hasTag("ema");
    }

    public static void setEmaTag(boolean hasTag) {
        GenericClientState.setTag("ema", hasTag);
    }
}
