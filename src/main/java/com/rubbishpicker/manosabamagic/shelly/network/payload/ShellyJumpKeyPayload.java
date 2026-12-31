package com.rubbishpicker.manosabamagic.shelly.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShellyJumpKeyPayload(boolean pressed) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ShellyJumpKeyPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "shelly_jump_key"));

    public static final StreamCodec<ByteBuf, ShellyJumpKeyPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL,
            ShellyJumpKeyPayload::pressed,
            ShellyJumpKeyPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}