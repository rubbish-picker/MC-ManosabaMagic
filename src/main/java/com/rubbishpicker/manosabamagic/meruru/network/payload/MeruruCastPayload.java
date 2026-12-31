package com.rubbishpicker.manosabamagic.meruru.network.payload;

import java.util.Optional;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.meruru.type.CastType;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record MeruruCastPayload(CastType castType, Optional<UUID> targetUUID, Optional<BlockPos> targetPos)
        implements CustomPacketPayload {
    public static final CustomPacketPayload.Type<MeruruCastPayload> TYPE = new CustomPacketPayload.Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "meruru_cast"));

    public MeruruCastPayload(CastType castType, Optional<UUID> targetUUID) {
        this(castType, targetUUID, Optional.empty());
    }

    public static final StreamCodec<RegistryFriendlyByteBuf, MeruruCastPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUtf(payload.castType().name());
                buf.writeBoolean(payload.targetUUID().isPresent());
                payload.targetUUID().ifPresent(uuid -> buf.writeUUID(uuid));
                buf.writeBoolean(payload.targetPos().isPresent());
                payload.targetPos().ifPresent(buf::writeBlockPos);
            },
            buf -> {
                CastType castType = CastType.valueOf(buf.readUtf());
                Optional<UUID> targetUUID = buf.readBoolean() ? Optional.of(buf.readUUID()) : Optional.empty();
                Optional<BlockPos> targetPos = buf.readBoolean() ? Optional.of(buf.readBlockPos()) : Optional.empty();
                return new MeruruCastPayload(castType, targetUUID, targetPos);
            });

    @Override
    public CustomPacketPayload.Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
