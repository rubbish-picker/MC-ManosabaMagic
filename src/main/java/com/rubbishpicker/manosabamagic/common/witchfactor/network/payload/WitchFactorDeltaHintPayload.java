package com.rubbishpicker.manosabamagic.common.witchfactor.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record WitchFactorDeltaHintPayload(int direction, int durationTicks) implements CustomPacketPayload {
    public static final Type<WitchFactorDeltaHintPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "witch_factor_delta_hint"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WitchFactorDeltaHintPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.direction());
                buf.writeVarInt(payload.durationTicks());
            },
            buf -> new WitchFactorDeltaHintPayload(buf.readVarInt(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
