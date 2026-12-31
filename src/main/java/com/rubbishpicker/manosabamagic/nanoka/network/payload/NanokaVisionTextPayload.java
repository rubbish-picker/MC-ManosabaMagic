package com.rubbishpicker.manosabamagic.nanoka.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record NanokaVisionTextPayload(String message) implements CustomPacketPayload {
    public static final Type<NanokaVisionTextPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "nanoka_vision_text"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NanokaVisionTextPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeUtf(payload.message() == null ? "" : payload.message(), 256),
            buf -> new NanokaVisionTextPayload(buf.readUtf(256)));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
