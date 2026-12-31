package com.rubbishpicker.manosabamagic.common.character;

import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

import com.rubbishpicker.manosabamagic.ManosabaMagic;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.network.payload.CharacterRoleSyncPayload;

import net.minecraft.server.level.ServerPlayer;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.fml.common.EventBusSubscriber;
import net.neoforged.neoforge.event.entity.player.PlayerEvent;
import net.neoforged.neoforge.event.tick.ServerTickEvent;
import net.neoforged.neoforge.network.PacketDistributor;

/**
 * Server-side broadcaster for role display state used by client name tag rendering.
 */
@EventBusSubscriber(modid = ManosabaMagic.MODID)
public final class CharacterRoleSyncService {
    private static final Map<UUID, RegisterService.CharacterTag> LAST_ROLE = new HashMap<>();
    private static int tickCounter = 0;
    private static final int SYNC_INTERVAL_TICKS = 10;

    private CharacterRoleSyncService() {
    }

    @SubscribeEvent
    public static void onPlayerLoggedIn(PlayerEvent.PlayerLoggedInEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer receiver)) {
            return;
        }
        RegisterService.CharacterTag role = RegisterService.CharacterTag.fromPlayer(receiver);
        LAST_ROLE.put(receiver.getUUID(), role);
        syncSnapshotTo(receiver);
    }

    @SubscribeEvent
    public static void onStartTracking(PlayerEvent.StartTracking event) {
        if (!(event.getEntity() instanceof ServerPlayer observer)) {
            return;
        }
        if (!(event.getTarget() instanceof ServerPlayer target)) {
            return;
        }
        RegisterService.CharacterTag role = RegisterService.CharacterTag.fromPlayer(target);
        PacketDistributor.sendToPlayer(observer, new CharacterRoleSyncPayload(target.getUUID(), role));
    }

    @SubscribeEvent
    public static void onPlayerLoggedOut(PlayerEvent.PlayerLoggedOutEvent event) {
        if (!(event.getEntity() instanceof ServerPlayer player)) {
            return;
        }
        LAST_ROLE.remove(player.getUUID());
        PacketDistributor.sendToAllPlayers(new CharacterRoleSyncPayload(player.getUUID(), RegisterService.CharacterTag.NONE));
    }

    @SubscribeEvent
    public static void onServerTick(ServerTickEvent.Post event) {
        tickCounter++;
        if (tickCounter < SYNC_INTERVAL_TICKS) {
            return;
        }
        tickCounter = 0;

        if (event.getServer() == null) {
            return;
        }

        for (ServerPlayer player : event.getServer().getPlayerList().getPlayers()) {
            UUID playerId = player.getUUID();
            RegisterService.CharacterTag currentRole = RegisterService.CharacterTag.fromPlayer(player);
            RegisterService.CharacterTag previousRole = LAST_ROLE.getOrDefault(playerId, RegisterService.CharacterTag.NONE);
            if (currentRole == previousRole) {
                continue;
            }

            LAST_ROLE.put(playerId, currentRole);
            RegisterService.handleRoleChange(player, previousRole, currentRole);
        }
    }

    public static void syncPlayerRole(ServerPlayer player) {
        if (player == null) {
            return;
        }
        RegisterService.CharacterTag role = RegisterService.CharacterTag.fromPlayer(player);
        LAST_ROLE.put(player.getUUID(), role);
        player.refreshDisplayName();
        player.refreshTabListName();
        PacketDistributor.sendToAllPlayers(new CharacterRoleSyncPayload(player.getUUID(), role));
    }

    private static void syncSnapshotTo(ServerPlayer receiver) {
        var server = receiver.getServer();
        if (server == null) {
            return;
        }
        for (ServerPlayer target : server.getPlayerList().getPlayers()) {
            RegisterService.CharacterTag role = RegisterService.CharacterTag.fromPlayer(target);
            PacketDistributor.sendToPlayer(receiver, new CharacterRoleSyncPayload(target.getUUID(), role));
        }
    }
}