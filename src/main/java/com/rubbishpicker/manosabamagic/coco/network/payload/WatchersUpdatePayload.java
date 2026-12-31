package com.rubbishpicker.manosabamagic.coco.network.payload;

import java.util.Set;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record WatchersUpdatePayload(Set<UUID> watchers) implements CustomPacketPayload {
    public static final Type<WatchersUpdatePayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "coco_watchers_update"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WatchersUpdatePayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.watchers().size());
                for (UUID id : payload.watchers()) {
                    buf.writeUUID(id);
                }
            },
            buf -> {
                int size = buf.readVarInt();
                if (size < 0) {
                    size = 0;
                }
                Set<UUID> out = new java.util.HashSet<>(Math.min(size, 512));
                for (int i = 0; i < size; i++) {
                    out.add(buf.readUUID());
                }
                return new WatchersUpdatePayload(out);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
