package com.rubbishpicker.manosabamagic.common.witchfactor.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

public record WitchFactorSyncPayload(
        int score,
        int stage,
        int seed,
        boolean stageChanged,
        int criticalRemainingTicks,
        int criticalTotalTicks,
        int criticalOverlayTicks)
        implements CustomPacketPayload {
    public static final Type<WitchFactorSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "witch_factor_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, WitchFactorSyncPayload> STREAM_CODEC = new StreamCodec<>() {
        @Override
        public WitchFactorSyncPayload decode(RegistryFriendlyByteBuf buf) {
            int score = buf.readVarInt();
            int stage = buf.readVarInt();
            int seed = buf.readVarInt();
            boolean stageChanged = buf.readBoolean();
            int criticalRemainingTicks = buf.readVarInt();
            int criticalTotalTicks = buf.readVarInt();
            int criticalOverlayTicks = buf.readVarInt();
            return new WitchFactorSyncPayload(
                    score,
                    stage,
                    seed,
                    stageChanged,
                    criticalRemainingTicks,
                    criticalTotalTicks,
                    criticalOverlayTicks);
        }

        @Override
        public void encode(RegistryFriendlyByteBuf buf, WitchFactorSyncPayload payload) {
            buf.writeVarInt(payload.score());
            buf.writeVarInt(payload.stage());
            buf.writeVarInt(payload.seed());
            buf.writeBoolean(payload.stageChanged());
            buf.writeVarInt(payload.criticalRemainingTicks());
            buf.writeVarInt(payload.criticalTotalTicks());
            buf.writeVarInt(payload.criticalOverlayTicks());
        }
    };

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
