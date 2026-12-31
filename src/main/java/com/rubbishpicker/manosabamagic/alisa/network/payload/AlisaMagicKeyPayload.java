package com.rubbishpicker.manosabamagic.alisa.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record AlisaMagicKeyPayload(boolean pressed) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<AlisaMagicKeyPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "alisa_magic_key"));

    public static final StreamCodec<ByteBuf, AlisaMagicKeyPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL,
                    AlisaMagicKeyPayload::pressed,
                    AlisaMagicKeyPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
