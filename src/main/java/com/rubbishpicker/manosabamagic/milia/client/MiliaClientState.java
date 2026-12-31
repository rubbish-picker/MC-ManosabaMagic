package com.rubbishpicker.manosabamagic.milia.client;

import com.rubbishpicker.manosabamagic.common.client.GenericClientState;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class MiliaClientState {
    private MiliaClientState() {
    }

    // Active swap effects (player UUID -> effect start time)
    private static final Map<UUID, Long> activeSwapEffects = new HashMap<>();
    private static PendingConsent pendingConsent;

    public static boolean isKnownMiliaTag() {
        return GenericClientState.isKnownTag("milia");
    }

    public static boolean hasMiliaTag() {
        return GenericClientState.hasTag("milia");
    }

    public static void setMiliaTag(boolean hasTag) {
        GenericClientState.setTag("milia", hasTag);
    }

    public static void addSwapEffect(UUID playerId) {
        activeSwapEffects.put(playerId, System.currentTimeMillis());
    }

    public static Map<UUID, Long> getActiveSwapEffects() {
        return activeSwapEffects;
    }

    public static void cleanupOldEffects() {
        long now = System.currentTimeMillis();
        activeSwapEffects.entrySet().removeIf(entry -> now - entry.getValue() > 2000); // 2 seconds
    }

    public static void setPendingConsent(UUID requestId, UUID casterId, String casterName, long expiresAtTick) {
        pendingConsent = new PendingConsent(requestId, casterId, casterName, expiresAtTick);
    }

    public static PendingConsent getPendingConsent(long gameTime) {
        if (pendingConsent != null && gameTime > pendingConsent.expiresAtTick()) {
            pendingConsent = null;
        }
        return pendingConsent;
    }

    public static void clearPendingConsent(UUID requestId) {
        if (pendingConsent != null && pendingConsent.requestId().equals(requestId)) {
            pendingConsent = null;
        }
    }

    public record PendingConsent(UUID requestId, UUID casterId, String casterName, long expiresAtTick) {
    }
}
