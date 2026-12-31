package com.rubbishpicker.manosabamagic.hiro;

import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.witchfactor.WitchFactorScoreboard;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineSyncPayload;
import com.rubbishpicker.manosabamagic.hiro.network.payload.HiroTimelineTransitionPayload;
import com.rubbishpicker.manosabamagic.hiro.HiroTimelineStorage.SnapshotRef;
import com.rubbishpicker.manosabamagic.worldgit.WorldGitService;

import net.minecraft.network.chat.Component;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtAccounter;
import net.minecraft.nbt.NbtIo;
import net.minecraft.nbt.Tag;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.dedicated.DedicatedServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.util.Mth;
import net.minecraft.world.damagesource.DamageSource;
import net.minecraft.world.damagesource.DamageTypes;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.level.storage.LevelResource;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDeathEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class HiroTimelineService {
    private HiroTimelineService() {
    }

    private static final int CLIENT_PREPARE_TICKS = 10;
    private static final int HALT_DELAY_AFTER_KICK_TICKS = 5;
    private static final int DEFAULT_RECONNECT_DELAY_MS = 250;
    private static final int DEFAULT_MAX_RETRIES = 120;
    private static final String DISCONNECT_REASON_PREFIX = "MM_TIMELINE_SWITCH:";
    private static final long AUTO_SNAPSHOT_TIME_OF_DAY = 0L;
    private static final int RESTART_EXIT_CODE = 42;
    private static final String RESTART_FLAG_FILENAME = ".hiro_timeline_restart.flag";

    private static PendingTransition pendingTransition;
    private static final HiroTimelineStorage STORAGE = new HiroTimelineStorage();
    private static long lastAutoSnapshotDay = Long.MIN_VALUE;

    private static final class PendingTransition {
        final String transitionId;
        final String triggerSource;
        final int disconnectAtTick;
        final SnapshotRef targetSnapshot;
        final List<WitchFactorCarryover> witchFactorCarryovers;
        Path preparedBranch;
        int haltAtTick;
        boolean disconnected;

        PendingTransition(String transitionId, String triggerSource, int disconnectAtTick, SnapshotRef targetSnapshot,
                List<WitchFactorCarryover> witchFactorCarryovers) {
            this.transitionId = transitionId;
            this.triggerSource = triggerSource;
            this.disconnectAtTick = disconnectAtTick;
            this.targetSnapshot = targetSnapshot;
            this.witchFactorCarryovers = witchFactorCarryovers;
            this.haltAtTick = -1;
            this.disconnected = false;
        }
    }

    record WitchFactorCarryover(String playerName, int beforeScore, int targetScore, int delta,
            boolean suicide) {
    }

    public static boolean requestTimelineRollback(MinecraftServer server, String triggerSource) {
        Optional<SnapshotRef> target = resolveDefaultRollbackTarget(server);
        return requestTimelineRollback(server, triggerSource, target.map(SnapshotRef::id).orElse(null), List.of());
    }

    public static boolean requestTimelineRollback(MinecraftServer server, String triggerSource,
            String targetSnapshotId) {
        return requestTimelineRollback(server, triggerSource, targetSnapshotId, List.of());
    }

    public static boolean requestTimelineRollback(ServerPlayer hiroPlayer, String triggerSource) {
        if (hiroPlayer == null) {
            return false;
        }
        Optional<SnapshotRef> target = resolveDefaultRollbackTarget(hiroPlayer.server);
        return requestTimelineRollback(hiroPlayer.server, triggerSource, target.map(SnapshotRef::id).orElse(null),
                createWitchFactorCarryovers(hiroPlayer, false));
    }

    private static boolean requestTimelineRollback(MinecraftServer server, String triggerSource,
            String targetSnapshotId, List<WitchFactorCarryover> witchFactorCarryovers) {
        if (server == null) {
            return false;
        }
        if (pendingTransition != null) {
            return false;
        }

        STORAGE.init(server);
        SnapshotRef snapshot = resolveRequestedSnapshot(server, targetSnapshotId)
                .orElseGet(() -> {
                    ManosabaMagic.LOGGER
                            .info("No Hiro timeline snapshot found; creating baseline snapshot before rollback");
                    server.saveEverything(true, true, true);
                    return STORAGE.createSnapshot(server, "baseline-before-first-rollback");
                });

        int nowTick = server.getTickCount();
        String transitionId = UUID.randomUUID().toString();
        pendingTransition = new PendingTransition(transitionId, triggerSource, nowTick + CLIENT_PREPARE_TICKS,
                snapshot, witchFactorCarryovers);
        applyWitchFactorCarryoversToLivePlayers(server, witchFactorCarryovers);

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PacketDistributor.sendToPlayer(player,
                    new HiroTimelineTransitionPayload(transitionId, DEFAULT_RECONNECT_DELAY_MS, DEFAULT_MAX_RETRIES));
        }

        ManosabaMagic.LOGGER.info(
                "Hiro timeline transition {} scheduled by {}. Target snapshot={}, disconnect tick={}, witchFactorCarryovers={}",
                transitionId, triggerSource, snapshot.id(), pendingTransition.disconnectAtTick,
                witchFactorCarryovers.size());
        return true;
    }

    public static String createManualSnapshot(MinecraftServer server, String reason) {
        server.saveEverything(true, true, true);
        SnapshotRef snapshot = STORAGE.createSnapshot(server, reason);
        createWorldGitCommit(server, snapshot, reason);
        ManosabaMagic.LOGGER.info("Created Hiro timeline snapshot: {}", snapshot.id());
        return snapshot.id();
    }

    public static boolean renameSnapshot(MinecraftServer server, String snapshotId, String message) {
        if (server == null) {
            return false;
        }
        return STORAGE.renameSnapshot(server, snapshotId, message);
    }

    public static void setNextSnapshotMessage(MinecraftServer server, String message) {
        if (server == null) {
            return;
        }
        STORAGE.setNextSnapshotMessage(server, message);
    }

    public static void setSelectedRollbackSnapshotId(MinecraftServer server, String snapshotId) {
        if (server == null) {
            return;
        }
        STORAGE.setSelectedRollbackSnapshotId(server, snapshotId);
    }

    public static void sendTimelineSync(ServerPlayer player, String statusMessage) {
        sendTimelineSync(player, statusMessage, isWitchAwakened(player));
    }

    public static void sendTimelineReadOnlySync(ServerPlayer player, String statusMessage) {
        sendTimelineSync(player, statusMessage, false);
    }

    private static void sendTimelineSync(ServerPlayer player, String statusMessage, boolean canRewindAny) {
        if (player == null || player.server == null) {
            return;
        }

        MinecraftServer server = player.server;
        STORAGE.init(server);
        List<HiroTimelineNode> nodes = STORAGE.listSnapshots(server).stream()
                .sorted(Comparator.comparingLong(SnapshotRef::createdAtMillis)
                        .thenComparing(SnapshotRef::id)
                        .reversed())
                .map(snapshot -> new HiroTimelineNode(
                        snapshot.id(),
                        snapshot.parentId() == null ? "" : snapshot.parentId(),
                        snapshot.message(),
                        snapshot.createdAtMillis()))
                .toList();

        String currentSnapshotId = STORAGE.getOrInferCurrentSnapshotId(server).orElse("");
        String nextSnapshotMessage = STORAGE.getNextSnapshotMessage(server).orElse("");
        String selectedRollbackSnapshotId = STORAGE.getSelectedRollbackSnapshotId(server).orElse("");
        PacketDistributor.sendToPlayer(player, new HiroTimelineSyncPayload(
                nodes,
                currentSnapshotId,
                selectedRollbackSnapshotId,
                nextSnapshotMessage,
                canRewindAny,
                statusMessage == null ? "" : statusMessage));
    }

    public static boolean canPlayerSelectRollbackTarget(ServerPlayer player, String targetSnapshotId) {
        if (player == null || player.server == null || targetSnapshotId == null || targetSnapshotId.isBlank()) {
            return false;
        }
        if (!GenericRegistryTag.hasTag(player, "hiro") || pendingTransition != null) {
            return false;
        }

        MinecraftServer server = player.server;
        STORAGE.init(server);
        Optional<SnapshotRef> currentOpt = STORAGE.findCurrentSnapshot(server);
        Optional<SnapshotRef> targetOpt = STORAGE.findSnapshot(server, targetSnapshotId);
        if (currentOpt.isEmpty() || targetOpt.isEmpty()) {
            return false;
        }

        SnapshotRef current = currentOpt.get();
        SnapshotRef target = targetOpt.get();
        if (current.id().equals(target.id())) {
            return false;
        }

        Map<String, SnapshotRef> index = indexSnapshots(server);
        if (!isAncestorOfCurrent(target.id(), current.id(), index)) {
            return false;
        }

        if (isWitchAwakened(player)) {
            return true;
        }

        return current.parentId() != null && current.parentId().equals(target.id());
    }

    @SubscribeEvent
    public static void onHiroDeath(LivingDeathEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        if (!GenericRegistryTag.hasTag(player, "hiro")) {
            return;
        }
        MinecraftServer server = player.server;
        if (server == null) {
            return;
        }

        String selectedTarget = STORAGE.consumeSelectedRollbackSnapshotId(server)
                .filter(targetId -> canPlayerSelectRollbackTarget(player, targetId))
                .orElse(null);

        boolean suicide = isSelfCausedDeath(player, event.getSource());
        boolean scheduled = requestTimelineRollback(server, "death:" + player.getGameProfile().getName(),
                selectedTarget, createWitchFactorCarryovers(player, suicide));
        if (scheduled) {
            ManosabaMagic.LOGGER.info("Hiro death triggered timeline transition for player {} suicide={}",
                    player.getGameProfile().getName(), suicide);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        runAutoSnapshot(event.getServer());

        if (pendingTransition == null) {
            return;
        }

        MinecraftServer server = event.getServer();
        int tick = server.getTickCount();

        if (!pendingTransition.disconnected && tick >= pendingTransition.disconnectAtTick) {
            runDisconnectPhase(server, pendingTransition);
            return;
        }

        if (pendingTransition.disconnected && pendingTransition.haltAtTick > 0
                && tick >= pendingTransition.haltAtTick) {
            ManosabaMagic.LOGGER.info("Halting server for Hiro timeline transition {}", pendingTransition.transitionId);
            PendingTransition transition = pendingTransition;
            pendingTransition = null;
            transition.haltAtTick = Integer.MAX_VALUE;
            requestServerShutdown(server, transition);
        }
    }

    private static void runDisconnectPhase(MinecraftServer server, PendingTransition transition) {
        ManosabaMagic.LOGGER.info("Executing disconnect phase for Hiro timeline transition {} (trigger={})",
                transition.transitionId, transition.triggerSource);

        try {
            server.saveEverything(true, true, true);
            transition.preparedBranch = STORAGE.createBranchFromSnapshot(server, transition.targetSnapshot,
                    transition.transitionId);
            applyWitchFactorCarryoversToBranch(transition.preparedBranch, transition.witchFactorCarryovers);
            ManosabaMagic.LOGGER.info("Prepared branch {} from snapshot {} for transition {}",
                    transition.preparedBranch.getFileName(), transition.targetSnapshot.id(), transition.transitionId);
        } catch (Throwable t) {
            pendingTransition = null;
            ManosabaMagic.LOGGER.error(
                    "Failed to prepare world branch for Hiro timeline switch {}; transition cancelled",
                    transition.transitionId, t);
            return;
        }

        Component reason = Component.literal(DISCONNECT_REASON_PREFIX + transition.transitionId);
        List<ServerPlayer> playersToDisconnect = new ArrayList<>(server.getPlayerList().getPlayers());
        for (ServerPlayer player : playersToDisconnect) {
            try {
                player.connection.disconnect(reason);
            } catch (Throwable t) {
                ManosabaMagic.LOGGER.warn("Failed to disconnect player {} during transition {}",
                        player.getGameProfile().getName(), transition.transitionId, t);
            }
        }

        transition.disconnected = true;
        transition.haltAtTick = server.getTickCount() + HALT_DELAY_AFTER_KICK_TICKS;
        ManosabaMagic.LOGGER.info(
                "Players disconnected for Hiro timeline transition {}. Server halt scheduled at tick {}.",
                transition.transitionId, transition.haltAtTick);
    }

    private static void runAutoSnapshot(MinecraftServer server) {
        if (server == null || !server.isRunning()) {
            return;
        }
        long day = HiroTimelineStorage.getOverworldDay(server);
        long timeOfDay = HiroTimelineStorage.getOverworldTimeOfDay(server);
        if (timeOfDay != AUTO_SNAPSHOT_TIME_OF_DAY || day == lastAutoSnapshotDay) {
            return;
        }

        try {
            server.saveEverything(true, true, true);
            SnapshotRef snapshot = STORAGE.createSnapshot(server, "auto-day-" + day);
            createWorldGitCommit(server, snapshot, "auto-day-" + day);
            lastAutoSnapshotDay = day;
            ManosabaMagic.LOGGER.info("Auto timeline snapshot created: {} (day={})", snapshot.id(), day);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.error("Failed to create auto timeline snapshot for day {}", day, t);
        }
    }

    private static void requestServerShutdown(MinecraftServer server, PendingTransition transition) {
        if (transition == null || transition.preparedBranch == null) {
            ManosabaMagic.LOGGER.error("Hiro timeline transition missing prepared branch; aborting shutdown apply");
            return;
        }

        boolean shouldTerminateProcess = server instanceof DedicatedServer;

        writeRestartFlag(server);
        STORAGE.setCurrentSnapshotId(server, transition.targetSnapshot.id());
        WorldGitService.setCurrentCommitId(server, transition.targetSnapshot.id());
        STORAGE.setSelectedRollbackSnapshotId(server, "");

        try {
            server.halt(false);
            STORAGE.applyBranchToWorld(server, transition.preparedBranch);
            ManosabaMagic.LOGGER.info("Applied branch {} for Hiro timeline transition {} after server halt",
                    transition.preparedBranch.getFileName(), transition.transitionId);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.error("Failed to apply prepared branch for Hiro timeline transition {}",
                    transition.transitionId, t);
        }

        if (shouldTerminateProcess) {
            ManosabaMagic.LOGGER.info(
                    "Exiting dedicated server process with code {} for Hiro timeline transition {}",
                    RESTART_EXIT_CODE,
                    transition.transitionId);
            System.exit(RESTART_EXIT_CODE);
        }
    }

    private static void createWorldGitCommit(MinecraftServer server, SnapshotRef snapshot, String reason) {
        try {
            WorldGitService.createCommitForHiroSnapshot(server, snapshot.id(), reason);
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.error("Failed to create worldgit commit for Hiro snapshot {}", snapshot.id(), t);
        }
    }

    static List<WitchFactorCarryover> createWitchFactorCarryovers(ServerPlayer player, boolean suicide) {
        if (player == null) {
            return List.of();
        }
        int delta = suicide ? Config.HIRO_SERVER.suicideRewindWitchFactorDelta.get()
                : Config.HIRO_SERVER.rewindWitchFactorDelta.get();
        if (delta <= 0) {
            return List.of();
        }
        int before = WitchFactorScoreboard.getScore(player);
        int target = Mth.clamp(before + delta, WitchFactorScoreboard.MIN_SCORE, WitchFactorScoreboard.MAX_SCORE);
        return List.of(new WitchFactorCarryover(player.getScoreboardName(), before, target, delta, suicide));
    }

    private static void applyWitchFactorCarryoversToLivePlayers(MinecraftServer server,
            Collection<WitchFactorCarryover> carryovers) {
        if (server == null || carryovers == null || carryovers.isEmpty()) {
            return;
        }
        WitchFactorScoreboard.ensureObjective(server);
        for (WitchFactorCarryover carryover : carryovers) {
            ServerPlayer player = server.getPlayerList().getPlayerByName(carryover.playerName());
            if (player == null) {
                continue;
            }
            int applied = WitchFactorScoreboard.setScore(player, carryover.targetScore());
            ManosabaMagic.LOGGER.info(
                    "Hiro rewind witch factor carryover live player={} before={} delta={} target={} applied={} suicide={}",
                    carryover.playerName(), carryover.beforeScore(), carryover.delta(), carryover.targetScore(), applied,
                    carryover.suicide());
        }
    }

    static void applyWitchFactorCarryoversToBranch(Path branch, Collection<WitchFactorCarryover> carryovers) {
        if (branch == null || carryovers == null || carryovers.isEmpty()) {
            return;
        }
        Path scoreboardPath = branch.resolve("data").resolve("scoreboard.dat");
        try {
            Files.createDirectories(scoreboardPath.getParent());
            CompoundTag root = Files.exists(scoreboardPath)
                    ? NbtIo.readCompressed(scoreboardPath, NbtAccounter.unlimitedHeap())
                    : new CompoundTag();
            CompoundTag data = root.contains("data", Tag.TAG_COMPOUND) ? root.getCompound("data") : root;
            ensureWitchFactorObjective(data);
            ListTag scores = data.getList("PlayerScores", Tag.TAG_COMPOUND);
            for (WitchFactorCarryover carryover : carryovers) {
                upsertWitchFactorScore(scores, carryover.playerName(), carryover.targetScore());
                ManosabaMagic.LOGGER.info(
                        "Hiro rewind witch factor carryover branch={} player={} before={} delta={} target={} suicide={}",
                        branch.getFileName(), carryover.playerName(), carryover.beforeScore(), carryover.delta(),
                        carryover.targetScore(), carryover.suicide());
            }
            data.put("PlayerScores", scores);
            if (data != root) {
                root.put("data", data);
            }
            NbtIo.writeCompressed(root, scoreboardPath);
        } catch (Throwable t) {
            throw new RuntimeException("Failed to apply Hiro witch factor carryover to branch scoreboard", t);
        }
    }

    private static void ensureWitchFactorObjective(CompoundTag data) {
        ListTag objectives = data.getList("Objectives", Tag.TAG_COMPOUND);
        for (int i = 0; i < objectives.size(); i++) {
            CompoundTag objective = objectives.getCompound(i);
            if (WitchFactorScoreboard.OBJECTIVE_NAME.equals(objective.getString("Name"))) {
                data.put("Objectives", objectives);
                return;
            }
        }

        CompoundTag objective = new CompoundTag();
        objective.putString("Name", WitchFactorScoreboard.OBJECTIVE_NAME);
        objective.putString("CriteriaName", "dummy");
        objective.putString("DisplayName", "{\"text\":\"" + WitchFactorScoreboard.OBJECTIVE_DISPLAY_NAME + "\"}");
        objective.putString("RenderType", "integer");
        objective.putBoolean("display_auto_update", false);
        objectives.add(objective);
        data.put("Objectives", objectives);
    }

    private static void upsertWitchFactorScore(ListTag scores, String playerName, int score) {
        for (int i = 0; i < scores.size(); i++) {
            CompoundTag entry = scores.getCompound(i);
            if (playerName.equals(entry.getString("Name"))
                    && WitchFactorScoreboard.OBJECTIVE_NAME.equals(entry.getString("Objective"))) {
                entry.putInt("Score", score);
                entry.putBoolean("Locked", true);
                return;
            }
        }

        CompoundTag entry = new CompoundTag();
        entry.putString("Name", playerName);
        entry.putString("Objective", WitchFactorScoreboard.OBJECTIVE_NAME);
        entry.putInt("Score", score);
        entry.putBoolean("Locked", true);
        scores.add(entry);
    }

    static boolean isSelfCausedDeath(ServerPlayer player, DamageSource source) {
        if (player == null || source == null) {
            return false;
        }

        Entity causingEntity = source.getEntity();
        Entity directEntity = source.getDirectEntity();
        if (isOtherEntity(player, causingEntity) || isOtherEntity(player, directEntity)) {
            return false;
        }

        LivingEntity killCredit = player.getKillCredit();
        if (killCredit != null && killCredit != player) {
            return false;
        }

        if (causingEntity == player || directEntity == player) {
            return true;
        }

        return source.is(DamageTypes.FALL)
                || source.is(DamageTypes.FELL_OUT_OF_WORLD)
                || source.is(DamageTypes.GENERIC_KILL)
                || source.is(DamageTypes.IN_FIRE)
                || source.is(DamageTypes.ON_FIRE)
                || source.is(DamageTypes.LAVA)
                || source.is(DamageTypes.HOT_FLOOR)
                || source.is(DamageTypes.IN_WALL)
                || source.is(DamageTypes.CRAMMING)
                || source.is(DamageTypes.DROWN)
                || source.is(DamageTypes.STARVE)
                || source.is(DamageTypes.CACTUS)
                || source.is(DamageTypes.FLY_INTO_WALL)
                || source.is(DamageTypes.MAGIC)
                || source.is(DamageTypes.WITHER)
                || source.is(DamageTypes.DRY_OUT)
                || source.is(DamageTypes.SWEET_BERRY_BUSH)
                || source.is(DamageTypes.FREEZE)
                || source.is(DamageTypes.STALAGMITE)
                || source.is(DamageTypes.BAD_RESPAWN_POINT)
                || source.is(DamageTypes.OUTSIDE_BORDER);
    }

    private static boolean isOtherEntity(ServerPlayer player, Entity entity) {
        return entity != null && entity != player;
    }

    private static void writeRestartFlag(MinecraftServer server) {
        try {
            Path worldRoot = server.getWorldPath(LevelResource.ROOT).toAbsolutePath().normalize();
            LinkedHashSet<Path> flagPaths = new LinkedHashSet<>();
            flagPaths.add(worldRoot.resolve(RESTART_FLAG_FILENAME));
            Path serverRoot = worldRoot.getParent();
            if (serverRoot != null) {
                flagPaths.add(serverRoot.resolve(RESTART_FLAG_FILENAME));
            }
            flagPaths.add(Paths.get(RESTART_FLAG_FILENAME).toAbsolutePath().normalize());

            for (Path flag : flagPaths) {
                Files.writeString(flag, "restart");
                ManosabaMagic.LOGGER.debug("Wrote Hiro timeline restart flag: {}", flag);
            }
        } catch (Throwable t) {
            ManosabaMagic.LOGGER.warn("Failed to write Hiro timeline restart flag", t);
        }
    }

    private static Optional<SnapshotRef> resolveRequestedSnapshot(MinecraftServer server, String targetSnapshotId) {
        if (targetSnapshotId != null && !targetSnapshotId.isBlank()) {
            return STORAGE.findSnapshot(server, targetSnapshotId);
        }
        return resolveDefaultRollbackTarget(server);
    }

    private static Optional<SnapshotRef> resolveDefaultRollbackTarget(MinecraftServer server) {
        STORAGE.init(server);
        Optional<SnapshotRef> current = STORAGE.findCurrentSnapshot(server);
        if (current.isPresent() && current.get().parentId() != null) {
            Optional<SnapshotRef> parent = STORAGE.findSnapshot(server, current.get().parentId());
            if (parent.isPresent()) {
                return parent;
            }
        }
        return STORAGE.findLatestSnapshot(server);
    }

    private static boolean isWitchAwakened(ServerPlayer player) {
        return WitchFactorScoreboard.getStage(player) >= 5;
    }

    private static Map<String, SnapshotRef> indexSnapshots(MinecraftServer server) {
        Map<String, SnapshotRef> index = new HashMap<>();
        for (SnapshotRef snapshot : STORAGE.listSnapshots(server)) {
            index.put(snapshot.id(), snapshot);
        }
        return index;
    }

    private static boolean isAncestorOfCurrent(String targetId, String currentId, Map<String, SnapshotRef> index) {
        String cursor = currentId;
        while (cursor != null && !cursor.isBlank()) {
            SnapshotRef snapshot = index.get(cursor);
            if (snapshot == null) {
                return false;
            }
            cursor = snapshot.parentId();
            if (targetId.equals(cursor)) {
                return true;
            }
        }
        return false;
    }
}
