package com.rubbishpicker.manosabamagic.milia.network.payload;

import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MiliaConsentRequestPayload(UUID requestId, UUID casterId, String casterName, long expiresAtTick)
        implements CustomPacketPayload {
    public static final Type<MiliaConsentRequestPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "milia_consent_request"));

    public static final StreamCodec<ByteBuf, MiliaConsentRequestPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.map(UUID::fromString, UUID::toString),
            MiliaConsentRequestPayload::requestId,
            ByteBufCodecs.STRING_UTF8.map(UUID::fromString, UUID::toString),
            MiliaConsentRequestPayload::casterId,
            ByteBufCodecs.STRING_UTF8,
            MiliaConsentRequestPayload::casterName,
            ByteBufCodecs.VAR_LONG,
            MiliaConsentRequestPayload::expiresAtTick,
            MiliaConsentRequestPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
