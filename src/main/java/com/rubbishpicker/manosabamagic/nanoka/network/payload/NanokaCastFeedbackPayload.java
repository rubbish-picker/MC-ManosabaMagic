package com.rubbishpicker.manosabamagic.nanoka.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> Client cast lock feedback.
 */
public record NanokaCastFeedbackPayload(int feedbackType, int durationTicks) implements CustomPacketPayload {
    public static final int TYPE_NONE = 0;
    public static final int TYPE_BLOCK = 2;

    public static final Type<NanokaCastFeedbackPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "nanoka_cast_feedback"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NanokaCastFeedbackPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeVarInt(payload.feedbackType());
                buf.writeVarInt(payload.durationTicks());
            },
            buf -> new NanokaCastFeedbackPayload(buf.readVarInt(), buf.readVarInt()));

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
