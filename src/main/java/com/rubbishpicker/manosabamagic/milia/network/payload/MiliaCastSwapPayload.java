package com.rubbishpicker.manosabamagic.milia.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MiliaCastSwapPayload() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<MiliaCastSwapPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "milia_cast_swap"));

    public static final StreamCodec<ByteBuf, MiliaCastSwapPayload> STREAM_CODEC = StreamCodec.unit(
            new MiliaCastSwapPayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}