package com.rubbishpicker.manosabamagic.noa.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record NoaPaintingClassificationQueryPayload(ResourceLocation motive) implements CustomPacketPayload {
    public static final Type<NoaPaintingClassificationQueryPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "noa_painting_class_query"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NoaPaintingClassificationQueryPayload> STREAM_CODEC = StreamCodec
            .of(
                    (buf, payload) -> {
                        writeRl(buf, payload.motive());
                    },
                    buf -> new NoaPaintingClassificationQueryPayload(readRl(buf)));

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
