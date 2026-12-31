package com.rubbishpicker.manosabamagic.mago.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MagoCastPayload() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<MagoCastPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "mago_cast_selected"));

    public static final StreamCodec<ByteBuf, MagoCastPayload> STREAM_CODEC = StreamCodec.unit(new MagoCastPayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
