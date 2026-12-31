package com.rubbishpicker.manosabamagic.shelly.entity;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import java.util.UUID;

import javax.annotation.Nullable;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.registry.ModEntities;
import com.rubbishpicker.manosabamagic.shelly.compat.CreateSuperGlueCompat;

import net.minecraft.core.BlockPos;
import net.minecraft.core.Direction;
import net.minecraft.core.registries.BuiltInRegistries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.ListTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.nbt.Tag;
import net.minecraft.network.syncher.EntityDataAccessor;
import net.minecraft.network.syncher.EntityDataSerializers;
import net.minecraft.network.syncher.SynchedEntityData;
import net.minecraft.server.level.ServerLevel;
import net.minecraft.util.Mth;
import net.minecraft.world.entity.Entity;
import net.minecraft.world.entity.EntityDimensions;
import net.minecraft.world.entity.EntityType;
import net.minecraft.world.entity.MoverType;
import net.minecraft.world.entity.Pose;
import net.minecraft.world.entity.player.Player;
import net.minecraft.world.item.ItemStack;
import net.minecraft.world.item.context.DirectionalPlaceContext;
import net.minecraft.world.level.ChunkPos;
import net.minecraft.world.level.Level;
import net.minecraft.world.level.block.Block;
import net.minecraft.world.level.block.Blocks;
import net.minecraft.world.level.block.EntityBlock;
import net.minecraft.world.level.block.entity.BlockEntity;
import net.minecraft.world.level.block.state.BlockState;
import net.minecraft.world.phys.AABB;
import net.minecraft.world.phys.Vec3;

public class ShellyCarriedStructureEntity extends Entity {
    private static final EntityDataAccessor<CompoundTag> DATA_CLIENT_STRUCTURE =
            SynchedEntityData.defineId(ShellyCarriedStructureEntity.class, EntityDataSerializers.COMPOUND_TAG);
    private static final double DEFAULT_GRAVITY = 0.04D;
    private static final double LINEAR_DRAG = 0.98D;
    private static final double GROUNDED_DRAG = 0.70D;

    private final List<CarriedBlock> blocks = new ArrayList<>();
    private final List<CarriedGlueBox> glueBoxes = new ArrayList<>();
    @Nullable
    private UUID ownerId;
    private int sizeX = 1;
    private int sizeY = 1;
    private int sizeZ = 1;
    private boolean settling;
    private boolean controlled = true;
    private int groundedTicks;

    public ShellyCarriedStructureEntity(EntityType<ShellyCarriedStructureEntity> type, Level level) {
        super(type, level);
        this.blocksBuilding = true;
    }

    public ShellyCarriedStructureEntity(Level level, UUID ownerId, Vec3 minCorner, int sizeX, int sizeY, int sizeZ,
            List<CarriedBlock> blocks) {
        this(level, ownerId, minCorner, sizeX, sizeY, sizeZ, blocks, List.of());
    }

    public ShellyCarriedStructureEntity(Level level, UUID ownerId, Vec3 minCorner, int sizeX, int sizeY, int sizeZ,
            List<CarriedBlock> blocks, List<CarriedGlueBox> glueBoxes) {
        this(ModEntities.SHELLY_CARRIED_STRUCTURE.get(), level);
        this.ownerId = ownerId;
        this.sizeX = Math.max(1, sizeX);
        this.sizeY = Math.max(1, sizeY);
        this.sizeZ = Math.max(1, sizeZ);
        this.blocks.addAll(blocks);
        this.glueBoxes.addAll(glueBoxes);
        this.setPos(minCorner);
        this.refreshStructureBox();
        this.syncClientStructure();
    }

    @Override
    protected void defineSynchedData(SynchedEntityData.Builder builder) {
        builder.define(DATA_CLIENT_STRUCTURE, new CompoundTag());
    }

