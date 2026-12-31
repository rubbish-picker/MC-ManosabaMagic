package com.rubbishpicker.manosabamagic.noa.ai;

public final class NoaAiPythonLifecycle {
    private NoaAiPythonLifecycle() {
    }

    public static void start() {
        NoaAiPythonSidecarManager.startIfEnabled();
    }

    public static void stop() {
        NoaAiPythonSidecarManager.stop();
    }
}
