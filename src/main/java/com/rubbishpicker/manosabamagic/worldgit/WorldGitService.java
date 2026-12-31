package com.rubbishpicker.manosabamagic.worldgit;

import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Optional;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.Container;
import net.minecraft.world.inventory.AbstractContainerMenu;
import net.minecraft.world.inventory.Slot;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;

public final class WorldGitService {
    private static final WorldGitStorage STORAGE = new WorldGitStorage();
    private static final Object LOCK = new Object();
    private static final Map<BlockKey, PendingTickChange> PENDING_TICK_CHANGES = new HashMap<>();
    private static final Map<BlockKey, CommittedChange> WORKING_CHANGES = new HashMap<>();
    private static final Map<BlockKey, BlockSnapshot> BASELINE = new HashMap<>();
    private static final int WORKING_SAVE_INTERVAL_TICKS = 100;

    private static boolean workingDirty;
    private static int lastWorkingSaveTick = Integer.MIN_VALUE;

    private WorldGitService() {
    }

    public static void beforeSetBlock(Level level, BlockPos pos) {
        if (!(level instanceof ServerLevel serverLevel) || pos == null) {
            return;
        }
        BlockKey key = BlockKey.of(serverLevel, pos);
        BlockSnapshot before = snapshot(serverLevel, pos);
        synchronized (LOCK) {
            PENDING_TICK_CHANGES.computeIfAbsent(key, ignored -> new PendingTickChange(before));
        }
    }

    public static void afterSetBlock(Level level, BlockPos pos, boolean success) {
        if (!success || !(level instanceof ServerLevel serverLevel) || pos == null) {
            return;
        }
        BlockKey key = BlockKey.of(serverLevel, pos);
        BlockSnapshot before = snapshot(serverLevel, pos);
        synchronized (LOCK) {
            PendingTickChange pending = PENDING_TICK_CHANGES.computeIfAbsent(key,
                    ignored -> new PendingTickChange(before));
            pending.dirty = true;
        }
    }

