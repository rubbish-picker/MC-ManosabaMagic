package com.rubbishpicker.manosabamagic.shelly.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShellyLeftClickPayload() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ShellyLeftClickPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "shelly_left_click"));

    public static final StreamCodec<ByteBuf, ShellyLeftClickPayload> STREAM_CODEC = StreamCodec.unit(
            new ShellyLeftClickPayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
