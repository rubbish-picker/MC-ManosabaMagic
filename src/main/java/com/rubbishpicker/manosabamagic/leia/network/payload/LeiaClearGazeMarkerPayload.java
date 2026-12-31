package com.rubbishpicker.manosabamagic.leia.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record LeiaClearGazeMarkerPayload() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<LeiaClearGazeMarkerPayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "leia_clear_gaze_marker"));

    public static final StreamCodec<ByteBuf, LeiaClearGazeMarkerPayload> STREAM_CODEC =
            StreamCodec.unit(new LeiaClearGazeMarkerPayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
