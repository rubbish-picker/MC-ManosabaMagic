package com.rubbishpicker.manosabamagic.leia.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record LeiaGazePullPayload(float yaw, float pitch, float strength, int ticks) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<LeiaGazePullPayload> TYPE =
            new CustomPacketPayload.Type<>(ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "leia_gaze_pull"));

    public static final StreamCodec<ByteBuf, LeiaGazePullPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.FLOAT,
                    LeiaGazePullPayload::yaw,
                    ByteBufCodecs.FLOAT,
                    LeiaGazePullPayload::pitch,
                    ByteBufCodecs.FLOAT,
                    LeiaGazePullPayload::strength,
                    ByteBufCodecs.INT,
                    LeiaGazePullPayload::ticks,
                    LeiaGazePullPayload::new);

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
