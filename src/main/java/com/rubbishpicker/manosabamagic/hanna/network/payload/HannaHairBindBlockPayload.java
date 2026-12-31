package com.rubbishpicker.manosabamagic.hanna.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record HannaHairBindBlockPayload(BlockPos pos) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<HannaHairBindBlockPayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hanna_hair_bind_block"));

    public static final StreamCodec<RegistryFriendlyByteBuf, HannaHairBindBlockPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> buf.writeBlockPos(payload.pos()),
            buf -> new HannaHairBindBlockPayload(buf.readBlockPos()));

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
