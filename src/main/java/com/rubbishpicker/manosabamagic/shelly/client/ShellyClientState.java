package com.rubbishpicker.manosabamagic.shelly.client;

import com.rubbishpicker.manosabamagic.common.client.GenericClientState;

public final class ShellyClientState {
    private ShellyClientState() {
    }

    private static boolean attackMode = true;
    private static boolean dashAvailable = true;
    private static boolean dashRecovered = true;
    private static long dashCooldownEndTick = 0L;
    private static int dashCooldownDurationTicks = 0;

    public static void setHasShellyTag(boolean hasTag) {
        GenericClientState.setTag("shelly", hasTag);
    }

    public static boolean hasShellyTag() {
        return GenericClientState.hasTag("shelly");
    }

    public static boolean isKnownShellyTag() {
        return GenericClientState.isKnownTag("shelly");
    }

    public static void setAttackMode(boolean nextAttackMode) {
        attackMode = nextAttackMode;
    }

    public static boolean isAttackMode() {
        return attackMode;
    }

    public static void setDashAvailable(boolean available) {
        dashAvailable = available;
    }

    public static boolean isDashAvailable() {
        return dashAvailable;
    }

    public static void setDashRecovered(boolean recovered) {
        dashRecovered = recovered;
    }

    public static boolean isDashRecovered() {
        return dashRecovered;
    }

    public static void setDashCooldown(long endTick, int durationTicks) {
        dashCooldownEndTick = endTick;
        dashCooldownDurationTicks = Math.max(0, durationTicks);
    }

    public static long getDashCooldownEndTick() {
        return dashCooldownEndTick;
    }

    public static int getDashCooldownDurationTicks() {
        return dashCooldownDurationTicks;
    }

    public static void reset() {
        attackMode = true;
        dashAvailable = true;
        dashRecovered = true;
        dashCooldownEndTick = 0L;
        dashCooldownDurationTicks = 0;
    }
}
