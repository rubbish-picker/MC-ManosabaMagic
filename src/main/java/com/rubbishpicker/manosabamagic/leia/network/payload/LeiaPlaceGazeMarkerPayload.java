package com.rubbishpicker.manosabamagic.leia.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;
import net.minecraft.world.phys.Vec3;

public record LeiaPlaceGazeMarkerPayload(double x, double y, double z) implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<LeiaPlaceGazeMarkerPayload> TYPE =
            new CustomPacketPayload.Type<>(
                    ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "leia_place_gaze_marker"));

    public static final StreamCodec<ByteBuf, LeiaPlaceGazeMarkerPayload> STREAM_CODEC =
            StreamCodec.composite(
                    ByteBufCodecs.DOUBLE,
                    LeiaPlaceGazeMarkerPayload::x,
                    ByteBufCodecs.DOUBLE,
                    LeiaPlaceGazeMarkerPayload::y,
                    ByteBufCodecs.DOUBLE,
                    LeiaPlaceGazeMarkerPayload::z,
                    LeiaPlaceGazeMarkerPayload::new);

    public Vec3 pos() {
        return new Vec3(x, y, z);
    }

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
