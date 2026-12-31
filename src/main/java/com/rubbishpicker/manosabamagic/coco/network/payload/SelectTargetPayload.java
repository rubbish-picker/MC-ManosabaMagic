package com.rubbishpicker.manosabamagic.coco.network.payload;

import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SelectTargetPayload(Optional<UUID> target) implements CustomPacketPayload {
    public static final Type<SelectTargetPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "coco_select_target"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SelectTargetPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                Optional<UUID> target = payload.target();
                buf.writeBoolean(target.isPresent());
                target.ifPresent(buf::writeUUID);
            },
            buf -> {
                boolean present = buf.readBoolean();
                return new SelectTargetPayload(present ? Optional.of(buf.readUUID()) : Optional.empty());
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
