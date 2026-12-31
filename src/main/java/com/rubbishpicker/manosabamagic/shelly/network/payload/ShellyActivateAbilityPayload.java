package com.rubbishpicker.manosabamagic.shelly.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record ShellyActivateAbilityPayload(boolean active) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<ShellyActivateAbilityPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "shelly_activate_ability"));

    public static final StreamCodec<ByteBuf, ShellyActivateAbilityPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.BOOL,
            ShellyActivateAbilityPayload::active,
            ShellyActivateAbilityPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
