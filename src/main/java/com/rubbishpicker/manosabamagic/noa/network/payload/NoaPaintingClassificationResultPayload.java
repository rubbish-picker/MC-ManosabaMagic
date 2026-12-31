package com.rubbishpicker.manosabamagic.noa.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * status: 0=unknown, 1=not target, 2=target
 */
public record NoaPaintingClassificationResultPayload(ResourceLocation motive, byte status)
        implements CustomPacketPayload {
    public static final Type<NoaPaintingClassificationResultPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "noa_painting_class_result"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NoaPaintingClassificationResultPayload> STREAM_CODEC = StreamCodec
            .of(
                    (buf, payload) -> {
                        writeRl(buf, payload.motive());
                        buf.writeByte(payload.status());
                    },
                    buf -> new NoaPaintingClassificationResultPayload(readRl(buf), buf.readByte()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    private static void writeRl(RegistryFriendlyByteBuf buf, ResourceLocation rl) {
        String ns = rl == null ? "minecraft" : rl.getNamespace();
        String path = rl == null ? "empty" : rl.getPath();
        buf.writeUtf(ns);
        buf.writeUtf(path);
    }

    private static ResourceLocation readRl(RegistryFriendlyByteBuf buf) {
        String ns = buf.readUtf();
        String path = buf.readUtf();
        return ResourceLocation.fromNamespaceAndPath(ns, path);
    }
}
