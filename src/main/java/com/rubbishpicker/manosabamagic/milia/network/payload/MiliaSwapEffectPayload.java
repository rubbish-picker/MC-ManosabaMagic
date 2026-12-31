package com.rubbishpicker.manosabamagic.milia.network.payload;

import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MiliaSwapEffectPayload(UUID player1Id, UUID player2Id) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<MiliaSwapEffectPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "milia_swap_effect"));

    public static final StreamCodec<ByteBuf, MiliaSwapEffectPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.map(UUID::fromString, UUID::toString),
            MiliaSwapEffectPayload::player1Id,
            ByteBufCodecs.STRING_UTF8.map(UUID::fromString, UUID::toString),
            MiliaSwapEffectPayload::player2Id,
            MiliaSwapEffectPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
