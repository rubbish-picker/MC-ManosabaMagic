package com.rubbishpicker.manosabamagic.noa.client;

import net.minecraft.client.gui.screens.Screen;

import java.lang.ref.WeakReference;

public final class NoaAiClientState {
    private NoaAiClientState() {
    }

    private static boolean generating;
    private static String lastMessage = "";
    private static WeakReference<Screen> returnScreenRef = new WeakReference<>(null);

    public static synchronized boolean isGenerating() {
        return generating;
    }

    public static synchronized void setGenerating(boolean value) {
        generating = value;
    }

    public static synchronized String getLastMessage() {
        return lastMessage;
    }

    public static synchronized void setLastMessage(String message) {
        lastMessage = message == null ? "" : message;
    }

    public static synchronized void setReturnScreen(Screen screen) {
        returnScreenRef = new WeakReference<>(screen);
    }

    public static synchronized Screen getReturnScreen() {
        return returnScreenRef.get();
    }
}
