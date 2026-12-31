package com.rubbishpicker.manosabamagic.mago.network.payload;

import java.util.ArrayList;
import java.util.List;
import java.nio.charset.StandardCharsets;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.mago.model.MagoSoundEntry;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MagoSyncPayload(List<MagoSoundEntry> entries, boolean mimicVoiceEnabled) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<MagoSyncPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "mago_sync"));

    public static final StreamCodec<ByteBuf, MagoSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                List<MagoSoundEntry> entries = payload.entries();
                buf.writeInt(entries.size());
                for (MagoSoundEntry entry : entries) {
                    byte[] bytes = entry.soundId().getBytes(StandardCharsets.UTF_8);
                    buf.writeInt(bytes.length);
                    buf.writeBytes(bytes);
                    buf.writeBoolean(entry.favorite());
                    buf.writeBoolean(entry.blocked());
                    buf.writeBoolean(entry.selected());
                    buf.writeBoolean(entry.voice());
                }
                buf.writeBoolean(payload.mimicVoiceEnabled());
            },
            buf -> {
                int size = buf.readInt();
                List<MagoSoundEntry> entries = new ArrayList<>(Math.max(0, size));
                for (int i = 0; i < size; i++) {
                    int len = buf.readInt();
                    byte[] bytes = new byte[len];
                    buf.readBytes(bytes);
                    boolean favorite = buf.readBoolean();
                    boolean blocked = buf.readBoolean();
                    boolean selected = buf.readBoolean();
                    boolean voice = buf.readBoolean();
                    entries.add(new MagoSoundEntry(new String(bytes, StandardCharsets.UTF_8), favorite, blocked, selected, voice));
                }
                boolean mimicVoiceEnabled = buf.readBoolean();
                return new MagoSyncPayload(entries, mimicVoiceEnabled);
            });

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
