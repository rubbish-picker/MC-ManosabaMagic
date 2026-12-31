package com.rubbishpicker.manosabamagic.noa.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record NoaLiquidAdjustDistancePayload(int deltaSteps) implements CustomPacketPayload {
    public static final Type<NoaLiquidAdjustDistancePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "noa_liquid_adjust_distance"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NoaLiquidAdjustDistancePayload> STREAM_CODEC = StreamCodec
            .of(
                    (buf, payload) -> buf.writeVarInt(payload.deltaSteps()),
                    buf -> new NoaLiquidAdjustDistancePayload(buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
