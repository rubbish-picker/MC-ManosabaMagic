package com.rubbishpicker.manosabamagic.shelly.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShellySetModePayload(boolean attackMode) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ShellySetModePayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "shelly_set_mode"));

    public static final StreamCodec<ByteBuf, ShellySetModePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL,
            ShellySetModePayload::attackMode,
            ShellySetModePayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}