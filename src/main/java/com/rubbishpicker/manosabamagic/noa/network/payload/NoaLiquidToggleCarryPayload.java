package com.rubbishpicker.manosabamagic.noa.network.payload;

import java.util.Optional;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record NoaLiquidToggleCarryPayload(Optional<BlockPos> target) implements CustomPacketPayload {
    public static final Type<NoaLiquidToggleCarryPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "noa_liquid_toggle"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NoaLiquidToggleCarryPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                Optional<BlockPos> target = payload.target();
                buf.writeBoolean(target.isPresent());
                target.ifPresent(buf::writeBlockPos);
            },
            buf -> {
                boolean present = buf.readBoolean();
                return new NoaLiquidToggleCarryPayload(present ? Optional.of(buf.readBlockPos()) : Optional.empty());
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
