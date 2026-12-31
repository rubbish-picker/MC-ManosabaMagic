package com.rubbishpicker.manosabamagic.hanna.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HannaFloatStatePayload(boolean active, int remainingFloatTicks, int maxFloatTicks)
        implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<HannaFloatStatePayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hanna_float_state"));

    public static final StreamCodec<ByteBuf, HannaFloatStatePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, HannaFloatStatePayload::active,
                    ByteBufCodecs.VAR_INT, HannaFloatStatePayload::remainingFloatTicks,
                    ByteBufCodecs.VAR_INT, HannaFloatStatePayload::maxFloatTicks,
                    HannaFloatStatePayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
