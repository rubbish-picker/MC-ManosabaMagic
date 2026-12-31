package com.rubbishpicker.manosabamagic.mago.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MagoPlaySoundPayload(String soundId) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<MagoPlaySoundPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "mago_play_sound"));

    public static final StreamCodec<ByteBuf, MagoPlaySoundPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8,
            MagoPlaySoundPayload::soundId,
            MagoPlaySoundPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
