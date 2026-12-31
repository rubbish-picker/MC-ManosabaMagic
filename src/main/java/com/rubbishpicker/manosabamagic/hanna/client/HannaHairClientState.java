package com.rubbishpicker.manosabamagic.hanna.client;

import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaHairStatePayload;

public final class HannaHairClientState {
    private static int boundEntityId = -1;

    private HannaHairClientState() {
    }

    public static void apply(HannaHairStatePayload payload) {
        boundEntityId = payload.bound() ? payload.entityId() : -1;
    }

    public static int getBoundEntityId() {
        return boundEntityId;
    }

    public static boolean isBound() {
        return boundEntityId >= 0;
    }

    public static void clear() {
        boundEntityId = -1;
    }
}
