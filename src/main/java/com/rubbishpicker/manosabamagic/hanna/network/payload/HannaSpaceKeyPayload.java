package com.rubbishpicker.manosabamagic.hanna.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Payload to notify server about space key state.
 * Sent from client to server when space key is pressed or released.
 */
public record HannaSpaceKeyPayload(boolean pressed) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<HannaSpaceKeyPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hanna_space_key"));

    public static final StreamCodec<ByteBuf, HannaSpaceKeyPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, HannaSpaceKeyPayload::pressed,
                    HannaSpaceKeyPayload::new
            );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
