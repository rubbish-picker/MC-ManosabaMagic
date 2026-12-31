package com.rubbishpicker.manosabamagic.hanna;

import java.util.HashMap;
import java.util.HashSet;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.Config;
import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.registry.ModBlocks;
import com.rubbishpicker.manosabamagic.hanna.network.payload.HannaHairStatePayload;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.Tag;
import net.minecraft.network.chat.Component;
import net.minecraft.server.MinecraftServer;
import net.minecraft.server.level.ServerPlayer;
import net.minecraft.world.InteractionHand;
import net.minecraft.world.InteractionResult;
import net.minecraft.world.Container;
import net.minecraft.world.Containers;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntitySelector;
import net.minecraft.world.entity.item.FallingBlockEntity;
import net.minecraft.world.entity.item.ItemEntity;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.GameRules;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.FallingBlock;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.level.ClipContext;
import net.minecraft.world.phys.Vec3;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.BlockHitResult;
import net.minecraft.world.phys.HitResult;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.event.entity.EntityLeaveLevelEvent;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.entity.player.PlayerInteractEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

public final class HannaHairControlService {
    private static final double BIND_REACH = 6.0D;
    private static final double HOLD_DISTANCE = 4.0D;
    private static final double MAX_CONTROL_DISTANCE = 18.0D;
    private static final double ENTITY_PULL_STRENGTH = 0.10D;
    private static final double BLOCK_PULL_STRENGTH = 0.13D;
    private static final double MAX_SPEED = 0.42D;
    private static final int COST_PER_TICK = 1;
    private static final int EDGE_GROUND_SOLIDIFY_TICKS = 100;

    private static final Map<UUID, HairControlState> STATES = new HashMap<>();
    private static final Set<UUID> HANDLED_FALLING_BLOCK_DROPS = new HashSet<>();
    private static final Set<UUID> CONTROLLED_FALLING_BLOCKS = new HashSet<>();
    private static final Set<UUID> RELEASED_FALLING_BLOCKS = new HashSet<>();
    private static final Set<UUID> LOGGED_EDGE_GROUND_SKIPS = new HashSet<>();
    private static final Map<UUID, Integer> EDGE_GROUND_TICKS = new HashMap<>();
    private static final Map<UUID, PendingBind> PENDING_BINDS = new HashMap<>();
    private static final String VANILLA_FALLING_BLOCK_REF =
            "reference/minecraft/world/entity/item/FallingBlockEntity.java";

    private HannaHairControlService() {
    }

    private enum TargetKind {
        ENTITY,
        FALLING_BLOCK
    }

    private enum PendingBindKind {
        ENTITY,
        BLOCK
    }

    private record HairControlState(TargetKind kind, int entityId, UUID entityUuid) {
    }

    private static final class PendingBind {
        final PendingBindKind kind;
        final int entityId;
        final UUID entityUuid;
        final BlockPos blockPos;
        final BlockState blockState;
        final Vec3 initialTargetPos;
        final long startedTick;
        final int durationTicks;
        int offTargetTicks;

        private PendingBind(PendingBindKind kind, int entityId, UUID entityUuid, BlockPos blockPos,
                BlockState blockState, Vec3 initialTargetPos, long startedTick, int durationTicks) {
            this.kind = kind;
            this.entityId = entityId;
            this.entityUuid = entityUuid;
            this.blockPos = blockPos;
            this.blockState = blockState;
            this.initialTargetPos = initialTargetPos;
            this.startedTick = startedTick;
            this.durationTicks = durationTicks;
        }

        static PendingBind entity(Entity target, long gameTime) {
            return new PendingBind(
                    PendingBindKind.ENTITY,
                    target.getId(),
                    target.getUUID(),
                    null,
                    null,
                    target.position(),
                    gameTime,
                    Math.max(1, Config.HANNA_SERVER.hairEntityBindTicks.get()));
        }

        static PendingBind block(BlockPos pos, BlockState state, long gameTime) {
            return new PendingBind(
                    PendingBindKind.BLOCK,
                    -1,
                    null,
                    pos.immutable(),
                    state,
                    Vec3.atCenterOf(pos),
                    gameTime,
                    Math.max(1, Config.HANNA_SERVER.hairBlockBindTicks.get()));
        }
    }

    public static void toggleEntity(ServerPlayer player, int entityId) {
        if (!canUseHair(player)) {
            return;
        }
        HairControlState current = STATES.get(player.getUUID());
        if (current != null) {
            clearState(player, false);
            return;
        }
        if (cancelPendingBindIfPresent(player, false)) {
            return;
        }

        Entity target = player.level().getEntity(entityId);
        if (target == null || target == player || !target.isAlive() || target.isSpectator()) {
            return;
        }
        if (player.distanceToSqr(target) > BIND_REACH * BIND_REACH) {
            return;
        }

        PENDING_BINDS.put(player.getUUID(), PendingBind.entity(target, player.level().getGameTime()));
        player.displayClientMessage(Component.literal("§a头发开始缠绕目标"), true);
    }

