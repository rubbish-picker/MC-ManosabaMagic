package com.rubbishpicker.manosabamagic.common.network.payload;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import net.minecraft.network.RegistryFriendlyByteBuf;
import net.minecraft.network.codec.StreamCodec;
import net.minecraft.network.protocol.common.custom.CustomPacketPayload;
import net.minecraft.resources.ResourceLocation;

import java.util.UUID;

/**
 * Syncs "player UUID -> current role" to all clients for name tag rendering.
 */
public record CharacterRoleSyncPayload(UUID playerId, String roleName) implements CustomPacketPayload {
    public static final Type<CharacterRoleSyncPayload> TYPE = new Type<>(
            ResourceLocation.fromNamespaceAndPath(ManosabaMagic.MODID, "character_role_sync"));

    public static final StreamCodec<RegistryFriendlyByteBuf, CharacterRoleSyncPayload> STREAM_CODEC = StreamCodec.of(
            (buf, payload) -> {
                buf.writeUUID(payload.playerId());
                buf.writeUtf(payload.roleName(), 32);
            },
            buf -> new CharacterRoleSyncPayload(buf.readUUID(), buf.readUtf(32)));

    public CharacterRoleSyncPayload(UUID playerId, RegisterService.CharacterTag role) {
        this(playerId, role == null ? RegisterService.CharacterTag.NONE.name() : role.name());
    }

    public RegisterService.CharacterTag role() {
        try {
            return RegisterService.CharacterTag.valueOf(roleName);
        } catch (IllegalArgumentException ex) {
            ManosabaMagic.LOGGER.debug("Received unknown character role '{}' in sync payload", roleName, ex);
            return RegisterService.CharacterTag.NONE;
        }
    }

    @Override
    public Type<? extends CustomPacketPayload> type() {
        return TYPE;
    }
}
