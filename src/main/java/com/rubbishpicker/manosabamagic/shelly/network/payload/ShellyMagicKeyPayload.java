package com.rubbishpicker.manosabamagic.shelly.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShellyMagicKeyPayload(boolean pressed) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ShellyMagicKeyPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "shelly_magic_key"));

    public static final StreamCodec<ByteBuf, ShellyMagicKeyPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL,
            ShellyMagicKeyPayload::pressed,
            ShellyMagicKeyPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}