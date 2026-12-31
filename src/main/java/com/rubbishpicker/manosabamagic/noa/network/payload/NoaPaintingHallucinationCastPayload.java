package com.rubbishpicker.manosabamagic.noa.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record NoaPaintingHallucinationCastPayload() implements CustomPacketPayload {
    public static final Type<NoaPaintingHallucinationCastPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "noa_painting_hallucination_cast"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NoaPaintingHallucinationCastPayload> STREAM_CODEC = StreamCodec
            .unit(new NoaPaintingHallucinationCastPayload());

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
