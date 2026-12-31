package com.rubbishpicker.manosabamagic.hiro.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HiroTimelineRenamePayload(String snapshotId, String message) implements CustomPacketPayload {
    public static final Type<HiroTimelineRenamePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hiro_timeline_rename"));

    public static final StreamCodec<ByteBuf, HiroTimelineRenamePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            HiroTimelineRenamePayload::snapshotId,
            ByteBufCodecs.STRING_UTF8,
            HiroTimelineRenamePayload::message,
            HiroTimelineRenamePayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}