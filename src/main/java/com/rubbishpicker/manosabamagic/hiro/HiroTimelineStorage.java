package com.rubbishpicker.manosabamagic.hiro;

import java.io.IOException;
import java.nio.file.FileVisitResult;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.SimpleFileVisitor;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.BasicFileAttributes;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Stream;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.world.level.storage.LevelResource;

final class HiroTimelineStorage {
    private static final String TIMELINE_DIR_NAME = "manosaba_timeline";
    private static final String SNAPSHOTS_DIR_NAME = "snapshots";
    private static final String BRANCHES_DIR_NAME = "branches";
    private static final String CURRENT_SNAPSHOT_FILE_NAME = "current_snapshot.txt";
    private static final String NEXT_MESSAGE_FILE_NAME = "next_message.txt";
    private static final String SELECTED_ROLLBACK_FILE_NAME = "selected_rollback.txt";
    private static final String META_MESSAGE_FILE_NAME = "message.txt";
    private static final String META_PARENT_FILE_NAME = "parent.txt";
    private static final String META_CREATED_AT_FILE_NAME = "created_at.txt";
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss");

    private Path worldRoot;
    private Path timelineRoot;
    private Path snapshotsDir;
    private Path branchesDir;
    private Path currentSnapshotFile;
    private Path nextMessageFile;
    private Path selectedRollbackFile;

    void init(MinecraftServer server) {
        this.worldRoot = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        this.timelineRoot = this.worldRoot.resolve(TIMELINE_DIR_NAME);
        this.snapshotsDir = this.timelineRoot.resolve(SNAPSHOTS_DIR_NAME);
        this.branchesDir = this.timelineRoot.resolve(BRANCHES_DIR_NAME);
        this.currentSnapshotFile = this.timelineRoot.resolve(CURRENT_SNAPSHOT_FILE_NAME);
        this.nextMessageFile = this.timelineRoot.resolve(NEXT_MESSAGE_FILE_NAME);
        this.selectedRollbackFile = this.timelineRoot.resolve(SELECTED_ROLLBACK_FILE_NAME);
        try {
            Files.createDirectories(this.timelineRoot);
            Files.createDirectories(this.snapshotsDir);
            Files.createDirectories(this.branchesDir);
        } catch (IOException e) {
            throw new RuntimeException("Failed to initialize timeline directories", e);
        }
    }

    SnapshotRef createSnapshot(MinecraftServer server, String reason) {
        init(server);
        String id = "snapshot_" + TS_FMT.format(LocalDateTime.now());
        Path target = snapshotsDir.resolve(id);
        String parentId = getOrInferCurrentSnapshotId(server).orElse(null);
        String message = consumeNextSnapshotMessage(server).orElseGet(() -> normalizeSnapshotMessage(reason));
        long createdAtMillis = System.currentTimeMillis();
        try {
            Files.createDirectories(target);
            copyWorldInto(target);
            writeText(target.resolve("reason.txt"), message + System.lineSeparator());
            writeText(target.resolve(META_MESSAGE_FILE_NAME), message + System.lineSeparator());
            writeText(target.resolve(META_PARENT_FILE_NAME), nullToBlank(parentId) + System.lineSeparator());
            writeText(target.resolve(META_CREATED_AT_FILE_NAME),
                    Long.toString(createdAtMillis) + System.lineSeparator());
        } catch (IOException e) {
            throw new RuntimeException("Failed to create snapshot: " + id, e);
        }
        setCurrentSnapshotId(server, id);
        return new SnapshotRef(id, target, parentId, message, createdAtMillis);
    }

    Optional<SnapshotRef> findLatestSnapshot(MinecraftServer server) {
        init(server);
        return listSnapshots(server).stream()
                .max(Comparator.comparingLong(SnapshotRef::createdAtMillis)
                        .thenComparing(SnapshotRef::id));
    }

    Optional<SnapshotRef> findSnapshot(MinecraftServer server, String snapshotId) {
        if (snapshotId == null || snapshotId.isBlank()) {
            return Optional.empty();
        }
        init(server);
        Path path = snapshotsDir.resolve(snapshotId.trim());
        if (!Files.isDirectory(path)) {
            return Optional.empty();
        }
        return Optional.of(readSnapshot(path));
    }

    Optional<SnapshotRef> findCurrentSnapshot(MinecraftServer server) {
        return getOrInferCurrentSnapshotId(server).flatMap(id -> findSnapshot(server, id));
    }

