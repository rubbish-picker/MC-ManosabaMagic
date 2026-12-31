package com.rubbishpicker.manosabamagic.hiro.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HiroTimelineSetNextPayload(String message) implements CustomPacketPayload {
    public static final Type<HiroTimelineSetNextPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hiro_timeline_set_next"));

    public static final StreamCodec<ByteBuf, HiroTimelineSetNextPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            HiroTimelineSetNextPayload::message,
            HiroTimelineSetNextPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}