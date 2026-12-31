package com.rubbishpicker.manosabamagic.shelly;

import java.util.ArrayList;
import java.util.ArrayDeque;
import java.util.HashMap;
import java.util.HashSet;
import java.util.Iterator;
import java.util.List;
import java.util.Map;
import java.util.Queue;
import java.util.Set;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.shelly.compat.CreateSuperGlueCompat;
import com.rubbishpicker.manosabamagic.shelly.entity.ShellyCarriedStructureEntity;
import com.rubbishpicker.manosabamagic.shelly.entity.ShellyCarriedStructureEntity.CarriedBlock;
import com.rubbishpicker.manosabamagic.shelly.entity.ShellyCarriedStructureEntity.CarriedGlueBox;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyDashStatePayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyExplosionEffectPayload;
import com.rubbishpicker.manosabamagic.shelly.network.payload.ShellyShockwaveEffectPayload;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.particles.ParticleTypes;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.sounds.SoundEvents;
import net.minecraft.sounds.SoundSource;
import net.minecraft.tags.BlockTags;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.LivingEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.minecraft.world.phys.Vec3;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.living.LivingDamageEvent;
import net.neoforged.neoforge.event.entity.player.AttackEntityEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class ShellyAbilityService {
    private static final double SHOCKWAVE_COLLISION_SIZE = 1.0D;
    private static final double MIN_DIRECTION_LENGTH_SQR = 1.0E-6D;
    private static final double WALL_JUMP_HORIZONTAL_FACTOR = 0.28D;
    private static final double WALL_JUMP_VERTICAL_FACTOR = 0.96D;
    private static final double DOWNWARD_DASH_THRESHOLD = -0.15D;
    private static final int SPEED_TECH_COYOTE_TICKS = 3;
    private static final int JUMP_BUFFER_TICKS = 5;
    private static final double CHAIN_DIRECTION_DOT_THRESHOLD = 0.55D;
    private static final double SIMPLE_DASH_MAX_DISTANCE = 5.9D;
    private static final double SIMPLE_DASH_EXIT_SPEED = 0.32D;
    private static final double MAX_UPWARD_DASH_Y = 0.45D;
    private static final double LEDGE_CHECK_FORWARD_DISTANCE = 0.55D;
    private static final double LEDGE_CHECK_MID_DISTANCE = 0.24D;
    private static final double LEDGE_CHECK_REAR_DISTANCE = 0.20D;
    private static final double LEDGE_CHECK_LATERAL_OFFSET = 0.28D;
    private static final double LEDGE_CHECK_DOWN_OFFSET = 0.25D;
    private static final double LEDGE_TAKEOFF_CHARGE_DISTANCE = 0.30D;
    private static final double WALL_PROBE_INSET = 0.10D;
    private static final double WALL_PROBE_OUTSET = 0.30D;

    private ShellyAbilityService() {
    }

    private static final class CastState {
        boolean holding;
        long holdStartTick;
    }

    private static final class PendingShockwaveImpact {
        private final ServerLevel level;
        private final UUID casterId;
        private final Vec3 impactPos;
        private final long executeTick;
        private final boolean detonate;

        private PendingShockwaveImpact(ServerLevel level, UUID casterId, Vec3 impactPos, long executeTick,
                boolean detonate) {
            this.level = level;
            this.casterId = casterId;
            this.impactPos = impactPos;
            this.executeTick = executeTick;
            this.detonate = detonate;
        }
    }

    private static final class MovementState {
        boolean dashAvailable = true;
        boolean dashRecovered = true;
        boolean lastSyncedDashAvailable = true;
        boolean lastSyncedDashRecovered = true;
        long dashCooldownEndTick;
        int dashCooldownDurationTicks;
        long lastSyncedDashCooldownEndTick;
        int lastSyncedDashCooldownDurationTicks;
        boolean wasOnGround;
        boolean jumpHeld;
        boolean dashActive;
        boolean dashDownward;
        boolean groundSlideActive;
        boolean ledgeTakeoffReady;
        boolean chargedDashReady;
        boolean groundDashBoostApplied;
        Vec3 dashDirection = Vec3.ZERO;
        Vec3 dashHorizontalDirection = Vec3.ZERO;
        double dashCarrySpeed;
        int dashTicksRemaining;
        int jumpBufferTicksRemaining;
        int superWindowTicks;
        int chargedDashWindowTicks;
        int coyoteTicksRemaining;
        double dashTravelDistance;
        double dashGroundSlideDistance;
        Vec3 dashLastTravelPos;
        Vec3 dashLastGroundPos;
    }

    private static final Map<UUID, Boolean> attackModes = new HashMap<>();
    private static final Map<UUID, CastState> castStates = new HashMap<>();
    private static final Map<UUID, MovementState> movementStates = new HashMap<>();
    private static final Map<UUID, Long> shockwaveCooldownEndTicks = new HashMap<>();
    private static final Map<UUID, UUID> pendingMeleeTargets = new HashMap<>();
    private static final Map<UUID, Integer> carriedStructures = new HashMap<>();
    private static final Map<UUID, String> carriedStructureSources = new HashMap<>();
    private static final List<PendingShockwaveImpact> pendingShockwaveImpacts = new ArrayList<>();

    public static void setAttackMode(Player player, boolean attackMode) {
        UUID playerId = player.getUUID();
        attackModes.put(playerId, attackMode);
        if (!attackMode) {
            castStates.remove(playerId);
            releaseCarriedStructure(player, "mode_switch");
            if (player instanceof ServerPlayer sp) {
                MovementState movementState = movementStates.computeIfAbsent(playerId,
                        ignored -> createMovementState(player));
                PacketDistributor.sendToPlayer(sp, createDashStatePayload(sp, movementState));
                movementState.lastSyncedDashAvailable = movementState.dashAvailable;
                movementState.lastSyncedDashCooldownEndTick = movementState.dashCooldownEndTick;
                movementState.lastSyncedDashCooldownDurationTicks = movementState.dashCooldownDurationTicks;
            }
            return;
        }

        MovementState movementState = movementStates.get(playerId);
        if (movementState != null) {
            stopDash(player, movementState);
        }
    }

    public static boolean isAttackMode(Player player) {
        return attackModes.getOrDefault(player.getUUID(), true);
    }

    public static void handleMagicKey(ServerPlayer player, boolean pressed) {
        if (!GenericRegistryTag.hasTag(player, "shelly")) {
            clearState(player);
            return;
        }
        if (!isAttackMode(player)) {
            if (pressed) {
                tryDash(player);
            }
            return;
        }

        CastState state = castStates.computeIfAbsent(player.getUUID(), ignored -> new CastState());
        long now = player.level().getGameTime();
        if (pressed) {
            if (!state.holding) {
                state.holding = true;
                state.holdStartTick = now;
                tryStartCarryingStructure(player);
            }
            return;
        }

        if (releaseCarriedStructure(player, "magic_key_release")) {
            state.holding = false;
            return;
        }

        if (!state.holding) {
            return;
        }

        state.holding = false;
        long heldTicks = Math.max(0L, now - state.holdStartTick);
        if (heldTicks >= Config.SHELLY_SERVER.shockwaveChargeTicks.get()) {
            castShockwave(player);
        }
    }

    public static void handleJumpKey(ServerPlayer player, boolean pressed) {
        if (!GenericRegistryTag.hasTag(player, "shelly") || isAttackMode(player)) {
            return;
        }

        MovementState state = movementStates.computeIfAbsent(player.getUUID(), ignored -> createMovementState(player));
        if (pressed && !state.jumpHeld) {
            state.jumpBufferTicksRemaining = JUMP_BUFFER_TICKS;
            logMovement(player, "jump_buffer", state, "pressed=true");
        }
        state.jumpHeld = pressed;
    }

    public static void clearState(Player player) {
        if (player == null) {
            return;
        }
        UUID playerId = player.getUUID();
        MovementState movementState = movementStates.get(playerId);
        if (movementState != null) {
            stopDash(player, movementState);
        }
        attackModes.remove(playerId);
        castStates.remove(playerId);
        movementStates.remove(playerId);
        shockwaveCooldownEndTicks.remove(playerId);
        pendingMeleeTargets.remove(playerId);
        carriedStructureSources.remove(playerId);
        releaseCarriedStructure(player, "clear_state");
    }

    private record StructureSelection(List<BlockPos> positions, String source, Set<Entity> glueEntities) {
        static StructureSelection empty() {
            return new StructureSelection(List.of(), "none", Set.of());
        }
    }

    public static boolean startStructureCarryForAutomation(ServerPlayer player) {
        return tryStartCarryingStructure(player);
    }

    public static boolean releaseStructureForAutomation(ServerPlayer player) {
        return releaseCarriedStructure(player, "automation_release");
    }

    public static boolean hasCarriedStructureForAutomation(ServerPlayer player) {
        return findCarriedStructure(player) != null;
    }

    public static String carriedStructureSourceForAutomation(ServerPlayer player) {
        return carriedStructureSources.getOrDefault(player.getUUID(), "");
    }

    public static int carriedStructureGlueBoxCountForAutomation(ServerPlayer player) {
        ShellyCarriedStructureEntity entity = findCarriedStructure(player);
        return entity == null ? 0 : entity.carriedGlueBoxCount();
    }

    private static void tryDash(ServerPlayer player) {
        MovementState state = movementStates.computeIfAbsent(player.getUUID(), ignored -> createMovementState(player));
        if (!state.dashAvailable) {
            return;
        }

        Vec3 dashDirection = resolveDashDirection(player);
        Vec3 horizontalDirection = resolveDashHorizontalAxis(player, dashDirection);
        double dashSpeed = Config.SHELLY_SERVER.dashSpeed.get();
        Vec3 dashVelocity = createDashVelocity(dashDirection, dashSpeed);
        double inheritedHorizontalSpeed = inheritedHorizontalSpeed(player, horizontalDirection);

        state.dashAvailable = false;
        state.dashRecovered = false;
        state.dashActive = true;
        state.groundDashBoostApplied = false;
        state.dashDownward = dashDirection.y <= DOWNWARD_DASH_THRESHOLD;
        state.groundSlideActive = false;
        state.ledgeTakeoffReady = false;
        state.chargedDashReady = false;
        state.dashDirection = dashDirection;
        state.dashHorizontalDirection = horizontalDirection;
        state.dashCarrySpeed = resolveDashCarrySpeed(dashDirection, dashVelocity, inheritedHorizontalSpeed);
        state.dashTicksRemaining = Config.SHELLY_SERVER.dashDurationTicks.get();
        state.jumpBufferTicksRemaining = 0;
        state.superWindowTicks = 0;
        state.chargedDashWindowTicks = 0;
        state.coyoteTicksRemaining = 0;
        state.dashTravelDistance = 0.0D;
        state.dashGroundSlideDistance = 0.0D;
        state.dashLastTravelPos = player.position();
        state.dashLastGroundPos = player.position();
        state.dashCooldownDurationTicks = Math.max(0, Config.SHELLY_SERVER.dashCooldownTicks.get());
        state.dashCooldownEndTick = player.serverLevel().getGameTime() + state.dashCooldownDurationTicks;

        player.setNoGravity(true);
        player.hasImpulse = true;
        player.hurtMarked = true;
        player.fallDistance = 0.0F;
        player.setDeltaMovement(dashVelocity);
        logMovement(player, "dash_start", state,
                "dir=" + formatVec(dashDirection) + " axis=" + formatVec(horizontalDirection)
                        + " carry=" + formatDouble(state.dashCarrySpeed));

        player.serverLevel().playSound(
                null,
                player.getX(), player.getY(), player.getZ(),
                SoundEvents.PLAYER_ATTACK_SWEEP,
                SoundSource.PLAYERS,
                0.85F,
                0.75F);
    }

    private static boolean tryStartCarryingStructure(ServerPlayer player) {
        if (findCarriedStructure(player) != null) {
            return true;
        }
        BlockHitResult hit = raycastBlock(player, Config.SHELLY_SERVER.carriedStructureReach.get());
        if (hit.getType() != HitResult.Type.BLOCK) {
            return false;
        }

        ServerLevel level = player.serverLevel();
        BlockPos origin = hit.getBlockPos();
        StructureSelection selection = collectStructure(level, origin,
                Config.SHELLY_SERVER.carriedStructureMaxBlocks.get());
        List<BlockPos> positions = selection.positions();
        if (positions.isEmpty()) {
            return false;
        }

        Bounds bounds = Bounds.from(positions);
        List<CarriedGlueBox> glueBoxes = CreateSuperGlueCompat.captureAndRemove(level, selection.glueEntities(),
                bounds.min());
        List<CarriedBlock> carriedBlocks = new ArrayList<>(positions.size());
        for (BlockPos pos : positions) {
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            carriedBlocks.add(new CarriedBlock(pos.subtract(bounds.min()), state, saveBlockEntity(level, pos)));
        }
        if (carriedBlocks.isEmpty()) {
            return false;
        }

        for (BlockPos pos : positions) {
            level.removeBlockEntity(pos);
            level.setBlock(pos, Blocks.AIR.defaultBlockState(),
                    Block.UPDATE_CLIENTS | Block.UPDATE_KNOWN_SHAPE | Block.UPDATE_SUPPRESS_DROPS);
        }

        ShellyCarriedStructureEntity entity = new ShellyCarriedStructureEntity(
                level,
                player.getUUID(),
                Vec3.atLowerCornerOf(bounds.min()),
                bounds.sizeX(),
                bounds.sizeY(),
                bounds.sizeZ(),
                carriedBlocks,
                glueBoxes);
        level.addFreshEntity(entity);
        carriedStructures.put(player.getUUID(), entity.getId());
        carriedStructureSources.put(player.getUUID(), selection.source());
        ManosabaMagic.LOGGER.info(
                "[ShellyStructure] pickup player={} uuid={} source={} origin={} min={} size=({}, {}, {}) blocks={} glueBoxes={} max={}",
                player.getName().getString(),
                entity.getUUID(),
                selection.source(),
                origin,
                bounds.min(),
                bounds.sizeX(),
                bounds.sizeY(),
                bounds.sizeZ(),
                carriedBlocks.size(),
                glueBoxes.size(),
                Config.SHELLY_SERVER.carriedStructureMaxBlocks.get());
        return true;
    }

    private static void updateCarriedStructure(ServerPlayer player) {
        ShellyCarriedStructureEntity entity = findCarriedStructure(player);
        if (entity == null) {
            carriedStructures.remove(player.getUUID());
            return;
        }
        double distance = Config.SHELLY_SERVER.carriedStructureHoldDistance.get();
        Vec3 target = player.getEyePosition().add(resolveLookDirection(player).scale(distance));
        entity.applyPull(target, Config.SHELLY_SERVER.carriedStructurePullStrength.get(),
                Config.SHELLY_SERVER.carriedStructureMaxSpeed.get());
    }

    private static boolean releaseCarriedStructure(Player player, String reason) {
        if (!(player instanceof ServerPlayer serverPlayer)) {
            carriedStructures.remove(player.getUUID());
            carriedStructureSources.remove(player.getUUID());
            return false;
        }
        ShellyCarriedStructureEntity entity = findCarriedStructure(serverPlayer);
        if (entity == null) {
            carriedStructures.remove(serverPlayer.getUUID());
            carriedStructureSources.remove(serverPlayer.getUUID());
            return false;
        }
        carriedStructures.remove(serverPlayer.getUUID());
        carriedStructureSources.remove(serverPlayer.getUUID());
        ManosabaMagic.LOGGER.info(
                "[ShellyStructure] release player={} uuid={} reason={} pos={} bbox={} delta={} blocks={}",
                serverPlayer.getName().getString(),
                entity.getUUID(),
                reason,
                entity.position(),
                entity.getBoundingBox(),
                entity.getDeltaMovement(),
                entity.carriedBlockCount());
        entity.setDeltaMovement(entity.getDeltaMovement().multiply(0.35D, 0.6D, 0.35D));
        entity.setNoGravity(false);
        entity.releaseControl();
        return true;
    }

    private static ShellyCarriedStructureEntity findCarriedStructure(ServerPlayer player) {
        Integer id = carriedStructures.get(player.getUUID());
        if (id == null) {
            return null;
        }
        Entity entity = player.serverLevel().getEntity(id);
        if (entity instanceof ShellyCarriedStructureEntity carried && !carried.isRemoved()) {
            return carried;
        }
        carriedStructureSources.remove(player.getUUID());
        return null;
    }

    private static BlockHitResult raycastBlock(ServerPlayer player, double reach) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(resolveLookDirection(player).scale(reach));
        return player.serverLevel().clip(new ClipContext(eye, end, ClipContext.Block.OUTLINE,
                ClipContext.Fluid.NONE, player));
    }

    private static StructureSelection collectStructure(ServerLevel level, BlockPos origin, int maxBlocks) {
        StructureSelection glued = collectCreateGluedStructure(level, origin, maxBlocks);
        if (!glued.positions().isEmpty()) {
            return glued;
        }
        List<BlockPos> connected = collectConnectedStructure(level, origin, maxBlocks);
        if (connected.isEmpty()) {
            return StructureSelection.empty();
        }
        return new StructureSelection(connected, "vanilla-connected", Set.of());
    }

    private static StructureSelection collectCreateGluedStructure(ServerLevel level, BlockPos origin, int maxBlocks) {
        if (!CreateSuperGlueCompat.isAvailable()) {
            return StructureSelection.empty();
        }
        if (!isCarryableBlock(level, origin, level.getBlockState(origin))) {
            return StructureSelection.empty();
        }
        List<BlockPos> result = new ArrayList<>();
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        Set<Entity> glueEntities = new HashSet<>();
        queue.add(origin.immutable());
        visited.add(origin.immutable());
        while (!queue.isEmpty()) {
            if (result.size() >= maxBlocks) {
                ManosabaMagic.LOGGER.info(
                        "[ShellyStructure] pickup rejected source=create-super-glue origin={} reason=exceeds_max max={} visited={} cachedGlues={}",
                        origin, maxBlocks, visited.size(), glueEntities.size());
                return StructureSelection.empty();
            }
            BlockPos current = queue.remove();
            BlockState state = level.getBlockState(current);
            if (!isCarryableBlock(level, current, state)) {
                continue;
            }
            result.add(current);
            for (Direction direction : Direction.values()) {
                if (!CreateSuperGlueCompat.isGlued(level, current, direction, glueEntities)) {
                    continue;
                }
                BlockPos next = current.relative(direction).immutable();
                if (!visited.add(next)) {
                    continue;
                }
                if (!isCarryableBlock(level, next, level.getBlockState(next))) {
                    continue;
                }
                queue.add(next);
            }
        }
        if (result.size() < 2 || glueEntities.isEmpty()) {
            return StructureSelection.empty();
        }
        return new StructureSelection(result, "create-super-glue", glueEntities);
    }

    private static List<BlockPos> collectConnectedStructure(ServerLevel level, BlockPos origin, int maxBlocks) {
        List<BlockPos> result = new ArrayList<>();
        if (!isCarryableBlock(level, origin, level.getBlockState(origin))) {
            return result;
        }
        Set<BlockPos> visited = new HashSet<>();
        Queue<BlockPos> queue = new ArrayDeque<>();
        queue.add(origin.immutable());
        visited.add(origin.immutable());
        while (!queue.isEmpty() && result.size() < maxBlocks) {
            BlockPos current = queue.remove();
            BlockState state = level.getBlockState(current);
            if (!isCarryableBlock(level, current, state)) {
                continue;
            }
            result.add(current);
            for (Direction direction : Direction.values()) {
                BlockPos next = current.relative(direction).immutable();
                if (visited.add(next)) {
                    queue.add(next);
                }
            }
        }
        if (!queue.isEmpty()) {
            for (BlockPos pending : queue) {
                if (isCarryableBlock(level, pending, level.getBlockState(pending))) {
                    ManosabaMagic.LOGGER.info(
                            "[ShellyStructure] pickup rejected source=vanilla-connected origin={} reason=exceeds_max max={}",
                            origin, maxBlocks);
                    return List.of();
                }
            }
        }
        return result;
    }

    private static boolean isCarryableBlock(ServerLevel level, BlockPos pos, BlockState state) {
        return !state.isAir() && state.getDestroySpeed(level, pos) >= 0.0F;
    }

    private static CompoundTag saveBlockEntity(ServerLevel level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        return blockEntity == null ? null : blockEntity.saveWithFullMetadata(level.registryAccess());
    }

    private static void syncDashStateIfChanged(ServerPlayer player, MovementState state) {
        if (state.dashAvailable != state.lastSyncedDashAvailable
                || state.dashRecovered != state.lastSyncedDashRecovered
                || state.dashCooldownEndTick != state.lastSyncedDashCooldownEndTick
                || state.dashCooldownDurationTicks != state.lastSyncedDashCooldownDurationTicks) {
            state.lastSyncedDashAvailable = state.dashAvailable;
            state.lastSyncedDashRecovered = state.dashRecovered;
            state.lastSyncedDashCooldownEndTick = state.dashCooldownEndTick;
            state.lastSyncedDashCooldownDurationTicks = state.dashCooldownDurationTicks;
            PacketDistributor.sendToPlayer(player, createDashStatePayload(player, state));
        }
    }

    private static ShellyDashStatePayload createDashStatePayload(ServerPlayer player, MovementState state) {
        long remaining = Math.max(0L, state.dashCooldownEndTick - player.serverLevel().getGameTime());
        return new ShellyDashStatePayload(state.dashAvailable, state.dashRecovered,
                (int) Math.min(Integer.MAX_VALUE, remaining),
                state.dashCooldownDurationTicks);
    }

    private static MovementState createMovementState(Player player) {
        MovementState state = new MovementState();
        state.wasOnGround = player.onGround();
        return state;
    }

    private static void updateMovementState(ServerPlayer player) {
        MovementState state = movementStates.computeIfAbsent(player.getUUID(), ignored -> createMovementState(player));
        boolean onGround = player.onGround();

        if (state.dashActive) {
            applyDashMovement(player, state, onGround);
        } else if (player.isNoGravity()) {
            player.setNoGravity(false);
        }

        onGround = player.onGround();

        updateDashTravelDistance(player, state);
        applySimpleDashDistanceCap(player, state);
        updateGroundTechState(player, state, onGround);

        if (!state.dashActive) {
            tickDashTechWindows(player, state, onGround);
        }

        if (state.jumpBufferTicksRemaining > 0) {
            if (tryWallJump(player, state) || tryMomentumJump(player, state, onGround)) {
                state.jumpBufferTicksRemaining = 0;
                onGround = player.onGround();
            } else {
                state.jumpBufferTicksRemaining--;
            }
        }

        if (onGround) {
            if (!state.wasOnGround && !state.dashActive) {
                state.dashRecovered = true;
            }
            state.coyoteTicksRemaining = 0;
            state.wasOnGround = true;
            if (!state.groundSlideActive && !state.dashActive) {
                clearDashTechState(state);
            }
            state.dashAvailable = state.dashRecovered
                    && player.serverLevel().getGameTime() >= state.dashCooldownEndTick;
            syncDashStateIfChanged(player, state);
            return;
        }

        // In liquid: keep recovery satisfied without needing to land
        if (!state.dashRecovered && player.isInWater()) {
            state.dashRecovered = true;
        }

        if (state.wasOnGround) {
            state.coyoteTicksRemaining = SPEED_TECH_COYOTE_TICKS;
        } else if (state.coyoteTicksRemaining > 0) {
            state.coyoteTicksRemaining--;
        }

        state.wasOnGround = false;
        state.dashAvailable = state.dashRecovered && player.serverLevel().getGameTime() >= state.dashCooldownEndTick;
        syncDashStateIfChanged(player, state);
    }

    private static boolean tryMomentumJump(ServerPlayer player, MovementState state, boolean onGround) {
        if (!hasSpeedTechWindow(state)) {
            logMovement(player, "jump_reject", state, "reason=no_tech_window onGround=" + onGround);
            return false;
        }

        boolean groundedSuper = onGround && (state.dashActive || state.groundSlideActive || state.superWindowTicks > 0);
        boolean airborneSuper = !onGround && (state.coyoteTicksRemaining > 0 || state.superWindowTicks > 0
                || state.chargedDashWindowTicks > 0);
        if (!groundedSuper && !airborneSuper) {
            logMovement(player, "jump_reject", state, "reason=no_ground_or_air_window onGround=" + onGround);
            return false;
        }

        boolean groundedLedgeTakeoff = onGround && isLedgeTakeoffPosition(player, state);
        boolean downwardTech = state.dashDownward;
        Vec3 horizontalDirection = movementAxis(player, state);
        if (horizontalDirection.lengthSqr() < MIN_DIRECTION_LENGTH_SQR) {
            logMovement(player, "jump_reject", state, "reason=no_axis");
            return false;
        }

        Vec3 velocity = player.getDeltaMovement();
        double currentHorizontalSpeed = Math.max(projectedSpeedAlong(velocity, horizontalDirection),
                state.dashCarrySpeed);
        if (!downwardTech && groundedSuper) {
            currentHorizontalSpeed = Math.max(currentHorizontalSpeed,
                    Config.SHELLY_SERVER.superJumpMinHorizontalSpeed.get());
        }
        if (currentHorizontalSpeed < Config.SHELLY_SERVER.superJumpMinHorizontalSpeed.get()) {
            logMovement(player, "jump_reject", state,
                    "reason=horizontal_speed speed=" + formatDouble(currentHorizontalSpeed));
            return false;
        }

        double chargedDistance = state.dashGroundSlideDistance;
        if (groundedLedgeTakeoff) {
            chargedDistance += ledgeTakeoffChargeDistance(player);
        }
        boolean chargedTakeoff = state.chargedDashReady
                || (groundedLedgeTakeoff
                        && chargedDistance >= Config.SHELLY_SERVER.superJumpRefundSlideDistance.get());

        double targetHorizontalSpeed = Math.max(currentHorizontalSpeed, state.dashCarrySpeed);
        double verticalSpeed = Math.max(Config.SHELLY_SERVER.superJumpVerticalBoost.get(),
                Config.SHELLY_SERVER.superJumpMinUpwardSpeed.get());
        if (downwardTech) {
            verticalSpeed *= 0.55D;
        } else {
            targetHorizontalSpeed += Config.SHELLY_SERVER.superJumpHorizontalBoost.get();
        }

        Vec3 launchVelocity = horizontalDirection.scale(targetHorizontalSpeed)
                .add(0.0D, Math.max(verticalSpeed, Config.SHELLY_SERVER.superJumpMinUpwardSpeed.get()), 0.0D);

        player.setDeltaMovement(launchVelocity);
        player.setOnGround(false);
        player.setNoGravity(false);
        player.hasImpulse = true;
        player.hurtMarked = true;
        player.fallDistance = 0.0F;

        stopDash(player, state);
        state.coyoteTicksRemaining = 0;
        state.wasOnGround = false;
        state.dashCarrySpeed = targetHorizontalSpeed;
        state.dashTravelDistance = 0.0D;
        state.dashGroundSlideDistance = 0.0D;
        state.dashLastTravelPos = null;
        state.dashLastGroundPos = null;
        state.dashAvailable = chargedTakeoff;
        if (chargedTakeoff) {
            state.dashRecovered = true;
            state.dashCooldownEndTick = 0L;
            state.dashCooldownDurationTicks = 0;
        }
        logMovement(player, "jump_success", state,
                "type=" + (downwardTech ? (chargedTakeoff ? "charged_ultra" : "ultra")
                        : (chargedTakeoff ? "charged_super" : "super"))
                        + " grounded=" + groundedSuper + " ledge=" + groundedLedgeTakeoff
                        + " speed=" + formatDouble(targetHorizontalSpeed)
                        + " chargedDist=" + formatDouble(chargedDistance));
        clearDashTechState(state);
        spawnSuperJumpParticles(player.serverLevel(), player);
        return true;
    }

    private static void applyDashMovement(ServerPlayer player, MovementState state, boolean onGround) {
        if (state.dashTicksRemaining <= 0) {
            finishDash(player, state);
            return;
        }

        if (state.dashDirection.y > 0.0D && player.verticalCollision && !onGround) {
            finishDash(player, state, false);
            return;
        }

        player.setNoGravity(true);
        player.fallDistance = 0.0F;

        if (onGround) {
            beginGroundSlide(player, state);
            return;
        } else {
            Vec3 dashVelocity = createDashVelocity(state.dashDirection, Config.SHELLY_SERVER.dashSpeed.get());
            Vec3 dashAxis = movementAxis(player, state);
            if (dashAxis.lengthSqr() >= MIN_DIRECTION_LENGTH_SQR) {
                double dashHorizontalSpeed = horizontalSpeed(dashVelocity);
                if (state.dashCarrySpeed > dashHorizontalSpeed) {
                    dashVelocity = dashAxis.scale(state.dashCarrySpeed).add(0.0D, dashVelocity.y, 0.0D);
                }
            }
            player.setDeltaMovement(dashVelocity);
        }

        player.hasImpulse = true;
        player.hurtMarked = true;
        state.dashTicksRemaining--;
        if (state.dashTicksRemaining <= 0) {
            finishDash(player, state);
        }
    }

    private static void beginGroundSlide(ServerPlayer player, MovementState state) {
        Vec3 axis = movementAxis(player, state);
        stopDash(player, state);
        state.groundSlideActive = true;
        state.ledgeTakeoffReady = false;
        state.dashLastGroundPos = player.position();
        if (!state.groundDashBoostApplied && state.dashDownward) {
            state.dashCarrySpeed *= Config.SHELLY_SERVER.dashGroundCarryBoost.get();
            state.groundDashBoostApplied = true;
        }

        if (axis.lengthSqr() < MIN_DIRECTION_LENGTH_SQR) {
            player.setDeltaMovement(0.0D, 0.0D, 0.0D);
        } else {
            Vec3 slideVelocity = axis.scale(state.dashCarrySpeed);
            player.setDeltaMovement(slideVelocity.x, 0.0D, slideVelocity.z);
        }
        player.hasImpulse = true;
        player.hurtMarked = true;
        player.fallDistance = 0.0F;
        logMovement(player, "ground_slide_enter", state,
                "speed=" + formatDouble(state.dashCarrySpeed) + " downward=" + state.dashDownward);
    }

    private static void updateGroundTechState(ServerPlayer player, MovementState state, boolean onGround) {
        if (!onGround) {
            if (state.wasOnGround && (state.groundSlideActive || state.dashActive) && state.dashLastGroundPos != null) {
                state.dashGroundSlideDistance += horizontalDistance(player.position(), state.dashLastGroundPos);
                boolean chargedDistanceReached = state.dashGroundSlideDistance >= Config.SHELLY_SERVER.superJumpRefundSlideDistance
                        .get();
                if (!state.chargedDashReady && chargedDistanceReached) {
                    lockChargedDash(player, state, "leave_ground");
                }
                state.superWindowTicks = Math.max(state.superWindowTicks,
                        Config.SHELLY_SERVER.superJumpRefundWindowTicks.get());
                state.coyoteTicksRemaining = SPEED_TECH_COYOTE_TICKS;
                logMovement(player, "leave_ground", state,
                        "slideDist=" + formatDouble(state.dashGroundSlideDistance)
                                + " ledge=" + state.ledgeTakeoffReady + " charged=" + state.chargedDashReady);
            } else if (state.wasOnGround) {
                state.superWindowTicks = 0;
                state.chargedDashWindowTicks = 0;
                state.chargedDashReady = false;
                state.coyoteTicksRemaining = 0;
            }
            state.groundSlideActive = false;
            state.ledgeTakeoffReady = false;
            state.dashLastGroundPos = null;
            return;
        }

        Vec3 currentPos = player.position();
        state.ledgeTakeoffReady = false;
        if (state.groundSlideActive && !state.dashActive) {
            double forwardSpeed = projectedSpeedAlong(player.getDeltaMovement(), movementAxis(player, state));
            if (forwardSpeed < Config.SHELLY_SERVER.superJumpMinHorizontalSpeed.get() * 0.45D) {
                logMovement(player, "ground_slide_cancel", state,
                        "reason=forward_speed speed=" + formatDouble(forwardSpeed));
                clearDashTechState(state);
                state.dashLastGroundPos = currentPos;
                return;
            }

            if (isLedgeTakeoffPosition(player, state)) {
                state.ledgeTakeoffReady = true;
                state.superWindowTicks = Math.max(state.superWindowTicks,
                        Config.SHELLY_SERVER.superJumpRefundWindowTicks.get());
                if (!state.chargedDashReady
                        && state.dashGroundSlideDistance + ledgeTakeoffChargeDistance(
                                player) >= Config.SHELLY_SERVER.superJumpRefundSlideDistance.get()) {
                    lockChargedDash(player, state, "ledge_ready");
                }
                logMovement(player, "ledge_ready", state,
                        "slideDist=" + formatDouble(state.dashGroundSlideDistance)
                                + " charged=" + state.chargedDashReady);
            }
        }

        if (state.groundSlideActive || state.dashActive) {
            if (state.dashLastGroundPos != null) {
                state.dashGroundSlideDistance += horizontalDistance(currentPos, state.dashLastGroundPos);
            }
            state.dashLastGroundPos = currentPos;
            return;
        }

        state.dashGroundSlideDistance = 0.0D;
        state.dashLastGroundPos = currentPos;
    }

    private static boolean tryWallJump(ServerPlayer player, MovementState state) {
        Vec3 wallNormal = findWallNormal(player, state);
        if (wallNormal == null || !hasSpeedTechWindow(state)) {
            return false;
        }

        Vec3 launchDirection = wallNormal.scale(WALL_JUMP_HORIZONTAL_FACTOR)
                .add(0.0D, WALL_JUMP_VERTICAL_FACTOR, 0.0D)
                .normalize();
        double launchSpeed = Math.max(Config.SHELLY_SERVER.wallJumpSpeed.get(), state.dashCarrySpeed * 0.72D);
        double verticalSpeed = Math.max(Config.SHELLY_SERVER.superJumpMinUpwardSpeed.get(),
                launchDirection.y * launchSpeed);
        Vec3 launchVelocity = new Vec3(launchDirection.x * launchSpeed, verticalSpeed, launchDirection.z * launchSpeed);

        player.setDeltaMovement(launchVelocity);
        player.setNoGravity(false);
        player.hasImpulse = true;
        player.hurtMarked = true;
        player.fallDistance = 0.0F;
        stopDash(player, state);
        state.coyoteTicksRemaining = 0;
        state.wasOnGround = false;
        state.dashCarrySpeed = horizontalSpeed(launchVelocity);
        state.dashTravelDistance = 0.0D;
        state.dashGroundSlideDistance = 0.0D;
        state.dashLastTravelPos = null;
        state.dashLastGroundPos = null;
        logMovement(player, "wall_jump", state, "speed=" + formatDouble(state.dashCarrySpeed));
        clearDashTechState(state);
        spawnSuperJumpParticles(player.serverLevel(), player);
        return true;
    }

    private static void lockChargedDash(ServerPlayer player, MovementState state, String reason) {
        if (!state.chargedDashReady) {
            state.chargedDashReady = true;
            logMovement(player, "charged_ready", state, "reason=" + reason + " slideDist="
                    + formatDouble(state.dashGroundSlideDistance));
        }
        state.chargedDashWindowTicks = Math.max(state.chargedDashWindowTicks,
                Config.SHELLY_SERVER.superJumpRefundWindowTicks.get());
    }

    private static double resolveDashCarrySpeed(Vec3 dashDirection, Vec3 dashVelocity,
            double inheritedHorizontalSpeed) {
        double carrySpeed = Math.max(horizontalSpeed(dashVelocity), inheritedHorizontalSpeed);
        if (dashDirection.y <= DOWNWARD_DASH_THRESHOLD) {
            carrySpeed = Math.max(carrySpeed, Config.SHELLY_SERVER.dashSpeed.get() * 0.72D);
        }
        return carrySpeed;
    }

    private static boolean canUseSpeedTech(Player player, MovementState state) {
        return Math.max(projectedSpeedAlong(player.getDeltaMovement(), movementAxis(player, state)),
                state.dashCarrySpeed) >= Config.SHELLY_SERVER.superJumpMinHorizontalSpeed.get();
    }

    private static boolean hasSpeedTechWindow(MovementState state) {
        return state.dashActive || state.groundSlideActive || state.superWindowTicks > 0
                || state.chargedDashWindowTicks > 0;
    }

    private static void tickDashTechWindows(ServerPlayer player, MovementState state, boolean onGround) {
        if (state.superWindowTicks > 0) {
            state.superWindowTicks--;
        }
        if (state.chargedDashWindowTicks > 0) {
            state.chargedDashWindowTicks--;
            if (state.chargedDashWindowTicks <= 0) {
                state.chargedDashReady = false;
            }
        }
        if (onGround && !state.groundSlideActive) {
            state.superWindowTicks = 0;
            state.chargedDashWindowTicks = 0;
            state.chargedDashReady = false;
            state.coyoteTicksRemaining = 0;
        }
    }

    private static void clearDashTechState(MovementState state) {
        state.dashDownward = false;
        state.groundSlideActive = false;
        state.ledgeTakeoffReady = false;
        state.chargedDashReady = false;
        state.groundDashBoostApplied = false;
        state.superWindowTicks = 0;
        state.chargedDashWindowTicks = 0;
        state.dashGroundSlideDistance = 0.0D;
        state.dashLastGroundPos = null;
    }

    private static void stopDash(Player player, MovementState state) {
        if (!state.dashActive) {
            if (player.isNoGravity()) {
                player.setNoGravity(false);
            }
            return;
        }

        state.dashActive = false;
        state.dashTicksRemaining = 0;
        player.setNoGravity(false);
    }

    private static void finishDash(Player player, MovementState state) {
        finishDash(player, state, true);
    }

    private static void finishDash(Player player, MovementState state, boolean applyExitSpeed) {
        stopDash(player, state);
        if (!state.dashDownward) {
            state.superWindowTicks = Math.max(state.superWindowTicks,
                    Config.SHELLY_SERVER.superJumpRefundWindowTicks.get());
        }

        if (!applyExitSpeed) {
            Vec3 velocity = player.getDeltaMovement();
            player.setDeltaMovement(0.0D, Math.min(0.0D, velocity.y), 0.0D);
            player.hasImpulse = true;
            player.hurtMarked = true;
            state.dashCarrySpeed = 0.0D;
            logMovement((ServerPlayer) player, "dash_finish", state, "speed=0.000 collision=ceiling");
            return;
        }

        Vec3 horizontalDirection = movementAxis((ServerPlayer) player, state);
        if (horizontalDirection.lengthSqr() < MIN_DIRECTION_LENGTH_SQR) {
            return;
        }

        double verticalSpeed = player.getDeltaMovement().y;
        player.setDeltaMovement(horizontalDirection.scale(SIMPLE_DASH_EXIT_SPEED).add(0.0D, verticalSpeed, 0.0D));
        player.hasImpulse = true;
        player.hurtMarked = true;
        state.dashCarrySpeed = SIMPLE_DASH_EXIT_SPEED;
        logMovement((ServerPlayer) player, "dash_finish", state,
                "speed=" + formatDouble(state.dashCarrySpeed));
    }

    private static void updateDashTravelDistance(Player player, MovementState state) {
        Vec3 currentPos = player.position();
        if (state.dashActive && state.dashLastTravelPos != null) {
            state.dashTravelDistance += horizontalDistance(currentPos, state.dashLastTravelPos);
        }
        state.dashLastTravelPos = currentPos;
    }

    private static void applySimpleDashDistanceCap(Player player, MovementState state) {
        if (!state.dashActive || state.dashDownward || state.dashTravelDistance < SIMPLE_DASH_MAX_DISTANCE) {
            return;
        }

        finishDash(player, state);
    }

    private static double inheritedHorizontalSpeed(Player player, Vec3 intendedDirection) {
        Vec3 currentHorizontal = horizontalDirection(player.getDeltaMovement());
        if (intendedDirection.lengthSqr() < MIN_DIRECTION_LENGTH_SQR
                || currentHorizontal.lengthSqr() < MIN_DIRECTION_LENGTH_SQR) {
            return 0.0D;
        }

        double alignment = currentHorizontal.dot(intendedDirection);
        if (alignment < CHAIN_DIRECTION_DOT_THRESHOLD) {
            return 0.0D;
        }

        return horizontalSpeed(player.getDeltaMovement());
    }

    private static Vec3 findWallNormal(ServerPlayer player, MovementState state) {
        Vec3 dashHorizontal = horizontalDirection(player.getDeltaMovement());
        if (dashHorizontal.lengthSqr() < MIN_DIRECTION_LENGTH_SQR) {
            dashHorizontal = state.dashHorizontalDirection;
        }
        if (dashHorizontal.lengthSqr() < MIN_DIRECTION_LENGTH_SQR) {
            dashHorizontal = facingHorizontalDirection(player);
        }

        Vec3 lateral = new Vec3(-dashHorizontal.z, 0.0D, dashHorizontal.x);
        AABB probeBox = player.getBoundingBox().inflate(0.02D, 0.15D, 0.02D);
        Vec3 bestNormal = null;
        double bestScore = Double.NEGATIVE_INFINITY;

        Vec3[] probeDirections = new Vec3[] {
                dashHorizontal,
                dashHorizontal.add(lateral.scale(0.45D)),
                dashHorizontal.add(lateral.scale(-0.45D)),
                lateral,
                lateral.scale(-1.0D),
                new Vec3(1.0D, 0.0D, 0.0D),
                new Vec3(-1.0D, 0.0D, 0.0D),
                new Vec3(0.0D, 0.0D, 1.0D),
                new Vec3(0.0D, 0.0D, -1.0D)
        };
        double[] probeDistances = new double[] { WALL_PROBE_INSET, 0.18D, WALL_PROBE_OUTSET };

        for (Vec3 direction : probeDirections) {
            Vec3 probeAxis = horizontalDirection(direction);
            if (probeAxis.lengthSqr() < MIN_DIRECTION_LENGTH_SQR) {
                continue;
            }

            for (double probeDistance : probeDistances) {
                Vec3 probe = probeAxis.scale(probeDistance);
                if (player.level().noCollision(player, probeBox.move(probe.x, 0.0D, probe.z))) {
                    continue;
                }

                Vec3 normal = probeAxis.scale(-1.0D);
                double score = normal.dot(dashHorizontal.scale(-1.0D));
                if (score > bestScore) {
                    bestScore = score;
                    bestNormal = normal;
                }
                break;
            }
        }

        return bestScore > -0.15D ? bestNormal : null;
    }

    private static double horizontalSpeed(Vec3 velocity) {
        return Math.sqrt(velocity.x * velocity.x + velocity.z * velocity.z);
    }

    private static double horizontalDistance(Vec3 current, Vec3 previous) {
        double dx = current.x - previous.x;
        double dz = current.z - previous.z;
        return Math.sqrt(dx * dx + dz * dz);
    }

    private static Vec3 createDashVelocity(Vec3 dashDirection, double dashSpeed) {
        return new Vec3(
                dashDirection.x * dashSpeed,
                dashDirection.y * dashSpeed,
                dashDirection.z * dashSpeed);
    }

    private static Vec3 horizontalDirection(Vec3 velocity) {
        double horizontalSpeed = horizontalSpeed(velocity);
        if (horizontalSpeed < MIN_DIRECTION_LENGTH_SQR) {
            return Vec3.ZERO;
        }
        return new Vec3(velocity.x / horizontalSpeed, 0.0D, velocity.z / horizontalSpeed);
    }

    private static Vec3 resolveLookDirection(Player player) {
        Vec3 look = player.getLookAngle();
        return look.lengthSqr() < MIN_DIRECTION_LENGTH_SQR ? new Vec3(0.0D, 0.0D, 1.0D) : look.normalize();
    }

    private static Vec3 resolveDashDirection(Player player) {
        Vec3 look = player.getLookAngle();
        if (look.lengthSqr() < MIN_DIRECTION_LENGTH_SQR) {
            look = new Vec3(0.0D, 0.0D, 1.0D);
        }
        look = look.normalize();
        if (look.y <= MAX_UPWARD_DASH_Y) {
            return look;
        }
        return new Vec3(look.x, MAX_UPWARD_DASH_Y, look.z);
    }

    private static Vec3 resolveDashHorizontalAxis(Player player, Vec3 dashDirection) {
        Vec3 axis = horizontalDirection(dashDirection);
        if (axis.lengthSqr() >= MIN_DIRECTION_LENGTH_SQR) {
            return axis;
        }
        return facingHorizontalDirection(player);
    }

    private static Vec3 facingHorizontalDirection(Player player) {
        float yawRadians = player.getYRot() * ((float) Math.PI / 180.0F);
        double x = -Mth.sin(yawRadians);
        double z = Mth.cos(yawRadians);
        Vec3 facing = new Vec3(x, 0.0D, z);
        return facing.lengthSqr() < MIN_DIRECTION_LENGTH_SQR ? new Vec3(0.0D, 0.0D, 1.0D) : facing.normalize();
    }

    private static Vec3 movementAxis(Player player, MovementState state) {
        Vec3 axis = state.dashHorizontalDirection;
        if (axis.lengthSqr() >= MIN_DIRECTION_LENGTH_SQR) {
            return axis;
        }
        return facingHorizontalDirection(player);
    }

    private static double projectedSpeedAlong(Vec3 velocity, Vec3 axis) {
        if (axis.lengthSqr() < MIN_DIRECTION_LENGTH_SQR) {
            return 0.0D;
        }
        return Math.max(0.0D, velocity.x * axis.x + velocity.z * axis.z);
    }

    private static boolean isLedgeTakeoffPosition(Player player, MovementState state) {
        Vec3 axis = movementAxis(player, state);
        if (axis.lengthSqr() < MIN_DIRECTION_LENGTH_SQR) {
            return false;
        }

        Vec3 lateral = new Vec3(-axis.z, 0.0D, axis.x);
        boolean centerSupport = hasGroundSupportAt(player, Vec3.ZERO);
        boolean midSupport = hasGroundSupportAt(player, axis.scale(LEDGE_CHECK_MID_DISTANCE));
        boolean rearSupport = hasGroundSupportAt(player, axis.scale(-LEDGE_CHECK_REAR_DISTANCE));
        boolean frontCenterSupport = hasGroundSupportAt(player, axis.scale(LEDGE_CHECK_FORWARD_DISTANCE));
        boolean frontLeftSupport = hasGroundSupportAt(player,
                axis.scale(LEDGE_CHECK_FORWARD_DISTANCE).add(lateral.scale(LEDGE_CHECK_LATERAL_OFFSET)));
        boolean frontRightSupport = hasGroundSupportAt(player,
                axis.scale(LEDGE_CHECK_FORWARD_DISTANCE).add(lateral.scale(-LEDGE_CHECK_LATERAL_OFFSET)));

        return rearSupport && (centerSupport || midSupport)
                && !frontCenterSupport && !frontLeftSupport && !frontRightSupport;
    }

    private static boolean hasGroundSupportAt(Player player, Vec3 horizontalOffset) {
        double sampleX = player.getX() + horizontalOffset.x;
        double sampleY = player.getBoundingBox().minY - LEDGE_CHECK_DOWN_OFFSET;
        double sampleZ = player.getZ() + horizontalOffset.z;
        BlockPos samplePos = BlockPos.containing(sampleX, sampleY, sampleZ);
        BlockState sampleState = player.level().getBlockState(samplePos);
        return !sampleState.getCollisionShape(player.level(), samplePos).isEmpty();
    }

    private static double ledgeTakeoffChargeDistance(Player player) {
        return Math.max(LEDGE_TAKEOFF_CHARGE_DISTANCE, player.getBbWidth() * 0.5D);
    }

    private static void logMovement(ServerPlayer player, String event, MovementState state, String details) {
        ManosabaMagic.LOGGER.debug(
                "[ShellyDashDebug] player={} event={} onGround={} dashActive={} slide={} downward={} charged={} ledge={} carry={} slideDist={} superWin={} chargedWin={} coyote={} {}",
                player.getName().getString(),
                event,
                player.onGround(),
                state.dashActive,
                state.groundSlideActive,
                state.dashDownward,
                state.chargedDashReady,
                state.ledgeTakeoffReady,
                formatDouble(state.dashCarrySpeed),
                formatDouble(state.dashGroundSlideDistance),
                state.superWindowTicks,
                state.chargedDashWindowTicks,
                state.coyoteTicksRemaining,
                details);
    }

    private static String formatVec(Vec3 vec) {
        return "(" + formatDouble(vec.x) + "," + formatDouble(vec.y) + "," + formatDouble(vec.z) + ")";
    }

    private static String formatDouble(double value) {
        return String.format(java.util.Locale.ROOT, "%.3f", value);
    }

    private static void spawnSuperJumpParticles(ServerLevel level, Player player) {
        Vec3 pos = player.position().add(0.0D, 0.15D, 0.0D);
        level.sendParticles(ParticleTypes.CLOUD, pos.x, pos.y, pos.z, 28, 0.45D, 0.16D, 0.45D, 0.05D);
        level.sendParticles(ParticleTypes.POOF, pos.x, pos.y + 0.05D, pos.z, 18, 0.30D, 0.12D, 0.30D, 0.03D);
        level.sendParticles(ParticleTypes.CRIT, pos.x, pos.y + 0.12D, pos.z, 14, 0.35D, 0.20D, 0.35D, 0.08D);
    }

    @SubscribeEvent
    public static void onPlayerAttack(AttackEntityEvent event) {
        if (event.isCanceled()) {
            return;
        }
        Player attacker = event.getEntity();
        if (!GenericRegistryTag.hasTag(attacker, "shelly") || !isAttackMode(attacker)) {
            return;
        }
        if (!(event.getTarget() instanceof LivingEntity target) || target == attacker) {
            return;
        }

        pendingMeleeTargets.put(attacker.getUUID(), target.getUUID());
    }

    @SubscribeEvent
    public static void onLivingDamage(LivingDamageEvent.Pre event) {
        if (event.getEntity() instanceof ServerPlayer damaged
                && GenericRegistryTag.hasTag(damaged, "shelly")) {
            releaseCarriedStructure(damaged, "damage");
        }
        if (!(event.getSource().getEntity() instanceof Player attacker)) {
            return;
        }
        if (!GenericRegistryTag.hasTag(attacker, "shelly") || !isAttackMode(attacker)) {
            return;
        }

        UUID targetId = pendingMeleeTargets.get(attacker.getUUID());
        if (targetId == null || !targetId.equals(event.getEntity().getUUID())) {
            return;
        }
        pendingMeleeTargets.remove(attacker.getUUID());

        float originalDamage = event.getOriginalDamage();
        float multiplier = Config.SHELLY_SERVER.meleeDamageMultiplier.get().floatValue();
        float newDamage = originalDamage * multiplier;
        event.setNewDamage(newDamage);

        if (attacker.level() instanceof ServerLevel serverLevel) {
            Vec3 targetPos = event.getEntity().position();
            createExplosionEffect(serverLevel, targetPos, false);
            broadcastExplosionEffect(serverLevel, targetPos, false);
        }
    }

    private static void castShockwave(ServerPlayer caster) {
        ServerLevel level = caster.serverLevel();
        long nowTick = level.getGameTime();
        long cooldownUntil = shockwaveCooldownEndTicks.getOrDefault(caster.getUUID(), 0L);
        if (nowTick < cooldownUntil) {
            return;
        }
        int cooldownTicks = Config.SHELLY_SERVER.shockwaveCooldownTicks.get();
        if (cooldownTicks > 0) {
            shockwaveCooldownEndTicks.put(caster.getUUID(), nowTick + cooldownTicks);
        }
        Vec3 direction = resolveLookDirection(caster);
        Vec3 start = caster.getEyePosition().add(direction.scale(0.35D));
        double maxDistance = Config.SHELLY_SERVER.shockwaveMaxDistance.get();
        double stepDistance = Math.max(0.2D, Config.SHELLY_SERVER.shockwaveStepDistance.get());

        double impactDistance = maxDistance;
        double renderedDistance = maxDistance;
        Vec3 detonationCenter = null;

        for (double traveled = 0.0D; traveled <= maxDistance; traveled += stepDistance) {
            Vec3 samplePoint = start.add(direction.scale(traveled));
            AABB hitBox = createShockwaveHitBox(samplePoint);

            LivingEntity hitEntity = findHitEntity(level, caster, hitBox);
            if (hitEntity != null) {
                impactDistance = traveled;
                renderedDistance = traveled;
                detonationCenter = hitEntity.position().add(0.0D, hitEntity.getBbHeight() * 0.5D, 0.0D);
                break;
            }

            Vec3 impactPoint = findBlockImpactPoint(level, hitBox);
            if (impactPoint != null) {
                impactDistance = traveled;
                renderedDistance = traveled;
                detonationCenter = impactPoint;
                break;
            }
        }

        if (detonationCenter == null) {
            renderedDistance = Math.min(maxDistance, Math.max(1.0D, impactDistance + stepDistance * 0.4D));
        }

        int travelTicks = computeShockwaveTravelTicks(Math.max(0.0D, impactDistance));
        broadcastShockwaveEffect(level, start, direction, renderedDistance, travelTicks);
        ManosabaMagic.LOGGER.debug(
                "Shelly shockwave scheduled: player={} hit={} impactDistance={} renderedDistance={} travelTicks={}",
                caster.getName().getString(),
                detonationCenter != null,
                formatDouble(impactDistance),
                formatDouble(renderedDistance),
                travelTicks);

        if (detonationCenter != null) {
            pendingShockwaveImpacts.add(new PendingShockwaveImpact(
                    level,
                    caster.getUUID(),
                    detonationCenter,
                    nowTick + travelTicks,
                    true));
            return;
        }

        Vec3 end = start.add(direction.scale(maxDistance));
        pendingShockwaveImpacts.add(new PendingShockwaveImpact(
                level,
                caster.getUUID(),
                end,
                nowTick + travelTicks,
                false));
    }

    private static int computeShockwaveTravelTicks(double distance) {
        double travelSpeed = Math.max(0.1D, Config.SHELLY_SERVER.shockwaveTravelSpeed.get());
        return Math.max(1, Mth.ceil(Math.max(1.0D, distance) / travelSpeed));
    }

    private static AABB createShockwaveHitBox(Vec3 center) {
        double halfExtent = SHOCKWAVE_COLLISION_SIZE * 0.5D;
        return new AABB(
                center.x - halfExtent,
                center.y - halfExtent,
                center.z - halfExtent,
                center.x + halfExtent,
                center.y + halfExtent,
                center.z + halfExtent);
    }

    private static LivingEntity findHitEntity(ServerLevel level, ServerPlayer caster, AABB hitBox) {
        LivingEntity closest = null;
        double closestDistance = Double.MAX_VALUE;
        Vec3 center = hitBox.getCenter();
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, hitBox,
                entity -> entity.isAlive() && !entity.getUUID().equals(caster.getUUID()))) {
            if (!target.getBoundingBox().intersects(hitBox)) {
                continue;
            }
            double distance = target.position().distanceToSqr(center);
            if (distance < closestDistance) {
                closest = target;
                closestDistance = distance;
            }
        }
        return closest;
    }

    private static void detonateShockwave(ServerLevel level, ServerPlayer caster, Vec3 center) {
        double radius = Config.SHELLY_SERVER.shockwaveExplosionRadius.get();
        double maxDamage = Config.SHELLY_SERVER.shockwaveExplosionMaxDamage.get();
        double horizontalKnockback = Config.SHELLY_SERVER.shockwaveExplosionKnockback.get();
        double verticalKnockback = Config.SHELLY_SERVER.shockwaveExplosionVerticalKnockback.get();

        destroyBreakableBlocks(level, caster, center, radius, new HashSet<>());
        createExplosionEffect(level, center, true);
        broadcastExplosionEffect(level, center, true);

        AABB area = new AABB(center, center).inflate(radius);
        for (LivingEntity target : level.getEntitiesOfClass(LivingEntity.class, area,
                entity -> entity.isAlive() && !entity.getUUID().equals(caster.getUUID()))) {
            double distance = target.position().distanceTo(center);
            if (distance > radius) {
                continue;
            }
            float damage = (float) (maxDamage * Math.max(0.15D, 1.0D - distance / radius));
            target.hurt(level.damageSources().playerAttack(caster), damage);

            Vec3 knockback = target.position().subtract(center);
            if (knockback.lengthSqr() > 1.0E-6D) {
                double distanceFactor = Math.max(0.55D, 1.25D - (distance / Math.max(0.001D, radius)));
                Vec3 normalized = knockback.normalize().scale(horizontalKnockback * distanceFactor);
                target.push(normalized.x, verticalKnockback * distanceFactor, normalized.z);
                target.hurtMarked = true;
            }
        }

        ManosabaMagic.LOGGER.debug("Shelly {} cast shockwave explosion at {}",
                caster.getName().getString(), center);
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            if (!GenericRegistryTag.hasTag(player, "shelly")) {
                continue;
            }
            updateMovementState(player);
            updateCarriedStructure(player);
        }

        if (!pendingShockwaveImpacts.isEmpty()) {
            Iterator<PendingShockwaveImpact> iterator = pendingShockwaveImpacts.iterator();
            while (iterator.hasNext()) {
                PendingShockwaveImpact impact = iterator.next();
                if (impact.level.getServer() == null || impact.level.getServer() != event.getServer()) {
                    continue;
                }
                if (impact.level.getGameTime() < impact.executeTick) {
                    continue;
                }

                if (impact.detonate) {
                    ServerPlayer caster = event.getServer().getPlayerList().getPlayer(impact.casterId);
                    if (caster != null && caster.serverLevel() == impact.level) {
                        detonateShockwave(impact.level, caster, impact.impactPos);
                    }
                } else {
                    impact.level.sendParticles(
                            ParticleTypes.POOF,
                            impact.impactPos.x,
                            impact.impactPos.y,
                            impact.impactPos.z,
                            6,
                            0.16,
                            0.16,
                            0.16,
                            0.008);
                }

                iterator.remove();
            }
        }
    }

    private static void destroyBreakableBlocks(ServerLevel level, ServerPlayer caster, Vec3 center, double radius,
            Set<BlockPos> brokenBlocks) {
        AABB area = new AABB(center, center).inflate(radius);
        int minX = BlockPos.containing(area.minX, area.minY, area.minZ).getX();
        int minY = BlockPos.containing(area.minX, area.minY, area.minZ).getY();
        int minZ = BlockPos.containing(area.minX, area.minY, area.minZ).getZ();
        int maxX = BlockPos.containing(area.maxX, area.maxY, area.maxZ).getX();
        int maxY = BlockPos.containing(area.maxX, area.maxY, area.maxZ).getY();
        int maxZ = BlockPos.containing(area.maxX, area.maxY, area.maxZ).getZ();

        for (BlockPos pos : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            BlockPos immutablePos = pos.immutable();
            if (!brokenBlocks.add(immutablePos)) {
                continue;
            }
            if (!intersectsSphere(new AABB(immutablePos), center, radius)) {
                continue;
            }

            BlockState state = level.getBlockState(immutablePos);
            if (state.isAir() || isShockwaveProof(level, immutablePos, state)) {
                continue;
            }
            level.destroyBlock(immutablePos, false, caster);
        }
    }

    private static Vec3 findBlockImpactPoint(ServerLevel level, AABB area) {
        int minX = BlockPos.containing(area.minX, area.minY, area.minZ).getX();
        int minY = BlockPos.containing(area.minX, area.minY, area.minZ).getY();
        int minZ = BlockPos.containing(area.minX, area.minY, area.minZ).getZ();
        int maxX = BlockPos.containing(area.maxX, area.maxY, area.maxZ).getX();
        int maxY = BlockPos.containing(area.maxX, area.maxY, area.maxZ).getY();
        int maxZ = BlockPos.containing(area.maxX, area.maxY, area.maxZ).getZ();
        Vec3 center = area.getCenter();
        Vec3 closest = null;
        double closestDistance = Double.MAX_VALUE;

        for (BlockPos pos : BlockPos.betweenClosed(minX, minY, minZ, maxX, maxY, maxZ)) {
            if (!new AABB(pos).intersects(area)) {
                continue;
            }
            BlockState state = level.getBlockState(pos);
            if (state.isAir()) {
                continue;
            }
            Vec3 blockCenter = Vec3.atCenterOf(pos);
            double distance = blockCenter.distanceToSqr(center);
            if (distance < closestDistance) {
                closestDistance = distance;
                closest = blockCenter;
            }
        }
        return closest;
    }

    private record Bounds(BlockPos min, BlockPos max) {
        static Bounds from(List<BlockPos> positions) {
            int minX = Integer.MAX_VALUE;
            int minY = Integer.MAX_VALUE;
            int minZ = Integer.MAX_VALUE;
            int maxX = Integer.MIN_VALUE;
            int maxY = Integer.MIN_VALUE;
            int maxZ = Integer.MIN_VALUE;
            for (BlockPos pos : positions) {
                minX = Math.min(minX, pos.getX());
                minY = Math.min(minY, pos.getY());
                minZ = Math.min(minZ, pos.getZ());
                maxX = Math.max(maxX, pos.getX());
                maxY = Math.max(maxY, pos.getY());
                maxZ = Math.max(maxZ, pos.getZ());
            }
            return new Bounds(new BlockPos(minX, minY, minZ), new BlockPos(maxX, maxY, maxZ));
        }

        int sizeX() {
            return this.max.getX() - this.min.getX() + 1;
        }

        int sizeY() {
            return this.max.getY() - this.min.getY() + 1;
        }

        int sizeZ() {
            return this.max.getZ() - this.min.getZ() + 1;
        }
    }

    private static boolean isShockwaveProof(ServerLevel level, BlockPos pos, BlockState state) {
        return state.getDestroySpeed(level, pos) < 0.0F
                || state.is(BlockTags.WITHER_IMMUNE)
                || state.is(Blocks.BEDROCK)
                || state.is(Blocks.OBSIDIAN)
                || state.is(Blocks.CRYING_OBSIDIAN)
                || state.is(Blocks.RESPAWN_ANCHOR)
                || state.is(Blocks.END_PORTAL_FRAME);
    }

    private static void createExplosionEffect(ServerLevel level, Vec3 pos, boolean breakBlocks) {
        level.playSound(null, pos.x, pos.y, pos.z,
                SoundEvents.GENERIC_EXPLODE.value(),
                SoundSource.PLAYERS, 1.0f, breakBlocks ? 0.9f : 1.0f);
    }

    private static void broadcastExplosionEffect(ServerLevel level, Vec3 pos, boolean breakBlocks) {
        PacketDistributor.sendToPlayersNear(level, null,
                pos.x, pos.y, pos.z, 64.0,
                new ShellyExplosionEffectPayload(pos.x, pos.y, pos.z, breakBlocks));
    }

    private static void broadcastShockwaveEffect(ServerLevel level, Vec3 start, Vec3 direction, double distance,
            int travelTicks) {
        PacketDistributor.sendToPlayersNear(level, null,
                start.x, start.y, start.z, 96.0,
                new ShellyShockwaveEffectPayload(start.x, start.y, start.z,
                        direction.x, direction.y, direction.z, distance, travelTicks));
    }

    private static boolean intersectsSphere(AABB box, Vec3 center, double radius) {
        double closestX = Mth.clamp(center.x, box.minX, box.maxX);
        double closestY = Mth.clamp(center.y, box.minY, box.maxY);
        double closestZ = Mth.clamp(center.z, box.minZ, box.maxZ);
        double dx = center.x - closestX;
        double dy = center.y - closestY;
        double dz = center.z - closestZ;
        return dx * dx + dy * dy + dz * dz <= radius * radius;
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearState(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerRespawn(PlayerEvent.PlayerRespawnEvent event) {
        clearState(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        clearState(event.getEntity());
    }
}
