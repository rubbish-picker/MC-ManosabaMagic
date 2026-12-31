package com.rubbishpicker.manosabamagic.hiro.client;

import java.util.List;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.hiro.HiroTimelineNode;
import com.rubbishpicker.manosabamagic.hiro.client.gui.HiroTimelineLoadingScreen;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineSyncPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineTransitionPayload;

import net.minecraft.client.Minecraft;
import net.minecraft.client.gui.screens.ConnectScreen;
import net.minecraft.client.gui.screens.DisconnectedScreen;
import net.minecraft.client.gui.screens.Screen;
import net.minecraft.client.gui.screens.TitleScreen;
import net.minecraft.client.multiplayer.ServerData;
import net.minecraft.client.multiplayer.resolver.ServerAddress;

public final class HiroClientState {
    private HiroClientState() {
    }

    private static final String TIMELINE_DISCONNECT_PREFIX = "MM_TIMELINE_SWITCH:";
    private static final int FALLBACK_RECONNECT_DELAY_MS = 250;
    private static final int FALLBACK_MAX_RETRIES = 120;
    private static final String MOCK_CURRENT_SNAPSHOT_ID = "mock_current_red_room";
    private static final String MOCK_SELECTED_ROLLBACK_ID = "mock_branch_day23";
    private static final String MOCK_NEXT_MESSAGE = "next-node-mock";
    private static final String MOCK_STATUS_MESSAGE = "";

    private static volatile boolean transitionActive = false;
    private static volatile String transitionId = "";
    private static volatile int reconnectDelayMs = FALLBACK_RECONNECT_DELAY_MS;
    private static volatile int maxRetries = 120;
    private static volatile int reconnectAttempts = 0;
    private static volatile long nextReconnectAtMs = 0L;
    private static volatile ServerData lastKnownServerData = null;
    private static volatile List<HiroTimelineNode> timelineNodes = List.of();
    private static volatile String currentSnapshotId = "";
    private static volatile String selectedRollbackSnapshotId = "";
    private static volatile String nextSnapshotMessage = "";
    private static volatile boolean canRewindAny = false;
    private static volatile String timelineStatusMessage = "";
    private static volatile String mockSelectedRollbackSnapshotId = MOCK_SELECTED_ROLLBACK_ID;
    private static volatile String mockNextSnapshotMessage = MOCK_NEXT_MESSAGE;

    public static void beginTransition(HiroTimelineTransitionPayload payload) {
        transitionActive = true;
        transitionId = payload.transitionId();
        reconnectDelayMs = Math.max(100, payload.reconnectDelayMs());
        maxRetries = payload.maxRetries();
        reconnectAttempts = 0;
        nextReconnectAtMs = System.currentTimeMillis() + reconnectDelayMs;
    }

    public static boolean isMockTimelineModeEnabled() {
        return Config.HIRO_CLIENT.mockTimelineMode.get() || HiroTimelinePreviewCapture.isEnabled();
    }

    public static void updateTimeline(HiroTimelineSyncPayload payload) {
        if (isMockTimelineModeEnabled()) {
            applyMockTimeline();
            return;
        }
        timelineNodes = List.copyOf(payload.nodes());
        currentSnapshotId = payload.currentSnapshotId();
        selectedRollbackSnapshotId = payload.selectedRollbackSnapshotId();
        nextSnapshotMessage = payload.nextSnapshotMessage();
        canRewindAny = payload.canRewindAny();
        timelineStatusMessage = payload.statusMessage();
    }

    public static void applyMockTimelinePreview() {
        applyMockTimeline();
    }

    public static void resetMockTimelinePreview() {
        timelineNodes = List.of();
        currentSnapshotId = "";
        selectedRollbackSnapshotId = "";
        nextSnapshotMessage = "";
        mockSelectedRollbackSnapshotId = MOCK_SELECTED_ROLLBACK_ID;
        mockNextSnapshotMessage = MOCK_NEXT_MESSAGE;
        applyMockTimeline();
    }

    public static void setMockSelectedRollbackSnapshotId(String snapshotId) {
        mockSelectedRollbackSnapshotId = snapshotId == null ? "" : snapshotId;
        applyMockTimeline();
    }

