package com.rubbishpicker.manosabamagic.common.network.payload;

import com.rubbishpicker.manosabamagic.common.character.CharacterConfig;
import io.netty.buffer.ByteBuf;
import net.minecraft.network.codec.ByteBufCodecs;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;

/**
 * Generic payload for synchronizing character tag status from server to client.
 * Can be used for any character by providing a CharacterConfig.
 */
public record GenericTagSyncPayload(boolean hasTag, CharacterConfig config) implements CustomPacketPayload {

    /**
     * Create a payload type for a specific character.
     */
    public static CustomPacketPayload.Type<GenericTagSyncPayload> createType(CharacterConfig config) {
        return new CustomPacketPayload.Type<>(config.getPayloadId());
    }

    /**
     * Create a stream codec for a specific character.
     */
    public static StreamCodec<ByteBuf, GenericTagSyncPayload> createStreamCodec(CharacterConfig config) {
        return StreamCodec.composite(
                ByteBufCodecs.BOOL, GenericTagSyncPayload::hasTag,
                hasTag -> new GenericTagSyncPayload(hasTag, config));
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return createType(config);
    }
}