    @Override
    public void onSyncedDataUpdated(EntityDataAccessor<?> key) {
        super.onSyncedDataUpdated(key);
        if (DATA_CLIENT_STRUCTURE.equals(key) && this.level().isClientSide) {
            this.readStructureFromClientTag(this.entityData.get(DATA_CLIENT_STRUCTURE));
            this.refreshStructureBox();
        }
    }

    @Override
    public void tick() {
        super.tick();
        if (this.blocks.isEmpty()) {
            this.discard();
            return;
        }

        this.refreshStructureBox();
        Vec3 velocity = this.getDeltaMovement();
        if (!this.isNoGravity()) {
            velocity = velocity.add(0.0D, -DEFAULT_GRAVITY, 0.0D);
        }
        this.move(MoverType.SELF, velocity);
        this.refreshStructureBox();
        this.pushIntersectingEntities();
        if (!this.level().isClientSide && !this.controlled && this.onGround()) {
            this.groundedTicks++;
            if (this.groundedTicks >= 6) {
                this.settleAtCurrentPosition(null);
                return;
            }
        } else {
            this.groundedTicks = 0;
        }

        Vec3 moved = this.getDeltaMovement();
        double drag = this.onGround() ? GROUNDED_DRAG : LINEAR_DRAG;
        this.setDeltaMovement(moved.x * drag, moved.y * 0.98D, moved.z * drag);
        if (this.horizontalCollision) {
            Vec3 afterCollision = this.getDeltaMovement();
            this.setDeltaMovement(afterCollision.x * 0.35D, afterCollision.y, afterCollision.z * 0.35D);
        }
    }

    @Override
    public boolean canCollideWith(Entity entity) {
        return entity != this && entity.canBeCollidedWith() && !this.isPassengerOfSameVehicle(entity);
    }

    @Override
    public boolean canBeCollidedWith() {
        return !this.isRemoved();
    }

    @Override
    public boolean isPushable() {
        return true;
    }

    @Override
    public boolean isPickable() {
        return !this.isRemoved();
    }

    @Override
    public EntityDimensions getDimensions(Pose pose) {
        return EntityDimensions.fixed(Math.max(this.sizeX, this.sizeZ), this.sizeY);
    }

    @Override
    protected AABB makeBoundingBox() {
        return new AABB(this.getX(), this.getY(), this.getZ(),
                this.getX() + this.sizeX, this.getY() + this.sizeY, this.getZ() + this.sizeZ);
    }

