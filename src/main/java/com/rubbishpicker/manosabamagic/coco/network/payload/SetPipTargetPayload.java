package com.rubbishpicker.manosabamagic.coco.network.payload;

import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record SetPipTargetPayload(Optional<UUID> target) implements CustomPacketPayload {
    public static final Type<SetPipTargetPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "coco_set_pip_target"));

    public static final StreamCodec<RegistryFriendlyByteBuf, SetPipTargetPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                Optional<UUID> target = payload.target();
                buf.writeBoolean(target.isPresent());
                target.ifPresent(buf::writeUUID);
            },
            buf -> {
                boolean present = buf.readBoolean();
                return new SetPipTargetPayload(present ? Optional.of(buf.readUUID()) : Optional.empty());
            });

    public SetPipTargetPayload(UUID targetOrNull) {
        this(Optional.ofNullable(targetOrNull));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
