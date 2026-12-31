package com.rubbishpicker.manosabamagic.noa.client;

import net.minecraft.resources.ResourceLocation;

public final class NoaPaintingHallucinationClientState {
    private static ResourceLocation selectedMotive;
    private static int selectedIndex = -1;
    private static int selectedTotal = 0;
    private static ActiveHallucination activeHallucination;

    private NoaPaintingHallucinationClientState() {
    }

    public static void setSelection(ResourceLocation motive, int index, int total) {
        selectedMotive = motive;
        selectedIndex = index;
        selectedTotal = Math.max(0, total);
    }

    public static ResourceLocation selectedMotive() {
        return selectedMotive;
    }

    public static int selectedIndex() {
        return selectedIndex;
    }

    public static int selectedTotal() {
        return selectedTotal;
    }

    public static void showHallucination(ResourceLocation motive, long startGameTime, int durationTicks) {
        if (motive == null || durationTicks <= 0) {
            activeHallucination = null;
            return;
        }
        activeHallucination = new ActiveHallucination(motive, startGameTime, durationTicks);
    }

    public static ActiveHallucination getActiveHallucination(long gameTime) {
        if (activeHallucination != null && gameTime - activeHallucination.startGameTime() > activeHallucination.durationTicks()) {
            activeHallucination = null;
        }
        return activeHallucination;
    }

    public static void clearAll() {
        selectedMotive = null;
        selectedIndex = -1;
        selectedTotal = 0;
        activeHallucination = null;
    }

    public record ActiveHallucination(ResourceLocation motive, long startGameTime, int durationTicks) {
        public float alpha(long gameTime) {
            long elapsed = Math.max(0L, gameTime - startGameTime);
            if (elapsed >= durationTicks) {
                return 0.0F;
            }
            float fadeIn = Math.min(1.0F, elapsed / 12.0F);
            float fadeOut = Math.min(1.0F, (durationTicks - elapsed) / 20.0F);
            return Math.max(0.0F, Math.min(fadeIn, fadeOut)) * 0.78F;
        }
    }
}
