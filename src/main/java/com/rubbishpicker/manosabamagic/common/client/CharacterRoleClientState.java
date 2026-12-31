package com.rubbishpicker.manosabamagic.common.client;

import com.rubbishpicker.manosabamagic.common.RegisterService;

import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.function.BiConsumer;

/**
 * Client-side cache for "which player UUID is currently which character role".
 */
public final class CharacterRoleClientState {
    private static final Map<UUID, RegisterService.CharacterTag> ROLE_BY_PLAYER = new ConcurrentHashMap<>();
    private static BiConsumer<RegisterService.CharacterTag, RegisterService.CharacterTag> localRoleChangedCallback;

    private CharacterRoleClientState() {
    }

    public static void setRole(UUID playerId, RegisterService.CharacterTag role) {
        if (playerId == null) {
            return;
        }
        RegisterService.CharacterTag oldRole = ROLE_BY_PLAYER.get(playerId);
        if (role == null || role == RegisterService.CharacterTag.NONE) {
            ROLE_BY_PLAYER.remove(playerId);
            notifyLocalRoleChanged(playerId, oldRole, RegisterService.CharacterTag.NONE);
            return;
        }
        ROLE_BY_PLAYER.put(playerId, role);
        notifyLocalRoleChanged(playerId, oldRole, role);
    }

    public static Optional<RegisterService.CharacterTag> getRole(UUID playerId) {
        if (playerId == null) {
            return Optional.empty();
        }
        return Optional.ofNullable(ROLE_BY_PLAYER.get(playerId));
    }

    public static void clear() {
        ROLE_BY_PLAYER.clear();
    }

    public static void setLocalRoleChangedCallback(
            BiConsumer<RegisterService.CharacterTag, RegisterService.CharacterTag> callback) {
        localRoleChangedCallback = callback;
    }

    private static void notifyLocalRoleChanged(UUID playerId, RegisterService.CharacterTag oldRole,
            RegisterService.CharacterTag newRole) {
        net.minecraft.client.Minecraft mc = net.minecraft.client.Minecraft.getInstance();
        if (mc.player == null || !mc.player.getUUID().equals(playerId)) {
            return;
        }
        if (oldRole == newRole || localRoleChangedCallback == null) {
            return;
        }
        localRoleChangedCallback.accept(oldRole, newRole);
    }
}
