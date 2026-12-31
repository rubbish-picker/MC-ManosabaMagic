package com.rubbishpicker.manosabamagic.leia.client;

import com.rubbishpicker.manosabamagic.common.client.GenericClientState;

import net.minecraft.world.phys.Vec3;

public final class LeiaClientState {
    private LeiaClientState() {
    }

    public static final int MIN_MARKER_DISTANCE = 0;
    public static final int MAX_MARKER_DISTANCE = 8;
    private static final int DEFAULT_MARKER_DISTANCE = 4;

    private static float forcedYaw;
    private static float forcedPitch;
    private static float forcedStrength;
    private static int forcedTicks;
    private static boolean placingMarker;
    private static int markerDistance = DEFAULT_MARKER_DISTANCE;
    private static Vec3 markerPos;

    public static boolean hasLeiaTag() {
        return GenericClientState.hasTag("leia");
    }

    public static boolean isKnownLeiaTag() {
        return GenericClientState.isKnownTag("leia");
    }

    public static void setGazePull(float yaw, float pitch, float strength, int ticks) {
        forcedYaw = yaw;
        forcedPitch = pitch;
        forcedStrength = strength;
        forcedTicks = Math.max(forcedTicks, ticks);
    }

    public static int getForcedTicks() {
        return forcedTicks;
    }

    public static void tickForced() {
        if (forcedTicks > 0) {
            forcedTicks--;
        }
    }

    public static float getForcedYaw() {
        return forcedYaw;
    }

    public static float getForcedPitch() {
        return forcedPitch;
    }

    public static float getForcedStrength() {
        return forcedStrength;
    }

    public static boolean isPlacingMarker() {
        return placingMarker;
    }

    public static void setPlacingMarker(boolean placing) {
        placingMarker = placing;
    }

    public static int getMarkerDistance() {
        return markerDistance;
    }

    public static void adjustMarkerDistance(int delta) {
        markerDistance = Math.max(MIN_MARKER_DISTANCE, Math.min(MAX_MARKER_DISTANCE, markerDistance + delta));
    }

    public static boolean hasMarker() {
        return markerPos != null;
    }

    public static Vec3 getMarkerPos() {
        return markerPos;
    }

    public static void setMarkerPos(Vec3 pos) {
        markerPos = pos;
    }

    public static void clearMarker() {
        markerPos = null;
    }

    public static void resetTransientState() {
        placingMarker = false;
        markerPos = null;
        markerDistance = DEFAULT_MARKER_DISTANCE;
    }
}
