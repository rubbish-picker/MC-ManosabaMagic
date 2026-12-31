package com.rubbishpicker.manosabamagic.milia.network.payload;

import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MiliaConsentReplyPayload(UUID requestId) implements CustomPacketPayload {
    public static final Type<MiliaConsentReplyPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "milia_consent_reply"));

    public static final StreamCodec<ByteBuf, MiliaConsentReplyPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.map(UUID::fromString, UUID::toString),
            MiliaConsentReplyPayload::requestId,
            MiliaConsentReplyPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
