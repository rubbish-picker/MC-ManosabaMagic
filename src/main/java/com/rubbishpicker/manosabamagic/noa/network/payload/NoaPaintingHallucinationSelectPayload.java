package com.rubbishpicker.manosabamagic.noa.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record NoaPaintingHallucinationSelectPayload(int step) implements CustomPacketPayload {
    public static final Type<NoaPaintingHallucinationSelectPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "noa_painting_hallucination_select"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NoaPaintingHallucinationSelectPayload> STREAM_CODEC = StreamCodec
            .of(
                    (buf, payload) -> buf.writeVarInt(payload.step()),
                    buf -> new NoaPaintingHallucinationSelectPayload(buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
