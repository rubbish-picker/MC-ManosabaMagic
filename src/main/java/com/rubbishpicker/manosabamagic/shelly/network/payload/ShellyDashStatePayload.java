package com.rubbishpicker.manosabamagic.shelly.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShellyDashStatePayload(boolean dashAvailable, boolean dashRecovered, int cooldownRemainingTicks, int cooldownDurationTicks)
        implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ShellyDashStatePayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "shelly_dash_state"));

    public static final StreamCodec<ByteBuf, ShellyDashStatePayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL,
            ShellyDashStatePayload::dashAvailable,
            ByteBufCodecs.BOOL,
            ShellyDashStatePayload::dashRecovered,
            ByteBufCodecs.VAR_INT,
            ShellyDashStatePayload::cooldownRemainingTicks,
            ByteBufCodecs.VAR_INT,
            ShellyDashStatePayload::cooldownDurationTicks,
            ShellyDashStatePayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
