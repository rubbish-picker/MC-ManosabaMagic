package com.rubbishpicker.manosabamagic.noa;

import com.rubbishpicker.manosabamagic.common.character.GenericRegistryTag;
import com.rubbishpicker.manosabamagic.common.RegisterService;
import com.rubbishpicker.manosabamagic.common.client.CharacterRoleClientState;
import com.rubbishpicker.manosabamagic.common.client.GenericClientState;

import net.minecraft.world.entity.player.Player;
import net.neoforged.api.distmarker.Dist;
import net.neoforged.fml.loading.FMLEnvironment;

public final class NoaIdentity {
    private NoaIdentity() {
    }

    public static boolean isNoa(Player player) {
        if (player == null) {
            return false;
        }
        if (GenericRegistryTag.hasTag(player, "noa")) {
            return true;
        }
        if (FMLEnvironment.dist == Dist.CLIENT && isLocalClientPlayer(player)) {
            return isLocalClientNoa();
        }
        return false;
    }

    public static boolean isLocalClientNoa() {
        if (FMLEnvironment.dist != Dist.CLIENT) {
            return false;
        }
        Player localPlayer = getLocalPlayer();
        if (localPlayer != null
                && CharacterRoleClientState.getRole(localPlayer.getUUID())
                        .filter(role -> role == RegisterService.CharacterTag.NOA)
                        .isPresent()) {
            return true;
        }
        if (GenericClientState.isKnownTag("noa")) {
            return GenericClientState.hasTag("noa");
        }
        return localPlayerHasNoaEntityTag();
    }

    private static boolean isLocalClientPlayer(Player player) {
        Player localPlayer = getLocalPlayer();
        return localPlayer != null && localPlayer == player;
    }

    private static boolean localPlayerHasNoaEntityTag() {
        Player localPlayer = getLocalPlayer();
        return localPlayer != null && GenericRegistryTag.hasTag(localPlayer, "noa");
    }

    private static Player getLocalPlayer() {
        try {
            Object mc = Class.forName("net.minecraft.client.Minecraft").getMethod("getInstance").invoke(null);
            Object player = mc.getClass().getField("player").get(mc);
            return player instanceof Player p ? p : null;
        } catch (Throwable ignored) {
            return null;
        }
    }
}
