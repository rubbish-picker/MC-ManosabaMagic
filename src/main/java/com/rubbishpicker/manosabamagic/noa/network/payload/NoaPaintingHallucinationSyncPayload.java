package com.rubbishpicker.manosabamagic.noa.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record NoaPaintingHallucinationSyncPayload(ResourceLocation motive, int durationTicks)
        implements CustomPacketPayload {
    public static final Type<NoaPaintingHallucinationSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "noa_painting_hallucination_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NoaPaintingHallucinationSyncPayload> STREAM_CODEC = StreamCodec
            .of(
                    (buf, payload) -> {
                        writeRl(buf, payload.motive());
                        buf.writeVarInt(payload.durationTicks());
                    },
                    buf -> new NoaPaintingHallucinationSyncPayload(readRl(buf), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void writeRl(RegistryFriendlyByteBuf buf, ResourceLocation rl) {
        buf.writeUtf(rl == null ? "minecraft" : rl.getNamespace());
        buf.writeUtf(rl == null ? "empty" : rl.getPath());
    }

    private static ResourceLocation readRl(RegistryFriendlyByteBuf buf) {
        return ResourceLocation.fromNamespaceAndPath(buf.readUtf(), buf.readUtf());
    }
}
