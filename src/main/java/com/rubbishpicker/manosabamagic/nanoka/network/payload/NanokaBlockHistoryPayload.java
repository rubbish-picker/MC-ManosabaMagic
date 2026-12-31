package com.rubbishpicker.manosabamagic.nanoka.network.payload;

import java.util.ArrayList;
import java.util.List;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.core.BlockPos;
import net.minecraft.core.registries.Registries;
import net.minecraft.nbt.CompoundTag;
import net.minecraft.nbt.NbtUtils;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.level.block.state.BlockState;

public record NanokaBlockHistoryPayload(
        boolean active,
        BlockPos anchor,
        int durationTicks,
        boolean truncated,
        List<Frame> frames) implements CustomPacketPayload {
    public static final Type<NanokaBlockHistoryPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "nanoka_block_history"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NanokaBlockHistoryPayload> STREAM_CODEC = StreamCodec.of(
            NanokaBlockHistoryPayload::encode,
            NanokaBlockHistoryPayload::decode);

    public static NanokaBlockHistoryPayload clear() {
        return new NanokaBlockHistoryPayload(false, BlockPos.ZERO, 0, false, List.of());
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void encode(RegistryFriendlyByteBuf buf, NanokaBlockHistoryPayload payload) {
        buf.writeBoolean(payload.active());
        buf.writeBlockPos(payload.anchor());
        buf.writeVarInt(payload.durationTicks());
        buf.writeBoolean(payload.truncated());
        buf.writeVarInt(payload.frames().size());
        for (Frame frame : payload.frames()) {
            buf.writeUtf(frame.commitId(), 128);
            buf.writeVarLong(frame.createdAtMillis());
            buf.writeVarInt(frame.entries().size());
            for (Entry entry : frame.entries()) {
                buf.writeBlockPos(entry.pos());
                buf.writeUtf(entry.kind(), 16);
                buf.writeNbt(NbtUtils.writeBlockState(entry.before()));
                buf.writeNbt(NbtUtils.writeBlockState(entry.after()));
            }
        }
    }

    private static NanokaBlockHistoryPayload decode(RegistryFriendlyByteBuf buf) {
        boolean active = buf.readBoolean();
        BlockPos anchor = buf.readBlockPos();
        int durationTicks = buf.readVarInt();
        boolean truncated = buf.readBoolean();
        int frameCount = Math.min(32, Math.max(0, buf.readVarInt()));
        List<Frame> frames = new ArrayList<>(frameCount);
        var blockLookup = buf.registryAccess().lookupOrThrow(Registries.BLOCK);
        for (int i = 0; i < frameCount; i++) {
            String commitId = buf.readUtf(128);
            long createdAtMillis = buf.readVarLong();
            int entryCount = Math.min(2048, Math.max(0, buf.readVarInt()));
            List<Entry> entries = new ArrayList<>(entryCount);
            for (int j = 0; j < entryCount; j++) {
                BlockPos pos = buf.readBlockPos();
                String kind = buf.readUtf(16);
                CompoundTag beforeTag = buf.readNbt();
                CompoundTag afterTag = buf.readNbt();
                BlockState before = beforeTag == null
                        ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                        : NbtUtils.readBlockState(blockLookup, beforeTag);
                BlockState after = afterTag == null
                        ? net.minecraft.world.level.block.Blocks.AIR.defaultBlockState()
                        : NbtUtils.readBlockState(blockLookup, afterTag);
                entries.add(new Entry(pos, kind, before, after));
            }
            frames.add(new Frame(commitId, createdAtMillis, entries));
        }
        return new NanokaBlockHistoryPayload(active, anchor, durationTicks, truncated, frames);
    }

    public record Frame(String commitId, long createdAtMillis, List<Entry> entries) {
    }

    public record Entry(BlockPos pos, String kind, BlockState before, BlockState after) {
    }
}