    private static void bindEntityNow(ServerPlayer player, Entity target) {
        STATES.put(player.getUUID(), new HairControlState(TargetKind.ENTITY, target.getId(), target.getUUID()));
        syncBound(player, target);
        player.displayClientMessage(Component.literal("§a头发缠住了目标"), true);
    }

    public static void toggleBlock(ServerPlayer player, BlockPos pos) {
        if (!canUseHair(player)) {
            return;
        }
        HairControlState current = STATES.get(player.getUUID());
        if (current != null) {
            clearState(player, false);
            return;
        }
        if (cancelPendingBindIfPresent(player, false)) {
            return;
        }

        Level level = player.level();
        if (!level.isLoaded(pos) || player.distanceToSqr(Vec3.atCenterOf(pos)) > BIND_REACH * BIND_REACH) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (!canLiftBlock(level, pos, state)) {
            return;
        }

        PENDING_BINDS.put(player.getUUID(), PendingBind.block(pos, state, level.getGameTime()));
        player.displayClientMessage(Component.literal("§a头发开始缠绕方块"), true);
    }

    private static void bindBlockNow(ServerPlayer player, BlockPos pos) {
        Level level = player.level();
        if (!level.isLoaded(pos) || player.distanceToSqr(Vec3.atCenterOf(pos)) > BIND_REACH * BIND_REACH) {
            return;
        }
        BlockState state = level.getBlockState(pos);
        if (!canLiftBlock(level, pos, state)) {
            return;
        }

        CompoundTag blockData = saveAndRemoveBlockEntity(level, pos);
        FallingBlockEntity falling = FallingBlockEntity.fall(level, pos, state);
        falling.blockData = blockData;
        falling.dropItem = true;
        falling.setHurtsEntities(0.0F, 0);
        falling.setDeltaMovement(Vec3.ZERO);
        setControlledFallingBlockPhysics(falling, true);

        STATES.put(player.getUUID(), new HairControlState(TargetKind.FALLING_BLOCK, falling.getId(), falling.getUUID()));
        CONTROLLED_FALLING_BLOCKS.add(falling.getUUID());
        syncBound(player, falling);
        player.displayClientMessage(Component.literal("§a头发牵起了方块"), true);
    }

    public static void clearState(Player player) {
        if (player instanceof ServerPlayer serverPlayer) {
            clearState(serverPlayer, true);
        }
    }

    public static boolean isControlling(Player player) {
        return player != null && (STATES.containsKey(player.getUUID()) || PENDING_BINDS.containsKey(player.getUUID()));
    }

    public static boolean isHairInMainHand(Player player) {
        return player != null && player.getMainHandItem().is(ModBlocks.HANNA_HAIR.get());
    }

    public static void clearState(ServerPlayer player, boolean silent) {
        PENDING_BINDS.remove(player.getUUID());
        HairControlState state = STATES.remove(player.getUUID());
        restoreTargetPhysics(player, state);
        PacketDistributor.sendToPlayer(player, HannaHairStatePayload.unbound());
        if (!silent) {
            player.displayClientMessage(Component.literal("§7头发松开了目标"), true);
        }
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        MinecraftServer server = event.getServer();
        if (server == null) {
            return;
        }

        tickLooseBlockEntityFallingBlocks(server);
        tickReleasedFallingBlockEntityCollisions(server);
        for (ServerPlayer player : server.getPlayerList().getPlayers()) {
            PendingBind pendingBind = PENDING_BINDS.get(player.getUUID());
            if (pendingBind != null) {
                tickPendingBind(player, pendingBind, player.level().getGameTime());
                continue;
            }
            HairControlState state = STATES.get(player.getUUID());
            if (state == null) {
                continue;
            }
            tickControl(player, state);
        }
    }

    private static void tickPendingBind(ServerPlayer player, PendingBind pendingBind, long nowTick) {
        if (!canUseHair(player)) {
            cancelPendingBind(player, true);
            return;
        }

        boolean valid = pendingBind.kind == PendingBindKind.ENTITY
                ? validatePendingEntityBind(player, pendingBind, nowTick)
                : validatePendingBlockBind(player, pendingBind);
        if (!valid) {
            cancelPendingBind(player, false);
            return;
        }

        if (!isStillLookingAtPendingTarget(player, pendingBind)) {
            pendingBind.offTargetTicks++;
            if (pendingBind.offTargetTicks > Math.max(0, Config.HANNA_SERVER.hairBindLookGraceTicks.get())) {
                cancelPendingBind(player, false);
                return;
            }
        } else {
            pendingBind.offTargetTicks = 0;
        }

        long elapsed = Math.max(0L, nowTick - pendingBind.startedTick);
        showPendingBindProgress(player, pendingBind, elapsed);
        if (elapsed < pendingBind.durationTicks) {
            return;
        }

        int costTicks = Math.max(0, Config.HANNA_SERVER.hairBindCostTicks.get());
        if (costTicks > 0 && !HannaFloatService.tryConsumeFloatTicks(player, costTicks)) {
            cancelPendingBind(player, false);
            return;
        }

        PENDING_BINDS.remove(player.getUUID());
        if (pendingBind.kind == PendingBindKind.ENTITY) {
            Entity target = player.level().getEntity(pendingBind.entityId);
            if (target != null && target.isAlive() && target.getUUID().equals(pendingBind.entityUuid)) {
                bindEntityNow(player, target);
            }
        } else {
            bindBlockNow(player, pendingBind.blockPos);
        }
    }

