package com.rubbishpicker.manosabamagic.hiro.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HiroTimelineTransitionPayload(String transitionId, int reconnectDelayMs, int maxRetries)
        implements CustomPacketPayload {
    public static final Type<HiroTimelineTransitionPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hiro_timeline_transition"));

    public static final StreamCodec<RegistryFriendlyByteBuf, HiroTimelineTransitionPayload> STREAM_CODEC = StreamCodec
            .composite(
                    ByteBufCodecs.STRING_UTF8,
                    HiroTimelineTransitionPayload::transitionId,
                    ByteBufCodecs.VAR_INT,
                    HiroTimelineTransitionPayload::reconnectDelayMs,
                    ByteBufCodecs.VAR_INT,
                    HiroTimelineTransitionPayload::maxRetries,
                    HiroTimelineTransitionPayload::new);

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
