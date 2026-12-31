package com.rubbishpicker.manosabamagic.common.character;

import com.rubbishpicker.manosabamagic.common.client.CharacterRoleClientState;
import net.minecraft.world.entity.player.Player;
import net.neoforged.bus.api.SubscribeEvent;
import net.neoforged.neoforge.client.event.ClientPlayerNetworkEvent;
import net.neoforged.neoforge.client.event.RenderNameTagEvent;

public final class CharacterRoleNameTagClientEvents {
    private CharacterRoleNameTagClientEvents() {
    }

    @SubscribeEvent
    public static void onRenderNameTag(RenderNameTagEvent event) {
        if (!(event.getEntity() instanceof Player player)) {
            return;
        }
        CharacterRoleClientState.getRole(player.getUUID())
                .flatMap(CharacterRoleDisplayService::resolveRoleName)
                .or(() -> CharacterRoleDisplayService.resolveRoleName(player))
                .ifPresent(event::setContent);
    }

    @SubscribeEvent
    public static void onClientLogout(ClientPlayerNetworkEvent.LoggingOut event) {
        CharacterRoleClientState.clear();
    }
}