    private static boolean validatePendingEntityBind(ServerPlayer player, PendingBind pendingBind, long nowTick) {
        Entity target = player.level().getEntity(pendingBind.entityId);
        if (target == null || target == player || !target.isAlive() || target.isSpectator()
                || !target.getUUID().equals(pendingBind.entityUuid)
                || player.distanceToSqr(target) > BIND_REACH * BIND_REACH) {
            return false;
        }

        long elapsed = Math.max(0L, nowTick - pendingBind.startedTick);
        if (elapsed > Math.max(0, Config.HANNA_SERVER.hairEntityStillTicks.get())) {
            return true;
        }
        return horizontalDistanceSqr(pendingBind.initialTargetPos, target.position())
                <= stillToleranceSqr();
    }

    private static boolean validatePendingBlockBind(ServerPlayer player, PendingBind pendingBind) {
        Level level = player.level();
        BlockPos pos = pendingBind.blockPos;
        if (!level.isLoaded(pos) || player.distanceToSqr(Vec3.atCenterOf(pos)) > BIND_REACH * BIND_REACH) {
            return false;
        }
        BlockState currentState = level.getBlockState(pos);
        return currentState.equals(pendingBind.blockState) && canLiftBlock(level, pos, currentState);
    }

    private static double horizontalDistanceSqr(Vec3 first, Vec3 second) {
        double dx = first.x - second.x;
        double dz = first.z - second.z;
        return dx * dx + dz * dz;
    }

    private static double stillToleranceSqr() {
        double tolerance = Math.max(0.0D, Config.HANNA_SERVER.hairEntityStillHorizontalTolerance.get());
        return tolerance * tolerance;
    }

    private static boolean isStillLookingAtPendingTarget(ServerPlayer player, PendingBind pendingBind) {
        if (pendingBind.kind == PendingBindKind.BLOCK) {
            return isLookingAtBlock(player, pendingBind.blockPos);
        }
        Entity target = player.level().getEntity(pendingBind.entityId);
        return target != null && isLookingAtEntity(player, target);
    }

