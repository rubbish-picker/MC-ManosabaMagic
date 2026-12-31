package com.rubbishpicker.manosabamagic.shelly.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShellyShockwaveEffectPayload(
        double startX,
        double startY,
        double startZ,
        double dirX,
        double dirY,
        double dirZ,
        double distance,
        int travelTicks) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ShellyShockwaveEffectPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "shelly_shockwave_effect"));

    public static final StreamCodec<ByteBuf, ShellyShockwaveEffectPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeDouble(payload.startX());
                buf.writeDouble(payload.startY());
                buf.writeDouble(payload.startZ());
                buf.writeDouble(payload.dirX());
                buf.writeDouble(payload.dirY());
                buf.writeDouble(payload.dirZ());
                buf.writeDouble(payload.distance());
                buf.writeInt(payload.travelTicks());
            },
            buf -> new ShellyShockwaveEffectPayload(
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readDouble(),
                    buf.readInt()));

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}