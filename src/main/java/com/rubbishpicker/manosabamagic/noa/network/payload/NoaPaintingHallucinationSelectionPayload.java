package com.rubbishpicker.manosabamagic.noa.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record NoaPaintingHallucinationSelectionPayload(ResourceLocation motive, int index, int total)
        implements CustomPacketPayload {
    public static final Type<NoaPaintingHallucinationSelectionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "noa_painting_hallucination_selection"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NoaPaintingHallucinationSelectionPayload> STREAM_CODEC = StreamCodec
            .of(
                    (buf, payload) -> {
                        writeRl(buf, payload.motive());
                        buf.writeVarInt(payload.index());
                        buf.writeVarInt(payload.total());
                    },
                    buf -> new NoaPaintingHallucinationSelectionPayload(readRl(buf), buf.readVarInt(),
                            buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void writeRl(RegistryFriendlyByteBuf buf, ResourceLocation rl) {
        buf.writeBoolean(rl != null);
        if (rl != null) {
            buf.writeUtf(rl.getNamespace());
            buf.writeUtf(rl.getPath());
        }
    }

    private static ResourceLocation readRl(RegistryFriendlyByteBuf buf) {
        if (!buf.readBoolean()) {
            return null;
        }
        return ResourceLocation.fromNamespaceAndPath(buf.readUtf(), buf.readUtf());
    }
}
