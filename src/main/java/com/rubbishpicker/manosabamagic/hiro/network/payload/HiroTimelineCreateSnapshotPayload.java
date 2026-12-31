package com.rubbishpicker.manosabamagic.hiro.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HiroTimelineCreateSnapshotPayload(String message) implements CustomPacketPayload {
    public static final Type<HiroTimelineCreateSnapshotPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hiro_timeline_create_snapshot"));

    public static final StreamCodec<ByteBuf, HiroTimelineCreateSnapshotPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            HiroTimelineCreateSnapshotPayload::message,
            HiroTimelineCreateSnapshotPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