    private static boolean isLookingAtBlock(ServerPlayer player, BlockPos pos) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().normalize().scale(BIND_REACH + 1.0D));
        BlockHitResult hit = player.level().clip(
                new ClipContext(eye, end, ClipContext.Block.OUTLINE, ClipContext.Fluid.NONE, player));
        return hit.getType() == HitResult.Type.BLOCK && hit.getBlockPos().equals(pos);
    }

    private static boolean isLookingAtEntity(ServerPlayer player, Entity target) {
        Vec3 eye = player.getEyePosition();
        Vec3 end = eye.add(player.getLookAngle().normalize().scale(BIND_REACH + 1.0D));
        AABB targetBox = target.getBoundingBox().inflate(0.35D);
        Optional<Vec3> entityHit = targetBox.clip(eye, end);
        if (entityHit.isEmpty()) {
            return false;
        }

        HitResult blockHit = player.level().clip(
                new ClipContext(eye, end, ClipContext.Block.COLLIDER, ClipContext.Fluid.NONE, player));
        return blockHit.getType() == HitResult.Type.MISS
                || eye.distanceToSqr(entityHit.get()) <= eye.distanceToSqr(blockHit.getLocation()) + 1.0E-6D;
    }

    private static void showPendingBindProgress(ServerPlayer player, PendingBind pendingBind, long elapsedTicks) {
        int duration = Math.max(1, pendingBind.durationTicks);
        double progress = Math.min(1.0D, elapsedTicks / (double) duration);
        int filled = (int) Math.floor(progress * 10.0D);
        StringBuilder bar = new StringBuilder(10);
        for (int i = 0; i < 10; i++) {
            bar.append(i < filled ? '|' : '.');
        }
        String target = pendingBind.kind == PendingBindKind.ENTITY ? "目标" : "方块";
        player.displayClientMessage(Component.literal("§a头发缠绕" + target + " §f[" + bar + "]"), true);
    }

    private static boolean cancelPendingBindIfPresent(ServerPlayer player, boolean silent) {
        if (!PENDING_BINDS.containsKey(player.getUUID())) {
            return false;
        }
        cancelPendingBind(player, silent);
        return true;
    }

    private static void cancelPendingBind(ServerPlayer player, boolean silent) {
        PENDING_BINDS.remove(player.getUUID());
        PacketDistributor.sendToPlayer(player, HannaHairStatePayload.unbound());
        if (!silent) {
            player.displayClientMessage(Component.literal("§7头发放开了目标"), true);
        }
    }

    static boolean hasPendingBindForAutomation(ServerPlayer player) {
        return player != null && PENDING_BINDS.containsKey(player.getUUID());
    }

    static boolean hasActiveControlForAutomation(ServerPlayer player) {
        return player != null && STATES.containsKey(player.getUUID());
    }

    static long pendingBindStartedTickForAutomation(ServerPlayer player) {
        PendingBind pendingBind = player == null ? null : PENDING_BINDS.get(player.getUUID());
        return pendingBind == null ? -1L : pendingBind.startedTick;
    }

    static void tickPendingBindForAutomation(ServerPlayer player, long nowTick) {
        PendingBind pendingBind = player == null ? null : PENDING_BINDS.get(player.getUUID());
        if (pendingBind != null) {
            tickPendingBind(player, pendingBind, nowTick);
        }
    }

    private static void tickControl(ServerPlayer player, HairControlState state) {
        if (!canUseHair(player) || !HannaFloatService.tryConsumeFloatTicks(player, COST_PER_TICK)) {
            clearState(player, true);
            return;
        }

        Entity target = player.level().getEntity(state.entityId());
        if (target == null || !target.isAlive() || !target.getUUID().equals(state.entityUuid())) {
            clearState(player, true);
            return;
        }
        if (player.distanceToSqr(target) > MAX_CONTROL_DISTANCE * MAX_CONTROL_DISTANCE) {
            clearState(player, false);
            return;
        }

        Vec3 anchor = player.getEyePosition().add(player.getLookAngle().normalize().scale(HOLD_DISTANCE));
        Vec3 targetCenter = target.position().add(0.0D, target.getBbHeight() * 0.55D, 0.0D);
        Vec3 delta = anchor.subtract(targetCenter);
        double strength = state.kind() == TargetKind.FALLING_BLOCK ? BLOCK_PULL_STRENGTH : ENTITY_PULL_STRENGTH;
        Vec3 desired = delta.scale(strength).add(0.0D, 0.045D, 0.0D);
        Vec3 velocity = target.getDeltaMovement().scale(0.72D).add(desired);
        if (velocity.length() > MAX_SPEED) {
            velocity = velocity.normalize().scale(MAX_SPEED);
        }
        velocity = clipControlledVelocity(target, velocity);

        if (state.kind() == TargetKind.FALLING_BLOCK && target instanceof FallingBlockEntity falling) {
            setControlledFallingBlockPhysics(falling, true);
            target.setDeltaMovement(velocity);
            pushEntitiesWithVanillaCollision(falling);
        } else {
            target.setDeltaMovement(velocity);
        }
        target.hurtMarked = true;
        target.fallDistance = 0.0F;
        syncBound(player, target);
    }

    private static Vec3 clipControlledVelocity(Entity target, Vec3 velocity) {
        if (velocity.lengthSqr() <= 1.0E-7D) {
            return Vec3.ZERO;
        }
        Vec3 clipped = Entity.collideBoundingBox(
                target,
                velocity,
                target.getBoundingBox(),
                target.level(),
                java.util.List.of());
        return clipped.lengthSqr() <= 1.0E-7D ? Vec3.ZERO : clipped;
    }

    private static boolean canUseHair(ServerPlayer player) {
        return player != null
                && GenericRegistryTag.hasTag(player, "hanna")
                && isHairInMainHand(player);
    }

    private static boolean canLiftBlock(Level level, BlockPos pos, BlockState state) {
        return !state.isAir()
                && state.getDestroySpeed(level, pos) >= 0.0F
                && state.getFluidState().isEmpty()
                && !state.is(Blocks.BEDROCK);
    }

    private static CompoundTag saveAndRemoveBlockEntity(Level level, BlockPos pos) {
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity == null) {
            return null;
        }

        CompoundTag tag = blockEntity.saveWithoutMetadata(level.registryAccess());
        level.removeBlockEntity(pos);
        return tag;
    }

    private static void syncBound(ServerPlayer player, Entity target) {
        PacketDistributor.sendToPlayer(player, HannaHairStatePayload.bound(target.getId()));
    }

    private static void restoreTargetPhysics(ServerPlayer player, HairControlState state) {
        if (player == null || state == null || state.kind() != TargetKind.FALLING_BLOCK) {
            return;
        }

        Entity target = player.level().getEntity(state.entityId());
        if (target instanceof FallingBlockEntity falling && target.getUUID().equals(state.entityUuid())) {
            CONTROLLED_FALLING_BLOCKS.remove(falling.getUUID());
            RELEASED_FALLING_BLOCKS.add(falling.getUUID());
            LOGGED_EDGE_GROUND_SKIPS.remove(falling.getUUID());
            EDGE_GROUND_TICKS.remove(falling.getUUID());
            ManosabaMagic.LOGGER.info(
                    "[HannaHair] release falling block uuid={} state={} pos={} bbox={} delta={} noPhysics={} noGravity={} "
                            + "source=HannaHairControlService.restoreTargetPhysics",
                    falling.getUUID(),
                    falling.getBlockState(),
                    falling.position(),
                    falling.getBoundingBox(),
                    falling.getDeltaMovement(),
                    falling.noPhysics,
                    falling.isNoGravity());
            setControlledFallingBlockPhysics(falling, false);
        } else if (state.kind() == TargetKind.FALLING_BLOCK) {
            CONTROLLED_FALLING_BLOCKS.remove(state.entityUuid());
            RELEASED_FALLING_BLOCKS.remove(state.entityUuid());
            LOGGED_EDGE_GROUND_SKIPS.remove(state.entityUuid());
            EDGE_GROUND_TICKS.remove(state.entityUuid());
        }
    }

    public static BlockPos resolveReleasedLandingPos(FallingBlockEntity falling, BlockPos originalPos) {
        if (falling == null || originalPos == null || !RELEASED_FALLING_BLOCKS.contains(falling.getUUID())) {
            return originalPos;
        }

        BlockPos resolvedPos = BlockPos.containing(falling.getX(), falling.getBoundingBox().minY + 0.05D, falling.getZ());
        logReleasedLandingCandidate(falling, originalPos, resolvedPos);
        return resolvedPos;
    }

    public static boolean shouldReleasedBlockUseVanillaOnGround(FallingBlockEntity falling, boolean vanillaOnGround) {
        if (falling == null || !RELEASED_FALLING_BLOCKS.contains(falling.getUUID())) {
            return vanillaOnGround;
        }
        if (!vanillaOnGround) {
            EDGE_GROUND_TICKS.remove(falling.getUUID());
            LOGGED_EDGE_GROUND_SKIPS.remove(falling.getUUID());
            return vanillaOnGround;
        }

        BlockPos hannaPos = BlockPos.containing(falling.getX(), falling.getBoundingBox().minY + 0.05D, falling.getZ());
        if (!falling.level().isLoaded(hannaPos) || !FallingBlock.isFree(falling.level().getBlockState(hannaPos.below()))) {
            EDGE_GROUND_TICKS.remove(falling.getUUID());
            LOGGED_EDGE_GROUND_SKIPS.remove(falling.getUUID());
            return true;
        }

        int edgeGroundTicks = EDGE_GROUND_TICKS.merge(falling.getUUID(), 1, Integer::sum);
        if (edgeGroundTicks >= EDGE_GROUND_SOLIDIFY_TICKS && forceSolidifyReleasedBlock(falling, hannaPos,
                edgeGroundTicks)) {
            return false;
        }

        falling.setOnGround(false);
        if (LOGGED_EDGE_GROUND_SKIPS.add(falling.getUUID())) {
            ManosabaMagic.LOGGER.warn(
                    "[HannaHair] suppressing vanilla edge-ground landing uuid={} ref={}:156 state={} time={} "
                            + "edgeGroundTicks={} solidifyAfterTicks={} pos={} bbox={} delta={} hannaPos={} hannaDiag={} "
                            + "reason=center-column-below-is-free",
                    falling.getUUID(),
                    VANILLA_FALLING_BLOCK_REF,
                    falling.getBlockState(),
                    falling.time,
                    edgeGroundTicks,
                    EDGE_GROUND_SOLIDIFY_TICKS,
                    falling.position(),
                    falling.getBoundingBox(),
                    falling.getDeltaMovement(),
                    hannaPos,
                    landingDiagnostics(falling.level(), hannaPos, falling.getBlockState()));
        }
        return false;
    }

    public static boolean isHannaFallingBlockCollidable(FallingBlockEntity falling) {
        return falling != null
                && !falling.isRemoved()
                && (CONTROLLED_FALLING_BLOCKS.contains(falling.getUUID())
                        || RELEASED_FALLING_BLOCKS.contains(falling.getUUID()));
    }

    public static void logReleasedVanillaDrop(FallingBlockEntity falling, String vanillaLine, String vanillaBranch) {
        if (falling == null || !RELEASED_FALLING_BLOCKS.contains(falling.getUUID())) {
            return;
        }

        BlockPos vanillaPos = falling.blockPosition();
        BlockPos hannaPos = BlockPos.containing(falling.getX(), falling.getBoundingBox().minY + 0.05D, falling.getZ());
        ManosabaMagic.LOGGER.warn(
                "[HannaHair] vanilla dropping released falling block uuid={} branch={} ref={} state={} time={} "
                        + "onGround={} pos={} bbox={} delta={} vanillaPos={} vanillaDiag={} hannaPos={} hannaDiag={}",
                falling.getUUID(),
                vanillaBranch,
                vanillaLine,
                falling.getBlockState(),
                falling.time,
                falling.onGround(),
                falling.position(),
                falling.getBoundingBox(),
                falling.getDeltaMovement(),
                vanillaPos,
                landingDiagnostics(falling.level(), vanillaPos, falling.getBlockState()),
                hannaPos,
                landingDiagnostics(falling.level(), hannaPos, falling.getBlockState()));
    }

    private static void logReleasedLandingCandidate(FallingBlockEntity falling, BlockPos vanillaPos, BlockPos hannaPos) {
        if (!falling.onGround() && vanillaPos.equals(hannaPos)) {
            return;
        }

        ManosabaMagic.LOGGER.info(
                "[HannaHair] landing candidate uuid={} ref={}:139 state={} time={} onGround={} pos={} bbox={} delta={} "
                        + "vanillaPos={} vanillaDiag={} hannaPos={} hannaDiag={}",
                falling.getUUID(),
                VANILLA_FALLING_BLOCK_REF,
                falling.getBlockState(),
                falling.time,
                falling.onGround(),
                falling.position(),
                falling.getBoundingBox(),
                falling.getDeltaMovement(),
                vanillaPos,
                landingDiagnostics(falling.level(), vanillaPos, falling.getBlockState()),
                hannaPos,
                landingDiagnostics(falling.level(), hannaPos, falling.getBlockState()));
    }

    private static void setControlledFallingBlockPhysics(FallingBlockEntity falling, boolean controlled) {
        falling.noPhysics = false;
        falling.setNoGravity(controlled);
        if (controlled) {
            falling.setOnGround(false);
        }
    }

    private static void tickLooseBlockEntityFallingBlocks(MinecraftServer server) {
        for (var level : server.getAllLevels()) {
            for (Entity entity : level.getEntities().getAll()) {
                if (!(entity instanceof FallingBlockEntity falling)
                        || falling.blockData == null
                        || falling.isNoGravity()
                        || falling.isRemoved()) {
                    continue;
                }
                handleBlockEntityFallingBlockLanding(falling);
            }
        }
    }

    private static void tickReleasedFallingBlockEntityCollisions(MinecraftServer server) {
        if (RELEASED_FALLING_BLOCKS.isEmpty()) {
            return;
        }
        for (var level : server.getAllLevels()) {
            for (Entity entity : level.getEntities().getAll()) {
                if (entity instanceof FallingBlockEntity falling
                        && RELEASED_FALLING_BLOCKS.contains(falling.getUUID())
                        && !falling.isRemoved()) {
                    pushEntitiesWithVanillaCollision(falling);
                }
            }
        }
    }

    @SubscribeEvent
    public static void onEntityLeaveLevel(EntityLeaveLevelEvent event) {
        if (event.getLevel().isClientSide
                || !(event.getEntity() instanceof FallingBlockEntity falling)
                || falling.blockData == null) {
            if (event.getEntity() instanceof FallingBlockEntity removedFalling) {
                CONTROLLED_FALLING_BLOCKS.remove(removedFalling.getUUID());
                RELEASED_FALLING_BLOCKS.remove(removedFalling.getUUID());
                HANDLED_FALLING_BLOCK_DROPS.remove(removedFalling.getUUID());
                LOGGED_EDGE_GROUND_SKIPS.remove(removedFalling.getUUID());
                EDGE_GROUND_TICKS.remove(removedFalling.getUUID());
            }
            return;
        }

        UUID uuid = falling.getUUID();
        CONTROLLED_FALLING_BLOCKS.remove(uuid);
        boolean wasReleasedHannaBlock = RELEASED_FALLING_BLOCKS.remove(uuid);
        EDGE_GROUND_TICKS.remove(uuid);
        LOGGED_EDGE_GROUND_SKIPS.remove(uuid);
        if (HANDLED_FALLING_BLOCK_DROPS.remove(uuid)) {
            return;
        }

        Level level = falling.level();
        BlockPos pos = falling.blockPosition();
        BlockPos hannaPos = wasReleasedHannaBlock
                ? BlockPos.containing(falling.getX(), falling.getBoundingBox().minY + 0.05D, falling.getZ())
                : pos;
        BlockState state = falling.getBlockState();
        if (isBlockEntityRestoredAt(level, pos, state)
                || isBlockEntityRestoredAt(level, hannaPos, state)) {
            if (wasReleasedHannaBlock) {
                ManosabaMagic.LOGGER.info(
                        "[HannaHair] released block entity restored uuid={} ref={}:172 state={} vanillaPos={} hannaPos={}",
                        uuid,
                        VANILLA_FALLING_BLOCK_REF,
                        state,
                        pos,
                        hannaPos);
            }
            return;
        }

        if (wasReleasedHannaBlock) {
            ManosabaMagic.LOGGER.warn(
                    "[HannaHair] released falling block left level without restored block entity uuid={} state={} "
                            + "vanillaPos={} vanillaDiag={} hannaPos={} hannaDiag={} source=EntityLeaveLevelEvent",
                    uuid,
                    state,
                    pos,
                    landingDiagnostics(level, pos, state),
                    hannaPos,
                    landingDiagnostics(level, hannaPos, state));
        }
        dropBlockEntityContents(level, pos, state, falling.blockData.copy());
    }

    private static void handleBlockEntityFallingBlockLanding(FallingBlockEntity falling) {
        if (!falling.onGround()) {
            return;
        }

        BlockState state = falling.getBlockState();
        if (tryPlaceBlockEntityFallingBlock(falling)) {
            return;
        }

        Level level = falling.level();
        BlockPos pos = falling.blockPosition();
        CompoundTag blockData = falling.blockData.copy();
        HANDLED_FALLING_BLOCK_DROPS.add(falling.getUUID());
        dropBlockEntityContents(level, pos, state, blockData);
        ItemStack stack = new ItemStack(state.getBlock());

        falling.dropItem = false;
        falling.discard();
        if (level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS) && !stack.isEmpty()) {
            level.addFreshEntity(new ItemEntity(level, falling.getX(), falling.getY(), falling.getZ(), stack));
        }
    }

    private static boolean tryPlaceBlockEntityFallingBlock(FallingBlockEntity falling) {
        Level level = falling.level();
        BlockState state = falling.getBlockState();
        BlockPos pos = findLandingPos(level, falling, state);
        if (pos == null) {
            return false;
        }
        return placeBlockEntityFallingBlock(falling, pos, state);
    }

    private static BlockPos findLandingPos(Level level, FallingBlockEntity falling, BlockState state) {
        BlockPos pos = BlockPos.containing(falling.getX(), falling.getBoundingBox().minY + 0.05D, falling.getZ());
        return canPlaceFallingBlockAt(level, pos, state) ? pos : null;
    }

    private static boolean canPlaceFallingBlockAt(Level level, BlockPos pos, BlockState state) {
        if (!level.isLoaded(pos)) {
            return false;
        }
        BlockState targetState = level.getBlockState(pos);
        boolean canReplace = targetState.canBeReplaced(
                new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP));
        boolean hasSupport = !FallingBlock.isFree(level.getBlockState(pos.below()));
        return canReplace && hasSupport && state.canSurvive(level, pos);
    }

    private static String landingDiagnostics(Level level, BlockPos pos, BlockState fallingState) {
        if (level == null || pos == null || fallingState == null) {
            return "missing-context";
        }
        if (!level.isLoaded(pos)) {
            return "pos=" + pos + " loaded=false";
        }

        BlockState targetState = level.getBlockState(pos);
        BlockState belowState = level.getBlockState(pos.below());
        boolean canReplace = targetState.canBeReplaced(
                new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP));
        boolean belowFree = FallingBlock.isFree(belowState);
        boolean canSurvive = fallingState.canSurvive(level, pos);
        boolean vanillaCanPlace = canReplace && canSurvive && !belowFree;
        return "pos=" + pos
                + ", target=" + targetState
                + ", below=" + belowState
                + ", canReplace(ref:" + VANILLA_FALLING_BLOCK_REF + ":161-163)=" + canReplace
                + ", belowFree(ref:" + VANILLA_FALLING_BLOCK_REF + ":164)=" + belowFree
                + ", canSurvive(ref:" + VANILLA_FALLING_BLOCK_REF + ":165)=" + canSurvive
                + ", vanillaCanPlace(ref:" + VANILLA_FALLING_BLOCK_REF + ":166)=" + vanillaCanPlace;
    }

    private static boolean placeBlockEntityFallingBlock(FallingBlockEntity falling, BlockPos pos, BlockState state) {
        Level level = falling.level();
        CompoundTag blockData = falling.blockData == null ? null : falling.blockData.copy();
        falling.dropItem = false;
        HANDLED_FALLING_BLOCK_DROPS.add(falling.getUUID());
        falling.discard();
        if (!level.setBlock(pos, state, 3)) {
            if (blockData != null) {
                dropBlockEntityContents(level, pos, state, blockData);
            }
            if (level.getGameRules().getBoolean(GameRules.RULE_DOENTITYDROPS)) {
                level.addFreshEntity(new ItemEntity(level, falling.getX(), falling.getY(), falling.getZ(),
                        new ItemStack(state.getBlock())));
            }
            return false;
        }

        if (blockData == null || !state.hasBlockEntity()) {
            return true;
        }
        BlockEntity blockEntity = level.getBlockEntity(pos);
        if (blockEntity == null) {
            return true;
        }
        try {
            blockEntity.loadWithComponents(blockData, level.registryAccess());
            blockEntity.setChanged();
        } catch (Exception exception) {
            ManosabaMagic.LOGGER.warn("Failed to restore Hanna falling block entity data at {}", pos, exception);
        }
        return true;
    }

    private static boolean forceSolidifyReleasedBlock(FallingBlockEntity falling, BlockPos pos, int edgeGroundTicks) {
        Level level = falling.level();
        BlockState targetState = level.getBlockState(pos);
        boolean canReplace = targetState.canBeReplaced(
                new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY, Direction.UP));
        if (!canReplace) {
            ManosabaMagic.LOGGER.warn(
                    "[HannaHair] force solidify blocked uuid={} edgeGroundTicks={} pos={} target={} diag={}",
                    falling.getUUID(),
                    edgeGroundTicks,
                    pos,
                    targetState,
                    landingDiagnostics(level, pos, falling.getBlockState()));
            return false;
        }

        ManosabaMagic.LOGGER.warn(
                "[HannaHair] force solidifying edge-ground falling block uuid={} edgeGroundTicks={} pos={} state={} "
                        + "ref={}:156 reason=edge-ground-timeout",
                falling.getUUID(),
                edgeGroundTicks,
                pos,
                falling.getBlockState(),
                VANILLA_FALLING_BLOCK_REF);
        CONTROLLED_FALLING_BLOCKS.remove(falling.getUUID());
        RELEASED_FALLING_BLOCKS.remove(falling.getUUID());
        LOGGED_EDGE_GROUND_SKIPS.remove(falling.getUUID());
        EDGE_GROUND_TICKS.remove(falling.getUUID());
        return placeBlockEntityFallingBlock(falling, pos, falling.getBlockState());
    }

    private static void pushEntitiesWithVanillaCollision(FallingBlockEntity falling) {
        if (falling.level().isClientSide || falling.isRemoved()) {
            return;
        }

        falling.level()
                .getEntities(falling, falling.getBoundingBox(), EntitySelector.pushableBy(falling))
                .forEach(falling::push);
    }

    private static void dropBlockEntityContents(Level level, BlockPos pos, BlockState state, CompoundTag blockData) {
        if (dropItemsListContents(level, pos, blockData)) {
            return;
        }

        BlockEntity blockEntity = BlockEntity.loadStatic(pos, state, withBlockEntityMetadata(blockData, pos, state),
                level.registryAccess());
        if (blockEntity instanceof Container container) {
            blockEntity.setLevel(level);
            Containers.dropContents(level, pos, container);
        }
    }

    private static boolean dropItemsListContents(Level level, BlockPos pos, CompoundTag blockData) {
        if (!blockData.contains("Items", Tag.TAG_LIST)) {
            return false;
        }

        ListTag items = blockData.getList("Items", Tag.TAG_COMPOUND);
        boolean droppedAny = false;
        for (int i = 0; i < items.size(); i++) {
            ItemStack stack = ItemStack.parseOptional(level.registryAccess(), items.getCompound(i));
            if (!stack.isEmpty()) {
                Containers.dropItemStack(level, pos.getX() + 0.5D, pos.getY() + 0.5D, pos.getZ() + 0.5D, stack);
                droppedAny = true;
            }
        }
        return droppedAny;
    }

    private static boolean isBlockEntityRestoredAt(Level level, BlockPos pos, BlockState state) {
        return level.isLoaded(pos)
                && level.getBlockState(pos).is(state.getBlock())
                && level.getBlockEntity(pos) != null;
    }

    private static CompoundTag withBlockEntityMetadata(CompoundTag blockData, BlockPos pos, BlockState state) {
        CompoundTag tag = blockData.copy();
        tag.putInt("x", pos.getX());
        tag.putInt("y", pos.getY());
        tag.putInt("z", pos.getZ());
        BlockEntity probe = state.getBlock() instanceof EntityBlock entityBlock
                ? entityBlock.newBlockEntity(pos, state)
                : null;
        if (probe != null) {
            var typeId = net.minecraft.world.level.block.entity.BlockEntityType.getKey(probe.getType());
            if (typeId != null) {
                tag.putString("id", typeId.toString());
            }
        }
        return tag;
    }

    @SubscribeEvent
    public static void onRightClickBlock(PlayerInteractEvent.RightClickBlock event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !isHairInMainHand(event.getEntity())) {
            return;
        }

        cancelHairInteraction(event);
        if (event.getEntity() instanceof ServerPlayer player) {
            toggleBlock(player, event.getPos());
        }
    }

    @SubscribeEvent
    public static void onEntityInteractSpecific(PlayerInteractEvent.EntityInteractSpecific event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !isHairInMainHand(event.getEntity())) {
            return;
        }

        cancelHairInteraction(event);
        if (event.getEntity() instanceof ServerPlayer player) {
            toggleEntity(player, event.getTarget().getId());
        }
    }

    @SubscribeEvent
    public static void onEntityInteract(PlayerInteractEvent.EntityInteract event) {
        if (event.getHand() != InteractionHand.MAIN_HAND || !isHairInMainHand(event.getEntity())) {
            return;
        }

        cancelHairInteraction(event);
        if (event.getEntity() instanceof ServerPlayer player) {
            toggleEntity(player, event.getTarget().getId());
        }
    }

    private static void cancelHairInteraction(PlayerInteractEvent.RightClickBlock event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
    }

    private static void cancelHairInteraction(PlayerInteractEvent.EntityInteractSpecific event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
    }

    private static void cancelHairInteraction(PlayerInteractEvent.EntityInteract event) {
        event.setCanceled(true);
        event.setCancellationResult(InteractionResult.sidedSuccess(event.getLevel().isClientSide));
    }

    @SubscribeEvent
    public static void onPlayerLogout(PlayerEvent.PlayerLoggedOutEvent event) {
        clearState(event.getEntity());
    }

    @SubscribeEvent
    public static void onPlayerChangedDimension(PlayerEvent.PlayerChangedDimensionEvent event) {
        clearState(event.getEntity());
    }
}
