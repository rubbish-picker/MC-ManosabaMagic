package com.rubbishpicker.manosabamagic.coco;

import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.phys.Vec3;

import java.util.*;

/**
 * Spatial partitioning system for efficient player proximity queries.
 * Divides the world into a grid to reduce the number of distance checks needed.
 *
 * <p>Instead of checking every player against every other player (O(n²)),
 * we only check players in nearby grid cells, significantly reducing comparisons
 * when players are spread out.
 */
public class SpatialPlayerPartition {
    private static final int CELL_SIZE = 32; // Size of each grid cell in blocks

    private final Map<CellKey, Set<ServerPlayer>> grid = new HashMap<>();

    /**
     * Clear all players from the partition.
     */
    public void clear() {
        grid.clear();
    }

    /**
     * Add a player to the spatial partition.
     * @param player The player to add
     */
    public void addPlayer(ServerPlayer player) {
        CellKey key = getCellKey(player.position());
        grid.computeIfAbsent(key, k -> new HashSet<>()).add(player);
    }

    /**
     * Get all players within a certain range of a position.
     * This uses the spatial grid to quickly filter out distant players.
     *
     * @param center The center position
     * @param range The maximum distance
     * @return Set of players within range (may include some slightly outside range)
     */
    public Set<ServerPlayer> getPlayersNear(Vec3 center, double range) {
        Set<ServerPlayer> result = new HashSet<>();

        // Calculate which cells we need to check
        int cellRadius = (int) Math.ceil(range / CELL_SIZE);
        CellKey centerKey = getCellKey(center);

        // Check all cells within the radius
        for (int dx = -cellRadius; dx <= cellRadius; dx++) {
            for (int dz = -cellRadius; dz <= cellRadius; dz++) {
                CellKey key = new CellKey(centerKey.x + dx, centerKey.z + dz);
                Set<ServerPlayer> cellPlayers = grid.get(key);
                if (cellPlayers != null) {
                    result.addAll(cellPlayers);
                }
            }
        }

        return result;
    }

    /**
     * Get the cell key for a position.
     */
    private CellKey getCellKey(Vec3 pos) {
        int cellX = (int) Math.floor(pos.x / CELL_SIZE);
        int cellZ = (int) Math.floor(pos.z / CELL_SIZE);
        return new CellKey(cellX, cellZ);
    }

    /**
     * Key for a grid cell. Only uses X and Z coordinates (ignores Y).
     */
    private static class CellKey {
        final int x;
        final int z;

        CellKey(int x, int z) {
            this.x = x;
            this.z = z;
        }

        @Override
        public boolean equals(Object o) {
            if (this == o) return true;
            if (!(o instanceof CellKey)) return false;
            CellKey cellKey = (CellKey) o;
            return x == cellKey.x && z == cellKey.z;
        }

        @Override
        public int hashCode() {
            return Objects.hash(x, z);
        }

        @Override
        public String toString() {
            return "Cell(" + x + ", " + z + ")";
        }
    }
}
