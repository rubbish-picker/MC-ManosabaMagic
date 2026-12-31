package com.rubbishpicker.manosabamagic.leia.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.leia.type.LeiaCastAction;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record LeiaCastPayload(LeiaCastAction action) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<LeiaCastPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "leia_cast"));

    public static final StreamCodec<ByteBuf, LeiaCastPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.STRING_UTF8.map(LeiaCastAction::valueOf, LeiaCastAction::name),
                    LeiaCastPayload::action,
                    LeiaCastPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
