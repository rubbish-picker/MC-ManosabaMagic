package com.rubbishpicker.manosabamagic.shelly.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShellyExplosionEffectPayload(double x, double y, double z, boolean breakBlocks)
        implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ShellyExplosionEffectPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "shelly_explosion_effect"));

    public static final StreamCodec<ByteBuf, ShellyExplosionEffectPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.DOUBLE,
            ShellyExplosionEffectPayload::x,
            ByteBufCodecs.DOUBLE,
            ShellyExplosionEffectPayload::y,
            ByteBufCodecs.DOUBLE,
            ShellyExplosionEffectPayload::z,
            ByteBufCodecs.BOOL,
            ShellyExplosionEffectPayload::breakBlocks,
            ShellyExplosionEffectPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