    public static void setMockNextSnapshotMessage(String message) {
        mockNextSnapshotMessage = message == null ? "" : message;
        applyMockTimeline();
    }

    public static void createMockSnapshot(String message) {
        String currentId = currentSnapshotId == null || currentSnapshotId.isBlank()
                ? MOCK_CURRENT_SNAPSHOT_ID
                : currentSnapshotId;
        String id = "mock_manual_" + Long.toUnsignedString(System.nanoTime(), 36);
        String title = message == null || message.isBlank() ? mockNextSnapshotMessage : message;
        if (title == null || title.isBlank()) {
            title = "new-node";
        }
        timelineNodes = prependTimelineNode(new HiroTimelineNode(id, currentId, title, System.currentTimeMillis()));
        currentSnapshotId = id;
        mockNextSnapshotMessage = "";
        nextSnapshotMessage = "";
        selectedRollbackSnapshotId = mockSelectedRollbackSnapshotId;
        canRewindAny = true;
        timelineStatusMessage = MOCK_STATUS_MESSAGE;
    }

    public static void executeMockRollback() {
        if (mockSelectedRollbackSnapshotId == null || mockSelectedRollbackSnapshotId.isBlank()) {
            return;
        }
        currentSnapshotId = mockSelectedRollbackSnapshotId;
        mockSelectedRollbackSnapshotId = "";
        selectedRollbackSnapshotId = "";
        canRewindAny = true;
        timelineStatusMessage = MOCK_STATUS_MESSAGE;
    }

    public static void clearTimeline() {
        timelineNodes = List.of();
        currentSnapshotId = "";
        selectedRollbackSnapshotId = "";
        nextSnapshotMessage = "";
        canRewindAny = false;
        timelineStatusMessage = "";
    }

    public static void onClientTick(Minecraft mc) {
        captureCurrentServer(mc);
        detectTransitionFromDisconnectScreen(mc);
        if (!transitionActive) {
            return;
        }

        if (mc.player != null && mc.level != null) {
            // Reconnected and in-game: transition complete for this client.
            transitionActive = false;
            transitionId = "";
            if (mc.screen instanceof HiroTimelineLoadingScreen) {
                mc.setScreen(null);
            }
            return;
        }

        if (mc.screen instanceof DisconnectedScreen) {
            mc.setScreen(new HiroTimelineLoadingScreen());
        }

        if (!(mc.screen instanceof HiroTimelineLoadingScreen) && !(mc.screen instanceof ConnectScreen)) {
            mc.setScreen(new HiroTimelineLoadingScreen());
        }

        if (mc.screen instanceof ConnectScreen) {
            return;
        }

        long now = System.currentTimeMillis();
        if (now < nextReconnectAtMs) {
            return;
        }

        if (lastKnownServerData == null) {
            nextReconnectAtMs = now + reconnectDelayMs;
            return;
        }

        if (maxRetries > 0 && reconnectAttempts >= maxRetries) {
            return;
        }

        reconnectAttempts++;
        nextReconnectAtMs = now + reconnectDelayMs;

        try {
            ServerData connectData = cloneServerData(lastKnownServerData);
            ServerAddress address = ServerAddress.parseString(connectData.ip);
            Screen parent = mc.screen != null ? mc.screen : new TitleScreen();
            ConnectScreen.startConnecting(parent, mc, address, connectData, false, null);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("Hiro timeline reconnect attempt {} failed for transition {}: {}",
                    reconnectAttempts, transitionId, t.toString());
        }
    }

    private static void captureCurrentServer(Minecraft mc) {
        ServerData current = mc.getCurrentServer();
        if (current != null && current.ip != null && !current.ip.isBlank()) {
            lastKnownServerData = cloneServerData(current);
        }
    }

    private static ServerData cloneServerData(ServerData src) {
        ServerData copy = new ServerData(src.name, src.ip, src.type());
        copy.copyFrom(src);
        copy.setResourcePackStatus(src.getResourcePackStatus());
        return copy;
    }

    public static int getReconnectAttempts() {
        return reconnectAttempts;
    }

