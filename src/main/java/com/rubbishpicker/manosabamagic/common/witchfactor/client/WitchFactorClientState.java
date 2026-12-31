package com.rubbishpicker.manosabamagic.common.witchfactor.client;

public final class WitchFactorClientState {
    private static int score = 0;
    private static int stage = 0;
    private static int seed = 0;
    private static int criticalRemainingTicks = 0;
    private static int criticalTotalTicks = 0;
    private static int criticalOverlayTicks = 0;
    private static long criticalSyncGameTick = 0L;
    private static long lastStageChangeTick = 0L;
    private static int deltaHintDirection = 0;
    private static long deltaHintUntilTick = 0L;

    private WitchFactorClientState() {
    }

    public static void updateFromServer(int nextScore, int nextStage, int nextSeed, boolean stageChanged,
            int nextCriticalRemainingTicks, int nextCriticalTotalTicks, int nextCriticalOverlayTicks,
            long gameTick) {
        score = nextScore;
        stage = nextStage;
        seed = nextSeed;
        criticalRemainingTicks = Math.max(0, nextCriticalRemainingTicks);
        criticalTotalTicks = Math.max(0, nextCriticalTotalTicks);
        criticalOverlayTicks = Math.max(0, nextCriticalOverlayTicks);
        criticalSyncGameTick = gameTick;
        if (stageChanged) {
            lastStageChangeTick = gameTick;
        }
    }

    public static void reset() {
        score = 0;
        stage = 0;
        seed = 0;
        criticalRemainingTicks = 0;
        criticalTotalTicks = 0;
        criticalOverlayTicks = 0;
        criticalSyncGameTick = 0L;
        lastStageChangeTick = 0L;
        deltaHintDirection = 0;
        deltaHintUntilTick = 0L;
    }

    public static int getScore() {
        return score;
    }

    public static int getStage() {
        return stage;
    }

    public static int getSeed() {
        return seed;
    }

    public static long getLastStageChangeTick() {
        return lastStageChangeTick;
    }

    public static int getCriticalRemainingTicks(long gameTick) {
        if (criticalRemainingTicks <= 0) {
            return 0;
        }
        long elapsed = Math.max(0L, gameTick - criticalSyncGameTick);
        return Math.max(0, criticalRemainingTicks - (int) elapsed);
    }

    public static int getCriticalTotalTicks() {
        return criticalTotalTicks;
    }

    public static int getCriticalOverlayTicks() {
        return criticalOverlayTicks;
    }

    public static void showDeltaHint(int direction, int durationTicks, long gameTick) {
        if (direction == 0) {
            deltaHintDirection = 0;
            deltaHintUntilTick = 0L;
            return;
        }
        deltaHintDirection = direction > 0 ? 1 : -1;
        deltaHintUntilTick = gameTick + Math.max(1, durationTicks);
    }

    public static int getDeltaHintDirection(long gameTick) {
        if (deltaHintDirection == 0 || gameTick > deltaHintUntilTick) {
            deltaHintDirection = 0;
            deltaHintUntilTick = 0L;
            return 0;
        }
        return deltaHintDirection;
    }
}
