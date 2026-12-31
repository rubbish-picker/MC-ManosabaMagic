package com.rubbishpicker.manosabamagic.coco.client;

import com.rubbishpicker.manosabamagic.common.client.GenericClientState;
import com.rubbishpicker.manosabamagic.coco.network.payload.CocoTimelineDiffSyncPayload;

import java.util.Collections;
import java.util.HashSet;
import java.util.List;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class CocoClientState {
    private CocoClientState() {
    }

    private static final Set<UUID> WATCHERS = new HashSet<>();
    private static Optional<UUID> PIP_TARGET = Optional.empty();
    private static String TIMELINE_DIFF_SELECTED_ID = "";
    private static String TIMELINE_DIFF_CURRENT_ID = "";
    private static String TIMELINE_DIFF_STATUS = "";
    private static boolean TIMELINE_DIFF_TRUNCATED = false;
    private static List<CocoTimelineDiffSyncPayload.Entry> TIMELINE_DIFF_ENTRIES = List.of();

    public static void setCocoTag(boolean hasTag) {
        GenericClientState.setTag("coco", hasTag);
    }

    public static boolean hasCocoTag() {
        return GenericClientState.hasTag("coco");
    }

    public static boolean isKnownCocoTag() {
        return GenericClientState.isKnownTag("coco");
    }

    public static Set<UUID> getWatchersView() {
        return Collections.unmodifiableSet(WATCHERS);
    }

    public static void setWatchers(Set<UUID> watchers) {
        WATCHERS.clear();
        WATCHERS.addAll(watchers);
        if (WATCHERS.isEmpty()) {
            PIP_TARGET = Optional.empty();
        } else if (PIP_TARGET.isPresent() && !WATCHERS.contains(PIP_TARGET.get())) {
            PIP_TARGET = Optional.empty();
        }
    }

    public static Optional<UUID> getPipTarget() {
        return PIP_TARGET;
    }

    public static void setPipTarget(Optional<UUID> target) {
        PIP_TARGET = target;
    }

    public static void setTimelineDiff(CocoTimelineDiffSyncPayload payload) {
        if (payload == null) {
            clearTimelineDiff();
            return;
        }
        TIMELINE_DIFF_SELECTED_ID = safe(payload.selectedSnapshotId());
        TIMELINE_DIFF_CURRENT_ID = safe(payload.currentSnapshotId());
        TIMELINE_DIFF_STATUS = safe(payload.status());
        TIMELINE_DIFF_TRUNCATED = payload.truncated();
        TIMELINE_DIFF_ENTRIES = List.copyOf(payload.entries() == null ? List.of() : payload.entries());
    }

    public static List<CocoTimelineDiffSyncPayload.Entry> getTimelineDiffEntries() {
        return TIMELINE_DIFF_ENTRIES;
    }

    public static String getTimelineDiffStatus() {
        return TIMELINE_DIFF_STATUS;
    }

    public static boolean isTimelineDiffTruncated() {
        return TIMELINE_DIFF_TRUNCATED;
    }

    public static Optional<CocoTimelineDiffSyncPayload.Entry> findTimelineDiffEntry(String dimension, int x, int y,
            int z) {
        for (CocoTimelineDiffSyncPayload.Entry entry : TIMELINE_DIFF_ENTRIES) {
            if (entry.dimension().equals(dimension) && entry.x() == x && entry.y() == y && entry.z() == z) {
                return Optional.of(entry);
            }
        }
        return Optional.empty();
    }

    public static void clearTimelineDiff() {
        TIMELINE_DIFF_SELECTED_ID = "";
        TIMELINE_DIFF_CURRENT_ID = "";
        TIMELINE_DIFF_STATUS = "";
        TIMELINE_DIFF_TRUNCATED = false;
        TIMELINE_DIFF_ENTRIES = List.of();
    }

    public static void reset() {
        GenericClientState.setTag("coco", false);
        WATCHERS.clear();
        PIP_TARGET = Optional.empty();
        clearTimelineDiff();
    }

    private static String safe(String value) {
        return value == null ? "" : value;
    }
}
