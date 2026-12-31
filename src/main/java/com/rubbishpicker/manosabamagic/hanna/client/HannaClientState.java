package com.rubbishpicker.manosabamagic.hanna.client;

import com.rubbishpicker.manosabamagic.common.client.GenericClientState;

/**
 * Client-side state tracking for Hanna character.
 */
public final class HannaClientState {
    private HannaClientState() {
    }

    private static boolean abilityActive = false;

    public static void setHannaTag(boolean hasTag) {
        GenericClientState.setTag("hanna", hasTag);
    }

    public static boolean hasHannaTag() {
        return GenericClientState.hasTag("hanna");
    }

    public static boolean isKnownHannaTag() {
        return GenericClientState.isKnownTag("hanna");
    }

    public static void setAbilityActive(boolean active) {
        abilityActive = active;
    }

    public static boolean isAbilityActive() {
        return abilityActive;
    }

    public static void reset() {
        abilityActive = false;
    }
}