    public static void observeBlockEntity(BlockEntity blockEntity) {
        if (blockEntity == null || !(blockEntity.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = blockEntity.getBlockPos();
        BlockSnapshot baseline = snapshot(level, pos);
        synchronized (LOCK) {
            BASELINE.put(BlockKey.of(level, pos), baseline);
        }
    }

    public static void markBlockEntityChanged(BlockEntity blockEntity) {
        if (blockEntity == null || !(blockEntity.getLevel() instanceof ServerLevel level)) {
            return;
        }
        BlockPos pos = blockEntity.getBlockPos();
        BlockKey key = BlockKey.of(level, pos);
        BlockSnapshot fallbackBefore = snapshot(level, pos);
        synchronized (LOCK) {
            BlockSnapshot before = BASELINE.get(key);
            if (before == null) {
                before = fallbackBefore;
                BASELINE.put(key, before);
            }
            BlockSnapshot beforeSnapshot = before;
            PendingTickChange pending = PENDING_TICK_CHANGES.computeIfAbsent(key,
                    ignored -> new PendingTickChange(beforeSnapshot));
            pending.dirty = true;
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        flushTickChanges(event.getServer());
        saveWorkingIfNeeded(event.getServer(), event.getServer().getTickCount());
    }

    public static String createManualCommit(MinecraftServer server, String reason) {
        return createCommit(server, null, reason);
    }

    public static String createCommitForHiroSnapshot(MinecraftServer server, String hiroSnapshotId, String reason) {
        return createCommit(server, hiroSnapshotId, reason);
    }

    public static int getWorkingChangeCount(MinecraftServer server) {
        loadWorkingIfNeeded(server);
        flushTickChanges(server);
        synchronized (LOCK) {
            return WORKING_CHANGES.size();
        }
    }

    public static Optional<String> getCurrentCommitId(MinecraftServer server) {
        return STORAGE.getCurrentCommitId(server);
    }

    public static HistoryResult collectRecentHistory(MinecraftServer server, ResourceLocation dimension,
            BlockPos center, int radius, int maxCommits, int limitEntries) {
        if (server == null || dimension == null || center == null) {
            return HistoryResult.failed("missing-arguments");
        }
        flushTickChanges(server);
        Optional<String> headOpt = STORAGE.getCurrentCommitId(server);
        if (headOpt.isEmpty()) {
            return HistoryResult.failed("missing-current");
        }

        String cursor = headOpt.get();
        List<HistoryFrame> newestFirst = new ArrayList<>();
        int safeMaxCommits = Math.max(1, maxCommits);
        int safeLimitEntries = Math.max(1, limitEntries);
        int scanned = 0;
        int accepted = 0;
        int entryCount = 0;
        boolean truncated = false;
        while (cursor != null && !cursor.isBlank() && scanned++ < 1024 && accepted < safeMaxCommits) {
            Optional<WorldGitStorage.CommitData> commitOpt = STORAGE.readCommit(server, cursor);
            if (commitOpt.isEmpty()) {
                break;
            }
            WorldGitStorage.CommitData commit = commitOpt.get();
            List<HistoryEntry> entries = new ArrayList<>();
            for (CommittedChange change : commit.changes()) {
                if (!isWithinDiffScope(change.key(), dimension, center, radius)) {
                    continue;
                }
                if (entryCount >= safeLimitEntries) {
                    truncated = true;
                    continue;
                }
                entries.add(new HistoryEntry(change.key(), change.before(), change.after(),
                        DiffKind.classify(change.before(), change.after())));
                entryCount++;
            }
            if (!entries.isEmpty()) {
                newestFirst.add(new HistoryFrame(commit.id(), commit.parentId(), commit.createdAtMillis(), entries));
                accepted++;
            }
            cursor = commit.parentId();
        }
        java.util.Collections.reverse(newestFirst);
        return new HistoryResult(headOpt.get(), newestFirst, "", truncated);
    }

    public static DiffResult collectDiffToCurrent(MinecraftServer server, String selectedCommitId, ResourceLocation dimension,
            BlockPos center, int radius, int limit) {
        if (server == null || selectedCommitId == null || selectedCommitId.isBlank()) {
            return DiffResult.failed("missing-commit");
        }
        Optional<String> currentOpt = STORAGE.getCurrentCommitId(server);
        if (currentOpt.isEmpty()) {
            return DiffResult.failed("missing-current");
        }
        String currentId = currentOpt.get();
        String selectedId = selectedCommitId.trim();
        if (currentId.equals(selectedId)) {
            return new DiffResult(currentId, selectedId, "", List.of(), "", false);
        }

        Map<String, WorldGitStorage.CommitData> currentAncestors = ancestorIndex(server, currentId);
        if (!currentAncestors.containsKey(currentId)) {
            return DiffResult.failed("missing-current-commit");
        }

        List<WorldGitStorage.CommitData> selectedPathHeadToRoot = pathToRoot(server, selectedId);
        if (selectedPathHeadToRoot.isEmpty()) {
            return DiffResult.failed("missing-selected-commit");
        }

        String commonId = "";
        for (WorldGitStorage.CommitData commit : selectedPathHeadToRoot) {
            if (currentAncestors.containsKey(commit.id())) {
                commonId = commit.id();
                break;
            }
        }
        if (commonId.isBlank()) {
            return DiffResult.failed("no-common-ancestor");
        }

        PathAggregate current = aggregatePath(server, currentId, commonId, dimension, center, radius);
        PathAggregate selected = aggregatePath(server, selectedId, commonId, dimension, center, radius);
        List<DiffEntry> entries = mergeDiffs(current, selected, Math.max(1, limit));
        boolean truncated = current.touched.size() + selected.touched.size() > entries.size()
                && entries.size() >= Math.max(1, limit);
        return new DiffResult(currentId, selectedId, commonId, entries, "", truncated);
    }

    public static RewindResult rewindBlockToPreviousCommit(ServerLevel level, BlockPos pos, String source) {
        if (level == null || pos == null) {
            return RewindResult.failed("missing-level-or-pos");
        }
        MinecraftServer server = level.getServer();
        flushTickChanges(server);
        BlockKey key = BlockKey.of(level, pos);
        BlockSnapshot current = snapshot(level, pos);
        Optional<String> headOpt = STORAGE.getCurrentCommitId(server);
        if (headOpt.isEmpty()) {
            return RewindResult.failed("no-current-commit");
        }

        String cursor = headOpt.get();
        int scanned = 0;
        while (cursor != null && !cursor.isBlank() && scanned++ < 512) {
            Optional<WorldGitStorage.CommitData> commitOpt = STORAGE.readCommit(server, cursor);
            if (commitOpt.isEmpty()) {
                return RewindResult.failed("missing-commit:" + cursor);
            }
            WorldGitStorage.CommitData commit = commitOpt.get();
            Optional<CommittedChange> changeOpt = commit.changes().stream()
                    .filter(change -> change.key().equals(key))
                    .findFirst();
            if (changeOpt.isPresent()) {
                CommittedChange change = changeOpt.get();
                if (change.after().equals(current)) {
                    applySnapshot(level, pos, change.before());
                    ManosabaMagic.LOGGER.info("[WorldGit] rewind applied source={} commit={} pos={} dimension={} from={} to={}",
                            source, commit.id(), pos, key.dimension(), describeSnapshot(current),
                            describeSnapshot(change.before()));
                    return RewindResult.applied(commit.id(), commit.parentId(), change.before());
                }
                if (!change.before().equals(current)) {
                    ManosabaMagic.LOGGER.info(
                            "[WorldGit] rewind skipped divergent change source={} commit={} pos={} dimension={} current={} before={} after={}",
                            source, commit.id(), pos, key.dimension(), describeSnapshot(current),
                            describeSnapshot(change.before()), describeSnapshot(change.after()));
                }
            }
            cursor = commit.parentId();
        }
        return RewindResult.failed("no-matching-older-state");
    }

    public static void setCurrentCommitId(MinecraftServer server, String commitId) {
        try {
            STORAGE.setCurrentCommitId(server, commitId);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[WorldGit] failed to set current commit id to {}", commitId, t);
        }
    }

    private static String createCommit(MinecraftServer server, String requestedCommitId, String reason) {
        loadWorkingIfNeeded(server);
        flushTickChanges(server);
        String commitId;
        synchronized (LOCK) {
            commitId = STORAGE.writeCommit(server, requestedCommitId, reason, sortedWorkingChangesLocked());
            WORKING_CHANGES.clear();
            workingDirty = false;
            STORAGE.clearWorkingChanges(server);
        }
        ManosabaMagic.LOGGER.info("[WorldGit] commit created id={} reason={} changes={}",
                commitId, reason, STORAGE.getLastWrittenChangeCount());
        return commitId;
    }

    private static void flushTickChanges(MinecraftServer server) {
        if (server == null) {
            return;
        }
        List<Map.Entry<BlockKey, PendingTickChange>> entries;
        synchronized (LOCK) {
            if (PENDING_TICK_CHANGES.isEmpty()) {
                return;
            }
            entries = new ArrayList<>(PENDING_TICK_CHANGES.entrySet());
            PENDING_TICK_CHANGES.clear();
        }

        for (Map.Entry<BlockKey, PendingTickChange> entry : entries) {
            BlockKey key = entry.getKey();
            PendingTickChange pending = entry.getValue();
            ServerLevel level = server.getLevel(key.dimensionKey());
            if (level == null) {
                continue;
            }
            BlockSnapshot after = snapshot(level, key.pos());
            synchronized (LOCK) {
                BASELINE.put(key, after);
            }
            if (!pending.dirty || pending.before.equals(after) || shouldIgnoreChange(pending.before, after)) {
                continue;
            }
            synchronized (LOCK) {
                mergeWorkingChangeLocked(key, pending.before, after);
            }
        }
    }

    private static void mergeWorkingChangeLocked(BlockKey key, BlockSnapshot before, BlockSnapshot after) {
        CommittedChange existing = WORKING_CHANGES.get(key);
        BlockSnapshot mergedBefore = existing == null ? before : existing.before();
        if (mergedBefore.equals(after)) {
            WORKING_CHANGES.remove(key);
        } else {
            WORKING_CHANGES.put(key, new CommittedChange(key, mergedBefore, after));
        }
        workingDirty = true;
    }

    private static boolean shouldIgnoreChange(BlockSnapshot before, BlockSnapshot after) {
        if (before.hasBlockEntityData() || after.hasBlockEntityData()) {
            return false;
        }
        return !before.state().getFluidState().isEmpty() || !after.state().getFluidState().isEmpty();
    }

    private static void saveWorkingIfNeeded(MinecraftServer server, int tick) {
        if (server == null) {
            return;
        }
        synchronized (LOCK) {
            if (!workingDirty) {
                return;
            }
            if (lastWorkingSaveTick != Integer.MIN_VALUE && tick - lastWorkingSaveTick < WORKING_SAVE_INTERVAL_TICKS) {
                return;
            }
            STORAGE.writeWorkingChanges(server, sortedWorkingChangesLocked());
            workingDirty = false;
            lastWorkingSaveTick = tick;
        }
    }

    private static void applySnapshot(ServerLevel level, BlockPos pos, BlockSnapshot snapshot) {
        BlockPos immutablePos = pos.immutable();
        closeOpenMenusUsingBlockEntity(level, immutablePos);
        level.setBlock(immutablePos, snapshot.state(), 3);
        if (snapshot.blockEntityTag() == null || !snapshot.state().hasBlockEntity()) {
            return;
        }
        BlockEntity blockEntity = level.getBlockEntity(immutablePos);
        if (blockEntity == null) {
            return;
        }
        CompoundTag tag = snapshot.blockEntityTag().copy();
        tag.putInt("x", immutablePos.getX());
        tag.putInt("y", immutablePos.getY());
        tag.putInt("z", immutablePos.getZ());
        blockEntity.loadWithComponents(tag, level.registryAccess());
        blockEntity.setChanged();
        level.sendBlockUpdated(immutablePos, snapshot.state(), snapshot.state(), 3);
    }

    private static void closeOpenMenusUsingBlockEntity(ServerLevel level, BlockPos pos) {
        BlockEntity currentBlockEntity = level.getBlockEntity(pos);
        if (!(currentBlockEntity instanceof Container container)) {
            return;
        }
        int closed = 0;
        for (ServerPlayer player : level.players()) {
            AbstractContainerMenu menu = player.containerMenu;
            if (menu == null || menu == player.inventoryMenu) {
                continue;
            }
            boolean usesContainer = false;
            for (Slot slot : menu.slots) {
                if (slot.container == container) {
                    usesContainer = true;
                    break;
                }
            }
            if (!usesContainer) {
                continue;
            }
            player.closeContainer();
            closed++;
        }
        if (closed > 0) {
            ManosabaMagic.LOGGER.info("[WorldGit] closed {} open container menu(s) before applying snapshot at {} {}",
                    closed, level.dimension().location(), pos);
        }
    }

    private static void loadWorkingIfNeeded(MinecraftServer server) {
        if (server == null) {
            return;
        }
        synchronized (LOCK) {
            if (!WORKING_CHANGES.isEmpty()) {
                return;
            }
            for (CommittedChange change : STORAGE.readWorkingChanges(server)) {
                WORKING_CHANGES.put(change.key(), change);
            }
        }
    }

    private static List<CommittedChange> sortedWorkingChanges() {
        synchronized (LOCK) {
            return sortedWorkingChangesLocked();
        }
    }

    private static List<CommittedChange> sortedWorkingChangesLocked() {
        return WORKING_CHANGES.values().stream()
                .sorted(Comparator.comparing((CommittedChange c) -> c.key().dimension().toString())
                        .thenComparingInt(c -> c.key().pos().getX())
                        .thenComparingInt(c -> c.key().pos().getY())
                        .thenComparingInt(c -> c.key().pos().getZ()))
                .toList();
    }

    private static Map<String, WorldGitStorage.CommitData> ancestorIndex(MinecraftServer server, String headId) {
        Map<String, WorldGitStorage.CommitData> ancestors = new HashMap<>();
        for (WorldGitStorage.CommitData commit : pathToRoot(server, headId)) {
            ancestors.put(commit.id(), commit);
        }
        return ancestors;
    }

    private static List<WorldGitStorage.CommitData> pathToRoot(MinecraftServer server, String headId) {
        List<WorldGitStorage.CommitData> path = new ArrayList<>();
        String cursor = headId;
        int scanned = 0;
        while (cursor != null && !cursor.isBlank() && scanned++ < 1024) {
            Optional<WorldGitStorage.CommitData> commitOpt = STORAGE.readCommit(server, cursor);
            if (commitOpt.isEmpty()) {
                break;
            }
            WorldGitStorage.CommitData commit = commitOpt.get();
            path.add(commit);
            cursor = commit.parentId();
        }
        return path;
    }

    private static PathAggregate aggregatePath(MinecraftServer server, String headId, String commonId,
            ResourceLocation dimension, BlockPos center, int radius) {
        List<WorldGitStorage.CommitData> headToCommon = new ArrayList<>();
        String cursor = headId;
        int scanned = 0;
        while (cursor != null && !cursor.isBlank() && !cursor.equals(commonId) && scanned++ < 1024) {
            Optional<WorldGitStorage.CommitData> commitOpt = STORAGE.readCommit(server, cursor);
            if (commitOpt.isEmpty()) {
                break;
            }
            WorldGitStorage.CommitData commit = commitOpt.get();
            headToCommon.add(commit);
            cursor = commit.parentId();
        }
        java.util.Collections.reverse(headToCommon);

        PathAggregate aggregate = new PathAggregate();
        for (WorldGitStorage.CommitData commit : headToCommon) {
            for (CommittedChange change : commit.changes()) {
                if (!isWithinDiffScope(change.key(), dimension, center, radius)) {
                    continue;
                }
                aggregate.base.putIfAbsent(change.key(), change.before());
                aggregate.finalState.put(change.key(), change.after());
                aggregate.touched.add(change.key());
            }
        }
        return aggregate;
    }

    private static boolean isWithinDiffScope(BlockKey key, ResourceLocation dimension, BlockPos center, int radius) {
        if (key == null || dimension == null || center == null || !key.dimension().equals(dimension)) {
            return false;
        }
        int safeRadius = Math.max(0, radius);
        return Math.abs(key.pos().getX() - center.getX()) <= safeRadius
                && Math.abs(key.pos().getY() - center.getY()) <= safeRadius
                && Math.abs(key.pos().getZ() - center.getZ()) <= safeRadius;
    }

    private static List<DiffEntry> mergeDiffs(PathAggregate current, PathAggregate selected, int limit) {
        List<BlockKey> keys = new ArrayList<>();
        keys.addAll(current.touched);
        for (BlockKey key : selected.touched) {
            if (!current.touched.contains(key)) {
                keys.add(key);
            }
        }
        keys.sort(Comparator.comparing((BlockKey k) -> k.dimension().toString())
                .thenComparingInt(k -> k.pos().getX())
                .thenComparingInt(k -> k.pos().getY())
                .thenComparingInt(k -> k.pos().getZ()));

        List<DiffEntry> entries = new ArrayList<>();
        for (BlockKey key : keys) {
            BlockSnapshot currentSnapshot = current.finalState.getOrDefault(key,
                    selected.base.getOrDefault(key, current.base.get(key)));
            BlockSnapshot selectedSnapshot = selected.finalState.getOrDefault(key,
                    current.base.getOrDefault(key, selected.base.get(key)));
            if (currentSnapshot == null || selectedSnapshot == null || currentSnapshot.equals(selectedSnapshot)) {
                continue;
            }
            entries.add(new DiffEntry(key, selectedSnapshot, currentSnapshot, DiffKind.classify(selectedSnapshot,
                    currentSnapshot)));
            if (entries.size() >= limit) {
                break;
            }
        }
        return entries;
    }

    private static BlockSnapshot snapshot(ServerLevel level, BlockPos pos) {
        BlockPos immutablePos = pos.immutable();
        BlockState state = level.getBlockState(immutablePos);
        CompoundTag blockEntityTag = null;
        if (state.hasBlockEntity()) {
            BlockEntity blockEntity = level.getBlockEntity(immutablePos);
            if (blockEntity != null && !blockEntity.isRemoved()) {
                try {
                    blockEntityTag = blockEntity.saveWithFullMetadata(level.registryAccess());
                } catch (Throwable t) {
                    ManosabaMagic.LOGGER.warn("[WorldGit] failed to snapshot block entity at {} {}", level.dimension().location(), immutablePos, t);
                }
            }
        }
        return new BlockSnapshot(state, blockEntityTag);
    }

    private static String describeSnapshot(BlockSnapshot snapshot) {
        return snapshot.state() + (snapshot.hasBlockEntityData() ? "+blockEntity" : "");
    }

    public record BlockSnapshot(BlockState state, CompoundTag blockEntityTag) {
        public boolean hasBlockEntityData() {
            return blockEntityTag != null && !blockEntityTag.isEmpty();
        }

        public CompoundTag toTag() {
            CompoundTag tag = new CompoundTag();
            tag.put("state", NbtUtils.writeBlockState(state));
            if (blockEntityTag != null) {
                tag.put("block_entity", blockEntityTag.copy());
            }
            return tag;
        }

        public static BlockSnapshot fromTag(ServerLevel level, CompoundTag tag) {
            BlockState state = NbtUtils.readBlockState(level.holderLookup(Registries.BLOCK), tag.getCompound("state"));
            CompoundTag blockEntityTag = tag.contains("block_entity") ? tag.getCompound("block_entity").copy() : null;
            return new BlockSnapshot(state, blockEntityTag);
        }

        @Override
        public boolean equals(Object obj) {
            if (this == obj) {
                return true;
            }
            if (!(obj instanceof BlockSnapshot other)) {
                return false;
            }
            return state == other.state && Objects.equals(blockEntityTag, other.blockEntityTag);
        }

        @Override
        public int hashCode() {
            return Objects.hash(state, blockEntityTag);
        }
    }

    public record BlockKey(ResourceLocation dimension, BlockPos pos) {
        static BlockKey of(ServerLevel level, BlockPos pos) {
            return new BlockKey(level.dimension().location(), pos.immutable());
        }

        net.minecraft.resources.ResourceKey<Level> dimensionKey() {
            return net.minecraft.resources.ResourceKey.create(Registries.DIMENSION, dimension);
        }
    }

    public record CommittedChange(BlockKey key, BlockSnapshot before, BlockSnapshot after) {
        CompoundTag toTag() {
            CompoundTag tag = new CompoundTag();
            tag.putString("dimension", key.dimension().toString());
            tag.putInt("x", key.pos().getX());
            tag.putInt("y", key.pos().getY());
            tag.putInt("z", key.pos().getZ());
            tag.put("before", before.toTag());
            tag.put("after", after.toTag());
            return tag;
        }

        static Optional<CommittedChange> fromTag(MinecraftServer server, CompoundTag tag) {
            ResourceLocation dimension = ResourceLocation.tryParse(tag.getString("dimension"));
            if (dimension == null) {
                return Optional.empty();
            }
            ServerLevel level = server.getLevel(net.minecraft.resources.ResourceKey.create(Registries.DIMENSION, dimension));
            if (level == null) {
                return Optional.empty();
            }
            BlockPos pos = new BlockPos(tag.getInt("x"), tag.getInt("y"), tag.getInt("z"));
            BlockKey key = new BlockKey(dimension, pos);
            return Optional.of(new CommittedChange(
                    key,
                    BlockSnapshot.fromTag(level, tag.getCompound("before")),
                    BlockSnapshot.fromTag(level, tag.getCompound("after"))));
        }
    }

    public record RewindResult(boolean applied, String commitId, String parentCommitId, String reason,
            BlockSnapshot appliedSnapshot) {
        public static RewindResult applied(String commitId, String parentCommitId, BlockSnapshot snapshot) {
            return new RewindResult(true, commitId, parentCommitId, "", snapshot);
        }

        public static RewindResult failed(String reason) {
            return new RewindResult(false, "", "", reason, null);
        }
    }

    public record DiffResult(String currentCommitId, String selectedCommitId, String commonAncestorId,
            List<DiffEntry> entries, String reason, boolean truncated) {
        public static DiffResult failed(String reason) {
            return new DiffResult("", "", "", List.of(), reason, false);
        }

        public boolean success() {
            return reason == null || reason.isBlank();
        }
    }

    public record HistoryResult(String currentCommitId, List<HistoryFrame> frames, String reason, boolean truncated) {
        public static HistoryResult failed(String reason) {
            return new HistoryResult("", List.of(), reason, false);
        }

        public boolean success() {
            return reason == null || reason.isBlank();
        }
    }

    public record HistoryFrame(String commitId, String parentCommitId, long createdAtMillis,
            List<HistoryEntry> entries) {
    }

    public record HistoryEntry(BlockKey key, BlockSnapshot before, BlockSnapshot after, DiffKind kind) {
    }

    public record DiffEntry(BlockKey key, BlockSnapshot selectedSnapshot, BlockSnapshot currentSnapshot,
            DiffKind kind) {
    }

    public enum DiffKind {
        ADDED,
        REMOVED,
        MODIFIED;

        static DiffKind classify(BlockSnapshot selectedSnapshot, BlockSnapshot currentSnapshot) {
            boolean selectedAir = selectedSnapshot.state().isAir();
            boolean currentAir = currentSnapshot.state().isAir();
            if (selectedAir && !currentAir) {
                return ADDED;
            }
            if (!selectedAir && currentAir) {
                return REMOVED;
            }
            return MODIFIED;
        }
    }

    private static final class PathAggregate {
        final Map<BlockKey, BlockSnapshot> base = new HashMap<>();
        final Map<BlockKey, BlockSnapshot> finalState = new HashMap<>();
        final java.util.LinkedHashSet<BlockKey> touched = new java.util.LinkedHashSet<>();
    }

    private static final class PendingTickChange {
        final BlockSnapshot before;
        boolean dirty;

        PendingTickChange(BlockSnapshot before) {
            this.before = before;
        }
    }
}
