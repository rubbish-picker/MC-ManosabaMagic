package com.rubbishpicker.manosabamagic.noa.liquid;

import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;

import net.minecraft.core.BlockPos;
import net.minecraft.resources.ResourceKey;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.material.FluidState;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;
import com.rubbishpicker.manosabamagic.noa.network.payload.NoaLiquidStatusPayload;

@EventBusSubscriber(modid = ManosabaMagic.MODID)
public final class NoaLiquidCarryService {
    private NoaLiquidCarryService() {
    }

    private static final int MIN_DISTANCE = 2;
    private static final int MAX_DISTANCE = 24;
    private static final int DEFAULT_DISTANCE = 6;

    private static final Map<UUID, CarryState> CARRYING = new HashMap<>();

    public enum ToggleResult {
        NO_CHANGE,
        STARTED,
        STOPPED
    }

    private record CarryState(BlockState carriedState, int distance, BlockPos currentPos,
            ResourceKey<Level> dimension) {
        CarryState withDistance(int newDistance) {
            return new CarryState(carriedState, newDistance, currentPos, dimension);
        }

        CarryState withCurrentPos(BlockPos newPos) {
            return new CarryState(carriedState, distance, newPos, dimension);
        }
    }

    public static boolean isCarrying(ServerPlayer player) {
        return player != null && CARRYING.containsKey(player.getUUID());
    }

    public static void clearState(ServerPlayer player) {
        if (player == null) {
            return;
        }
        if (removeCarryState(player, true) != null) {
            PacketDistributor.sendToPlayer(player, NoaLiquidStatusPayload.of(false));
        }
    }

    public static Optional<BlockPos> getCurrentPos(ServerPlayer player) {
        if (player == null) {
            return Optional.empty();
        }
        CarryState state = CARRYING.get(player.getUUID());
        return state != null ? Optional.of(state.currentPos()) : Optional.empty();
    }

    public static ToggleResult toggleCarry(ServerPlayer player, Optional<BlockPos> maybeTarget) {
        if (player == null) {
            return ToggleResult.NO_CHANGE;
        }

        UUID id = player.getUUID();
        CarryState current = CARRYING.get(id);
        if (current != null) {
            // Place: just stop carrying; the block is already placed in the world at
            // currentPos.
            removeCarryState(player, false);
            return ToggleResult.STOPPED;
        }

        if (maybeTarget.isEmpty()) {
            return ToggleResult.NO_CHANGE;
        }

        Level level = player.level();
        BlockPos sourcePos = maybeTarget.get();

        if (!level.isLoaded(sourcePos)) {
            return ToggleResult.NO_CHANGE;
        }

        BlockState sourceState = level.getBlockState(sourcePos);
        FluidState fluidState = sourceState.getFluidState();
        if (fluidState.isEmpty()) {
            return ToggleResult.NO_CHANGE;
        }

        // Avoid messy behavior/trails: only allow picking up source fluid blocks.
        if (!fluidState.isSource()) {
            return ToggleResult.NO_CHANGE;
        }

        // Pick up: remove from world.
        level.setBlock(sourcePos, Blocks.AIR.defaultBlockState(), 3);

        CARRYING.put(id, new CarryState(sourceState, DEFAULT_DISTANCE, sourcePos, level.dimension()));
        return ToggleResult.STARTED;
    }

    public static void adjustDistance(ServerPlayer player, int deltaSteps) {
        if (player == null) {
            return;
        }
        UUID id = player.getUUID();
        CarryState s = CARRYING.get(id);
        if (s == null) {
            return;
        }

        int steps = Integer.signum(deltaSteps);
        if (steps == 0) {
            return;
        }

        int next = clamp(s.distance() + steps, MIN_DISTANCE, MAX_DISTANCE);
        if (next == s.distance()) {
            return;
        }
        CARRYING.put(id, s.withDistance(next));
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        removeCarryState(player, true);
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearState(player);
        }
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        if (event.getEntity() instanceof ServerPlayer player) {
            clearState(player);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server == null) {
            return;
        }

        // Iterate over online players only; drop stale entries and clean placed liquid.
        var carryingIterator = CARRYING.entrySet().iterator();
        while (carryingIterator.hasNext()) {
            var entry = carryingIterator.next();
            if (server.getPlayerList().getPlayer(entry.getKey()) != null) {
                continue;
            }
            cleanupPlacedBlock(server, entry.getValue());
            carryingIterator.remove();
        }

        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            UUID id = player.getUUID();
            CarryState s = CARRYING.get(id);
            if (s == null) {
                continue;
            }
            if (!GenericRegistryTag.hasTag(player, "noa")) {
                clearState(player);
                continue;
            }

            if (s.dimension() != player.level().dimension()) {
                clearState(player);
                continue;
            }

            Level level = player.level();

            BlockPos from = s.currentPos();
            BlockPos to = computeTargetPos(player, s.distance());
            if (to == null || to.equals(from)) {
                continue;
            }

            if (!level.isLoaded(to)) {
                continue;
            }

            if (!canReplaceWithLiquid(level, to)) {
                continue;
            }

            // If the carried block got replaced by something solid, abort to avoid
            // griefing.
            if (!isAirOrLiquid(level, from)) {
                clearState(player);
                continue;
            }

            // Move: clear old, place new.
            if (!from.equals(to)) {
                level.setBlock(from, Blocks.AIR.defaultBlockState(), 3);
                level.setBlock(to, s.carriedState(), 3);
                CARRYING.put(id, s.withCurrentPos(to));

                // 发送位置更新到客户端，用于渲染边框
                PacketDistributor.sendToPlayer(player, NoaLiquidStatusPayload.of(true, to));
            }
        }
    }

    private static BlockPos computeTargetPos(ServerPlayer player, int distance) {
        Vec3 eye = player.getEyePosition();
        Vec3 look = player.getLookAngle();
        Vec3 v = eye.add(look.scale((double) distance));
        return BlockPos.containing(v);
    }

    private static boolean canReplaceWithLiquid(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || !state.getFluidState().isEmpty();
    }

    private static boolean isAirOrLiquid(Level level, BlockPos pos) {
        BlockState state = level.getBlockState(pos);
        return state.isAir() || !state.getFluidState().isEmpty();
    }

    private static int clamp(int v, int min, int max) {
        return Math.max(min, Math.min(max, v));
    }

    private static CarryState removeCarryState(ServerPlayer player, boolean cleanupPlacedBlock) {
        CarryState state = CARRYING.remove(player.getUUID());
        if (state != null && cleanupPlacedBlock) {
            cleanupPlacedBlock(player.getServer(), state);
        }
        return state;
    }

    private static void cleanupPlacedBlock(MinecraftServer server, CarryState state) {
        if (server == null || state == null) {
            return;
        }
        ServerLevel level = server.getLevel(state.dimension());
        if (level == null || !level.isLoaded(state.currentPos())) {
            return;
        }

        BlockState existing = level.getBlockState(state.currentPos());
        if (existing.equals(state.carriedState())) {
            level.setBlock(state.currentPos(), Blocks.AIR.defaultBlockState(), 3);
        }
    }
}
