package com.rubbishpicker.manosabamagic.nanoka.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Client -> Server request to cast Nanoka vision at current crosshair target.
 */
public record NanokaCastVisionPayload() implements CustomPacketPayload {
    public static final Type<NanokaCastVisionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "nanoka_cast_vision"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NanokaCastVisionPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
            },
            buf -> new NanokaCastVisionPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}

