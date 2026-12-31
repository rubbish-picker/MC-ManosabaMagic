package com.rubbishpicker.manosabamagic.ema.network.payload;

import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record EmaKillerPaintPayload(UUID targetId, float progress, boolean active) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<EmaKillerPaintPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "ema_killer_paint"));

    public static final StreamCodec<ByteBuf, EmaKillerPaintPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.map(UUID::fromString, UUID::toString),
            EmaKillerPaintPayload::targetId,
            ByteBufCodecs.FLOAT,
            EmaKillerPaintPayload::progress,
            ByteBufCodecs.BOOL,
            EmaKillerPaintPayload::active,
            EmaKillerPaintPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