    public static String getMaxRetriesLabel() {
        return maxRetries > 0 ? Integer.toString(maxRetries) : "inf";
    }

    public static List<HiroTimelineNode> getTimelineNodes() {
        return timelineNodes;
    }

    public static String getCurrentSnapshotId() {
        return currentSnapshotId;
    }

    public static String getNextSnapshotMessage() {
        return nextSnapshotMessage;
    }

    public static String getSelectedRollbackSnapshotId() {
        return selectedRollbackSnapshotId;
    }

    public static boolean canRewindAny() {
        return canRewindAny;
    }

    public static String getTimelineStatusMessage() {
        return timelineStatusMessage;
    }

    private static void detectTransitionFromDisconnectScreen(Minecraft mc) {
        if (transitionActive || !(mc.screen instanceof DisconnectedScreen disconnectedScreen)) {
            return;
        }
        String narration = disconnectedScreen.getNarrationMessage().getString();
        int idx = narration.indexOf(TIMELINE_DISCONNECT_PREFIX);
        if (idx < 0) {
            return;
        }
        String tail = narration.substring(idx + TIMELINE_DISCONNECT_PREFIX.length()).trim();
        String extractedId = tail.isEmpty() ? "unknown" : tail.split("\\s+")[0];
        beginTransition(new HiroTimelineTransitionPayload(
                extractedId,
                FALLBACK_RECONNECT_DELAY_MS,
                FALLBACK_MAX_RETRIES));
        ManosabaMagic.LOGGER.info("Hiro timeline fallback activated from disconnect reason: id={}",
                extractedId);
    }

    private static void applyMockTimeline() {
        if (!timelineNodes.isEmpty() && timelineNodes.stream().anyMatch(node -> node.id().startsWith("mock_manual_"))) {
            selectedRollbackSnapshotId = mockSelectedRollbackSnapshotId;
            nextSnapshotMessage = mockNextSnapshotMessage;
            canRewindAny = true;
            timelineStatusMessage = MOCK_STATUS_MESSAGE;
            return;
        }
        long baseTime = System.currentTimeMillis() - 20_000L;
        timelineNodes = List.of(
                new HiroTimelineNode("mock_current_red_room", "mock_branch_day23", "red-room", baseTime + 11_000L),
                new HiroTimelineNode("mock_old_future_2", "mock_old_future", "if-death-never-came", baseTime + 10_000L),
                new HiroTimelineNode("mock_branch_day23", "mock_checkpoint_dusk", "choice-after-rewind", baseTime + 9_000L),
                new HiroTimelineNode("mock_old_future", "mock_checkpoint_dusk", "old-future", baseTime + 8_000L),
                new HiroTimelineNode("mock_side_memory_2", "mock_side_memory", "unreturned-side-route", baseTime + 7_000L),
                new HiroTimelineNode("mock_side_memory", "mock_morning", "bell-memory", baseTime + 6_000L),
                new HiroTimelineNode("mock_checkpoint_dusk", "mock_morning", "day-23-dusk", baseTime + 5_000L),
                new HiroTimelineNode("mock_discarded_late", "mock_discarded", "discarded-future", baseTime + 4_000L),
                new HiroTimelineNode("mock_discarded", "mock_root", "unchosen-beginning", baseTime + 3_000L),
                new HiroTimelineNode("mock_morning", "mock_root", "first-morning", baseTime + 2_000L),
                new HiroTimelineNode("mock_root", "", "origin", baseTime + 1_000L));
        currentSnapshotId = MOCK_CURRENT_SNAPSHOT_ID;
        selectedRollbackSnapshotId = mockSelectedRollbackSnapshotId;
        nextSnapshotMessage = mockNextSnapshotMessage;
        canRewindAny = true;
        timelineStatusMessage = MOCK_STATUS_MESSAGE;
    }

    private static List<HiroTimelineNode> prependTimelineNode(HiroTimelineNode node) {
        java.util.ArrayList<HiroTimelineNode> next = new java.util.ArrayList<>();
        next.add(node);
        next.addAll(timelineNodes);
        return List.copyOf(next);
    }
}
