package com.rubbishpicker.manosabamagic.anan.spell;

import java.util.Optional;

/**
 * Shared JSON access to the long-lived Anan python sidecar.
 */
public final class AnanPythonJsonBridge {
    private AnanPythonJsonBridge() {
    }

    public static Optional<String> request(String requestJson, int timeoutMs) {
        return AnanPythonSidecarManager.request(requestJson, timeoutMs);
    }
}
