package com.rubbishpicker.manosabamagic.noa.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record NoaAiGenerateResultPayload(boolean ok, String message, byte[] imageBytes) implements CustomPacketPayload {
    public static final Type<NoaAiGenerateResultPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "noa_ai_generate_result"));
    private static final int MAX_IMAGE_BYTES = 16 * 1024 * 1024;

    public static final StreamCodec<RegistryFriendlyByteBuf, NoaAiGenerateResultPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeBoolean(payload.ok());
                buf.writeUtf(payload.message() == null ? "" : payload.message());
                byte[] bytes = payload.imageBytes() == null ? new byte[0] : payload.imageBytes();
                buf.writeVarInt(bytes.length);
                buf.writeBytes(bytes);
            },
            buf -> {
                boolean ok = buf.readBoolean();
                String message = buf.readUtf();
                int len = buf.readVarInt();
                if (len < 0 || len > MAX_IMAGE_BYTES) {
                    len = 0;
                }
                byte[] imageBytes = new byte[len];
                if (len > 0) {
                    buf.readBytes(imageBytes);
                }
                return new NoaAiGenerateResultPayload(ok, message, imageBytes);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    public static NoaAiGenerateResultPayload fail(String message) {
        String msg = message == null ? "" : message;
        if (msg.length() > 1000) {
            msg = msg.substring(0, 1000);
        }
        return new NoaAiGenerateResultPayload(false, msg, new byte[0]);
    }
}
