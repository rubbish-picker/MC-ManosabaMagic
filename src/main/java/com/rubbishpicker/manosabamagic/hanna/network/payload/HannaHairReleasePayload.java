package com.rubbishpicker.manosabamagic.hanna.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HannaHairReleasePayload() implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<HannaHairReleasePayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hanna_hair_release"));

    public static final StreamCodec<ByteBuf, HannaHairReleasePayload> STREAM_CODEC = StreamCodec.unit(
            new HannaHairReleasePayload());

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
