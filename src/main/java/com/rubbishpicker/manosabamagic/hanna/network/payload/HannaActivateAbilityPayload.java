package com.rubbishpicker.manosabamagic.hanna.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Payload to activate/deactivate Hanna's floating ability.
 * Sent from client to server when the ability key is pressed.
 */
public record HannaActivateAbilityPayload(boolean active) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<HannaActivateAbilityPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "hanna_activate_ability"));

    public static final StreamCodec<ByteBuf, HannaActivateAbilityPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.BOOL, HannaActivateAbilityPayload::active,
                    HannaActivateAbilityPayload::new
            );

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
