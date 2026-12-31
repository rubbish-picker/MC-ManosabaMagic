package com.rubbishpicker.manosabamagic.noa.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.ArrayList;
import java.util.List;

public record NoaAiGenerateRequestPayload(String prompt, List<String> imageMimeTypes, List<byte[]> imageBytesList)
        implements CustomPacketPayload {
    public static final Type<NoaAiGenerateRequestPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "noa_ai_generate_request"));
    private static final int MAX_IMAGE_BYTES = 8 * 1024 * 1024;
    private static final int MAX_IMAGE_COUNT = 4;

    public static final StreamCodec<RegistryFriendlyByteBuf, NoaAiGenerateRequestPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUtf(payload.prompt() == null ? "" : payload.prompt());
                List<String> mimes = payload.imageMimeTypes() == null ? List.of() : payload.imageMimeTypes();
                List<byte[]> bytesList = payload.imageBytesList() == null ? List.of() : payload.imageBytesList();
                int size = Math.min(Math.min(mimes.size(), bytesList.size()), MAX_IMAGE_COUNT);
                buf.writeVarInt(size);
                for (int i = 0; i < size; i++) {
                    String mime = mimes.get(i) == null ? "" : mimes.get(i);
                    byte[] bytes = bytesList.get(i) == null ? new byte[0] : bytesList.get(i);
                    buf.writeUtf(mime);
                    buf.writeVarInt(bytes.length);
                    buf.writeBytes(bytes);
                }
            },
            buf -> {
                String prompt = buf.readUtf();
                int count = buf.readVarInt();
                if (count < 0) {
                    count = 0;
                }
                if (count > MAX_IMAGE_COUNT) {
                    count = MAX_IMAGE_COUNT;
                }
                List<String> mimes = new ArrayList<>(count);
                List<byte[]> bytesList = new ArrayList<>(count);
                for (int i = 0; i < count; i++) {
                    String mime = buf.readUtf();
                    int len = buf.readVarInt();
                    if (len < 0 || len > MAX_IMAGE_BYTES) {
                        len = 0;
                    }
                    byte[] bytes = new byte[len];
                    if (len > 0) {
                        buf.readBytes(bytes);
                    }
                    mimes.add(mime);
                    bytesList.add(bytes);
                }
                return new NoaAiGenerateRequestPayload(prompt, mimes, bytesList);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
