package com.rubbishpicker.manosabamagic.noa.network.payload;

import java.util.Optional;

import com.rubbishpicker.manosabamagic.ManosabaMagic;

import net.minecraft.core.BlockPos;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

/**
 * Server -> Client: tells the client whether NOA is currently carrying a
 * liquid and its current position.
 * Used for non-chat HUD feedback and rendering the block outline.
 */
public record NoaLiquidStatusPayload(boolean carrying, Optional<BlockPos> currentPos) implements CustomPacketPayload {
    public static final Type<NoaLiquidStatusPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "noa_liquid_status"));

    public static final StreamCodec<RegistryFriendlyByteBuf, NoaLiquidStatusPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeBoolean(payload.carrying());
                buf.writeBoolean(payload.currentPos().isPresent());
                if (payload.currentPos().isPresent()) {
                    buf.writeBlockPos(payload.currentPos().get());
                }
            },
            buf -> {
                boolean carrying = buf.readBoolean();
                boolean hasPos = buf.readBoolean();
                Optional<BlockPos> pos = hasPos ? Optional.of(buf.readBlockPos()) : Optional.empty();
                return new NoaLiquidStatusPayload(carrying, pos);
            });

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }

    // 便捷构造方法：只传递carrying状态
    public static NoaLiquidStatusPayload of(boolean carrying) {
        return new NoaLiquidStatusPayload(carrying, Optional.empty());
    }

    // 便捷构造方法：传递carrying状态和位置
    public static NoaLiquidStatusPayload of(boolean carrying, BlockPos pos) {
        return new NoaLiquidStatusPayload(carrying, Optional.ofNullable(pos));
    }

    // 检查是否正在搬运
    public boolean isCarrying() {
        return carrying;
    }
}
