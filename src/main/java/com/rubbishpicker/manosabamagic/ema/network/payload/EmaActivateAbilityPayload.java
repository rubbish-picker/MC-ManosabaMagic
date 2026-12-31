package com.rubbishpicker.manosabamagic.ema.network.payload;

import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record EmaActivateAbilityPayload(Optional<UUID> targetId) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<EmaActivateAbilityPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "ema_activate_ability"));

    public static final StreamCodec<ByteBuf, EmaActivateAbilityPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.optional(ByteBufCodecs.STRING_UTF8).map(
                    opt -> opt.map(UUID::fromString),
                    opt -> opt.map(UUID::toString)),
            EmaActivateAbilityPayload::targetId,
            EmaActivateAbilityPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