    List<SnapshotRef> listSnapshots(MinecraftServer server) {
        init(server);
        try (Stream<Path> s = Files.list(snapshotsDir)) {
            List<SnapshotRef> snapshots = new ArrayList<>();
            for (Path path : s.filter(Files::isDirectory).toList()) {
                snapshots.add(readSnapshot(path));
            }
            snapshots.sort(Comparator.comparingLong(SnapshotRef::createdAtMillis)
                    .thenComparing(SnapshotRef::id));
            return snapshots;
        } catch (IOException e) {
            ManosabaMagic.LOGGER.error("Failed to list snapshots", e);
            return List.of();
        }
    }

    boolean renameSnapshot(MinecraftServer server, String snapshotId, String message) {
        Optional<SnapshotRef> snapshotOpt = findSnapshot(server, snapshotId);
        if (snapshotOpt.isEmpty()) {
            return false;
        }

        String normalized = normalizeSnapshotMessage(message);
        Path path = snapshotOpt.get().path();
        try {
            writeText(path.resolve("reason.txt"), normalized + System.lineSeparator());
            writeText(path.resolve(META_MESSAGE_FILE_NAME), normalized + System.lineSeparator());
            return true;
        } catch (IOException e) {
            ManosabaMagic.LOGGER.error("Failed to rename Hiro timeline snapshot {}", snapshotId, e);
            return false;
        }
    }

    Optional<String> getCurrentSnapshotId(MinecraftServer server) {
        init(server);
        return readTrimmedText(currentSnapshotFile);
    }

    Optional<String> getOrInferCurrentSnapshotId(MinecraftServer server) {
        Optional<String> current = getCurrentSnapshotId(server);
        if (current.isPresent()) {
            return current;
        }

        Optional<SnapshotRef> latest = findLatestSnapshot(server);
        latest.ifPresent(snapshot -> setCurrentSnapshotId(server, snapshot.id()));
        return latest.map(SnapshotRef::id);
    }

    void setCurrentSnapshotId(MinecraftServer server, String snapshotId) {
        init(server);
        try {
            writeText(currentSnapshotFile, nullToBlank(snapshotId) + System.lineSeparator());
        } catch (IOException e) {
            throw new RuntimeException("Failed to update current Hiro timeline snapshot", e);
        }
    }

    Optional<String> getNextSnapshotMessage(MinecraftServer server) {
        init(server);
        return readTrimmedText(nextMessageFile);
    }

    void setNextSnapshotMessage(MinecraftServer server, String message) {
        init(server);
        try {
            writeText(nextMessageFile, normalizeEditableMessage(message) + System.lineSeparator());
        } catch (IOException e) {
            throw new RuntimeException("Failed to update next Hiro timeline message", e);
        }
    }

    Optional<String> consumeNextSnapshotMessage(MinecraftServer server) {
        Optional<String> next = getNextSnapshotMessage(server);
        if (next.isPresent()) {
            setNextSnapshotMessage(server, "");
        }
        return next;
    }

    Optional<String> getSelectedRollbackSnapshotId(MinecraftServer server) {
        init(server);
        return readTrimmedText(selectedRollbackFile);
    }

    void setSelectedRollbackSnapshotId(MinecraftServer server, String snapshotId) {
        init(server);
        try {
            writeText(selectedRollbackFile, nullToBlank(snapshotId) + System.lineSeparator());
        } catch (IOException e) {
            throw new RuntimeException("Failed to update selected Hiro rollback snapshot", e);
        }
    }

    Optional<String> consumeSelectedRollbackSnapshotId(MinecraftServer server) {
        Optional<String> selected = getSelectedRollbackSnapshotId(server);
        if (selected.isPresent()) {
            setSelectedRollbackSnapshotId(server, "");
        }
        return selected;
    }

    Path createBranchFromSnapshot(MinecraftServer server, SnapshotRef snapshot, String transitionId) {
        init(server);
        String branchId = "branch_" + TS_FMT.format(LocalDateTime.now()) + "_" + shortId(transitionId);
        Path branch = branchesDir.resolve(branchId);
        try {
            Files.createDirectories(branch);
            copyDirectoryChildren(snapshot.path(), branch);
            writeText(branch.resolve("from_snapshot.txt"), snapshot.id() + System.lineSeparator());
        } catch (IOException e) {
            throw new RuntimeException("Failed to create branch from snapshot " + snapshot.id(), e);
        }
        return branch;
    }

    void applyBranchToWorld(MinecraftServer server, Path branch) {
        init(server);
        try {
            clearWorldRootForApply();
            copyDirectoryChildren(branch, worldRoot);
        } catch (IOException e) {
            throw new RuntimeException("Failed to apply branch to world root: " + branch, e);
        }
    }

    private void clearWorldRootForApply() throws IOException {
        try (Stream<Path> s = Files.list(worldRoot)) {
            for (Path child : s.toList()) {
                String name = child.getFileName().toString();
                if (TIMELINE_DIR_NAME.equals(name) || "session.lock".equals(name)) {
                    continue;
                }
                deleteRecursively(child);
            }
        }
    }

