package com.rubbishpicker.manosabamagic.hanna.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HannaHairStatePayload(boolean bound, int entityId) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<HannaHairStatePayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hanna_hair_state"));

    public static final StreamCodec<ByteBuf, HannaHairStatePayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, HannaHairStatePayload::bound,
                    ByteBufCodecs.VAR_INT, HannaHairStatePayload::entityId,
                    HannaHairStatePayload::new);

    public static HannaHairStatePayload unbound() {
        return new HannaHairStatePayload(false, -1);
    }

    public static HannaHairStatePayload bound(int entityId) {
        return new HannaHairStatePayload(true, entityId);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
