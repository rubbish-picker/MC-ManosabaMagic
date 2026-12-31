package com.rubbishpicker.manosabamagic.worldgit;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.worldgit.WorldGitService.CommittedChange;

import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.world.level.storage.LevelResource;

final class WorldGitStorage {
    private static final String TIMELINE_DIR_NAME = "manosaba_timeline";
    private static final String WORLDGIT_DIR_NAME = "worldgit";
    private static final String COMMITS_DIR_NAME = "commits";
    private static final String CURRENT_COMMIT_FILE_NAME = "current_commit.txt";
    private static final String WORKING_FILE_NAME = "working_changes.nbt";
    private static final DateTimeFormatter TS_FMT = DateTimeFormatter.ofPattern("yyyyMMdd_HHmmss_SSS");

    private int lastWrittenChangeCount;

    String writeCommit(MinecraftServer server, String requestedCommitId, String reason, List<CommittedChange> changes) {
        Path root = root(server);
        Path commitsDir = root.resolve(COMMITS_DIR_NAME);
        String baseCommitId = normalizeCommitId(requestedCommitId)
                .orElseGet(() -> "worldgit_" + TS_FMT.format(LocalDateTime.now()));
        String commitId = uniqueCommitId(commitsDir, baseCommitId);
        Path commitPath = commitsDir.resolve(commitId + ".nbt");
        String parentId = getCurrentCommitId(server).orElse("");

        CompoundTag tag = new CompoundTag();
        tag.putString("id", commitId);
        tag.putString("parent", parentId);
        tag.putString("reason", reason == null ? "" : reason);
        tag.putLong("created_at", System.currentTimeMillis());
        ListTag changeList = new ListTag();
        for (CommittedChange change : changes) {
            changeList.add(change.toTag());
        }
        tag.put("changes", changeList);

        try {
            Files.createDirectories(commitsDir);
            NbtIo.writeCompressed(tag, commitPath);
            setCurrentCommitId(server, commitId);
            lastWrittenChangeCount = changes.size();
            return commitId;
        } catch (IOException e) {
            throw new RuntimeException("Failed to write worldgit commit " + commitId, e);
        }
    }

    void writeWorkingChanges(MinecraftServer server, List<CommittedChange> changes) {
        CompoundTag tag = new CompoundTag();
        ListTag changeList = new ListTag();
        for (CommittedChange change : changes) {
            changeList.add(change.toTag());
        }
        tag.put("changes", changeList);
        try {
            Path path = root(server).resolve(WORKING_FILE_NAME);
            Files.createDirectories(path.getParent());
            NbtIo.writeCompressed(tag, path);
        } catch (IOException e) {
            ManosabaMagic.LOGGER.warn("[WorldGit] failed to save working changes", e);
        }
    }

    List<CommittedChange> readWorkingChanges(MinecraftServer server) {
        Path path = root(server).resolve(WORKING_FILE_NAME);
        if (!Files.exists(path)) {
            return List.of();
        }
        try {
            CompoundTag tag = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
            ListTag list = tag.getList("changes", Tag.TAG_COMPOUND);
            List<CommittedChange> changes = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                CommittedChange.fromTag(server, list.getCompound(i)).ifPresent(changes::add);
            }
            return changes;
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[WorldGit] failed to load working changes", t);
            return List.of();
        }
    }

    Optional<CommitData> readCommit(MinecraftServer server, String commitId) {
        if (commitId == null || commitId.isBlank()) {
            return Optional.empty();
        }
        Path path = root(server).resolve(COMMITS_DIR_NAME).resolve(commitId.trim() + ".nbt");
        if (!Files.exists(path)) {
            return Optional.empty();
        }
        try {
            CompoundTag tag = NbtIo.readCompressed(path, NbtAccounter.unlimitedHeap());
            ListTag list = tag.getList("changes", Tag.TAG_COMPOUND);
            List<CommittedChange> changes = new ArrayList<>();
            for (int i = 0; i < list.size(); i++) {
                CommittedChange.fromTag(server, list.getCompound(i)).ifPresent(changes::add);
            }
            return Optional.of(new CommitData(
                    tag.getString("id"),
                    tag.getString("parent"),
                    tag.getString("reason"),
                    tag.getLong("created_at"),
                    changes));
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("[WorldGit] failed to read commit {}", commitId, t);
            return Optional.empty();
        }
    }

    void clearWorkingChanges(MinecraftServer server) {
        try {
            Files.deleteIfExists(root(server).resolve(WORKING_FILE_NAME));
        } catch (IOException e) {
            ManosabaMagic.LOGGER.warn("[WorldGit] failed to clear working changes", e);
        }
    }

    Optional<String> getCurrentCommitId(MinecraftServer server) {
        Path path = root(server).resolve(CURRENT_COMMIT_FILE_NAME);
        if (!Files.exists(path)) {
            return Optional.empty();
        }
        try {
            String text = Files.readString(path, StandardCharsets.UTF_8).trim();
            return text.isBlank() ? Optional.empty() : Optional.of(text);
        } catch (IOException e) {
            return Optional.empty();
        }
    }

    void setCurrentCommitId(MinecraftServer server, String commitId) {
        Path path = root(server).resolve(CURRENT_COMMIT_FILE_NAME);
        try {
            Files.createDirectories(path.getParent());
            Files.writeString(path, commitId == null ? "" : commitId, StandardCharsets.UTF_8);
        } catch (IOException e) {
            throw new RuntimeException("Failed to update worldgit current commit", e);
        }
    }

    int getLastWrittenChangeCount() {
        return lastWrittenChangeCount;
    }

    private static Path root(MinecraftServer server) {
        Path worldRoot = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
        return worldRoot.resolve(TIMELINE_DIR_NAME).resolve(WORLDGIT_DIR_NAME);
    }

    private static Optional<String> normalizeCommitId(String commitId) {
        if (commitId == null || commitId.isBlank()) {
            return Optional.empty();
        }
        return Optional.of(commitId.trim().replaceAll("[^A-Za-z0-9_.-]", "_"));
    }

    private static String uniqueCommitId(Path commitsDir, String baseCommitId) {
        String commitId = baseCommitId;
        int suffix = 2;
        while (Files.exists(commitsDir.resolve(commitId + ".nbt"))) {
            commitId = baseCommitId + "_" + suffix;
            suffix++;
        }
        return commitId;
    }

    record CommitData(String id, String parentId, String reason, long createdAtMillis, List<CommittedChange> changes) {
    }
}