    @Override
    protected void readAdditionalSaveData(CompoundTag compound) {
        this.ownerId = compound.hasUUID("owner") ? compound.getUUID("owner") : null;
        this.sizeX = Math.max(1, compound.getInt("sizeX"));
        this.sizeY = Math.max(1, compound.getInt("sizeY"));
        this.sizeZ = Math.max(1, compound.getInt("sizeZ"));
        this.blocks.clear();
        ListTag list = compound.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CarriedBlock.read(list.getCompound(i), false).ifPresent(this.blocks::add);
        }
        this.glueBoxes.clear();
        ListTag glueList = compound.getList("glueBoxes", Tag.TAG_COMPOUND);
        for (int i = 0; i < glueList.size(); i++) {
            CarriedGlueBox.read(glueList.getCompound(i)).ifPresent(this.glueBoxes::add);
        }
        this.controlled = false;
        this.refreshStructureBox();
        this.syncClientStructure();
    }

    @Override
    protected void addAdditionalSaveData(CompoundTag compound) {
        if (this.ownerId != null) {
            compound.putUUID("owner", this.ownerId);
        }
        compound.putInt("sizeX", this.sizeX);
        compound.putInt("sizeY", this.sizeY);
        compound.putInt("sizeZ", this.sizeZ);
        ListTag list = new ListTag();
        for (CarriedBlock block : this.blocks) {
            list.add(block.write(false));
        }
        compound.put("blocks", list);
        ListTag glueList = new ListTag();
        for (CarriedGlueBox glueBox : this.glueBoxes) {
            glueList.add(glueBox.write());
        }
        compound.put("glueBoxes", glueList);
        compound.putBoolean("controlled", this.controlled);
    }

    public List<CarriedBlock> carriedBlocks() {
        return Collections.unmodifiableList(this.blocks);
    }

    @Nullable
    public UUID ownerId() {
        return this.ownerId;
    }

    public int carriedBlockCount() {
        return this.blocks.size();
    }

    public int carriedGlueBoxCount() {
        return this.glueBoxes.size();
    }

    public void applyPull(Vec3 target, double stiffness, double maxSpeed) {
        this.controlled = true;
        this.groundedTicks = 0;
        Vec3 center = this.getBoundingBox().getCenter();
        Vec3 wanted = target.subtract(center);
        if (wanted.lengthSqr() < 1.0E-6D) {
            return;
        }
        Vec3 velocity = this.getDeltaMovement().add(wanted.scale(stiffness));
        double len = velocity.length();
        if (len > maxSpeed) {
            velocity = velocity.scale(maxSpeed / len);
        }
        this.setDeltaMovement(velocity);
        this.hasImpulse = true;
        this.hurtMarked = true;
    }

    public void releaseControl() {
        this.controlled = false;
        this.groundedTicks = 0;
    }

    public PlacementResult settleAtCurrentPosition(@Nullable Entity source) {
        if (this.level().isClientSide || this.settling) {
            return PlacementResult.empty();
        }
        this.settling = true;
        try {
            PlacementResult result = placeBlocks((ServerLevel) this.level(), source);
            ManosabaMagic.LOGGER.info(
                    "[ShellyStructure] settle uuid={} owner={} base={} blocks={} placed={} dropped={} source=shelly_carried_structure",
                    this.getUUID(), this.ownerId, BlockPos.containing(this.position()), this.blocks.size(),
                    result.placed(), result.dropped());
            this.discard();
            return result;
        } finally {
            this.settling = false;
        }
    }

    private PlacementResult placeBlocks(ServerLevel level, @Nullable Entity source) {
        BlockPos base = BlockPos.containing(this.getX(), this.getY(), this.getZ());
        List<CarriedBlock> placeable = new ArrayList<>();
        int dropped = 0;
        for (CarriedBlock block : this.blocks) {
            BlockPos dst = base.offset(block.offset());
            if (canReplaceAt(level, dst)) {
                placeable.add(block);
            } else {
                dropBlock(level, dst, block, source);
                dropped++;
            }
        }

        for (CarriedBlock block : placeable) {
            BlockPos dst = base.offset(block.offset());
            level.setBlock(dst, block.state(), Block.UPDATE_ALL);
        }
        for (CarriedBlock block : placeable) {
            BlockPos dst = base.offset(block.offset());
            restoreBlockEntity(level, dst, block);
        }

        int placed = 0;
        List<BlockPos> placedOffsets = new ArrayList<>();
        for (CarriedBlock block : placeable) {
            BlockPos dst = base.offset(block.offset());
            BlockState placedState = level.getBlockState(dst);
            if (!placedState.isAir() && placedState.canSurvive(level, dst)) {
                placed++;
                placedOffsets.add(block.offset());
                continue;
            }
            BlockEntity blockEntity = level.getBlockEntity(dst);
            dropBlock(level, dst, new CarriedBlock(block.offset(), placedState, blockEntityData(blockEntity)), source);
            level.removeBlockEntity(dst);
            level.setBlock(dst, Blocks.AIR.defaultBlockState(), Block.UPDATE_ALL);
            dropped++;
        }
        restoreGlue(level, base, placedOffsets);
        return new PlacementResult(placed, dropped);
    }

    private void restoreGlue(ServerLevel level, BlockPos base, List<BlockPos> placedOffsets) {
        if (this.glueBoxes.isEmpty() || placedOffsets.size() < 2) {
            return;
        }
        int spawned = 0;
        for (CarriedGlueBox glueBox : this.glueBoxes) {
            AABB absolute = glueBox.relativeBox().move(base.getX(), base.getY(), base.getZ());
            BlockPos min = null;
            BlockPos max = null;
            int contained = 0;
            for (BlockPos offset : placedOffsets) {
                BlockPos pos = base.offset(offset);
                if (!absolute.contains(Vec3.atCenterOf(pos))) {
                    continue;
                }
                contained++;
                if (min == null) {
                    min = pos;
                    max = pos;
                } else {
                    min = new BlockPos(Math.min(min.getX(), pos.getX()), Math.min(min.getY(), pos.getY()),
                            Math.min(min.getZ(), pos.getZ()));
                    max = new BlockPos(Math.max(max.getX(), pos.getX()), Math.max(max.getY(), pos.getY()),
                            Math.max(max.getZ(), pos.getZ()));
                }
            }
            if (contained < 2 || min == null || max == null) {
                continue;
            }
            AABB cropped = new AABB(min.getX(), min.getY(), min.getZ(),
                    max.getX() + 1.0D, max.getY() + 1.0D, max.getZ() + 1.0D);
            if (cropped.getSize() <= 1.01D) {
                continue;
            }
            if (CreateSuperGlueCompat.spawnGlue(level, cropped)) {
                spawned++;
            }
        }
        ManosabaMagic.LOGGER.info("[ShellyStructure] restore_glue uuid={} boxes={} placedOffsets={} spawned={}",
                this.getUUID(), this.glueBoxes.size(), placedOffsets.size(), spawned);
    }

    private static boolean canReplaceAt(ServerLevel level, BlockPos pos) {
        if (!level.isInWorldBounds(pos)) {
            return false;
        }
        BlockState state = level.getBlockState(pos);
        if (state.isAir()) {
            return true;
        }
        return state.canBeReplaced(new DirectionalPlaceContext(level, pos, Direction.DOWN, ItemStack.EMPTY,
                Direction.UP));
    }

    private static void restoreBlockEntity(ServerLevel level, BlockPos dst, CarriedBlock block) {
        if (block.blockEntityData() == null || !block.state().hasBlockEntity()) {
            return;
        }
        BlockEntity blockEntity = level.getBlockEntity(dst);
        if (blockEntity == null) {
            blockEntity = BlockEntity.loadStatic(dst, block.state(), block.blockEntityData().copy(),
                    level.registryAccess());
            if (blockEntity != null) {
                level.setBlockEntity(blockEntity);
            }
        } else {
            blockEntity.loadWithComponents(block.blockEntityData().copy(), level.registryAccess());
        }
        if (blockEntity != null) {
            blockEntity.setChanged();
        }
    }

    private static void dropBlock(ServerLevel level, BlockPos pos, CarriedBlock block, @Nullable Entity source) {
        BlockEntity blockEntity = null;
        if (block.blockEntityData() != null && block.state().getBlock() instanceof EntityBlock) {
            blockEntity = BlockEntity.loadStatic(pos, block.state(), block.blockEntityData().copy(),
                    level.registryAccess());
        }
        Block.dropResources(block.state(), level, pos, blockEntity, source, ItemStack.EMPTY);
    }

    @Nullable
    private static CompoundTag blockEntityData(@Nullable BlockEntity blockEntity) {
        if (blockEntity == null) {
            return null;
        }
        return blockEntity.saveWithFullMetadata(blockEntity.getLevel().registryAccess());
    }

    private void refreshStructureBox() {
        this.setBoundingBox(this.makeBoundingBox());
    }

    private void pushIntersectingEntities() {
        if (this.level().isClientSide) {
            return;
        }
        for (Entity entity : this.level().getEntities(this, this.getBoundingBox().inflate(1.0E-4D),
                entity -> entity.isPushable() && entity.isAlive())) {
            this.push(entity);
        }
    }

    private void syncClientStructure() {
        if (!this.level().isClientSide) {
            this.entityData.set(DATA_CLIENT_STRUCTURE, writeClientStructureTag());
        }
    }

    private CompoundTag writeClientStructureTag() {
        CompoundTag tag = new CompoundTag();
        tag.putInt("sizeX", this.sizeX);
        tag.putInt("sizeY", this.sizeY);
        tag.putInt("sizeZ", this.sizeZ);
        ListTag list = new ListTag();
        for (CarriedBlock block : this.blocks) {
            list.add(block.write(true));
        }
        tag.put("blocks", list);
        return tag;
    }

    private void readStructureFromClientTag(CompoundTag tag) {
        if (tag.isEmpty()) {
            return;
        }
        this.sizeX = Math.max(1, tag.getInt("sizeX"));
        this.sizeY = Math.max(1, tag.getInt("sizeY"));
        this.sizeZ = Math.max(1, tag.getInt("sizeZ"));
        this.blocks.clear();
        ListTag list = tag.getList("blocks", Tag.TAG_COMPOUND);
        for (int i = 0; i < list.size(); i++) {
            CarriedBlock.read(list.getCompound(i), true).ifPresent(this.blocks::add);
        }
    }

    public record PlacementResult(int placed, int dropped) {
        public static PlacementResult empty() {
            return new PlacementResult(0, 0);
        }
    }

    public record CarriedBlock(BlockPos offset, BlockState state, @Nullable CompoundTag blockEntityData) {
        public CompoundTag write(boolean clientOnly) {
            CompoundTag tag = new CompoundTag();
            tag.putInt("x", this.offset.getX());
            tag.putInt("y", this.offset.getY());
            tag.putInt("z", this.offset.getZ());
            tag.put("state", NbtUtils.writeBlockState(this.state));
            if (!clientOnly && this.blockEntityData != null) {
                tag.put("blockEntity", this.blockEntityData.copy());
            }
            return tag;
        }

        public static java.util.Optional<CarriedBlock> read(CompoundTag tag, boolean clientOnly) {
            BlockState state = NbtUtils.readBlockState(BuiltInRegistries.BLOCK.asLookup(),
                    tag.getCompound("state"));
            if (state.isAir()) {
                return java.util.Optional.empty();
            }
            BlockPos offset = new BlockPos(Mth.clamp(tag.getInt("x"), -512, 512),
                    Mth.clamp(tag.getInt("y"), -512, 512),
                    Mth.clamp(tag.getInt("z"), -512, 512));
            CompoundTag blockEntity = null;
            if (!clientOnly && tag.contains("blockEntity", Tag.TAG_COMPOUND)) {
                blockEntity = tag.getCompound("blockEntity").copy();
            }
            return java.util.Optional.of(new CarriedBlock(offset, state, blockEntity));
        }
    }

    public record CarriedGlueBox(AABB relativeBox) {
        public CompoundTag write() {
            CompoundTag tag = new CompoundTag();
            tag.putDouble("minX", this.relativeBox.minX);
            tag.putDouble("minY", this.relativeBox.minY);
            tag.putDouble("minZ", this.relativeBox.minZ);
            tag.putDouble("maxX", this.relativeBox.maxX);
            tag.putDouble("maxY", this.relativeBox.maxY);
            tag.putDouble("maxZ", this.relativeBox.maxZ);
            return tag;
        }

        public static java.util.Optional<CarriedGlueBox> read(CompoundTag tag) {
            AABB box = new AABB(tag.getDouble("minX"), tag.getDouble("minY"), tag.getDouble("minZ"),
                    tag.getDouble("maxX"), tag.getDouble("maxY"), tag.getDouble("maxZ"));
            if (box.getSize() <= 1.01D) {
                return java.util.Optional.empty();
            }
            return java.util.Optional.of(new CarriedGlueBox(box));
        }
    }
}
