package com.rubbishpicker.manosabamagic.hiro.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HiroTimelineExecuteRewindPayload() implements CustomPacketPayload {
    public static final Type<HiroTimelineExecuteRewindPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hiro_timeline_execute_rewind"));

    public static final StreamCodec<ByteBuf, HiroTimelineExecuteRewindPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
            },
            buf -> new HiroTimelineExecuteRewindPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
