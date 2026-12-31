package com.rubbishpicker.manosabamagic.common.witchfactor.client.tools;

import java.util.HashSet;
import java.util.Map;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;

import com.rubbishpicker.manosabamagic.common.mixin.EntitySharedFlagAccessor;

import net.minecraft.client.Minecraft;
import net.minecraft.client.player.LocalPlayer;
import net.minecraft.world.entity.player.Player;

public final class WitchPresenceTools {
    private static final Map<UUID, Boolean> ORIGINAL_GLOWING = new ConcurrentHashMap<>();

    private WitchPresenceTools() {
    }

    public static void highlightOtherPlayers(Minecraft mc) {
        if (mc.level == null || mc.player == null) {
            resetHighlight(mc);
            return;
        }
        LocalPlayer self = mc.player;
        Set<UUID> activeTargets = new HashSet<>();
        for (Player other : mc.level.players()) {
            if (other == self || other.isSpectator()) {
                continue;
            }
            UUID uuid = other.getUUID();
            activeTargets.add(uuid);
            ORIGINAL_GLOWING.putIfAbsent(uuid, other.isCurrentlyGlowing());
            // Client-side glowing must update shared flag bit 6 directly.
            setClientGlowing(other, true);
        }
        for (Map.Entry<UUID, Boolean> entry : new HashSet<>(ORIGINAL_GLOWING.entrySet())) {
            if (!activeTargets.contains(entry.getKey())) {
                Player player = findPlayer(mc, entry.getKey());
                if (player != null) {
                    setClientGlowing(player, entry.getValue());
                }
                ORIGINAL_GLOWING.remove(entry.getKey());
            }
        }
    }

    public static void resetHighlight(Minecraft mc) {
        if (mc.level == null) {
            ORIGINAL_GLOWING.clear();
            return;
        }
        for (Player player : mc.level.players()) {
            Boolean original = ORIGINAL_GLOWING.get(player.getUUID());
            if (original != null) {
                setClientGlowing(player, original);
            }
        }
        ORIGINAL_GLOWING.clear();
    }

    private static void setClientGlowing(Player player, boolean glowing) {
        ((EntitySharedFlagAccessor) player).manosaba$setSharedFlag(6, glowing);
    }

    private static Player findPlayer(Minecraft mc, UUID uuid) {
        if (mc.level == null) {
            return null;
        }
        for (Player player : mc.level.players()) {
            if (player.getUUID().equals(uuid)) {
                return player;
            }
        }
        return null;
    }
}