    private void copyWorldInto(Path targetRoot) throws IOException {
        copyDirectoryChildren(worldRoot, targetRoot);
    }

    private void copyDirectoryChildren(Path sourceRoot, Path targetRoot) throws IOException {
        try (Stream<Path> s = Files.list(sourceRoot)) {
            for (Path child : s.toList()) {
                String name = child.getFileName().toString();
                if (TIMELINE_DIR_NAME.equals(name) || "session.lock".equals(name)) {
                    continue;
                }
                Path target = targetRoot.resolve(name);
                copyRecursively(child, target);
            }
        }
    }

    private static void copyRecursively(Path src, Path dst) throws IOException {
        if (Files.isDirectory(src)) {
            Files.createDirectories(dst);
            try (Stream<Path> entries = Files.list(src)) {
                for (Path child : entries.toList()) {
                    copyRecursively(child, dst.resolve(child.getFileName().toString()));
                }
            }
            return;
        }
        Files.createDirectories(dst.getParent());
        Files.copy(src, dst, StandardCopyOption.REPLACE_EXISTING, StandardCopyOption.COPY_ATTRIBUTES);
    }

    private static void deleteRecursively(Path path) throws IOException {
        if (!Files.exists(path)) {
            return;
        }
        Files.walkFileTree(path, new SimpleFileVisitor<>() {
            @Override
            public FileVisitResult visitFile(Path file, BasicFileAttributes attrs) throws IOException {
                Files.deleteIfExists(file);
                return FileVisitResult.CONTINUE;
            }

            @Override
            public FileVisitResult postVisitDirectory(Path dir, IOException exc) throws IOException {
                Files.deleteIfExists(dir);
                return FileVisitResult.CONTINUE;
            }
        });
    }

    private static void writeText(Path path, String content) throws IOException {
        Files.createDirectories(path.getParent());
        Files.writeString(path, content);
    }

    private SnapshotRef readSnapshot(Path path) {
        String id = path.getFileName().toString();
        String parentId = readTrimmedText(path.resolve(META_PARENT_FILE_NAME)).orElse(null);
        String message = readTrimmedText(path.resolve(META_MESSAGE_FILE_NAME))
                .or(() -> readTrimmedText(path.resolve("reason.txt")))
                .orElse(id);
        long createdAtMillis = readTrimmedText(path.resolve(META_CREATED_AT_FILE_NAME))
                .flatMap(HiroTimelineStorage::parseLong)
                .orElseGet(() -> inferCreatedAtMillis(path, id));
        return new SnapshotRef(id, path, parentId, message, createdAtMillis);
    }

    private static Optional<String> readTrimmedText(Path path) {
        if (path == null || !Files.exists(path)) {
            return Optional.empty();
        }
        try {
            String text = Files.readString(path).trim();
            return text.isBlank() ? Optional.empty() : Optional.of(text);
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    private static Optional<Long> parseLong(String value) {
        try {
            return Optional.of(Long.parseLong(value));
        } catch (NumberFormatException ex) {
            return Optional.empty();
        }
    }

    private static long inferCreatedAtMillis(Path path, String snapshotId) {
        if (snapshotId != null && snapshotId.startsWith("snapshot_")) {
            try {
                LocalDateTime parsed = LocalDateTime.parse(snapshotId.substring("snapshot_".length()), TS_FMT);
                return parsed.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli();
            } catch (DateTimeParseException ignored) {
            }
        }
        try {
            return Files.getLastModifiedTime(path).toMillis();
        } catch (IOException e) {
            return 0L;
        }
    }

    static String normalizeSnapshotMessage(String message) {
        String normalized = normalizeEditableMessage(message);
        return normalized.isBlank() ? "未命名时间点" : normalized;
    }

    static String normalizeEditableMessage(String message) {
        if (message == null) {
            return "";
        }
        String normalized = message.replace('\r', ' ').replace('\n', ' ').trim();
        if (normalized.length() > 80) {
            normalized = normalized.substring(0, 80).trim();
        }
        return normalized;
    }

    private static String nullToBlank(String value) {
        return value == null ? "" : value;
    }

    private static String shortId(String id) {
        return id == null || id.length() < 8 ? "transition" : id.substring(0, 8);
    }

    record SnapshotRef(String id, Path path, String parentId, String message, long createdAtMillis) {
    }

    static long getOverworldDay(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (level == null) {
            return 0L;
        }
        return level.getDayTime() / 24000L;
    }

    static long getOverworldTimeOfDay(MinecraftServer server) {
        ServerLevel level = server.overworld();
        if (level == null) {
            return 0L;
        }
        return level.getDayTime() % 24000L;
    }
}
