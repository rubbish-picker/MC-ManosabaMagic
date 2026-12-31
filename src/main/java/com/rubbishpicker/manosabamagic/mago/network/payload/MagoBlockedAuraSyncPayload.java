package com.rubbishpicker.manosabamagic.mago.network.payload;

import java.nio.charset.StandardCharsets;
import java.util.HashSet;
import java.util.Set;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MagoBlockedAuraSyncPayload(Set<String> blockedSoundIds) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<MagoBlockedAuraSyncPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "mago_blocked_aura_sync"));

    public static final StreamCodec<ByteBuf, MagoBlockedAuraSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                Set<String> ids = payload.blockedSoundIds();
                buf.writeInt(ids.size());
                for (String id : ids) {
                    byte[] bytes = id.getBytes(StandardCharsets.UTF_8);
                    buf.writeInt(bytes.length);
                    buf.writeBytes(bytes);
                }
            },
            buf -> {
                int size = buf.readInt();
                Set<String> ids = new HashSet<>(Math.max(0, size));
                for (int i = 0; i < size; i++) {
                    int len = buf.readInt();
                    byte[] bytes = new byte[len];
                    buf.readBytes(bytes);
                    ids.add(new String(bytes, StandardCharsets.UTF_8));
                }
                return new MagoBlockedAuraSyncPayload(ids);
            });

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
