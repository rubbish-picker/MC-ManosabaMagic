package com.rubbishpicker.manosabamagic.coco.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record CocoTimelineDiffQueryPayload(String snapshotId) implements CustomPacketPayload {
    public static final Type<CocoTimelineDiffQueryPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "coco_timeline_diff_query"));

    public static final StreamCodec<ByteBuf, CocoTimelineDiffQueryPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            CocoTimelineDiffQueryPayload::snapshotId,
            CocoTimelineDiffQueryPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
