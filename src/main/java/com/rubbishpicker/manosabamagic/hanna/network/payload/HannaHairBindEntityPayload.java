package com.rubbishpicker.manosabamagic.hanna.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HannaHairBindEntityPayload(int entityId) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<HannaHairBindEntityPayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hanna_hair_bind_entity"));

    public static final StreamCodec<ByteBuf, HannaHairBindEntityPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.VAR_INT, HannaHairBindEntityPayload::entityId,
                    HannaHairBindEntityPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
