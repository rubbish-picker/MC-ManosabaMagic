package com.rubbishpicker.manosabamagic.anan.spell;

import com.rubbishpicker.manosabamagic.Config;

/**
 * Public lifecycle facade for starting/stopping python sidecar.
 */
public final class AnanPythonResolverLifecycle {
    private AnanPythonResolverLifecycle() {
    }

    public static void start() {
        AnanPythonSidecarManager.startIfEnabled();
    }

    public static void stop() {
        AnanPythonSidecarManager.stop();
    }

    public static boolean clearCache() {
        return AnanPythonSidecarManager.clearCache(Config.ANAN_SERVER.pythonResolverTimeoutMs.get());
    }
}
