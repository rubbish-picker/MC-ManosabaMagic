package com.rubbishpicker.manosabamagic.noa.client;

public final class NoaLiquidClientState {
    private static volatile boolean carrying = false;

    private NoaLiquidClientState() {
    }

    public static boolean isCarrying() {
        return carrying;
    }

    public static void setCarrying(boolean isCarrying) {
        carrying = isCarrying;
    }
}
