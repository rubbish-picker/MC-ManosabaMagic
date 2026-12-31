package com.rubbishpicker.manosabamagic.coco;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.coco.network.payload.SetPipTargetPayload;
import com.rubbishpicker.manosabamagic.coco.network.payload.WatchersUpdatePayload;
import com.rubbishpicker.manosabamagic.common.utils.OcclusionUtil;
import com.rubbishpicker.manosabamagic.noa.ml.NoaCocoPaintingSightContribution;

import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class CocoSightScanService {
    private CocoSightScanService() {
    }

    // Constants
    private static final double MIN_DISTANCE_SQUARED_EPSILON = 1.0E-6;
    private static final double FOV_HALF_DIVISOR = 0.5;

    private static int tickCounter = 0;

    private static final Map<UUID, Set<UUID>> WATCHERS_BY_COCO = new HashMap<>();
    private static final Map<UUID, Set<UUID>> LAST_SYNCED = new HashMap<>();

    public static Set<UUID> getWatchers(UUID cocoPlayerId) {
        Set<UUID> set = WATCHERS_BY_COCO.get(cocoPlayerId);
        return set == null ? Set.of() : Set.copyOf(set);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        int interval = Config.COCO_SERVER.scanIntervalTicks.get();
        tickCounter++;
        if (interval <= 0 || (tickCounter % interval) != 0) {
            return;
        }

        scanAndSync(server);
    }

    private static void scanAndSync(MinecraftServer server) {
        Map<UUID, Set<UUID>> next = new HashMap<>();

        for (ServerLevel level : server.getAllLevels()) {
            scanLevel(level, next);
        }

        // Sync diffs to all currently online COCO players
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID aId = player.getUUID();

            if (!GenericRegistryTag.isEligible(player, "coco")) {
                // ensure client is cleared
                if (LAST_SYNCED.remove(aId) != null) {
                    PacketDistributor.sendToPlayer(player, new WatchersUpdatePayload(Set.of()));
                    PacketDistributor.sendToPlayer(player, new SetPipTargetPayload(java.util.Optional.empty()));
                }
                continue;
            }

            Set<UUID> watchers = new HashSet<>(next.getOrDefault(aId, Set.of()));
            watchers.remove(aId);

            int maxWatchers = Config.COCO_SERVER.maxWatchersPerCoco.get();
            if (maxWatchers > 0 && watchers.size() > maxWatchers) {
                int keep = maxWatchers;
                Iterator<UUID> it = watchers.iterator();
                while (it.hasNext()) {
                    it.next();
                    keep--;
                    if (keep <= 0) {
                        break;
                    }
                }
                while (it.hasNext()) {
                    it.next();
                    it.remove();
                }
            }

            Set<UUID> last = LAST_SYNCED.getOrDefault(aId, Set.of());
            if (!watchers.equals(last)) {
                PacketDistributor.sendToPlayer(player, new WatchersUpdatePayload(watchers));
                LAST_SYNCED.put(aId, new HashSet<>(watchers));
            }

            next.put(aId, watchers);
        }

        WATCHERS_BY_COCO.clear();
        WATCHERS_BY_COCO.putAll(next);

        // Drop LAST_SYNCED entries for players that are no longer online
        LAST_SYNCED.keySet().removeIf(uuid -> server.getPlayerList().getPlayer(uuid) == null);
    }

    private static void scanLevel(ServerLevel level, Map<UUID, Set<UUID>> out) {
        double range = Config.COCO_SERVER.range.get();
        double rangeSqr = range * range;
        double fovDegrees = Config.COCO_SERVER.fovDegrees.get();
        boolean includeSpectators = Config.COCO_SERVER.includeSpectatorAsWatcher.get();
        boolean requireLos = Config.COCO_SERVER.requireLineOfSight.get();
        int maxWatchers = Config.COCO_SERVER.maxWatchersPerCoco.get();

        // Seeing a "COCO painting" also counts as seeing COCO (for all COCO players in
        // this level).
        Set<UUID> paintingWatchers = NoaCocoPaintingSightContribution.collectWatchersSeeingTargetPaintings(level);
        if (!paintingWatchers.isEmpty()) {
            for (ServerPlayer a : level.players()) {
                if (!GenericRegistryTag.isEligible(a, "coco")) {
                    continue;
                }
                out.computeIfAbsent(a.getUUID(), k -> new HashSet<>()).addAll(paintingWatchers);
            }
        }

        // Build spatial partition for efficient proximity queries
        SpatialPlayerPartition partition = new SpatialPlayerPartition();
        for (ServerPlayer player : level.players()) {
            partition.addPlayer(player);
        }

        for (ServerPlayer a : level.players()) {
            if (!GenericRegistryTag.isEligible(a, "coco")) {
                continue;
            }

            Set<UUID> watchers = out.computeIfAbsent(a.getUUID(), k -> new HashSet<>());
            Vec3 aEye = a.getEyePosition();
            Vec3 aFeet = a.position();

            // Use spatial partition to get only nearby players
            Set<ServerPlayer> nearbyPlayers = partition.getPlayersNear(a.position(), range);

            for (ServerPlayer b : nearbyPlayers) {
                if (b == a) {
                    continue;
                }
                if (!includeSpectators && b.isSpectator()) {
                    continue;
                }
                if (maxWatchers > 0 && watchers.size() >= maxWatchers) {
                    break;
                }

                // Precise distance check (spatial partition may include some outside range)
                if (b.distanceToSqr(a) > rangeSqr) {
                    continue;
                }

                if (!inFov(b, aEye, fovDegrees)) {
                    continue;
                }

                if (requireLos) {
                    Vec3 bEye = b.getEyePosition();
                    boolean occludedEye = OcclusionUtil.isOccluded(level, bEye, aEye);
                    if (occludedEye) {
                        boolean occludedFeet = OcclusionUtil.isOccluded(level, bEye, aFeet);
                        if (occludedFeet) {
                            continue;
                        }
                    }
                }

                watchers.add(b.getUUID());
            }
        }
    }

    private static boolean inFov(ServerPlayer watcher, Vec3 targetEyePos, double fovDegrees) {
        Vec3 watcherEye = watcher.getEyePosition();
        Vec3 toTarget = targetEyePos.subtract(watcherEye);
        if (toTarget.lengthSqr() < MIN_DISTANCE_SQUARED_EPSILON) {
            return true;
        }

        Vec3 dirToTarget = toTarget.normalize();
        Vec3 look = watcher.getViewVector(1.0F).normalize();

        double threshold = Math.cos(Math.toRadians(fovDegrees * FOV_HALF_DIVISOR));
        return look.dot(dirToTarget) >= threshold;
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        UUID playerId = event.getEntity().getUUID();

        // Clean up all data related to this player to prevent memory leaks
        WATCHERS_BY_COCO.remove(playerId);
        LAST_SYNCED.remove(playerId);
    }
}
