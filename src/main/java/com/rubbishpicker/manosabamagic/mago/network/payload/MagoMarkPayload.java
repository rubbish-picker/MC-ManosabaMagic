package com.rubbishpicker.manosabamagic.mago.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.mago.type.MagoMarkAction;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MagoMarkPayload(MagoMarkAction action, String soundId) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<MagoMarkPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "mago_mark_sound"));

    public static final StreamCodec<ByteBuf, MagoMarkPayload> STREAM_CODEC = StreamCodec.composite(
            ByteBufCodecs.STRING_UTF8.map(MagoMarkAction::valueOf, MagoMarkAction::name),
            MagoMarkPayload::action,
            ByteBufCodecs.STRING_UTF8,
            MagoMarkPayload::soundId,
            MagoMarkPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
