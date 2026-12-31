package com.rubbishpicker.manosabamagic.nanoka.client;

import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import com.rubbishpicker.manosabamagic.common.client.GenericClientState;
import com.rubbishpicker.manosabamagic.nanoka.network.payload.NanokaBlockHistoryPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.world.level.block.state.BlockState;

public final class NanokaClientState {
    private static BlockHistorySession blockHistorySession;
    private static int castFeedbackType = 0;
    private static long castFeedbackUntilMs = 0L;

    private NanokaClientState() {
    }

    public static boolean hasNanokaTag() {
        return GenericClientState.hasTag("nanoka");
    }

    public static boolean isKnownNanokaTag() {
        return GenericClientState.isKnownTag("nanoka");
    }

    public static void setBlockHistory(NanokaBlockHistoryPayload payload, long clientGameTick) {
        if (payload == null || !payload.active() || payload.frames().isEmpty()) {
            clearBlockHistory();
            return;
        }
        blockHistorySession = new BlockHistorySession(
                payload.anchor(),
                payload.durationTicks(),
                payload.truncated(),
                clientGameTick,
                payload.frames());
    }

    public static Optional<BlockHistorySession> advanceAndGetBlockHistory(long nowGameTick) {
        if (blockHistorySession == null) {
            return Optional.empty();
        }
        blockHistorySession.advance(nowGameTick);
        if (blockHistorySession.finished()) {
            blockHistorySession = null;
            return Optional.empty();
        }
        return Optional.of(blockHistorySession);
    }

    public static void clearBlockHistory() {
        blockHistorySession = null;
    }

    public static void setCastFeedback(int type, int durationTicks) {
        castFeedbackType = type;
        castFeedbackUntilMs = System.currentTimeMillis() + Math.max(1, durationTicks) * 50L;
    }

    public static int getCastFeedbackType() {
        if (System.currentTimeMillis() > castFeedbackUntilMs) {
            castFeedbackType = 0;
            return 0;
        }
        return castFeedbackType;
    }

    public static final class BlockHistorySession {
        private final BlockPos anchor;
        private final int durationTicks;
        private final boolean truncated;
        private final long startClientGameTick;
        private final List<NanokaBlockHistoryPayload.Frame> frames;
        private final Map<BlockPos, BlockState> visibleStates = new HashMap<>();
        private int appliedFrameIndex = -1;
        private boolean finished;

        private BlockHistorySession(BlockPos anchor, int durationTicks, boolean truncated, long startClientGameTick,
                List<NanokaBlockHistoryPayload.Frame> frames) {
            this.anchor = anchor.immutable();
            this.durationTicks = Math.max(1, durationTicks);
            this.truncated = truncated;
            this.startClientGameTick = startClientGameTick;
            this.frames = List.copyOf(frames == null ? List.of() : frames);
            seedInitialStates();
        }

        public BlockPos anchor() {
            return anchor;
        }

        public boolean truncated() {
            return truncated;
        }

        public boolean finished() {
            return finished;
        }

        public Map<BlockPos, BlockState> visibleStates() {
            return new HashMap<>(visibleStates);
        }

        private void seedInitialStates() {
            for (NanokaBlockHistoryPayload.Frame frame : frames) {
                for (NanokaBlockHistoryPayload.Entry entry : frame.entries()) {
                    visibleStates.putIfAbsent(entry.pos().immutable(), entry.before());
                }
            }
            visibleStates.entrySet().removeIf(entry -> entry.getValue().isAir());
        }

        private void advance(long nowGameTick) {
            if (frames.isEmpty()) {
                finished = true;
                return;
            }
            long elapsed = Math.max(0L, nowGameTick - startClientGameTick);
            int targetFrame = (int) Math.min(frames.size() - 1,
                    (elapsed * frames.size()) / Math.max(1, durationTicks));
            for (int i = appliedFrameIndex + 1; i <= targetFrame; i++) {
                applyFrame(frames.get(i));
                appliedFrameIndex = i;
            }
            if (elapsed > durationTicks) {
                finished = true;
            }
        }

        private void applyFrame(NanokaBlockHistoryPayload.Frame frame) {
            for (NanokaBlockHistoryPayload.Entry entry : frame.entries()) {
                BlockPos pos = entry.pos().immutable();
                if (entry.after().isAir()) {
                    visibleStates.remove(pos);
                } else {
                    visibleStates.put(pos, entry.after());
                }
            }
        }
    }
}
